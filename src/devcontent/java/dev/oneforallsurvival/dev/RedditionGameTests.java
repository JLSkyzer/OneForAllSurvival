package dev.oneforallsurvival.dev;

import static dev.oneforallsurvival.dev.MenottesGameTests.enMain;
import static dev.oneforallsurvival.dev.MenottesGameTests.joueur;

import dev.oneforallsurvival.medical.DownedService;
import dev.oneforallsurvival.medical.DownedState;
import dev.oneforallsurvival.police.PoliceRegistry;
import dev.oneforallsurvival.police.Restraint;
import dev.oneforallsurvival.police.RestraintService;
import dev.oneforallsurvival.police.RestraintService.Outcome;
import dev.oneforallsurvival.role.RoleBook;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/**
 * La reddition acceptée après coup (défauts du lot P1 trouvés à la relecture) : le policier qui avait demandé doit
 * toujours être dans la même dimension, et debout.
 */
@GameTestHolder("oneforallsurvival")
@PrefixGameTestTemplate(false)
public final class RedditionGameTests {

    private static final String LOT = "police_reddition";

    private RedditionGameTests() {}

    @net.minecraft.gametest.framework.AfterBatch(batch = LOT)
    public static void apres(ServerLevel level) {
        RestraintService.reset();
        SoinsGameTests.apres(level);
    }

    /** La demande envoyée, rend la commande du lien reçu par la cible. */
    private static String demander(GameTestHelper helper, ServerPlayer police, JoueurDeTest cible) {
        enMain(police, new ItemStack(PoliceRegistry.HANDCUFFS.get()));
        cible.composantsRecus();
        Outcome sortie = RestraintService.cuff(police, cible.joueur(), InteractionHand.MAIN_HAND);
        helper.assertTrue(sortie == Outcome.ASKED, "demande : " + sortie);
        return cible.composantsRecus().stream().flatMap(c -> JoueurDeTest.commandes(c).stream())
                .filter(c -> c.startsWith("/police surrender ")).findFirst().orElseThrow();
    }

    private static void seRendre(GameTestHelper helper, ServerPlayer cible, String commande) {
        helper.getLevel().getServer().getCommands()
                .performPrefixedCommand(cible.createCommandSourceStack(), commande.substring(1));
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void unPolicierDansUneAutreDimensionNeMenottePas(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        ServerLevel nether = helper.getLevel().getServer().getLevel(Level.NETHER);
        JoueurDeTest police = joueur(s, "rd_dp", RoleBook.POLICE_ROLE_ID, 2.5, 2.5);
        try {
            JoueurDeTest cible = joueur(s, "rd_dc", RoleBook.DEFAULT_ROLE_ID, 3.5, 2.5);
            String commande = demander(helper, police.joueur(), cible);
            Vec3 ici = police.joueur().position();
            police.joueur().teleportTo(nether, ici.x, ici.y, ici.z, 0f, 0f);
            helper.assertTrue(police.joueur().level() == nether
                    && police.joueur().distanceTo(cible.joueur()) < 2.0f, "au Nether, aux mêmes coordonnées");
            seRendre(helper, cible.joueur(), commande);
            helper.assertTrue(!Restraint.isCuffed(cible.joueur()), "menotté depuis une autre dimension");
            helper.assertTrue(police.joueur().getMainHandItem().getCount() == 1, "le policier garde ses menottes");
        } finally {
            Vec3 retour = helper.absoluteVec(new Vec3(2.5, 1, 2.5));
            police.joueur().teleportTo(helper.getLevel(), retour.x, retour.y, retour.z, 0f, 0f);
            s.ranger();
        }
        helper.succeed();
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void unPolicierTombeATerreNeMenottePas(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        JoueurDeTest police = joueur(s, "rd_tp", RoleBook.POLICE_ROLE_ID, 2.5, 2.5);
        try {
            JoueurDeTest cible = joueur(s, "rd_tc", RoleBook.DEFAULT_ROLE_ID, 3.5, 2.5);
            String commande = demander(helper, police.joueur(), cible);
            DownedState.put(police.joueur(), new DownedState(6000, helper.getLevel().getGameTime()));
            helper.assertTrue(DownedService.isDowned(police.joueur()), "le policier est à terre");
            seRendre(helper, cible.joueur(), commande);
            helper.assertTrue(!Restraint.isCuffed(cible.joueur()), "menotté par un policier à terre");
            helper.assertTrue(police.joueur().getMainHandItem().getCount() == 1, "le policier garde ses menottes");
            // Ni par le chemin direct : à terre, il ne demande plus rien.
            Outcome sortie = RestraintService.cuff(police.joueur(), cible.joueur(), InteractionHand.MAIN_HAND);
            helper.assertTrue(sortie == Outcome.NOT_ALLOWED, "à terre, nouvelle demande : " + sortie);
        } finally {
            DownedState.clear(police.joueur());
            s.ranger();
        }
        helper.succeed();
    }
}
