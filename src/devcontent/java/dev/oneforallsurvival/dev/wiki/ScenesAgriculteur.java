package dev.oneforallsurvival.dev.wiki;

import static dev.oneforallsurvival.dev.wiki.ScenesTelephone.constat;
import static dev.oneforallsurvival.dev.wiki.ScenesTelephone.ile;

import dev.oneforallsurvival.bench.BenchKind;
import dev.oneforallsurvival.bench.BenchRegistry;
import dev.oneforallsurvival.bench.JobBenchBlock;
import dev.oneforallsurvival.bench.client.BenchClientState;
import dev.oneforallsurvival.bench.client.BenchScreen;
import dev.oneforallsurvival.dev.JoueurDeTest;
import dev.oneforallsurvival.economy.Coin;
import dev.oneforallsurvival.economy.TreasuryAccount;
import dev.oneforallsurvival.farm.FarmRegistry;
import dev.oneforallsurvival.farm.greenhouse.GreenhouseControllerBlockEntity;
import dev.oneforallsurvival.farm.greenhouse.GreenhouseRegistry;
import dev.oneforallsurvival.farm.greenhouse.client.GreenhouseScreen;
import dev.oneforallsurvival.food.FoodRegistry;
import dev.oneforallsurvival.farm.granary.GranaryBlock;
import dev.oneforallsurvival.farm.granary.GranaryBlockEntity;
import dev.oneforallsurvival.farm.granary.GranaryMenu;
import dev.oneforallsurvival.farm.granary.GranaryTrade;
import dev.oneforallsurvival.farm.granary.client.GranaryClientData;
import dev.oneforallsurvival.farm.granary.client.GranaryScreen;
import dev.oneforallsurvival.role.RoleBook;
import dev.oneforallsurvival.role.RoleSavedData;
import dev.oneforallsurvival.townhall.RecordAuthor;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.FarmBlock;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.IFluidHandler;

/**
 * Le chapitre « Agriculteur » du wiki (lot A) : l'établi habillé en grange, la faux sur un champ mûr (avant et après,
 * vrai clic droit du jeu) et le grenier communal avec ses quatre onglets. Les dépôts du registre sont joués par une
 * joueuse simulée (Maelle) dans le vrai menu.
 */
public final class ScenesAgriculteur implements Chapitre {

    private static final BlockPos ETABLI = new BlockPos(0, 0, 0);
    private static final BlockPos GRENIER = new BlockPos(0, 0, 0);
    private static final BlockPos CENTRE = new BlockPos(0, -1, 0);
    private static final String MAELLE = "Maelle";

    @Override
    public String id() {
        return "agriculteur";
    }

    @Override
    public void scenes(Atelier atelier) {
        etabli(atelier);
        faux(atelier);
        grenier(atelier);
        serre(atelier);
    }

    private static void metier(ServerPlayer j, String role) {
        RoleSavedData.get(j.server).book().assign(j.getUUID(), role);
    }

    private static void equiper(ServerPlayer j, ItemStack... piles) {
        j.getInventory().clearContent();
        for (int i = 0; i < piles.length; i++) {
            j.getInventory().setItem(i, piles[i]);
        }
        j.getInventory().selected = 0;
    }

    /** Un champ de blé de 7 x 7 autour de l'origine, mûr sauf une rangée, posé dans le sol. */
    private static void champ(Lieu lieu) {
        for (int x = -3; x <= 3; x++) {
            for (int z = -3; z <= 3; z++) {
                lieu.poser(x, -1, z, Blocks.FARMLAND.defaultBlockState().setValue(FarmBlock.MOISTURE, 7));
                CropBlock ble = (CropBlock) Blocks.WHEAT;
                lieu.poser(x, 0, z, ble.getStateForAge(x == 1 ? 3 : 7));
            }
        }
    }

    private void etabli(Atelier atelier) {
        atelier.scene("etabli")
                .serveur("établi d'agriculteur, Robin agriculteur et ses matières", lieu -> {
                    ile(lieu);
                    ScenesEconomie.quitterFigurants();
                    lieu.poser(0, 0, 0, BenchRegistry.block(BenchKind.FARMER).defaultBlockState()
                            .setValue(JobBenchBlock.FACING, Direction.SOUTH));
                    ServerPlayer j = lieu.joueur();
                    metier(j, RoleBook.FARMER_ROLE_ID);
                    equiper(j, new ItemStack(Items.IRON_INGOT, 16), new ItemStack(Items.STICK, 32),
                            new ItemStack(Items.OAK_PLANKS, 32), new ItemStack(Items.HAY_BLOCK, 8),
                            new ItemStack(Items.CHEST, 2), new ItemStack(Items.OAK_LOG, 16));
                })
                .pause(1500)
                .camera(new Vec3(1.7, 1.55, 2.4), new Vec3(0.4, 0.6, 0.2))
                .repereBloc("plateau", ETABLI, 0.5, 1.0, 0.7)
                .prise("etabli-hero")
                .echelle(2)
                .regarder(ETABLI, new Vec3(0.0, 0.7, 2.4))
                .ouvrirBloc(ETABLI, Direction.SOUTH, BenchScreen.class)
                .attendre("catalogue", () -> !BenchClientState.catalog().isEmpty())
                .client("la faux", mc -> choisir(mc, "oneforallsurvival:scythe"))
                .pause(800)
                .prise("etabli-ecran")
                .client("constat", mc -> constat("établi d'agriculteur : " + BenchClientState.catalog().size()
                        + " recettes"))
                .fermer();
    }

    private static void choisir(Minecraft mc, String resultat) {
        ResourceLocation voulu = new ResourceLocation(resultat);
        var recette = BenchClientState.catalog().stream()
                .filter(r -> voulu.equals(BuiltInRegistries.ITEM.getKey(r.result().getItem())))
                .findFirst().orElseThrow(() -> new IllegalStateException("recette absente : " + resultat));
        if (!(mc.screen instanceof BenchScreen e) || !e.selectById(recette.id())) {
            throw new IllegalStateException("recette introuvable à l'écran : " + resultat);
        }
    }

    private void faux(Atelier atelier) {
        atelier.scene("faux")
                .serveur("champ de blé mûr, Robin agriculteur, la faux en main", lieu -> {
                    ile(lieu);
                    champ(lieu);
                    ServerPlayer j = lieu.joueur();
                    metier(j, RoleBook.FARMER_ROLE_ID);
                    equiper(j, new ItemStack(FarmRegistry.SCYTHE.get()));
                })
                .pause(2500)
                .camera(new Vec3(0.5, 4.2, 6.2), new Vec3(0.5, 0.0, 0.2))
                .repereBloc("pas-mur", new BlockPos(1, 0, 0), 0.5, 0.4, 0.5)
                .prise("faux-avant")
                .serveur("Robin au sol devant le champ", lieu -> {
                    ServerPlayer j = lieu.joueur();
                    j.setGameMode(GameType.SURVIVAL);
                    j.getAbilities().flying = false;
                    j.onUpdateAbilities();
                    j.setNoGravity(false);
                    Vec3 ou = lieu.v(0.5, 0, 2.5);
                    j.teleportTo(lieu.monde(), ou.x, ou.y, ou.z, 180F, 45F);
                })
                .pause(1200)
                .client("vrai clic droit sur le blé", mc -> {
                    BlockPos vise = scenePos(mc);
                    mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND,
                            new BlockHitResult(Vec3.atCenterOf(vise), Direction.UP, vise, false));
                })
                .pause(1500)
                .camera(new Vec3(0.5, 4.2, 6.2), new Vec3(0.5, 0.0, 0.2))
                .pause(600)
                .prise("faux-apres");
    }

    /** Le plant de blé mûr devant le joueur de l'atelier. */
    private static BlockPos scenePos(Minecraft mc) {
        BlockPos devant = mc.player.blockPosition().relative(Direction.NORTH, 2);
        // Debout sur la terre labourée (15/16 de bloc), les pieds sont dans la case du sol.
        if (mc.level.getBlockState(devant).is(Blocks.FARMLAND)) {
            devant = devant.above();
        }
        Block b = mc.level.getBlockState(devant).getBlock();
        if (b != Blocks.WHEAT) {
            throw new IllegalStateException("pas de blé devant : " + b);
        }
        return devant;
    }

    private static void deposer(Lieu lieu, JoueurDeTest qui, Item item, int n) {
        ServerPlayer p = qui.joueur();
        GranaryBlock.open(p, lieu.p(0, 0, 0));
        GranaryMenu menu = (GranaryMenu) p.containerMenu;
        p.getInventory().items.set(0, new ItemStack(item, n));
        menu.clicked(GranaryMenu.PAGE_SLOTS + 27, 0, ClickType.QUICK_MOVE, p);
        p.closeContainer();
    }

    /** Un clic sur l'onglet {@code i} (0 stock, 1 registre, 2 droits, 3 achats). */
    private static void onglet(Minecraft mc, int i) {
        if (!(mc.screen instanceof GranaryScreen e)) {
            throw new IllegalStateException("écran du grenier absent : " + mc.screen);
        }
        e.mouseClicked(e.getGuiLeft() + i * 50 + 24, e.getGuiTop() - 6, 0);
    }

    private static boolean reponse(Minecraft mc) {
        return mc.screen instanceof GranaryScreen e && GranaryClientData.of(e.getMenu().pos()) != null;
    }

    private void grenier(Atelier atelier) {
        atelier.scene("grenier")
                .serveur("grenier garni par Maelle, offres de la ville, Robin agriculteur", lieu -> {
                    ile(lieu);
                    ScenesEconomie.quitterFigurants();
                    lieu.poser(0, 0, 0, FarmRegistry.GRANARY.get().defaultBlockState());
                    var server = lieu.serveur();
                    TreasuryAccount.get(server).add(Coin.COPPER, 2000);
                    GranaryTrade.setOffer(server, RecordAuthor.system(), Items.WHEAT, 2, 200, "réserves d'hiver");
                    GranaryTrade.setOffer(server, RecordAuthor.system(), Items.BREAD, 5, 64, "réserves d'hiver");
                    JoueurDeTest maelle = ScenesEconomie.figurant(lieu, MAELLE, new Vec3(-1.4, 0, 0.5), 270F, true);
                    metier(maelle.joueur(), RoleBook.DEFAULT_ROLE_ID);
                    deposer(lieu, maelle, Items.WHEAT, 48);
                    deposer(lieu, maelle, Items.BREAD, 12);
                    deposer(lieu, maelle, Items.CARROT, 30);
                    deposer(lieu, maelle, Items.POTATO, 64);
                    GranaryBlockEntity g = (GranaryBlockEntity) lieu.monde().getBlockEntity(lieu.p(0, 0, 0));
                    constat("grenier garni : " + g.totals());
                    ServerPlayer j = lieu.joueur();
                    metier(j, RoleBook.FARMER_ROLE_ID);
                    equiper(j, new ItemStack(Items.PAPER, 4), new ItemStack(Items.WHEAT, 16));
                })
                .pause(1500)
                .camera(new Vec3(1.8, 1.7, 2.6), new Vec3(0.5, 0.6, 0.5))
                .repereBloc("grenier", GRENIER, 0.5, 1.0, 0.5)
                .prise("grenier-hero")
                .echelle(2)
                .regarder(GRENIER, new Vec3(0.0, 0.7, 2.4))
                .ouvrirBloc(GRENIER, Direction.SOUTH, GranaryScreen.class)
                .pause(800)
                .prise("grenier-stock")
                .client("onglet registre", mc -> onglet(mc, 1))
                .attendre("registre reçu", () -> reponse(Minecraft.getInstance()))
                .pause(800)
                .prise("grenier-registre")
                .client("onglet droits", mc -> onglet(mc, 2))
                .pause(1000)
                .prise("grenier-droits")
                .client("onglet achats", mc -> onglet(mc, 3))
                .pause(1000)
                .prise("grenier-achats")
                .fermer();
    }

    // --- La serre bricolée (lot D) ------------------------------------------------------------------------------

    /**
     * Un abri de verre de 7 x 5 x 7 posé sur l'origine : sol de pierre, terre labourée et blé sous le toit, un couloir de
     * pierre, un bloc de lumière, le contrôleur dans le coin sud-ouest. La vitre du mur ouest (0, 2, 3) est celle qu'on casse.
     */
    private static GreenhouseControllerBlockEntity abri(Lieu lieu) {
        for (int x = 0; x <= 6; x++) {
            for (int y = 0; y <= 4; y++) {
                for (int z = 0; z <= 6; z++) {
                    boolean bord = x == 0 || x == 6 || z == 0 || z == 6 || y == 0 || y == 4;
                    lieu.poser(x, y, z, !bord ? Blocks.AIR.defaultBlockState()
                            : y == 0 ? Blocks.STONE.defaultBlockState() : Blocks.GLASS.defaultBlockState());
                }
            }
        }
        CropBlock ble = (CropBlock) Blocks.WHEAT;
        for (int x = 1; x <= 5; x++) {
            for (int z = 1; z <= 5; z++) {
                if (z == 2) {
                    continue;
                }
                lieu.poser(x, 0, z, Blocks.FARMLAND.defaultBlockState().setValue(FarmBlock.MOISTURE, 7));
                if (!(x == 1 && z == 1)) {
                    lieu.poser(x, 1, z, ble.getStateForAge(2 + (x + z) % 4));
                }
            }
        }
        lieu.poser(3, 3, 3, Blocks.LIGHT.defaultBlockState());
        lieu.poser(1, 1, 1, GreenhouseRegistry.CONTROLLER.get().defaultBlockState()
                .setValue(net.minecraft.world.level.block.HorizontalDirectionalBlock.FACING, Direction.SOUTH));
        return (GreenhouseControllerBlockEntity) lieu.monde().getBlockEntity(lieu.p(1, 1, 1));
    }

    private static void alimenter(GreenhouseControllerBlockEntity be) {
        for (int i = 0; i < 60; i++) {
            be.energy().receiveEnergy(GreenhouseControllerBlockEntity.MAX_RECEIVE, false);
        }
    }

    private void serre(Atelier atelier) {
        atelier.scene("serre")
                .serveur("serre de verre, alimentée, eau potable au réservoir", lieu -> {
                    ile(lieu);
                    ScenesEconomie.quitterFigurants();
                    coupe[0] = false;
                    GreenhouseControllerBlockEntity be = abri(lieu);
                    alimenter(be);
                    be.pipes().fill(new FluidStack(FoodRegistry.POTABLE_WATER.get(), 2400), IFluidHandler.FluidAction.EXECUTE);
                    // Le courant reste plein pendant toute la scène : un FE par tic ne vide rien en quelques secondes.
                    lieu.tenir(monde -> {
                        if (monde.getBlockEntity(lieu.p(1, 1, 1)) instanceof GreenhouseControllerBlockEntity c
                                && c.energy().getEnergyStored() < 1500 && !coupe[0]) {
                            alimenter(c);
                        }
                    });
                    be.scanNow();
                    ServerPlayer j = lieu.joueur();
                    metier(j, RoleBook.DEFAULT_ROLE_ID);
                    equiper(j);
                })
                .pause(2500)
                .camera(new Vec3(-4.5, 6.0, -5.5), new Vec3(3.0, 2.0, 3.0))
                .repereBloc("controleur", new BlockPos(1, 1, 1), 0.5, 0.9, 0.5)
                .repereBloc("vitre", new BlockPos(0, 3, 3), 0.5, 0.5, 0.5)
                .repereBloc("sol", new BlockPos(4, 0, 4), 0.5, 1.0, 0.5)
                .prise("serre-hero")
                .echelle(2)
                .regarder(new BlockPos(1, 1, 1), new Vec3(2.5, 1.4, 2.5))
                .ouvrirBloc(new BlockPos(1, 1, 1), Direction.SOUTH, GreenhouseScreen.class)
                .pause(1800)
                .prise("serre-ecran")
                .client("constat", mc -> constat("écran de la serre : "
                        + ((GreenhouseScreen) mc.screen).getMenu().status()))
                .fermer()
                .serveur("une vitre du mur ouest cassée", lieu -> {
                    lieu.poser(0, 2, 3, Blocks.AIR.defaultBlockState());
                })
                .pause(600)
                .camera(new Vec3(-4.5, 6.0, -5.5), new Vec3(3.0, 2.0, 3.0))
                .repereBloc("trou", new BlockPos(0, 2, 3), 0.5, 0.5, 0.5)
                .prise("serre-trou")
                .regarder(new BlockPos(1, 1, 1), new Vec3(2.5, 1.4, 2.5))
                .ouvrirBloc(new BlockPos(1, 1, 1), Direction.SOUTH, GreenhouseScreen.class)
                .pause(1800)
                .prise("serre-ouverte")
                .client("constat", mc -> constat("écran ouvert : " + ((GreenhouseScreen) mc.screen).getMenu().status()
                        + " près de " + ((GreenhouseScreen) mc.screen).getMenu().openingAt()))
                .fermer()
                .serveur("vitre remise, courant coupé", lieu -> {
                    lieu.poser(0, 2, 3, Blocks.GLASS.defaultBlockState());
                    coupe[0] = true;
                    ((GreenhouseControllerBlockEntity) lieu.monde().getBlockEntity(lieu.p(1, 1, 1)))
                            .drainEnergy(Integer.MAX_VALUE);
                })
                .pause(1500)
                .regarder(new BlockPos(1, 1, 1), new Vec3(2.5, 1.4, 2.5))
                .ouvrirBloc(new BlockPos(1, 1, 1), Direction.SOUTH, GreenhouseScreen.class)
                .pause(1800)
                .prise("serre-sans-courant")
                .fermer();
    }

    /** Le courant tenu plein par la scène de la serre jusqu'à la coupure voulue. */
    private static final boolean[] coupe = {false};
}
