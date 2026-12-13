package dev.oneforallsurvival.dev;

import dev.oneforallsurvival.hospital.HospitalRegistry;
import dev.oneforallsurvival.hospital.client.LyingClient;
import dev.oneforallsurvival.hospital.lying.LyingService;
import dev.oneforallsurvival.hospital.power.CabinetBlockEntity;
import dev.oneforallsurvival.hospital.ward.BedService;
import dev.oneforallsurvival.hospital.ward.PerfusionService;
import dev.oneforallsurvival.medical.FirstAidBody;
import dev.oneforallsurvival.medical.PartState;
import dev.oneforallsurvival.role.RoleBook;
import dev.oneforallsurvival.role.RoleSavedData;
import java.util.Locale;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Predicate;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;

/**
 * La salle d'hôpital à un vrai client (lot M6, tâches 1 à 4, {@code -PwithPack -PsoinShots -PsoinShotsSalle}) : faits F1
 * (le joueur allongé sur le lit d'Hospitals, vu de soi et d'un autre) et F5 (le clic sur la perche pose le kit sans
 * transfuser), captures du repos, des bonus et d'une coupure, en 1280 x 720 et en 320 x 240.
 */
final class SalleVisuels {

    private static final BlockPos COFFRET = new BlockPos(-3, 0, 5);
    private static final BlockPos MON_LIT = new BlockPos(0, 0, 3);
    private static final BlockPos MON_MONITEUR = new BlockPos(-1, 0, 4);
    private static final BlockPos MA_PERCHE = new BlockPos(1, 0, 4);
    private static final BlockPos SON_LIT = new BlockPos(5, 0, 3);
    private static final BlockPos SON_UNITE = new BlockPos(6, 0, 4);
    private static final BlockPos SA_PERCHE = new BlockPos(4, 0, 4);
    private static final String PATIENT = "Infirmiere_Lea";

    private static final BlockPos[] ORIGINE = new BlockPos[1];
    private static volatile boolean coupe;

    private SalleVisuels() {}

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

    private static Block bloc(String nom) {
        Block b = BuiltInRegistries.BLOCK.get(new ResourceLocation("hospitals", nom));
        if (b == Blocks.AIR) {
            throw new IllegalStateException("bloc du pack absent : hospitals:" + nom);
        }
        return b;
    }

    private static BlockState tourne(Block b, Direction vers) {
        BlockState etat = b.defaultBlockState();
        for (Property<?> p : etat.getProperties()) {
            if (p instanceof DirectionProperty d && "facing".equals(p.getName())) {
                return etat.setValue(d, vers);
            }
        }
        return etat;
    }

    private static AbstractClientPlayer autre(Minecraft mc) {
        for (AbstractClientPlayer p : mc.level.players()) {
            if (PATIENT.equals(p.getGameProfile().getName())) {
                return p;
            }
        }
        return null;
    }

    private static Vec3 point(double x, double y, double z) {
        return new Vec3(ORIGINE[0].getX() + x, ORIGINE[0].getY() + y, ORIGINE[0].getZ() + z);
    }

    /**
     * Se place (en vol) et regarde un point, tous deux relatifs à la scène. Par le serveur : un saut fait par le client à
     * travers un bloc serait refusé et le joueur renvoyé d'où il vient.
     */
    private static void voir(Minecraft mc, double x, double y, double z, double cx, double cy, double cz) {
        Vec3 ou = point(x, y, z);
        Vec3 d = point(cx, cy, cz).subtract(ou.add(0, 1.62, 0));
        float lacet = (float) Math.toDegrees(Math.atan2(-d.x, d.z));
        float tangage = (float) -Math.toDegrees(Math.atan2(d.y, Math.hypot(d.x, d.z)));
        serveur(mc, (serveur, joueur) -> {
            joueur.getAbilities().flying = true;
            joueur.onUpdateAbilities();
            joueur.teleportTo(joueur.serverLevel(), ou.x, ou.y, ou.z, lacet, tangage);
        });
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

    private static void verifier(String nom, boolean ok, String detail) {
        SoinShots.journal((ok ? "OK " : "ECHEC ") + nom + " : " + detail);
        if (!ok) {
            SoinShots.echec(nom, detail);
        }
    }

    private static void capture(String nom, String quoi) {
        pas(0.8, "capture " + nom, mc -> SoinShots.capturer(mc, nom, quoi));
    }

    private static String position(AbstractClientPlayer p) {
        return String.format(Locale.ROOT, "pos (%.2f, %.2f, %.2f) pose %s sur un lit %s", p.getX() - ORIGINE[0].getX(),
                p.getY() - ORIGINE[0].getY(), p.getZ() - ORIGINE[0].getZ(), p.getPose(), LyingClient.isOnBed(p));
    }

    private static String vies(ServerPlayer p) {
        StringBuilder b = new StringBuilder();
        for (PartState s : FirstAidBody.parts(p)) {
            b.append(String.format(Locale.ROOT, "%.1f ", s.current()));
        }
        return b.toString();
    }

    private static void fenetre(String nom, int largeur, int hauteur) {
        pas(0.5, nom, mc -> {
            mc.getWindow().setWindowed(largeur, hauteur);
            mc.options.guiScale().set(2);
            mc.resizeDisplay();
        });
    }

    static void composer() {
        MinecraftForge.EVENT_BUS.addListener((TickEvent.ServerTickEvent e) -> {
            if (e.phase != TickEvent.Phase.END) {
                return;
            }
            // Le patient d'essai n'a pas de connexion tiquée : sans ce tic, sa pose ne change jamais.
            if (SoinShots.patient != null && SoinShots.patient.connecte()) {
                SoinShots.patient.joueur().doTick();
            }
            if (ORIGINE[0] != null && e.getServer().overworld().getBlockEntity(ORIGINE[0].offset(COFFRET))
                    instanceof CabinetBlockEntity c) {
                if (coupe) {
                    c.drainEnergy(100_000);
                } else {
                    c.energy().receiveEnergy(200, false);
                }
            }
        });
        fenetre("langue", 1280, 720);
        pas(0.5, "français", mc -> {
            mc.getLanguageManager().setSelected("fr_fr");
            mc.getLanguageManager().onResourceManagerReload(mc.getResourceManager());
        });
        pas(1.0, "scène", mc -> serveur(mc, (serveur, joueur) -> {
            ServerLevel monde = joueur.serverLevel();
            BlockPos o = joueur.blockPosition();
            ORIGINE[0] = o;
            for (int x = -9; x <= 13; x++) {
                for (int z = -6; z <= 10; z++) {
                    monde.setBlock(o.offset(x, -1, z), Blocks.SMOOTH_STONE.defaultBlockState(), 3);
                    for (int y = 0; y < 5; y++) {
                        monde.setBlock(o.offset(x, y, z), (z == 6 && y < 3 ? Blocks.WHITE_TERRACOTTA : Blocks.AIR)
                                .defaultBlockState(), 3);
                    }
                }
            }
            joueur.setGameMode(GameType.SURVIVAL);
            RoleSavedData.get(serveur).book().assign(joueur.getUUID(), RoleBook.DOCTOR_ROLE_ID);
            joueur.getAbilities().mayfly = true;
            joueur.onUpdateAbilities();
            joueur.getInventory().clearContent();
            monde.setBlock(o.offset(COFFRET), HospitalRegistry.CABINET.get().defaultBlockState(), 3);
            monde.setBlock(o.offset(MON_LIT), tourne(bloc("hospital_bed"), Direction.NORTH), 3);
            monde.setBlock(o.offset(SON_LIT), tourne(bloc("hospital_bed"), Direction.NORTH), 3);
            monde.setBlock(o.offset(MON_MONITEUR), tourne(bloc("heart_rate_monitor"), Direction.NORTH), 3);
            monde.setBlock(o.offset(SON_UNITE), tourne(bloc("bedside_head_unit"), Direction.NORTH), 3);
            monde.setBlock(o.offset(MA_PERCHE), tourne(bloc("iv_stand"), Direction.NORTH), 3);
            monde.setBlock(o.offset(SA_PERCHE), tourne(bloc("iv_stand"), Direction.NORTH), 3);
            SoinShots.patient.joueur().setGameMode(GameType.SURVIVAL);
            SoinShots.patient.joueur().teleportTo(monde, o.getX() + 5.5, o.getY(), o.getZ() + 1.5, 0f, 0f);
        }));
        pas(3.0, "salle", mc -> {
            mc.gui.getChat().clearMessages(false);
            voir(mc, 3.0, 1.6, -3.0, 3.0, 0.5, 4.0);
        });
        capture("00-salle", "la salle : deux lits, moniteur, unité de tête de lit, perches, coffret");

        // F1 vu par un autre : le patient d'essai se couche sur son lit (vrai clic serveur).
        pas(0.3, "le patient se couche", mc -> serveur(mc, (serveur, joueur) -> {
            ServerPlayer p = SoinShots.patient.joueur();
            BlockPos lit = ORIGINE[0].offset(SON_LIT);
            LyingService.lie(p, lit, LyingService.yawFor(joueur.serverLevel().getBlockState(lit), p),
                    LyingService.Cause.BED);
            for (PartState part : FirstAidBody.parts(p)) {
                FirstAidBody.set(p, part.part(), 2f);
            }
        }));
        quand("le client voit le patient couché", mc -> autre(mc) != null && autre(mc).getPose() == Pose.SLEEPING, 8,
                mc -> verifier("F1 patient vu couché", true, position(autre(mc))));
        pas(0.5, "de côté", mc -> voir(mc, 8.2, 0.6, 4.0, 5.5, 0.7, 4.0));
        capture("01-patient-de-cote", "le patient sur le lit, vu de côté");
        pas(0.3, "du dessus", mc -> voir(mc, 5.5, 3.2, 4.0, 5.5, 0.6, 4.01));
        capture("02-patient-du-dessus", "le patient sur le lit, vu d'en haut");
        pas(0.3, "du pied", mc -> voir(mc, 5.5, 0.9, 0.6, 5.5, 0.6, 4.0));
        capture("03-patient-du-pied", "le patient sur le lit, vu du pied");

        // F5 : le médecin pose un kit sur la perche du patient d'un vrai clic ; il n'est pas transfusé lui-même.
        String[] avant = new String[1];
        pas(0.5, "kit en main", mc -> serveur(mc, (serveur, joueur) -> {
            for (PartState part : FirstAidBody.parts(joueur)) {
                FirstAidBody.set(joueur, part.part(), Math.min(part.max(), 3f));
            }
            avant[0] = vies(joueur);
            joueur.getInventory().selected = 0;
            joueur.getInventory().setItem(0, new ItemStack(BuiltInRegistries.ITEM.get(
                    new ResourceLocation("hospitals", "iv_kit")), 1));
            // Une poche de sang dans l'inventaire : si le clic sur la perche appelait le kit d'Hospitals, il la transfuserait.
            joueur.getInventory().setItem(1, new ItemStack(BuiltInRegistries.ITEM.get(
                    new ResourceLocation("hospitals", "bloodbagopositive"))));
            joueur.inventoryMenu.broadcastChanges();
        }));
        pas(0.8, "devant la perche", mc -> voir(mc, 4.5, 0.0, 2.2, 4.5, 0.7, 4.5));
        capture("04-kit-en-main", "le médecin devant la perche, kit en main");
        pas(0.3, "clic sur la perche", SalleVisuels::clicDroit);
        pas(1.0, "F5", mc -> serveur(mc, (serveur, joueur) -> {
            ItemStack pose = PerfusionService.kit(joueur.serverLevel(), ORIGINE[0].offset(SA_PERCHE));
            verifier("F5 kit posé sur la perche", !pose.isEmpty() && joueur.getMainHandItem().isEmpty(),
                    "perche " + pose + ", main " + joueur.getMainHandItem());
            verifier("F5 pas de transfusion sur soi", avant[0].equals(vies(joueur)),
                    "avant " + avant[0] + " après " + vies(joueur));
            ItemStack poche = joueur.getInventory().getItem(1);
            verifier("F5 la poche de sang reste", !poche.isEmpty(), poche.toString());
            joueur.getInventory().setItem(1, ItemStack.EMPTY);
        }));
        capture("05-kit-pose", "kit posé : message, voyant bleu sur la perche");
        pas(0.3, "voyants", mc -> {
            mc.gui.getChat().clearMessages(false);
            voir(mc, 5.6, 1.3, 1.6, 5.4, 0.8, 4.5);
        });
        quand("un battement", mc -> mc.level.getGameTime() % 20 == 1, 4, mc -> {
        });
        pas(0.05, "capture battement", mc -> SoinShots.capturer(mc, "06-voyants-battement",
                "unité de tête de lit et perche : voyants vert, bleu, battement"));
        quand("entre deux battements", mc -> mc.level.getGameTime() % 20 == 12, 4, mc -> {
        });
        pas(0.05, "capture repos", mc -> SoinShots.capturer(mc, "07-voyants-entre-deux", "entre deux battements"));

        // Le joueur du client se couche sur son lit, d'un vrai clic : repos, bonus, icônes.
        pas(0.3, "perche du médecin", mc -> serveur(mc, (serveur, joueur) -> {
            joueur.getInventory().setItem(0, new ItemStack(BuiltInRegistries.ITEM.get(
                    new ResourceLocation("hospitals", "iv_kit"))));
            joueur.inventoryMenu.broadcastChanges();
        }));
        pas(0.8, "devant ma perche", mc -> voir(mc, 1.5, 0.0, 2.2, 1.5, 0.7, 4.5));
        pas(0.3, "clic sur ma perche", SalleVisuels::clicDroit);
        pas(0.8, "devant mon lit", mc -> {
            mc.gui.getChat().clearMessages(false);
            voir(mc, 0.5, 0.0, 1.4, 0.5, 0.6, 3.5);
        });
        pas(0.8, "clic sur le lit", mc -> {
            verifier("main vide", mc.player.getMainHandItem().isEmpty(), mc.player.getMainHandItem().toString());
            clicDroit(mc);
        });
        quand("je suis allongé", mc -> LyingClient.isLying(mc.player), 6,
                mc -> verifier("F1 couché sur le lit", mc.player.getPose() == Pose.SLEEPING,
                        position(mc.player)));
        pas(2.0, "occupé", mc -> serveur(mc, (serveur, joueur) -> verifier("le lit connaît son patient",
                BedService.occupant(joueur.serverLevel(), ORIGINE[0].offset(MON_LIT))
                        .map(joueur.getUUID()::equals).orElse(false), "occupant")));
        pas(0.3, "regard", mc -> {
            mc.player.setXRot(20f);
            mc.player.setYRot(mc.player.getYRot());
        });
        capture("08-allonge-1ere-personne", "vue du patient : messages de repos et de bonus, icônes");
        pas(0.3, "3e personne", mc -> mc.options.setCameraType(CameraType.THIRD_PERSON_BACK));
        capture("09-allonge-3e-dos", "troisième personne, de dos");
        pas(0.3, "3e face", mc -> mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT));
        capture("10-allonge-3e-face", "troisième personne, de face");
        pas(0.3, "1re", mc -> mc.options.setCameraType(CameraType.FIRST_PERSON));
        pas(0.3, "inventaire", mc -> mc.setScreen(new InventoryScreen(mc.player)));
        capture("11-inventaire-effets", "effets Allongé, Sous surveillance, Sous perfusion");
        fenetre("petite", 640, 480);
        capture("12-petit-inventaire", "les effets à 320 x 240");
        pas(0.3, "fermer", mc -> mc.setScreen(null));
        capture("13-petit-hud", "HUD du patient à 320 x 240");
        fenetre("grande", 1280, 720);

        // La coupure : bonus retirés, repos continu.
        pas(0.5, "coupure", mc -> {
            mc.gui.getChat().clearMessages(false);
            coupe = true;
        });
        pas(2.5, "après la coupure", mc -> {
            verifier("coupure : plus de bonus, toujours couché", LyingClient.isLying(mc.player)
                    && !mc.player.hasEffect(HospitalRegistry.MONITORED.get())
                    && !mc.player.hasEffect(HospitalRegistry.PERFUSED.get()), "effets " + mc.player.getActiveEffects());
        });
        capture("14-coupure-allonge", "coupure vue du patient");
        fenetre("petite coupure", 640, 480);
        capture("15-petit-coupure", "coupure à 320 x 240");
        fenetre("grande coupure", 1280, 720);
        pas(0.3, "relève", mc -> mc.options.keyShift.setDown(true));
        quand("relevé", mc -> !LyingClient.isLying(mc.player), 6, mc -> mc.options.keyShift.setDown(false));
        pas(0.8, "voyants coupés", mc -> voir(mc, 5.6, 1.3, 1.6, 5.4, 0.8, 4.5));
        capture("16-coupure-voyants", "sans courant : voyants rouges");
        pas(0.3, "courant rendu", mc -> coupe = false);

        // Le kit repris avec son temps restant : infobulle.
        pas(2.5, "devant la perche", mc -> voir(mc, 4.5, 0.0, 2.2, 4.5, 0.7, 4.5));
        pas(0.5, "accroupi", mc -> mc.options.keyShift.setDown(true));
        pas(0.5, "reprise", SalleVisuels::clicDroit);
        pas(1.0, "kit repris", mc -> {
            mc.options.keyShift.setDown(false);
            ItemStack kit = mc.player.getInventory().items.stream().filter(PerfusionService::isKit).findFirst()
                    .orElse(ItemStack.EMPTY);
            String lignes = kit.isEmpty() ? "" : kit.getTooltipLines(mc.player,
                    net.minecraft.world.item.TooltipFlag.Default.NORMAL).stream()
                    .map(net.minecraft.network.chat.Component::getString).reduce("", (a, b) -> a + " | " + b);
            verifier("kit repris avec son temps", !kit.isEmpty() && lignes.contains("entamée"), lignes);
        });
        capture("17-kit-repris", "kit repris : message du temps restant");
    }
}
