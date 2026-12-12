package dev.oneforallsurvival.dev;

import dev.oneforallsurvival.hospital.HospitalPackets;
import dev.oneforallsurvival.hospital.lying.LyingService;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/**
 * Ce que les autres joueurs apprennent d'un joueur allongé (lot M5, tâche 3) : leur client recalcule la pose de chaque
 * joueur à chaque tic, il lui faut donc le paquet {@link HospitalPackets.LyingMark} pour la forcer. Envoyé à ceux qui
 * le suivent quand il s'allonge et quand il se relève, et à celui qui commence à le suivre plus tard.
 */
@GameTestHolder("oneforallsurvival")
@PrefixGameTestTemplate(false)
public final class AllongeReseauGameTests {

    static final String LOT = "hopital_allonge_reseau";

    private static final BlockPos TABLE = new BlockPos(3, 1, 3);

    private AllongeReseauGameTests() {}

    @AfterBatch(batch = LOT)
    public static void apres(ServerLevel level) {
        SoinsGameTests.apres(level);
    }

    private static boolean dit(List<HospitalPackets.LyingMark> marques, ServerPlayer joueur, boolean allonge) {
        return marques.stream().anyMatch(m -> m.player().equals(joueur.getUUID()) && m.lying() == allonge);
    }

    /** Un observateur proche reçoit la marque à l'allongement puis au relèvement ; le patient la reçoit aussi. */
    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 200)
    public static void unObservateurApprendQuOnSAllongeEtQuOnSeReleve(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        LyingService.bindTable();
        helper.setBlock(TABLE, AllongeGameTests.table());
        JoueurDeTest patient = BlesseGameTests.joueur(s, "ar_patient", 3.5, 5.5);
        JoueurDeTest observateur = BlesseGameTests.joueur(s, "ar_observateur", 5.5, 5.5);
        helper.startSequence()
                .thenIdle(5)
                .thenExecute(() -> {
                    observateur.marquesAllongeRecues();
                    patient.marquesAllongeRecues();
                    StationsGameTests.clic(helper, patient, TABLE, ItemStack.EMPTY, false);
                    helper.assertTrue(LyingService.isLying(patient.joueur()), "témoin : allongé");
                })
                .thenIdle(3)
                .thenExecute(() -> {
                    helper.assertTrue(dit(observateur.marquesAllongeRecues(), patient.joueur(), true),
                            "l'observateur apprend qu'il est allongé");
                    helper.assertTrue(dit(patient.marquesAllongeRecues(), patient.joueur(), true),
                            "le patient l'apprend aussi");
                    patient.joueur().setShiftKeyDown(true);
                })
                .thenIdle(3)
                .thenExecute(() -> {
                    helper.assertTrue(!LyingService.isLying(patient.joueur()), "relevé");
                    helper.assertTrue(dit(observateur.marquesAllongeRecues(), patient.joueur(), false),
                            "l'observateur apprend qu'il s'est relevé");
                    patient.joueur().setShiftKeyDown(false);
                })
                .thenSucceed();
    }

    /** Un joueur qui arrive après coup apprend qu'un autre est déjà allongé (il commence à le suivre). */
    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 300)
    public static void unArrivantApprendQuUnAutreEstDejaAllonge(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        LyingService.bindTable();
        helper.setBlock(TABLE, AllongeGameTests.table());
        JoueurDeTest patient = BlesseGameTests.joueur(s, "ar_deja", 3.5, 5.5);
        StationsGameTests.clic(helper, patient, TABLE, ItemStack.EMPTY, false);
        helper.assertTrue(LyingService.isLying(patient.joueur()), "témoin : allongé");
        JoueurDeTest[] arrivant = new JoueurDeTest[1];
        helper.startSequence()
                .thenIdle(5)
                .thenExecute(() -> {
                    arrivant[0] = s.joueur("ar_arrivant", dev.oneforallsurvival.role.RoleBook.DEFAULT_ROLE_ID,
                            new Vec3(5.5, 1, 5.5));
                })
                .thenIdle(5)
                .thenExecute(() -> helper.assertTrue(dit(arrivant[0].marquesAllongeRecues(), patient.joueur(), true),
                        "l'arrivant apprend qu'il est déjà allongé"))
                .thenSucceed();
    }
}
