package dev.oneforallsurvival.dev.wiki;

import static dev.oneforallsurvival.dev.wiki.ScenesTelephone.ile;

import dev.oneforallsurvival.dev.JoueurDeTest;
import dev.oneforallsurvival.farm.cellar.CellarRegistry;
import dev.oneforallsurvival.food.FoodRegistry;
import dev.oneforallsurvival.role.RoleBook;
import dev.oneforallsurvival.role.RoleEvents;
import dev.oneforallsurvival.role.RoleSavedData;
import dev.oneforallsurvival.substance.DrugTests;
import dev.oneforallsurvival.substance.ProcessorBlock;
import dev.oneforallsurvival.substance.SubstanceRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.BookViewScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
import net.minecraftforge.registries.ForgeRegistries;

/** Le chapitre « Substances » du wiki (features 129 à 135, 137 et 138). La chicha est au chapitre « Loisirs ». */
public final class ScenesSubstances implements Chapitre {

    private static volatile ItemStack proces = ItemStack.EMPTY;

    @Override
    public String id() {
        return "substances";
    }

    @Override
    public void scenes(Atelier atelier) {
        atelier.scene("plantes")
                .serveur("jardin", lieu -> {
                    jardin(lieu);
                    lieu.poser(-3, 0, -1, SubstanceRegistry.WILD_TOBACCO.get().defaultBlockState());
                    lieu.poser(-1, 0, -1, SubstanceRegistry.WILD_DREAMHERB.get().defaultBlockState());
                    lieu.poser(1, 0, -1, SubstanceRegistry.WILD_COFFEE.get().defaultBlockState());
                    lieu.poser(3, -1, -1, Blocks.MOSSY_STONE_BRICKS.defaultBlockState());
                    lieu.poser(3, 0, -2, Blocks.CHISELED_STONE_BRICKS.defaultBlockState());
                    lieu.poser(3, 0, -1, SubstanceRegistry.RUIN_MUSHROOM.get().defaultBlockState());
                })
                .camera(new Vec3(0.5, 1.6, 3.0), new Vec3(0.5, 0.3, -0.5))
                .repereBloc("tabac", new BlockPos(-3, 0, -1), 0.5, 0.9, 0.5)
                .repereBloc("songe", new BlockPos(-1, 0, -1), 0.5, 0.9, 0.5)
                .repereBloc("cafe", new BlockPos(1, 0, -1), 0.5, 0.9, 0.5)
                .repereBloc("champignon", new BlockPos(3, 0, -1), 0.5, 0.6, 0.5)
                .prise("plantes-sauvages")
                .serveur("cultures", lieu -> {
                    jardin(lieu);
                    CropBlock[] cultures = {SubstanceRegistry.TOBACCO_CROP.get(), SubstanceRegistry.DREAMHERB_CROP.get(),
                            SubstanceRegistry.COFFEE_CROP.get()};
                    for (int z = 0; z < cultures.length; z++) {
                        for (int age = 0; age < 4; age++) {
                            BlockPos sol = new BlockPos(age - 2, -1, -z);
                            lieu.poser(sol.getX(), -1, sol.getZ(), Blocks.FARMLAND.defaultBlockState()
                                    .setValue(net.minecraft.world.level.block.FarmBlock.MOISTURE, 7));
                            lieu.poser(sol.getX(), 0, sol.getZ(), cultures[z]
                                    .getStateForAge(age * cultures[z].getMaxAge() / 3));
                        }
                    }
                })
                .camera(new Vec3(2.6, 2.4, 2.8), new Vec3(-0.3, 0.2, -0.9))
                .prise("plantes-cultures");

        atelier.scene("alambic")
                .serveur("atelier", lieu -> {
                    jardin(lieu);
                    lieu.poser(-1, -1, -1, Blocks.NETHERRACK.defaultBlockState());
                    lieu.poser(-1, 0, -1, Blocks.FIRE.defaultBlockState());
                    lieu.poser(-1, 1, -1, SubstanceRegistry.STILL.get().defaultBlockState()
                            .setValue(ProcessorBlock.FACING, Direction.SOUTH)
                            .setValue(ProcessorBlock.LIT, true));
                    lieu.poser(1, 0, -1, CellarRegistry.FERMENTING_BARREL.get().defaultBlockState());
                    lieu.poser(2, 0, -1, FoodRegistry.DRYER.get().defaultBlockState());
                })
                .camera(new Vec3(0.8, 2.0, 2.4), new Vec3(0.3, 0.7, -0.5))
                .repereBloc("alambic", new BlockPos(-1, 1, -1), 0.5, 0.9, 0.5)
                .repereBloc("feu", new BlockPos(-1, 0, -1), 0.5, 0.3, 1.0)
                .repereBloc("tonneau", new BlockPos(1, 0, -1), 0.5, 0.9, 0.5)
                .repereBloc("sechoir", new BlockPos(2, 0, -1), 0.5, 0.9, 0.5)
                .pause(1500)
                .prise("alambic-atelier");

        atelier.scene("fumer")
                .serveur("fumeuse", lieu -> {
                    jardin(lieu);
                    JoueurDeTest j = ScenesEconomie.figurant(lieu, "Maelle", new Vec3(0.5, 0, -0.5), 30F, true);
                    ServerPlayer m = j.joueur();
                    m.setItemInHand(InteractionHand.MAIN_HAND, pile("cigarette", 1));
                    m.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.FLINT_AND_STEEL));
                    m.gameMode.useItem(m, m.serverLevel(), m.getMainHandItem(), InteractionHand.MAIN_HAND);
                })
                .camera(new Vec3(-1.0, 1.7, 1.9), new Vec3(0.4, 1.3, -0.5))
                .pause(1200)
                .serveur("elle aspire", lieu -> {
                    ServerPlayer m = ScenesEconomie.figurant("Maelle").joueur();
                    m.gameMode.useItem(m, m.serverLevel(), m.getMainHandItem(), InteractionHand.MAIN_HAND);
                    // Un figurant n'est pas tiqué : sans ceci son équipement n'atteint pas le client.
                    m.doTick();
                    m.doTick();
                })
                .pause(600)
                .prise("fumer-aspire")
                .serveur("elle souffle", lieu -> {
                    ServerPlayer m = ScenesEconomie.figurant("Maelle").joueur();
                    for (int i = 0; i < 30; i++) {
                        m.doTick();
                    }
                    m.releaseUsingItem();
                })
                .pause(250)
                .prise("fumer-nuage")
                .serveur("rangement", lieu -> ScenesEconomie.quitterFigurants());

        atelier.scene("ivresse")
                .serveur("plage", lieu -> paysage(lieu))
                .camera(new Vec3(0.5, 1.7, 3.5), new Vec3(0.5, 0.9, -1.5))
                .pause(1500)
                .prise("ivresse-sobre")
                .serveur("palier 2", lieu -> effet(lieu, SubstanceRegistry.DRUNK.get(), 240))
                .pause(2500)
                .prise("ivresse-palier-2")
                .serveur("palier 4", lieu -> {
                    // Sans retrait, le plus fort resterait « caché » sous le précédent.
                    Scene.joueur(lieu.serveur()).removeAllEffects();
                    effet(lieu, SubstanceRegistry.DRUNK.get(), 480);
                })
                .pause(2500)
                .prise("ivresse-palier-4")
                .serveur("herbe-songe", lieu -> {
                    Scene.joueur(lieu.serveur()).removeAllEffects();
                    effet(lieu, SubstanceRegistry.DREAM.get(), 120);
                })
                .pause(2500)
                .prise("songe-couleurs")
                .serveur("descente", lieu -> {
                    Scene.joueur(lieu.serveur()).removeAllEffects();
                    effet(lieu, SubstanceRegistry.DUST_CRASH.get(), 60);
                })
                .client("le voile seul", mc -> {
                    WikiStudio.ath(mc, true);
                    WikiStudio.couche(new net.minecraft.resources.ResourceLocation("oneforallsurvival",
                            "substance_vision"));
                    WikiStudio.reticule(false);
                })
                .pause(2000)
                .prise("poussiere-descente")
                .serveur("dégrisé", lieu -> Scene.joueur(lieu.serveur()).removeAllEffects());

        atelier.scene("labo")
                .serveur("labo", lieu -> {
                    jardin(lieu);
                    lieu.poser(0, 0, -1, SubstanceRegistry.LAB.get().defaultBlockState());
                    var at = lieu.p(0, 0, -1);
                    lieu.serveur().getCommands().performPrefixedCommand(
                            lieu.serveur().createCommandSourceStack().withSuppressedOutput(),
                            "data merge block " + at.getX() + " " + at.getY() + " " + at.getZ() + " {contents:["
                                    + "{id:\"oneforallsurvival:dried_ruin_mushroom\",Count:3b},"
                                    + "{id:\"minecraft:gunpowder\",Count:1b},{id:\"minecraft:sugar\",Count:1b}]}");
                })
                .camera(new Vec3(1.6, 1.8, 1.8), new Vec3(0.5, 0.8, -0.5))
                .pause(6000)
                .prise("labo-de-pres")
                .camera(new Vec3(8.0, 6.0, 28.0), new Vec3(0.5, 3.0, -0.5))
                .pause(12000)
                .prise("labo-de-loin");

        atelier.scene("depistage")
                .serveur("policier", lieu -> {
                    paysage(lieu);
                    ServerPlayer robin = Scene.joueur(lieu.serveur());
                    robin.removeAllEffects();
                    effet(lieu, SubstanceRegistry.DRUNK.get(), 100);
                    ServerPlayer p = ScenesEconomie.figurant(lieu, "Sacha", new Vec3(0.5, 0, 0.0), 0F, true).joueur();
                    role(p, RoleBook.POLICE_ROLE_ID);
                    p.setItemInHand(InteractionHand.MAIN_HAND, pile("breathalyzer", 1));
                })
                .camera(new Vec3(0.5, 1.8, 1.9), new Vec3(0.5, 1.5, 0.0))
                .client("tchat", ScenesEconomie::chatVisible)
                .serveur("il demande", lieu -> {
                    ServerPlayer p = ScenesEconomie.figurant("Sacha").joueur();
                    ServerPlayer robin = Scene.joueur(lieu.serveur());
                    p.getMainHandItem().interactLivingEntity(p, robin, InteractionHand.MAIN_HAND);
                })
                .pause(800)
                .prise("depistage-demande")
                .serveur("Robin accepte", lieu -> {
                    ServerPlayer robin = Scene.joueur(lieu.serveur());
                    DrugTests.answer(robin, DrugTests.pendingCode(robin), true);
                    ServerPlayer p = ScenesEconomie.figurant("Sacha").joueur();
                    proces = p.getInventory().items.stream().filter(s -> s.is(Items.WRITTEN_BOOK)).findFirst()
                            .orElseThrow(() -> new IllegalStateException("pas de procès-verbal")).copy();
                })
                .pause(800)
                .client("le livre", mc -> mc.setScreen(new BookViewScreen(new BookViewScreen.WrittenBookAccess(proces))))
                .pause(800)
                .prise("depistage-proces-verbal")
                .fermer()
                .serveur("rangement", lieu -> ScenesEconomie.quitterFigurants());

        atelier.scene("charbon")
                .serveur("médecin", lieu -> {
                    paysage(lieu);
                    ServerPlayer d = ScenesEconomie.figurant(lieu, "Lena", new Vec3(0.5, 0, 0.0), 0F, true).joueur();
                    role(d, RoleBook.DOCTOR_ROLE_ID);
                    d.setItemInHand(InteractionHand.MAIN_HAND, pile("activated_charcoal", 2));
                })
                .camera(new Vec3(0.5, 1.9, 2.6), new Vec3(0.5, 1.4, 0.0))
                .client("tchat", ScenesEconomie::chatVisible)
                .serveur("ivre", lieu -> effet(lieu, SubstanceRegistry.DRUNK.get(), 360))
                .pause(2500)
                .prise("charbon-avant")
                .serveur("elle donne", lieu -> {
                    ServerPlayer d = ScenesEconomie.figurant("Lena").joueur();
                    d.getMainHandItem().interactLivingEntity(d, Scene.joueur(lieu.serveur()), InteractionHand.MAIN_HAND);
                })
                .pause(2000)
                .prise("charbon-apres")
                .serveur("rangement", lieu -> ScenesEconomie.quitterFigurants());
    }

    private static void role(ServerPlayer j, String id) {
        RoleSavedData roles = RoleSavedData.get(j.server);
        roles.book().assign(j.getUUID(), id);
        roles.setDirty();
        RoleEvents.refreshAll(j.server);
    }

    private static void jardin(Lieu lieu) {
        ScenesEconomie.quitterFigurants();
        ile(lieu);
        for (int x = -6; x <= 6; x++) {
            for (int z = -4; z <= 4; z++) {
                lieu.poser(x, -1, z, Blocks.GRASS_BLOCK.defaultBlockState());
            }
        }
    }

    private static void paysage(Lieu lieu) {
        jardin(lieu);
        for (int x = -6; x <= 6; x += 3) {
            lieu.poser(x, 0, -4, Blocks.OAK_FENCE.defaultBlockState());
            lieu.poser(x, 1, -4, Blocks.LANTERN.defaultBlockState());
        }
        lieu.poser(-2, 0, -2, Blocks.HAY_BLOCK.defaultBlockState());
        lieu.poser(3, 0, -2, Blocks.BARREL.defaultBlockState());
    }

    private static void effet(Lieu lieu, MobEffect effet, int secondes) {
        Scene.joueur(lieu.serveur()).addEffect(
                new MobEffectInstance(effet, secondes * 20, 0, false, false, true));
    }

    private static ItemStack pile(String nom, int n) {
        return new ItemStack(ForgeRegistries.ITEMS.getValue(
                new net.minecraft.resources.ResourceLocation("oneforallsurvival", nom)), n);
    }
}
