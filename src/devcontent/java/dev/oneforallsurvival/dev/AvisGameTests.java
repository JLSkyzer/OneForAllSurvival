package dev.oneforallsurvival.dev;

import dev.oneforallsurvival.police.CriminalRecords;
import dev.oneforallsurvival.police.PoliceAction;
import dev.oneforallsurvival.police.PoliceRegistry;
import dev.oneforallsurvival.police.poster.PosterCases;
import dev.oneforallsurvival.police.poster.PosterRules;
import dev.oneforallsurvival.police.poster.PosterService;
import dev.oneforallsurvival.police.poster.WantedPosterBlock;
import dev.oneforallsurvival.police.poster.WantedPosterBlockEntity;
import dev.oneforallsurvival.role.RoleBook;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/** L'avis de recherche (lot P3, feature 63) : poser, écrire, copier, clore. */
@GameTestHolder("oneforallsurvival")
@PrefixGameTestTemplate(false)
public final class AvisGameTests {

    private static final String LOT = "police_avis";

    private AvisGameTests() {}

    private static void clicFace(ServerPlayer p, BlockPos pos, Direction face) {
        p.gameMode.useItemOn(p, p.serverLevel(), p.getMainHandItem(), InteractionHand.MAIN_HAND, new BlockHitResult(
                Vec3.atCenterOf(pos).add(Vec3.atLowerCornerOf(face.getNormal()).scale(0.5)), face, pos, false));
    }

    private static WantedPosterBlockEntity affiche(ServerLevel level, BlockPos pos) {
        return (WantedPosterBlockEntity) level.getBlockEntity(pos);
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void deuxAffichesDUneAffaireSeClosentEnsemble(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        ServerLevel level = helper.getLevel();
        try {
            helper.setBlock(new BlockPos(2, 2, 4), Blocks.STONE);
            helper.setBlock(new BlockPos(4, 2, 4), Blocks.STONE);
            BlockPos mur1 = helper.absolutePos(new BlockPos(2, 2, 4));
            BlockPos mur2 = helper.absolutePos(new BlockPos(4, 2, 4));
            BlockPos a1 = mur1.north();
            BlockPos a2 = mur2.north();
            ServerPlayer agent = MenottesGameTests.joueur(s, "Agent", RoleBook.POLICE_ROLE_ID, 3.5, 2.5).joueur();
            ServerPlayer civil = SerrureGameTests.citoyen(s, "Civil", 2.5, 2.5).joueur();
            JoueurDeTest voleur = SerrureGameTests.citoyen(s, "Voleur", 4.5, 2.5);
            long casier = CriminalRecords.get(level.getServer()).lines(voleur.uuid()).size();
            MenottesGameTests.enMain(agent, new ItemStack(PoliceRegistry.WANTED_POSTER_ITEM.get(), 3));
            clicFace(agent, mur1, Direction.NORTH);
            helper.assertTrue(level.getBlockState(a1).is(PoliceRegistry.WANTED_POSTER.get()), "posée contre le mur");
            helper.assertTrue(affiche(level, a1).shown() == null, "vierge");
            PosterRules.Text texte = new PosterRules.Text(voleur.joueur().getGameProfile().getName(), "vol de pommes", "chapeau rouge", "20 cuivres");
            helper.assertTrue(!PosterService.submit(civil, a1, texte), "un civil n'écrit rien");
            helper.assertTrue(PosterService.submit(agent, a1, texte), "le policier écrit");
            PosterCases.Case affaire = affiche(level, a1).shown();
            helper.assertTrue(affaire != null && affaire.number().matches("\\d{4}-\\d{4}"), "un numéro d'affaire");
            helper.assertTrue(CriminalRecords.get(level.getServer()).lines(voleur.uuid()).size() == casier + 1,
                    "au casier de la personne recherchée");
            clicFace(agent, a1, Direction.NORTH);
            clicFace(agent, mur2, Direction.NORTH);
            helper.assertTrue(affiche(level, a2).shown() != null
                    && affiche(level, a2).shown().number().equals(affaire.number()), "le tirage est lié");
            agent.getInventory().clearContent();
            agent.setShiftKeyDown(true);
            PosterService.used(civil, a1);
            helper.assertTrue(!affiche(level, a1).shown().closed(), "le civil ne clôt rien");
            PosterService.used(agent, a1);
            agent.setShiftKeyDown(false);
            helper.assertTrue(affiche(level, a1).shown().closed() && affiche(level, a2).shown().closed(),
                    "les deux affiches sont closes");
            helper.assertTrue(level.getBlockState(a2).getValue(WantedPosterBlock.CLOSED), "et le montrent");
            helper.assertTrue(CriminalRecords.get(level.getServer()).lines(voleur.uuid()).stream()
                    .anyMatch(l -> l.action() == PoliceAction.POSTER_CLOSE), "la clôture au casier");
            level.removeBlock(mur1, false);
            helper.assertTrue(!level.getBlockState(a1).is(PoliceRegistry.WANTED_POSTER.get()), "tombe sans son mur");
            level.removeBlock(a2, false);
        } finally {
            s.ranger();
        }
        helper.succeed();
    }
}
