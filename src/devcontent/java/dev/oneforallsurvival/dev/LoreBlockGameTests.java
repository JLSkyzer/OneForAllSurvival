package dev.oneforallsurvival.dev;

import com.mojang.authlib.GameProfile;
import dev.oneforallsurvival.lore.LoreCatalog;
import dev.oneforallsurvival.lore.LoreDocumentBlock;
import dev.oneforallsurvival.lore.LoreDocumentBlockEntity;
import dev.oneforallsurvival.lore.LoreDocumentItem;
import dev.oneforallsurvival.lore.LoreRegistry;
import dev.oneforallsurvival.lore.LoreShape;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;
import net.minecraft.server.players.ServerOpListEntry;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.piston.PistonBaseBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/**
 * Le document de lore posé (tâche 2 du plan des documents de lore) : incassable en survie, insensible au piston et à
 * l'explosion, forme par défaut tirée du catalogue, forme changée par le staff seul (créatif, accroupi), identifiant
 * gardé au rechargement, identifiant inconnu sans plantage. Un seul lot (7 tests).
 */
@GameTestHolder("oneforallsurvival")
@PrefixGameTestTemplate(false)
public final class LoreBlockGameTests {

    private static final String LOT = "lore";
    private static final BlockPos DOC = new BlockPos(2, 1, 2);
    private static final BlockPos JOUEUR = new BlockPos(2, 1, 4);

    private LoreBlockGameTests() {}

    private static void vider(GameTestHelper helper, BlockPos... positions) {
        for (BlockPos pos : positions) {
            helper.setBlock(pos, Blocks.AIR);
        }
    }

    private static void quitter(JoueurDeTest j) {
        if (j != null && j.connecte()) {
            j.quitter();
        }
    }

    private static JoueurDeTest joueur(GameTestHelper helper, String nom, GameType mode) {
        JoueurDeTest j = JoueurDeTest.rejoindre(helper.getLevel(), nom, helper.absoluteVec(Vec3.atBottomCenterOf(JOUEUR)));
        j.joueur().gameMode.changeGameModeForPlayer(mode);
        return j;
    }

    /** Le joueur de l'équipe : op de niveau 4 (retiré par {@link #retirerStaff}). */
    private static void faireStaff(JoueurDeTest j) {
        GameProfile profil = j.joueur().getGameProfile();
        j.joueur().getServer().getPlayerList().getOps().add(new ServerOpListEntry(profil, 4, false));
    }

    private static void retirerStaff(JoueurDeTest j) {
        if (j != null) {
            j.joueur().getServer().getPlayerList().getOps().remove(j.joueur().getGameProfile());
        }
    }

    private static BlockHitResult visee(GameTestHelper helper, BlockPos pos, Direction face) {
        return new BlockHitResult(helper.absoluteVec(Vec3.atCenterOf(pos)), face, helper.absolutePos(pos), false);
    }

    /** Pose le bloc par le jeu : l'objet du document dans la main, clic sur le dessus du plancher. */
    private static void poserParObjet(GameTestHelper helper, JoueurDeTest j, String id) {
        // Le sol du gabarit n'est pas à la hauteur qu'on croit : on pose une pierre dessous pour cliquer sur du solide.
        helper.setBlock(DOC.below(), Blocks.STONE);
        helper.setBlock(DOC, Blocks.AIR);
        ItemStack pile = LoreDocumentItem.stackFor(LoreCatalog.get().find(id).orElseThrow());
        j.joueur().setItemInHand(InteractionHand.MAIN_HAND, pile);
        j.joueur().gameMode.useItemOn(j.joueur(), helper.getLevel(), pile, InteractionHand.MAIN_HAND,
                visee(helper, DOC.below(), Direction.UP));
    }

    private static LoreDocumentBlockEntity entite(GameTestHelper helper, BlockPos pos) {
        helper.assertTrue(helper.getBlockEntity(pos) instanceof LoreDocumentBlockEntity,
                "un LoreDocumentBlockEntity était attendu en " + pos + ", vu " + helper.getBlockEntity(pos));
        return (LoreDocumentBlockEntity) helper.getBlockEntity(pos);
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void incassableEnSurvie(GameTestHelper helper) {
        vider(helper, DOC);
        helper.setBlock(DOC, LoreRegistry.DOCUMENT.get());
        JoueurDeTest j = null;
        try {
            j = joueur(helper, "Lecteur_lore_survie", GameType.SURVIVAL);
            BlockState etat = helper.getBlockState(DOC);
            BlockPos abs = helper.absolutePos(DOC);
            helper.assertTrue(etat.getDestroySpeed(helper.getLevel(), abs) < 0,
                    "dureté attendue négative, vue " + etat.getDestroySpeed(helper.getLevel(), abs));
            helper.assertTrue(etat.getDestroyProgress(j.joueur(), helper.getLevel(), abs) == 0.0F,
                    "progression de casse attendue nulle, vue " + etat.getDestroyProgress(j.joueur(), helper.getLevel(), abs));
            j.joueur().gameMode.handleBlockBreakAction(abs, ServerboundPlayerActionPacket.Action.START_DESTROY_BLOCK,
                    Direction.UP, 320, 0);
            helper.assertTrue(helper.getBlockState(DOC).is(LoreRegistry.DOCUMENT.get()),
                    "le document devait rester en survie, vu " + helper.getBlockState(DOC));
            vider(helper, DOC);
            helper.succeed();
        } finally {
            quitter(j);
        }
    }

    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 100)
    public static void lePistonNePoussePas(GameTestHelper helper) {
        BlockPos piston = new BlockPos(1, 1, 2);
        BlockPos temoinPiston = new BlockPos(1, 1, 4);
        BlockPos temoin = new BlockPos(2, 1, 4);
        vider(helper, DOC, piston, temoinPiston, temoin, new BlockPos(3, 1, 4), new BlockPos(1, 2, 2),
                new BlockPos(1, 2, 4));
        helper.setBlock(DOC, LoreRegistry.DOCUMENT.get());
        helper.setBlock(temoin, Blocks.DIRT);
        helper.setBlock(piston, Blocks.PISTON.defaultBlockState().setValue(PistonBaseBlock.FACING, Direction.EAST));
        helper.setBlock(temoinPiston, Blocks.PISTON.defaultBlockState().setValue(PistonBaseBlock.FACING, Direction.EAST));
        helper.setBlock(new BlockPos(1, 2, 2), Blocks.REDSTONE_BLOCK);
        helper.setBlock(new BlockPos(1, 2, 4), Blocks.REDSTONE_BLOCK);
        helper.startSequence()
                // Le piston témoin pousse la terre : le piston de l'essai est réel et alimenté.
                .thenWaitUntil(() -> helper.assertTrue(helper.getBlockState(new BlockPos(3, 1, 4)).is(Blocks.DIRT),
                        "le piston témoin devait pousser la terre"))
                .thenExecute(() -> {
                    helper.assertTrue(helper.getBlockState(DOC).is(LoreRegistry.DOCUMENT.get()),
                            "le document ne devait pas bouger, vu " + helper.getBlockState(DOC));
                    helper.assertTrue(helper.getBlockEntity(DOC) instanceof LoreDocumentBlockEntity,
                            "son bloc d'entité devait rester");
                    helper.assertTrue(!helper.getBlockState(piston).getValue(PistonBaseBlock.EXTENDED),
                            "le piston bloqué ne devait pas s'étendre");
                    vider(helper, DOC, piston, temoinPiston, temoin, new BlockPos(3, 1, 4), new BlockPos(1, 2, 2),
                            new BlockPos(1, 2, 4));
                })
                .thenSucceed();
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void explosionSansEffet(GameTestHelper helper) {
        BlockPos centre = new BlockPos(2, 1, 3);
        BlockPos doc = new BlockPos(3, 1, 3);
        BlockPos temoin = new BlockPos(1, 1, 3);
        vider(helper, centre, doc, temoin);
        helper.setBlock(doc, LoreRegistry.DOCUMENT.get());
        helper.setBlock(temoin, Blocks.DIRT); // symétrique : prouve que les rayons touchent aussi le côté du document
        Vec3 c = helper.absoluteVec(Vec3.atCenterOf(centre));
        helper.getLevel().explode(null, c.x, c.y, c.z, 4.0F, Level.ExplosionInteraction.BLOCK);
        helper.assertTrue(helper.getBlockState(temoin).isAir(),
                "le témoin (terre) devait sauter : l'explosion a eu lieu, vu " + helper.getBlockState(temoin));
        helper.assertTrue(helper.getBlockState(doc).is(LoreRegistry.DOCUMENT.get()),
                "le document devait résister, vu " + helper.getBlockState(doc));
        helper.assertTrue(helper.getBlockEntity(doc) instanceof LoreDocumentBlockEntity, "son bloc d'entité devait tenir");
        vider(helper, doc);
        helper.succeed();
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void formeParDefaut(GameTestHelper helper) {
        JoueurDeTest j = null;
        try {
            j = joueur(helper, "Poseur_lore_defaut", GameType.SURVIVAL);
            poserParObjet(helper, j, "MAT-003");
            BlockState etat = helper.getBlockState(DOC);
            helper.assertTrue(etat.is(LoreRegistry.DOCUMENT.get()), "le document devait être posé, vu " + etat);
            helper.assertTrue(etat.getValue(LoreDocumentBlock.SHAPE) == LoreShape.NOTEBOOK,
                    "forme attendue NOTEBOOK, vue " + etat.getValue(LoreDocumentBlock.SHAPE));
            helper.assertTrue("MAT-003".equals(entite(helper, DOC).documentId()),
                    "identifiant attendu MAT-003, vu " + entite(helper, DOC).documentId());
            // Une enregistrement prend la cassette ; la pose se fait face au joueur (orientation horizontale).
            poserParObjet(helper, j, "AUD-001");
            helper.assertTrue(helper.getBlockState(DOC).getValue(LoreDocumentBlock.SHAPE) == LoreShape.CASSETTE,
                    "forme attendue CASSETTE, vue " + helper.getBlockState(DOC));
            vider(helper, DOC);
            helper.succeed();
        } finally {
            quitter(j);
        }
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void staffFaitDefilerLaForme(GameTestHelper helper) {
        vider(helper, DOC);
        helper.setBlock(DOC, LoreRegistry.DOCUMENT.get().defaultBlockState().setValue(LoreDocumentBlock.SHAPE, LoreShape.NOTEBOOK));
        entite(helper, DOC).setDocumentId("MAT-003");
        JoueurDeTest staff = null;
        JoueurDeTest simple = null;
        JoueurDeTest creatifSansDroits = null;
        try {
            staff = joueur(helper, "Staff_lore_forme", GameType.CREATIVE);
            faireStaff(staff);
            staff.joueur().setShiftKeyDown(true);
            staff.joueur().gameMode.useItemOn(staff.joueur(), helper.getLevel(), ItemStack.EMPTY, InteractionHand.MAIN_HAND,
                    visee(helper, DOC, Direction.UP));
            LoreShape apres = helper.getBlockState(DOC).getValue(LoreDocumentBlock.SHAPE);
            helper.assertTrue(apres == LoreShape.NOTEBOOK.next(), "le staff devait passer à " + LoreShape.NOTEBOOK.next() + ", vu " + apres);
            helper.assertTrue("MAT-003".equals(entite(helper, DOC).documentId()), "l'identifiant ne doit pas bouger");

            simple = joueur(helper, "Simple_lore_forme", GameType.SURVIVAL);
            simple.joueur().setShiftKeyDown(true);
            simple.joueur().gameMode.useItemOn(simple.joueur(), helper.getLevel(), ItemStack.EMPTY, InteractionHand.MAIN_HAND,
                    visee(helper, DOC, Direction.UP));
            helper.assertTrue(helper.getBlockState(DOC).getValue(LoreDocumentBlock.SHAPE) == apres,
                    "un joueur sans droits ne change pas la forme, vu " + helper.getBlockState(DOC).getValue(LoreDocumentBlock.SHAPE));

            // Créatif sans les droits du staff (pas op) : rien non plus.
            creatifSansDroits = joueur(helper, "Creatif_lore_forme", GameType.CREATIVE);
            creatifSansDroits.joueur().setShiftKeyDown(true);
            creatifSansDroits.joueur().gameMode.useItemOn(creatifSansDroits.joueur(), helper.getLevel(), ItemStack.EMPTY,
                    InteractionHand.MAIN_HAND, visee(helper, DOC, Direction.UP));
            helper.assertTrue(helper.getBlockState(DOC).getValue(LoreDocumentBlock.SHAPE) == apres,
                    "un créatif sans droits ne change pas la forme, vu " + helper.getBlockState(DOC).getValue(LoreDocumentBlock.SHAPE));
            vider(helper, DOC);
            helper.succeed();
        } finally {
            retirerStaff(staff);
            quitter(staff);
            quitter(simple);
            quitter(creatifSansDroits);
        }
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void idConserveAuRechargement(GameTestHelper helper) {
        vider(helper, DOC);
        helper.setBlock(DOC, LoreRegistry.DOCUMENT.get());
        LoreDocumentBlockEntity be = entite(helper, DOC);
        be.setDocumentId("MAT-007");
        CompoundTag sauve = be.saveWithoutMetadata();
        helper.assertTrue("MAT-007".equals(sauve.getString("document")), "clé NBT \"document\" attendue, vu " + sauve);
        helper.assertTrue("MAT-007".equals(be.getUpdateTag().getString("document")),
                "l'identifiant doit partir au client, vu " + be.getUpdateTag());
        helper.assertTrue(be.getUpdatePacket() != null, "un paquet de mise à jour était attendu");
        LoreDocumentBlockEntity neuve = new LoreDocumentBlockEntity(helper.absolutePos(DOC), helper.getBlockState(DOC));
        helper.assertTrue(neuve.documentId().isEmpty(), "une entité neuve n'a pas d'identifiant");
        neuve.load(sauve);
        helper.assertTrue("MAT-007".equals(neuve.documentId()), "identifiant attendu MAT-007, vu " + neuve.documentId());
        vider(helper, DOC);
        helper.succeed();
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void idInconnuNePlantePas(GameTestHelper helper) {
        vider(helper, DOC);
        helper.setBlock(DOC, LoreRegistry.DOCUMENT.get());
        LoreDocumentBlockEntity be = entite(helper, DOC);
        CompoundTag tag = new CompoundTag();
        tag.putString("document", "XX-000");
        be.load(tag);
        helper.assertTrue("XX-000".equals(be.documentId()), "l'entité devait se charger avec XX-000");
        JoueurDeTest j = null;
        try {
            j = joueur(helper, "Lecteur_lore_inconnu", GameType.SURVIVAL);
            j.clesRecues();
            j.joueur().gameMode.useItemOn(j.joueur(), helper.getLevel(), ItemStack.EMPTY, InteractionHand.MAIN_HAND,
                    visee(helper, DOC, Direction.UP));
            List<String> cles = j.clesRecues();
            helper.assertTrue(cles.contains("message.oneforallsurvival.lore.unknown_document"),
                    "message \u00ab document introuvable \u00bb attendu, vu " + cles);
            helper.assertTrue(LoreCatalog.get().find("XX-000").isEmpty(), "XX-000 ne doit pas être au catalogue");
            helper.assertTrue(helper.getBlockState(DOC).is(LoreRegistry.DOCUMENT.get()), "le bloc doit rester");
            vider(helper, DOC);
            helper.succeed();
        } finally {
            quitter(j);
        }
    }
}
