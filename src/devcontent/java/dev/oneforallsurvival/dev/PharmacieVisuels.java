package dev.oneforallsurvival.dev;

import dev.oneforallsurvival.food.FoodRegistry;
import dev.oneforallsurvival.hospital.HospitalRegistry;
import dev.oneforallsurvival.hospital.client.PharmacyScreen;
import dev.oneforallsurvival.hospital.pharmacy.FamilyItem;
import dev.oneforallsurvival.hospital.pharmacy.PharmacyData;
import dev.oneforallsurvival.hospital.pharmacy.PharmacyRegistry;
import dev.oneforallsurvival.hospital.pharmacy.PharmacyStations;
import dev.oneforallsurvival.hospital.pharmacy.PillFlaskItem;
import dev.oneforallsurvival.hospital.power.CabinetBlockEntity;
import dev.oneforallsurvival.hospital.power.PoweredRooms;
import dev.oneforallsurvival.hospital.station.StationData;
import dev.oneforallsurvival.hospital.station.StationKind;
import dev.oneforallsurvival.role.RoleBook;
import dev.oneforallsurvival.role.RoleSavedData;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Predicate;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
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
 * Les écrans des quatre machines de la pharmacie (lot M6, {@code -PwithPack -PsoinShots -PsoinShotsPharmacie}) : ouverts
 * par un vrai clic droit du médecin sur les vraies machines d'Hospitals, dans chaque état (vide, prêt, en cours, fini,
 * refus, sans courant), aux deux tailles, puis les objets dans l'inventaire.
 */
final class PharmacieVisuels {

    private static final BlockPos[] ORIGINE = new BlockPos[1];
    private static final BlockPos COFFRET = new BlockPos(2, 0, 3);
    private static final BlockPos STATION = new BlockPos(0, 0, 3);
    private static volatile String detailLu = "";
    private static volatile String etatLu = "";

    private PharmacieVisuels() {}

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

    private static String bloc(StationKind kind) {
        return switch (kind) {
            case BALANCE -> "analytical_balance";
            case ISOLATOR -> "compounding_isolator";
            case CAPSULE_MACHINE -> "capsule_filling_machine";
            default -> "bottle_filling_machine";
        };
    }

    private static CabinetBlockEntity coffret(ServerPlayer joueur) {
        return joueur.serverLevel().getBlockEntity(ORIGINE[0].offset(COFFRET)) instanceof CabinetBlockEntity be ? be : null;
    }

    private static StationData donnees(ServerPlayer joueur) {
        return PoweredRooms.stationData(joueur.serverLevel(), ORIGINE[0].offset(STATION)).orElse(null);
    }

    private static boolean pret(Minecraft mc, String etatCoffret) {
        serveur(mc, (serveur, joueur) -> {
            CabinetBlockEntity be = coffret(joueur);
            if (be != null) {
                boolean dans = be.room().contains(ORIGINE[0].offset(STATION));
                etatLu = be.state().name() + (dans ? "+salle" : "");
                detailLu = be.state() + ", salle " + be.room().size() + ", réserve " + be.energy().getEnergyStored();
            }
        });
        return etatLu.equals(etatCoffret + "+salle");
    }

    private static Vec3 centre() {
        return Vec3.atCenterOf(ORIGINE[0].offset(STATION));
    }

    private static void viser(Minecraft mc, Vec3 cible) {
        Vec3 d = cible.subtract(mc.player.getEyePosition());
        mc.player.setYRot((float) (Math.toDegrees(Math.atan2(d.z, d.x)) - 90));
        mc.player.setXRot((float) -Math.toDegrees(Math.atan2(d.y, Math.sqrt(d.x * d.x + d.z * d.z))));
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

    /**
     * La position de la souris vue par le jeu, sans toucher au curseur du système : seuls les champs du gestionnaire
     * changent, pour qu'une infobulle se dessine à cet endroit (coordonnées de l'interface).
     */
    private static void survol(Minecraft mc, int x, int y) {
        try {
            for (String[] champ : new String[][] {{"xpos", String.valueOf(x * mc.getWindow().getScreenWidth()
                    / (double) mc.getWindow().getGuiScaledWidth())}, {"ypos", String.valueOf(
                    y * mc.getWindow().getScreenHeight() / (double) mc.getWindow().getGuiScaledHeight())}}) {
                var f = mc.mouseHandler.getClass().getDeclaredField(champ[0]);
                f.setAccessible(true);
                f.setDouble(mc.mouseHandler, Double.parseDouble(champ[1]));
            }
        } catch (ReflectiveOperationException e) {
            SoinShots.journal("survol impossible : " + e);
        }
    }

    private static void preparer(Minecraft mc, StationKind kind) {
        serveur(mc, (serveur, joueur) -> {
            ServerLevel monde = joueur.serverLevel();
            BlockPos p = ORIGINE[0].offset(STATION);
            BlockPos c = ORIGINE[0].offset(COFFRET);
            Block machine = ForgeRegistries.BLOCKS.getValue(new ResourceLocation("hospitals", bloc(kind)));
            monde.setBlock(p, Blocks.AIR.defaultBlockState(), 3);
            monde.setBlock(c, Blocks.AIR.defaultBlockState(), 3);
            monde.setBlock(c, HospitalRegistry.CABINET.get().defaultBlockState(), 3);
            monde.setBlock(p, (machine == null || machine == Blocks.AIR ? Blocks.STONE : machine).defaultBlockState(), 3);
            CabinetBlockEntity be = coffret(joueur);
            for (int i = 0; i < 40; i++) {
                be.energy().receiveEnergy(200, false);
            }
            be.requestScan();
        });
    }

    private static void garnir(ServerPlayer joueur, String scenario, StationKind kind) {
        StationData d = donnees(joueur);
        CabinetBlockEntity be = coffret(joueur);
        if (d == null || be == null) {
            return;
        }
        boolean enMarche = scenario.equals("encours") || scenario.equals("sans-courant");
        boolean entrees = scenario.equals("pret") || enMarche;
        Item preparation = PharmacyRegistry.PREPARATION.get();
        Item substance = PharmacyRegistry.SUBSTANCE.get();
        switch (kind) {
            case BALANCE -> {
                if (entrees) {
                    d.set(0, new ItemStack(Items.POPPY, 6));
                    d.set(1, new ItemStack(Items.BONE_MEAL, 3));
                    d.set(2, new ItemStack(FoodRegistry.SALT.get(), 12));
                } else if (scenario.equals("refus")) {
                    d.set(0, new ItemStack(Items.DIRT, 3));
                    d.set(1, new ItemStack(Items.SUGAR, 2));
                } else if (scenario.equals("fini")) {
                    d.set(3, FamilyItem.of(preparation, "antalgic", 2));
                    d.set(4, new ItemStack(Items.GLASS_BOTTLE, 2));
                }
            }
            case ISOLATOR -> {
                if (entrees || scenario.equals("refus")) {
                    d.set(0, FamilyItem.of(preparation, "antibiotic", 3));
                }
                if (scenario.equals("refus")) {
                    d.set(1, FamilyItem.of(substance, "corticoid", 1));
                } else if (scenario.equals("fini")) {
                    d.set(1, FamilyItem.of(substance, "antibiotic", 3));
                }
            }
            case CAPSULE_MACHINE -> {
                if (entrees || scenario.equals("refus")) {
                    d.set(0, FamilyItem.of(substance, "antalgic", 2));
                }
                d.setChoice(entrees || scenario.equals("fini") ? "hospitals:pill_1" : "");
                if (scenario.equals("fini")) {
                    d.set(1, new ItemStack(objet("pill_1"), 16));
                }
            }
            default -> {
                if (entrees || scenario.equals("refus")) {
                    d.set(0, new ItemStack(objet("pill_11"), scenario.equals("refus") ? 8 : 24));
                    d.set(1, new ItemStack(PharmacyRegistry.EMPTY_FLASK.get(), 2));
                }
                if (scenario.equals("fini")) {
                    d.set(2, PillFlaskItem.of(new ResourceLocation("hospitals:pill_11"), 16));
                }
            }
        }
        if (enMarche) {
            int duree = PharmacyStations.duration(kind, PharmacyData.table().amounts());
            d.setProgress(duree * 2 / 5, duree);
            d.setRunning(true);
        }
        be.stationChanged();
    }

    private static void scenario(String t, String scenario, StationKind kind, String legende) {
        String machine = bloc(kind);
        String nom = t + " " + machine + " " + scenario;
        pas(0.4, nom + " : préparer", mc -> {
            mc.setScreen(null);
            placer(mc);
            preparer(mc, kind);
        });
        quand(nom + " : coffret en marche avec la station", mc -> pret(mc, "RUNNING"), 15, mc -> {
            SoinShots.journal("salle : " + detailLu);
            serveur(mc, (serveur, joueur) -> garnir(joueur, scenario, kind));
        });
        pas(0.4, nom + " : clic droit", mc -> {
            placer(mc);
            clicDroit(mc);
        });
        quand(nom + " : l'écran s'ouvre", mc -> mc.screen instanceof PharmacyScreen, 6, mc -> { });
        if (scenario.equals("sans-courant")) {
            pas(0.3, nom + " : couper le courant", mc -> serveur(mc, (serveur, joueur) ->
                    coffret(joueur).drainEnergy(Integer.MAX_VALUE)));
            quand(nom + " : sans courant", mc -> pret(mc, "NO_POWER"), 12, mc -> { });
            quand(nom + " : le menu le sait", mc -> mc.screen instanceof PharmacyScreen e
                    && e.getMenu().status() == PharmacyStations.Status.PAUSED, 6, mc -> { });
        }
        if (scenario.equals("compositions")) {
            pas(0.2, nom + " : survoler l'aide", mc -> {
                if (mc.screen instanceof PharmacyScreen e) {
                    survol(mc, e.getGuiLeft() + 162, e.getGuiTop() + 10);
                }
            });
        }
        pas(0.8, nom + " : écran", mc -> {
            verifier(nom + " : écran de la machine", mc.screen instanceof PharmacyScreen, "écran " + mc.screen);
            if (mc.screen instanceof PharmacyScreen e) {
                SoinShots.journal(nom + " : état " + e.getMenu().status() + ", progression " + e.getMenu().progress()
                        + "/" + e.getMenu().total() + ", choix " + e.getMenu().choice());
            }
            SoinShots.capturer(mc, t + "-" + machine + "-" + scenario, legende);
        });
        pas(0.3, nom + " : fermer", mc -> {
            survol(mc, 0, 0);
            mc.setScreen(null);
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
            scenario(nom, "vide", StationKind.BALANCE, "balance vide");
            scenario(nom, "compositions", StationKind.BALANCE, "les compositions, au survol du « ? »");
            scenario(nom, "pret", StationKind.BALANCE, "ingrédients d'opioïdes posés");
            scenario(nom, "encours", StationKind.BALANCE, "pesée en cours");
            scenario(nom, "fini", StationKind.BALANCE, "préparation et bouteille en sortie");
            scenario(nom, "refus", StationKind.BALANCE, "mauvaise composition");
            scenario(nom, "sans-courant", StationKind.BALANCE, "pesée en pause");
            scenario(nom, "vide", StationKind.ISOLATOR, "isolateur vide");
            scenario(nom, "pret", StationKind.ISOLATOR, "préparation d'antibiotiques posée");
            scenario(nom, "encours", StationKind.ISOLATOR, "isolement en cours");
            scenario(nom, "fini", StationKind.ISOLATOR, "substance en sortie");
            scenario(nom, "refus", StationKind.ISOLATOR, "sortie occupée par une autre famille");
            scenario(nom, "sans-courant", StationKind.ISOLATOR, "isolement en pause");
            scenario(nom, "vide", StationKind.CAPSULE_MACHINE, "machine à gélules vide");
            scenario(nom, "refus", StationKind.CAPSULE_MACHINE, "substance posée, pilule à choisir");
            scenario(nom, "pret", StationKind.CAPSULE_MACHINE, "paracétamol choisi");
            scenario(nom, "encours", StationKind.CAPSULE_MACHINE, "gélules en cours");
            scenario(nom, "fini", StationKind.CAPSULE_MACHINE, "pilules en sortie");
            scenario(nom, "sans-courant", StationKind.CAPSULE_MACHINE, "gélules en pause");
            scenario(nom, "vide", StationKind.BOTTLE_MACHINE, "embouteilleuse vide");
            scenario(nom, "refus", StationKind.BOTTLE_MACHINE, "huit pilules : pas assez");
            scenario(nom, "pret", StationKind.BOTTLE_MACHINE, "pilules et flacon posés");
            scenario(nom, "encours", StationKind.BOTTLE_MACHINE, "remplissage en cours");
            scenario(nom, "fini", StationKind.BOTTLE_MACHINE, "flacon plein");
            scenario(nom, "sans-courant", StationKind.BOTTLE_MACHINE, "remplissage en pause");
            pas(0.5, nom + " objets : donner", mc -> serveur(mc, (serveur, joueur) -> {
                joueur.getAbilities().instabuild = false;
                joueur.onUpdateAbilities();
                joueur.getInventory().clearContent();
                String[] familles = {"antalgic", "opioid", "antibiotic", "corticoid", "other"};
                for (int i = 0; i < familles.length; i++) {
                    joueur.getInventory().setItem(9 + i,
                            FamilyItem.of(PharmacyRegistry.PREPARATION.get(), familles[i], 4));
                    joueur.getInventory().setItem(18 + i,
                            FamilyItem.of(PharmacyRegistry.SUBSTANCE.get(), familles[i], 4));
                }
                joueur.getInventory().setItem(27, new ItemStack(PharmacyRegistry.EMPTY_FLASK.get(), 4));
                joueur.getInventory().setItem(28,
                        PillFlaskItem.of(new ResourceLocation("hospitals:pill_1"), 16));
                joueur.getInventory().setItem(0,
                        PillFlaskItem.of(new ResourceLocation("hospitals:pill_1"), 16));
                joueur.inventoryMenu.broadcastChanges();
            }));
            pas(1.0, nom + " objets : inventaire", mc -> mc.setScreen(new InventoryScreen(mc.player)));
            pas(0.3, nom + " objets : survol du flacon", mc -> {
                if (mc.screen instanceof InventoryScreen e) {
                    // La case 28 de l'inventaire : troisième rangée, deuxième colonne.
                    survol(mc, e.getGuiLeft() + 8 + 18 + 8, e.getGuiTop() + 84 + 36 + 8);
                }
            });
            pas(0.8, nom + " objets : écran", mc -> SoinShots.capturer(mc, nom + "-objets",
                    "préparations, substances, flacons et infobulle"));
            pas(0.3, nom + " objets : fermer", mc -> {
                survol(mc, 0, 0);
                mc.setScreen(null);
                serveur(mc, (serveur, joueur) -> {
                    joueur.getInventory().clearContent();
                    joueur.getAbilities().instabuild = true;
                    joueur.onUpdateAbilities();
                });
            });
        }
        pas(0.3, "fin", mc -> mc.setScreen(null));
    }
}
