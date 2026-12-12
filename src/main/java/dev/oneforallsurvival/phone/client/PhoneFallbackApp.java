package dev.oneforallsurvival.phone.client;

import static dev.oneforallsurvival.phone.client.PhoneFallbackSheet.centered;
import static dev.oneforallsurvival.phone.client.PhoneFallbackSheet.title;

import dev.oneforallsurvival.phone.client.PhoneFallbackSheet.Block;
import dev.oneforallsurvival.phone.client.PhoneFallbackSheet.Btn;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import javax.annotation.Nullable;
import net.minecraft.network.chat.Component;

/**
 * Une appli du repli (lot T5, tâche 13), sans écran : mêmes gestes, mêmes refus et mêmes mots que la page, dits par une
 * feuille ({@link PhoneFallbackSheet}). Elle garde ici ses questions (« Abandonner ? »), ses mots passagers et ses
 * attentes de réponse. Le serveur fait foi : rien n'est jugé ici. Fil principal du client seulement.
 */
public abstract class PhoneFallbackApp {

    public static final String KEY = "screen.oneforallsurvival.phone.app.";
    /** Sans réponse (geste trop rapproché ignoré par le serveur), l'écran le dit. */
    static final long WAIT_MS = 4000L;
    /** Un mot passager reste lisible ce temps. */
    static final long NOTE_MS = 4000L;

    /** Ce que l'écran offre à une appli. */
    public interface Host {

        /** La session du téléphone ouvert. */
        int session();

        /** L'heure du client (ms), pour les attentes. */
        long millis();

        /** L'heure du serveur (ms), pour « il y a 5 min ». */
        long serverNow();

        /** Le décalage de l'heure du serveur, en secondes (dates affichées). */
        int zoneOffsetSeconds();

        /** La feuille a changé : à reconstruire. */
        void changed();

        /** Une autre page de l'appli : le corps repart du haut. */
        void top();

        /** Le corps va tout en bas (un fil dont le plus récent est en dernier). */
        void bottom();

        /** Le corps montre-t-il sa fin ? */
        boolean atBottom();

        /** Des choses arrivent au-dessus : le corps reste à la même distance de sa fin, on garde sa lecture. */
        void keepFromEnd();

        /** Retour à l'accueil du téléphone. */
        void home();

        /** Les identifiants des applis installées, d'après le dernier état. */
        List<String> installed();

        /** L'appli Mairie de ce téléphone est celle du maire : elle ne se désinstalle pas (lot Maire M4). */
        default boolean mayorApp() {
            return false;
        }

        /** Ouvre une autre appli (nom de page : {@code notes}, {@code ads}, {@code map}). */
        void open(String page);

        /** Ouvre le fil de Messages de ce numéro (dix chiffres). */
        void write(String number);
    }

    /** Un choix d'une question. */
    record Choice(Component label, @Nullable Runnable run) {}

    private record Ask(Component title, Component text, List<Choice> choices) {}

    private record Timer(long at, Runnable run) {}

    final Host host;
    @Nullable private Ask ask;
    @Nullable private Component note;
    private long noteUntil;
    private final Map<String, Timer> timers = new LinkedHashMap<>();

    PhoneFallbackApp(Host host) {
        this.host = host;
    }

    // --- Ce qu'une appli fait -----------------------------------------------------------------------------------

    /** La page de l'appli, sans les questions. */
    abstract PhoneFallbackSheet page();

    /** L'appli s'ouvre (depuis l'accueil) : elle redemande ce qu'elle montre. */
    abstract void enter();

    /** L'appli se quitte : ses attentes tombent (les saisies restent). */
    void leave() {
        timers.clear();
        ask = null;
        note = null;
    }

    /** Le réseau du téléphone a changé. */
    void reach() {}

    /** Entrée dans ce champ d'une ligne vaut son bouton ; faux si ce champ n'en a pas. */
    boolean submit(String field) {
        return false;
    }

    /** Échap ne passe pas par ici : il ferme le téléphone, comme sur les autres écrans du repli. */

    // --- Ce que l'écran en lit ----------------------------------------------------------------------------------

    /** La feuille montrée : la question posée s'il y en a une, sinon la page, un mot passager en tête de pied. */
    public final PhoneFallbackSheet sheet() {
        if (ask != null) {
            List<Block> body = List.of(centered(ask.text(), PhoneFallbackSheet.SOFT));
            List<List<Btn>> foot = new ArrayList<>();
            for (int i = 0; i < ask.choices().size(); i++) {
                Choice choice = ask.choices().get(i);
                foot.add(List.of(Btn.of("ask-" + i, choice.label(), () -> {
                    ask = null;
                    if (choice.run() != null) {
                        choice.run().run();
                    }
                    host.changed();
                })));
            }
            return new PhoneFallbackSheet(List.of(title(ask.title())), body, foot);
        }
        PhoneFallbackSheet page = page();
        if (note == null) {
            return page;
        }
        List<Block> head = new ArrayList<>(page.head());
        head.add(centered(note, PhoneFallbackSheet.GOLD));
        return new PhoneFallbackSheet(head, page.body(), page.foot(), page.pinned());
    }

    /** Les attentes échues. */
    public final void tick() {
        long now = host.millis();
        boolean changed = false;
        if (note != null && now >= noteUntil) {
            note = null;
            changed = true;
        }
        for (Map.Entry<String, Timer> e : new ArrayList<>(timers.entrySet())) {
            if (now >= e.getValue().at() && timers.remove(e.getKey(), e.getValue())) {
                e.getValue().run().run();
                changed = true;
            }
        }
        if (changed) {
            host.changed();
        }
    }

    // --- Outils -------------------------------------------------------------------------------------------------

    final void toast(Component text) {
        note = text;
        noteUntil = host.millis() + NOTE_MS;
    }

    final void ask(Component title, Component text, Choice... choices) {
        ask = new Ask(title, text, List.of(choices));
    }

    final void alert(Component title, Component text) {
        ask(title, text, new Choice(tr("ok"), null));
    }

    final boolean asking() {
        return ask != null;
    }

    /** Une attente par nom : la précédente de ce nom tombe. */
    final void expect(String name, long after, Runnable run) {
        timers.put(name, new Timer(host.millis() + after, run));
    }

    final void done(String name) {
        timers.remove(name);
    }

    static Component tr(String key, Object... args) {
        return Component.translatable(KEY + key, args);
    }

    /** Les refus qui ont leur phrase commune ({@code issue.<nom>}) ; tout autre se dit « Ça n’a pas marché. ». */
    static final Set<String> COMMON = Set.of("unknown", "price_changed", "not_enough", "no_room_for_change",
            "no_network", "too_fast", "no_session", "locked", "no_battery", "unknown_app", "invalid", "not_found",
            "no_number", "limit", "server_full");

    /**
     * Le refus d'une issue, comme la page : la phrase propre à l'appli ({@code prefix.issue}, si {@code own} la nomme),
     * sinon la phrase commune.
     */
    static Component refusal(String prefix, Set<String> own, Enum<?> issue, Object... args) {
        String name = issue.name().toLowerCase(Locale.ROOT);
        if (own.contains(name)) {
            return tr(prefix + "." + name, args);
        }
        return tr("issue." + (COMMON.contains(name) ? name : "other"));
    }

    /** « 04/12 03:21 », à l'heure du serveur. */
    final String when(long atMillis) {
        ZonedDateTime t = Instant.ofEpochMilli(Math.max(0L, atMillis))
                .atZone(ZoneOffset.ofTotalSeconds(host.zoneOffsetSeconds()));
        return String.format(Locale.ROOT, "%02d/%02d %02d:%02d", t.getDayOfMonth(), t.getMonthValue(), t.getHour(),
                t.getMinute());
    }
}
