package dev.oneforallsurvival.dev;

import dev.oneforallsurvival.hospital.HospitalRegistry;
import dev.oneforallsurvival.hospital.client.LyingClient;
import dev.oneforallsurvival.hospital.lying.HospitalEffects;
import dev.oneforallsurvival.hospital.lying.LyingService;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Predicate;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;

/**
 * Allongé à l'écran (lot M5, tâche 3, {@code -PwithPack -PsoinShots -PsoinShotsAllonge}) : fait F3. Le joueur du client
 * clique la table d'opération et se couche (pose couchée des deux côtés, marche et saut coupés, relevé en s'accroupissant,
 * retenu sous anesthésie, icônes des deux effets) ; le patient d'essai, un vrai joueur du serveur vu comme un autre joueur,
 * s'allonge sur la table voisine : sa pose arrive au client par les paquets, comme chez un second client.
 */
final class AlongeVisuels {

    private static final BlockPos[] ORIGINE = new BlockPos[1];
    private static final BlockPos MA_TABLE = new BlockPos(0, 0, 3);
    private static final BlockPos SA_TABLE = new BlockPos(6, 0, 3);
    private static final String PATIENT = "Infirmiere_Lea";

    private static final AtomicInteger LOCAL_COUCHE = new AtomicInteger();
    private static final AtomicInteger LOCAL_DEBOUT = new AtomicInteger();
    private static final AtomicInteger AUTRE_COUCHE = new AtomicInteger();
    private static final AtomicInteger AUTRE_DEBOUT = new AtomicInteger();
    private static volatile boolean surveille;
    private static volatile boolean autreAllonge;

    private AlongeVisuels() {}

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

    private static Block table() {
        Block b = BuiltInRegistries.BLOCK.get(new ResourceLocation("hospitals", "operating_table"));
        return b != Blocks.AIR ? b : Blocks.BONE_BLOCK;
    }

    private static AbstractClientPlayer autre(Minecraft mc) {
        for (AbstractClientPlayer p : mc.level.players()) {
            if (PATIENT.equals(p.getGameProfile().getName())) {
                return p;
            }
        }
        return null;
    }

    private static Vec3 centre(BlockPos relatif, double haut) {
        BlockPos p = ORIGINE[0].offset(relatif);
        return new Vec3(p.getX() + 0.5, p.getY() + haut, p.getZ() + 0.5);
    }

    private static void viser(Minecraft mc, Vec3 cible) {
        Vec3 d = cible.subtract(mc.player.getEyePosition());
        float lacet = (float) Math.toDegrees(Math.atan2(-d.x, d.z));
        float tangage = (float) -Math.toDegrees(Math.atan2(d.y, Math.hypot(d.x, d.z)));
        mc.player.setYRot(lacet);
        mc.player.setYHeadRot(lacet);
        mc.player.setXRot(tangage);
    }

    private static void place(Minecraft mc, double x, double y, double z, Vec3 cible) {
        mc.player.moveTo(ORIGINE[0].getX() + x, ORIGINE[0].getY() + y, ORIGINE[0].getZ() + z, 0f, 0f);
        viser(mc, cible);
    }

    /** Montre ou cache la main en vue à la première personne (champ privé du rendu : l'objet tenu masque le plan). */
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

    /** Compte, à chaque tic du client, les tics couchés et debout pendant qu'un joueur doit être couché (saut d'image : debout). */
    private static void onTic(TickEvent.ClientTickEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (event.phase != TickEvent.Phase.END || !surveille || mc.level == null || mc.player == null) {
            return;
        }
        if (LyingClient.isLying(mc.player)) {
            (mc.player.getPose() == Pose.SLEEPING ? LOCAL_COUCHE : LOCAL_DEBOUT).incrementAndGet();
        }
        AbstractClientPlayer autre = autre(mc);
        if (autre != null && autreAllonge) {
            (autre.getPose() == Pose.SLEEPING ? AUTRE_COUCHE : AUTRE_DEBOUT).incrementAndGet();
        }
    }

    private static void verifier(String nom, boolean ok, String detail) {
        SoinShots.journal((ok ? "OK " : "ECHEC ") + nom + " : " + detail);
        if (!ok) {
            SoinShots.echec(nom, detail);
        }
    }

    private static String etat(Minecraft mc) {
        return String.format(Locale.ROOT, "pose %s forcée %s hauteur %.2f position (%.2f, %.2f, %.2f) effet %s",
                mc.player.getPose(), mc.player.getForcedPose(), mc.player.getBbHeight(), mc.player.getX(), mc.player.getY(),
                mc.player.getZ(), LyingClient.isLying(mc.player));
    }

    static void composer() {
        MinecraftForge.EVENT_BUS.addListener(AlongeVisuels::onTic);
        // Le patient d'essai n'a pas de connexion tiquée : sans ce tic, sa pose (calculée par doTick) ne change jamais.
        MinecraftForge.EVENT_BUS.addListener((TickEvent.ServerTickEvent e) -> {
            if (e.phase == TickEvent.Phase.END && SoinShots.patient != null && SoinShots.patient.connecte()) {
                SoinShots.patient.joueur().doTick();
            }
        });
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
            for (int x = -8; x <= 10; x++) {
                for (int z = -4; z <= 10; z++) {
                    monde.setBlock(o.offset(x, -1, z), Blocks.SMOOTH_STONE.defaultBlockState(), 3);
                    for (int y = 0; y < 4; y++) {
                        monde.setBlock(o.offset(x, y, z), Blocks.AIR.defaultBlockState(), 3);
                    }
                }
            }
            LyingService.bindTable();
            monde.setBlock(o.offset(MA_TABLE), table().defaultBlockState(), 3);
            monde.setBlock(o.offset(SA_TABLE), table().defaultBlockState(), 3);
            joueur.teleportTo(monde, o.getX() + 0.5, o.getY(), o.getZ() + 0.5, 0f, 0f);
            SoinShots.patient.joueur().teleportTo(monde, o.getX() + 6.5, o.getY(), o.getZ() + 1.0, 0f, 0f);
        }));
        pas(0.8, "témoin debout", mc -> {
            place(mc, 3.0, 0, -1.0, centre(new BlockPos(3, 0, 3), 0.6));
            surveille = true;
        });
        pas(1.0, "capture debout", mc -> SoinShots.capturer(mc, "00-debout", "les deux tables, tout le monde debout"));
        // Le patient d'essai s'allonge (le serveur le couche comme le geste de la table le ferait).
        pas(0.3, "le patient s'allonge", mc -> serveur(mc, (serveur, joueur) -> {
            ServerPlayer patient = SoinShots.patient.joueur();
            BlockPos abs = ORIGINE[0].offset(SA_TABLE);
            float cap = LyingService.yawFor(joueur.serverLevel().getBlockState(abs), patient);
            SoinShots.journal("cap de la table du patient : " + cap);
            LyingService.lie(patient, abs, cap, LyingService.Cause.TABLE);
            autreAllonge = true;
        }));
        quand("le client voit le patient couché", mc -> autre(mc) != null && autre(mc).getPose() == Pose.SLEEPING, 8,
                mc -> {
                    AbstractClientPlayer a = autre(mc);
                    verifier("F3 vu par un autre joueur", a != null && a.getPose() == Pose.SLEEPING,
                            "pose " + (a == null ? "?" : a.getPose()) + " hauteur " + (a == null ? 0 : a.getBbHeight()));
                    viser(mc, centre(SA_TABLE, 0.9));
                });
        pas(1.2, "capture patient", mc -> SoinShots.capturer(mc, "01-patient-vu-de-loin", "le patient allongé, vu d'un autre joueur"));
        pas(0.3, "sans main", mc -> main(mc, false));
        pas(0.3, "vol", mc -> serveur(mc, (serveur, joueur) -> {
            joueur.getAbilities().mayfly = true;
            joueur.getAbilities().flying = true;
            // Main vide : un objet tenu ne couche pas le joueur (règle ajoutée après ce parcours, tâche 9).
            joueur.getInventory().clearContent();
            joueur.inventoryMenu.broadcastChanges();
            joueur.onUpdateAbilities();
        }));
        pas(0.5, "vue de près", mc -> place(mc, 5.0, 0, 1.2, centre(SA_TABLE, 0.9)));
        pas(1.0, "capture près", mc -> {
            AbstractClientPlayer a = autre(mc);
            SoinShots.journal(String.format(Locale.ROOT, "patient côté client : pos (%.2f, %.2f, %.2f) corps %.1f tête %.1f pose %s",
                    a.getX(), a.getY(), a.getZ(), a.yBodyRot, a.yHeadRot, a.getPose()));
            SoinShots.capturer(mc, "02-patient-de-pres", "le patient allongé, de près");
        });
        pas(0.5, "vue du dessus", mc -> mc.player.moveTo(ORIGINE[0].getX() + 6.5, ORIGINE[0].getY() + 5.0, ORIGINE[0].getZ() + 3.5, 0f, 90f));
        pas(1.0, "capture dessus", mc -> SoinShots.capturer(mc, "03a-patient-du-dessus", "le patient allongé, vu d'en haut"));
        pas(0.5, "vue de côté", mc -> {
            mc.player.moveTo(ORIGINE[0].getX() + 6.5, ORIGINE[0].getY() + 0.5, ORIGINE[0].getZ() - 0.5, 0f, 0f);
            viser(mc, centre(SA_TABLE, 0.9));
        });
        pas(1.0, "capture côté", mc -> SoinShots.capturer(mc, "03-patient-de-cote", "le patient allongé, de côté (nord)"));
        pas(0.5, "vue de l'ouest", mc -> {
            mc.player.moveTo(ORIGINE[0].getX() + 3.5, ORIGINE[0].getY() + 0.5, ORIGINE[0].getZ() + 3.5, 0f, 0f);
            viser(mc, centre(SA_TABLE, 0.9));
        });
        pas(1.0, "capture ouest", mc -> SoinShots.capturer(mc, "03b-patient-de-l-ouest", "le patient allongé, de l'ouest"));
        pas(0.3, "fin du vol", mc -> serveur(mc, (serveur, joueur) -> {
            joueur.getAbilities().flying = false;
            joueur.getAbilities().mayfly = false;
            // Main vide : un objet tenu ne couche pas le joueur (règle ajoutée après ce parcours, tâche 9).
            joueur.getInventory().clearContent();
            joueur.inventoryMenu.broadcastChanges();
            joueur.onUpdateAbilities();
        }));
        pas(0.1, "avec la main", mc -> main(mc, true));
        // Le joueur du client clique sa table.
        pas(0.5, "devant ma table", mc -> place(mc, 0.5, 0, 1.2, centre(MA_TABLE, 0.6)));
        pas(0.6, "clic sur la table", AlongeVisuels::clicDroit);
        quand("je suis allongé", mc -> LyingClient.isLying(mc.player), 6, mc -> SoinShots.journal("allongé : " + etat(mc)));
        pas(1.0, "état allongé", mc -> {
            verifier("F3 pose du joueur du client", mc.player.getPose() == Pose.SLEEPING && mc.player.getBbHeight() < 0.5f,
                    etat(mc));
        });
        pas(0.3, "capture 1re personne", mc -> SoinShots.capturer(mc, "04-allonge-1ere-personne", "vue du joueur allongé"));
        pas(0.3, "3e personne", mc -> mc.options.setCameraType(CameraType.THIRD_PERSON_BACK));
        pas(0.8, "capture 3e", mc -> SoinShots.capturer(mc, "05-allonge-3e-personne", "troisième personne, de dos"));
        pas(0.3, "3e face", mc -> mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT));
        pas(0.8, "capture 3e face", mc -> SoinShots.capturer(mc, "06-allonge-3e-face", "troisième personne, de face"));
        pas(0.3, "retour 1re", mc -> mc.options.setCameraType(CameraType.FIRST_PERSON));
        // Marche, saut et sprint maintenus : rien ne bouge.
        double[] avant = new double[3];
        pas(0.3, "touches maintenues", mc -> {
            avant[0] = mc.player.getX();
            avant[1] = mc.player.getY();
            avant[2] = mc.player.getZ();
            mc.options.keyUp.setDown(true);
            mc.options.keyJump.setDown(true);
            mc.options.keySprint.setDown(true);
        });
        pas(1.6, "touches relâchées", mc -> {
            mc.options.keyUp.setDown(false);
            mc.options.keyJump.setDown(false);
            mc.options.keySprint.setDown(false);
            double dh = Math.hypot(mc.player.getX() - avant[0], mc.player.getZ() - avant[2]);
            double dv = Math.abs(mc.player.getY() - avant[1]);
            verifier("marche, saut et sprint coupés", dh < 0.1 && dv < 0.05 && LyingClient.isLying(mc.player),
                    String.format(Locale.ROOT, "déplacement horizontal %.3f, vertical %.3f, allongé %s", dh, dv,
                            LyingClient.isLying(mc.player)));
        });
        // S'accroupir relève.
        pas(0.3, "accroupi", mc -> mc.options.keyShift.setDown(true));
        quand("relevé", mc -> !LyingClient.isLying(mc.player), 6, mc -> SoinShots.journal("relevé : " + etat(mc)));
        pas(1.0, "état relevé", mc -> {
            verifier("relevé par l'accroupi", !LyingClient.isLying(mc.player) && mc.player.getForcedPose() == null,
                    etat(mc));
            mc.options.keyShift.setDown(false);
            viser(mc, centre(MA_TABLE, 0.6));
        });
        pas(0.8, "capture relevé", mc -> SoinShots.capturer(mc, "07-releve", "relevé à côté de la table"));
        // Sous anesthésie : accroupi ne relève pas ; icônes des deux effets.
        pas(0.5, "retour devant la table", mc -> place(mc, 0.5, 0, 1.2, centre(MA_TABLE, 0.6)));
        pas(0.6, "clic de nouveau", AlongeVisuels::clicDroit);
        quand("de nouveau allongé", mc -> LyingClient.isLying(mc.player), 6, mc -> serveur(mc, (serveur, joueur) ->
                joueur.addEffect(new MobEffectInstance(HospitalRegistry.ANAESTHETISED.get(), 20 * 60, 0, false, false, true))));
        pas(0.8, "accroupi sous anesthésie", mc -> mc.options.keyShift.setDown(true));
        pas(1.6, "toujours allongé", mc -> verifier("retenu sous anesthésie",
                LyingClient.isLying(mc.player) && mc.player.hasEffect(HospitalRegistry.ANAESTHETISED.get())
                        && mc.player.getPose() == Pose.SLEEPING, etat(mc)));
        pas(0.3, "capture icônes", mc -> SoinShots.capturer(mc, "08-anesthesie-icones", "sous anesthésie, icônes des deux effets (1280 x 720)"));
        pas(0.3, "inventaire", mc -> mc.setScreen(new InventoryScreen(mc.player)));
        pas(0.8, "capture inventaire", mc -> SoinShots.capturer(mc, "09-inventaire-effets", "liste des effets, noms et icônes (1280 x 720)"));
        pas(0.3, "petite interface", mc -> {
            mc.getWindow().setWindowed(640, 480);
            mc.options.guiScale().set(2);
            mc.resizeDisplay();
        });
        pas(0.8, "capture petite inventaire", mc -> SoinShots.capturer(mc, "10-petite-inventaire", "liste des effets, interface 320 x 240"));
        pas(0.3, "fermer", mc -> mc.setScreen(null));
        pas(0.6, "capture petite HUD", mc -> SoinShots.capturer(mc, "11-petite-hud", "icônes dans le HUD, interface 320 x 240"));
        pas(0.3, "accroupi de nouveau", mc -> mc.options.keyShift.setDown(true));
        pas(1.0, "encore retenu", mc -> verifier("toujours retenu tant que l'anesthésie dure",
                LyingClient.isLying(mc.player), etat(mc)));
        pas(0.3, "anesthésie levée", mc -> serveur(mc, (serveur, joueur) ->
                HospitalEffects.remove(joueur, HospitalRegistry.ANAESTHETISED.get())));
        quand("relevé après l'anesthésie", mc -> !LyingClient.isLying(mc.player), 6, mc -> {
            SoinShots.journal("relevé après anesthésie : " + etat(mc));
            mc.options.keyShift.setDown(false);
        });
        // Le patient se relève : l'autre client le voit debout.
        pas(0.3, "le patient se relève", mc -> {
            autreAllonge = false;
            serveur(mc, (serveur, joueur) -> LyingService.stop(SoinShots.patient.joueur(), LyingService.Reason.ENDED));
        });
        quand("le client voit le patient debout", mc -> autre(mc) != null && autre(mc).getPose() != Pose.SLEEPING, 8,
                mc -> verifier("patient relevé vu de l'autre joueur", true, "pose " + autre(mc).getPose()));
        pas(0.5, "bilan", mc -> {
            surveille = false;
            verifier("sans saut d'image (joueur du client)", LOCAL_DEBOUT.get() == 0 && LOCAL_COUCHE.get() > 20,
                    "tics couchés " + LOCAL_COUCHE.get() + ", tics debout pendant l'état " + LOCAL_DEBOUT.get());
            verifier("sans saut d'image (autre joueur)", AUTRE_DEBOUT.get() <= 2 && AUTRE_COUCHE.get() > 20,
                    "tics couchés " + AUTRE_COUCHE.get() + ", tics debout pendant l'état " + AUTRE_DEBOUT.get());
        });
    }
}
