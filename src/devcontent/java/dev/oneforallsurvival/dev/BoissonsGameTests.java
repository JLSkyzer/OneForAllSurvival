package dev.oneforallsurvival.dev;

import dev.oneforallsurvival.substance.DrinkItem;
import dev.oneforallsurvival.substance.Intoxication;
import dev.oneforallsurvival.substance.ProcessorBlockEntity;
import dev.oneforallsurvival.substance.SubstanceEvents;
import dev.oneforallsurvival.substance.SubstanceRegistry;
import dev.oneforallsurvival.substance.Substances;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/** Lots S2 et S3 des substances : ivresse, boissons, alambic, café, herbe-songe, labo, poussière d'épave. */
@GameTestHolder("substances")
@PrefixGameTestTemplate(false)
public final class BoissonsGameTests {

    private static final int STEP = 2400;
    private static final BlockPos POS = new BlockPos(2, 2, 2);

    private BoissonsGameTests() {}

    /** Un vrai joueur d'essai : FirstAid et les effets le traitent comme un joueur connecté. */
    private static ServerPlayer player(GameTestHelper helper, String name) {
        Vec3 here = helper.absoluteVec(new Vec3(2.5, 2.0, 2.5));
        JoueurDeTest joined = JoueurDeTest.rejoindre(helper.getLevel(), name, here);
        ServerPlayer player = joined.joueur();
        player.teleportTo(here.x, here.y, here.z);
        player.gameMode.changeGameModeForPlayer(GameType.SURVIVAL);
        player.getInventory().clearContent();
        player.removeAllEffects();
        player.getPersistentData().remove(net.minecraft.world.entity.player.Player.PERSISTED_NBT_TAG);
        JOINED.add(joined);
        return player;
    }

    private static final java.util.List<JoueurDeTest> JOINED = new java.util.ArrayList<>();

    /** Fin d'un test : le joueur s'en va. */
    private static void done(GameTestHelper helper, ServerPlayer player) {
        JOINED.removeIf(j -> {
            if (j.joueur() != player) {
                return false;
            }
            j.quitter();
            return true;
        });
        helper.succeed();
    }

    /** Un tic des substances pour ce joueur (le joueur d'essai n'est pas tiqué). */
    private static void tick(ServerPlayer player) {
        new SubstanceEvents().onPlayerTick(new TickEvent.PlayerTickEvent(TickEvent.Phase.END, player));
    }

    private static void drink(ServerPlayer player, Item item) {
        ItemStack held = new ItemStack(item);
        player.setItemInHand(InteractionHand.MAIN_HAND, held);
        held.getItem().finishUsingItem(held, player.level(), player);
    }

    @GameTest(template = "test/plancher", batch = "boissons")
    public static void lIvresseMonteParPaliersEtNeBlesseJamais(GameTestHelper helper) {
        ServerPlayer player = player(helper, "s2_ivresse");
        drink(player, SubstanceRegistry.BEER.get());
        helper.assertTrue(Intoxication.level(player) == 1, "bière : +1, vu " + Intoxication.level(player));
        drink(player, SubstanceRegistry.RUM.get());
        helper.assertTrue(Intoxication.level(player) == 3, "rhum : +2, vu " + Intoxication.level(player));
        drink(player, SubstanceRegistry.CIDER.get());
        helper.assertTrue(Intoxication.level(player) == 4, "palier 4");
        drink(player, dev.oneforallsurvival.farm.cellar.CellarRegistry.BERRY_WINE.get());
        helper.assertTrue(player.hasEffect(SubstanceRegistry.BLACKOUT.get())
                && player.hasEffect(MobEffects.MOVEMENT_SLOWDOWN), "palier 5 : malaise");
        helper.assertTrue(Intoxication.level(player) == 4, "puis retour au palier 4");
        helper.assertTrue(player.getHealth() == player.getMaxHealth(), "aucun dégât");
        player.curePotionEffects(new ItemStack(Items.MILK_BUCKET));
        tick(player);
        helper.assertTrue(Intoxication.level(player) == 0
                && player.getAttributeValue(SubstanceRegistry.DRUNKENNESS.get()) == 0, "le lait remet à zéro");
        done(helper, player);
    }

    @GameTest(template = "test/plancher", batch = "boissons")
    public static void leCafeOteUnPalierEtLeTempsAussi(GameTestHelper helper) {
        ServerPlayer player = player(helper, "s2_cafe");
        drink(player, SubstanceRegistry.RUM.get());
        helper.assertTrue(Intoxication.level(player) == 2, "deux paliers");
        drink(player, SubstanceRegistry.COFFEE.get());
        helper.assertTrue(Intoxication.level(player) == 1, "café : un palier de moins");
        helper.assertTrue(player.getInventory().countItem(Items.GLASS_BOTTLE) == 0
                || player.getMainHandItem().is(Items.GLASS_BOTTLE), "bouteille rendue");
        Intoxication.set(player, 3 * STEP);
        Intoxication.set(player, 3 * STEP - STEP);
        tick(player);
        helper.assertTrue(Intoxication.level(player) == 2
                && player.getAttributeValue(SubstanceRegistry.DRUNKENNESS.get()) == 2, "deux minutes : un palier");
        done(helper, player);
    }

    @GameTest(template = "test/plancher", batch = "boissons")
    public static void uneBouteilleFaitQuatreVerres(GameTestHelper helper) {
        ServerPlayer player = player(helper, "s2_verres");
        ItemStack bottle = new ItemStack(SubstanceRegistry.BEER.get());
        player.setItemInHand(InteractionHand.MAIN_HAND, bottle);
        for (int left = 3; left > 0; left--) {
            ItemStack held = player.getMainHandItem();
            player.setItemInHand(InteractionHand.MAIN_HAND, held.getItem().finishUsingItem(held, player.level(), player));
            helper.assertTrue(DrinkItem.glasses(player.getMainHandItem()) == left, "verres restants : " + left);
        }
        ItemStack last = player.getMainHandItem();
        ItemStack after = last.getItem().finishUsingItem(last, player.level(), player);
        helper.assertTrue(after.isEmpty(), "bouteille vide disparue : " + after);
        done(helper, player);
    }

    private static ProcessorBlockEntity station(GameTestHelper helper, net.minecraft.world.level.block.Block block) {
        helper.setBlock(POS, block);
        return (ProcessorBlockEntity) helper.getBlockEntity(POS);
    }

    private static void pour(ProcessorBlockEntity be, ServerPlayer player, ItemStack stack) {
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        be.use(player, InteractionHand.MAIN_HAND);
    }

    private static void run(GameTestHelper helper, ProcessorBlockEntity be, int ticks) {
        for (int i = 0; i < ticks; i++) {
            net.minecraft.world.level.block.state.BlockState state = helper.getBlockState(POS);
            helper.getLevel().getBlockEntity(helper.absolutePos(POS));
            tickStation(helper, be, state);
        }
    }

    @SuppressWarnings("unchecked")
    private static void tickStation(GameTestHelper helper, ProcessorBlockEntity be,
            net.minecraft.world.level.block.state.BlockState state) {
        var ticker = ((net.minecraft.world.level.block.EntityBlock) state.getBlock()).getTicker(helper.getLevel(), state,
                (net.minecraft.world.level.block.entity.BlockEntityType<ProcessorBlockEntity>) be.getType());
        ticker.tick(helper.getLevel(), helper.absolutePos(POS), state, be);
    }

    @GameTest(template = "test/plancher", batch = "alambic")
    public static void lAlambicChaufféDistille(GameTestHelper helper) {
        ServerPlayer player = player(helper, "s2_alambic");
        ProcessorBlockEntity be = station(helper, SubstanceRegistry.STILL.get());
        pour(be, player, new ItemStack(SubstanceRegistry.CANE_MUST.get(), 5));
        helper.assertTrue(player.getMainHandItem().getCount() == 3, "deux moûts pris, pas plus");
        run(helper, be, 100);
        helper.assertTrue(be.progress() == 0 && be.output().isEmpty(), "froid : rien ne bouge");
        pour(be, player, new ItemStack(Items.COAL, 2));
        helper.assertTrue(player.getMainHandItem().getCount() == 1, "un charbon par fournée");
        run(helper, be, 2400);
        helper.assertTrue(be.output().is(SubstanceRegistry.RUM.get()) && be.contents().isEmpty(), "du rhum : "
                + be.output());
        pour(be, player, ItemStack.EMPTY);
        helper.assertTrue(player.getMainHandItem().is(SubstanceRegistry.RUM.get()), "reprise main vide");
        // Une bouteille entamée n'entre pas ; un feu de camp dessous chauffe.
        ItemStack opened = new ItemStack(SubstanceRegistry.CIDER.get());
        opened.getOrCreateTag().putInt("glasses", 2);
        pour(be, player, opened);
        helper.assertTrue(be.contents().isEmpty(), "bouteille entamée refusée");
        helper.setBlock(POS.below(), Blocks.CAMPFIRE.defaultBlockState().setValue(CampfireBlock.LIT, true));
        pour(be, player, new ItemStack(SubstanceRegistry.CIDER.get()));
        pour(be, player, new ItemStack(SubstanceRegistry.CIDER.get()));
        run(helper, be, 2400);
        helper.assertTrue(be.output().is(SubstanceRegistry.APPLE_BRANDY.get()), "eau-de-vie : " + be.output());
        done(helper, player);
    }

    @GameTest(template = "test/plancher", batch = "labo")
    public static void leLaboRendQuatreDosesEtFumeToutLeTravail(GameTestHelper helper) {
        ServerPlayer player = player(helper, "s3_labo");
        ProcessorBlockEntity be = station(helper, SubstanceRegistry.LAB.get());
        pour(be, player, new ItemStack(SubstanceRegistry.DRIED_RUIN_MUSHROOM.get(), 3));
        pour(be, player, new ItemStack(Items.GUNPOWDER));
        run(helper, be, 40);
        helper.assertTrue(be.progress() == 0, "incomplet : rien ne travaille");
        pour(be, player, new ItemStack(Items.SUGAR));
        run(helper, be, 1);
        helper.assertTrue(helper.getBlockState(POS).getValue(dev.oneforallsurvival.substance.ProcessorBlock.LIT),
                "allumé, donc fumant");
        run(helper, be, 5998);
        helper.assertTrue(be.output().isEmpty()
                && helper.getBlockState(POS).getValue(dev.oneforallsurvival.substance.ProcessorBlock.LIT), "encore");
        run(helper, be, 2);
        helper.assertTrue(be.output().is(SubstanceRegistry.WRECK_DUST.get()) && be.output().getCount() == 4,
                "quatre doses : " + be.output());
        helper.assertTrue(!helper.getBlockState(POS).getValue(dev.oneforallsurvival.substance.ProcessorBlock.LIT),
                "fini : plus de fumée");
        done(helper, player);
    }

    private static void sniff(ServerPlayer player) {
        ItemStack dose = new ItemStack(SubstanceRegistry.WRECK_DUST.get());
        player.setItemInHand(InteractionHand.MAIN_HAND, dose);
        player.getCooldowns().removeCooldown(dose.getItem());
        dose.getItem().use(player.level(), player, InteractionHand.MAIN_HAND);
    }

    @GameTest(template = "test/plancher", batch = "drogues")
    public static void laPoussiereMontePuisSeDescend(GameTestHelper helper) {
        ServerPlayer player = player(helper, "s3_dose");
        sniff(player);
        helper.assertTrue(player.getEffect(SubstanceRegistry.DUST_RUSH.get()).getDuration() == 1200, "montée 60 s");
        sniff(player);
        helper.assertTrue(player.getEffect(SubstanceRegistry.DUST_RUSH.get()).getDuration() == 1200, "rien de plus");
        player.removeAllEffects();
        helper.assertTrue(player.hasEffect(SubstanceRegistry.DUST_RUSH.get()), "/effect clear ne l'ôte pas");
        player.curePotionEffects(new ItemStack(Items.MILK_BUCKET));
        helper.assertTrue(player.hasEffect(SubstanceRegistry.DUST_RUSH.get()), "le lait non plus");
        // La montée s'achève : la descente prend le relais.
        endEffect(player, SubstanceRegistry.DUST_RUSH.get());
        tick(player);
        helper.assertTrue(player.getEffect(SubstanceRegistry.DUST_CRASH.get()).getDuration() == 3600, "descente 3 min");
        sniff(player);
        helper.assertTrue(!player.hasEffect(SubstanceRegistry.DUST_CRASH.get())
                && player.hasEffect(SubstanceRegistry.DUST_RUSH.get()), "relance la montée");
        endEffect(player, SubstanceRegistry.DUST_RUSH.get());
        tick(player);
        helper.assertTrue(player.getEffect(SubstanceRegistry.DUST_CRASH.get()).getDuration() == 7200,
                "descente allongée de 3 minutes");
        helper.assertTrue(player.getHealth() == player.getMaxHealth() && player.isAlive(), "aucun dégât");
        helper.assertTrue(Substances.detox(player) && !player.hasEffect(SubstanceRegistry.DUST_CRASH.get()),
                "le charbon actif coupe la descente");
        done(helper, player);
    }

    /** La fin naturelle d'un effet, sans attendre sa durée. */
    private static void endEffect(ServerPlayer player, net.minecraft.world.effect.MobEffect effect) {
        player.getActiveEffectsMap().remove(effect);
        effect.removeAttributeModifiers(player, player.getAttributes(), 0);
    }

    @GameTest(template = "test/plancher", batch = "drogues")
    public static void lHerbeSongeProlongeJusquADixMinutes(GameTestHelper helper) {
        ServerPlayer player = player(helper, "s3_songe");
        Substances.dream(player, 3600);
        Substances.dream(player, 3600);
        helper.assertTrue(player.getEffect(SubstanceRegistry.DREAM.get()).getDuration() == 7200, "prolonge");
        Substances.dream(player, 30_000);
        helper.assertTrue(player.getEffect(SubstanceRegistry.DREAM.get()).getDuration() == 12_000, "dix minutes au plus");
        player.removeAllEffects();
        Substances.eatCake(player);
        for (int i = 0; i < 1199; i++) {
            tick(player);
        }
        helper.assertTrue(!player.hasEffect(SubstanceRegistry.DREAM.get()), "le gâteau n'agit pas avant une minute");
        tick(player);
        helper.assertTrue(player.getEffect(SubstanceRegistry.DREAM.get()).getDuration() == 7200, "et dure deux fois plus");
        helper.assertTrue(player.getHealth() == player.getMaxHealth(), "aucun dégât");
        done(helper, player);
    }

    @GameTest(template = "test/plancher", batch = "boissons")
    public static void lesRecettesDeBoissonsSontOuvertesATous(GameTestHelper helper) {
        var manager = helper.getLevel().getRecipeManager();
        for (var recipe : manager.getAllRecipesFor(dev.oneforallsurvival.farm.cellar.CellarRegistry.FERMENTING_TYPE.get())) {
            String path = recipe.getId().getPath();
            boolean drink = path.endsWith("/beer") || path.endsWith("/cider") || path.endsWith("/wine")
                    || path.endsWith("/cane_must");
            helper.assertTrue(recipe.openToAll() == drink, "ouverte à tous : " + path + " = " + recipe.openToAll());
        }
        for (String name : new String[] {"still", "clandestine_lab", "dream_roll", "dreamherb_cake", "coffee",
                "coffee_beans", "roasted_coffee_beans_from_smelting", "cellar/beer", "cellar/cider",
                "cellar/cane_must", "processing/rum", "processing/apple_brandy", "processing/wreck_dust"}) {
            helper.assertTrue(manager.byKey(new ResourceLocation("oneforallsurvival", name)).isPresent(),
                    "recette absente : " + name);
        }
        helper.succeed();
    }
}
