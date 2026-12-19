package dev.oneforallsurvival.dev;

import dev.oneforallsurvival.medical.MedicalConfig;
import dev.oneforallsurvival.medical.WoundEvents;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/**
 * La lave est la seule exception du monde qui tue : un joueur qui y reste {@code lavaDeathSeconds} d'affilée meurt, tout
 * autre dégât du monde le laisse blessé, et un séjour court dans la lave le laisse blessé aussi.
 */
@GameTestHolder("oneforallsurvival")
@PrefixGameTestTemplate(false)
public final class LaveMortelleGameTests {

    private static final String LOT = "medecin_lave";

    private LaveMortelleGameTests() {}

    @AfterBatch(batch = LOT)
    public static void apres(ServerLevel level) {
        SoinsGameTests.apres(level);
    }

    private static int tics() {
        return MedicalConfig.lavaDeathSeconds() * 20;
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void unCourtSejourDansLaLaveLaisseBlesse(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            ServerPlayer p = BlesseGameTests.joueur(s, "lv_court", 2.5, 3.5).joueur();
            WoundEvents.setLavaTicks(p, tics() - 1);
            BlesseGameTests.frapper(p, BlesseGameTests.type(p, DamageTypes.LAVA), 1000f);
            helper.assertTrue(p.isAlive() && !p.isDeadOrDying(), "vivant après un court séjour : " + BlesseGameTests.corps(p));
            helper.assertTrue(BlesseGameTests.blesse(p), "blessé");
        } finally {
            s.ranger();
        }
        helper.succeed();
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void unLongSejourDansLaLaveTue(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            ServerPlayer p = BlesseGameTests.joueur(s, "lv_long", 2.5, 3.5).joueur();
            WoundEvents.setLavaTicks(p, tics());
            BlesseGameTests.frapper(p, BlesseGameTests.type(p, DamageTypes.LAVA), 1000f);
            helper.assertTrue(p.isDeadOrDying(), "la lave tue après le délai : " + BlesseGameTests.corps(p));
        } finally {
            s.ranger();
        }
        helper.succeed();
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void lesAutresDegatsNeTuentPasMemeApresUnLongSejour(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            ServerPlayer p = BlesseGameTests.joueur(s, "lv_feu", 2.5, 3.5).joueur();
            WoundEvents.setLavaTicks(p, tics() * 2);
            BlesseGameTests.frapper(p, BlesseGameTests.type(p, DamageTypes.ON_FIRE), 1000f);
            helper.assertTrue(p.isAlive() && !p.isDeadOrDying(), "le feu laisse blessé : " + BlesseGameTests.corps(p));
            BlesseGameTests.frapper(p, BlesseGameTests.type(p, DamageTypes.FALL), 1000f);
            helper.assertTrue(p.isAlive() && !p.isDeadOrDying(), "la chute aussi : " + BlesseGameTests.corps(p));
        } finally {
            s.ranger();
        }
        helper.succeed();
    }
}
