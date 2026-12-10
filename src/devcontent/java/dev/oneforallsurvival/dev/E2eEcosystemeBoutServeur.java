package dev.oneforallsurvival.dev;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import dev.oneforallsurvival.phone.PhoneActionPacket;
import dev.oneforallsurvival.phone.PhoneHomeView;
import dev.oneforallsurvival.phone.PhoneItem;
import dev.oneforallsurvival.phone.PhoneService;
import dev.oneforallsurvival.phone.PhoneSession;
import dev.oneforallsurvival.phone.PhoneStatePacket;
import dev.oneforallsurvival.phone.echo.EchoBook;
import dev.oneforallsurvival.phone.echo.EchoPost;
import dev.oneforallsurvival.phone.echo.EchoService;
import dev.oneforallsurvival.phone.echo.PhoneEchoActionPacket;
import dev.oneforallsurvival.phone.echo.PhoneEchoStatePacket;
import dev.oneforallsurvival.phone.photo.PhoneMediaStatePacket;
import dev.oneforallsurvival.phone.photo.PhoneMediaUploadPacket;
import dev.oneforallsurvival.phone.photo.client.PhotoDownload;
import dev.oneforallsurvival.phone.shadow.PhoneShadowActionPacket;
import dev.oneforallsurvival.phone.shadow.PhoneShadowStatePacket;
import dev.oneforallsurvival.phone.net.PhoneSims;
import dev.oneforallsurvival.phone.store.PhoneStoreActionPacket;
import dev.oneforallsurvival.phone.store.PhoneStoreStatePacket;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import javax.imageio.ImageIO;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/**
 * Les commandes de console de l'essai de bout en bout pour Écho, Ombre et l'App Store (lot T5, tâche 14 ;
 * {@code e2etel echo|ombre|store}, niveau 4, développement seulement). Les gestes partent par les vrais paquets d'un
 * joueur simulé ({@link JoueurDeTest#envoyer}) et les réponses se lisent dans les octets reçus.
 *
 * <p>Les textes, pseudos et canal se composent ici à partir d'un mot d'essai : une réponse finit au journal du client,
 * elle ne porte ni texte, ni pseudo, ni nom de canal, ni UUID (identifiants coupés à huit caractères).
 */
final class E2eEcosystemeBoutServeur {

    private static final String CANAL = "quai-e2e";
    private static final String PSEUDO_A = "Corbeau";
    private static final String PSEUDO_B = "Hibou";
    private static final String AVIS_RETRAIT = EchoService.MESSAGE + "removed_notice";

    /** Les publications d'Écho nées pendant ce lancement, par mot d'essai : une retirée ne se retrouve plus au livre. */
    private static final Map<String, UUID> PUBLICATIONS = new HashMap<>();

    private E2eEcosystemeBoutServeur() {}

    // --------------------------------------------------------------------------------------------- arbres

    static LiteralArgumentBuilder<CommandSourceStack> noeudEcho() {
        return Commands.literal("echo")
                .then(E2eTelephoneServeur.cmd("publier", E2eEcosystemeBoutServeur::publier, mot("nom"), mot("code"),
                        mot("photo"), mot("mention")))
                .then(E2eTelephoneServeur.cmd("page", E2eEcosystemeBoutServeur::page, mot("nom"), mot("fil"), mot("code"),
                        mot("auteur")))
                .then(E2eTelephoneServeur.cmd("aimer", E2eEcosystemeBoutServeur::aimer, mot("nom"), mot("code")))
                .then(E2eTelephoneServeur.cmd("recu", E2eEcosystemeBoutServeur::recu, mot("nom"), mot("code")))
                .then(E2eTelephoneServeur.cmd("demander", E2eEcosystemeBoutServeur::demander, mot("nom"), mot("code"),
                        mot("genre")))
                .then(E2eTelephoneServeur.cmd("image", E2eEcosystemeBoutServeur::image, mot("nom"), mot("code"),
                        mot("sha")))
                .then(E2eTelephoneServeur.cmd("accueil", E2eEcosystemeBoutServeur::accueil, mot("nom")));
    }

    static LiteralArgumentBuilder<CommandSourceStack> noeudOmbre() {
        return Commands.literal("ombre")
                .then(E2eTelephoneServeur.cmd("pseudo", E2eEcosystemeBoutServeur::pseudo, mot("nom"), mot("lequel")))
                .then(E2eTelephoneServeur.cmd("rejoindre", E2eEcosystemeBoutServeur::rejoindre, mot("nom")))
                .then(E2eTelephoneServeur.cmd("envoyer", E2eEcosystemeBoutServeur::envoyer, mot("nom"), mot("code"),
                        mot("lecteur")))
                .then(E2eTelephoneServeur.cmd("lire", E2eEcosystemeBoutServeur::lire, mot("nom"), mot("auteur"),
                        mot("code")));
    }

    static LiteralArgumentBuilder<CommandSourceStack> noeudStore() {
        return Commands.literal("store")
                .then(E2eTelephoneServeur.cmd("catalogue", E2eEcosystemeBoutServeur::catalogue, mot("nom")))
                .then(E2eTelephoneServeur.cmd("acheter", E2eEcosystemeBoutServeur::acheter, mot("nom"), mot("appli"),
                        entier("prix")))
                .then(E2eTelephoneServeur.cmd("double", E2eEcosystemeBoutServeur::doubleAchat, mot("nom"), mot("appli"),
                        entier("prix"), E2eTelephoneServeur.booleen("liberer")))
                .then(E2eTelephoneServeur.cmd("note", E2eEcosystemeBoutServeur::note, mot("nom"), mot("code")))
                .then(E2eTelephoneServeur.cmd("notes", E2eEcosystemeBoutServeur::notes, mot("nom")))
                .then(E2eTelephoneServeur.cmd("accueil", E2eEcosystemeBoutServeur::accueil, mot("nom")))
                .then(E2eTelephoneServeur.cmd("devcarte", E2eEcosystemeBoutServeur::devcarte, mot("nom")));
    }

    private static com.mojang.brigadier.builder.RequiredArgumentBuilder<CommandSourceStack, String> mot(String nom) {
        return E2eTelephoneServeur.mot(nom);
    }

    private static com.mojang.brigadier.builder.RequiredArgumentBuilder<CommandSourceStack, Integer> entier(String nom) {
        return Commands.argument(nom, IntegerArgumentType.integer(0, 1_000_000));
    }

    // --------------------------------------------------------------------------------------------- aides

    private static String arg(CommandContext<CommandSourceStack> ctx, String nom) {
        return StringArgumentType.getString(ctx, nom);
    }

    private static int dire(CommandContext<CommandSourceStack> ctx, String texte) {
        return E2eTelephoneServeur.dire(ctx, texte);
    }

    /** Un joueur simulé avec une session ouverte et déverrouillée. */
    private record Pret(JoueurDeTest j, int session) {}

    private static Optional<Pret> pret(String nom) {
        Optional<JoueurDeTest> j = E2eTelephoneServeur.present(nom);
        Optional<PhoneSession> s = j.flatMap(x -> E2eTelephoneServeur.session(x.joueur()));
        return s.isEmpty() ? Optional.empty() : Optional.of(new Pret(j.get(), s.get().id()));
    }

    /** Un geste du client, frein du téléphone oublié avant (les gestes d'une commande se suivent dans le même tic). */
    private static void geste(Pret p, Object paquet) {
        E2eTelephoneServeur.sansFrein(p.j().uuid());
        p.j().envoyer(paquet);
    }

    private static String huit(UUID id) {
        return id == null ? "-" : id.toString().substring(0, 8);
    }

    private static String sha(byte[] octets) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(octets)).substring(0, 16);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private static String liste(List<String> l) {
        return "[" + String.join(";", l) + "]";
    }

    private static Optional<PhoneHomeView> vueAccueil(JoueurDeTest j) {
        j.etatsTelephoneRecus();
        PhoneService.refresh(j.joueur());
        List<PhoneStatePacket> recus = j.etatsTelephoneRecus();
        return recus.isEmpty() ? Optional.empty() : Optional.of(recus.get(recus.size() - 1).home());
    }

    private static int accueil(CommandContext<CommandSourceStack> ctx) {
        Optional<Pret> p = pret(arg(ctx, "nom"));
        Optional<PhoneHomeView> v = p.flatMap(x -> vueAccueil(x.j()));
        if (v.isEmpty()) {
            return dire(ctx, "ACCUEIL absent=true");
        }
        return dire(ctx, "ACCUEIL applis=" + liste(v.get().apps().stream().map(a -> a.id()).sorted().toList())
                + " echoNonVues=" + v.get().echoUnread() + " ombreNeuf=" + v.get().shadowNew());
    }

    // --------------------------------------------------------------------------------------------- Écho

    private static String texteEcho(String code, String mention) {
        return "Essai e2e " + code + ("-".equals(mention) ? "" : " @" + mention);
    }

    private static Optional<EchoPost> publication(MinecraftServer serveur, String code) {
        EchoBook livre = EchoBook.get(serveur);
        UUID id = PUBLICATIONS.get(code);
        if (id != null) {
            return livre.get(id);
        }
        String debut = "Essai e2e " + code;
        return livre.all().stream().filter(p -> p.text().equals(debut) || p.text().startsWith(debut + " @")).findFirst();
    }

    private static List<PhoneEchoStatePacket.Body> echo(JoueurDeTest j) {
        return j.etatsEchoRecus().stream().map(PhoneEchoStatePacket::body).toList();
    }

    private static int publier(CommandContext<CommandSourceStack> ctx) {
        String nom = arg(ctx, "nom");
        String code = arg(ctx, "code");
        String mention = arg(ctx, "mention");
        Optional<Pret> p = pret(nom);
        if (p.isEmpty()) {
            return dire(ctx, "ECHO_PUBLIER issue=ABSENT");
        }
        Optional<JoueurDeTest> vise = E2eTelephoneServeur.present(mention);
        vise.ifPresent(j -> {
            j.etatsEchoRecus();
            j.composantsRecus();
        });
        echo(p.get().j());
        UUID photo = "-".equals(arg(ctx, "photo")) ? null : UUID.fromString(arg(ctx, "photo"));
        geste(p.get(), PhoneEchoActionPacket.post(p.get().session(), texteEcho(code, mention), photo, false));
        List<PhoneEchoStatePacket.Outcome> issues = echo(p.get().j()).stream()
                .filter(PhoneEchoStatePacket.Outcome.class::isInstance).map(PhoneEchoStatePacket.Outcome.class::cast).toList();
        if (issues.size() != 1) {
            return dire(ctx, "ECHO_PUBLIER issue=- recues=" + issues.size());
        }
        PhoneEchoStatePacket.Outcome o = issues.get(0);
        if (o.post() != null) {
            PUBLICATIONS.put(code, o.post());
        }
        List<String> pastilles = vise.map(j -> echo(j).stream().filter(PhoneEchoStatePacket.Badge.class::isInstance)
                .map(b -> Integer.toString(((PhoneEchoStatePacket.Badge) b).unread())).toList()).orElse(List.of());
        return dire(ctx, "ECHO_PUBLIER issue=" + o.issue() + " id=" + huit(o.post()) + " vue=" + o.view().size()
                + " photo=" + (!o.view().isEmpty() && o.view().get(0).photo() != null) + " pastilles=" + liste(pastilles));
    }

    private static int page(CommandContext<CommandSourceStack> ctx) {
        MinecraftServer serveur = ctx.getSource().getServer();
        Optional<Pret> p = pret(arg(ctx, "nom"));
        if (p.isEmpty()) {
            return dire(ctx, "ECHO_PAGE issue=ABSENT");
        }
        echo(p.get().j());
        p.get().j().envoyer(PhoneEchoActionPacket.page(p.get().session(),
                EchoService.Feed.valueOf(arg(ctx, "fil")), null));
        List<PhoneEchoStatePacket.Page> pages = echo(p.get().j()).stream()
                .filter(PhoneEchoStatePacket.Page.class::isInstance).map(PhoneEchoStatePacket.Page.class::cast).toList();
        if (pages.size() != 1) {
            return dire(ctx, "ECHO_PAGE issue=- recues=" + pages.size());
        }
        PhoneEchoStatePacket.Page page = pages.get(0);
        String code = arg(ctx, "code");
        String auteur = arg(ctx, "auteur");
        UUID id = publication(serveur, code).map(EchoPost::id).orElse(null);
        PhoneEchoStatePacket.Post vue = page.posts().stream().filter(v -> v.id().equals(id)).findFirst().orElse(null);
        // {@code n} compte les publications des joueurs : la mairie publie d'elle-même (nomination d'un maire, taxes), ses
        // publications vérifiées sont comptées à part.
        long officielles = page.posts().stream().filter(PhoneEchoStatePacket.Post::verified).count();
        String base = "ECHO_PAGE issue=" + page.issue() + " n=" + (page.posts().size() - officielles) + " officielles="
                + officielles + " nonVues=" + page.unread()
                + " presente=" + (vue != null);
        if (vue == null) {
            return dire(ctx, base);
        }
        return dire(ctx, base + " photo=" + (vue.photo() != null) + " vignette=" + vue.thumb() + " jaime=" + vue.likes()
                + " aimee=" + vue.likedByMe() + " mienne=" + vue.mine() + " nomOk=" + vue.name().equals(auteur)
                + " texteOk=" + vue.text().startsWith("Essai e2e " + code) + " minute=" + (vue.atMinute() % 60_000L == 0));
    }

    private static int aimer(CommandContext<CommandSourceStack> ctx) {
        Optional<Pret> p = pret(arg(ctx, "nom"));
        Optional<EchoPost> post = publication(ctx.getSource().getServer(), arg(ctx, "code"));
        if (p.isEmpty() || post.isEmpty()) {
            return dire(ctx, "ECHO_AIMER issue=ABSENT");
        }
        echo(p.get().j());
        geste(p.get(), PhoneEchoActionPacket.like(p.get().session(), post.get().id()));
        List<PhoneEchoStatePacket.Outcome> issues = echo(p.get().j()).stream()
                .filter(PhoneEchoStatePacket.Outcome.class::isInstance).map(PhoneEchoStatePacket.Outcome.class::cast).toList();
        if (issues.size() != 1) {
            return dire(ctx, "ECHO_AIMER issue=- recues=" + issues.size());
        }
        PhoneEchoStatePacket.Outcome o = issues.get(0);
        return dire(ctx, "ECHO_AIMER issue=" + o.issue() + " jaime=" + (o.view().isEmpty() ? -1 : o.view().get(0).likes())
                + " aimee=" + (!o.view().isEmpty() && o.view().get(0).likedByMe()));
    }

    /** Ce que {@code nom} a reçu depuis la dernière lecture au sujet de la publication {@code code}. */
    private static int recu(CommandContext<CommandSourceStack> ctx) {
        Optional<JoueurDeTest> j = E2eTelephoneServeur.present(arg(ctx, "nom"));
        if (j.isEmpty()) {
            return dire(ctx, "ECHO_RECU absent=true");
        }
        UUID id = PUBLICATIONS.get(arg(ctx, "code"));
        long retirees = echo(j.get()).stream().filter(b -> b instanceof PhoneEchoStatePacket.Removed r && r.post().equals(id))
                .count();
        long avis = j.get().composantsRecus().stream().filter(c -> estAvis(c)).count();
        return dire(ctx, "ECHO_RECU retraits=" + retirees + " avis=" + avis);
    }

    private static boolean estAvis(Component c) {
        return c.getContents() instanceof TranslatableContents t && t.getKey().equals(AVIS_RETRAIT);
    }

    /** Demande la vignette ({@code genre} = vignette) ou l'image entière de la photo de la publication {@code code}. */
    private static int demander(CommandContext<CommandSourceStack> ctx) {
        Optional<Pret> p = pret(arg(ctx, "nom"));
        Optional<EchoPost> post = publication(ctx.getSource().getServer(), arg(ctx, "code"));
        if (p.isEmpty() || post.isEmpty() || post.get().photo() == null) {
            return dire(ctx, "ECHO_DEMANDER demande=false");
        }
        p.get().j().etatsMediaRecus();
        RECUS.remove(arg(ctx, "nom"));
        geste(p.get(), "vignette".equals(arg(ctx, "genre"))
                ? PhoneMediaUploadPacket.fetchThumb(p.get().session(), post.get().photo())
                : PhoneMediaUploadPacket.fetch(p.get().session(), post.get().photo()));
        return dire(ctx, "ECHO_DEMANDER demande=true");
    }

    private static final Map<String, List<PhoneMediaStatePacket>> RECUS = new HashMap<>();

    /** L'image reçue depuis {@code demander} : morceaux, octets, largeur, et comparaison à l'empreinte de l'original. */
    private static int image(CommandContext<CommandSourceStack> ctx) {
        String nom = arg(ctx, "nom");
        Optional<JoueurDeTest> j = E2eTelephoneServeur.present(nom);
        Optional<EchoPost> post = publication(ctx.getSource().getServer(), arg(ctx, "code"));
        if (j.isEmpty() || post.isEmpty()) {
            return dire(ctx, "ECHO_IMAGE complet=false");
        }
        List<PhoneMediaStatePacket> recus = RECUS.computeIfAbsent(nom, n -> new ArrayList<>());
        recus.addAll(j.get().etatsMediaRecus());
        PhotoDownload telechargement = new PhotoDownload();
        int morceaux = 0;
        int vignettes = 0;
        int manquants = 0;
        for (PhoneMediaStatePacket m : recus) {
            if (!m.photo().equals(post.get().photo())) {
                continue;
            }
            if (m.kind() == PhoneMediaStatePacket.Kind.PART) {
                morceaux++;
                vignettes += m.thumb() ? 1 : 0;
                telechargement.accept(m.index(), m.total(), m.data());
            } else if (m.kind() == PhoneMediaStatePacket.Kind.MISSING) {
                manquants++;
            }
        }
        byte[] octets = telechargement.image();
        if (octets == null) {
            return dire(ctx, "ECHO_IMAGE complet=false morceaux=" + morceaux + " manquants=" + manquants);
        }
        int largeur = -1;
        try {
            var img = ImageIO.read(new ByteArrayInputStream(octets));
            largeur = img == null ? -1 : img.getWidth();
        } catch (IOException e) {
            largeur = -1;
        }
        return dire(ctx, "ECHO_IMAGE complet=true morceaux=" + morceaux + " vignettes=" + vignettes + " manquants=" + manquants
                + " octets=" + octets.length + " largeur=" + largeur + " identique=" + sha(octets).equals(arg(ctx, "sha"))
                + " sha=" + sha(octets));
    }

    // --------------------------------------------------------------------------------------------- Ombre

    private static List<PhoneShadowStatePacket.Body> ombre(JoueurDeTest j) {
        return j.etatsOmbreRecus().stream().map(PhoneShadowStatePacket::body).toList();
    }

    private static String issueOmbre(Pret p, Object paquet) {
        ombre(p.j());
        geste(p, paquet);
        List<PhoneShadowStatePacket.Body> recus = ombre(p.j());
        for (PhoneShadowStatePacket.Body b : recus) {
            if (b instanceof PhoneShadowStatePacket.Outcome o) {
                return o.issue().name();
            }
            // Le choix du pseudo répond par l'accueil à jour.
            if (b instanceof PhoneShadowStatePacket.Home h) {
                return h.issue().name();
            }
        }
        return "-";
    }

    private static String pseudoDe(String lequel) {
        return "A".equals(lequel) ? PSEUDO_A : PSEUDO_B;
    }

    private static int pseudo(CommandContext<CommandSourceStack> ctx) {
        Optional<Pret> p = pret(arg(ctx, "nom"));
        if (p.isEmpty()) {
            return dire(ctx, "OMBRE_PSEUDO issue=ABSENT");
        }
        return dire(ctx, "OMBRE_PSEUDO issue=" + issueOmbre(p.get(),
                PhoneShadowActionPacket.pseudo(p.get().session(), pseudoDe(arg(ctx, "lequel")))));
    }

    private static int rejoindre(CommandContext<CommandSourceStack> ctx) {
        Optional<Pret> p = pret(arg(ctx, "nom"));
        if (p.isEmpty()) {
            return dire(ctx, "OMBRE_REJOINDRE issue=ABSENT");
        }
        return dire(ctx, "OMBRE_REJOINDRE issue=" + issueOmbre(p.get(),
                PhoneShadowActionPacket.join(p.get().session(), CANAL)));
    }

    /** Envoie un message ; les états et octets d'Ombre du lecteur sont vidés avant, ses pastilles comptées après. */
    private static int envoyer(CommandContext<CommandSourceStack> ctx) {
        Optional<Pret> p = pret(arg(ctx, "nom"));
        Optional<Pret> lecteur = pret(arg(ctx, "lecteur"));
        if (p.isEmpty() || lecteur.isEmpty()) {
            return dire(ctx, "OMBRE_ENVOYER issue=ABSENT");
        }
        ombre(lecteur.get().j());
        lecteur.get().j().octetsOmbreRecus();
        String issue = issueOmbre(p.get(),
                PhoneShadowActionPacket.send(p.get().session(), CANAL, "Message e2e " + arg(ctx, "code")));
        long pastilles = ombre(lecteur.get().j()).stream().filter(PhoneShadowStatePacket.New.class::isInstance).count();
        boolean neuf = vueAccueil(lecteur.get().j()).map(PhoneHomeView::shadowNew).orElse(false);
        return dire(ctx, "OMBRE_ENVOYER issue=" + issue + " pastilles=" + pastilles + " accueilNeuf=" + neuf);
    }

    /**
     * {@code nom} lit l'accueil d'Ombre puis le canal ; tout ce qu'il a reçu d'Ombre depuis le dernier envoi est fouillé
     * à la recherche de l'UUID, du nom et du {@code phone_id} de l'auteur (octets et texte).
     */
    private static int lire(CommandContext<CommandSourceStack> ctx) {
        Optional<Pret> p = pret(arg(ctx, "nom"));
        Optional<ServerPlayer> auteur = E2eTelephoneServeur.joueur(ctx.getSource().getServer(), arg(ctx, "auteur"));
        Optional<UUID> phone = auteur.flatMap(a -> PhoneItem.phoneId(a.getMainHandItem()));
        if (p.isEmpty() || phone.isEmpty()) {
            return dire(ctx, "OMBRE_LIRE issue=ABSENT");
        }
        ombre(p.get().j());
        p.get().j().envoyer(PhoneShadowActionPacket.home(p.get().session()));
        p.get().j().envoyer(PhoneShadowActionPacket.open(p.get().session(), CANAL, null));
        List<PhoneShadowStatePacket.Body> recus = ombre(p.get().j());
        PhoneShadowStatePacket.Home accueil = recus.stream().filter(PhoneShadowStatePacket.Home.class::isInstance)
                .map(PhoneShadowStatePacket.Home.class::cast).findFirst().orElse(null);
        PhoneShadowStatePacket.Channel fil = recus.stream().filter(PhoneShadowStatePacket.Channel.class::isInstance)
                .map(PhoneShadowStatePacket.Channel.class::cast).findFirst().orElse(null);
        if (accueil == null || fil == null) {
            return dire(ctx, "OMBRE_LIRE issue=- recus=" + recus.size());
        }
        String attendu = "Message e2e " + arg(ctx, "code");
        PhoneShadowStatePacket.Line ligne = fil.messages().stream().filter(m -> m.text().equals(attendu)).findFirst()
                .orElse(null);
        String lequel = PSEUDO_A.equals(accueil.pseudo()) ? PSEUDO_B : PSEUDO_A;
        ByteArrayOutputStream tout = new ByteArrayOutputStream();
        List<byte[]> octets = p.get().j().octetsOmbreRecus();
        octets.forEach(tout::writeBytes);
        byte[] flux = tout.toByteArray();
        ServerPlayer a = auteur.get();
        int fuites = 0;
        for (byte[] secret : List.of(binaire(a.getUUID()), texte(a.getUUID().toString()),
                texte(a.getUUID().toString().replace("-", "")), texte(a.getGameProfile().getName()), binaire(phone.get()),
                texte(phone.get().toString()), texte(phone.get().toString().replace("-", "")))) {
            fuites += contient(flux, secret) ? 1 : 0;
        }
        return dire(ctx, "OMBRE_LIRE issue=" + fil.issue() + " canaux=" + accueil.channels().size() + " pseudoOk="
                + !accueil.pseudo().isEmpty() + " n=" + fil.messages().size() + " present=" + (ligne != null)
                + " auteurOk=" + (ligne != null && ligne.pseudo().equals(lequel)) + " mien=" + (ligne != null && ligne.mine())
                + " minute=" + (ligne != null && ligne.atMinute() % 60_000L == 0) + " paquets=" + octets.size()
                + " octets=" + flux.length + " temoin=" + contient(flux, texte(attendu)) + " fuites=" + fuites);
    }

    private static byte[] binaire(UUID id) {
        return ByteBuffer.allocate(16).putLong(id.getMostSignificantBits()).putLong(id.getLeastSignificantBits()).array();
    }

    private static byte[] texte(String s) {
        return s.getBytes(StandardCharsets.UTF_8);
    }

    private static boolean contient(byte[] flux, byte[] motif) {
        for (int i = 0; i + motif.length <= flux.length; i++) {
            int k = 0;
            while (k < motif.length && flux[i + k] == motif[k]) {
                k++;
            }
            if (k == motif.length) {
                return true;
            }
        }
        return false;
    }

    // --------------------------------------------------------------------------------------------- App Store et Notes

    private static List<PhoneStoreStatePacket.Body> boutique(JoueurDeTest j) {
        return j.etatsStoreRecus().stream().map(PhoneStoreStatePacket::body).toList();
    }

    private static List<String> issues(List<PhoneStoreStatePacket.Body> recus) {
        return recus.stream().filter(PhoneStoreStatePacket.Outcome.class::isInstance)
                .map(b -> ((PhoneStoreStatePacket.Outcome) b).issue().name()).toList();
    }

    private static int catalogue(CommandContext<CommandSourceStack> ctx) {
        Optional<Pret> p = pret(arg(ctx, "nom"));
        if (p.isEmpty()) {
            return dire(ctx, "STORE_CATALOGUE issue=ABSENT");
        }
        boutique(p.get().j());
        p.get().j().envoyer(PhoneStoreActionPacket.catalogue(p.get().session()));
        PhoneStoreStatePacket.Catalogue c = boutique(p.get().j()).stream()
                .filter(PhoneStoreStatePacket.Catalogue.class::isInstance).map(PhoneStoreStatePacket.Catalogue.class::cast)
                .findFirst().orElse(null);
        if (c == null) {
            return dire(ctx, "STORE_CATALOGUE issue=-");
        }
        return dire(ctx, "STORE_CATALOGUE issue=" + c.issue() + " applis=" + liste(c.apps().stream()
                .map(a -> a.app().id() + ":" + a.price() + ":" + a.installed() + ":" + a.owned()).sorted().toList()));
    }

    private static int acheter(CommandContext<CommandSourceStack> ctx) {
        Optional<Pret> p = pret(arg(ctx, "nom"));
        if (p.isEmpty()) {
            return dire(ctx, "STORE_ACHAT issues=ABSENT");
        }
        boutique(p.get().j());
        geste(p.get(), PhoneStoreActionPacket.buy(p.get().session(), arg(ctx, "appli"),
                IntegerArgumentType.getInteger(ctx, "prix")));
        return dire(ctx, "STORE_ACHAT issues=" + liste(issues(boutique(p.get().j()))));
    }

    /** Deux paquets d'achat dans le même tic ; {@code liberer} : le frein du téléphone oublié entre les deux. */
    private static int doubleAchat(CommandContext<CommandSourceStack> ctx) {
        Optional<Pret> p = pret(arg(ctx, "nom"));
        if (p.isEmpty()) {
            return dire(ctx, "STORE_DOUBLE issues=ABSENT");
        }
        boolean liberer = com.mojang.brigadier.arguments.BoolArgumentType.getBool(ctx, "liberer");
        boutique(p.get().j());
        PhoneStoreActionPacket achat = PhoneStoreActionPacket.buy(p.get().session(), arg(ctx, "appli"),
                IntegerArgumentType.getInteger(ctx, "prix"));
        int tic = ctx.getSource().getServer().getTickCount();
        geste(p.get(), achat);
        if (liberer) {
            geste(p.get(), achat);
        } else {
            p.get().j().envoyer(achat);
        }
        return dire(ctx, "STORE_DOUBLE issues=" + liste(issues(boutique(p.get().j()))) + " memeTic="
                + (ctx.getSource().getServer().getTickCount() == tic));
    }

    private static int note(CommandContext<CommandSourceStack> ctx) {
        Optional<Pret> p = pret(arg(ctx, "nom"));
        if (p.isEmpty()) {
            return dire(ctx, "STORE_NOTE issues=ABSENT");
        }
        boutique(p.get().j());
        E2eTelephoneServeur.sansFrein(p.get().j().uuid());
        PhoneStoreActionPacket.notesSave(p.get().session(), null, "Note e2e " + arg(ctx, "code") + "\nseconde ligne")
                .forEach(p.get().j()::envoyer);
        return dire(ctx, "STORE_NOTE issues=" + liste(issues(boutique(p.get().j()))));
    }

    /** Les notes du téléphone, relues une à une par paquet : leur nombre, longueurs et empreintes, jamais le texte. */
    private static int notes(CommandContext<CommandSourceStack> ctx) {
        Optional<Pret> p = pret(arg(ctx, "nom"));
        if (p.isEmpty()) {
            return dire(ctx, "STORE_NOTES issue=ABSENT");
        }
        boutique(p.get().j());
        p.get().j().envoyer(PhoneStoreActionPacket.notesList(p.get().session()));
        PhoneStoreStatePacket.Notes liste = boutique(p.get().j()).stream()
                .filter(PhoneStoreStatePacket.Notes.class::isInstance).map(PhoneStoreStatePacket.Notes.class::cast)
                .findFirst().orElse(null);
        if (liste == null) {
            return dire(ctx, "STORE_NOTES issue=-");
        }
        List<String> lues = new ArrayList<>();
        for (PhoneStoreStatePacket.Summary s : liste.notes()) {
            p.get().j().envoyer(PhoneStoreActionPacket.notesOpen(p.get().session(), s.id()));
            for (PhoneStoreStatePacket.Body b : boutique(p.get().j())) {
                if (b instanceof PhoneStoreStatePacket.Note n && n.issue() == PhoneStoreStatePacket.Issue.OK) {
                    lues.add(n.text().length() + ":" + sha(texte(n.text())));
                }
            }
        }
        return dire(ctx, "STORE_NOTES issue=" + liste.issue() + " n=" + liste.notes().size() + " lues=" + liste(lues));
    }

    /** Le vrai client glisse dans le téléphone qu'il tient la première carte SIM de son inventaire. */
    private static int devcarte(CommandContext<CommandSourceStack> ctx) {
        ServerPlayer p = ctx.getSource().getServer().getPlayerList().getPlayerByName(arg(ctx, "nom"));
        if (p == null) {
            return dire(ctx, "STORE_DEVCARTE issue=ABSENT");
        }
        // La carte de Mairie que « remettre » vient de donner : Dev porte aussi des cartes des étapes d'avant, dont une
        // non reconnue dans une case plus basse (premier passage de la tâche 14 : « la première carte venue » refusée).
        int ou = PhoneSims.choices(p).stream()
                .filter(c -> c.validity() == PhoneSims.Validity.ACTIVE && c.operator().equals("Mairie"))
                .mapToInt(PhoneSims.SimChoice::slot)
                .max()
                .orElse(-1);
        if (ou < 0) {
            return dire(ctx, "STORE_DEVCARTE issue=PAS_DE_CARTE");
        }
        PhoneService.Outcome r = E2eTelephoneServeur.geste(p, PhoneActionPacket.Action.INSERT_SIM, Integer.toString(ou));
        return dire(ctx, "STORE_DEVCARTE issue=" + r + " validite=" + PhoneSims.check(p.server, p.getMainHandItem()));
    }
}
