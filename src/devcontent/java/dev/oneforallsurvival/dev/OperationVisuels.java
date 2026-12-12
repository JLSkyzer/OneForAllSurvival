package dev.oneforallsurvival.dev;

import dev.oneforallsurvival.hospital.HospitalRegistry;
import dev.oneforallsurvival.hospital.client.ConsentScreen;
import dev.oneforallsurvival.hospital.client.OperationClient;
import dev.oneforallsurvival.hospital.client.OperationScreen;
import dev.oneforallsurvival.hospital.lying.LyingService;
import dev.oneforallsurvival.hospital.power.CabinetBlockEntity;
import dev.oneforallsurvival.hospital.station.StationCatalog;
import dev.oneforallsurvival.hospital.station.StationKind;
import dev.oneforallsurvival.hospital.surgery.OperationPackets;
import dev.oneforallsurvival.hospital.surgery.OperationRules;
import dev.oneforallsurvival.hospital.surgery.OperationService;
import dev.oneforallsurvival.hospital.surgery.OperationType;
import dev.oneforallsurvival.hospital.surgery.OperationTypes;
import dev.oneforallsurvival.medical.BodyWounds;
import dev.oneforallsurvival.medical.Wound;
import dev.oneforallsurvival.medical.WoundKind;
import dev.oneforallsurvival.role.RoleBook;
import dev.oneforallsurvival.role.RoleSavedData;
import ichttt.mods.firstaid.api.enums.EnumPlayerPart;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Predicate;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.registries.ForgeRegistries;

/**
 * L'opération à l'écran (lot M5, tâche 10, {@code -PwithPack -PsoinShots -PsoinShotsOperation}), aux deux tailles et avec
 * le chat plein. D'abord le joueur du client est le médecin : il clique la vraie machine d'anesthésie, le patient d'essai
 * accepte par le vrai paquet, la fiche s'ouvre, les instruments se manient d'un vrai clic sur la table (bon, mauvais,
 * sans courant). Puis il est le patient : un médecin d'essai propose, le consentement s'affiche, Échap refuse, le bouton
 * « Accepter » endort, écran noir.
 */
final class OperationVisuels {

    private static final BlockPos[] ORIGINE = new BlockPos[1];
    private static final BlockPos TABLE = new BlockPos(0, 0, 3);
    private static final BlockPos MACHINE = new BlockPos(2, 0, 3);
    private static final BlockPos COFFRET = new BlockPos(4, 0, 3);
    private static final String PATIENT = "Camille_Roux";
    private static final String MEDECIN = "Docteur_Martin";

    private static volatile JoueurDeTest patient;
    private static volatile JoueurDeTest medecin;
    private static volatile boolean ouvert;
    private static volatile boolean endormi;
    private static volatile boolean propose;
    private static volatile int faites = -1;

    private OperationVisuels() {}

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

    private static Block bloc(String nom) {
        Block b = ForgeRegistries.BLOCKS.getValue(new ResourceLocation("hospitals", nom));
        return b == null || b == Blocks.AIR ? Blocks.STONE : b;
    }

    private static void viser(Minecraft mc, BlockPos relatif, double haut) {
        BlockPos p = ORIGINE[0].offset(relatif);
        Vec3 d = new Vec3(p.getX() + 0.5, p.getY() + haut, p.getZ() + 0.5).subtract(mc.player.getEyePosition());
        mc.player.setYRot((float) Math.toDegrees(Math.atan2(-d.x, d.z)));
        mc.player.setYHeadRot(mc.player.getYRot());
        mc.player.setXRot((float) -Math.toDegrees(Math.atan2(d.y, Math.hypot(d.x, d.z))));
    }

    private static void devant(Minecraft mc, BlockPos relatif, double haut) {
        mc.player.moveTo(ORIGINE[0].getX() + relatif.getX() + 0.5, ORIGINE[0].getY(), ORIGINE[0].getZ() + 1.2, 0f, 0f);
        viser(mc, relatif, haut);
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

    /** HUD chargé (leçon du 2026-12-09) : chat plein et icônes d'effets. */
    private static void chargerHud(Minecraft mc) {
        serveur(mc, (serveur, joueur) -> {
            joueur.addEffect(new MobEffectInstance(MobEffects.LUCK, 6000));
            joueur.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, 6000));
            for (int i = 1; i <= 12; i++) {
                joueur.sendSystemMessage(Component.literal("Ligne de chat " + i + " : la ville parle encore."));
            }
        });
    }

    private static CabinetBlockEntity coffret(ServerPlayer joueur) {
        return joueur.serverLevel().getBlockEntity(ORIGINE[0].offset(COFFRET)) instanceof CabinetBlockEntity be ? be : null;
    }

    private static void courant(ServerPlayer joueur) {
        CabinetBlockEntity be = coffret(joueur);
        for (int i = 0; i < 80; i++) {
            be.energy().receiveEnergy(200, false);
        }
        be.requestScan();
    }

    private static void blesser(ServerPlayer p) {
        BodyWounds.add(p, new Wound(EnumPlayerPart.BODY, WoundKind.BLEED_INTERNAL, p.server.overworld().getGameTime(), 0, 0));
    }

    private static void coucher(ServerPlayer p) {
        BlockPos table = ORIGINE[0].offset(TABLE);
        LyingService.lie(p, table, LyingService.yawFor(p.serverLevel().getBlockState(table), p), LyingService.Cause.TABLE);
    }

    private static OperationType interne() {
        return OperationTypes.all().stream().filter(t -> t.treats() == OperationType.Treats.INTERNAL_BLEEDING)
                .findFirst().orElseThrow();
    }

    /** Relit l'état de l'opération sur le fil du serveur ; la valeur arrive une image plus tard. */
    private static boolean relu(Minecraft mc, Predicate<Minecraft> attendu) {
        serveur(mc, (serveur, joueur) -> {
            if (patient != null) {
                ouvert = OperationService.isPatient(patient.uuid());
                faites = OperationService.stepsDone(patient.uuid());
                propose = OperationService.isOffered(patient.uuid());
            }
            endormi = LyingService.isAnaesthetised(joueur);
        });
        return attendu.test(mc);
    }

    private static void image(Minecraft mc, String nom, String legende) {
        SoinShots.capturer(mc, nom, legende);
    }

    /** Met l'objet (ou rien) dans la case tenue, des deux côtés, puis attend qu'il y soit. */
    private static void tenir(String t, Item item) {
        pas(0.3, t + " tenir " + item, mc -> {
            mc.player.getInventory().selected = 0;
            serveur(mc, (serveur, joueur) -> joueur.getInventory().setItem(0,
                    item == Items.AIR ? ItemStack.EMPTY : new ItemStack(item)));
        });
        quand(t + " en main " + item, mc -> item == Items.AIR ? mc.player.getMainHandItem().isEmpty()
                : mc.player.getMainHandItem().is(item), 6, mc -> { });
    }

    private static void fiche(String t, String nom, String legende) {
        tenir(t, Items.AIR);
        // Se placer puis cliquer à l'étape suivante : la cible du clic est celle de la dernière image.
        pas(0.3, t + " " + nom + " : devant la machine", mc -> devant(mc, MACHINE, 0.6));
        pas(0.5, t + " " + nom + " : clic sur la machine", OperationVisuels::clicDroit);
        quand(t + " " + nom + " : la fiche s'ouvre", mc -> mc.screen instanceof OperationScreen, 6, mc -> { });
        pas(1.0, t + " " + nom, mc -> {
            verifier(t + " " + nom, mc.screen instanceof OperationScreen, "écran " + mc.screen);
            image(mc, t + "-" + nom, legende);
        });
        pas(0.3, t + " " + nom + " : fermer", mc -> mc.setScreen(null));
    }

    private static void geste(String t, String instrument) {
        tenir(t, objet(instrument));
        pas(0.3, t + " " + instrument + " : devant la table", mc -> devant(mc, TABLE, 0.6));
        pas(0.5, t + " " + instrument + " : clic sur la table", OperationVisuels::clicDroit);
    }

    private static void medecinOpere(String t) {
        pas(0.5, t + " patient sur la table", mc -> {
            mc.setScreen(null);
            devant(mc, MACHINE, 0.6);
            chargerHud(mc);
            serveur(mc, (serveur, joueur) -> {
                RoleSavedData.get(serveur).book().assign(joueur.getUUID(), RoleBook.DOCTOR_ROLE_ID);
                courant(joueur);
                patient.joueur().teleportTo(joueur.serverLevel(), ORIGINE[0].getX() + 0.5, ORIGINE[0].getY(),
                        ORIGINE[0].getZ() + 4.5, 180f, 0f);
                blesser(patient.joueur());
                coucher(patient.joueur());
            });
        });
        tenir(t, Items.AIR);
        pas(1.5, t + " clic sur la machine", mc -> {
            devant(mc, MACHINE, 0.6);
            clicDroit(mc);
        });
        quand(t + " le patient a la proposition", mc -> relu(mc, x -> propose), 6,
                mc -> serveur(mc, (serveur, joueur) -> patient.envoyer(new OperationPackets.Consent(true))));
        quand(t + " la fiche s'ouvre", mc -> mc.screen instanceof OperationScreen, 6, mc -> { });
        pas(1.0, t + " fiche", mc -> image(mc, t + "-a-fiche", "fiche du médecin au début, chat plein"));
        pas(0.3, t + " fermer", mc -> mc.setScreen(null));
        geste(t, "surgicalmarker");
        quand(t + " première étape faite", mc -> relu(mc, x -> faites == 1), 6, mc -> { });
        pas(0.5, t + " barre d'action", mc -> image(mc, t + "-b-etape-barre", "étape faite : barre d'action"));
        fiche(t, "c-etape-faite", "fiche après une étape faite");
        geste(t, "retractor");
        pas(0.6, t + " mauvais : barre d'action", mc -> {
            OperationPackets.Step s = OperationClient.step();
            verifier(t + " mauvais instrument", s != null && s.result() == OperationRules.StepResult.WRONG, "geste " + s);
        });
        fiche(t, "d-mauvais-instrument", "fiche après un mauvais instrument");
        pas(0.3, t + " couper le courant", mc -> serveur(mc, (serveur, joueur) -> coffret(joueur).drainEnergy(Integer.MAX_VALUE)));
        quand(t + " suspendue", mc -> OperationClient.state() != null && OperationClient.state().suspended(), 8, mc -> { });
        // Sans courant, la machine ne répond plus : la fiche se rouvre ici par le code, comme si elle était restée ouverte.
        pas(0.5, t + " fiche suspendue", mc -> mc.setScreen(new OperationScreen()));
        pas(1.0, t + " capture suspendue", mc -> image(mc, t + "-e-suspendue", "fiche : sans courant, opération suspendue"));
        pas(0.3, t + " courant revenu", mc -> serveur(mc, (serveur, joueur) -> courant(joueur)));
        quand(t + " reprise", mc -> OperationClient.state() != null && !OperationClient.state().suspended(), 8, mc -> { });
        pas(0.3, t + " finir", mc -> serveur(mc, (serveur, joueur) -> {
            for (String instrument : new String[] {"scalpel", "retractor", "forceps", "surgicalscissors"}) {
                OperationService.useInstrument(joueur, new ItemStack(objet(instrument)));
            }
        }));
        quand(t + " la fiche ouverte se ferme avec l'opération", mc -> mc.screen == null && OperationClient.state() == null, 6,
                mc -> verifier(t + " fin", relu(mc, x -> true), "état " + OperationClient.state()));
    }

    private static void proposer(String t) {
        pas(0.5, t + " proposition", mc -> serveur(mc, (serveur, joueur) -> SoinShots.journal(
                "proposition : " + OperationService.offer(medecin.joueur(), joueur, interne()))));
        quand(t + " le consentement s'affiche", mc -> mc.screen instanceof ConsentScreen, 6, mc -> { });
    }

    private static void patientOpere(String t) {
        pas(0.5, t + " le joueur du client s'allonge", mc -> {
            mc.setScreen(null);
            chargerHud(mc);
            tenirRien(mc);
            devant(mc, TABLE, 0.6);
            serveur(mc, (serveur, joueur) -> {
                RoleSavedData.get(serveur).book().assign(joueur.getUUID(), RoleBook.POLICE_ROLE_ID);
                courant(joueur);
                medecin.joueur().teleportTo(joueur.serverLevel(), ORIGINE[0].getX() - 1.5, ORIGINE[0].getY(),
                        ORIGINE[0].getZ() + 3.5, -90f, 0f);
                blesser(joueur);
                coucher(joueur);
            });
        });
        pas(1.5, t + " couché", mc -> verifier(t + " allongé",
                mc.player.hasEffect(HospitalRegistry.LYING.get()), "effets " + mc.player.getActiveEffects().size()));
        proposer(t);
        pas(1.0, t + " consentement", mc -> image(mc, t + "-f-consentement", "proposition au patient, chat plein"));
        pas(0.3, t + " un autre écran la remplace", mc -> mc.setScreen(new InventoryScreen(mc.player)));
        pas(0.6, t + " fermé", mc -> mc.setScreen(null));
        quand(t + " la proposition revient", mc -> mc.screen instanceof ConsentScreen, 4,
                mc -> verifier(t + " proposition revenue", true, "écran " + mc.screen));
        pas(0.5, t + " Échap", mc -> mc.screen.onClose());
        pas(1.0, t + " refusée", mc -> relu(mc, x -> true));
        pas(0.5, t + " refus vu", mc -> verifier(t + " Échap refuse",
                !(mc.screen instanceof ConsentScreen) && OperationClient.offer() == null
                        && !mc.player.hasEffect(HospitalRegistry.ANAESTHETISED.get()), "écran " + mc.screen));
        proposer(t + " bis");
        pas(1.0, t + " clic sur Accepter", mc -> {
            if (mc.screen instanceof ConsentScreen e) {
                var b = e.layout().accept();
                e.mouseClicked(b.x() + b.w() / 2.0, b.y() + b.h() / 2.0, 0);
            }
        });
        quand(t + " endormi", mc -> mc.player.hasEffect(HospitalRegistry.ANAESTHETISED.get()), 6, mc -> chargerHud(mc));
        pas(1.5, t + " écran noir", mc -> {
            verifier(t + " consentement fermé", mc.screen == null, "écran " + mc.screen);
            image(mc, t + "-g-anesthesie", "écran noir du patient, chat plein");
        });
        pas(0.3, t + " F1", mc -> mc.options.hideGui = true);
        pas(0.6, t + " F1 sans effet", mc -> verifier(t + " F1 ne lève pas l'écran noir", !mc.options.hideGui, "hideGui " + mc.options.hideGui));
        pas(0.3, t + " le médecin d'essai finit", mc -> serveur(mc, (serveur, joueur) -> {
            for (String instrument : new String[] {"surgicalmarker", "scalpel", "retractor", "forceps", "surgicalscissors"}) {
                OperationService.useInstrument(medecin.joueur(), new ItemStack(objet(instrument)));
            }
        }));
        quand(t + " réveillé", mc -> !mc.player.hasEffect(HospitalRegistry.ANAESTHETISED.get()), 6, mc -> { });
        pas(1.0, t + " réveil", mc -> image(mc, t + "-h-reveil", "réveil : le monde revient"));
    }

    private static void tenirRien(Minecraft mc) {
        serveur(mc, (serveur, joueur) -> joueur.getInventory().clearContent());
    }

    static void composer() {
        // Les joueurs d'essai n'ont pas de connexion tiquée : sans ce tic, leur pose ne change jamais.
        MinecraftForge.EVENT_BUS.addListener((TickEvent.ServerTickEvent e) -> {
            if (e.phase == TickEvent.Phase.END && patient != null && patient.connecte()) {
                patient.joueur().doTick();
            }
        });
        pas(0.5, "langue", mc -> {
            taille(mc, 1280, 720);
            mc.getLanguageManager().setSelected("fr_fr");
            mc.getLanguageManager().onResourceManagerReload(mc.getResourceManager());
        });
        pas(1.0, "scène", mc -> serveur(mc, (serveur, joueur) -> {
            ServerLevel monde = joueur.serverLevel();
            BlockPos o = joueur.blockPosition();
            ORIGINE[0] = o;
            for (int x = -8; x <= 10; x++) {
                for (int z = -4; z <= 8; z++) {
                    monde.setBlock(o.offset(x, -1, z), Blocks.SMOOTH_STONE.defaultBlockState(), 3);
                    for (int y = 0; y < 5; y++) {
                        monde.setBlock(o.offset(x, y, z), Blocks.AIR.defaultBlockState(), 3);
                    }
                }
            }
            for (int x = -8; x <= 10; x++) {
                for (int y = 0; y < 4; y++) {
                    monde.setBlock(o.offset(x, y, 6), Blocks.WHITE_CONCRETE.defaultBlockState(), 3);
                }
            }
            OperationService.bindMachine();
            LyingService.bindTable();
            monde.setBlock(o.offset(TABLE), bloc("operating_table").defaultBlockState(), 3);
            monde.setBlock(o.offset(MACHINE), bloc("anaesthetic_machine").defaultBlockState(), 3);
            monde.setBlock(o.offset(COFFRET), HospitalRegistry.CABINET.get().defaultBlockState(), 3);
            SoinShots.journal("machine : " + StationCatalog.kindOf(monde.getBlockState(o.offset(MACHINE))).orElse(null)
                    + " ; table : " + StationCatalog.kindOf(monde.getBlockState(o.offset(TABLE))).orElse(null));
            SoinShots.journal("table attendue : " + StationKind.OPERATING_TABLE);
            joueur.teleportTo(monde, o.getX() + 0.5, o.getY(), o.getZ() + 0.5, 0f, 0f);
            patient = JoueurDeTest.rejoindre(monde, PATIENT, new Vec3(o.getX() + 0.5, o.getY(), o.getZ() + 4.5));
            medecin = JoueurDeTest.rejoindre(monde, MEDECIN, new Vec3(o.getX() - 1.5, o.getY(), o.getZ() + 3.5));
            RoleSavedData.get(serveur).book().assign(medecin.uuid(), RoleBook.DOCTOR_ROLE_ID);
        }));
        for (int[] taille : new int[][] {{1280, 720}, {640, 480}}) {
            String t = taille[0] == 1280 ? "1280x720" : "320x240";
            pas(1.0, t + " fenêtre", mc -> {
                mc.setScreen(null);
                taille(mc, taille[0], taille[1]);
            });
            medecinOpere(t);
            patientOpere(t);
        }
        pas(0.3, "fin", mc -> mc.setScreen(null));
    }
}
