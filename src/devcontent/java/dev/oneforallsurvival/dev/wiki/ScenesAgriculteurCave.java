package dev.oneforallsurvival.dev.wiki;

import static dev.oneforallsurvival.dev.wiki.ScenesTelephone.constat;
import static dev.oneforallsurvival.dev.wiki.ScenesTelephone.ile;

import dev.oneforallsurvival.farm.cellar.CellarBlock;
import dev.oneforallsurvival.farm.cellar.CellarBlockEntity;
import dev.oneforallsurvival.farm.cellar.CellarRegistry;
import dev.oneforallsurvival.farm.cellar.CheeseWheelBlock;
import dev.oneforallsurvival.farm.cellar.CheeseWheelBlockEntity;
import dev.oneforallsurvival.farm.cellar.client.CellarScreen;
import dev.oneforallsurvival.role.RoleBook;
import dev.oneforallsurvival.role.RoleSavedData;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

/**
 * Le chapitre « Agriculteur » du wiki (lot C) : le tonneau de fermentation (chargé, au travail, prêt), la presse à
 * fromage, les trois étages d'une meule et sa découpe au couteau. Dossier de sortie à part ({@code agriculteur-cave}).
 * Les temps du monde sont avancés par {@code rewind}, comme à la console des essais.
 */
public final class ScenesAgriculteurCave implements Chapitre {

    private static final BlockPos ORIGINE = new BlockPos(0, 0, 0);

    @Override
    public String id() {
        return "agriculteur-cave";
    }

    @Override
    public void scenes(Atelier atelier) {
        tonneau(atelier);
        presse(atelier);
        meules(atelier);
    }

    private static ServerPlayer agriculteur(ServerPlayer j, ItemStack... piles) {
        RoleSavedData.get(j.server).book().assign(j.getUUID(), RoleBook.FARMER_ROLE_ID);
        j.getInventory().clearContent();
        for (int i = 0; i < piles.length; i++) {
            j.getInventory().setItem(i, piles[i]);
        }
        j.getInventory().selected = 0;
        return j;
    }

    private static CellarBlockEntity poste(Lieu lieu, int x, net.minecraft.world.level.block.Block bloc) {
        lieu.poser(x, 0, 0, bloc.defaultBlockState().setValue(CellarBlock.FACING, Direction.SOUTH));
        return (CellarBlockEntity) lieu.monde().getBlockEntity(lieu.p(x, 0, 0));
    }

    private static void meule(Lieu lieu, int x, long age, int coupe) {
        lieu.poser(x, 0, 0, CellarRegistry.CHEESE_WHEEL.get().defaultBlockState().setValue(CheeseWheelBlock.CUT, coupe));
        var be = (CheeseWheelBlockEntity) lieu.monde().getBlockEntity(lieu.p(x, 0, 0));
        be.settle();
        be.addAge(age);
    }

    private void tonneau(Atelier atelier) {
        atelier.scene("tonneau")
                .serveur("tonneau chargé de baies et d'un seau d'eau, Robin agriculteur", lieu -> {
                    ile(lieu);
                    ScenesEconomie.quitterFigurants();
                    var tonneau = poste(lieu, 0, CellarRegistry.FERMENTING_BARREL.get());
                    tonneau.inventory().setStackInSlot(0, new ItemStack(Items.SWEET_BERRIES, 8));
                    tonneau.inventory().setStackInSlot(1, new ItemStack(Items.WATER_BUCKET));
                    agriculteur(lieu.joueur());
                    constat("tonneau chargé : " + tonneau.state());
                })
                .pause(1500)
                .camera(new Vec3(1.7, 1.55, 2.4), new Vec3(0.4, 0.5, 0.2))
                .prise("tonneau-hero")
                .echelle(2)
                .regarder(ORIGINE, new Vec3(0.0, 0.7, 2.4))
                .ouvrirBloc(ORIGINE, Direction.SOUTH, CellarScreen.class)
                .pause(900)
                .prise("tonneau-charge")
                .serveur("le vin travaille", lieu -> {
                    var tonneau = (CellarBlockEntity) lieu.monde().getBlockEntity(lieu.p(0, 0, 0));
                    boolean parti = tonneau.start(lieu.joueur());
                    tonneau.rewind(20_000);
                    constat("fermentation lancée : " + parti + ", " + tonneau.state());
                })
                .pause(1400)
                .prise("tonneau-travail")
                .serveur("le vin est prêt", lieu -> {
                    var tonneau = (CellarBlockEntity) lieu.monde().getBlockEntity(lieu.p(0, 0, 0));
                    tonneau.rewind(40_000);
                    tonneau.settle();
                    constat("après 60 000 ticks : " + tonneau.state());
                })
                .pause(1400)
                .prise("tonneau-pret")
                .fermer();
    }

    private void presse(Atelier atelier) {
        atelier.scene("presse")
                .serveur("presse chargée de quatre caillés, Robin agriculteur", lieu -> {
                    ile(lieu);
                    ScenesEconomie.quitterFigurants();
                    var presse = poste(lieu, 0, CellarRegistry.CHEESE_PRESS.get());
                    presse.inventory().setStackInSlot(0, new ItemStack(CellarRegistry.CURD.get(), 4));
                    agriculteur(lieu.joueur());
                    constat("presse chargée : " + presse.state());
                })
                .pause(1500)
                .camera(new Vec3(1.7, 1.55, 2.4), new Vec3(0.4, 0.5, 0.2))
                .prise("presse-hero")
                .echelle(2)
                .regarder(ORIGINE, new Vec3(0.0, 0.7, 2.4))
                .ouvrirBloc(ORIGINE, Direction.SOUTH, CellarScreen.class)
                .pause(900)
                .prise("presse-charge")
                .serveur("la meule est pressée", lieu -> {
                    var presse = (CellarBlockEntity) lieu.monde().getBlockEntity(lieu.p(0, 0, 0));
                    boolean parti = presse.start(lieu.joueur());
                    presse.rewind(7_000);
                    presse.settle();
                    constat("pressée : " + parti + ", " + presse.state());
                })
                .pause(1400)
                .prise("presse-prete")
                .fermer();
    }

    private void meules(Atelier atelier) {
        atelier.scene("meules")
                .serveur("trois meules d'âges différents et une meule entamée, Robin agriculteur avec un couteau", lieu -> {
                    ile(lieu);
                    ScenesEconomie.quitterFigurants();
                    meule(lieu, -2, 0, 0);
                    meule(lieu, -1, 30_000, 0);
                    meule(lieu, 0, 120_000, 0);
                    meule(lieu, 2, 30_000, 2);
                    agriculteur(lieu.joueur(), new ItemStack(BuiltInRegistries.ITEM.get(
                            new ResourceLocation("farmersdelight", "iron_knife"))));
                    constat("meules posées");
                })
                .pause(1500)
                .camera(new Vec3(0.2, 1.7, 3.2), new Vec3(0.0, 0.3, 0.0))
                .prise("meules-etages")
                .camera(new Vec3(2.3, 1.2, 1.9), new Vec3(2.0, 0.2, 0.0))
                .pause(500)
                .prise("meule-entamee");
    }
}
