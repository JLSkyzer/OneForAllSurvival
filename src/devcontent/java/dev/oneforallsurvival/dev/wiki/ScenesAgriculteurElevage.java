package dev.oneforallsurvival.dev.wiki;

import static dev.oneforallsurvival.dev.wiki.ScenesTelephone.constat;
import static dev.oneforallsurvival.dev.wiki.ScenesTelephone.ile;

import dev.oneforallsurvival.farm.FarmRegistry;
import dev.oneforallsurvival.farm.FeederBlockEntity;
import dev.oneforallsurvival.farm.TroughBlock;
import dev.oneforallsurvival.farm.TroughBlockEntity;
import dev.oneforallsurvival.farm.care.AnimalCare;
import dev.oneforallsurvival.food.FoodRegistry;
import dev.oneforallsurvival.food.SmokerBlock;
import dev.oneforallsurvival.food.SmokerBlockEntity;
import dev.oneforallsurvival.food.client.SmokerScreen;
import dev.oneforallsurvival.role.RoleBook;
import dev.oneforallsurvival.role.RoleSavedData;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
import net.minecraftforge.fluids.FluidStack;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.Vec3;

/**
 * Le chapitre « Agriculteur » du wiki (lot B) : la mangeoire et l'abreuvoir avec leurs animaux, la lecture de l'état
 * exact d'un animal (accroupi, main vide) et le fumoir à bois. Dossier de sortie à part ({@code agriculteur-elevage}),
 * pour ne pas se marcher sur les pieds avec les scènes des autres lots du même chapitre publié.
 */
public final class ScenesAgriculteurElevage implements Chapitre {

    private static final BlockPos ORIGINE = new BlockPos(0, 0, 0);

    @Override
    public String id() {
        return "agriculteur-elevage";
    }

    @Override
    public void scenes(Atelier atelier) {
        mangeoire(atelier);
        lecture(atelier);
        fumoir(atelier);
    }

    private static void agriculteur(ServerPlayer j) {
        RoleSavedData.get(j.server).book().assign(j.getUUID(), RoleBook.FARMER_ROLE_ID);
        j.getInventory().clearContent();
    }

    private static <T extends Mob> T animal(Lieu lieu, EntityType<T> type, double x, double z, float lacet) {
        T bete = type.create(lieu.monde());
        Vec3 ou = lieu.v(x, 0, z);
        bete.moveTo(ou.x, ou.y, ou.z, lacet, 0F);
        bete.setNoAi(true);
        bete.setPersistenceRequired();
        lieu.monde().addFreshEntity(bete);
        return bete;
    }

    private static void garnir(Lieu lieu) {
        var be = (FeederBlockEntity) lieu.monde().getBlockEntity(lieu.p(0, 0, 0));
        be.setItem(0, new ItemStack(Items.WHEAT, 24));
        be.setItem(1, new ItemStack(Items.WHEAT_SEEDS, 16));
        be.setItem(2, new ItemStack(Items.CARROT, 12));
    }

    private void mangeoire(Atelier atelier) {
        atelier.scene("mangeoire")
                .serveur("mangeoire garnie, abreuvoir plein, quatre animaux, Robin agriculteur", lieu -> {
                    ile(lieu);
                    ScenesEconomie.quitterFigurants();
                    lieu.poser(0, 0, 0, FarmRegistry.FEEDER.get().defaultBlockState());
                    lieu.poser(2, 0, 0, FarmRegistry.TROUGH.get().defaultBlockState().setValue(TroughBlock.FILL, 4));
                    garnir(lieu);
                    var abreuvoir = (TroughBlockEntity) lieu.monde().getBlockEntity(lieu.p(2, 0, 0));
                    abreuvoir.tank().fill(new FluidStack(Fluids.WATER, TroughBlockEntity.CAPACITY),
                            net.minecraftforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE);
                    animal(lieu, EntityType.COW, -1.6, 1.4, 200F);
                    animal(lieu, EntityType.COW, 0.9, 2.1, 160F);
                    animal(lieu, EntityType.SHEEP, 3.4, 1.2, 150F);
                    animal(lieu, EntityType.CHICKEN, 1.2, -1.6, 20F);
                    agriculteur(lieu.joueur());
                    constat("mangeoire garnie : " + lieu.monde().getBlockEntity(lieu.p(0, 0, 0)));
                })
                .pause(2000)
                .camera(new Vec3(1.2, 2.6, 5.4), new Vec3(1.0, 0.4, 0.6))
                .repereBloc("mangeoire", ORIGINE, 0.5, 1.0, 0.5)
                .repereBloc("abreuvoir", new BlockPos(2, 0, 0), 0.5, 0.8, 0.5)
                .prise("mangeoire-hero")
                .echelle(2)
                .regarder(ORIGINE, new Vec3(0.0, 0.7, 2.4))
                .ouvrirBloc(ORIGINE, Direction.SOUTH, ContainerScreen.class)
                .pause(800)
                .prise("mangeoire-ecran")
                .fermer();
    }

    private static Cow vache(Minecraft mc) {
        return mc.level.getEntitiesOfClass(Cow.class, mc.player.getBoundingBox().inflate(6)).get(0);
    }

    private void lecture(Atelier atelier) {
        atelier.scene("lecture")
                .serveur("une vache affamée près d'une mangeoire, Robin agriculteur au sol", lieu -> {
                    ile(lieu);
                    ScenesEconomie.quitterFigurants();
                    lieu.poser(2, 0, 0, FarmRegistry.TROUGH.get().defaultBlockState().setValue(TroughBlock.FILL, 4));
                    var abreuvoir = (TroughBlockEntity) lieu.monde().getBlockEntity(lieu.p(2, 0, 0));
                    abreuvoir.tank().fill(new FluidStack(Fluids.WATER, TroughBlockEntity.CAPACITY),
                            net.minecraftforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE);
                    Cow vache = animal(lieu, EntityType.COW, 0.5, -1.5, 0F);
                    AnimalCare.setSinceMeal(vache, 300_000L);
                    ServerPlayer j = lieu.joueur();
                    agriculteur(j);
                    j.setGameMode(GameType.SURVIVAL);
                    j.getAbilities().flying = false;
                    j.onUpdateAbilities();
                    j.setNoGravity(false);
                    Vec3 ou = lieu.v(0.5, 0, 0.5);
                    j.teleportTo(lieu.monde(), ou.x, ou.y, ou.z, 180F, 10F);
                })
                .pause(1800)
                .client("accroupi, face à la vache", mc -> {
                    WikiStudio.elements(VanillaGuiOverlay.HOTBAR, VanillaGuiOverlay.RECORD_OVERLAY);
                    mc.options.keyShift.setDown(true);
                    mc.player.setYRot(180F);
                    mc.player.setXRot(18F);
                })
                .pause(700)
                .client("vrai clic droit sur la vache affamée", mc ->
                        mc.gameMode.interact(mc.player, vache(mc), InteractionHand.MAIN_HAND))
                .pause(900)
                .prise("lecture-affame")
                .serveur("la vache vient de manger, avec eau et espace", lieu -> {
                    var v = lieu.monde().getEntitiesOfClass(Cow.class,
                            new net.minecraft.world.phys.AABB(lieu.p(0, 0, 0)).inflate(8)).get(0);
                    AnimalCare.feed(v);
                    constat("après le repas : " + AnimalCare.hunger(v));
                })
                .pause(700)
                .client("vrai clic droit, une seconde fois", mc ->
                        mc.gameMode.interact(mc.player, vache(mc), InteractionHand.MAIN_HAND))
                .pause(900)
                .prise("lecture-rassasie")
                .client("debout", mc -> mc.options.keyShift.setDown(false));
    }

    private void fumoir(Atelier atelier) {
        atelier.scene("fumoir")
                .serveur("fumoir à bois allumé, bœuf, poisson, bois et sel, Robin agriculteur", lieu -> {
                    ile(lieu);
                    ScenesEconomie.quitterFigurants();
                    lieu.poser(0, 0, 0, FoodRegistry.SMOKER.get().defaultBlockState()
                            .setValue(SmokerBlock.FACING, Direction.SOUTH).setValue(SmokerBlock.LIT, true));
                    var be = (SmokerBlockEntity) lieu.monde().getBlockEntity(lieu.p(0, 0, 0));
                    var inv = be.inventory();
                    inv.setStackInSlot(0, new ItemStack(Items.BEEF, 2));
                    inv.setStackInSlot(1, new ItemStack(Items.SALMON, 2));
                    inv.setStackInSlot(2, new ItemStack(Items.PORKCHOP, 3));
                    inv.setStackInSlot(SmokerBlockEntity.SLOT_FUEL, new ItemStack(Items.OAK_LOG, 6));
                    inv.setStackInSlot(SmokerBlockEntity.SLOT_SALT,
                            new ItemStack(net.minecraftforge.registries.ForgeRegistries.ITEMS.getValue(
                                    new net.minecraft.resources.ResourceLocation("oneforallsurvival", "salt")), 4));
                    for (int i = 0; i < 1500; i++) {
                        be.tick();
                    }
                    agriculteur(lieu.joueur());
                    constat("fumoir en route : " + be.progress(0) + " ticks sur la voie 0");
                })
                .pause(1500)
                .camera(new Vec3(1.8, 1.7, 2.8), new Vec3(0.5, 0.6, 0.5))
                .repereBloc("fumoir", ORIGINE, 0.5, 1.0, 0.5)
                .prise("fumoir-hero")
                .echelle(2)
                .regarder(ORIGINE, new Vec3(0.0, 0.7, 2.4))
                .ouvrirBloc(ORIGINE, Direction.SOUTH, SmokerScreen.class)
                .pause(800)
                .prise("fumoir-ecran-en-cours")
                .fermer()
                .serveur("la ration est prête", lieu -> {
                    var be = (SmokerBlockEntity) lieu.monde().getBlockEntity(lieu.p(0, 0, 0));
                    for (int i = 0; i < 5000; i++) {
                        be.tick();
                    }
                    constat("fumoir fini : " + be.inventory().getStackInSlot(SmokerBlockEntity.SLOT_OUT0));
                })
                .regarder(ORIGINE, new Vec3(0.0, 0.7, 2.4))
                .ouvrirBloc(ORIGINE, Direction.SOUTH, SmokerScreen.class)
                .pause(800)
                .prise("fumoir-ecran-pret")
                .fermer();
    }
}
