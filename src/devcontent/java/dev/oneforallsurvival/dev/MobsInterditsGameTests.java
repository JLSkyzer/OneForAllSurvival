package dev.oneforallsurvival.dev;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/** Les mobs interdits ({@code forbiddenEntities}) : un fantôme n'apparaît pas, un zombie oui. */
@GameTestHolder("oneforallsurvival")
@PrefixGameTestTemplate(false)
public final class MobsInterditsGameTests {

    private MobsInterditsGameTests() {}

    @GameTest(template = "test/plancher", batch = "mobs_interdits", setupTicks = 20)
    public static void fantomeInterditZombiePermis(GameTestHelper helper) {
        BlockPos pos = new BlockPos(2, 1, 2);
        for (MobSpawnType origine : new MobSpawnType[] {MobSpawnType.NATURAL, MobSpawnType.SPAWN_EGG,
                MobSpawnType.SPAWNER, MobSpawnType.COMMAND}) {
            // spawn() rend l'entité même si son entrée est annulée : on compte ce qui est vraiment dans le monde.
            EntityType.PHANTOM.spawn(helper.getLevel(), helper.absolutePos(pos), origine);
        }
        EntityType.ZOMBIE.spawn(helper.getLevel(), helper.absolutePos(pos), MobSpawnType.NATURAL);
        helper.assertTrue(helper.getEntities(EntityType.PHANTOM, pos, 8.0).isEmpty(),
                "le fantome ne doit jamais entrer dans le monde");
        var zombies = helper.getEntities(EntityType.ZOMBIE, pos, 8.0);
        helper.assertTrue(zombies.size() == 1, "le zombie doit apparaitre (trouves : " + zombies.size() + ")");
        zombies.forEach(z -> z.discard());
        helper.succeed();
    }
}
