package dev.oneforallsurvival.dev;

import dev.oneforallsurvival.dev.AppelGameTests.Essai;
import dev.oneforallsurvival.dev.AppelGameTests.Paire;
import dev.oneforallsurvival.economy.Coin;
import dev.oneforallsurvival.economy.TreasuryAccount;
import dev.oneforallsurvival.phone.PhoneActionPacket;
import dev.oneforallsurvival.phone.PhoneHomeView;
import dev.oneforallsurvival.phone.PhoneService;
import dev.oneforallsurvival.phone.PhoneStatePacket;
import dev.oneforallsurvival.phone.store.PhoneApps;
import dev.oneforallsurvival.phone.store.StoreApp;
import dev.oneforallsurvival.phone.store.StoreService;
import dev.oneforallsurvival.role.RoleBook;
import dev.oneforallsurvival.role.RoleSavedData;
import dev.oneforallsurvival.townhall.Announcements;
import dev.oneforallsurvival.townhall.TownRecord;
import dev.oneforallsurvival.townhall.TownTaxes;
import dev.oneforallsurvival.townhall.app.PhoneTownActionPacket;
import dev.oneforallsurvival.townhall.app.PhoneTownStatePacket;
import dev.oneforallsurvival.townhall.app.TownAppService;
import dev.oneforallsurvival.townhall.desk.DeskAction;
import dev.oneforallsurvival.townhall.desk.DeskTab;
import dev.oneforallsurvival.townhall.desk.TownDesk;
import dev.oneforallsurvival.townhall.desk.TownDeskActionPacket;
import dev.oneforallsurvival.townhall.desk.TownDeskView;
import java.util.EnumMap;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.BeforeBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/**
 * L'appli Mairie du téléphone (lot Maire M4, feature 109). Chaque essai nomme le maire, agit et rend le maire et les
 * comptes <b>dans le même tic</b> : les essais du lot ne se voient pas.
 */
@GameTestHolder("oneforallsurvival")
@PrefixGameTestTemplate(false)
public final class AppliMairieGameTests {

    static final String LOT = "maire_appli";
    private static final UUID EQUIPE = new UUID(7, 7);

    private AppliMairieGameTests() {}

    @BeforeBatch(batch = LOT)
    public static void avant(ServerLevel level) {
        AppStoreGameTests.monter(level);
        remettre(level);
    }

    @AfterBatch(batch = LOT)
    public static void apres(ServerLevel level) {
        remettre(level);
        AppStoreGameTests.demonter(level);
    }

    private static void remettre(ServerLevel level) {
        TownTaxes.get(level.getServer()).resetForTests();
        Announcements.get(level.getServer()).resetForTests();
    }

    // ---------------------------------------------------------------------------------------------
    // Aides
    // ---------------------------------------------------------------------------------------------

    private static MinecraftServer serveur(GameTestHelper helper) {
        return helper.getLevel().getServer();
    }

    private static RoleBook livre(GameTestHelper helper) {
        return RoleSavedData.get(serveur(helper)).book();
    }

    /** Le maire du monde, le temps d'un bloc ; l'ancien est rendu, même si le bloc échoue. */
    private static void sousMaire(GameTestHelper helper, Runnable bloc) {
        Optional<UUID> avant = livre(helper).mayor();
        livre(helper).removeMayor();
        try {
            bloc.run();
        } finally {
            if (avant.isPresent()) {
                livre(helper).appointMayor(avant.get());
            } else {
                livre(helper).removeMayor();
            }
        }
    }

    private static void commande(GameTestHelper helper, String ligne) {
        serveur(helper).getCommands().performPrefixedCommand(serveur(helper).createCommandSourceStack(), ligne);
    }

    private static void nommer(GameTestHelper helper, JoueurDeTest j) {
        commande(helper, "role mayor set @a[name=" + j.joueur().getGameProfile().getName() + "] essai de l'appli");
        helper.assertTrue(livre(helper).isMayor(j.uuid()), "la commande a nommé le maire");
    }

    private static int session(GameTestHelper helper, JoueurDeTest j) {
        return AppelPaquetsGameTests.session(helper, j);
    }

    private static UUID telephone(Paire p, JoueurDeTest j) {
        return EchoGameTests.telephone(j == p.m() ? p.phoneM() : p.phoneL());
    }

    private static PhoneHomeView accueil(GameTestHelper helper, JoueurDeTest j, String quand) {
        List<PhoneStatePacket> recus = j.etatsTelephoneRecus();
        helper.assertTrue(!recus.isEmpty(), quand + " : aucun état du téléphone reçu");
        return recus.get(recus.size() - 1).home();
    }

    private static void avion(GameTestHelper helper, JoueurDeTest j, boolean actif) {
        AppelPaquetsGameTests.oublierFrein(helper, j.uuid());
        PhoneService.act(j.joueur(), new PhoneActionPacket(session(helper, j), PhoneActionPacket.Action.AIRPLANE, "",
                "", actif));
    }

    private static PhoneTownStatePacket demander(GameTestHelper helper, JoueurDeTest j, DeskTab onglet) {
        return TownAppService.handle(j.joueur(), session(helper, j), TownDeskActionPacket.ask(onglet, 0, ""));
    }

    private static PhoneTownStatePacket agir(GameTestHelper helper, JoueurDeTest j, DeskTab onglet, DeskAction geste,
            String cible, long valeur, String texte, String motif) {
        AppelPaquetsGameTests.oublierFrein(helper, j.uuid());
        return TownAppService.handle(j.joueur(), session(helper, j),
                new TownDeskActionPacket(onglet.ordinal(), 0, geste, cible, valeur, texte, motif));
    }

    private static void issue(GameTestHelper helper, PhoneTownStatePacket r, PhoneTownStatePacket.Issue attendue,
            String quand) {
        helper.assertTrue(r.issue() == attendue, quand + " : " + attendue + " attendu, vu " + r.issue());
    }

    private static void rendu(GameTestHelper helper, PhoneTownStatePacket r, TownDesk.Result attendu, String quand) {
        issue(helper, r, PhoneTownStatePacket.Issue.OK, quand);
        helper.assertTrue(r.desk().last() == attendu, quand + " : " + attendu + " attendu, vu " + r.desk().last());
    }

    // ---------------------------------------------------------------------------------------------
    // Essais
    // ---------------------------------------------------------------------------------------------

    /** Posée chez le maire à sa nomination, sans rien écrire ni pouvoir la désinstaller ; partie avec le grade. */
    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 400)
    public static void lAppliArriveEtPartAvecLeGrade(GameTestHelper helper) {
        Paire p = AppelGameTests.paire(helper, "am_g");
        Essai essai = p.essai();
        helper.startSequence()
                .thenWaitUntil(() -> OmbreGameTests.enService(helper, essai))
                .thenExecute(() -> sousMaire(helper, () -> {
                    AppelPaquetsGameTests.deverrouille(helper, p.m());
                    PhoneApps applis = PhoneApps.get(serveur(helper));
                    issue(helper, demander(helper, p.m(), DeskTab.TAXES), PhoneTownStatePacket.Issue.UNKNOWN_APP,
                            "avant la nomination");
                    p.m().etatsTelephoneRecus();
                    nommer(helper, p.m());
                    PhoneHomeView a = accueil(helper, p.m(), "à la nomination");
                    helper.assertTrue(a.apps().contains(StoreApp.MAIRIE) && a.mayorApp(), "posée d'office : " + a);
                    helper.assertTrue(!applis.isInstalled(telephone(p, p.m()), StoreApp.MAIRIE), "rien d'écrit");
                    helper.assertTrue(!StoreService.uninstall(p.m().joueur(), session(helper, p.m()), "mairie"),
                            "l'appli du maire ne se désinstalle pas");
                    PhoneTownStatePacket lue = demander(helper, p.m(), DeskTab.TAXES);
                    issue(helper, lue, PhoneTownStatePacket.Issue.OK, "le maire ouvre l'appli");
                    helper.assertTrue(lue.write(), "le maire écrit");
                    p.m().etatsTelephoneRecus();
                    commande(helper, "role mayor remove");
                    PhoneHomeView apres = accueil(helper, p.m(), "au retrait du grade");
                    helper.assertTrue(!apres.apps().contains(StoreApp.MAIRIE) && !apres.mayorApp(), "partie : " + apres);
                    issue(helper, demander(helper, p.m(), DeskTab.TAXES), PhoneTownStatePacket.Issue.UNKNOWN_APP,
                            "après le retrait");
                    essai.fermer();
                }))
                .thenSucceed();
    }

    /**
     * Le citoyen l'a gratuite à l'App Store, en lecture : taux et registre lus, ni mouvements, ni Réseaux, et aucun
     * geste ne change quoi que ce soit.
     */
    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 400)
    public static void leCitoyenLitSansRienPouvoir(GameTestHelper helper) {
        Paire p = AppelGameTests.paire(helper, "am_c");
        Essai essai = p.essai();
        helper.startSequence()
                .thenWaitUntil(() -> OmbreGameTests.enService(helper, essai))
                .thenExecute(() -> sousMaire(helper, () -> {
                    AppelPaquetsGameTests.deverrouille(helper, p.l());
                    helper.assertTrue(StoreService.publish(serveur(helper), StoreApp.MAIRIE, 0, EQUIPE)
                            == StoreService.Publish.PUBLISHED, "publiée gratuite");
                    StoreService.Buy achat = StoreService.buy(p.l().joueur(), session(helper, p.l()), "mairie", 0);
                    helper.assertTrue(achat == StoreService.Buy.INSTALLED, "installée sans une pièce : " + achat);
                    TreasuryAccount tresor = TreasuryAccount.get(serveur(helper));
                    long seq = TownRecord.get(serveur(helper)).lastSeq();
                    PhoneTownStatePacket taxes = demander(helper, p.l(), DeskTab.TAXES);
                    issue(helper, taxes, PhoneTownStatePacket.Issue.OK, "taux lus");
                    helper.assertTrue(!taxes.write(), "en lecture");
                    helper.assertTrue(taxes.desk().view() instanceof TownDeskView.Taxes, "l'onglet Taxes");
                    PhoneTownStatePacket caisse = demander(helper, p.l(), DeskTab.TREASURY);
                    TownDeskView.Treasury vue = (TownDeskView.Treasury) caisse.desk().view();
                    helper.assertTrue(vue.moves().isEmpty() && vue.names().isEmpty(), "ni mouvements ni noms");
                    helper.assertTrue(caisse.balance() == BureauEssai.valeur(tresor.balance()), "le solde est lu");
                    issue(helper, demander(helper, p.l(), DeskTab.NETWORKS), PhoneTownStatePacket.Issue.NOT_ALLOWED,
                            "Réseaux fermé au lecteur");
                    rendu(helper, agir(helper, p.l(), DeskTab.TAXES, DeskAction.SALES_TAX, "", 9, "", "pour voir"),
                            TownDesk.Result.NOT_ALLOWED, "taxe par un lecteur");
                    rendu(helper, agir(helper, p.l(), DeskTab.ANNOUNCEMENTS, DeskAction.ANNOUNCE, "Faux", 0,
                            "Fausse annonce", ""), TownDesk.Result.NOT_ALLOWED, "annonce par un lecteur");
                    helper.assertTrue(TownTaxes.get(serveur(helper)).nextSalesPercent().isEmpty(), "taux inchangé");
                    helper.assertTrue(TownRecord.get(serveur(helper)).lastSeq() == seq, "registre inchangé");
                    helper.assertTrue(StoreService.uninstall(p.l().joueur(), session(helper, p.l()), "mairie"),
                            "la version lue se désinstalle");
                    essai.fermer();
                }))
                .thenSucceed();
    }

    /**
     * Le maire agit à distance comme au bureau : motif exigé, taux de demain noté, annonce publiée et registre écrit ;
     * aucune dépense, ni pour lui ni pour le bénéficiaire.
     */
    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 400)
    public static void leMaireGereMaisNeDepenseRien(GameTestHelper helper) {
        Paire p = AppelGameTests.paire(helper, "am_m");
        Essai essai = p.essai();
        helper.startSequence()
                .thenWaitUntil(() -> OmbreGameTests.enService(helper, essai))
                .thenExecute(() -> sousMaire(helper, () -> {
                    AppelPaquetsGameTests.deverrouille(helper, p.m());
                    nommer(helper, p.m());
                    TreasuryAccount tresor = TreasuryAccount.get(serveur(helper));
                    EnumMap<Coin, Long> avant = tresor.balance();
                    tresor.add(Coin.GOLD, 5);
                    try {
                        long solde = BureauEssai.valeur(tresor.balance());
                        rendu(helper, agir(helper, p.m(), DeskTab.TREASURY, DeskAction.PAY_PLAYER,
                                p.l().joueur().getGameProfile().getName(), 10, "", "un cadeau"),
                                TownDesk.Result.NOT_ALLOWED, "payer depuis le téléphone");
                        helper.assertTrue(BureauEssai.valeur(tresor.balance()) == solde, "trésor intact");
                        helper.assertTrue(BureauEssai.porte(p.l()) == 0, "rien reçu");
                        rendu(helper, agir(helper, p.m(), DeskTab.TAXES, DeskAction.SALES_TAX, "", 7, "", "  "),
                                TownDesk.Result.BAD_REASON, "sans motif");
                        long seq = TownRecord.get(serveur(helper)).lastSeq();
                        rendu(helper, agir(helper, p.m(), DeskTab.TAXES, DeskAction.SALES_TAX, "", 7, "",
                                "Budget des routes"), TownDesk.Result.DONE, "taxe");
                        helper.assertTrue(TownTaxes.get(serveur(helper)).nextSalesPercent().equals(Optional.of(7)),
                                "taux de demain");
                        helper.assertTrue(TownRecord.get(serveur(helper)).lastSeq() > seq, "au registre");
                        PhoneTownStatePacket annonce = agir(helper, p.m(), DeskTab.ANNOUNCEMENTS, DeskAction.ANNOUNCE,
                                "Marché", 0, "Samedi au port.", "");
                        rendu(helper, annonce, TownDesk.Result.DONE, "annonce à distance");
                        TownDeskView.Announcements vue = (TownDeskView.Announcements) annonce.desk().view();
                        helper.assertTrue(vue.notes().stream().anyMatch(n -> n.title().equals("Marché")),
                                "l'annonce est dans la liste");
                        issue(helper, demander(helper, p.m(), DeskTab.NETWORKS), PhoneTownStatePacket.Issue.OK,
                                "Réseaux ouvert au maire");
                    } finally {
                        for (Coin coin : Coin.values()) {
                            tresor.remove(coin, tresor.count(coin));
                            tresor.add(coin, avant.get(coin));
                        }
                        remettre(helper.getLevel());
                        commande(helper, "role mayor remove");
                        essai.fermer();
                    }
                }))
                .thenSucceed();
    }

    /**
     * Verrouillé, sans réseau, ou sur le téléphone d'un autre : rien à voir, ou lecture seule. Le paquet écrit par un
     * vrai client reçoit sa réponse sur le fil.
     */
    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 400)
    public static void lesPortesDeLAppli(GameTestHelper helper) {
        Paire p = AppelGameTests.paire(helper, "am_p");
        Essai essai = p.essai();
        helper.startSequence()
                .thenWaitUntil(() -> OmbreGameTests.enService(helper, essai))
                .thenExecute(() -> sousMaire(helper, () -> {
                    AppelPaquetsGameTests.deverrouille(helper, p.m());
                    AppelPaquetsGameTests.deverrouille(helper, p.l());
                    PhoneApps.get(serveur(helper)).install(telephone(p, p.l()), StoreApp.MAIRIE, true);
                    // Le citoyen devient maire : sur SON téléphone il écrit.
                    nommer(helper, p.l());
                    p.l().etatsMairieRecus();
                    AppelPaquetsGameTests.oublierFrein(helper, p.l().uuid());
                    p.l().envoyer(new PhoneTownActionPacket(session(helper, p.l()),
                            TownDeskActionPacket.ask(DeskTab.RECORD, 0, "")));
                    List<PhoneTownStatePacket> recus = p.l().etatsMairieRecus();
                    helper.assertTrue(recus.size() == 1 && recus.get(0).write(), "réponse sur le fil : " + recus);
                    helper.assertTrue(recus.get(0).desk().view() instanceof TownDeskView.Record, "le registre");
                    // Sur le téléphone de M, dans la main du maire : le téléphone n'est pas le sien.
                    commande(helper, "role mayor set @a[name=" + p.m().joueur().getGameProfile().getName() + "] essai");
                    avion(helper, p.m(), true);
                    issue(helper, demander(helper, p.m(), DeskTab.RECORD), PhoneTownStatePacket.Issue.NO_NETWORK,
                            "mode avion");
                    avion(helper, p.m(), false);
                    int ancienne = session(helper, p.m());
                    issue(helper, TownAppService.handle(p.m().joueur(), ancienne + 1000,
                            TownDeskActionPacket.ask(DeskTab.RECORD, 0, "")), PhoneTownStatePacket.Issue.NO_SESSION,
                            "session inventée");
                    AppelPaquetsGameTests.ecran(helper, p.m(), PhoneActionPacket.Action.LOCK, "");
                    issue(helper, demander(helper, p.m(), DeskTab.RECORD), PhoneTownStatePacket.Issue.LOCKED,
                            "verrouillé");
                    commande(helper, "role mayor remove");
                    essai.fermer();
                }))
                .thenSucceed();
    }
}
