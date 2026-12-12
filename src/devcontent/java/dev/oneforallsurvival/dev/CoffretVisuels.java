package dev.oneforallsurvival.dev;

import dev.oneforallsurvival.hospital.HospitalRegistry;
import dev.oneforallsurvival.hospital.client.CabinetRenderer;
import dev.oneforallsurvival.hospital.power.CabinetBlockEntity;
import dev.oneforallsurvival.machine.FaultType;
import java.util.Locale;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Predicate;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/**
 * Le coffret électrique médical à l'écran (lot M5, tâche 1, {@code -PwithPack -PsoinShots -PsoinShotsCoffret}) : le bloc
 * dans ses quatre états, les voyants posés sur les blocs de la salle jusqu'à huit blocs, le message d'état dans la plus
 * petite interface, et le coût mesuré du rendu des voyants (fait fondateur F6).
 */
final class CoffretVisuels {

    private static final BlockPos[] ORIGINE = new BlockPos[1];
    private static final BlockPos CABINET = new BlockPos(0, 0, 3);
    private static long[] avant = new long[3];

    private CoffretVisuels() {}

    private static void pas(double attente, String nom, Consumer<Minecraft> action) {
        SoinShots.ETAPES.add(new SoinShots.Etape(attente, nom, action));
    }

    private static void quand(String nom, Predicate<Minecraft> pret, double delai, Consumer<Minecraft> action) {
        SoinShots.ETAPES.add(new SoinShots.Etape(0.2, nom, action, pret, delai));
    }

    private static void serveur(Minecraft mc, BiConsumer<MinecraftServer, ServerPlayer> action) {
        MinecraftServer serveur = mc.getSingleplayerServer();
        UUID moi = mc.player.getUUID();
        serveur.execute(() -> action.accept(serveur, serveur.getPlayerList().getPlayer(moi)));
    }

    private static Block salle() {
        Block b = BuiltInRegistries.BLOCK.get(new ResourceLocation("hospitals", "x_ray_machine"));
        return b != Blocks.AIR ? b : Blocks.GOLD_BLOCK;
    }

    private static volatile String etatLu = "";
    private static volatile String detailLu = "";

    /** Relit l'état sur le fil du serveur (hors de lui, le monde ne rend pas les blocs-entités) ; la valeur arrive une image plus tard. */
    private static void relire(Minecraft mc) {
        serveur(mc, (serveur, joueur) -> {
            if (joueur.serverLevel().getBlockEntity(ORIGINE[0].offset(CABINET)) instanceof CabinetBlockEntity c) {
                etatLu = c.state().name();
                detailLu = c.state() + ", salle " + c.room().size() + ", réserve " + c.energy().getEnergyStored();
            }
        });
    }

    private static void viser(Minecraft mc, Vec3 cible) {
        Vec3 d = cible.subtract(mc.player.getEyePosition());
        float lacet = (float) Math.toDegrees(Math.atan2(-d.x, d.z));
        float tangage = (float) -Math.toDegrees(Math.atan2(d.y, Math.hypot(d.x, d.z)));
        mc.player.setYRot(lacet);
        mc.player.setYHeadRot(lacet);
        mc.player.setXRot(tangage);
    }

    private static Vec3 centre(BlockPos relatif) {
        BlockPos p = ORIGINE[0].offset(relatif);
        return new Vec3(p.getX() + 0.5, p.getY() + 0.5, p.getZ() + 0.5);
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

    private static void etat(String attendu, String nom, String quoi) {
        quand("attendre " + nom, mc -> {
            relire(mc);
            return etatLu.equals(attendu);
        }, 10, mc -> {
            SoinShots.journal(nom + " : " + detailLu);
            viser(mc, centre(CABINET));
        });
        pas(1.2, nom + " capture", mc -> SoinShots.capturer(mc, nom, quoi));
    }

    static void composer() {
        pas(0.5, "langue", mc -> {
            mc.getWindow().setWindowed(1280, 720);
            mc.options.guiScale().set(2);
            mc.resizeDisplay();
            mc.getLanguageManager().setSelected("fr_fr");
            mc.getLanguageManager().onResourceManagerReload(mc.getResourceManager());
        });
        pas(1.0, "scène", mc -> serveur(mc, (serveur, joueur) -> {
            ServerLevel monde = joueur.serverLevel();
            BlockPos o = joueur.blockPosition();
            ORIGINE[0] = o;
            for (int x = -10; x <= 10; x++) {
                for (int z = -6; z <= 10; z++) {
                    monde.setBlock(o.offset(x, -1, z), Blocks.SMOOTH_STONE.defaultBlockState(), 3);
                    for (int y = 0; y < 4; y++) {
                        monde.setBlock(o.offset(x, y, z), Blocks.AIR.defaultBlockState(), 3);
                    }
                }
            }
            joueur.teleportTo(monde, o.getX() + 0.5, o.getY(), o.getZ() + 0.5, 0f, 10f);
            monde.setBlock(o.offset(CABINET), HospitalRegistry.CABINET.get().defaultBlockState(), 3);
        }));
        // 1. À l'arrêt : un coffret sans salle.
        etat("STOPPED", "01-arret", "coffret sans salle : à l'arrêt, aucun voyant");
        // 2. Sans courant : la salle existe, la réserve est vide.
        pas(0.5, "poser la salle", mc -> serveur(mc, (serveur, joueur) -> {
            ServerLevel monde = joueur.serverLevel();
            BlockPos o = ORIGINE[0];
            for (BlockPos p : new BlockPos[] {new BlockPos(-3, 0, 3), new BlockPos(3, 0, 3), new BlockPos(0, 0, 5),
                    new BlockPos(0, 2, 3), new BlockPos(8, 0, 3), new BlockPos(-8, 0, 3), new BlockPos(0, 0, 11)}) {
                monde.setBlock(o.offset(p), salle().defaultBlockState(), 3);
            }
        }));
        etat("NO_POWER", "02-sans-courant", "salle de sept blocs, réserve vide : voyants rouges");
        // 3. En marche : la réserve se remplit.
        pas(0.5, "recharger", mc -> serveur(mc, (serveur, joueur) -> {
            CabinetBlockEntity c = (CabinetBlockEntity) joueur.serverLevel().getBlockEntity(ORIGINE[0].offset(CABINET));
            for (int i = 0; i < 40; i++) {
                c.energy().receiveEnergy(200, false);
            }
        }));
        etat("RUNNING", "03-en-marche", "coffret en marche : voyants verts sur les blocs de la salle");
        // La salle entière, vue de loin : les voyants aux extrémités (8 blocs).
        pas(0.5, "vue large", mc -> {
            mc.player.moveTo(ORIGINE[0].getX() + 0.5, ORIGINE[0].getY(), ORIGINE[0].getZ() - 4.0, 0f, 0f);
            viser(mc, centre(new BlockPos(0, 1, 3)));
        });
        pas(1.2, "vue large capture", mc -> SoinShots.capturer(mc, "04-salle-large", "la salle vue de loin"));
        pas(0.5, "vue du bloc à 8", mc -> {
            mc.player.moveTo(ORIGINE[0].getX() + 6.5, ORIGINE[0].getY(), ORIGINE[0].getZ() + 1.5, 0f, 0f);
            viser(mc, centre(new BlockPos(8, 0, 3)));
        });
        pas(1.2, "bloc à 8 capture", mc -> SoinShots.capturer(mc, "05-bloc-a-8", "bloc de salle à huit blocs, voyant vert"));
        // F6 : le coût du rendu des voyants sur une seconde de jeu.
        pas(0.3, "mesure début", mc -> {
            CabinetRenderer.resetStats();
            avant = CabinetRenderer.stats();
        });
        pas(5.0, "mesure fin", mc -> {
            long[] s = CabinetRenderer.stats();
            double ms = s[0] / 1e6;
            double parAppel = s[1] > 0 ? s[0] / 1e3 / s[1] : 0;
            SoinShots.journal(String.format(Locale.ROOT,
                    "F6 : %d rendus du coffret en 5 s, %d voyants dessinés, %.2f ms au total, %.1f us par rendu (image %d)",
                    s[1], s[2], ms, parAppel, (long) mc.getFps()));
            if (s[1] == 0 || s[2] == 0) {
                SoinShots.echec("F6", "aucun rendu du coffret mesuré");
            }
        });
        // 4. En panne : le coffret et ses voyants rouges clignotants.
        pas(0.3, "panne", mc -> serveur(mc, (serveur, joueur) -> {
            CabinetBlockEntity c = (CabinetBlockEntity) joueur.serverLevel().getBlockEntity(ORIGINE[0].offset(CABINET));
            c.breakDown(FaultType.FUSE);
            joueur.teleportTo(joueur.serverLevel(), ORIGINE[0].getX() + 0.5, ORIGINE[0].getY(), ORIGINE[0].getZ() + 0.5, 0f, 10f);
        }));
        etat("FAULT", "06-en-panne", "coffret en panne : voyants rouges clignotants");
        pas(0.45, "panne clignotement", mc -> SoinShots.capturer(mc, "06b-en-panne-bis", "coffret en panne, autre instant"));
        // Le message d'état, au vrai clic, dans la plus petite interface (fenêtre 640 x 480, échelle 2 : 320 x 240).
        pas(0.5, "petite interface", mc -> {
            mc.getWindow().setWindowed(640, 480);
            mc.options.guiScale().set(2);
            mc.resizeDisplay();
            viser(mc, centre(CABINET));
        });
        pas(0.6, "clic sur le coffret en panne", CoffretVisuels::clicDroit);
        pas(0.8, "capture petite panne", mc -> SoinShots.capturer(mc, "07-petite-panne", "message de panne, interface 320 x 240"));
        pas(0.3, "réparer", mc -> serveur(mc, (serveur, joueur) -> {
            CabinetBlockEntity c = (CabinetBlockEntity) joueur.serverLevel().getBlockEntity(ORIGINE[0].offset(CABINET));
            c.repair(FaultType.FUSE, false);
        }));
        etat("RUNNING", "08-petite-marche", "coffret réparé, en marche, interface 320 x 240");
        pas(0.4, "clic sur le coffret en marche", CoffretVisuels::clicDroit);
        pas(0.8, "capture petite marche", mc -> SoinShots.capturer(mc, "09-petite-marche-message", "message en marche, 320 x 240"));
    }
}
