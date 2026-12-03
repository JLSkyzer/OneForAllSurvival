package dev.oneforallsurvival.dev;

import dev.oneforallsurvival.dev.AppelGameTests.Essai;
import dev.oneforallsurvival.dev.AppelGameTests.Paire;
import dev.oneforallsurvival.economy.EconomyClock;
import dev.oneforallsurvival.phone.PhoneActionPacket;
import dev.oneforallsurvival.phone.PhoneConfig;
import dev.oneforallsurvival.phone.PhoneItem;
import dev.oneforallsurvival.phone.net.SimCard;
import dev.oneforallsurvival.phone.shadow.ShadowBook;
import dev.oneforallsurvival.phone.shadow.ShadowService;
import dev.oneforallsurvival.phone.shadow.ShadowService.Join;
import dev.oneforallsurvival.phone.shadow.ShadowService.Page;
import dev.oneforallsurvival.phone.shadow.ShadowService.Pseudo;
import dev.oneforallsurvival.phone.shadow.ShadowService.SendOutcome;
import dev.oneforallsurvival.phone.shadow.ShadowService.Status;
import dev.oneforallsurvival.phone.shadow.ShadowView;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.BeforeBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/**
 * Ombre côté serveur (lot T5, tâche 4), jouée sur deux opérateurs et des joueurs d'essai : un pseudo unique sans tenir
 * compte de la casse et jamais le nom d'un joueur connu, partagé par les copies d'un même téléphone et libéré par
 * {@code /phone reset} ; « Rejoindre » crée ou rejoint avec la même réponse, un canal ne se lit que par son nom exact ;
 * chaque refus dans l'ordre sans rien écrire, payer ni compter ; 100 FE par message à l'antenne de l'auteur ; frein,
 * plafond de canaux ; messages effacés à 24 heures pile et absents après relance.
 *
 * <p>Lots : {@code telephone_ombre_a} (pseudo, copies), {@code telephone_ombre_b} (refus, réponses identiques),
 * {@code telephone_ombre_horloge} (l'horloge de l'économie est fixée puis avancée : un seul essai, le lot l'est pour
 * lui seul). Chaque essai a ses joueurs, ses pseudos et ses canaux sous des noms propres. Dans les séquences, aucune
 * exception autre qu'une assertion (leçon du 2026-11-20).
 */
@GameTestHolder("oneforallsurvival")
@PrefixGameTestTemplate(false)
public final class OmbreGameTests {

    static final String LOT_A = "telephone_ombre_a";
    static final String LOT_B = "telephone_ombre_b";
    static final String LOT_HORLOGE = "telephone_ombre_horloge";
    private static final long H = 3_600_000L;

    private OmbreGameTests() {}

    // ---------------------------------------------------------------------------------------------
    // Montage des lots
    // ---------------------------------------------------------------------------------------------

    @BeforeBatch(batch = LOT_A)
    public static void avantA(ServerLevel level) {
        monter(level);
    }

    @AfterBatch(batch = LOT_A)
    public static void apresA(ServerLevel level) {
        demonter(level);
    }

    @BeforeBatch(batch = LOT_B)
    public static void avantB(ServerLevel level) {
        monter(level);
    }

    @AfterBatch(batch = LOT_B)
    public static void apresB(ServerLevel level) {
        demonter(level);
    }

    @BeforeBatch(batch = LOT_HORLOGE)
    public static void avantHorloge(ServerLevel level) {
        monter(level);
    }

    @AfterBatch(batch = LOT_HORLOGE)
    public static void apresHorloge(ServerLevel level) {
        EconomyClock.reset();
        demonter(level);
    }

    private static void monter(ServerLevel level) {
        ShadowService.resetThrottles();
        ShadowBook.get(level.getServer()).clear();
    }

    private static void demonter(ServerLevel level) {
        AppelGameTests.apres();
        ShadowBook.get(level.getServer()).clear();
        ShadowService.resetThrottles();
    }

    // ---------------------------------------------------------------------------------------------
    // Aides
    // ---------------------------------------------------------------------------------------------

    private static Paire paire(GameTestHelper helper, String prefixe) {
        return AppelGameTests.paire(helper, "om_" + prefixe);
    }

    private static MinecraftServer serveur(GameTestHelper helper) {
        return helper.getLevel().getServer();
    }

    private static ShadowBook livre(GameTestHelper helper) {
        return ShadowBook.get(serveur(helper));
    }

    private static int session(GameTestHelper helper, JoueurDeTest j) {
        return AppelPaquetsGameTests.session(helper, j);
    }

    private static void enService(GameTestHelper helper, Essai essai) {
        helper.assertTrue(essai.enService(AppelGameTests.A) && essai.enService(AppelGameTests.B), "antennes en service");
    }

    private static int reserve(Essai essai) {
        return essai.antenne(AppelGameTests.A).energy().getEnergyStored();
    }

    private static void pseudo(GameTestHelper helper, JoueurDeTest j, String nom) {
        Pseudo r = ShadowService.choosePseudo(j.joueur(), session(helper, j), nom);
        helper.assertTrue(r == Pseudo.OK, "pseudo " + nom + " : OK attendu, vu " + r);
    }

    private static void pseudoAttendu(GameTestHelper helper, JoueurDeTest j, String nom, Pseudo attendu, String quand) {
        Pseudo r = ShadowService.choosePseudo(j.joueur(), session(helper, j), nom);
        helper.assertTrue(r == attendu, quand + " : " + attendu + " attendu, vu " + r);
    }

    private static void rejoindre(GameTestHelper helper, JoueurDeTest j, String nom, Join attendu, String quand) {
        Join r = ShadowService.join(j.joueur(), session(helper, j), nom);
        helper.assertTrue(r == attendu, quand + " : " + attendu + " attendu, vu " + r);
    }

    private static UUID ecrire(GameTestHelper helper, JoueurDeTest j, String canal, String texte, SendOutcome attendu,
            String quand) {
        ShadowService.Sent s = ShadowService.send(j.joueur(), session(helper, j), canal, texte);
        helper.assertTrue(s.outcome() == attendu, quand + " : " + attendu + " attendu, vu " + s.outcome());
        helper.assertTrue((s.outcome() == SendOutcome.SENT) == (s.id() != null), quand + " : identifiant incohérent");
        return s.id();
    }

    private static Page lire(JoueurDeTest j, int session, String canal) {
        return ShadowService.view(j.joueur(), session, canal, null);
    }

    private static UUID telephone(Paire p, JoueurDeTest j) {
        return EchoGameTests.telephone(j == p.m() ? p.phoneM() : p.phoneL());
    }

    /** Tout ce qu'une page porte, en un texte, pour y chercher un nom ou un identifiant. */
    private static String tout(Page page) {
        StringBuilder out = new StringBuilder(String.valueOf(page.status()));
        for (ShadowView v : page.messages()) {
            out.append('|').append(v.id()).append('|').append(v.pseudo()).append('|').append(v.text()).append('|')
                    .append(v.atMinute()).append('|').append(v.mine());
        }
        return out.toString();
    }

    // ---------------------------------------------------------------------------------------------
    // Lot A : pseudo, copies, remise à zéro
    // ---------------------------------------------------------------------------------------------

    /**
     * Deux téléphones ne prennent pas le même pseudo (casse comprise) ; le nom d'un joueur connu est refusé (tout nom,
     * toute casse) ; un téléphone n'en change pas ; une forme non permise est refusée sans rien écrire ; session
     * périmée refusée.
     */
    @GameTest(template = "test/plancher", batch = LOT_A, timeoutTicks = 400)
    public static void lePseudoEstUniqueSansCasseEtJamaisLeNomDUnJoueur(GameTestHelper helper) {
        Paire p = paire(helper, "pse");
        Essai essai = p.essai();
        helper.startSequence()
                .thenWaitUntil(() -> enService(helper, essai))
                .thenExecute(() -> {
                    AppelPaquetsGameTests.deverrouille(helper, p.m());
                    AppelPaquetsGameTests.deverrouille(helper, p.l());
                    int sm = session(helper, p.m());
                    String nomDeM = p.m().joueur().getGameProfile().getName();
                    helper.assertTrue(ShadowService.choosePseudo(p.m().joueur(), sm + 1, "Ana_X") == Pseudo.NO_SESSION,
                            "numéro de session périmé");
                    pseudoAttendu(helper, p.m(), "ab", Pseudo.INVALID, "deux caractères");
                    pseudoAttendu(helper, p.m(), "a b c", Pseudo.INVALID, "un espace au milieu");
                    pseudoAttendu(helper, p.m(), "x".repeat(17), Pseudo.INVALID, "dix-sept caractères");
                    pseudoAttendu(helper, p.m(), "Inès_x", Pseudo.INVALID, "un accent");
                    helper.assertTrue(livre(helper).pseudoOf(telephone(p, p.m())).isEmpty(), "aucun refus n'écrit");
                    pseudoAttendu(helper, p.m(), "Ana_X", Pseudo.OK, "premier pseudo");
                    pseudoAttendu(helper, p.m(), "Autre_nom", Pseudo.ALREADY_SET, "un téléphone n'en change pas");
                    helper.assertTrue(ShadowService.ownPseudo(p.m().joueur(), sm).filter("Ana_X"::equals).isPresent(),
                            "pseudo de M écrit comme choisi");
                    helper.assertTrue(ShadowService.ownPseudo(p.l().joueur(), session(helper, p.l())).isEmpty(),
                            "L n'en a pas");
                    ShadowBook.Pseudo enregistre = livre(helper).pseudoOf(telephone(p, p.m())).orElse(null);
                    helper.assertTrue(enregistre != null && enregistre.owner().equals(p.m().uuid())
                            && enregistre.ownerName().equals(nomDeM), "le livre sait qui l'a pris (équipe seulement)");
                    pseudoAttendu(helper, p.l(), "ana_x", Pseudo.TAKEN, "même pseudo, autre casse");
                    pseudoAttendu(helper, p.l(), nomDeM, Pseudo.PLAYER_NAME, "le nom d'un joueur connu");
                    pseudoAttendu(helper, p.l(), nomDeM.toUpperCase(java.util.Locale.ROOT), Pseudo.PLAYER_NAME,
                            "le nom d'un joueur connu, autre casse");
                    pseudoAttendu(helper, p.l(), "  ANA_X ", Pseudo.TAKEN, "espaces de bord ignorés");
                    pseudoAttendu(helper, p.l(), "Ana_Y", Pseudo.OK, "un pseudo libre");
                    essai.fermer();
                })
                .thenSucceed();
    }

    /** Le frein des essais de disponibilité : cinq par minute, le sixième est refusé sans rien écrire. */
    @GameTest(template = "test/plancher", batch = LOT_A, timeoutTicks = 400)
    public static void leSixiemeEssaiDePseudoEstFreine(GameTestHelper helper) {
        Paire p = paire(helper, "fre");
        Essai essai = p.essai();
        helper.startSequence()
                .thenWaitUntil(() -> enService(helper, essai))
                .thenExecute(() -> {
                    AppelPaquetsGameTests.deverrouille(helper, p.m());
                    AppelPaquetsGameTests.deverrouille(helper, p.l());
                    pseudo(helper, p.m(), "Frein_M");
                    for (int i = 0; i < PhoneConfig.shadowJoinsPerMinute(); i++) {
                        pseudoAttendu(helper, p.l(), "frein_m", Pseudo.TAKEN, "essai " + (i + 1));
                    }
                    pseudoAttendu(helper, p.l(), "Frein_L", Pseudo.TOO_FAST, "sixième essai, même libre");
                    helper.assertTrue(livre(helper).pseudoOf(telephone(p, p.l())).isEmpty(), "rien d'écrit au refus");
                    essai.fermer();
                })
                .thenSucceed();
    }

    /**
     * Deux copies du même téléphone (même {@code phone_id}) partagent le pseudo et les canaux : la copie de L, ouverte et
     * déverrouillée, voit le pseudo de M et les messages de M comme les siens ; elle ne peut pas en choisir un autre.
     * {@code /phone reset} libère le pseudo (reprenable) et retire le téléphone de ses canaux ; ses messages restent.
     */
    @GameTest(template = "test/plancher", batch = LOT_A, timeoutTicks = 400)
    public static void deuxCopiesPartagentLePseudoEtResetLeLibere(GameTestHelper helper) {
        Paire p = paire(helper, "cop");
        Essai essai = p.essai();
        UUID[] tel = new UUID[1];
        helper.startSequence()
                .thenWaitUntil(() -> enService(helper, essai))
                .thenExecute(() -> {
                    AppelPaquetsGameTests.deverrouille(helper, p.m());
                    tel[0] = telephone(p, p.m());
                    pseudo(helper, p.m(), "Copie_A");
                    rejoindre(helper, p.m(), "Canal copie", Join.JOINED, "M crée le canal");
                    ecrire(helper, p.m(), "Canal copie", "salut", SendOutcome.SENT, "M écrit");
                    // La copie : même phone_id dans la main de L, qui la déverrouille avec le code de M.
                    p.l().joueur().setItemInHand(InteractionHand.MAIN_HAND, p.m().joueur().getMainHandItem().copy());
                    essai.placer(p.l(), AppelGameTests.A, 0);
                    AppelPaquetsGameTests.ouvrir(helper, p.l());
                    AppelPaquetsGameTests.ecran(helper, p.l(), PhoneActionPacket.Action.UNLOCK, AppelPaquetsGameTests.CODE);
                    int sl = session(helper, p.l());
                    helper.assertTrue(ShadowService.ownPseudo(p.l().joueur(), sl).filter("Copie_A"::equals).isPresent(),
                            "la copie a le pseudo");
                    helper.assertTrue(ShadowService.joined(p.l().joueur(), sl).equals(List.of("Canal copie")),
                            "la copie a les canaux : " + ShadowService.joined(p.l().joueur(), sl));
                    Page page = lire(p.l(), sl, "canal COPIE");
                    helper.assertTrue(page.status() == Status.OK && page.messages().size() == 1
                            && page.messages().get(0).mine(), "la copie lit le message de M comme le sien : " + page.status());
                    pseudoAttendu(helper, p.l(), "Autre_A", Pseudo.ALREADY_SET, "la copie n'en change pas");
                    int fait = serveur(helper).getCommands().performPrefixedCommand(
                            p.l().joueur().createCommandSourceStack().withPermission(4), "phone reset");
                    helper.assertTrue(fait == 1, "reset : " + fait);
                    helper.assertTrue(livre(helper).pseudoOf(tel[0]).isEmpty() && !livre(helper).pseudoTaken("copie_a"),
                            "pseudo libéré");
                    helper.assertTrue(!livre(helper).isMember("canal copie", tel[0]), "plus membre du canal");
                    helper.assertTrue(livre(helper).messageCount("canal copie") == 1, "le message reste jusqu'à sa péremption");
                    essai.fermer();
                })
                .thenSucceed();
    }

    // ---------------------------------------------------------------------------------------------
    // Lot B : refus, réponses identiques, anonymat
    // ---------------------------------------------------------------------------------------------

    /**
     * Chaque refus, dans l'ordre, sans rien écrire, payer ni compter : sans pseudo, session périmée, nom mal formé, carte
     * suspendue, hors de portée, batterie vide ; puis texte vide, invisible, trop long, canal non rejoint. Six messages
     * passent (600 FE, une fois chacun), le septième est freiné.
     */
    @GameTest(template = "test/plancher", batch = LOT_B, timeoutTicks = 400)
    public static void chaqueRefusNEcritRienNePaieRienEtNeCompteRien(GameTestHelper helper) {
        Paire p = paire(helper, "ref");
        Essai essai = p.essai();
        String canal = "Refus-canal";
        helper.startSequence()
                .thenWaitUntil(() -> enService(helper, essai))
                .thenExecute(() -> {
                    AppelPaquetsGameTests.deverrouille(helper, p.m());
                    int s = session(helper, p.m());
                    UUID tel = telephone(p, p.m());
                    int fe = reserve(essai);
                    rejoindre(helper, p.m(), canal, Join.NO_PSEUDO, "sans pseudo");
                    ecrire(helper, p.m(), canal, "salut", SendOutcome.NO_PSEUDO, "écrire sans pseudo");
                    helper.assertTrue(lire(p.m(), s, canal).status() == Status.NO_PSEUDO, "lire sans pseudo");
                    pseudo(helper, p.m(), "Refus_M");
                    helper.assertTrue(ShadowService.join(p.m().joueur(), s + 1, canal) == Join.NO_SESSION, "session périmée");
                    rejoindre(helper, p.m(), "abc", Join.INVALID, "trois caractères");
                    rejoindre(helper, p.m(), "deux\nlignes", Join.INVALID, "deux lignes");
                    rejoindre(helper, p.m(), "x".repeat(33), Join.INVALID, "trente-trois caractères");
                    helper.assertTrue(essai.registre().setState(p.carteM().simId(), SimCard.State.SUSPENDED), "suspendue");
                    rejoindre(helper, p.m(), canal, Join.NO_NETWORK, "carte suspendue");
                    ecrire(helper, p.m(), canal, "salut", SendOutcome.NO_NETWORK, "écrire, carte suspendue");
                    helper.assertTrue(lire(p.m(), s, canal).status() == Status.NO_NETWORK, "lire, carte suspendue");
                    helper.assertTrue(essai.registre().setState(p.carteM().simId(), SimCard.State.ACTIVE), "rendue");
                    essai.placer(p.m(), AppelGameTests.A, 1_000);
                    rejoindre(helper, p.m(), canal, Join.NO_NETWORK, "hors de portée");
                    essai.placer(p.m(), AppelGameTests.A, 0);
                    int pleine = PhoneItem.stored(p.phoneM());
                    PhoneItem.store(p.phoneM(), 0);
                    rejoindre(helper, p.m(), canal, Join.NO_BATTERY, "batterie vide");
                    ecrire(helper, p.m(), canal, "salut", SendOutcome.NO_BATTERY, "écrire, batterie vide");
                    PhoneItem.store(p.phoneM(), pleine);
                    helper.assertTrue(livre(helper).joinedCount(tel) == 0 && !livre(helper).channelExists("refus-canal"),
                            "aucun refus ne crée de canal");
                    // Ces refus n'ont rien compté au frein : le « Rejoindre » valide passe.
                    rejoindre(helper, p.m(), canal, Join.JOINED, "enfin");
                    ecrire(helper, p.m(), canal, "   ", SendOutcome.EMPTY, "texte vide");
                    ecrire(helper, p.m(), canal, "" + (char) 0x200B + (char) 0x202E, SendOutcome.EMPTY, "que de l'invisible");
                    ecrire(helper, p.m(), canal, "x".repeat(PhoneConfig.shadowMaxText() + 1), SendOutcome.TOO_LONG,
                            "281 caractères");
                    ecrire(helper, p.m(), canal, "x".repeat(10_000), SendOutcome.TOO_LONG, "10 000 caractères");
                    ecrire(helper, p.m(), "Autre-canal", "salut", SendOutcome.NOT_MEMBER, "canal non rejoint");
                    ecrire(helper, p.m(), "ab", "salut", SendOutcome.NOT_MEMBER, "nom mal formé : même réponse");
                    helper.assertTrue(livre(helper).messageCount("refus-canal") == 0, "rien d'écrit");
                    helper.assertTrue(reserve(essai) == fe, "rien de payé : " + (fe - reserve(essai)));
                    for (int i = 1; i <= PhoneConfig.shadowMessagesPerMinute(); i++) {
                        ecrire(helper, p.m(), canal, "message " + i, SendOutcome.SENT, "message " + i);
                    }
                    ecrire(helper, p.m(), canal, "un de trop", SendOutcome.TOO_FAST, "septième message de la minute");
                    helper.assertTrue(livre(helper).messageCount("refus-canal") == 6, "six messages gardés");
                    int paye = fe - reserve(essai);
                    helper.assertTrue(paye == 6 * PhoneConfig.antennaMessageFe(),
                            "100 FE par message, une fois chacun, payé " + paye);
                    essai.fermer();
                })
                .thenSucceed();
    }

    /**
     * « Rejoindre » crée un canal inconnu et rejoint un canal existant avec la même réponse ; le nom se compare sans
     * casse ni espaces de bord, une lettre de moins est un autre canal ; un canal non rejoint et un canal qui n'existe
     * pas répondent pareil ; la page d'un lecteur porte le pseudo, le texte, l'heure à la minute et rien d'autre (ni UUID,
     * ni nom Minecraft, ni {@code phone_id}) ; chacun voit les siens.
     */
    @GameTest(template = "test/plancher", batch = LOT_B, timeoutTicks = 400)
    public static void rejoindreUnNomInconnuLeCreeAvecLaMemeReponseEtLesPagesSontAnonymes(GameTestHelper helper) {
        Paire p = paire(helper, "ano");
        Essai essai = p.essai();
        helper.startSequence()
                .thenWaitUntil(() -> enService(helper, essai))
                .thenExecute(() -> {
                    AppelPaquetsGameTests.deverrouille(helper, p.m());
                    AppelPaquetsGameTests.deverrouille(helper, p.l());
                    int sm = session(helper, p.m());
                    int sl = session(helper, p.l());
                    pseudo(helper, p.m(), "Ano_M");
                    pseudo(helper, p.l(), "Ano_L");
                    helper.assertTrue(!livre(helper).channelExists("quai-ano"), "le canal n'existe pas encore");
                    rejoindre(helper, p.m(), "Quai-Ano", Join.JOINED, "M crée");
                    rejoindre(helper, p.l(), "  quai-ANO ", Join.JOINED, "L rejoint un canal existant : même réponse");
                    rejoindre(helper, p.m(), "Quai-Ano", Join.JOINED, "M le rejoint encore : même réponse");
                    rejoindre(helper, p.l(), "Quai-An", Join.JOINED, "une lettre de moins : un canal neuf");
                    int avant = reserve(essai);
                    UUID envoye = ecrire(helper, p.m(), "QUAI-ano", "Bonjour tout le monde", SendOutcome.SENT, "M écrit");
                    helper.assertTrue(avant - reserve(essai) == PhoneConfig.antennaMessageFe(),
                            "100 FE une seule fois à l'antenne de M : " + (avant - reserve(essai)));
                    Page vuDeL = lire(p.l(), sl, "quai-ano");
                    helper.assertTrue(vuDeL.status() == Status.OK && vuDeL.messages().size() == 1, "L lit : " + vuDeL.status());
                    ShadowView v = vuDeL.messages().get(0);
                    helper.assertTrue(v.id().equals(envoye) && v.pseudo().equals("Ano_M")
                            && v.text().equals("Bonjour tout le monde") && !v.mine() && v.atMinute() % 60_000L == 0L,
                            "message de M vu par L : " + v);
                    Page vuDeM = lire(p.m(), sm, "Quai-Ano");
                    helper.assertTrue(vuDeM.messages().size() == 1 && vuDeM.messages().get(0).mine(), "M reconnaît le sien");
                    String lu = tout(vuDeL) + tout(vuDeM);
                    for (String secret : new String[] {p.m().uuid().toString(), p.l().uuid().toString(),
                            p.m().joueur().getGameProfile().getName(), telephone(p, p.m()).toString(),
                            telephone(p, p.l()).toString()}) {
                        helper.assertTrue(!lu.contains(secret), "une page ne porte ni UUID, ni nom, ni phone_id");
                    }
                    helper.assertTrue(lire(p.l(), sl, "Quai-An").status() == Status.OK
                            && lire(p.l(), sl, "Quai-An").messages().isEmpty(), "le canal neuf est vide");
                    Page nonRejoint = lire(p.m(), sm, "Quai-An");
                    Page inconnu = lire(p.m(), sm, "Canal-qui-n-existe-pas");
                    helper.assertTrue(nonRejoint.status() == Status.NOT_MEMBER && inconnu.status() == Status.NOT_MEMBER
                            && nonRejoint.messages().isEmpty() && inconnu.messages().isEmpty(),
                            "non rejoint et inexistant : même réponse");
                    helper.assertTrue(ShadowService.joined(p.l().joueur(), sl).equals(List.of("Quai-Ano", "Quai-An")),
                            "L ne voit que les siens, dans l'ordre : " + ShadowService.joined(p.l().joueur(), sl));
                    helper.assertTrue(ShadowService.joined(p.m().joueur(), sm).equals(List.of("Quai-Ano")), "M ne voit que le sien");
                    helper.assertTrue(ShadowService.leave(p.l().joueur(), sl, "QUAI-ANO"), "L quitte");
                    helper.assertTrue(lire(p.l(), sl, "Quai-Ano").status() == Status.NOT_MEMBER, "plus rien à lire");
                    helper.assertTrue(!ShadowService.leave(p.l().joueur(), sl, "Quai-Ano"), "quitter deux fois : rien");
                    essai.fermer();
                })
                .thenSucceed();
    }

    // ---------------------------------------------------------------------------------------------
    // Lot horloge : 24 heures, frein, plafond de canaux
    // ---------------------------------------------------------------------------------------------

    /**
     * Un message s'efface à 24 heures pile (et pas une milliseconde avant), même avant le balayage ; le livre relu après
     * relance ne le garde pas ; un canal sans membre ni message est oublié. Puis les freins : cinq « Rejoindre » par
     * minute (le sixième refusé, repris à la minute pile), vingt canaux par téléphone (le vingt et unième refusé, un canal
     * déjà rejoint répond encore {@code JOINED}).
     */
    @GameTest(template = "test/plancher", batch = LOT_HORLOGE, timeoutTicks = 600)
    public static void unMessageEffaceA24HeuresPileEtLesFreinsSuiventLHorloge(GameTestHelper helper) {
        Paire p = paire(helper, "hor");
        Essai essai = p.essai();
        AtomicLong t = new AtomicLong(EchoGameTests.quatorzeHeures());
        EconomyClock.setClock(t::get);
        long base = t.get();
        String canal = "Horloge-24";
        helper.startSequence()
                .thenWaitUntil(() -> enService(helper, essai))
                .thenExecute(() -> {
                    AppelPaquetsGameTests.deverrouille(helper, p.m());
                    int s = session(helper, p.m());
                    pseudo(helper, p.m(), "Horloge_M");
                    rejoindre(helper, p.m(), canal, Join.JOINED, "M crée");
                    ecrire(helper, p.m(), canal, "premier", SendOutcome.SENT, "à t0");
                    t.set(base + 23 * H);
                    ecrire(helper, p.m(), canal, "deuxième", SendOutcome.SENT, "à t0 + 23 h");
                    t.set(base + 24 * H - 1);
                    helper.assertTrue(ShadowService.sweep(serveur(helper)) == 0, "à 24 h moins une milliseconde : rien d'effacé");
                    helper.assertTrue(lire(p.m(), s, canal).messages().size() == 2, "deux messages lus");
                    t.set(base + 24 * H);
                    helper.assertTrue(lire(p.m(), s, canal).messages().size() == 1,
                            "à 24 h pile, le premier n'est plus lu, même avant le balayage");
                    helper.assertTrue(ShadowService.sweep(serveur(helper)) == 1, "le balayage efface le premier");
                    helper.assertTrue(livre(helper).messageCount("horloge-24") == 1, "un message gardé");
                    ShadowBook relu = ShadowBook.load(livre(helper).save(new CompoundTag()));
                    helper.assertTrue(relu.messageCount("horloge-24") == 1
                            && relu.latest("horloge-24", null, 10, m -> true).get(0).text().equals("deuxième"),
                            "après relance : le deuxième seulement");
                    t.set(base + 47 * H);
                    helper.assertTrue(ShadowService.sweep(serveur(helper)) == 1, "le deuxième à ses 24 h");
                    helper.assertTrue(livre(helper).channelExists("horloge-24"), "M en est encore membre");
                    helper.assertTrue(ShadowService.leave(p.m().joueur(), s, canal), "M quitte");
                    helper.assertTrue(!livre(helper).channelExists("horloge-24"), "sans membre ni message : oublié");
                    helper.assertTrue(ShadowBook.load(livre(helper).save(new CompoundTag())).messageCount() == 0,
                            "plus rien après relance");

                    // Frein : cinq essais par minute, repris à la minute pile.
                    t.set(base + 48 * H);
                    for (int i = 1; i <= PhoneConfig.shadowJoinsPerMinute(); i++) {
                        rejoindre(helper, p.m(), "Frein-canal-" + i, Join.JOINED, "essai " + i);
                    }
                    rejoindre(helper, p.m(), "Frein-canal-6", Join.TOO_FAST, "sixième essai de la minute");
                    helper.assertTrue(!livre(helper).channelExists("frein-canal-6"), "un essai freiné ne crée rien");
                    t.addAndGet(59_999L);
                    rejoindre(helper, p.m(), "Frein-canal-6", Join.TOO_FAST, "à 59,999 s");
                    t.addAndGet(1L);
                    rejoindre(helper, p.m(), "Frein-canal-6", Join.JOINED, "à la minute pile");

                    // Plafond de vingt canaux par téléphone (cinq essais par minute : on avance la minute).
                    int essais = 1;
                    for (int n = 7; n <= PhoneConfig.shadowChannelsPerPhone(); n++) {
                        if (essais == PhoneConfig.shadowJoinsPerMinute()) {
                            t.addAndGet(60_000L);
                            essais = 0;
                        }
                        essais++;
                        rejoindre(helper, p.m(), "Frein-canal-" + n, Join.JOINED, "canal " + n);
                    }
                    helper.assertTrue(livre(helper).joinedCount(telephone(p, p.m())) == PhoneConfig.shadowChannelsPerPhone(),
                            "vingt canaux : " + livre(helper).joinedCount(telephone(p, p.m())));
                    t.addAndGet(60_000L);
                    rejoindre(helper, p.m(), "Un-de-trop", Join.TOO_MANY, "vingt et unième");
                    helper.assertTrue(!livre(helper).channelExists("un-de-trop"), "un refus ne crée rien");
                    rejoindre(helper, p.m(), "frein-CANAL-3", Join.JOINED, "un canal déjà rejoint, même plein");
                    essai.fermer();
                })
                .thenSucceed();
    }
}
