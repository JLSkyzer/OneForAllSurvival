package dev.oneforallsurvival.dev;

import dev.oneforallsurvival.dev.AppelGameTests.Essai;
import dev.oneforallsurvival.dev.AppelGameTests.Paire;
import dev.oneforallsurvival.economy.Coin;
import dev.oneforallsurvival.economy.EconomyLedger;
import dev.oneforallsurvival.economy.EconomyRegistry;
import dev.oneforallsurvival.economy.MoneySink;
import dev.oneforallsurvival.economy.PlayerCoins;
import dev.oneforallsurvival.economy.Purse;
import dev.oneforallsurvival.phone.PhoneActionPacket;
import dev.oneforallsurvival.phone.PhoneConfig;
import dev.oneforallsurvival.phone.net.SimCard;
import dev.oneforallsurvival.phone.social.ModerationLog;
import dev.oneforallsurvival.phone.store.PhoneApps;
import dev.oneforallsurvival.phone.store.StoreApp;
import dev.oneforallsurvival.phone.store.StoreCatalog;
import dev.oneforallsurvival.phone.store.StoreService;
import dev.oneforallsurvival.phone.store.StoreService.Buy;
import java.util.EnumMap;
import java.util.UUID;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.BeforeBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/**
 * L'App Store côté serveur (lot T5, tâche 6), joué sur des joueurs d'essai : achat payé par l'inventaire puis par une
 * bourse, monnaie rendue ; chaque refus dans l'ordre sans rien prélever (prix changé, pièces insuffisantes, monnaie sans
 * place, sans réseau, identifiant inconnu) ; deux achats du même tic : un seul paiement ; deux copies du même
 * téléphone ; appli retirée du catalogue après achat ; frein ; commandes {@code /phone store}.
 *
 * <p>Lots : {@code telephone_store_a} (tout), {@code telephone_store_argent} (lit le registre global : seul dans son lot).
 */
@GameTestHolder("oneforallsurvival")
@PrefixGameTestTemplate(false)
public final class AppStoreGameTests {

    static final String LOT_A = "telephone_store_a";
    static final String LOT_ARGENT = "telephone_store_argent";
    /** Seuls dans leur lot : ils lisent ou vident tout le catalogue, que les essais d'un même lot se partagent. */
    static final String LOT_RETRAIT = "telephone_store_retrait";
    static final String LOT_COMMANDES = "telephone_store_commandes";
    private static final UUID EQUIPE = new UUID(7, 7);

    private AppStoreGameTests() {}

    @BeforeBatch(batch = LOT_A)
    public static void avantA(ServerLevel level) {
        monter(level);
    }

    @AfterBatch(batch = LOT_A)
    public static void apresA(ServerLevel level) {
        demonter(level);
    }

    @BeforeBatch(batch = LOT_ARGENT)
    public static void avantArgent(ServerLevel level) {
        monter(level);
    }

    @AfterBatch(batch = LOT_ARGENT)
    public static void apresArgent(ServerLevel level) {
        demonter(level);
    }

    @BeforeBatch(batch = LOT_RETRAIT)
    public static void avantRetrait(ServerLevel level) {
        monter(level);
    }

    @AfterBatch(batch = LOT_RETRAIT)
    public static void apresRetrait(ServerLevel level) {
        demonter(level);
    }

    @BeforeBatch(batch = LOT_COMMANDES)
    public static void avantCommandes(ServerLevel level) {
        monter(level);
    }

    @AfterBatch(batch = LOT_COMMANDES)
    public static void apresCommandes(ServerLevel level) {
        demonter(level);
    }

    static void monter(ServerLevel level) {
        StoreService.resetThrottles();
        for (StoreApp app : StoreApp.values()) {
            StoreCatalog.get(level.getServer()).withdraw(app);
        }
    }

    static void demonter(ServerLevel level) {
        AppelGameTests.apres();
        monter(level);
    }

    // ---------------------------------------------------------------------------------------------
    // Aides
    // ---------------------------------------------------------------------------------------------

    private static Paire paire(GameTestHelper helper, String prefixe) {
        return AppelGameTests.paire(helper, "st_" + prefixe);
    }

    private static MinecraftServer serveur(GameTestHelper helper) {
        return helper.getLevel().getServer();
    }

    private static int session(GameTestHelper helper, JoueurDeTest j) {
        return AppelPaquetsGameTests.session(helper, j);
    }

    private static void publier(GameTestHelper helper, StoreApp app, long prix) {
        helper.assertTrue(StoreService.publish(serveur(helper), app, prix, EQUIPE) != StoreService.Publish.BAD_PRICE,
                "publication de " + app);
    }

    private static UUID telephone(Paire p, JoueurDeTest j) {
        return EchoGameTests.telephone(j == p.m() ? p.phoneM() : p.phoneL());
    }

    /** Ce que le joueur porte, en cuivres (une pièce d'argent vaut 10 cuivres). */
    private static long avoir(JoueurDeTest j) {
        EnumMap<Coin, Long> held = PlayerCoins.held(j.joueur());
        return held.getOrDefault(Coin.COPPER, 0L) + 10L * held.getOrDefault(Coin.SILVER, 0L);
    }

    private static void donner(JoueurDeTest j, Coin coin, long n) {
        PlayerCoins.receiveLoose(j.joueur(), coin, n);
    }

    private static Buy acheter(GameTestHelper helper, JoueurDeTest j, String appli, long prix, Buy attendu,
            String quand) {
        Buy r = StoreService.buy(j.joueur(), session(helper, j), appli, prix);
        helper.assertTrue(r == attendu, quand + " : " + attendu + " attendu, vu " + r);
        return r;
    }

    private static void ouvrir(GameTestHelper helper, Paire p) {
        AppelPaquetsGameTests.deverrouille(helper, p.m());
        AppelPaquetsGameTests.deverrouille(helper, p.l());
    }

    private static boolean installee(GameTestHelper helper, Paire p, JoueurDeTest j, StoreApp app) {
        return PhoneApps.get(serveur(helper)).isInstalled(telephone(p, j), app);
    }

    private static long lignes(GameTestHelper helper, ModerationLog.Kind genre) {
        return ModerationLog.get(serveur(helper)).recent(ModerationLog.Family.STORE, 2_000).stream()
                .filter(l -> l.kind() == genre).count();
    }

    // ---------------------------------------------------------------------------------------------
    // Registre (lot à part)
    // ---------------------------------------------------------------------------------------------

    /** Payé par l'inventaire : monnaie rendue, installée, le prix au puits {@code APP_STORE}, une ligne au journal. */
    @GameTest(template = "test/plancher", batch = LOT_ARGENT, timeoutTicks = 400)
    public static void unAchatPayeParLInventaireRendLaMonnaieEtVaAuPuits(GameTestHelper helper) {
        Paire p = paire(helper, "arg");
        Essai essai = p.essai();
        helper.startSequence()
                .thenWaitUntil(() -> OmbreGameTests.enService(helper, essai))
                .thenExecute(() -> {
                    ouvrir(helper, p);
                    publier(helper, StoreApp.NOTES, 7);
                    donner(p.m(), Coin.SILVER, 1);
                    EconomyLedger registre = EconomyLedger.get(serveur(helper));
                    long avant = registre.totalDestroyed(MoneySink.APP_STORE);
                    long lignesAvant = lignes(helper, ModerationLog.Kind.PURCHASED);
                    acheter(helper, p.m(), "notes", 7, Buy.INSTALLED, "achat de Notes");
                    helper.assertTrue(avoir(p.m()) == 3, "monnaie rendue : 3 cuivres attendus, vu " + avoir(p.m()));
                    helper.assertTrue(installee(helper, p, p.m(), StoreApp.NOTES), "installée");
                    helper.assertTrue(registre.totalDestroyed(MoneySink.APP_STORE) - avant == 7,
                            "7 cuivres au puits APP_STORE");
                    helper.assertTrue(lignes(helper, ModerationLog.Kind.PURCHASED) == lignesAvant + 1,
                            "une ligne d'achat au journal");
                    essai.fermer();
                })
                .thenSucceed();
    }

    // ---------------------------------------------------------------------------------------------
    // Lot A
    // ---------------------------------------------------------------------------------------------

    /** Payé par une bourse : les bourses paient d'abord et rendent la monnaie dans la bourse. */
    @GameTest(template = "test/plancher", batch = LOT_A, timeoutTicks = 400)
    public static void unAchatPeutEtrePayeParUneBourse(GameTestHelper helper) {
        Paire p = paire(helper, "bou");
        Essai essai = p.essai();
        helper.startSequence()
                .thenWaitUntil(() -> OmbreGameTests.enService(helper, essai))
                .thenExecute(() -> {
                    ouvrir(helper, p);
                    publier(helper, StoreApp.MAP, 10);
                    ItemStack bourse = new ItemStack(EconomyRegistry.PURSE.get());
                    Purse.add(bourse, Coin.SILVER, 2);
                    p.m().joueur().getInventory().add(bourse);
                    acheter(helper, p.m(), "carte", 10, Buy.INSTALLED, "achat par la bourse");
                    helper.assertTrue(avoir(p.m()) == 10, "il reste 10 cuivres : " + avoir(p.m()));
                    helper.assertTrue(PlayerCoins.heldLoose(p.m().joueur()).isEmpty(),
                            "la bourse a payé et gardé la monnaie, l'inventaire n'a rien reçu");
                    essai.fermer();
                })
                .thenSucceed();
    }

    /**
     * Dans l'ordre, sans rien prélever : session périmée, identifiant inconnu, non publiée ou mal formé (même réponse),
     * prix changé, pièces insuffisantes, monnaie sans place, sans réseau ; puis l'achat réussit et le suivant est
     * {@code ALREADY} sans second paiement.
     */
    @GameTest(template = "test/plancher", batch = LOT_A, timeoutTicks = 400)
    public static void chaqueRefusSeFaitDansLOrdreSansRienPrelever(GameTestHelper helper) {
        Paire p = paire(helper, "ref");
        Essai essai = p.essai();
        helper.startSequence()
                .thenWaitUntil(() -> OmbreGameTests.enService(helper, essai))
                .thenExecute(() -> {
                    ouvrir(helper, p);
                    JoueurDeTest m = p.m();
                    publier(helper, StoreApp.MAP, 10);
                    int s = session(helper, m);
                    helper.assertTrue(StoreService.buy(m.joueur(), s + 1, "carte", 10) == Buy.NO_SESSION, "session périmée");
                    acheter(helper, m, "calculatrice", 10, Buy.UNKNOWN, "appli inconnue");
                    acheter(helper, m, "annonces", 10, Buy.UNKNOWN, "appli connue mais non publiée");
                    acheter(helper, m, "x".repeat(50), 10, Buy.UNKNOWN, "identifiant trop long");
                    acheter(helper, m, null, 10, Buy.UNKNOWN, "identifiant nul");
                    donner(m, Coin.COPPER, 5);
                    acheter(helper, m, "carte", 9, Buy.PRICE_CHANGED, "prix changé");
                    acheter(helper, m, "carte", 10, Buy.NOT_ENOUGH, "pièces insuffisantes");
                    helper.assertTrue(avoir(m) == 5, "rien retiré aux refus : " + avoir(m));
                    helper.assertTrue(PhoneApps.get(serveur(helper)).phones() == 0
                            || !installee(helper, p, m, StoreApp.MAP), "rien installé aux refus");
                    helper.assertTrue(essai.registre().setState(p.carteM().simId(), SimCard.State.SUSPENDED), "suspendue");
                    donner(m, Coin.COPPER, 20);
                    acheter(helper, m, "carte", 10, Buy.NO_NETWORK, "carte suspendue");
                    helper.assertTrue(avoir(m) == 25, "sans réseau, rien retiré : " + avoir(m));
                    helper.assertTrue(essai.registre().setState(p.carteM().simId(), SimCard.State.ACTIVE), "rendue");
                    acheter(helper, m, "Carte", 10, Buy.INSTALLED, "achat, casse ignorée");
                    helper.assertTrue(avoir(m) == 15, "10 cuivres payés : " + avoir(m));
                    acheter(helper, m, "carte", 10, Buy.ALREADY, "déjà installée");
                    helper.assertTrue(avoir(m) == 15, "ALREADY ne prélève rien : " + avoir(m));
                    essai.fermer();
                })
                .thenSucceed();
    }

    /** Inventaire plein et monnaie qui ne tient pas : refus, rien retiré (F7) ; avec une case libérée par le paiement : accepté. */
    @GameTest(template = "test/plancher", batch = LOT_A, timeoutTicks = 400)
    public static void sansPlacePourLaMonnaieOnRefuseSansRienRetirer(GameTestHelper helper) {
        Paire p = paire(helper, "pla");
        Essai essai = p.essai();
        helper.startSequence()
                .thenWaitUntil(() -> OmbreGameTests.enService(helper, essai))
                .thenExecute(() -> {
                    ouvrir(helper, p);
                    JoueurDeTest m = p.m();
                    publier(helper, StoreApp.NOTES, 7);
                    Inventory inv = m.joueur().getInventory();
                    int main = inv.selected;
                    int libre = (main + 1) % 9;
                    int mis = 0;
                    for (int i = 0; i < 36; i++) {
                        if (i != main && i != libre && inv.getItem(i).isEmpty()) {
                            inv.setItem(i, new ItemStack(Items.COBBLESTONE, 64));
                            mis++;
                        }
                    }
                    helper.assertTrue(mis >= 33, "témoin : inventaire rempli (" + mis + " cases)");
                    // Deux pièces d'argent dans la seule case libre : payer 7 en prend une, la monnaie (3 cuivres) n'a
                    // aucune case libre ; take seul la lâcherait au sol.
                    donner(m, Coin.SILVER, 2);
                    helper.assertTrue(avoir(m) == 20, "témoin : 20 cuivres portés : " + avoir(m));
                    acheter(helper, m, "notes", 7, Buy.NO_ROOM_FOR_CHANGE, "monnaie sans place");
                    helper.assertTrue(avoir(m) == 20, "rien retiré : " + avoir(m));
                    helper.assertTrue(!installee(helper, p, m, StoreApp.NOTES), "rien installé");
                    // Une pièce d'argent seule : la case se libère au paiement, la monnaie y entre.
                    PlayerCoins.removeLoose(m.joueur(), java.util.Map.of(Coin.SILVER, 1L));
                    acheter(helper, m, "notes", 7, Buy.INSTALLED, "la case libérée reçoit la monnaie");
                    helper.assertTrue(avoir(m) == 3, "3 cuivres rendus : " + avoir(m));
                    essai.fermer();
                })
                .thenSucceed();
    }

    /** Deux achats du même tic se traitent l'un après l'autre : un seul paiement, le second voit l'appli. */
    @GameTest(template = "test/plancher", batch = LOT_A, timeoutTicks = 400)
    public static void deuxAchatsDuMemeTicNeFontQuUnPaiement(GameTestHelper helper) {
        Paire p = paire(helper, "tic");
        Essai essai = p.essai();
        helper.startSequence()
                .thenWaitUntil(() -> OmbreGameTests.enService(helper, essai))
                .thenExecute(() -> {
                    ouvrir(helper, p);
                    publier(helper, StoreApp.NOTES, 7);
                    donner(p.m(), Coin.SILVER, 3);
                    int s = session(helper, p.m());
                    Buy a = StoreService.buy(p.m().joueur(), s, "notes", 7);
                    Buy b = StoreService.buy(p.m().joueur(), s, "notes", 7);
                    helper.assertTrue(a == Buy.INSTALLED && b == Buy.ALREADY, "INSTALLED puis ALREADY : " + a + ", " + b);
                    helper.assertTrue(avoir(p.m()) == 23, "un seul paiement : " + avoir(p.m()));
                    essai.fermer();
                })
                .thenSucceed();
    }

    /** Deux copies du même téléphone : la seconde voit l'appli, aucun second paiement ; {@code /phone reset} efface tout. */
    @GameTest(template = "test/plancher", batch = LOT_A, timeoutTicks = 400)
    public static void deuxCopiesPartagentLesApplisEtResetLesEfface(GameTestHelper helper) {
        Paire p = paire(helper, "cop");
        Essai essai = p.essai();
        helper.startSequence()
                .thenWaitUntil(() -> OmbreGameTests.enService(helper, essai))
                .thenExecute(() -> {
                    AppelPaquetsGameTests.deverrouille(helper, p.m());
                    publier(helper, StoreApp.NOTES, 7);
                    donner(p.m(), Coin.COPPER, 7);
                    acheter(helper, p.m(), "notes", 7, Buy.INSTALLED, "M achète");
                    p.l().joueur().setItemInHand(InteractionHand.MAIN_HAND, p.m().joueur().getMainHandItem().copy());
                    essai.placer(p.l(), AppelGameTests.A, 0);
                    AppelPaquetsGameTests.ouvrir(helper, p.l());
                    AppelPaquetsGameTests.ecran(helper, p.l(), PhoneActionPacket.Action.UNLOCK, AppelPaquetsGameTests.CODE);
                    donner(p.l(), Coin.COPPER, 7);
                    helper.assertTrue(StoreService.installed(p.l().joueur(), session(helper, p.l())).contains(StoreApp.NOTES),
                            "la copie voit l'appli");
                    acheter(helper, p.l(), "notes", 7, Buy.ALREADY, "la copie n'achète pas une seconde fois");
                    helper.assertTrue(avoir(p.l()) == 7, "aucun second paiement : " + avoir(p.l()));
                    int fait = serveur(helper).getCommands().performPrefixedCommand(
                            p.l().joueur().createCommandSourceStack().withPermission(4), "phone reset");
                    helper.assertTrue(fait == 1, "reset : " + fait);
                    PhoneApps apps = PhoneApps.get(serveur(helper));
                    UUID tel = telephone(p, p.m());
                    helper.assertTrue(!apps.isInstalled(tel, StoreApp.NOTES) && !apps.owned(tel, StoreApp.NOTES),
                            "reset efface applis et achats");
                    essai.fermer();
                })
                .thenSucceed();
    }

    /** Appli retirée après achat : reste installée ; désinstallée puis réinstallée : gratuit, même à un autre prix. */
    @GameTest(template = "test/plancher", batch = LOT_RETRAIT, timeoutTicks = 400)
    public static void uneAppliRetireeResteInstalleeEtSeReinstalleGratuitement(GameTestHelper helper) {
        Paire p = paire(helper, "ret");
        Essai essai = p.essai();
        helper.startSequence()
                .thenWaitUntil(() -> OmbreGameTests.enService(helper, essai))
                .thenExecute(() -> {
                    ouvrir(helper, p);
                    JoueurDeTest m = p.m();
                    publier(helper, StoreApp.ADS, 4);
                    donner(m, Coin.COPPER, 4);
                    acheter(helper, m, "annonces", 4, Buy.INSTALLED, "achat");
                    helper.assertTrue(StoreService.withdraw(serveur(helper), StoreApp.ADS, EQUIPE), "retirée du catalogue");
                    helper.assertTrue(installee(helper, p, m, StoreApp.ADS), "reste installée");
                    helper.assertTrue(StoreService.catalogue(m.joueur(), session(helper, m)).isEmpty(), "plus au catalogue");
                    helper.assertTrue(StoreService.uninstall(m.joueur(), session(helper, m), "annonces"), "désinstallée");
                    acheter(helper, m, "annonces", 4, Buy.UNKNOWN, "retirée : introuvable");
                    publier(helper, StoreApp.ADS, 99);
                    acheter(helper, m, "annonces", 99, Buy.INSTALLED, "réinstallation d'une appli payée");
                    helper.assertTrue(avoir(m) == 0, "aucune pièce prélevée : " + avoir(m));
                    var vue = StoreService.catalogue(m.joueur(), session(helper, m));
                    helper.assertTrue(vue.size() == 1 && vue.get(0).installed() && vue.get(0).owned(), "vue : installée, payée");
                    essai.fermer();
                })
                .thenSucceed();
    }

    /** Le frein des achats : {@code storeBuysPerMinute} tentatives, la suivante est refusée avant tout paiement. */
    @GameTest(template = "test/plancher", batch = LOT_A, timeoutTicks = 400)
    public static void leFreinDesAchatsRefuseLaTentativeSuivante(GameTestHelper helper) {
        Paire p = paire(helper, "fre");
        Essai essai = p.essai();
        helper.startSequence()
                .thenWaitUntil(() -> OmbreGameTests.enService(helper, essai))
                .thenExecute(() -> {
                    ouvrir(helper, p);
                    publier(helper, StoreApp.MAP, 10);
                    for (int i = 0; i < PhoneConfig.storeBuysPerMinute(); i++) {
                        acheter(helper, p.m(), "carte", 10, Buy.NOT_ENOUGH, "tentative " + (i + 1));
                    }
                    donner(p.m(), Coin.GOLD, 1);
                    long avant = avoir(p.m());
                    acheter(helper, p.m(), "carte", 10, Buy.TOO_FAST, "tentative de trop, même payable");
                    helper.assertTrue(avoir(p.m()) == avant, "rien prélevé au frein");
                    essai.fermer();
                })
                .thenSucceed();
    }

    /** {@code /phone store} : niveau 2 seulement, prix borné, appli connue ; chaque changement est au journal. */
    @GameTest(template = "test/plancher", batch = LOT_COMMANDES, timeoutTicks = 400)
    public static void leCatalogueSeGereParCommandeDeNiveauDeux(GameTestHelper helper) {
        Paire p = paire(helper, "cmd");
        Essai essai = p.essai();
        helper.startSequence()
                .thenWaitUntil(() -> OmbreGameTests.enService(helper, essai))
                .thenExecute(() -> {
                    MinecraftServer s = serveur(helper);
                    StoreCatalog catalogue = StoreCatalog.get(s);
                    for (int niveau = 0; niveau <= 1; niveau++) {
                        int r = s.getCommands().performPrefixedCommand(
                                p.m().joueur().createCommandSourceStack().withPermission(niveau),
                                "phone store publier notes 5");
                        helper.assertTrue(r == 0 && !catalogue.published(StoreApp.NOTES), "niveau " + niveau + " refusé");
                    }
                    var equipe = p.m().joueur().createCommandSourceStack().withPermission(2);
                    long lignes = lignes(helper, ModerationLog.Kind.PUBLISHED);
                    helper.assertTrue(s.getCommands().performPrefixedCommand(equipe, "phone store publier notes 0") == 0,
                            "prix 0 refusé");
                    helper.assertTrue(s.getCommands().performPrefixedCommand(equipe, "phone store publier notes 1000001") == 0,
                            "prix trop haut refusé");
                    helper.assertTrue(s.getCommands().performPrefixedCommand(equipe, "phone store publier calculatrice 5") == 0,
                            "appli inconnue refusée");
                    helper.assertTrue(!catalogue.published(StoreApp.NOTES), "rien écrit aux refus");
                    helper.assertTrue(s.getCommands().performPrefixedCommand(equipe, "phone store publier notes 5") == 1,
                            "publier");
                    helper.assertTrue(catalogue.price(StoreApp.NOTES).orElse(-1) == 5, "prix écrit");
                    helper.assertTrue(lignes(helper, ModerationLog.Kind.PUBLISHED) == lignes + 1, "une ligne au journal");
                    helper.assertTrue(s.getCommands().performPrefixedCommand(equipe, "phone store publier notes 8") == 1,
                            "changer le prix");
                    helper.assertTrue(s.getCommands().performPrefixedCommand(equipe, "phone store journal") >= 2, "journal");
                    helper.assertTrue(s.getCommands().performPrefixedCommand(equipe, "phone store retirer notes") == 1,
                            "retirer");
                    helper.assertTrue(!catalogue.published(StoreApp.NOTES), "retirée");
                    essai.fermer();
                })
                .thenSucceed();
    }
}
