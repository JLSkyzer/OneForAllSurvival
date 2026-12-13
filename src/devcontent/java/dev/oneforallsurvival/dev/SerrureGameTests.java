package dev.oneforallsurvival.dev;

import dev.oneforallsurvival.police.PoliceRegistry;
import dev.oneforallsurvival.police.lock.LockCodes;
import dev.oneforallsurvival.police.lock.LockStore;
import dev.oneforallsurvival.police.lock.Locks;
import dev.oneforallsurvival.role.RoleBook;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.EntityType;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraft.world.level.block.piston.PistonBaseBlock;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.Container;
import net.minecraft.util.RandomSource;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.inventory.TransientCraftingContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.level.block.state.properties.DoorHingeSide;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/** Les serrures (lot P3) : posées, respectées et reprises par de vrais clics de joueurs d'essai. */
@GameTestHolder("oneforallsurvival")
@PrefixGameTestTemplate(false)
public final class SerrureGameTests {

    private static final String LOT = "police_serrures";

    private SerrureGameTests() {}

    static JoueurDeTest citoyen(SoinsGameTests.Scene s, String nom, double x, double z) {
        JoueurDeTest j = MenottesGameTests.joueur(s, nom, RoleBook.DEFAULT_ROLE_ID, x, z);
        // Le serveur de GameTests est en créatif : un créatif ne consomme rien, ce qui masquerait la pose.
        j.joueur().setGameMode(GameType.SURVIVAL);
        return j;
    }

    static void verifie(GameTestHelper helper, boolean condition, String message) {
        helper.assertTrue(condition, message);
    }

    /** Le clic droit d'un joueur sur une case, avec ce qu'il a en main principale. */
    static void clic(ServerPlayer p, BlockPos pos) {
        p.gameMode.useItemOn(p, p.serverLevel(), p.getMainHandItem(), InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(pos).add(0, 0.5, 0), Direction.UP, pos, false));
    }

    /** Ouvre-t-il un coffre à ce clic ? Le menu est refermé ensuite. */
    static boolean ouvreCoffre(ServerPlayer p, BlockPos pos) {
        ItemStack tenu = p.getMainHandItem();
        clic(p, pos);
        boolean ouvert = p.containerMenu instanceof ChestMenu;
        p.closeContainer();
        verifie0(tenu == p.getMainHandItem());
        return ouvert;
    }

    private static void verifie0(boolean condition) {
        if (!condition) {
            throw new IllegalStateException("la main a changé pendant le clic");
        }
    }

    /** Pose une serrure sur la case et rend la clé reçue (retirée de l'inventaire du poseur si {@code garde} est faux). */
    static ItemStack poser(GameTestHelper helper, ServerPlayer p, BlockPos pos) {
        MenottesGameTests.enMain(p, new ItemStack(PoliceRegistry.LOCK.get()));
        clic(p, pos);
        // La clé reçue peut tomber dans la case laissée vide : on compte les serrures, pas ce que tient la main.
        verifie(helper, p.getInventory().countItem(PoliceRegistry.LOCK.get()) == 0, "la serrure n'a pas été consommée");
        for (int slot = 0; slot < p.getInventory().getContainerSize(); slot++) {
            ItemStack stack = p.getInventory().getItem(slot);
            if (stack.is(PoliceRegistry.KEY.get())) {
                return stack;
            }
        }
        helper.fail("aucune clé reçue");
        return ItemStack.EMPTY;
    }

    static BlockPos coffre(GameTestHelper helper, BlockPos relative) {
        helper.setBlock(relative.below(), Blocks.STONE);
        helper.setBlock(relative, Blocks.CHEST);
        BlockPos pos = helper.absolutePos(relative);
        oublier(helper.getLevel(), pos);
        return pos;
    }

    /** La moitié basse d'une porte de chêne fermée. */
    static BlockPos porte(GameTestHelper helper, BlockPos relative) {
        helper.setBlock(relative.below(), Blocks.STONE);
        BlockState bas = Blocks.OAK_DOOR.defaultBlockState().setValue(DoorBlock.FACING, Direction.NORTH);
        BlockPos pos = helper.absolutePos(relative);
        oublier(helper.getLevel(), pos);
        oublier(helper.getLevel(), pos.above());
        helper.getLevel().setBlock(pos, bas, 2);
        helper.getLevel().setBlock(pos.above(), bas.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER), 2);
        return pos;
    }

    static boolean ouverte(GameTestHelper helper, BlockPos pos) {
        return helper.getLevel().getBlockState(pos).getValue(DoorBlock.OPEN);
    }

    static void oublier(ServerLevel level, BlockPos pos) {
        LockStore.get(level).remove(pos);
    }

    /** La porte coulissante de Create redéfinit redstone, appui et battant voisin : avec le pack seulement. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void laPorteCoulissanteDeCreateTientAussi(GameTestHelper helper) {
        if (!ModList.get().isLoaded("create")) {
            helper.succeed();
            return;
        }
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        ServerLevel level = helper.getLevel();
        try {
            BlockState porte = BuiltInRegistries.BLOCK.get(new ResourceLocation("create", "andesite_door"))
                    .defaultBlockState().setValue(DoorBlock.FACING, Direction.NORTH);
            BlockPos fermee = helper.absolutePos(new BlockPos(3, 1, 3));
            BlockPos voisine = fermee.east();
            for (BlockPos bas : new BlockPos[] {fermee, voisine}) {
                level.setBlock(bas.below(), Blocks.STONE.defaultBlockState(), 2);
                oublier(level, bas);
                oublier(level, bas.above());
                BlockState battant = porte.setValue(DoorBlock.HINGE,
                        bas.equals(fermee) ? DoorHingeSide.LEFT : DoorHingeSide.RIGHT);
                level.setBlock(bas, battant, 2);
                level.setBlock(bas.above(), battant.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER), 2);
            }
            ServerPlayer robin = citoyen(s, "Robin", 2.5, 2.5).joueur();
            ServerPlayer autre = citoyen(s, "Voisin", 4.5, 2.5).joueur();
            poser(helper, robin, fermee);
            clic(autre, voisine);
            verifie(helper, !ouverte(helper, fermee), "le battant voisin n'entraîne pas la porte fermée à clé");
            level.setBlock(fermee.west(), Blocks.REDSTONE_BLOCK.defaultBlockState(), 3);
            verifie(helper, !ouverte(helper, fermee), "la redstone ne l'ouvre pas");
            level.setBlock(fermee.west(), Blocks.AIR.defaultBlockState(), 3);
            level.setBlock(fermee.below(), Blocks.AIR.defaultBlockState(), 3);
            verifie(helper, level.getBlockState(fermee).getBlock() == porte.getBlock(), "elle tient sans appui");
            for (BlockPos bas : new BlockPos[] {fermee, voisine}) {
                oublier(level, bas);
                oublier(level, bas.above());
                level.setBlock(bas.above(), Blocks.AIR.defaultBlockState(), 2);
                level.setBlock(bas, Blocks.AIR.defaultBlockState(), 2);
            }
        } finally {
            s.ranger();
        }
        helper.succeed();
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void seuleLaCleOuvre(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            BlockPos pos = coffre(helper, new BlockPos(3, 1, 3));
            ServerPlayer robin = citoyen(s, "Robin", 2.5, 2.5).joueur();
            ServerPlayer voisin = citoyen(s, "Voisin", 4.5, 2.5).joueur();
            verifie(helper, ouvreCoffre(voisin, pos), "le coffre libre doit s'ouvrir");
            ItemStack cle = poser(helper, robin, pos);
            verifie(helper, Locks.isShut(helper.getLevel(), pos), "le coffre doit être fermé");
            verifie(helper, !ouvreCoffre(voisin, pos), "sans clé le coffre reste fermé");
            verifie(helper, ouvreCoffre(robin, pos), "le porteur de la clé ouvre");
            voisin.getInventory().add(cle.copy());
            verifie(helper, ouvreCoffre(voisin, pos), "la clé ouvre dans toutes les mains");
            oublier(helper.getLevel(), pos);
        } finally {
            s.ranger();
        }
        helper.succeed();
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void laPorteSeFermeDesDeuxMoities(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            BlockPos bas = porte(helper, new BlockPos(3, 1, 3));
            ServerPlayer robin = citoyen(s, "Robin", 2.5, 2.5).joueur();
            ServerPlayer voisin = citoyen(s, "Voisin", 4.5, 2.5).joueur();
            poser(helper, robin, bas.above());
            clic(voisin, bas);
            clic(voisin, bas.above());
            verifie(helper, !ouverte(helper, bas), "la porte fermée à clé ne bouge pas");
            clic(robin, bas);
            verifie(helper, ouverte(helper, bas), "la clé ouvre par le bas");
            verifie(helper, Locks.isShut(helper.getLevel(), bas.above()), "le haut porte la serrure");
            oublier(helper.getLevel(), bas);
            oublier(helper.getLevel(), bas.above());
        } finally {
            s.ranger();
        }
        helper.succeed();
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void casserDemandeLaCleEtRendLaSerrure(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            BlockPos pos = coffre(helper, new BlockPos(3, 1, 3));
            ServerPlayer robin = citoyen(s, "Robin", 2.5, 2.5).joueur();
            ServerPlayer voisin = citoyen(s, "Voisin", 4.5, 2.5).joueur();
            ItemStack cle = poser(helper, robin, pos);
            UUID numero = LockCodes.read(cle);
            verifie(helper, !voisin.gameMode.destroyBlock(pos), "sans clé, pas de casse");
            verifie(helper, helper.getLevel().getBlockState(pos).is(Blocks.CHEST), "le coffre est toujours là");
            verifie(helper, robin.gameMode.destroyBlock(pos), "le porteur de la clé casse son coffre");
            boolean rendue = helper.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(2)).stream()
                    .anyMatch(e -> e.getItem().is(PoliceRegistry.LOCK.get()) && numero.equals(LockCodes.read(e.getItem())));
            verifie(helper, rendue, "la serrure doit tomber avec son numéro");
            verifie(helper, LockStore.get(helper.getLevel()).at(pos).isEmpty(), "la serrure est oubliée");
            helper.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(3))
                    .forEach(ItemEntity::discard);
        } finally {
            s.ranger();
        }
        helper.succeed();
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void accroupiAvecLaCleLaSerrureSeReprend(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            BlockPos pos = coffre(helper, new BlockPos(3, 1, 3));
            ServerPlayer robin = citoyen(s, "Robin", 2.5, 2.5).joueur();
            ServerPlayer voisin = citoyen(s, "Voisin", 4.5, 2.5).joueur();
            ItemStack cle = poser(helper, robin, pos);
            UUID numero = LockCodes.read(cle);
            // Une autre clé ne reprend rien.
            MenottesGameTests.enMain(voisin,
                    LockCodes.write(new ItemStack(PoliceRegistry.KEY.get()), UUID.randomUUID()));
            voisin.setShiftKeyDown(true);
            clic(voisin, pos);
            voisin.setShiftKeyDown(false);
            verifie(helper, Locks.isShut(helper.getLevel(), pos), "une autre clé ne reprend pas la serrure");
            MenottesGameTests.enMain(robin, cle.copy());
            robin.setShiftKeyDown(true);
            clic(robin, pos);
            robin.setShiftKeyDown(false);
            verifie(helper, !Locks.isShut(helper.getLevel(), pos), "la serrure doit être reprise");
            boolean dansLeSac = false;
            for (int slot = 0; slot < robin.getInventory().getContainerSize(); slot++) {
                ItemStack stack = robin.getInventory().getItem(slot);
                dansLeSac |= stack.is(PoliceRegistry.LOCK.get()) && numero.equals(LockCodes.read(stack));
            }
            verifie(helper, dansLeSac, "la serrure reprise garde son numéro");
            // Reposée, la même clé rouvre.
            robin.setShiftKeyDown(false);
        } finally {
            s.ranger();
        }
        helper.succeed();
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void laCleSeCopieEtLOriginalReste(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            ServerPlayer robin = citoyen(s, "Robin", 2.5, 2.5).joueur();
            UUID numero = UUID.randomUUID();
            TransientCraftingContainer grille = new TransientCraftingContainer(robin.containerMenu, 2, 2);
            grille.setItem(0, LockCodes.write(new ItemStack(PoliceRegistry.KEY.get()), numero));
            grille.setItem(1, new ItemStack(Items.IRON_NUGGET));
            CraftingRecipe recette = helper.getLevel().getRecipeManager()
                    .getRecipeFor(RecipeType.CRAFTING, grille, helper.getLevel()).orElse(null);
            verifie(helper, recette != null, "la copie de clé doit exister sur la table");
            ItemStack copie = recette.assemble(grille, helper.getLevel().registryAccess());
            verifie(helper, copie.is(PoliceRegistry.KEY.get()) && numero.equals(LockCodes.read(copie))
                    && copie.getCount() == 1, "copie du même numéro");
            verifie(helper, recette.getRemainingItems(grille).get(0).is(PoliceRegistry.KEY.get()), "l'original reste");
            grille.setItem(0, new ItemStack(PoliceRegistry.KEY.get()));
            verifie(helper, !recette.matches(grille, helper.getLevel()), "une clé sans numéro ne se copie pas");
        } finally {
            s.ranger();
        }
        helper.succeed();
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void unCoffrePoseACoteNEntrePasSousLaSerrure(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            BlockPos pos = coffre(helper, new BlockPos(3, 1, 3));
            helper.setBlock(new BlockPos(4, 0, 3), Blocks.STONE);
            BlockPos voisinPos = helper.absolutePos(new BlockPos(4, 1, 3));
            helper.getLevel().setBlock(pos, Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING,
                    Direction.NORTH), 3);
            ServerPlayer robin = citoyen(s, "Robin", 2.5, 2.5).joueur();
            ServerPlayer voisin = citoyen(s, "Voisin", 4.5, 1.5).joueur();
            poser(helper, robin, pos);
            voisin.setYRot(0F);
            MenottesGameTests.enMain(voisin, new ItemStack(Items.CHEST));
            clic(voisin, voisinPos.below());
            BlockState posee = helper.getLevel().getBlockState(voisinPos);
            verifie(helper, posee.is(Blocks.CHEST), "le coffre du voisin doit être posé");
            verifie(helper, posee.getValue(ChestBlock.TYPE) == ChestType.SINGLE, "il reste simple");
            verifie(helper, helper.getLevel().getBlockState(pos).getValue(ChestBlock.TYPE) == ChestType.SINGLE,
                    "le coffre verrouillé aussi");
            verifie(helper, !Locks.isShut(helper.getLevel(), voisinPos), "son coffre n'est pas verrouillé");
            oublier(helper.getLevel(), pos);
        } finally {
            s.ranger();
        }
        helper.succeed();
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void unDoubleCoffreEstFermeDesDeuxCotes(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            BlockPos gauche = coffre(helper, new BlockPos(3, 1, 3));
            helper.setBlock(new BlockPos(4, 0, 3), Blocks.STONE);
            BlockPos droite = helper.absolutePos(new BlockPos(4, 1, 3));
            BlockState etat = Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, Direction.NORTH);
            helper.getLevel().setBlock(gauche, etat.setValue(ChestBlock.TYPE, ChestType.LEFT), 2);
            helper.getLevel().setBlock(droite, etat.setValue(ChestBlock.TYPE, ChestType.RIGHT), 2);
            ServerPlayer robin = citoyen(s, "Robin", 2.5, 2.5).joueur();
            ServerPlayer voisin = citoyen(s, "Voisin", 4.5, 2.5).joueur();
            poser(helper, robin, gauche);
            verifie(helper, !ouvreCoffre(voisin, droite), "l'autre moitié est fermée aussi");
            verifie(helper, !voisin.gameMode.destroyBlock(droite), "et ne se casse pas");
            verifie(helper, robin.gameMode.destroyBlock(gauche), "le propriétaire casse un côté");
            verifie(helper, Locks.isShut(helper.getLevel(), droite), "le côté restant garde la serrure");
            oublier(helper.getLevel(), droite);
        } finally {
            s.ranger();
        }
        helper.succeed();
    }

    // --- Les voies qui contourneraient la serrure : chacune a son témoin, le même bloc sans serrure ----------------

    private static BlockPos sol(GameTestHelper helper, int x, int z) {
        return helper.absolutePos(new BlockPos(x, 1, z));
    }

    private static void verrouiller(GameTestHelper helper, BlockPos pos) {
        Locks.put(helper.getLevel(), pos, new LockStore.Lock(UUID.randomUUID(), UUID.randomUUID(), "Absent", false));
    }

    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 100)
    public static void uneTremieNeVidePasUnCoffreVerrouille(GameTestHelper helper) {
        SoinsGameTests.fermer(helper);
        ServerLevel level = helper.getLevel();
        BlockPos[] coffres = {sol(helper, 2, 2).above(), sol(helper, 5, 5).above()};
        for (BlockPos pos : coffres) {
            oublier(level, pos);
            level.setBlock(pos.below(), Blocks.HOPPER.defaultBlockState(), 3);
            level.setBlock(pos, Blocks.CHEST.defaultBlockState(), 3);
            ((Container) level.getBlockEntity(pos)).setItem(0, new ItemStack(Items.DIAMOND, 5));
        }
        verrouiller(helper, coffres[0]);
        helper.runAfterDelay(40, () -> {
            verifie(helper, ((Container) level.getBlockEntity(coffres[0])).countItem(Items.DIAMOND) == 5,
                    "la trémie ne doit rien prendre sous serrure");
            verifie(helper, ((Container) level.getBlockEntity(coffres[1])).countItem(Items.DIAMOND) < 5,
                    "témoin : sans serrure la trémie prend");
            // Verser reste permis.
            IItemHandler vue = level.getBlockEntity(coffres[0]).getCapability(ForgeCapabilities.ITEM_HANDLER)
                    .orElseThrow(IllegalStateException::new);
            verifie(helper, vue.insertItem(1, new ItemStack(Items.STICK), false).isEmpty(), "on peut y verser");
            verifie(helper, vue.extractItem(0, 1, false).isEmpty(), "mais rien n'en sort");
            oublier(level, coffres[0]);
            for (BlockPos pos : coffres) {
                ((Container) level.getBlockEntity(pos)).clearContent();
                ((Container) level.getBlockEntity(pos.below())).clearContent();
                level.removeBlock(pos, false);
                level.removeBlock(pos.below(), false);
            }
            helper.succeed();
        });
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void niRedstoneNiVillageoisNOuvrent(GameTestHelper helper) {
        SoinsGameTests.fermer(helper);
        ServerLevel level = helper.getLevel();
        BlockPos fermee = porte(helper, new BlockPos(2, 1, 3));
        BlockPos temoin = porte(helper, new BlockPos(5, 1, 3));
        verrouiller(helper, fermee);
        for (BlockPos pos : new BlockPos[] {fermee, temoin}) {
            BlockState etat = level.getBlockState(pos);
            ((DoorBlock) etat.getBlock()).setOpen(null, level, etat, pos, true);
        }
        verifie(helper, !ouverte(helper, fermee), "un villageois n'ouvre pas une porte fermée à clé");
        verifie(helper, ouverte(helper, temoin), "témoin : il ouvre l'autre");
        BlockState etat = level.getBlockState(temoin);
        ((DoorBlock) etat.getBlock()).setOpen(null, level, etat, temoin, false);
        level.setBlock(fermee.south(), Blocks.REDSTONE_BLOCK.defaultBlockState(), 3);
        level.setBlock(temoin.south(), Blocks.REDSTONE_BLOCK.defaultBlockState(), 3);
        verifie(helper, !ouverte(helper, fermee), "la redstone n'ouvre pas une porte fermée à clé");
        verifie(helper, ouverte(helper, temoin), "témoin : la redstone ouvre l'autre");
        level.removeBlock(fermee.south(), false);
        level.removeBlock(temoin.south(), false);
        oublier(level, fermee);
        oublier(level, fermee.above());
        helper.succeed();
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void niAppuiRetireNiExplosion(GameTestHelper helper) {
        SoinsGameTests.fermer(helper);
        ServerLevel level = helper.getLevel();
        BlockPos fermee = porte(helper, new BlockPos(2, 1, 3));
        BlockPos temoin = porte(helper, new BlockPos(5, 1, 3));
        verrouiller(helper, fermee);
        level.removeBlock(fermee.below(), false);
        level.removeBlock(temoin.below(), false);
        verifie(helper, level.getBlockState(fermee).is(Blocks.OAK_DOOR), "la porte fermée tient sans appui");
        verifie(helper, !level.getBlockState(temoin).is(Blocks.OAK_DOOR), "témoin : l'autre tombe");
        level.getEntitiesOfClass(ItemEntity.class, new AABB(temoin).inflate(3)).forEach(ItemEntity::discard);
        level.setBlock(fermee.below(), Blocks.STONE.defaultBlockState(), 3);
        level.setBlock(temoin.below(), Blocks.STONE.defaultBlockState(), 3);

        BlockPos coffre = coffre(helper, new BlockPos(2, 1, 5));
        BlockPos autre = coffre(helper, new BlockPos(5, 1, 5));
        verrouiller(helper, coffre);
        for (BlockPos pos : new BlockPos[] {coffre, autre}) {
            Vec3 centre = Vec3.atCenterOf(pos).add(0, 1, 0);
            Explosion souffle = new Explosion(level, null, centre.x, centre.y, centre.z, 3F, false,
                    Explosion.BlockInteraction.DESTROY);
            souffle.getToBlow().add(pos);
            net.minecraftforge.event.ForgeEventFactory.onExplosionDetonate(level, souffle, new java.util.ArrayList<>(),
                    6D);
            verifie(helper, souffle.getToBlow().contains(pos) == pos.equals(autre),
                    "le souffle épargne le coffre fermé, pas l'autre");
        }
        verifie(helper, !net.minecraftforge.event.ForgeEventFactory.onEntityDestroyBlock(EntityType.ZOMBIE.create(level), coffre,
                level.getBlockState(coffre)), "un mob ne casse pas un bloc fermé");
        oublier(level, coffre);
        oublier(level, fermee);
        oublier(level, fermee.above());
        helper.succeed();
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void niPistonNiFeu(GameTestHelper helper) {
        SoinsGameTests.fermer(helper);
        ServerLevel level = helper.getLevel();
        BlockPos trappe = sol(helper, 2, 2);
        BlockPos temoin = sol(helper, 2, 5);
        for (BlockPos pos : new BlockPos[] {trappe, temoin}) {
            oublier(level, pos);
            level.setBlock(pos, Blocks.OAK_TRAPDOOR.defaultBlockState(), 2);
        }
        verrouiller(helper, trappe);
        for (BlockPos pos : new BlockPos[] {trappe, temoin}) {
            level.setBlock(pos.west(), Blocks.PISTON.defaultBlockState()
                    .setValue(PistonBaseBlock.FACING, Direction.EAST), 2);
            level.setBlock(pos.west().above(), Blocks.REDSTONE_BLOCK.defaultBlockState(), 3);
        }
        helper.runAfterDelay(10, () -> {
            verifie(helper, level.getBlockState(trappe).is(Blocks.OAK_TRAPDOOR), "le piston ne pousse pas la trappe");
            verifie(helper, !level.getBlockState(temoin).is(Blocks.OAK_TRAPDOOR), "témoin : il pousse l'autre");
            for (BlockPos pos : new BlockPos[] {trappe, temoin}) {
                level.removeBlock(pos.west().above(), false);
                level.removeBlock(pos.west(), false);
                level.removeBlock(pos.east(), false);
                level.removeBlock(pos, false);
            }
            oublier(level, trappe);

            // Le feu : des portillons de chêne (portes et trappes de bois ne brûlent pas), tirages répétés.
            BlockPos planche = sol(helper, 4, 2);
            BlockPos libre = sol(helper, 4, 5);
            for (BlockPos pos : new BlockPos[] {planche, libre}) {
                oublier(level, pos);
                level.setBlock(pos, Blocks.OAK_FENCE_GATE.defaultBlockState(), 2);
            }
            verrouiller(helper, planche);
            // Le serveur de GameTests peut couper la propagation du feu : remise le temps du témoin.
            GameRules.BooleanValue propagation = level.getGameRules().getRule(GameRules.RULE_DOFIRETICK);
            boolean avant = propagation.get();
            propagation.set(true, level.getServer());
            boolean libreBrulee = false;
            RandomSource hasard = RandomSource.create(7L);
            for (BlockPos pos : new BlockPos[] {planche, libre}) {
                for (int essai = 0; essai < 400 && level.getBlockState(pos).is(Blocks.OAK_FENCE_GATE); essai++) {
                    BlockPos feu = pos.east();
                    level.setBlock(feu, Blocks.FIRE.defaultBlockState(), 2);
                    level.getBlockState(feu).tick(level, feu, hasard);
                    level.removeBlock(feu, false);
                }
                libreBrulee = !level.getBlockState(libre).is(Blocks.OAK_FENCE_GATE);
            }
            verifie(helper, level.getBlockState(planche).is(Blocks.OAK_FENCE_GATE), "le feu épargne le portillon fermé");
            propagation.set(avant, level.getServer());
            verifie(helper, libreBrulee, "témoin : le feu détruit l'autre");
            level.removeBlock(planche, false);
            level.removeBlock(libre, false);
            level.removeBlock(libre.east(), false);
            oublier(level, planche);
            helper.succeed();
        });
    }
}
