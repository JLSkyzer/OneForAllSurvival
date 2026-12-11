package dev.oneforallsurvival.dev;

import static dev.oneforallsurvival.dev.SaignementGestesGameTests.joueur;

import dev.oneforallsurvival.medical.BodyWounds;
import dev.oneforallsurvival.medical.DownedService;
import dev.oneforallsurvival.medical.FractureRules;
import dev.oneforallsurvival.medical.InfectionRules;
import dev.oneforallsurvival.medical.MedicalConfig;
import dev.oneforallsurvival.medical.Wound;
import dev.oneforallsurvival.medical.WoundKind;
import dev.oneforallsurvival.role.RoleBook;
import ichttt.mods.firstaid.api.enums.EnumPlayerPart;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.BeforeBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/**
 * Cahier §8 : aucune blessure ne tue, même toutes ensemble. Saignements graves, fractures ouvertes, infections graves
 * sur chaque partie, la faim à zéro en difficulté difficile : le blessé tient au plancher, debout.
 */
@GameTestHolder("oneforallsurvival")
@PrefixGameTestTemplate(false)
public final class BlessuresPlancherGameTests {

    private static final String LOT = "medecin_visibilite_plancher";
    private static final float EPS = 1e-3f;
    private static Difficulty avant;

    private BlessuresPlancherGameTests() {}

    @BeforeBatch(batch = LOT)
    public static void difficile(ServerLevel level) {
        avant = level.getDifficulty();
        level.getServer().setDifficulty(Difficulty.HARD, true);
    }

    @AfterBatch(batch = LOT)
    public static void apres(ServerLevel level) {
        level.getServer().setDifficulty(avant, true);
        SoinsGameTests.apres(level);
    }

    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 200)
    public static void toutesLesBlessuresEnsembleNeTuentPas(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            ServerPlayer p = joueur(s, "vi_pire", RoleBook.DEFAULT_ROLE_ID, 3.5).joueur();
            long depart = p.server.overworld().getGameTime();
            InfectionRules.State grave = new InfectionRules.State(InfectionRules.Stage.SEVERE, 0, 0, 0);
            for (EnumPlayerPart part : EnumPlayerPart.VALUES) {
                BodyWounds.add(p, new Wound(part, WoundKind.BLEED_SEVERE, depart, 0, 0));
                BodyWounds.add(p, new Wound(part, WoundKind.INFECTION, depart, grave.a(), grave.b()));
                if (FractureRules.isLimb(part)) {
                    BodyWounds.add(p, new Wound(part, WoundKind.FRACTURE, depart, FractureRules.OPEN, 0));
                }
            }
            p.getFoodData().setFoodLevel(0);
            p.getFoodData().setSaturation(0f);
            float vieAvant = p.getHealth();
            for (int i = 0; i < 12000 && p.isAlive(); i++) {
                p.doTick();
            }
            helper.assertTrue(p.getHealth() < vieAvant, "les blessures ont bien pesé : " + p.getHealth());
            helper.assertTrue(p.isAlive() && !DownedService.isDowned(p), "vivant et debout");
            helper.assertTrue(BlesseGameTests.vie(p, EnumPlayerPart.BODY) >= MedicalConfig.criticalLimbFloor() - EPS
                    && BlesseGameTests.vie(p, EnumPlayerPart.HEAD) >= MedicalConfig.criticalLimbFloor() - EPS,
                    "tête et torse au plancher : " + BlesseGameTests.corps(p));
            helper.assertTrue(p.getHealth() >= MedicalConfig.floorHearts() * 2f - EPS, "plancher : " + p.getHealth());
        } finally {
            s.ranger();
        }
        helper.succeed();
    }
}
