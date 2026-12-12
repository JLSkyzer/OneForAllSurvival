package dev.oneforallsurvival.dev;

import dev.oneforallsurvival.hospital.HospitalRegistry;
import dev.oneforallsurvival.hospital.client.ClicheScreen;
import dev.oneforallsurvival.hospital.power.CabinetBlockEntity;
import dev.oneforallsurvival.hospital.xray.ClicheFrameEntity;
import dev.oneforallsurvival.hospital.xray.ClicheService;
import dev.oneforallsurvival.role.RoleBook;
import dev.oneforallsurvival.role.RoleSavedData;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import dev.oneforallsurvival.hospital.xray.ClicheData;
import dev.oneforallsurvival.hospital.xray.XrayRules.Kind;
import dev.oneforallsurvival.hospital.xray.XrayRules.Mark;
import java.util.List;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

/**
 * Le cliché de radiographie à l'écran (lot M5, tâche 4, {@code -PwithPack -PsoinShots -PsoinShotsCliche}) : l'objet en
 * main, son icône dans l'inventaire et son infobulle (nom, date, une ligne par fracture, la cachée en rouge), aux deux
 * tailles : 1280 x 720 et la plus petite interface (fenêtre 640 x 480, échelle 2 : 320 x 240).
 */
final class ClicheVisuels {

    private ClicheVisuels() {}

    private static void pas(double attente, String nom, Consumer<Minecraft> action) {
        SoinShots.ETAPES.add(new SoinShots.Etape(attente, nom, action));
    }

    private static void serveur(Minecraft mc, BiConsumer<MinecraftServer, ServerPlayer> action) {
        MinecraftServer serveur = mc.getSingleplayerServer();
        UUID moi = mc.player.getUUID();
        serveur.execute(() -> action.accept(serveur, serveur.getPlayerList().getPlayer(moi)));
    }

    static void composer() {
        pas(0.5, "langue", mc -> {
            mc.getLanguageManager().setSelected("fr_fr");
            mc.getLanguageManager().onResourceManagerReload(mc.getResourceManager());
        });
        deroule("1280x720", 1280, 720);
        deroule("320x240", 640, 480);
        negatoscope();
    }

    // --- le négatoscope (tâche 5) : vrai geste du médecin, image allumée, éteinte, de loin, en grand, reprise ---

    private static final BlockPos[] ORIGINE = new BlockPos[1];
    private static final BlockPos BOITE = new BlockPos(0, 1, 9);
    private static final BlockPos COFFRET = new BlockPos(3, 0, 6);

    private static void quand(String nom, Predicate<Minecraft> pret, double delai, Consumer<Minecraft> action) {
        SoinShots.ETAPES.add(new SoinShots.Etape(0.2, nom, action, pret, delai));
    }

    private static void verifier(String nom, boolean ok, String detail) {
        SoinShots.journal((ok ? "OK " : "ECHEC ") + nom + " : " + detail);
        if (!ok) {
            SoinShots.echec(nom, detail);
        }
    }

    private static volatile boolean coffretPret;

    /** Le coffret sert-il le négatoscope ? Relu sur le fil du serveur (hors de lui, le monde ne rend pas les blocs-entités) ; arrive une image plus tard. */
    private static boolean coffretEnMarche(Minecraft mc) {
        serveur(mc, (serveur, joueur) -> coffretPret = joueur.serverLevel().getBlockEntity(ORIGINE[0].offset(COFFRET))
                instanceof CabinetBlockEntity cab && cab.room().contains(ORIGINE[0].offset(BOITE))
                && cab.state() == dev.oneforallsurvival.machine.MachineState.RUNNING);
        return coffretPret;
    }

    private static Block negatoscopeBloc() {
        Block b = BuiltInRegistries.BLOCK.get(new ResourceLocation("hospitals", "xray_light_box_blank"));
        return b != Blocks.AIR ? b : Blocks.RAW_COPPER_BLOCK;
    }

    private static Vec3 centreBoite() {
        BlockPos p = ORIGINE[0].offset(BOITE);
        return new Vec3(p.getX() + 0.5, p.getY() + 0.5, p.getZ() + 0.5);
    }

    private static void viser(Minecraft mc, Vec3 cible) {
        Vec3 d = cible.subtract(mc.player.getEyePosition());
        float lacet = (float) Math.toDegrees(Math.atan2(-d.x, d.z));
        float tangage = (float) -Math.toDegrees(Math.atan2(d.y, Math.hypot(d.x, d.z)));
        mc.player.setYRot(lacet);
        mc.player.setYHeadRot(lacet);
        mc.player.setXRot(tangage);
    }

    private static void placer(Minecraft mc, double x, double z) {
        mc.player.moveTo(ORIGINE[0].getX() + x, ORIGINE[0].getY(), ORIGINE[0].getZ() + z, 0f, 0f);
        viser(mc, centreBoite());
    }

    /** Montre ou cache la main en vue à la première personne (champ privé du rendu). */
    private static void main(Minecraft mc, boolean visible) {
        try {
            var champ = mc.gameRenderer.getClass().getDeclaredField("renderHand");
            champ.setAccessible(true);
            champ.setBoolean(mc.gameRenderer, visible);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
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

    private static ClicheFrameEntity cadreClient(Minecraft mc) {
        if (mc.level == null || ORIGINE[0] == null) {
            return null;
        }
        BlockPos p = ORIGINE[0].offset(BOITE);
        return mc.level.getEntitiesOfClass(ClicheFrameEntity.class, new AABB(p).inflate(0.2)).stream().findFirst()
                .orElse(null);
    }

    private static void taille(Minecraft mc, int largeur, int hauteur) {
        mc.getWindow().setWindowed(largeur, hauteur);
        mc.options.guiScale().set(2);
        mc.resizeDisplay();
    }

    private static void vues(String t) {
        pas(0.3, t + " de près", mc -> {
            placer(mc, 0.5, 7.0);
            main(mc, false);
        });
        pas(1.0, t + " image de près", mc -> SoinShots.capturer(mc, t + "-n1-de-pres", "négatoscope allumé, de près"));
        pas(0.3, t + " de loin", mc -> placer(mc, 0.5, -1.5));
        pas(1.0, t + " image de loin", mc -> SoinShots.capturer(mc, t + "-n2-de-loin", "négatoscope allumé, à onze blocs"));
        pas(0.3, t + " de biais", mc -> {
            mc.player.moveTo(ORIGINE[0].getX() + 4.5, ORIGINE[0].getY(), ORIGINE[0].getZ() + 6.5, 0f, 0f);
            viser(mc, centreBoite());
        });
        pas(1.0, t + " image de biais", mc -> SoinShots.capturer(mc, t + "-n3-de-biais", "négatoscope allumé, de biais"));
    }

    private static void negatoscope() {
        pas(0.5, "néga fenêtre", mc -> {
            mc.setScreen(null);
            taille(mc, 1280, 720);
        });
        pas(1.0, "néga scène", mc -> serveur(mc, (serveur, joueur) -> {
            ServerLevel monde = joueur.serverLevel();
            BlockPos o = joueur.blockPosition();
            ORIGINE[0] = o;
            for (int x = -10; x <= 10; x++) {
                for (int z = -3; z <= 12; z++) {
                    monde.setBlock(o.offset(x, -1, z), Blocks.SMOOTH_STONE.defaultBlockState(), 3);
                    for (int y = 0; y < 5; y++) {
                        monde.setBlock(o.offset(x, y, z), Blocks.AIR.defaultBlockState(), 3);
                    }
                }
            }
            for (int x = -8; x <= 8; x++) {
                for (int y = 0; y < 4; y++) {
                    monde.setBlock(o.offset(x, y, 10), Blocks.WHITE_CONCRETE.defaultBlockState(), 3);
                }
            }
            ClicheService.bindLightBox();
            monde.setBlock(o.offset(BOITE), RadiographieGameTests.regardant(negatoscopeBloc(), Direction.NORTH), 3);
            monde.setBlock(o.offset(COFFRET), HospitalRegistry.CABINET.get().defaultBlockState(), 3);
            if (monde.getBlockEntity(o.offset(COFFRET)) instanceof CabinetBlockEntity c) {
                for (int i = 0; i < 40; i++) {
                    c.energy().receiveEnergy(200, false);
                }
            }
            RoleSavedData.get(serveur).book().assign(joueur.getUUID(), RoleBook.DOCTOR_ROLE_ID);
            ItemStack cliche = new ItemStack(HospitalRegistry.CLICHE.get());
            new ClicheData("Robin", monde.getDayTime(), System.currentTimeMillis(), List.of(
                    new Mark("left_arm", Kind.FRACTURE, true),
                    new Mark("right_leg", Kind.OPEN_FRACTURE, false),
                    new Mark("head", Kind.FRACTURE, false))).writeTo(cliche);
            joueur.getInventory().setItem(0, cliche);
            joueur.getInventory().selected = 0;
            joueur.inventoryMenu.broadcastChanges();
        }));
        quand("néga coffret en marche", ClicheVisuels::coffretEnMarche, 14, mc -> placer(mc, 0.5, 7.3));
        pas(0.8, "néga viser", mc -> viser(mc, centreBoite()));
        pas(0.5, "néga clic droit cliché en main (le médecin pose)", mc -> {
            main(mc, false);
            clicDroit(mc);
        });
        quand("néga le cadre arrive au client", mc -> cadreClient(mc) != null, 6, mc -> {
            ClicheFrameEntity f = cadreClient(mc);
            verifier("F4 client : le cadre est suivi", f != null && f.data().isPresent() && f.isPowered(),
                    "direction " + f.getDirection() + " alimenté " + f.isPowered() + " marques "
                            + f.data().map(d -> d.marks().size()).orElse(-1));
            verifier("cliché quitté la main", mc.player.getInventory().getItem(0).isEmpty(),
                    "main : " + mc.player.getInventory().getItem(0));
        });
        vues("1280x720");
        // Éteint : le coffret disparaît, le cadre s'éteint.
        pas(0.3, "néga éteindre", mc -> {
            placer(mc, 0.5, 7.0);
            serveur(mc, (serveur, joueur) -> joueur.serverLevel().setBlock(ORIGINE[0].offset(COFFRET), Blocks.AIR.defaultBlockState(), 3));
        });
        quand("néga le cadre s'éteint chez le client", mc -> {
            ClicheFrameEntity f = cadreClient(mc);
            return f != null && !f.isPowered();
        }, 6, mc -> verifier("éteint chez le client", true, "isPowered faux"));
        pas(1.0, "néga image éteint", mc -> SoinShots.capturer(mc, "1280x720-n4-eteint", "négatoscope sans courant : plaque sombre"));
        pas(0.3, "néga éteint de loin", mc -> placer(mc, 0.5, -1.5));
        pas(1.0, "néga image éteint loin", mc -> SoinShots.capturer(mc, "1280x720-n5-eteint-loin", "éteint, de loin"));
        // Rallumé.
        pas(0.3, "néga rallumer", mc -> serveur(mc, (serveur, joueur) -> {
            ServerLevel monde = joueur.serverLevel();
            monde.setBlock(ORIGINE[0].offset(COFFRET), HospitalRegistry.CABINET.get().defaultBlockState(), 3);
            if (monde.getBlockEntity(ORIGINE[0].offset(COFFRET)) instanceof CabinetBlockEntity c) {
                for (int i = 0; i < 40; i++) {
                    c.energy().receiveEnergy(200, false);
                }
            }
        }));
        quand("néga le cadre se rallume chez le client", mc -> {
            ClicheFrameEntity f = cadreClient(mc);
            return f != null && f.isPowered();
        }, 10, mc -> verifier("rallumé chez le client", true, "isPowered vrai"));
        // Interface 320 x 240.
        pas(0.5, "néga petite fenêtre", mc -> taille(mc, 640, 480));
        vues("320x240");
        pas(0.3, "néga petite de près", mc -> placer(mc, 0.5, 7.0));
        pas(1.0, "néga petite image", mc -> SoinShots.capturer(mc, "320x240-n6-de-pres", "interface 320 x 240, de près"));
        // La reprise, main vide.
        pas(0.3, "néga reprise : viser", mc -> {
            placer(mc, 0.5, 7.3);
            main(mc, false);
        });
        pas(0.6, "néga reprise : clic droit main vide", ClicheVisuels::clicDroit);
        quand("néga le cadre est parti", mc -> cadreClient(mc) == null, 6, mc -> verifier("reprise par le médecin",
                mc.player.getInventory().getItem(0).is(HospitalRegistry.CLICHE.get()),
                "cliché en main : " + mc.player.getInventory().getItem(0)));
        // La lecture en grand : clic droit dans le vide, cliché en main.
        for (int[] t : new int[][] {{1280, 720}, {640, 480}}) {
            String nom = t[0] == 1280 ? "1280x720" : "320x240";
            pas(0.4, nom + " grand : fenêtre", mc -> {
                taille(mc, t[0], t[1]);
                mc.player.setXRot(-60f);
            });
            pas(0.6, nom + " grand : clic droit dans le vide", ClicheVisuels::clicDroit);
            quand(nom + " grand : l'écran s'ouvre", mc -> mc.screen instanceof ClicheScreen, 4, mc -> { });
            pas(0.8, nom + " grand : image", mc -> {
                verifier(nom + " écran de lecture", mc.screen instanceof ClicheScreen, "écran " + mc.screen);
                SoinShots.capturer(mc, nom + "-n7-grand", "cliché en grand, lecture seule");
                mc.setScreen(null);
            });
        }
    }

    private static void deroule(String t, int largeur, int hauteur) {
        pas(0.5, t + " préparer", mc -> {
            mc.getWindow().setWindowed(largeur, hauteur);
            mc.options.guiScale().set(2); // en mémoire seulement
            mc.resizeDisplay();
            serveur(mc, (serveur, joueur) -> {
                ItemStack cliche = new ItemStack(HospitalRegistry.CLICHE.get());
                new ClicheData("Robin", serveur.overworld().getDayTime(), System.currentTimeMillis(), List.of(
                        new Mark("left_arm", Kind.FRACTURE, true),
                        new Mark("right_leg", Kind.OPEN_FRACTURE, false),
                        new Mark("left_foot", Kind.FRACTURE, false))).writeTo(cliche);
                joueur.getInventory().setItem(1, cliche);
                joueur.inventoryMenu.broadcastChanges();
            });
        });
        pas(0.8, t + " tenir le cliché", mc -> {
            if (!mc.player.getInventory().getItem(1).is(HospitalRegistry.CLICHE.get())) {
                SoinShots.echec(t + " cliché", "le cliché n'est pas arrivé");
            }
            mc.player.getInventory().selected = 1;
            mc.player.setXRot(60f);
        });
        pas(0.8, t + " image en main", mc -> SoinShots.capturer(mc, t + "-a-main", "le cliché en main"));
        pas(0.3, t + " inventaire", mc -> mc.setScreen(new InventoryScreen(mc.player)));
        pas(0.5, t + " survoler le cliché", mc -> {
            if (mc.screen instanceof InventoryScreen e) {
                var s = e.getMenu().slots.get(37);
                SoinShots.souris(mc, e.getGuiLeft() + s.x + 8, e.getGuiTop() + s.y + 8);
            } else {
                SoinShots.echec(t + " inventaire", "l'inventaire ne s'est pas ouvert");
            }
        });
        pas(0.5, t + " image infobulle", mc -> {
            SoinShots.capturer(mc, t + "-b-infobulle", "infobulle du cliché : nom, date, trois fractures");
            mc.setScreen(null);
            mc.player.getInventory().selected = 0;
        });
    }
}
