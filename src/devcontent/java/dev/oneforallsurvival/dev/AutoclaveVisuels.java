package dev.oneforallsurvival.dev;

import dev.oneforallsurvival.food.FoodRegistry;
import dev.oneforallsurvival.hospital.HospitalRegistry;
import dev.oneforallsurvival.hospital.client.AutoclaveScreen;
import dev.oneforallsurvival.hospital.sterile.AutoclaveBlockEntity;
import dev.oneforallsurvival.hospital.sterile.AutoclaveMenu;
import dev.oneforallsurvival.hospital.sterile.Sterility;
import dev.oneforallsurvival.machine.ElectricMachineBlock;
import dev.oneforallsurvival.machine.FaultType;
import dev.oneforallsurvival.machine.MachineState;
import java.util.List;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Predicate;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.fluids.FluidStack;

/**
 * L'autoclave à l'écran (lot M5, tâche 7, {@code -PwithPack -PsoinShots -PsoinShotsAutoclave}) : le bloc dans ses quatre
 * états (arrêt, sans courant, en marche, en panne) et son écran ouvert par un vrai clic droit, aux deux tailles (1280 x 720
 * et interface 320 x 240), avec instruments sales et stériles, bouteilles, jauge d'eau ; l'infobulle d'un instrument sale.
 */
final class AutoclaveVisuels {

    private static final BlockPos[] ORIGINE = new BlockPos[1];
    private static final BlockPos AUTOCLAVE = new BlockPos(0, 0, 3);
    private static volatile String etatLu = "";
    private static volatile String detailLu = "";

    private AutoclaveVisuels() {}

    private static void pas(double attente, String nom, Consumer<Minecraft> action) {
        SoinShots.ETAPES.add(new SoinShots.Etape(attente, nom, action));
    }

    private static void quand(String nom, Predicate<Minecraft> pret, double delai, Consumer<Minecraft> action) {
        SoinShots.ETAPES.add(new SoinShots.Etape(0.2, nom, action, pret, delai));
    }

    private static void verifier(String nom, boolean ok, String detail) {
        SoinShots.journal((ok ? "OK " : "ECHEC ") + nom + " : " + detail);
        if (!ok) {
            SoinShots.echec(nom, detail);
        }
    }

    private static void serveur(Minecraft mc, BiConsumer<MinecraftServer, ServerPlayer> action) {
        MinecraftServer serveur = mc.getSingleplayerServer();
        UUID moi = mc.player.getUUID();
        serveur.execute(() -> action.accept(serveur, serveur.getPlayerList().getPlayer(moi)));
    }

    private static AutoclaveBlockEntity machine(ServerPlayer joueur) {
        return joueur.serverLevel().getBlockEntity(ORIGINE[0].offset(AUTOCLAVE)) instanceof AutoclaveBlockEntity be ? be : null;
    }

    /** Relit l'état sur le fil du serveur (hors de lui, le monde ne rend pas les blocs-entités) ; la valeur arrive une image plus tard. */
    private static boolean etat(Minecraft mc, String attendu) {
        serveur(mc, (serveur, joueur) -> {
            AutoclaveBlockEntity be = machine(joueur);
            if (be != null) {
                etatLu = be.state().name();
                detailLu = be.state() + ", progression " + be.progress() + ", eau " + be.waterTank().getFluidAmount()
                        + ", sales " + be.dirtyCount() + ", réserve " + be.energy().getEnergyStored();
            }
        });
        return etatLu.equals(attendu);
    }

    private static void viser(Minecraft mc, Vec3 cible) {
        Vec3 d = cible.subtract(mc.player.getEyePosition());
        float lacet = (float) Math.toDegrees(Math.atan2(-d.x, d.z));
        float tangage = (float) -Math.toDegrees(Math.atan2(d.y, Math.hypot(d.x, d.z)));
        mc.player.setYRot(lacet);
        mc.player.setYHeadRot(lacet);
        mc.player.setXRot(tangage);
    }

    private static Vec3 centre() {
        BlockPos p = ORIGINE[0].offset(AUTOCLAVE);
        return new Vec3(p.getX() + 0.5, p.getY() + 0.5, p.getZ() + 0.5);
    }

    private static void placer(Minecraft mc, double x, double z) {
        mc.player.moveTo(ORIGINE[0].getX() + x, ORIGINE[0].getY(), ORIGINE[0].getZ() + z, 0f, 0f);
        viser(mc, centre());
    }

    private static void clicDroit(Minecraft mc) {
        try {
            var m = Minecraft.class.getDeclaredMethod("startUseItem");
            m.setAccessible(true);
            m.invoke(mc);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private static void taille(Minecraft mc, int largeur, int hauteur) {
        mc.getWindow().setWindowed(largeur, hauteur);
        mc.options.guiScale().set(2); // en mémoire seulement
        mc.resizeDisplay();
    }

    /** Remet l'autoclave à neuf avec ce qu'il faut pour l'état voulu, et garnit ses cases comme une salle de soins. */
    private static void preparer(Minecraft mc, String scenario) {
        serveur(mc, (serveur, joueur) -> {
            ServerLevel monde = joueur.serverLevel();
            BlockPos p = ORIGINE[0].offset(AUTOCLAVE);
            monde.setBlock(p, Blocks.AIR.defaultBlockState(), 3);
            monde.setBlock(p, HospitalRegistry.AUTOCLAVE.get().defaultBlockState(), 3);
            AutoclaveBlockEntity be = machine(joueur);
            List<ItemStack> neufs = SterilisationGameTests.instruments();
            if (!scenario.equals("arret")) {
                for (int i = 0; i < Math.min(3, neufs.size()); i++) {
                    ItemStack sale = neufs.get(i).copy();
                    Sterility.markDirty(sale);
                    be.inventory().setStackInSlot(i, sale);
                }
                be.inventory().setStackInSlot(3, neufs.get(0).copy());
                // Sans eau : pas de bouteille pleine, elle remplirait la cuve aussitôt.
                if (!scenario.equals("sans-eau")) {
                    be.inventory().setStackInSlot(AutoclaveBlockEntity.SLOT_BOTTLE_IN, new ItemStack(FoodRegistry.POTABLE_WATER_BOTTLE.get(), 2));
                }
                be.inventory().setStackInSlot(AutoclaveBlockEntity.SLOT_BOTTLE_OUT, new ItemStack(Items.GLASS_BOTTLE, 3));
            } else {
                be.inventory().setStackInSlot(0, neufs.get(0).copy());
            }
            if (!scenario.equals("arret") && !scenario.equals("sans-eau")) {
                be.waterTank().setFluid(new FluidStack(FoodRegistry.POTABLE_WATER.get(), 1250));
            }
            if (scenario.equals("marche") || scenario.equals("panne")) {
                for (int i = 0; i < 20; i++) {
                    be.energy().receiveEnergy(200, false);
                }
            }
            if (scenario.equals("panne")) {
                be.breakDown(FaultType.FUSE);
            }
        });
    }

    private static void scenario(String t, String scenario, String etatAttendu, String legende) {
        pas(0.4, t + " " + scenario + " : préparer", mc -> {
            mc.setScreen(null);
            placer(mc, 0.5, 1.6);
            preparer(mc, scenario);
        });
        quand(t + " " + scenario + " : état " + etatAttendu, mc -> etat(mc, etatAttendu), 12, mc -> {
            SoinShots.journal(t + " " + scenario + " : " + detailLu);
            viser(mc, centre());
        });
        pas(1.0, t + " " + scenario + " : bloc de près", mc -> {
            verifier(t + " " + scenario + " : le client voit l'état " + etatAttendu,
                    mc.level.getBlockState(ORIGINE[0].offset(AUTOCLAVE)).getValue(ElectricMachineBlock.STATE)
                            == MachineState.valueOf(etatAttendu),
                    "état de bloc vu " + mc.level.getBlockState(ORIGINE[0].offset(AUTOCLAVE)).getValue(ElectricMachineBlock.STATE));
            SoinShots.capturer(mc, t + "-" + scenario + "-1-bloc", legende + " : le bloc de près");
        });
        pas(0.3, t + " " + scenario + " : de loin", mc -> placer(mc, 2.5, -1.5));
        pas(1.0, t + " " + scenario + " : bloc de loin", mc -> SoinShots.capturer(mc, t + "-" + scenario + "-2-loin", legende + " : le bloc de loin"));
        pas(0.3, t + " " + scenario + " : revenir", mc -> placer(mc, 0.5, 1.6));
        pas(0.6, t + " " + scenario + " : clic droit", AutoclaveVisuels::clicDroit);
        quand(t + " " + scenario + " : l'écran s'ouvre", mc -> mc.screen instanceof AutoclaveScreen, 5, mc -> { });
        pas(0.8, t + " " + scenario + " : écran", mc -> {
            verifier(t + " " + scenario + " : écran de l'autoclave", mc.screen instanceof AutoclaveScreen, "écran " + mc.screen);
            if (mc.screen instanceof AutoclaveScreen e && !scenario.equals("arret")) {
                AutoclaveMenu menu = e.getMenu();
                verifier(t + " " + scenario + " : nombres du menu", menu.dirtyCount() == 3 || menu.dirtyCount() == Math.min(3,
                                SterilisationGameTests.instruments().size()),
                        "sales " + menu.dirtyCount() + ", eau " + menu.waterAmount() + ", progression " + menu.progress());
            }
            SoinShots.capturer(mc, t + "-" + scenario + "-3-ecran", legende + " : l'écran");
        });
    }

    static void composer() {
        pas(0.5, "langue", mc -> {
            taille(mc, 1280, 720);
            mc.getLanguageManager().setSelected("fr_fr");
            mc.getLanguageManager().onResourceManagerReload(mc.getResourceManager());
        });
        pas(1.0, "scène", mc -> serveur(mc, (serveur, joueur) -> {
            ServerLevel monde = joueur.serverLevel();
            BlockPos o = joueur.blockPosition();
            ORIGINE[0] = o;
            for (int x = -8; x <= 8; x++) {
                for (int z = -4; z <= 8; z++) {
                    monde.setBlock(o.offset(x, -1, z), Blocks.SMOOTH_STONE.defaultBlockState(), 3);
                    for (int y = 0; y < 5; y++) {
                        monde.setBlock(o.offset(x, y, z), Blocks.AIR.defaultBlockState(), 3);
                    }
                }
            }
            // Un mur blanc derrière, comme une salle de soins.
            for (int x = -8; x <= 8; x++) {
                for (int y = 0; y < 4; y++) {
                    monde.setBlock(o.offset(x, y, 6), Blocks.WHITE_CONCRETE.defaultBlockState(), 3);
                }
            }
            joueur.getAbilities().instabuild = true;
            joueur.onUpdateAbilities();
        }));
        for (int[] t : new int[][] {{1280, 720}, {640, 480}}) {
            String nom = t[0] == 1280 ? "1280x720" : "320x240";
            pas(0.5, nom + " fenêtre", mc -> {
                mc.setScreen(null);
                taille(mc, t[0], t[1]);
            });
            scenario(nom, "arret", "STOPPED", "autoclave à l'arrêt, sans instrument sale");
            scenario(nom, "sans-eau", "STOPPED", "instruments sales mais cuve vide : manque d'eau");
            scenario(nom, "sans-courant", "NO_POWER", "instruments sales, eau, mais pas de courant");
            scenario(nom, "marche", "RUNNING", "en marche : stérilise");
            scenario(nom, "panne", "FAULT", "en panne");
        }
        // L'infobulle d'un instrument sale (grande fenêtre), écran en marche.
        pas(0.4, "infobulle : fenêtre", mc -> {
            mc.setScreen(null);
            taille(mc, 1280, 720);
            placer(mc, 0.5, 1.6);
            preparer(mc, "marche");
        });
        quand("infobulle : en marche", mc -> etat(mc, "RUNNING"), 12, mc -> viser(mc, centre()));
        pas(0.6, "infobulle : clic droit", AutoclaveVisuels::clicDroit);
        quand("infobulle : écran ouvert", mc -> mc.screen instanceof AutoclaveScreen, 5, mc -> { });
        pas(0.5, "infobulle : survoler un instrument sale", mc -> {
            if (mc.screen instanceof AutoclaveScreen e) {
                var s = e.getMenu().slots.get(0);
                SoinShots.souris(mc, e.getGuiLeft() + s.x + 8, e.getGuiTop() + s.y + 8);
            } else {
                SoinShots.echec("infobulle", "l'écran ne s'est pas ouvert");
            }
        });
        pas(0.6, "infobulle : image", mc -> {
            SoinShots.capturer(mc, "1280x720-infobulle-sale", "infobulle d'un instrument sale, autoclave en marche");
            mc.setScreen(null);
        });
        pas(0.3, "fin", mc -> mc.setScreen(null));
    }
}
