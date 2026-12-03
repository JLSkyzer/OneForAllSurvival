package dev.oneforallsurvival.phone.apps;

import com.mojang.logging.LogUtils;
import dev.oneforallsurvival.economy.EconomyClock;
import dev.oneforallsurvival.phone.PhoneConfig;
import dev.oneforallsurvival.phone.message.MessageRules;
import dev.oneforallsurvival.phone.net.PhoneNetwork;
import dev.oneforallsurvival.phone.net.PhoneSims;
import dev.oneforallsurvival.phone.net.SimCard;
import dev.oneforallsurvival.phone.net.SimNumbers;
import dev.oneforallsurvival.phone.social.ModerationLog;
import dev.oneforallsurvival.phone.social.SocialThrottle;
import dev.oneforallsurvival.phone.store.StoreApp;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import org.slf4j.Logger;

/**
 * Les petites annonces côté serveur (lot T5, tâche 7). Chaque geste passe {@link AppGate} (appli Annonces installée sur
 * ce téléphone) et demande du réseau, lire comme écrire. Le compte est le <b>joueur</b> : lui seul supprime son
 * annonce, d'où qu'il lise. Le numéro de la carte de la session n'est joint que si l'auteur le demande, et ne part
 * qu'au geste « Contacter » : la liste dit seulement s'il y en a un.
 *
 * <p>Plafonds, tous vérifiés avant d'écrire : {@code adsActivePerPlayer}, {@code adsMax} sur le serveur,
 * {@code adsPostsPerHour} par joueur (supprimer puis republier n'inonde pas) ; une annonce expire au bout de
 * {@code adsKeepDays} jours (balayée à chaque accès). Publier coûte {@code antennaMessageFe} à l'antenne. Aucun texte,
 * numéro ni nom dans le journal du serveur ; le journal de modération porte l'auteur réel.
 */
public final class AdsService {

    private static final Logger LOGGER = LogUtils.getLogger();

    /** Annonces au plus par page. */
    public static final int PAGE_MAX = 20;

    private static final long HOUR = 3_600_000L;
    private static final int MAX_THROTTLE_KEYS = 10_000;
    private static final SocialThrottle<UUID> POSTS = new SocialThrottle<>(HOUR, MAX_THROTTLE_KEYS);

    /** Une annonce vue par un téléphone : jamais le numéro ni l'UUID de l'auteur. */
    public record AdView(UUID id, String author, String title, String text, String price, boolean hasNumber, long at,
            boolean mine) {

        @Override
        public String toString() {
            return "AdView[" + id.toString().substring(0, 8) + "]";
        }
    }

    public record Listing(AppOutcome outcome, List<AdView> ads) {}

    public record Posted(AppOutcome outcome, @Nullable UUID id) {}

    /** Le numéro joint, formaté ; vide hors {@link AppOutcome#OK}. */
    public record Contact(AppOutcome outcome, String number) {

        @Override
        public String toString() {
            return "Contact[" + outcome + "]";
        }
    }

    private AdsService() {}

    /** Remet à zéro le frein des publications (essais). */
    public static void resetThrottles() {
        POSTS.clear();
    }

    /** Une page des annonces actives (toutes, ou les siennes), la plus récente d'abord. */
    public static Listing list(ServerPlayer player, int session, boolean mineOnly, @Nullable UUID after) {
        AppGate.Checked gate = AppGate.check(player, session, StoreApp.ADS, true);
        if (!gate.ok()) {
            return new Listing(gate.outcome(), List.of());
        }
        UUID who = player.getUUID();
        List<AdView> out = new ArrayList<>();
        for (AdsBook.Ad ad : swept(player.server).page(a -> !mineOnly || a.author().equals(who), after, PAGE_MAX)) {
            out.add(new AdView(ad.id(), ad.authorName(), ad.title(), ad.text(), ad.price(), ad.hasNumber(), ad.at(),
                    ad.author().equals(who)));
        }
        return new Listing(AppOutcome.OK, List.copyOf(out));
    }

    /**
     * Publie une annonce : un titre (obligatoire, {@value AdsBook#MAX_TITLE} au plus, sur une ligne), un texte
     * ({@value AdsBook#MAX_TEXT} au plus, vide permis), un prix libre facultatif ({@value AdsBook#MAX_PRICE} au plus),
     * et le numéro de la carte de la session si {@code withNumber}.
     */
    public static Posted post(ServerPlayer player, int session, @Nullable String rawTitle, @Nullable String rawText,
            @Nullable String rawPrice, boolean withNumber) {
        AppGate.Checked gate = AppGate.check(player, session, StoreApp.ADS, true);
        if (!gate.ok()) {
            return new Posted(gate.outcome(), null);
        }
        Optional<String> title = oneLine(rawTitle, AdsBook.MAX_TITLE).filter(t -> !t.isEmpty());
        Optional<String> text = MessageRules.clean(rawText == null ? "" : rawText, AdsBook.MAX_TEXT);
        Optional<String> price = oneLine(rawPrice == null ? "" : rawPrice, AdsBook.MAX_PRICE);
        if (title.isEmpty() || text.isEmpty() || price.isEmpty()) {
            return new Posted(AppOutcome.INVALID, null);
        }
        MinecraftServer server = player.server;
        AdsBook book = swept(server);
        UUID who = player.getUUID();
        if (book.countOf(who) >= PhoneConfig.adsActivePerPlayer()) {
            return new Posted(AppOutcome.LIMIT, null);
        }
        if (book.size() >= PhoneConfig.adsMax()) {
            return new Posted(AppOutcome.SERVER_FULL, null);
        }
        long now = EconomyClock.now();
        if (!POSTS.allow(who, now, PhoneConfig.adsPostsPerHour())) {
            return new Posted(AppOutcome.TOO_FAST, null);
        }
        String number = withNumber
                ? PhoneSims.line(server, gate.held().phone()).map(SimCard::number).orElse("") : "";
        String name = player.getGameProfile().getName();
        UUID id = UUID.randomUUID();
        book.add(new AdsBook.Ad(id, who, name, title.get(), text.get(), price.get(), number, now));
        PhoneNetwork.uplinkSent(server, gate.route(), PhoneConfig.antennaMessageFe());
        note(server, ModerationLog.Kind.POSTED, id, who, name, null);
        return new Posted(AppOutcome.OK, id);
    }

    /** L'auteur retire son annonce. Celle d'un autre répond comme une annonce inconnue. */
    public static AppOutcome delete(ServerPlayer player, int session, @Nullable UUID id) {
        AppGate.Checked gate = AppGate.check(player, session, StoreApp.ADS, true);
        if (!gate.ok()) {
            return gate.outcome();
        }
        AdsBook book = swept(player.server);
        Optional<AdsBook.Ad> ad = id == null ? Optional.empty()
                : book.get(id).filter(a -> a.author().equals(player.getUUID()));
        if (ad.isEmpty()) {
            return AppOutcome.NOT_FOUND;
        }
        book.remove(id);
        note(player.server, ModerationLog.Kind.DELETED, id, ad.get().author(), ad.get().authorName(), null);
        return AppOutcome.OK;
    }

    /** « Contacter » : le numéro joint à cette annonce, pour ouvrir Messages. */
    public static Contact contact(ServerPlayer player, int session, @Nullable UUID id) {
        AppGate.Checked gate = AppGate.check(player, session, StoreApp.ADS, true);
        if (!gate.ok()) {
            return new Contact(gate.outcome(), "");
        }
        Optional<AdsBook.Ad> ad = id == null ? Optional.empty() : swept(player.server).get(id);
        if (ad.isEmpty()) {
            return new Contact(AppOutcome.NOT_FOUND, "");
        }
        if (!ad.get().hasNumber()) {
            return new Contact(AppOutcome.NO_NUMBER, "");
        }
        return new Contact(AppOutcome.OK, SimNumbers.format(ad.get().number()));
    }

    /** L'équipe retire une annonce ({@code /phone annonces retirer}). Faux si elle n'existe pas ou a expiré. */
    public static boolean remove(MinecraftServer server, UUID id, UUID staff) {
        Optional<AdsBook.Ad> ad = swept(server).remove(id);
        if (ad.isEmpty()) {
            return false;
        }
        note(server, ModerationLog.Kind.REMOVED, id, ad.get().author(), ad.get().authorName(), staff);
        LOGGER.info("Annonces : une annonce retiree par l'equipe");
        return true;
    }

    /** Le livre, les annonces périmées effacées. */
    private static AdsBook swept(MinecraftServer server) {
        AdsBook book = AdsBook.get(server);
        book.sweep(EconomyClock.now(), PhoneConfig.adsKeepDays());
        return book;
    }

    private static Optional<String> oneLine(@Nullable String raw, int max) {
        return raw == null ? Optional.empty() : MessageRules.clean(raw.replace('\n', ' '), max);
    }

    private static void note(MinecraftServer server, ModerationLog.Kind kind, UUID ad, UUID author, String name,
            @Nullable UUID staff) {
        ModerationLog.get(server).add(new ModerationLog.Line(EconomyClock.now(), ModerationLog.Family.ADS, kind, ad,
                author, name, staff));
    }
}
