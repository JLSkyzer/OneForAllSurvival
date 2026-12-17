package dev.oneforallsurvival.dev;

import dev.oneforallsurvival.smoking.hookah.HookahBlock;
import dev.oneforallsurvival.smoking.hookah.HookahBlockEntity;
import dev.oneforallsurvival.smoking.hookah.HookahCharge;
import dev.oneforallsurvival.smoking.hookah.HookahHoses;
import dev.oneforallsurvival.smoking.hookah.HookahRegistry;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.registries.ForgeRegistries;

/**
 * La chicha (features 124 à 128 et 139, cahier section 8) : charge et bouffées, un fumeur par tuyau, retour du tuyau,
 * rien dans l'inventaire ni au sol, nausée sans dégât, contenu et couleur gardés à la casse.
 */
@GameTestHolder("chicha")
@PrefixGameTestTemplate(false)
public final class HookahGameTests {

    private static final BlockPos CHICHA = new BlockPos(3, 0, 3);

    private HookahGameTests() {}

    /** Des joueurs d'essai en survie autour d'une chicha, retirés à la fin. */
    private static final class Salon implements AutoCloseable {
        final GameTestHelper helper;
        final List<JoueurDeTest> joueurs = new ArrayList<>();
        private final String suffixe = Integer.toHexString((int) (System.nanoTime() & 0xFFFFF));

        Salon(GameTestHelper helper) {
            this.helper = helper;
            for (int x = 0; x <= 7; x++) {
                for (int z = 0; z <= 7; z++) {
                    helper.setBlock(new BlockPos(x, -1, z), Blocks.STONE);
                    for (int y = 0; y <= 3; y++) {
                        helper.setBlock(new BlockPos(x, y, z), Blocks.AIR);
                    }
                }
            }
        }

        ServerPlayer joueur(String nom, int x, int z) {
            Vec3 ou = Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(x, 0, z)));
            JoueurDeTest j = JoueurDeTest.rejoindre(helper.getLevel(), nom + suffixe, ou);
            joueurs.add(j);
            ServerPlayer p = j.joueur();
            p.setGameMode(GameType.SURVIVAL);
            p.teleportTo(ou.x, ou.y, ou.z);
            return p;
        }

        JoueurDeTest simule(ServerPlayer p) {
            return joueurs.stream().filter(j -> j.joueur() == p).findFirst().orElseThrow();
        }

        HookahBlockEntity poser(net.minecraft.world.level.block.Block bloc) {
            helper.setBlock(CHICHA, bloc.defaultBlockState());
            return entite();
        }

        HookahBlockEntity entite() {
            return (HookahBlockEntity) helper.getBlockEntity(CHICHA);
        }

        /** Un vrai clic droit sur la chicha, comme le serveur le reçoit (événements de Forge compris). */
        void clic(ServerPlayer p, BlockPos relatif, ItemStack enMain) {
            p.setItemInHand(InteractionHand.MAIN_HAND, enMain);
            clic(p, relatif);
        }

        void clic(ServerPlayer p, BlockPos relatif) {
            BlockPos pos = helper.absolutePos(relatif);
            BlockHitResult tir = new BlockHitResult(Vec3.atCenterOf(pos), Direction.NORTH, pos, false);
            p.gameMode.useItemOn(p, p.serverLevel(), p.getMainHandItem(), InteractionHand.MAIN_HAND, tir);
        }

        void charger(ServerPlayer p, int tabacs) {
            for (int i = 0; i < tabacs; i++) {
                clic(p, CHICHA, tabac(1));
            }
            clic(p, CHICHA, new ItemStack(Items.CHARCOAL));
            p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        }

        void prendre(ServerPlayer p) {
            clic(p, CHICHA, ItemStack.EMPTY);
        }

        /** Une aspiration de {@code ticks}, puis le relâchement : comme le client, le joueur vit ces ticks. */
        void bouffee(ServerPlayer p, int ticks) {
            p.gameMode.useItem(p, p.serverLevel(), p.getMainHandItem(), InteractionHand.MAIN_HAND);
            for (int i = 0; i < ticks; i++) {
                p.doTick();
            }
            p.releaseUsingItem();
        }

        @Override
        public void close() {
            joueurs.forEach(JoueurDeTest::quitter);
            helper.setBlock(CHICHA, Blocks.AIR);
        }
    }

    private static ItemStack tabac(int n) {
        return new ItemStack(ForgeRegistries.ITEMS
                .getValue(new ResourceLocation("oneforallsurvival", "shisha_tobacco")), n);
    }

    private static boolean tient(ServerPlayer p) {
        return p.getMainHandItem().is(HookahRegistry.HOSE.get()) && HookahHoses.holding(p);
    }

    private static int tuyaux(ServerPlayer p) {
        return p.getInventory().countItem(HookahRegistry.HOSE.get());
    }

    private static int fumee(Salon salon, ServerPlayer p) {
        JoueurDeTest j = salon.simule(p);
        j.lire();
        return (int) j.particulesRecues().stream()
                .filter(x -> x.getParticle().getType() == dev.oneforallsurvival.smoking.SmokingRegistry.SMOKE_PUFF.get())
                .count();
    }

    @GameTest(template = "test/plancher", batch = "chicha_charge")
    public static void leTabacPuisLeCharbonDonnentTrenteBouffeesVuesDeTous(GameTestHelper helper) {
        try (Salon salon = new Salon(helper)) {
            helper.assertTrue(tabac(1).is(HookahRegistry.TOBACCO), "le tabac à chicha est dans son tag");
            HookahBlockEntity chicha = salon.poser(HookahRegistry.SINGLE.get());
            ServerPlayer fumeur = salon.joueur("fume", 3, 1);
            ServerPlayer voisin = salon.joueur("voit", 5, 5);
            salon.clic(fumeur, CHICHA, new ItemStack(Items.CHARCOAL));
            helper.assertTrue(chicha.charge().empty() && fumeur.getMainHandItem().getCount() == 1,
                    "le charbon attend le tabac");
            salon.clic(fumeur, CHICHA, tabac(3));
            helper.assertTrue(fumeur.getMainHandItem().getCount() == 2, "un seul tabac pris");
            salon.clic(fumeur, CHICHA, new ItemStack(Items.CHARCOAL));
            helper.assertTrue(chicha.charge().puffs() == 30, "30 bouffées");
            helper.assertBlockProperty(CHICHA, HookahBlock.LIT, true);
            fumeur.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            salon.prendre(fumeur);
            helper.assertTrue(tient(fumeur), "le tuyau en main");
            helper.assertBlockProperty(CHICHA, HookahBlock.taken(0), true);
            salon.bouffee(fumeur, 5);
            helper.assertTrue(chicha.charge().puffs() == 30, "un clic trop court ne compte pas");
            fumee(salon, voisin); // La liste repart de zéro : chaque relevé ne compte que ce qui suit.
            salon.bouffee(fumeur, 60);
            helper.assertTrue(chicha.charge().puffs() == 29, "une bouffée consommée");
            int nuage = fumee(salon, voisin);
            helper.assertTrue(nuage == 40, "le voisin voit le gros nuage : " + nuage);
            for (int i = 0; i < 29; i++) {
                salon.bouffee(fumeur, 10);
            }
            helper.assertTrue(chicha.charge().empty(), "à la trentième, vide : " + chicha.charge());
            helper.assertBlockProperty(CHICHA, HookahBlock.LIT, false);
            helper.assertTrue(fumee(salon, voisin) > 0, "les 29 nuages restants");
            salon.bouffee(fumeur, 40);
            helper.assertTrue(fumee(salon, voisin) == 0, "sans charge, pas de fumée");
            helper.assertTrue(tient(fumeur), "le tuyau reste en main");
            helper.succeed();
        }
    }

    @GameTest(template = "test/plancher", batch = "chicha_tuyaux")
    public static void unFumeurParTuyau(GameTestHelper helper) {
        try (Salon salon = new Salon(helper)) {
            var blocs = List.of(HookahRegistry.SINGLE.get(), HookahRegistry.DOUBLE.get(), HookahRegistry.GRAND.get());
            int[][] places = {{3, 1}, {3, 5}, {1, 3}, {5, 3}, {5, 5}};
            List<ServerPlayer> joueurs = new ArrayList<>();
            for (int i = 0; i < places.length; i++) {
                joueurs.add(salon.joueur("tour" + i, places[i][0], places[i][1]));
            }
            for (HookahBlock bloc : blocs) {
                HookahBlockEntity chicha = salon.poser(bloc);
                int n = bloc.kind().hoses();
                for (int i = 0; i <= n; i++) {
                    salon.prendre(joueurs.get(i));
                }
                for (int i = 0; i < n; i++) {
                    helper.assertTrue(tient(joueurs.get(i)), bloc.kind() + " : le joueur " + i + " a son tuyau");
                    helper.assertBlockProperty(CHICHA, HookahBlock.taken(i), true);
                }
                helper.assertTrue(!tient(joueurs.get(n)) && tuyaux(joueurs.get(n)) == 0,
                        bloc.kind() + " : un de trop");
                salon.charger(joueurs.get(n), bloc.kind().tobacco());
                helper.assertTrue(chicha.charge().puffs() == bloc.kind().puffs(), "charge " + chicha.charge());
                for (int i = 0; i < n; i++) {
                    salon.bouffee(joueurs.get(i), 20);
                }
                helper.assertTrue(chicha.charge().puffs() == bloc.kind().puffs() - n, "charge partagée");
                helper.setBlock(CHICHA, Blocks.AIR);
                for (ServerPlayer p : joueurs) {
                    helper.assertTrue(tuyaux(p) == 0 && !HookahHoses.holding(p), "bloc cassé : tuyau revenu");
                }
            }
            helper.succeed();
        }
    }

    @GameTest(template = "test/plancher", batch = "chicha_retour", timeoutTicks = 200)
    public static void leTuyauRevientSeulSansRienLaisser(GameTestHelper helper) {
        Salon salon = new Salon(helper);
        HookahBlockEntity chicha = salon.poser(HookahRegistry.GRAND.get());
        ServerPlayer loin = salon.joueur("loin", 3, 1);
        ServerPlayer range = salon.joueur("range", 3, 5);
        ServerPlayer jette = salon.joueur("jette", 1, 3);
        ServerPlayer ouvre = salon.joueur("ouvre", 5, 3);
        List.of(loin, range, jette, ouvre).forEach(salon::prendre);
        helper.startSequence()
                .thenExecuteAfter(3, () -> {
                    List.of(loin, range, jette, ouvre).forEach(p -> helper.assertTrue(tient(p), "toujours en main"));
                    Vec3 p = loin.position();
                    loin.teleportTo(p.x, p.y, p.z - 4.5);
                    range.getInventory().selected = (range.getInventory().selected + 1) % 9;
                    jette.drop(true);
                    ouvre.openMenu(new SimpleMenuProvider((id, inv, pl) -> ChestMenu.threeRows(id, inv),
                            net.minecraft.network.chat.Component.literal("coffre")));
                })
                .thenExecuteAfter(3, () -> {
                    for (ServerPlayer p : List.of(loin, range, jette, ouvre)) {
                        helper.assertTrue(!HookahHoses.holding(p) && tuyaux(p) == 0
                                && !p.containerMenu.getCarried().is(HookahRegistry.HOSE.get()), p.getName().getString());
                    }
                    for (int i = 0; i < 4; i++) {
                        helper.assertTrue(chicha.holder(i) == null, "prise " + i + " libre");
                    }
                    AABB zone = new AABB(helper.absolutePos(CHICHA)).inflate(8);
                    helper.assertTrue(helper.getLevel().getEntitiesOfClass(ItemEntity.class, zone,
                            e -> e.getItem().is(HookahRegistry.HOSE.get())).isEmpty(), "rien au sol");
                    ouvre.closeContainer();
                    // Mort, puis déconnexion.
                    salon.prendre(ouvre);
                    salon.prendre(jette);
                    helper.assertTrue(tient(ouvre) && tient(jette), "repris");
                    ouvre.kill();
                    helper.assertTrue(!HookahHoses.holding(ouvre) && tuyaux(ouvre) == 0, "à la mort");
                    salon.simule(jette).quitter();
                    salon.joueurs.removeIf(j -> j.joueur() == jette);
                    helper.assertTrue(!HookahHoses.holding(jette) && tuyaux(jette) == 0, "à la déconnexion");
                })
                .thenExecuteAfter(2, () -> {
                    for (int i = 0; i < 4; i++) {
                        helper.assertTrue(chicha.holder(i) == null, "prise " + i + " libre");
                    }
                    salon.close();
                })
                .thenSucceed();
    }

    @GameTest(template = "test/plancher", batch = "chicha_contenant", timeoutTicks = 200)
    public static void leTuyauNeSePoseNiNeSeCopie(GameTestHelper helper) {
        Salon salon = new Salon(helper);
        salon.poser(HookahRegistry.SINGLE.get());
        BlockPos coffre = new BlockPos(3, 0, 1);
        helper.setBlock(coffre, Blocks.CHEST);
        ServerPlayer fumeur = salon.joueur("pose", 3, 2);
        ServerPlayer copie = salon.joueur("copie", 5, 5);
        salon.prendre(fumeur);
        salon.clic(fumeur, coffre);
        helper.assertTrue(fumeur.containerMenu == fumeur.inventoryMenu && tient(fumeur), "le coffre ne s'ouvre pas");
        helper.assertTrue(!fumeur.getMainHandItem().getItem().canFitInsideContainerItems(), "ni sac ni boîte");
        copie.getInventory().add(fumeur.getMainHandItem().copy());
        helper.assertTrue(tuyaux(copie) == 1, "copie posée pour l'essai");
        copie.doTick();
        helper.assertTrue(tuyaux(copie) == 0, "la copie disparaît");
        helper.assertTrue(tient(fumeur), "l'original reste");
        salon.close();
        helper.setBlock(coffre, Blocks.AIR);
        helper.succeed();
    }

    @GameTest(template = "test/plancher", batch = "chicha_nausee")
    public static void huitBouffeesDonnentLaNauseeSansDegat(GameTestHelper helper) {
        try (Salon salon = new Salon(helper)) {
            salon.poser(HookahRegistry.SINGLE.get());
            ServerPlayer p = salon.joueur("trop", 3, 1);
            salon.charger(p, 1);
            salon.prendre(p);
            float vie = p.getHealth();
            for (int i = 0; i < 7; i++) {
                salon.bouffee(p, 12);
            }
            helper.assertTrue(!p.hasEffect(MobEffects.CONFUSION), "rien à sept");
            salon.bouffee(p, 12);
            int huit = p.getEffect(MobEffects.CONFUSION).getDuration();
            helper.assertTrue(huit > 150 && huit <= 160, "8 s : " + huit);
            for (int i = 0; i < 15; i++) {
                salon.bouffee(p, 12);
            }
            int plafond = p.getEffect(MobEffects.CONFUSION).getDuration();
            helper.assertTrue(plafond > 560 && plafond <= 600, "30 s au plus : " + plafond);
            helper.assertTrue(p.getHealth() == vie, "aucun dégât");
            p.curePotionEffects(new ItemStack(Items.MILK_BUCKET));
            helper.assertTrue(!p.hasEffect(MobEffects.CONFUSION), "le lait l'enlève");
            helper.succeed();
        }
    }

    @GameTest(template = "test/plancher", batch = "chicha_casse")
    public static void casseeElleGardeSonContenuEtSaCouleur(GameTestHelper helper) {
        try (Salon salon = new Salon(helper)) {
            HookahBlockEntity chicha = salon.poser(HookahRegistry.DOUBLE.get());
            ServerPlayer p = salon.joueur("casse", 3, 1);
            salon.clic(p, CHICHA, new ItemStack(Items.RED_DYE, 2));
            helper.assertTrue(chicha.color() == DyeColor.RED && p.getMainHandItem().getCount() == 1, "teinte");
            salon.charger(p, 2);
            salon.prendre(p);
            salon.bouffee(p, 20);
            HookahCharge avant = chicha.charge();
            helper.getLevel().destroyBlock(helper.absolutePos(CHICHA), true);
            helper.assertTrue(tuyaux(p) == 0, "tuyau revenu");
            List<ItemEntity> au_sol = helper.getLevel().getEntitiesOfClass(ItemEntity.class,
                    new AABB(helper.absolutePos(CHICHA)).inflate(2));
            helper.assertTrue(au_sol.size() == 1 && au_sol.get(0).getItem().is(HookahRegistry.DOUBLE_ITEM.get()),
                    "un seul objet rendu : " + au_sol);
            ItemStack rendue = au_sol.get(0).getItem().copy();
            au_sol.get(0).discard();
            CompoundTag tag = rendue.getTagElement("BlockEntityTag");
            helper.assertTrue(tag != null && tag.getString("color").equals("red") && tag.getInt("puffs") == 59,
                    "contenu : " + tag);
            // Reposée : comme le jeu le fait, par l'objet.
            p.setItemInHand(InteractionHand.MAIN_HAND, rendue);
            BlockPos sol = helper.absolutePos(CHICHA.below());
            p.gameMode.useItemOn(p, p.serverLevel(), rendue, InteractionHand.MAIN_HAND,
                    new BlockHitResult(Vec3.atCenterOf(sol).add(0, 0.5, 0), Direction.UP, sol, false));
            HookahBlockEntity reposee = salon.entite();
            helper.assertTrue(reposee.color() == DyeColor.RED && reposee.charge().equals(avant), "reposée pleine");
            helper.assertBlockProperty(CHICHA, HookahBlock.LIT, true);
            helper.succeed();
        }
    }

    @GameTest(template = "test/plancher", batch = "chicha_vider")
    public static void accroupiElleRendSonContenuTantQuElleNEstPasEntamee(GameTestHelper helper) {
        try (Salon salon = new Salon(helper)) {
            HookahBlockEntity chicha = salon.poser(HookahRegistry.SINGLE.get());
            ServerPlayer p = salon.joueur("vide", 3, 1);
            salon.charger(p, 1);
            p.setShiftKeyDown(true);
            salon.clic(p, CHICHA, ItemStack.EMPTY);
            helper.assertTrue(chicha.charge().empty(), "vidée");
            helper.assertTrue(p.getInventory().countItem(Items.CHARCOAL) == 1
                    && p.getInventory().countItem(tabac(1).getItem()) == 1, "rendu");
            p.getInventory().clearContent();
            p.setShiftKeyDown(false);
            salon.charger(p, 1);
            salon.prendre(p);
            salon.bouffee(p, 20);
            // Accroupi, le tuyau se rend en cliquant sur la chicha.
            p.setShiftKeyDown(true);
            salon.clic(p, CHICHA);
            helper.assertTrue(tuyaux(p) == 0 && chicha.holder(0) == null, "rendu à la main");
            salon.clic(p, CHICHA, ItemStack.EMPTY);
            helper.assertTrue(chicha.charge().puffs() == 29 && p.getInventory().countItem(Items.CHARCOAL) == 0,
                    "entamée : rien n'est rendu");
            helper.succeed();
        }
    }

    @GameTest(template = "test/plancher", batch = "chicha_recettes")
    public static void lesTroisSeFontALaTableOrdinaireEtLaGrandeVeutDeLaPlace(GameTestHelper helper) {
        var recettes = helper.getLevel().getRecipeManager();
        for (String nom : List.of("hookah", "double_hookah", "grand_hookah")) {
            // Une recette partie à un établi quitte le gestionnaire : sa présence prouve la table ordinaire.
            helper.assertTrue(recettes.byKey(new ResourceLocation("oneforallsurvival", nom)).isPresent(), nom);
        }
        try (Salon salon = new Salon(helper)) {
            ServerPlayer p = salon.joueur("place", 3, 1);
            helper.setBlock(CHICHA.above(), Blocks.STONE);
            ItemStack grande = new ItemStack(HookahRegistry.GRAND_ITEM.get());
            p.setItemInHand(InteractionHand.MAIN_HAND, grande);
            BlockPos sol = helper.absolutePos(CHICHA.below());
            BlockHitResult tir = new BlockHitResult(Vec3.atCenterOf(sol).add(0, 0.5, 0), Direction.UP, sol, false);
            p.gameMode.useItemOn(p, p.serverLevel(), grande, InteractionHand.MAIN_HAND, tir);
            helper.assertBlockPresent(Blocks.AIR, CHICHA);
            helper.setBlock(CHICHA.above(), Blocks.AIR);
            p.gameMode.useItemOn(p, p.serverLevel(), grande, InteractionHand.MAIN_HAND, tir);
            helper.assertBlockPresent(HookahRegistry.GRAND.get(), CHICHA);
            double haut = helper.getBlockState(CHICHA).getShape(helper.getLevel(), helper.absolutePos(CHICHA))
                    .max(Direction.Axis.Y);
            helper.assertTrue(haut == 1.5D, "collision sur un bloc et demi : " + haut);
            helper.succeed();
        }
    }
}
