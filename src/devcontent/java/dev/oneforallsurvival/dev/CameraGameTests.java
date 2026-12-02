package dev.oneforallsurvival.dev;

import dev.oneforallsurvival.phone.PhoneActionPacket;
import dev.oneforallsurvival.phone.PhoneActionPacket.Action;
import dev.oneforallsurvival.phone.PhoneConfig;
import dev.oneforallsurvival.phone.PhoneItem;
import dev.oneforallsurvival.phone.PhoneService;
import dev.oneforallsurvival.phone.PhoneSession;
import dev.oneforallsurvival.phone.PhoneStatePacket;
import dev.oneforallsurvival.phone.PhoneStatePacket.CloseReason;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.BeforeBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/**
 * Le viseur de l'appareil photo vu du serveur (lot T4, tâche 5) : {@code CAMERA_ENTER} garde la session ouverte écran
 * fermé et ne passe que déverrouillé, {@code CAMERA_EXIT} le ferme sans fermer la session, un viseur oublié ouvert ferme
 * la session au bout de sa durée (message {@code CAMERA_TIMEOUT} au client), la batterie se dépense comme écran allumé, un
 * téléphone qui quitte la main ferme tout, et un faux joueur n'ouvre rien. Les joueurs ont des noms propres à chaque essai.
 */
@GameTestHolder("oneforallsurvival")
@PrefixGameTestTemplate(false)
public final class CameraGameTests {

    static final String LOT = "telephone_camera";
    /** La durée du viseur est un réglage global : l'essai qui la raccourcit a son lot (les essais d'un lot tournent ensemble). */
    static final String LOT_DELAI = "telephone_camera_delai";

    private CameraGameTests() {}

    @BeforeBatch(batch = LOT)
    public static void avant(ServerLevel level) {
        PhoneConfig.overrideCameraMaxTicksForTests(-1L);
    }

    @AfterBatch(batch = LOT)
    public static void apres(ServerLevel level) {
        PhoneConfig.overrideCameraMaxTicksForTests(-1L);
        PhotoStockageGameTests.apresJoueurs();
    }

    @BeforeBatch(batch = LOT_DELAI)
    public static void avantDelai(ServerLevel level) {
        PhoneConfig.overrideCameraMaxTicksForTests(60L);
    }

    @AfterBatch(batch = LOT_DELAI)
    public static void apresDelai(ServerLevel level) {
        PhoneConfig.overrideCameraMaxTicksForTests(-1L);
        PhotoStockageGameTests.apresJoueurs();
    }

    private static void geste(GameTestHelper helper, JoueurDeTest j, Action action) {
        AppelPaquetsGameTests.oublierFrein(helper, j.uuid());
        PhoneService.act(j.joueur(), new PhoneActionPacket(AppelPaquetsGameTests.session(helper, j), action, "", "",
                false));
    }

    private static boolean viseur(JoueurDeTest j) {
        return PhoneService.session(j.uuid()).map(PhoneSession::cameraOpen).orElse(false);
    }

    /** Ouvert déverrouillé : le viseur s'ouvre (la session reste), puis se ferme (la session reste encore). */
    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 200)
    public static void leViseurSOuvreEtSeFermeSansFermerLaSession(GameTestHelper helper) {
        JoueurDeTest j = PhotoEnvoiGameTests.porteur(helper, "CamOuvre");
        helper.startSequence()
                .thenExecute(() -> {
                    helper.assertTrue(!viseur(j), "viseur fermé au départ");
                    j.etatsTelephoneRecus();
                    geste(helper, j, Action.CAMERA_ENTER);
                    helper.assertTrue(viseur(j), "viseur ouvert");
                    helper.assertTrue(PhoneService.session(j.uuid()).isPresent(), "la session reste ouverte");
                    helper.assertTrue(j.etatsTelephoneRecus().stream()
                            .anyMatch(e -> e.kind() == PhoneStatePacket.Kind.UPDATE), "un état à jour est renvoyé");
                })
                .thenIdle(5)
                .thenExecute(() -> {
                    geste(helper, j, Action.CAMERA_EXIT);
                    helper.assertTrue(!viseur(j), "viseur fermé");
                    helper.assertTrue(PhoneService.session(j.uuid()).isPresent(), "la session reste ouverte à la sortie");
                    geste(helper, j, Action.CAMERA_EXIT); // sans effet
                    helper.assertTrue(PhoneService.session(j.uuid()).isPresent(), "double sortie sans effet");
                })
                .thenSucceed();
    }

    /** Verrouillé, ou sans session de ce numéro : le viseur ne s'ouvre pas. */
    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 200)
    public static void leViseurNeSOuvrePasVerrouilleNiSurUneAutreSession(GameTestHelper helper) {
        JoueurDeTest j = PhotoEnvoiGameTests.porteur(helper, "CamVerrou");
        helper.startSequence()
                .thenExecute(() -> {
                    geste(helper, j, Action.LOCK);
                    geste(helper, j, Action.CAMERA_ENTER);
                    helper.assertTrue(!viseur(j), "verrouillé : pas de viseur");
                    // Un numéro de session périmé : rien ne bouge, même déverrouillé.
                    AppelPaquetsGameTests.oublierFrein(helper, j.uuid());
                    PhoneService.act(j.joueur(), new PhoneActionPacket(AppelPaquetsGameTests.session(helper, j) + 7,
                            Action.CAMERA_ENTER, "", "", false));
                    helper.assertTrue(!viseur(j), "session d'un autre numéro : refusé");
                })
                .thenSucceed();
    }

    /** Un viseur oublié ouvert ferme la session à sa durée, avec la raison {@code CAMERA_TIMEOUT} pour le client. */
    @GameTest(template = "test/plancher", batch = LOT_DELAI, timeoutTicks = 300)
    public static void unViseurOublieFermeLaSessionAuBoutDeSaDuree(GameTestHelper helper) {
        JoueurDeTest j = PhotoEnvoiGameTests.porteur(helper, "CamOublie");
        List<PhoneStatePacket> recus = new ArrayList<>();
        helper.startSequence()
                .thenExecute(() -> {
                    j.etatsTelephoneRecus();
                    geste(helper, j, Action.CAMERA_ENTER);
                    helper.assertTrue(viseur(j), "viseur ouvert");
                })
                .thenIdle(40)
                .thenExecute(() -> helper.assertTrue(PhoneService.session(j.uuid()).isPresent(), "tient encore à 40 tics"))
                .thenWaitUntil(() -> {
                    recus.addAll(j.etatsTelephoneRecus());
                    helper.assertTrue(PhoneService.session(j.uuid()).isEmpty(), "session pas encore fermée");
                })
                .thenExecute(() -> {
                    recus.addAll(j.etatsTelephoneRecus());
                    helper.assertTrue(recus.stream().anyMatch(e -> e.kind() == PhoneStatePacket.Kind.CLOSE
                            && e.reason() == CloseReason.CAMERA_TIMEOUT), "le client reçoit CAMERA_TIMEOUT : " + recus);
                })
                .thenSucceed();
    }

    /** Écran fermé, viseur ouvert : la batterie se dépense comme écran allumé (par blocs de vingt tics). */
    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 300)
    public static void leViseurDepenseLaBatterieCommeUnEcranAllume(GameTestHelper helper) {
        JoueurDeTest j = PhotoEnvoiGameTests.porteur(helper, "CamBatterie");
        int[] avant = new int[1];
        helper.startSequence()
                .thenExecute(() -> {
                    geste(helper, j, Action.CAMERA_ENTER);
                    avant[0] = PhoneItem.stored(j.joueur().getItemInHand(InteractionHand.MAIN_HAND));
                })
                .thenIdle(80)
                .thenExecute(() -> {
                    int apres = PhoneItem.stored(j.joueur().getItemInHand(InteractionHand.MAIN_HAND));
                    helper.assertTrue(avant[0] - apres >= PhoneConfig.drainPerTick() * 60,
                            "dépense attendue d'au moins " + PhoneConfig.drainPerTick() * 60 + " FE en 80 tics : "
                                    + (avant[0] - apres));
                    helper.assertTrue(viseur(j) && PhoneService.session(j.uuid()).isPresent(), "toujours ouvert");
                })
                .thenSucceed();
    }

    /** Le téléphone qui quitte la main pendant le viseur ferme la session (comme un écran ouvert). */
    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 200)
    public static void leTelephoneQuiQuitteLaMainFermeLeViseur(GameTestHelper helper) {
        JoueurDeTest j = PhotoEnvoiGameTests.porteur(helper, "CamMain");
        helper.startSequence()
                .thenExecute(() -> {
                    geste(helper, j, Action.CAMERA_ENTER);
                    j.etatsTelephoneRecus();
                    j.joueur().setItemInHand(InteractionHand.MAIN_HAND, net.minecraft.world.item.ItemStack.EMPTY);
                })
                .thenIdle(3)
                .thenExecute(() -> {
                    helper.assertTrue(PhoneService.session(j.uuid()).isEmpty(), "session fermée");
                    helper.assertTrue(j.etatsTelephoneRecus().stream().anyMatch(e -> e.kind() == PhoneStatePacket.Kind.CLOSE
                            && e.reason() == CloseReason.PHONE_GONE), "PHONE_GONE reçu");
                })
                .thenSucceed();
    }

    /** Un faux joueur (déployeur, mod) n'ouvre rien, même avec l'identifiant d'un vrai. */
    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 200)
    public static void unFauxJoueurNOuvrePasDeViseur(GameTestHelper helper) {
        JoueurDeTest j = PhotoEnvoiGameTests.porteur(helper, "CamFaux");
        helper.startSequence()
                .thenExecute(() -> {
                    net.minecraftforge.common.util.FakePlayer faux = net.minecraftforge.common.util.FakePlayerFactory
                            .get(helper.getLevel(), new com.mojang.authlib.GameProfile(UUID.randomUUID(), "[Faux]"));
                    PhoneService.Outcome r = PhoneService.act(faux, new PhoneActionPacket(
                            AppelPaquetsGameTests.session(helper, j), Action.CAMERA_ENTER, "", "", false));
                    helper.assertTrue(r == PhoneService.Outcome.NO_SESSION, "faux joueur refusé : " + r);
                    helper.assertTrue(!viseur(j), "le téléphone d'un vrai joueur n'a pas bougé");
                })
                .thenSucceed();
    }
}
