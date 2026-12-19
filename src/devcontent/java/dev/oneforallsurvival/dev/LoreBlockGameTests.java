package dev.oneforallsurvival.dev;

import dev.oneforallsurvival.lore.LoreCatalog;
import dev.oneforallsurvival.lore.LoreDocument;
import dev.oneforallsurvival.lore.LoreDocumentBlock;
import dev.oneforallsurvival.lore.LoreDocumentItem;
import dev.oneforallsurvival.lore.LoreNetwork;
import dev.oneforallsurvival.lore.LoreRegistry;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.piston.PistonBaseBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/**
 * Les documents de lore posés et en main (un bloc et un objet par document) : incassables en survie, insensibles au
 * piston et à l'explosion, clic droit sur le bloc, dans le vide et sur un bloc quelconque avec l'objet = paquet d'ouverture
 * du bon document, pose accroupi seulement, identifiant inconnu sans plantage. Un seul lot (8 tests).
 */
@GameTestHolder("oneforallsurvival")
@PrefixGameTestTemplate(false)
public final class LoreBlockGameTests {

    private static final String LOT = "lore";
    private static final String LOT_REGISTRE = "lore_registre";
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

    private static BlockHitResult visee(GameTestHelper helper, BlockPos pos, Direction face) {
        return new BlockHitResult(helper.absoluteVec(Vec3.atCenterOf(pos)), face, helper.absolutePos(pos), false);
    }

    private static Block bloc(String id) {
        return LoreRegistry.entry(id).block().get();
    }

    private static Item objet(String id) {
        return LoreRegistry.entry(id).item().get();
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void incassableEnSurvie(GameTestHelper helper) {
        vider(helper, DOC);
        helper.setBlock(DOC, bloc("MAT-001"));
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
            helper.assertTrue(helper.getBlockState(DOC).is(bloc("MAT-001")),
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
        helper.setBlock(DOC, bloc("AUD-001"));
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
                    helper.assertTrue(helper.getBlockState(DOC).is(bloc("AUD-001")),
                            "le document ne devait pas bouger, vu " + helper.getBlockState(DOC));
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
        helper.setBlock(doc, bloc("COM-001"));
        helper.setBlock(temoin, Blocks.DIRT); // symétrique : prouve que les rayons touchent aussi le côté du document
        Vec3 c = helper.absoluteVec(Vec3.atCenterOf(centre));
        helper.getLevel().explode(null, c.x, c.y, c.z, 4.0F, Level.ExplosionInteraction.BLOCK);
        helper.assertTrue(helper.getBlockState(temoin).isAir(),
                "le témoin (terre) devait sauter : l'explosion a eu lieu, vu " + helper.getBlockState(temoin));
        helper.assertTrue(helper.getBlockState(doc).is(bloc("COM-001")),
                "le document devait résister, vu " + helper.getBlockState(doc));
        vider(helper, doc);
        helper.succeed();
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void clicDroitSurLeBlocOuvreLeDocument(GameTestHelper helper) {
        vider(helper, DOC);
        helper.setBlock(DOC, bloc("MAT-007"));
        JoueurDeTest j = null;
        try {
            j = joueur(helper, "Lecteur_lore_bloc", GameType.SURVIVAL);
            j.ouverturesLoreRecues();
            j.joueur().gameMode.useItemOn(j.joueur(), helper.getLevel(), ItemStack.EMPTY, InteractionHand.MAIN_HAND,
                    visee(helper, DOC, Direction.UP));
            var recus = j.ouverturesLoreRecues();
            helper.assertTrue(recus.size() == 1 && "MAT-007".equals(recus.get(0).documentId()),
                    "un paquet d'ouverture de MAT-007 était attendu, vu " + recus);
            helper.assertTrue(helper.getBlockState(DOC).is(bloc("MAT-007")), "le bloc doit rester");
            vider(helper, DOC);
            helper.succeed();
        } finally {
            quitter(j);
        }
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void clicDroitAvecLObjetLitSansPoser(GameTestHelper helper) {
        helper.setBlock(DOC.below(), Blocks.STONE);
        helper.setBlock(DOC, Blocks.AIR);
        JoueurDeTest j = null;
        try {
            j = joueur(helper, "Lecteur_lore_objet", GameType.SURVIVAL);
            ItemStack pile = new ItemStack(objet("AUD-003"));
            j.joueur().setItemInHand(InteractionHand.MAIN_HAND, pile);
            j.ouverturesLoreRecues();
            // dans le vide
            j.joueur().gameMode.useItem(j.joueur(), helper.getLevel(), pile, InteractionHand.MAIN_HAND);
            var recus = j.ouverturesLoreRecues();
            helper.assertTrue(recus.size() == 1 && "AUD-003".equals(recus.get(0).documentId()),
                    "lecture dans le vide : AUD-003 attendu, vu " + recus);
            // sur un bloc quelconque, debout : lit, ne pose rien
            j.joueur().gameMode.useItemOn(j.joueur(), helper.getLevel(), pile, InteractionHand.MAIN_HAND,
                    visee(helper, DOC.below(), Direction.UP));
            recus = j.ouverturesLoreRecues();
            helper.assertTrue(recus.size() == 1 && "AUD-003".equals(recus.get(0).documentId()),
                    "lecture sur un bloc : AUD-003 attendu, vu " + recus);
            helper.assertTrue(helper.getBlockState(DOC).isAir(), "debout, rien ne se pose, vu " + helper.getBlockState(DOC));
            helper.assertTrue(j.joueur().getItemInHand(InteractionHand.MAIN_HAND).getCount() == 1, "l'objet n'est pas consommé");
            helper.setBlock(DOC.below(), Blocks.AIR);
            helper.succeed();
        } finally {
            quitter(j);
        }
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void accroupiPoseLeBlocDuMemeDocument(GameTestHelper helper) {
        helper.setBlock(DOC.below(), Blocks.STONE);
        helper.setBlock(DOC, Blocks.AIR);
        JoueurDeTest j = null;
        try {
            j = joueur(helper, "Poseur_lore", GameType.SURVIVAL);
            ItemStack pile = new ItemStack(objet("MAT-003"));
            j.joueur().setItemInHand(InteractionHand.MAIN_HAND, pile);
            j.joueur().setShiftKeyDown(true);
            j.ouverturesLoreRecues();
            j.joueur().gameMode.useItemOn(j.joueur(), helper.getLevel(), pile, InteractionHand.MAIN_HAND,
                    visee(helper, DOC.below(), Direction.UP));
            BlockState etat = helper.getBlockState(DOC);
            helper.assertTrue(etat.is(bloc("MAT-003")), "MAT-003 devait être posé, vu " + etat);
            helper.assertTrue(etat.hasProperty(LoreDocumentBlock.FACING), "bloc orienté");
            helper.assertTrue(j.ouverturesLoreRecues().isEmpty(), "poser n'ouvre rien");
            helper.assertTrue(j.joueur().getItemInHand(InteractionHand.MAIN_HAND).isEmpty(), "l'objet posé est consommé");
            // forme plate : hauteur de 1 à 4 px, la même pour l'ombre et la collision
            var forme = etat.getShape(helper.getLevel(), helper.absolutePos(DOC));
            helper.assertTrue(forme.max(Direction.Axis.Y) >= 1.0 / 16 && forme.max(Direction.Axis.Y) <= 4.0 / 16 + 1e-6,
                    "hauteur 1 à 4 px, vue " + forme.max(Direction.Axis.Y) * 16);
            helper.assertTrue(forme.equals(etat.getCollisionShape(helper.getLevel(), helper.absolutePos(DOC))),
                    "ombre et collision identiques");
            vider(helper, DOC);
            helper.setBlock(DOC.below(), Blocks.AIR);
            helper.succeed();
        } finally {
            quitter(j);
        }
    }

    @GameTest(template = "test/plancher", batch = LOT_REGISTRE)
    public static void unBlocEtUnObjetParDocument(GameTestHelper helper) {
        Set<Block> blocs = new HashSet<>();
        Set<Item> objets = new HashSet<>();
        for (LoreDocument d : LoreCatalog.get().all()) {
            LoreRegistry.Entry e = LoreRegistry.entry(d.id());
            helper.assertTrue(e != null, "document non enregistré : " + d.id());
            helper.assertTrue(blocs.add(e.block().get()) && objets.add(e.item().get()), "doublon pour " + d.id());
            helper.assertTrue(e.item().get() instanceof LoreDocumentItem li && li.document().equals(d)
                    && ((LoreDocumentItem) e.item().get()).getBlock() == e.block().get(), "objet et bloc de " + d.id());
            helper.assertTrue(e.block().getId().getPath().equals(d.registryName()), "nom " + e.block().getId());
        }
        helper.assertTrue(blocs.size() == 22 && LoreRegistry.entries().size() == 22, "22 documents attendus, vu " + blocs.size());
        helper.succeed();
    }

    /** L'onglet montre les 22 documents, dans l'ordre du manifeste, à un joueur sans aucun droit (plus de condition d'op). */
    @GameTest(template = "test/plancher", batch = LOT_REGISTRE)
    public static void ongletMontreToutSansDroits(GameTestHelper helper) {
        net.minecraft.world.item.CreativeModeTabs.tryRebuildTabContents(net.minecraft.world.flag.FeatureFlags.DEFAULT_FLAGS,
                false, helper.getLevel().registryAccess());
        var tab = LoreRegistry.TAB.get();
        List<ItemStack> piles = List.copyOf(tab.getDisplayItems());
        List<LoreDocument> attendus = LoreCatalog.get().all();
        helper.assertTrue(piles.size() == attendus.size() && piles.size() == 22,
                "22 documents attendus sans droits, vu " + piles.size());
        for (int i = 0; i < attendus.size(); i++) {
            helper.assertTrue(piles.get(i).getItem() == objet(attendus.get(i).id()),
                    "ordre du manifeste : rang " + i + " attendu " + attendus.get(i).id() + ", vu " + piles.get(i));
        }
        helper.assertTrue(!tab.getIconItem().isEmpty(), "l'onglet a une icône");
        helper.succeed();
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void idInconnuNePlantePas(GameTestHelper helper) {
        JoueurDeTest j = null;
        try {
            j = joueur(helper, "Lecteur_lore_inconnu", GameType.SURVIVAL);
            j.clesRecues();
            j.ouverturesLoreRecues();
            LoreNetwork.openDocument(j.joueur(), "XX-000");
            List<String> cles = j.clesRecues();
            helper.assertTrue(cles.contains("message.oneforallsurvival.lore.unknown_document"),
                    "message « document introuvable » attendu, vu " + cles);
            helper.assertTrue(j.ouverturesLoreRecues().isEmpty(), "aucun paquet pour un identifiant inconnu");
            helper.assertTrue(LoreCatalog.get().find("XX-000").isEmpty(), "XX-000 ne doit pas être au catalogue");
            // et un identifiant connu envoie bien son paquet
            LoreNetwork.openDocument(j.joueur(), "COM-004");
            var recus = j.ouverturesLoreRecues();
            helper.assertTrue(recus.size() == 1 && "COM-004".equals(recus.get(0).documentId()), "COM-004 attendu, vu " + recus);
            helper.succeed();
        } finally {
            quitter(j);
        }
    }
}
