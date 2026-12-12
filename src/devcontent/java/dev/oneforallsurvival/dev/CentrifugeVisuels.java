package dev.oneforallsurvival.dev;

import dev.oneforallsurvival.hospital.HospitalRegistry;
import dev.oneforallsurvival.hospital.client.StationScreen;
import dev.oneforallsurvival.hospital.power.CabinetBlockEntity;
import dev.oneforallsurvival.hospital.power.PoweredRooms;
import dev.oneforallsurvival.hospital.station.StationData;
import dev.oneforallsurvival.hospital.station.StationMenu;
import dev.oneforallsurvival.machine.MachineState;
import dev.oneforallsurvival.role.RoleBook;
import dev.oneforallsurvival.role.RoleSavedData;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Predicate;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.registries.ForgeRegistries;

/**
 * L'écran de la centrifugeuse et du purificateur (lot M5, tâche 8, {@code -PwithPack -PsoinShots -PsoinShotsCentrifuge}) :
 * ouvert par un vrai clic droit du médecin sur la vraie centrifugeuse d'Hospitals, vide, chargé, en cours, fini, sans
 * courant, puis le purificateur en cours, aux deux tailles (1280 x 720 et interface 320 x 240).
 */
final class CentrifugeVisuels {

    private static final BlockPos[] ORIGINE = new BlockPos[1];
    private static final BlockPos COFFRET = new BlockPos(2, 0, 3);
    private static final BlockPos STATION = new BlockPos(0, 0, 3);
    private static volatile String etatLu = "";
    private static volatile String detailLu = "";

    private CentrifugeVisuels() {}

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

    private static Item objet(String nom) {
        Item item = ForgeRegistries.ITEMS.getValue(new ResourceLocation("hospitals", nom));
        return item == null || item == Items.AIR ? Items.STICK : item;
    }

    private static CabinetBlockEntity coffret(ServerPlayer joueur) {
        return joueur.serverLevel().getBlockEntity(ORIGINE[0].offset(COFFRET)) instanceof CabinetBlockEntity be ? be : null;
    }

    private static StationData donnees(ServerPlayer joueur) {
        return PoweredRooms.stationData(joueur.serverLevel(), ORIGINE[0].offset(STATION)).orElse(null);
    }

    /** Relit l'état du coffret et de la station sur le fil du serveur ; la valeur arrive une image plus tard. */
    private static boolean pret(Minecraft mc, String etatCoffret, boolean sallePleine) {
        serveur(mc, (serveur, joueur) -> {
            CabinetBlockEntity be = coffret(joueur);
            if (be != null) {
                boolean dans = be.room().contains(ORIGINE[0].offset(STATION));
                etatLu = be.state().name() + (dans ? "+salle" : "");
                StationData d = donnees(joueur);
                detailLu = be.state() + ", salle " + be.room().size() + ", réserve " + be.energy().getEnergyStored()
                        + (d == null ? ", pas d'état" : ", progression " + d.progress() + "/" + d.total()
                        + ", en marche " + d.running());
            }
        });
        return etatLu.equals(etatCoffret + (sallePleine ? "+salle" : ""));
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
        BlockPos p = ORIGINE[0].offset(STATION);
        return new Vec3(p.getX() + 0.5, p.getY() + 0.5, p.getZ() + 0.5);
    }

    private static void placer(Minecraft mc) {
        mc.player.moveTo(ORIGINE[0].getX() + 0.5, ORIGINE[0].getY(), ORIGINE[0].getZ() + 1.6, 0f, 0f);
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

    /** Pose le coffret et la station (au choix), garnit les cases selon le scénario, règle le courant. */
    private static void preparer(Minecraft mc, String station) {
        serveur(mc, (serveur, joueur) -> {
            ServerLevel monde = joueur.serverLevel();
            BlockPos p = ORIGINE[0].offset(STATION);
            BlockPos c = ORIGINE[0].offset(COFFRET);
            Block bloc = ForgeRegistries.BLOCKS.getValue(new ResourceLocation("hospitals", station));
            monde.setBlock(p, Blocks.AIR.defaultBlockState(), 3);
            monde.setBlock(c, Blocks.AIR.defaultBlockState(), 3);
            monde.setBlock(c, HospitalRegistry.CABINET.get().defaultBlockState(), 3);
            monde.setBlock(p, (bloc == null ? Blocks.STONE : bloc).defaultBlockState(), 3);
            CabinetBlockEntity be = coffret(joueur);
            for (int i = 0; i < 40; i++) {
                be.energy().receiveEnergy(200, false);
            }
            be.requestScan();
        });
    }

    private static void garnir(ServerPlayer joueur, String scenario, String station) {
        StationData d = donnees(joueur);
        CabinetBlockEntity be = coffret(joueur);
        if (d == null || be == null) {
            return;
        }
        boolean purificateur = station.equals("purifier");
        if (scenario.equals("vide")) {
            return;
        }
        if (scenario.equals("fini")) {
            d.set(2, new ItemStack(objet("bloodbagempty")));
            d.set(3, new ItemStack(objet("syringe_blood_o_positive"), 4));
        } else if (purificateur) {
            d.set(0, new ItemStack(objet("syringe_blood_mixed")));
            d.set(1, new ItemStack(objet("syringe_blood_mixed")));
        } else {
            d.set(0, new ItemStack(objet("bloodbagopositive")));
            d.set(1, new ItemStack(objet("empty_syringe"), 4));
        }
        if (scenario.equals("encours") || scenario.equals("sans-courant")) {
            int duree = purificateur ? 400 : station.startsWith("refridgerated") ? 420 : 600;
            d.setProgress(duree * 2 / 5, duree);
            d.setRunning(true);
        }
        be.stationChanged();
    }

    private static void scenario(String t, String scenario, String station, String legende) {
        pas(0.4, t + " " + scenario + " : préparer", mc -> {
            mc.setScreen(null);
            placer(mc);
            preparer(mc, station);
        });
        quand(t + " " + scenario + " : coffret en marche avec la station", mc -> pret(mc, "RUNNING", true), 15, mc -> {
            SoinShots.journal("salle : " + detailLu);
            serveur(mc, (serveur, joueur) -> garnir(joueur, scenario, station));
        });
        pas(0.4, t + " " + scenario + " : clic droit", mc -> {
            placer(mc);
            clicDroit(mc);
        });
        quand(t + " " + scenario + " : l'écran s'ouvre", mc -> mc.screen instanceof StationScreen, 6, mc -> { });
        if (scenario.equals("sans-courant")) {
            // Un client n'ouvre pas une station sans courant (le serveur refuse) : on coupe le courant écran ouvert.
            pas(0.3, t + " " + scenario + " : couper le courant", mc -> serveur(mc, (serveur, joueur) -> {
                CabinetBlockEntity be = coffret(joueur);
                be.drainEnergy(Integer.MAX_VALUE);
            }));
            quand(t + " " + scenario + " : sans courant", mc -> pret(mc, "NO_POWER", true), 12, mc -> { });
            quand(t + " " + scenario + " : le menu le sait", mc -> mc.screen instanceof StationScreen e && !e.getMenu().powered(), 6, mc -> { });
        }
        pas(0.8, t + " " + scenario + " : écran", mc -> {
            verifier(t + " " + scenario + " : écran de la station", mc.screen instanceof StationScreen, "écran " + mc.screen);
            if (mc.screen instanceof StationScreen e) {
                StationMenu menu = e.getMenu();
                SoinShots.journal(t + " " + scenario + " : menu prêt " + menu.ready() + ", en marche " + menu.running()
                        + ", courant " + menu.powered() + ", progression " + menu.progress() + "/" + menu.total());
            }
            SoinShots.capturer(mc, t + "-" + station + "-" + scenario, legende);
        });
        pas(0.3, t + " " + scenario + " : fermer", mc -> mc.setScreen(null));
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
            for (int x = -8; x <= 8; x++) {
                for (int y = 0; y < 4; y++) {
                    monde.setBlock(o.offset(x, y, 6), Blocks.WHITE_CONCRETE.defaultBlockState(), 3);
                }
            }
            joueur.getAbilities().instabuild = true;
            joueur.onUpdateAbilities();
            RoleSavedData.get(serveur).book().assign(joueur.getUUID(), RoleBook.DOCTOR_ROLE_ID);
        }));
        for (int[] t : new int[][] {{1280, 720}, {640, 480}}) {
            String nom = t[0] == 1280 ? "1280x720" : "320x240";
            pas(0.5, nom + " fenêtre", mc -> {
                mc.setScreen(null);
                taille(mc, t[0], t[1]);
            });
            scenario(nom, "vide", "centrifuge", "centrifugeuse vide");
            scenario(nom, "pret", "centrifuge", "poche pleine et 4 seringues vides : prêt à lancer");
            scenario(nom, "encours", "centrifuge", "traitement en cours, sous courant");
            scenario(nom, "fini", "centrifuge", "traitement fini : résultat dans les cases");
            scenario(nom, "sans-courant", "centrifuge", "traitement en pause, sans courant");
            scenario(nom, "encours", "purifier", "purificateur en cours");
            scenario(nom, "encours", "refridgerated_centrifuge", "centrifugeuse réfrigérée en cours");
        }
        pas(0.3, "fin", mc -> mc.setScreen(null));
    }
}
