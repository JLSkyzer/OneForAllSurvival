package dev.oneforallsurvival.dev;

import com.mojang.authlib.GameProfile;
import com.mojang.datafixers.util.Either;
import dev.oneforallsurvival.dev.AppelGameTests.Essai;
import dev.oneforallsurvival.dev.AppelGameTests.Paire;
import dev.oneforallsurvival.phone.PhoneConfig;
import dev.oneforallsurvival.phone.PhoneData;
import dev.oneforallsurvival.phone.PhoneActionPacket;
import dev.oneforallsurvival.phone.PhoneItem;
import dev.oneforallsurvival.phone.PhoneRegistry;
import dev.oneforallsurvival.phone.net.AntennaBlockEntity;
import dev.oneforallsurvival.phone.net.PhoneNetwork;
import dev.oneforallsurvival.phone.net.PhoneOperators;
import dev.oneforallsurvival.phone.net.RelayFailure;
import dev.oneforallsurvival.phone.net.RelayPlanner;
import dev.oneforallsurvival.phone.net.SimCard;
import dev.oneforallsurvival.phone.social.SocialGate;
import dev.oneforallsurvival.phone.social.SocialGate.Gate;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/**
 * La liaison montante et le contrôle commun des gestes sociaux (lot T5, tâche 1), joués sur deux opérateurs d'essai :
 * {@code PhoneNetwork.uplink} refuse dans l'ordre de {@code route} (avion, opérateur supprimé, carte suspendue, sans
 * signal) et rend {@code Route(a, a)}, qui ne paie qu'une fois ; {@code SocialGate} refuse un joueur simulé au nom d'un
 * ayant droit, le téléphone d'un autre en main, un écran verrouillé, une batterie vide et l'absence de réseau (seulement
 * quand le geste en demande). Aucune exception autre qu'une assertion dans une séquence (leçon du 2026-11-20).
 */
@GameTestHolder("oneforallsurvival")
@PrefixGameTestTemplate(false)
public final class LiaisonMontanteGameTests {

    static final String LOT = "telephone_t5_liaison";

    private LiaisonMontanteGameTests() {}

    @AfterBatch(batch = LOT)
    public static void apres(ServerLevel level) {
        AppelGameTests.apres();
    }

    // ---------------------------------------------------------------------------------------------
    // Aides
    // ---------------------------------------------------------------------------------------------

    private static void enService(GameTestHelper helper, Essai essai) {
        helper.assertTrue(essai.enService(AppelGameTests.A) && essai.enService(AppelGameTests.B), "antennes en service");
    }

    private static Either<RelayPlanner.Route, RelayFailure> liaison(Paire p, boolean avion) {
        return PhoneNetwork.uplink(p.essai().serveur(), p.m().joueur(), p.phoneM(), avion);
    }

    /** La liaison est refusée pour cette raison, et pas une autre. */
    private static void refusee(GameTestHelper helper, Either<RelayPlanner.Route, RelayFailure> r,
            RelayFailure.Reason attendue, String quand) {
        helper.assertTrue(r.right().isPresent(), quand + " : refus attendu (" + attendue + "), la liaison est ouverte");
        if (r.right().isPresent()) {
            helper.assertTrue(r.right().get().reason() == attendue,
                    quand + " : " + attendue + " attendu, vu " + r.right().get().reason());
        }
    }

    private static void avion(MinecraftServer srv, ItemStack phone, boolean on) {
        PhoneItem.phoneId(phone).ifPresent(phoneId -> {
            PhoneData data = PhoneData.get(srv);
            PhoneData.PhoneRecord r = data.record(phoneId);
            data.put(phoneId, new PhoneData.PhoneRecord(r.owner(), r.ownerName(), r.salt(), r.codeHash(),
                    r.failures(), r.lockedUntil(), r.lockoutLevel(), r.wallpaper(), on));
        });
    }

    private static int session(GameTestHelper helper, Paire p) {
        return AppelPaquetsGameTests.session(helper, p.m());
    }

    // ---------------------------------------------------------------------------------------------
    // uplink
    // ---------------------------------------------------------------------------------------------

    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 200)
    public static void uneLiaisonRefuseDansLOrdreDeRoute(GameTestHelper helper) {
        Paire p = AppelGameTests.paire(helper, "up_ordre");
        Essai essai = p.essai();
        PhoneOperators registre = essai.registre();
        helper.startSequence()
                .thenWaitUntil(() -> enService(helper, essai))
                .thenExecute(() -> {
                    // Ouverte d'abord : rien ne manque.
                    Either<RelayPlanner.Route, RelayFailure> libre = liaison(p, false);
                    helper.assertTrue(libre.left().isPresent(), "liaison ouverte au départ : " + libre.right());
                    // Tout manque à la fois : le mode avion passe en premier, puis la carte, puis le signal.
                    helper.assertTrue(registre.setState(p.carteM().simId(), SimCard.State.SUSPENDED), "carte suspendue");
                    essai.placer(p.m(), AppelGameTests.A, 1_000);
                    refusee(helper, liaison(p, true), RelayFailure.Reason.CALLER_AIRPLANE, "avion, carte et portée");
                    refusee(helper, liaison(p, false), RelayFailure.Reason.CALLER_SIM_INACTIVE, "carte suspendue");
                    helper.assertTrue(registre.setState(p.carteM().simId(), SimCard.State.ACTIVE), "carte rendue");
                    refusee(helper, liaison(p, false), RelayFailure.Reason.CALLER_NO_SIGNAL, "hors de portée");
                    essai.placer(p.m(), AppelGameTests.A, 0);
                    helper.assertTrue(liaison(p, false).left().isPresent(), "liaison rouverte à portée");
                    essai.fermer();
                })
                .thenSucceed();
    }

    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 200)
    public static void unOperateurSupprimeCoupeLaLiaison(GameTestHelper helper) {
        Paire p = AppelGameTests.paire(helper, "up_supprime");
        Essai essai = p.essai();
        helper.startSequence()
                .thenWaitUntil(() -> enService(helper, essai))
                .thenExecute(() -> {
                    OperateurDEssai.oublier(essai.serveur(), p.m().uuid());
                    refusee(helper, liaison(p, false), RelayFailure.Reason.CALLER_OPERATOR_REMOVED, "opérateur supprimé");
                    refusee(helper, liaison(p, true), RelayFailure.Reason.CALLER_AIRPLANE, "avion avant l'opérateur");
                    // Le téléphone de l'autre opérateur n'est pas touché.
                    helper.assertTrue(PhoneNetwork.uplink(essai.serveur(), p.l().joueur(), p.phoneL(), false)
                            .left().isPresent(), "l'autre opérateur garde sa liaison");
                    essai.fermer();
                })
                .thenSucceed();
    }

    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 200)
    public static void laLiaisonNePayeQuUneFoisLAntenne(GameTestHelper helper) {
        Paire p = AppelGameTests.paire(helper, "up_paie");
        Essai essai = p.essai();
        helper.startSequence()
                .thenWaitUntil(() -> enService(helper, essai))
                .thenIdle(2)
                .thenExecute(() -> {
                    Either<RelayPlanner.Route, RelayFailure> r = liaison(p, false);
                    helper.assertTrue(r.left().isPresent(), "liaison ouverte");
                    if (r.left().isEmpty()) {
                        return;
                    }
                    RelayPlanner.Route route = r.left().get();
                    AntennaBlockEntity antenne = essai.antenne(AppelGameTests.A);
                    helper.assertTrue(route.caller().id().equals(route.callee().id()), "Route(a, a)");
                    helper.assertTrue(route.caller().id().equals(antenne.antennaId()), "l'antenne de M, pas celle de L");
                    // Lu et payé dans le même tic : rien d'autre ne touche à la réserve entre les deux lectures.
                    int avant = antenne.energy().getEnergyStored();
                    PhoneNetwork.uplinkSent(essai.serveur(), route, PhoneConfig.antennaMessageFe());
                    int paye = avant - antenne.energy().getEnergyStored();
                    helper.assertTrue(paye == PhoneConfig.antennaMessageFe(),
                            "une seule fois " + PhoneConfig.antennaMessageFe() + " FE, payé " + paye);
                    // L'antenne de L n'a rien payé.
                    int avantL = essai.antenne(AppelGameTests.B).energy().getEnergyStored();
                    PhoneNetwork.uplinkSent(essai.serveur(), route, 400);
                    helper.assertTrue(essai.antenne(AppelGameTests.B).energy().getEnergyStored() == avantL,
                            "l'autre antenne n'est pas touchée");
                    essai.fermer();
                })
                .thenSucceed();
    }

    // ---------------------------------------------------------------------------------------------
    // SocialGate
    // ---------------------------------------------------------------------------------------------

    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 200)
    public static void leControleLaisseUnGesteEnRegle(GameTestHelper helper) {
        Paire p = AppelGameTests.paire(helper, "ga_ok");
        Essai essai = p.essai();
        helper.startSequence()
                .thenWaitUntil(() -> enService(helper, essai))
                .thenExecute(() -> {
                    AppelPaquetsGameTests.deverrouille(helper, p.m());
                    int pile = PhoneItem.stored(p.phoneM());
                    SocialGate.Checked avecReseau = SocialGate.check(p.m().joueur(), session(helper, p), true);
                    helper.assertTrue(avecReseau.ok() && avecReseau.route() != null && avecReseau.failure() == null,
                            "geste en réseau : " + avecReseau);
                    helper.assertTrue(avecReseau.route() != null
                            && avecReseau.route().caller().id().equals(avecReseau.route().callee().id()), "Route(a, a)");
                    helper.assertTrue(avecReseau.session() != null && avecReseau.session().phoneId()
                            .equals(PhoneItem.phoneId(p.phoneM()).orElse(null)), "la session du téléphone tenu");
                    SocialGate.Checked local = SocialGate.check(p.m().joueur(), session(helper, p), false);
                    helper.assertTrue(local.ok() && local.route() == null, "geste local, sans liaison : " + local);
                    helper.assertTrue(PhoneItem.stored(p.phoneM()) == pile, "le contrôle ne dépense rien");
                    helper.assertTrue(avecReseau.toString().equals("Checked[OK]"), "toString : " + avecReseau);
                    essai.fermer();
                })
                .thenSucceed();
    }

    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 200)
    public static void unJoueurSimuleAuNomDUnAyantDroitEstRefuse(GameTestHelper helper) {
        Paire p = AppelGameTests.paire(helper, "ga_faux");
        Essai essai = p.essai();
        helper.startSequence()
                .thenWaitUntil(() -> enService(helper, essai))
                .thenExecute(() -> {
                    AppelPaquetsGameTests.deverrouille(helper, p.m());
                    int numero = session(helper, p);
                    // Le déployeur de Create porte l'UUID de qui l'a posé ; ici celui du propriétaire du téléphone.
                    FakePlayer faux = FakePlayerFactory.get(helper.getLevel(),
                            new GameProfile(p.m().uuid(), "[Deployeur]"));
                    faux.setItemInHand(InteractionHand.MAIN_HAND, p.phoneM());
                    SocialGate.Checked c = SocialGate.check(faux, numero, true);
                    helper.assertTrue(c.gate() == Gate.FAKE_PLAYER && c.held() == null && c.route() == null,
                            "joueur simulé : " + c);
                    helper.assertTrue(SocialGate.check(faux, numero, false).gate() == Gate.FAKE_PLAYER, "même sans réseau");
                    faux.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
                    // Le vrai propriétaire, lui, passe encore.
                    helper.assertTrue(SocialGate.check(p.m().joueur(), numero, true).ok(), "le vrai joueur passe");
                    essai.fermer();
                })
                .thenSucceed();
    }

    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 200)
    public static void leTelephoneDUnAutreEnMainNeFaitPasLaSession(GameTestHelper helper) {
        Paire p = AppelGameTests.paire(helper, "ga_autre");
        Essai essai = p.essai();
        helper.startSequence()
                .thenWaitUntil(() -> enService(helper, essai))
                .thenExecute(() -> {
                    AppelPaquetsGameTests.deverrouille(helper, p.m());
                    int numero = session(helper, p);
                    ItemStack sien = p.m().joueur().getItemInHand(InteractionHand.MAIN_HAND);
                    // Le téléphone de L dans la main de M : un autre identifiant.
                    p.m().joueur().setItemInHand(InteractionHand.MAIN_HAND, p.phoneL());
                    SocialGate.Checked autre = SocialGate.check(p.m().joueur(), numero, true);
                    helper.assertTrue(autre.gate() == Gate.NO_SESSION && autre.route() == null, "autre téléphone : " + autre);
                    // Un téléphone neuf, sans identifiant.
                    p.m().joueur().setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(PhoneRegistry.PHONE.get()));
                    helper.assertTrue(SocialGate.check(p.m().joueur(), numero, false).gate() == Gate.NO_SESSION,
                            "téléphone neuf");
                    // Une main vide.
                    p.m().joueur().setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
                    helper.assertTrue(SocialGate.check(p.m().joueur(), numero, false).gate() == Gate.NO_SESSION,
                            "main vide");
                    p.m().joueur().setItemInHand(InteractionHand.MAIN_HAND, sien);
                    helper.assertTrue(SocialGate.check(p.m().joueur(), numero, true).ok(), "le sien, remis en main");
                    // Le numéro de session d'un autre joueur, ou périmé.
                    helper.assertTrue(SocialGate.check(p.l().joueur(), numero, true).gate() == Gate.NO_SESSION,
                            "la session de M n'ouvre rien à L");
                    helper.assertTrue(SocialGate.check(p.m().joueur(), numero + 1, true).gate() == Gate.NO_SESSION,
                            "numéro périmé");
                    essai.fermer();
                })
                .thenSucceed();
    }

    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 300)
    public static void verrouBatterieEtReseauSontControles(GameTestHelper helper) {
        Paire p = AppelGameTests.paire(helper, "ga_etats");
        Essai essai = p.essai();
        int[] numero = new int[1];
        helper.startSequence()
                .thenWaitUntil(() -> enService(helper, essai))
                .thenExecute(() -> {
                    // Un code posé, l'écran fermé puis rouvert : verrouillé.
                    AppelPaquetsGameTests.codeEtFerme(helper, p.m());
                    AppelPaquetsGameTests.ouvrir(helper, p.m());
                    numero[0] = session(helper, p);
                    SocialGate.Checked verrouille = SocialGate.check(p.m().joueur(), numero[0], true);
                    helper.assertTrue(verrouille.gate() == Gate.LOCKED && verrouille.held() != null
                            && verrouille.route() == null, "verrouillé : " + verrouille);
                    AppelPaquetsGameTests.ecran(helper, p.m(), PhoneActionPacket.Action.UNLOCK,
                            AppelPaquetsGameTests.CODE);
                    helper.assertTrue(SocialGate.check(p.m().joueur(), numero[0], true).ok(), "déverrouillé");
                    // Batterie vide : refusé, y compris pour un geste local.
                    int pleine = PhoneItem.stored(p.phoneM());
                    PhoneItem.store(p.phoneM(), 0);
                    helper.assertTrue(SocialGate.check(p.m().joueur(), numero[0], true).gate() == Gate.NO_BATTERY,
                            "batterie vide, réseau demandé");
                    helper.assertTrue(SocialGate.check(p.m().joueur(), numero[0], false).gate() == Gate.NO_BATTERY,
                            "batterie vide, geste local");
                    PhoneItem.store(p.phoneM(), pleine);
                    // Hors de portée : refusé seulement pour un geste en réseau, avec la raison.
                    essai.placer(p.m(), AppelGameTests.A, 1_000);
                    SocialGate.Checked sansSignal = SocialGate.check(p.m().joueur(), numero[0], true);
                    helper.assertTrue(sansSignal.gate() == Gate.NO_NETWORK && sansSignal.failure() != null
                            && sansSignal.failure().reason() == RelayFailure.Reason.CALLER_NO_SIGNAL
                            && sansSignal.route() == null, "sans signal : " + sansSignal);
                    helper.assertTrue(SocialGate.check(p.m().joueur(), numero[0], false).ok(), "geste local sans signal");
                    essai.placer(p.m(), AppelGameTests.A, 0);
                    // Mode avion lu sur le téléphone de la session.
                    avion(essai.serveur(), p.phoneM(), true);
                    SocialGate.Checked enAvion = SocialGate.check(p.m().joueur(), numero[0], true);
                    helper.assertTrue(enAvion.gate() == Gate.NO_NETWORK && enAvion.failure() != null
                            && enAvion.failure().reason() == RelayFailure.Reason.CALLER_AIRPLANE, "avion : " + enAvion);
                    helper.assertTrue(SocialGate.check(p.m().joueur(), numero[0], false).ok(), "geste local en avion");
                    avion(essai.serveur(), p.phoneM(), false);
                    // Une carte suspendue coupe le réseau, pas un geste local.
                    helper.assertTrue(essai.registre().setState(p.carteM().simId(), SimCard.State.SUSPENDED), "suspendue");
                    SocialGate.Checked suspendue = SocialGate.check(p.m().joueur(), numero[0], true);
                    helper.assertTrue(suspendue.gate() == Gate.NO_NETWORK && suspendue.failure() != null
                            && suspendue.failure().reason() == RelayFailure.Reason.CALLER_SIM_INACTIVE,
                            "carte suspendue : " + suspendue);
                    helper.assertTrue(SocialGate.check(p.m().joueur(), numero[0], false).ok(), "geste local, suspendue");
                    essai.fermer();
                })
                .thenSucceed();
    }
}
