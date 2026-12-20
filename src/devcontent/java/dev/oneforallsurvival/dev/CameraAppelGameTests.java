package dev.oneforallsurvival.dev;

import dev.oneforallsurvival.phone.call.CallActions;
import dev.oneforallsurvival.phone.call.CallFrames;
import dev.oneforallsurvival.phone.call.CallFrames.Verdict;
import dev.oneforallsurvival.phone.call.CallService;
import dev.oneforallsurvival.phone.call.PhoneCallActionPacket;
import dev.oneforallsurvival.phone.call.PhoneCallActionPacket.Action;
import dev.oneforallsurvival.phone.call.PhoneCallFrameDownPacket;
import dev.oneforallsurvival.phone.call.PhoneCallFrameUpPacket;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.util.List;
import javax.imageio.ImageIO;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/**
 * La caméra d'appel (« Caméra : voir le monde ») et la surcouche d'appel, côté serveur : l'image du monde d'un côté ne
 * va qu'à l'autre bout de son appel, jamais sans caméra allumée, jamais trop grosse ni trop vite ; raccrocher sans écran
 * du téléphone (la surcouche d'appel, session 0) passe par le serveur qui rejoue tout ; le micro n'y passe pas (c'est
 * Simple Voice Chat).
 */
@GameTestHolder("oneforallsurvival")
@PrefixGameTestTemplate(false)
public final class CameraAppelGameTests {

    static final String LOT = "telephone_camera_appel";

    private CameraAppelGameTests() {}

    @AfterBatch(batch = LOT)
    public static void apres(ServerLevel level) {
        CallFrames.clear();
        AppelGameTests.apres();
    }

    private static byte[] jpeg(int largeur, int hauteur) {
        try {
            BufferedImage image = new BufferedImage(largeur, hauteur, BufferedImage.TYPE_INT_RGB);
            for (int x = 0; x < largeur; x++) {
                for (int y = 0; y < hauteur; y++) {
                    image.setRGB(x, y, (x * 255 / largeur) << 16 | (y * 255 / hauteur) << 8 | 0x40);
                }
            }
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            ImageIO.write(image, "jpg", out);
            return out.toByteArray();
        } catch (java.io.IOException e) {
            throw new IllegalStateException(e);
        }
    }

    private static int enLigne(GameTestHelper helper, AppelGameTests.Paire p) {
        int id = AppelGameTests.sonner(helper, p.m(), p.phoneM(), p.carteL().number());
        helper.assertTrue(CallService.answer(p.l().joueur(), id), "l'appelé décroche");
        return id;
    }

    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 300)
    public static void lImageDuMondeNeVaQuALAutreBoutEtSeulementCameraAllumee(GameTestHelper helper) {
        AppelGameTests.Paire p = AppelGameTests.paire(helper, "cw_relais");
        int[] id = new int[1];
        byte[] image = jpeg(192, 108);
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(p.essai().enService(AppelGameTests.A)
                        && p.essai().enService(AppelGameTests.B), "antennes en service"))
                .thenIdle(2)
                .thenExecute(() -> {
                    id[0] = enLigne(helper, p);
                    p.l().imagesAppelRecues();
                    Verdict sansCamera = CallFrames.relay(p.m().joueur(), new PhoneCallFrameUpPacket(id[0], 192, 108, image));
                    helper.assertTrue(sansCamera == Verdict.NO_CAMERA, "caméra éteinte : refusée, vu " + sansCamera);
                    helper.assertTrue(CallService.setCamera(p.m().joueur(), true).isPresent(), "la caméra s'allume");
                    Verdict bon = CallFrames.relay(p.m().joueur(), new PhoneCallFrameUpPacket(id[0], 192, 108, image));
                    helper.assertTrue(bon == Verdict.RELAYED, "caméra allumée : relayée, vu " + bon);
                    Verdict autreAppel = CallFrames.relay(p.m().joueur(), new PhoneCallFrameUpPacket(id[0] + 99, 192, 108, image));
                    helper.assertTrue(autreAppel == Verdict.NO_CALL, "un autre numéro d'appel : refusée, vu " + autreAppel);
                })
                .thenIdle(3)
                .thenExecute(() -> {
                    List<PhoneCallFrameDownPacket> chezL = p.l().imagesAppelRecues();
                    List<PhoneCallFrameDownPacket> chezM = p.m().imagesAppelRecues();
                    helper.assertTrue(chezL.size() == 1 && chezL.get(0).callId() == id[0]
                            && java.util.Arrays.equals(chezL.get(0).jpeg(), image), "l'autre bout reçoit l'image : " + chezL);
                    helper.assertTrue(chezM.isEmpty(), "l'expéditeur ne se revoit pas : " + chezM);
                    CallService.hangUp(p.l().joueur(), id[0]);
                })
                .thenIdle(2)
                .thenExecute(() -> {
                    Verdict fini = CallFrames.relay(p.m().joueur(), new PhoneCallFrameUpPacket(id[0], 192, 108, image));
                    helper.assertTrue(fini == Verdict.NO_CALL, "appel fini : refusée, vu " + fini);
                })
                .thenSucceed();
    }

    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 300)
    public static void uneImageTropGrosseOuTropRapideEstJetee(GameTestHelper helper) {
        AppelGameTests.Paire p = AppelGameTests.paire(helper, "cw_plafonds");
        int[] id = new int[1];
        byte[] petite = jpeg(64, 36);
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(p.essai().enService(AppelGameTests.A)
                        && p.essai().enService(AppelGameTests.B), "antennes en service"))
                .thenIdle(2)
                .thenExecute(() -> {
                    id[0] = enLigne(helper, p);
                    CallService.setCamera(p.m().joueur(), true);
                    p.l().imagesAppelRecues();
                    Verdict large = CallFrames.relay(p.m().joueur(), new PhoneCallFrameUpPacket(id[0], 400, 225, jpeg(400, 225)));
                    helper.assertTrue(large == Verdict.BAD_IMAGE, "plus grande que callWorldWidth : refusée, vu " + large);
                    Verdict faux = CallFrames.relay(p.m().joueur(), new PhoneCallFrameUpPacket(id[0], 64, 36, new byte[] {1, 2, 3, 4}));
                    helper.assertTrue(faux == Verdict.BAD_IMAGE, "pas un JPEG : refusée, vu " + faux);
                    int partis = 0;
                    for (int i = 0; i < 40; i++) {
                        if (CallFrames.relay(p.m().joueur(), new PhoneCallFrameUpPacket(id[0], 64, 36, petite)) == Verdict.RELAYED) {
                            partis++;
                        }
                    }
                    helper.assertTrue(partis >= 1 && partis <= dev.oneforallsurvival.phone.PhoneConfig.callWorldFps() + 1,
                            "40 images d'un coup : au plus " + (dev.oneforallsurvival.phone.PhoneConfig.callWorldFps() + 1)
                                    + " passent, vu " + partis);
                })
                .thenIdle(3)
                .thenExecute(() -> {
                    int recues = p.l().imagesAppelRecues().size();
                    helper.assertTrue(recues >= 1 && recues <= dev.oneforallsurvival.phone.PhoneConfig.callWorldFps() + 1,
                            "l'autre bout n'a reçu que celles qui sont passées : " + recues);
                })
                .thenSucceed();
    }

    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 300)
    public static void raccrocherSansEcranPasseParLeServeur(GameTestHelper helper) {
        AppelGameTests.Paire p = AppelGameTests.paire(helper, "cw_surcouche");
        int[] id = new int[1];
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(p.essai().enService(AppelGameTests.A)
                        && p.essai().enService(AppelGameTests.B), "antennes en service"))
                .thenIdle(2)
                .thenExecute(() -> {
                    id[0] = enLigne(helper, p);
                    // Un numéro d'appel faux ne raccroche rien.
                    CallActions.act(p.l().joueur(), new PhoneCallActionPacket(CallActions.NO_SCREEN, Action.HANGUP,
                            Integer.toString(id[0] + 7), ""));
                    helper.assertTrue(CallService.callOf(p.l().joueur()).isPresent(), "un mauvais numéro ne raccroche pas");
                    // Un geste qui n'est pas « raccrocher » est ignoré sans écran.
                    CallActions.act(p.l().joueur(), new PhoneCallActionPacket(CallActions.NO_SCREEN, Action.CAMERA_ON, "", ""));
                    helper.assertTrue(CallService.callOf(p.l().joueur()).map(c -> !c.calleeCamera()).orElse(false),
                            "la caméra ne s'allume pas sans écran");
                    CallActions.act(p.l().joueur(), new PhoneCallActionPacket(CallActions.NO_SCREEN, Action.MUTE, "on", ""));
                    helper.assertTrue(CallService.callOf(p.l().joueur()).isPresent(), "un geste micro sans écran ne raccroche pas");
                    helper.assertTrue(CallService.callOf(p.l().joueur()).map(c -> !c.calleeMuted()).orElse(false),
                            "sans écran, aucun geste micro : le silence ne change pas (le micro d'un appel est Simple Voice Chat)");
                    CallActions.act(p.l().joueur(), new PhoneCallActionPacket(CallActions.NO_SCREEN, Action.HANGUP,
                            Integer.toString(id[0]), ""));
                })
                .thenIdle(2)
                .thenExecute(() -> {
                    helper.assertTrue(CallService.callOf(p.l().joueur()).isEmpty()
                            && CallService.callOf(p.m().joueur()).isEmpty(), "l'appel est fini des deux côtés");
                })
                .thenSucceed();
    }
}
