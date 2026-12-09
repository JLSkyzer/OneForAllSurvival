package dev.oneforallsurvival.dev;

import dev.oneforallsurvival.bench.client.BenchClientState;
import dev.oneforallsurvival.bench.client.BenchStockScreen;
import dev.oneforallsurvival.bench.client.EngineerBenchScreen;
import dev.oneforallsurvival.medical.Diagnosis;
import dev.oneforallsurvival.medical.MedicalRegistry;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.Item;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientChatReceivedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * L'étape du lot M2 (tâche 8) sur le serveur dédié avec le pack : Dev, un vrai joueur désopé et citoyen, est mis à terre
 * par un joueur d'essai (coup de 1 000 points par le vrai chemin des dégâts) ; il rampe plus lentement que debout, se
 * déconnecte douze secondes et revient à terre avec le temps qu'il lui restait (le temps ne court pas hors ligne), puis
 * le garde-fou le relève (temps ramené à 5 s) : blessé, convalescent, sans sprint. Un vrai stéthoscope d'Hospitals lui
 * fait dire « respire » d'un figurant debout, « respire faiblement » du même à terre ; devenu médecin, il le relève avec
 * un défibrillateur qu'il a fabriqué à l'établi d'ingénieur et rechargé (accroupi sur une source). Le coup absurde de
 * {@code Float.MAX_VALUE} (limite connue) et l'araignée du fait F5 sont joués côté serveur. Étape seule
 * ({@code E2E_ATERRE_SEULE}) : Dev finit le premier passage à terre, la relance le relit à terre (état sauvé avec le
 * joueur) puis le garde-fou le relève.
 */
@Mod.EventBusSubscriber(modid = "oneforallsurvival", bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
final class E2eATerre {

    private static final Logger LOG = LogManager.getLogger("oneforallsurvival-e2e");
    private static final String FICHIER = "e2e-aterre.txt";
    private static final double DELAI = 25;
    private static final Pattern CLE_VALEUR = Pattern.compile("(\\w+)=([^\\s]+)");
    private static final Pattern REGLE = Pattern.compile("(true|false)\\s*$");
    private static final ResourceLocation DEFIB = new ResourceLocation("oneforallsurvival", "defibrillator");
    private static final ResourceLocation STETHOSCOPE = new ResourceLocation("hospitals", "stethoscope");
    private static final int Y_DALLE = 200;
    private static final int RAYON_DALLE = 12;

    private record Pas(String legende, Runnable action, BooleanSupplier pret, Supplier<String> echec, Supplier<String> succes,
            double delai, boolean critique) {}

    private static final List<Pas> PAS = new ArrayList<>();
    /** Les barres d'action reçues (texte traduit), les clés de la discussion reçues pendant l'étape. */
    private static final List<String> BARRES = new CopyOnWriteArrayList<>();
    private static volatile boolean actif;
    private static Minecraft mc;
    private static int index;
    private static boolean actionFaite;
    private static long debut;
    private static long derniereLecture;
    private static Map<String, String> lu = Map.of();
    /** Dernière lecture de l'état de chaque joueur (instant en ns, réponse) : au plus une par seconde et par joueur. */
    private static final Map<String, Object[]> ETATS = new java.util.HashMap<>();
    private static long chargeLueNs;
    private static String chargeLue = "x";
    private static String ecarts = "";
    private static BlockPos origine;
    private static String role = "ingenieur";
    private static String regen = "true";
    private static boolean seule;
    private static int restantAvant;
    private static double marche;
    private static double marcheTemoin;
    private static double[] depart = new double[2];
    private static int stockAvant;
    private static boolean sprintVu;

    private E2eATerre() {}

    // ================================================================================================
    // Déroulement
    // ================================================================================================

    /** Avance d'un pas ; vrai quand la séquence est finie. */
    static boolean avancer(Minecraft minecraft) {
        mc = minecraft;
        if (index >= PAS.size()) {
            actif = false;
            return true;
        }
        Pas pas = PAS.get(index);
        if (!actionFaite) {
            LOG.info("[e2e] pas : {}", pas.legende());
            pas.action().run();
            actionFaite = true;
            debut = System.nanoTime();
            return false;
        }
        if (pas.pret().getAsBoolean()) {
            if (pas.succes() != null) {
                E2eClient.pass(pas.succes().get());
            }
            index++;
            actionFaite = false;
        } else if (ecoule() > pas.delai()) {
            String detail = pas.legende() + " : " + pas.echec().get();
            if (pas.critique()) {
                // L'essai s'arrête : Dev est rendu opérateur pour que le rangement et /stop passent.
                rcon("op " + nom());
                E2eClient.fail(detail);
            } else {
                E2eClient.failSoft(detail);
                index++;
                actionFaite = false;
            }
        }
        return false;
    }

    private static double ecoule() {
        return (System.nanoTime() - debut) / 1e9;
    }

    private static void pas(String legende, Runnable action, BooleanSupplier pret, Supplier<String> echec, Supplier<String> succes) {
        PAS.add(new Pas(legende, action, pret, echec, succes, DELAI, false));
    }

    private static void pasCD(double delai, String legende, Runnable action, BooleanSupplier pret, Supplier<String> echec,
            Supplier<String> succes) {
        PAS.add(new Pas(legende, action, pret, echec, succes, delai, true));
    }

    private static void commencer(boolean etapeSeule) {
        PAS.clear();
        BARRES.clear();
        index = 0;
        actionFaite = false;
        seule = etapeSeule;
        actif = true;
    }

    @SubscribeEvent
    public static void onChat(ClientChatReceivedEvent event) {
        if (actif && event instanceof ClientChatReceivedEvent.System s && s.isOverlay()) {
            BARRES.add(event.getMessage().getString());
        }
    }

    // ================================================================================================
    // Aides
    // ================================================================================================

    private static String rcon(String commande) {
        return E2eReseau.rcon(commande);
    }

    private static String nom() {
        return mc.player.getGameProfile().getName();
    }

    private static boolean enJeu() {
        return mc.player != null && mc.level != null;
    }

    private static boolean aTerreVu() {
        return enJeu() && mc.player.hasEffect(MedicalRegistry.DOWNED.get());
    }

    private static boolean blesseVu() {
        return enJeu() && mc.player.hasEffect(MedicalRegistry.WOUNDED.get());
    }

    private static boolean convalescentVu() {
        return enJeu() && mc.player.hasEffect(MedicalRegistry.CONVALESCENT.get());
    }

    private static Map<String, String> lire(String reponse) {
        Map<String, String> out = new LinkedHashMap<>();
        Matcher m = CLE_VALEUR.matcher(reponse);
        while (m.find()) {
            out.put(m.group(1), m.group(2));
        }
        return out;
    }

    /** L'état d'un joueur lu par la console, au plus une fois par seconde quand un pas interroge à chaque tic. */
    @SuppressWarnings("unchecked")
    private static Map<String, String> etat(String joueur, boolean forcer) {
        long maintenant = System.nanoTime();
        Object[] ancien = ETATS.get(joueur);
        if (forcer || ancien == null || maintenant - (Long) ancien[0] > 1_000_000_000L) {
            ancien = new Object[] {maintenant, lire(rcon("e2eaterre etat " + joueur))};
            ETATS.put(joueur, ancien);
        }
        lu = (Map<String, String>) ancien[1];
        return lu;
    }

    /** La charge du premier défibrillateur de Dev, lue par la console au plus une fois par seconde. */
    private static String charge() {
        long maintenant = System.nanoTime();
        if (maintenant - chargeLueNs > 1_000_000_000L) {
            chargeLueNs = maintenant;
            chargeLue = lire(rcon("e2eaterre defib " + nom())).getOrDefault("charge", "x");
        }
        return chargeLue;
    }

    private static boolean conforme(Map<String, String> vu, Map<String, String> attendu) {
        List<String> e = TelephoneBilan.ecarts(vu, attendu);
        ecarts = String.join(" ; ", e) + " (lu : " + vu + ")";
        return e.isEmpty();
    }

    private static int entier(Map<String, String> m, String cle) {
        try {
            return Integer.parseInt(m.getOrDefault(cle, "-9"));
        } catch (NumberFormatException e) {
            return -9;
        }
    }

    /** Le vrai clic droit du jeu ({@code Minecraft.startUseItem}). */
    private static void clicDroit() {
        try {
            java.lang.reflect.Method m = Minecraft.class.getDeclaredMethod("startUseItem");
            m.setAccessible(true);
            m.invoke(mc);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private static boolean tenir(ResourceLocation id) {
        Item objet = ForgeRegistries.ITEMS.getValue(id);
        for (int i = 0; i < 9; i++) {
            if (mc.player.getInventory().getItem(i).is(objet)) {
                mc.player.getInventory().selected = i;
                return true;
            }
        }
        return false;
    }

    private static int compte(ResourceLocation id) {
        return mc.player.getInventory().countItem(ForgeRegistries.ITEMS.getValue(id));
    }

    /** Tourne Dev vers le joueur d'essai de ce nom (lacet et tangage) ; sa boîte doit se trouver dans la vue. */
    private static void regarder(String nomCible) {
        for (Player p : mc.level.players()) {
            if (p != mc.player && nomCible.equals(p.getGameProfile().getName())) {
                Vec3 d = p.getBoundingBox().getCenter().subtract(mc.player.getEyePosition());
                double h = Math.sqrt(d.x * d.x + d.z * d.z);
                mc.player.setYRot((float) (Math.toDegrees(Math.atan2(d.z, d.x)) - 90.0));
                mc.player.setXRot((float) -Math.toDegrees(Math.atan2(d.y, h)));
                mc.player.setYHeadRot(mc.player.getYRot());
                return;
            }
        }
    }

    private static boolean joueurVu(String nomCible) {
        for (Player p : mc.level.players()) {
            if (p != mc.player && nomCible.equals(p.getGameProfile().getName())) {
                return true;
            }
        }
        return false;
    }

    private static void noterDepart() {
        depart[0] = mc.player.getX();
        depart[1] = mc.player.getZ();
    }

    private static double parcouru() {
        return Math.hypot(mc.player.getX() - depart[0], mc.player.getZ() - depart[1]);
    }

    private static String fmt(double v) {
        return String.format(Locale.ROOT, "%.2f", v);
    }

    private static void poser(int dx, int dz, String bloc) {
        rcon("setblock " + (origine.getX() + dx) + " " + (Y_DALLE + 1) + " " + (origine.getZ() + dz) + " " + bloc);
    }

    private static void dalle(String bloc, int haut) {
        int x = origine.getX();
        int z = origine.getZ();
        rcon("fill " + (x - RAYON_DALLE) + " " + Y_DALLE + " " + (z - RAYON_DALLE) + " " + (x + RAYON_DALLE) + " " + Y_DALLE
                + " " + (z + RAYON_DALLE) + " " + bloc);
        rcon("fill " + (x - RAYON_DALLE) + " " + (Y_DALLE + 1) + " " + (z - RAYON_DALLE) + " " + (x + RAYON_DALLE) + " "
                + (Y_DALLE + haut) + " " + (z + RAYON_DALLE) + " minecraft:air");
    }

    private static void retourAuCentre() {
        rcon("tp " + nom() + " " + (origine.getX() + 0.5) + " " + (Y_DALLE + 1) + " " + (origine.getZ() + 0.5) + " 0 0");
    }

    private static Path fichier() {
        return mc.gameDirectory.toPath().resolve(FICHIER);
    }

    private static void ecrireFichier() {
        try {
            Files.writeString(fichier(), "role=" + role + "\nregen=" + regen + "\nx=" + origine.getX() + "\ny=" + origine.getY()
                    + "\nz=" + origine.getZ() + "\nrestant=" + restantAvant + "\n", StandardCharsets.UTF_8);
        } catch (IOException e) {
            LOG.error("[e2e] {} non ecrit", FICHIER, e);
        }
    }

    private static void lireFichier() {
        Properties p = new Properties();
        try {
            p.load(Files.newBufferedReader(fichier(), StandardCharsets.UTF_8));
        } catch (IOException e) {
            throw new IllegalStateException(FICHIER + " illisible : le premier passage de l'etape n'a pas ete joue", e);
        }
        role = p.getProperty("role", "ingenieur");
        regen = p.getProperty("regen", "true");
        restantAvant = Integer.parseInt(p.getProperty("restant", "0"));
        origine = new BlockPos(Integer.parseInt(p.getProperty("x")), Integer.parseInt(p.getProperty("y")),
                Integer.parseInt(p.getProperty("z")));
    }

    // ================================================================================================
    // Premier passage
    // ================================================================================================

    static void premierePhase(boolean etapeSeule) {
        commencer(etapeSeule);
        ETATS.clear();
        // 0. Le départ : une grande dalle, Dev sain au centre.
        pasCD(20, "aterre : depart", () -> {
            origine = mc.player.blockPosition();
            Map<String, String> avant = lire(rcon("e2esoins parties " + nom()));
            role = avant.getOrDefault("role", "ingenieur");
            Matcher m = REGLE.matcher(rcon("gamerule naturalRegeneration"));
            regen = m.find() ? m.group(1) : "true";
            LOG.info("[e2e] aterre : depart {} a {}, role {}, regeneration naturelle {}", avant, origine, role, regen);
            ecrireFichier();
            rcon("e2eaterre ranger");
            rcon("gamerule naturalRegeneration false");
            rcon("difficulty peaceful");
            dalle("minecraft:smooth_stone", 6);
            rcon("e2eaterre apaiser " + nom());
            rcon("effect clear " + nom());
            rcon("e2esoins soigner " + nom());
            rcon("gamemode survival " + nom());
            retourAuCentre();
        }, () -> ecoule() > 1.5 && mc.player.onGround() && Math.abs(mc.player.getY() - (Y_DALLE + 1)) < 0.6,
                () -> "y " + (enJeu() ? mc.player.getY() : -1) + ", au sol " + (enJeu() && mc.player.onGround()),
                () -> "Dev sain sur une dalle de 25 x 25 a y=" + Y_DALLE);

        // 1. Le défibrillateur à l'établi d'ingénieur (Dev opérateur et ingénieur : la protection du point d'apparition
        // ne bloque pas un opérateur).
        pasCD(20, "aterre : ingredients du defibrillateur", () -> {
            rcon("role set " + nom() + " ingenieur");
            rcon("clear " + nom() + " " + DEFIB);
            poser(3, 0, "oneforallsurvival:engineer_bench");
            for (String a : List.of("oneforallsurvival:battery_cell 1", "create:copper_sheet 2", "oneforallsurvival:aviation_wire 1",
                    "minecraft:redstone 1", "minecraft:white_wool 1")) {
                rcon("give " + nom() + " " + a);
            }
        }, () -> ecoule() > 1.5 && compte(new ResourceLocation("create", "copper_sheet")) >= 2
                && compte(new ResourceLocation("oneforallsurvival", "battery_cell")) >= 1
                && !mc.level.getBlockState(new BlockPos(origine.getX() + 3, Y_DALLE + 1, origine.getZ())).isAir(),
                () -> "plaques " + compte(new ResourceLocation("create", "copper_sheet")) + ", cellule "
                        + compte(new ResourceLocation("oneforallsurvival", "battery_cell")),
                () -> "etabli pose et ingredients recus (cellule, 2 plaques de cuivre, fil, redstone, laine)");
        pasCD(30, "aterre : ouvrir l'etabli", () -> {
            BlockPos banc = new BlockPos(origine.getX() + 3, Y_DALLE + 1, origine.getZ());
            mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND,
                    new BlockHitResult(Vec3.atCenterOf(banc), Direction.UP, banc, false));
        }, () -> mc.screen instanceof EngineerBenchScreen, () -> "ecran " + mc.screen,
                () -> "ecran de l'etabli ouvert par un vrai clic droit");
        pasCD(30, "aterre : commander le defibrillateur", () -> {
            stockAvant = BenchClientState.stockItems();
            EngineerBenchScreen ecran = (EngineerBenchScreen) mc.screen;
            boolean trouvee = ecran.selectById(DEFIB);
            ecran.setQuantity(1);
            ecran.order();
            LOG.info("[e2e] aterre : recette du defibrillateur selectionnee {} ; file {}", trouvee, BenchClientState.queue().size());
        }, () -> BenchClientState.stockItems() >= stockAvant + 1 || ecoule() > 25,
                () -> "stock " + BenchClientState.stockItems(),
                () -> "commande passee ; stock " + stockAvant + " -> " + BenchClientState.stockItems());
        pasCD(150, "aterre : attendre la fabrication", () -> {}, () -> BenchClientState.stockItems() >= stockAvant + 1,
                () -> "stock " + BenchClientState.stockItems() + " (avant " + stockAvant + ")",
                () -> "le defibrillateur est fabrique : stock " + stockAvant + " -> " + BenchClientState.stockItems());
        pasCD(20, "aterre : ouvrir le stock", () -> {
            EngineerBenchScreen ecran = (EngineerBenchScreen) mc.screen;
            int[] p = ecran.hoverPoint("stock");
            mc.screen.mouseClicked(p[0], p[1], 0);
        }, () -> mc.screen instanceof BenchStockScreen s && s.getMenu().totalStacks() >= 1, () -> "ecran " + mc.screen,
                () -> "stock de l'etabli ouvert");
        pasCD(20, "aterre : prendre le defibrillateur", () -> {
            BenchStockScreen s = (BenchStockScreen) mc.screen;
            for (int i = 0; i < s.getMenu().slots.size(); i++) {
                if (s.getMenu().slots.get(i).getItem().is(MedicalRegistry.DEFIBRILLATOR.get())) {
                    mc.gameMode.handleInventoryMouseClick(s.getMenu().containerId, i, 0, ClickType.QUICK_MOVE, mc.player);
                    return;
                }
            }
            LOG.error("[e2e] aterre : aucun defibrillateur dans le stock");
        }, () -> compte(DEFIB) == 1, () -> "defibrillateurs de Dev " + compte(DEFIB),
                () -> "defibrillateur pris au stock de l'etabli (fabrique par l'ingenieur Dev)");
        pas("aterre : fermer l'etabli", () -> mc.setScreen(null), () -> mc.screen == null, () -> "ecran " + mc.screen,
                () -> "etabli ferme");

        // 2. La recharge : accroupi sur une source, comme le poste à souder.
        pasCD(20, "aterre : defibrillateur vide sur la source", () -> {
            poser(3, 3, "oneforallsurvival:test_source");
            tenir(DEFIB);
            mc.options.keyShift.setDown(true);
        }, () -> ecoule() > 1.0 && mc.player.isShiftKeyDown() && charge().equals("0"),
                () -> "accroupi " + mc.player.isShiftKeyDown() + ", charge " + charge(),
                () -> "defibrillateur neuf : charge 0, Dev accroupi");
        pasCD(20, "aterre : recharge", () -> {
            BlockPos source = new BlockPos(origine.getX() + 3, Y_DALLE + 1, origine.getZ() + 3);
            mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND,
                    new BlockHitResult(Vec3.atCenterOf(source), Direction.UP, source, false));
        }, () -> ecoule() > 1.0 && charge().equals("3000"), () -> "charge " + charge(),
                () -> "defibrillateur recharge accroupi sur une source : charge 3000");
        pas("aterre : fin de la recharge", () -> {
            mc.options.keyShift.setDown(false);
            poser(3, 3, "minecraft:air");
            poser(3, 0, "minecraft:air");
        }, () -> true, () -> "", () -> "source et etabli retires");

        // 3. Dev sans droits, citoyen, debout : la marche de témoin.
        pasCD(15, "aterre : Dev desope, citoyen", () -> {
            rcon("deop " + nom());
            rcon("role set " + nom() + " citoyen");
            retourAuCentre();
        }, () -> ecoule() > 1.5 && !mc.player.hasPermissions(2)
                && conforme(etat(nom(), false), Map.of("role", "citoyen", "op", "false", "aterre", "false", "vivant", "true")),
                () -> "op client " + (enJeu() && mc.player.hasPermissions(2)) + " ; " + ecarts,
                () -> "Dev sans droits (desope par la console), citoyen, debout");
        pas("aterre : marche de temoin", () -> {
            noterDepart();
            mc.options.keyUp.setDown(true);
        }, () -> ecoule() > 2.0, () -> "", () -> "marche de 2 s debout");
        pas("aterre : marche de temoin lue", () -> {
            mc.options.keyUp.setDown(false);
            marcheTemoin = parcouru();
            retourAuCentre();
        }, () -> marcheTemoin > 2.0, () -> "le joueur debout n'avance que de " + fmt(marcheTemoin) + " bloc",
                () -> "temoin : debout, 2 s de marche = " + fmt(marcheTemoin) + " blocs");

        // 4. Le joueur d'essai frappe : à terre.
        pasCD(20, "aterre : l'agresseur frappe", () -> {
            lu = lire(rcon("e2eaterre frapper " + nom() + " 1000 1"));
            LOG.info("[e2e] aterre : apres le coup {}", lu);
        }, () -> ecoule() > 1.5 && aTerreVu() && mc.player.getPose() == Pose.SWIMMING
                && conforme(etat(nom(), false), Map.of("aterre", "true", "vivant", "true", "effet", "true", "pose", "SWIMMING",
                        "role", "citoyen", "op", "false")) && entier(lu, "restant") > 5000,
                () -> "effet vu " + aTerreVu() + ", pose " + (enJeu() ? mc.player.getPose() : null) + " ; " + ecarts,
                () -> "coup mortel d'un joueur : Dev vivant, a terre, couche (pose SWIMMING), effet vu du client ; temps restant "
                        + entier(lu, "restant") + " tics");
        pas("aterre : ramper", () -> {
            noterDepart();
            mc.options.keyUp.setDown(true);
        }, () -> ecoule() > 2.0, () -> "", () -> "marche de 2 s a terre");
        pas("aterre : ramper lu", () -> {
            mc.options.keyUp.setDown(false);
            marche = parcouru();
            retourAuCentre();
        }, () -> marche > 0.05 && marche < marcheTemoin * 0.6,
                () -> "a terre " + fmt(marche) + " bloc contre " + fmt(marcheTemoin) + " debout",
                () -> "a terre Dev rampe : " + fmt(marche) + " bloc en 2 s contre " + fmt(marcheTemoin) + " debout");

        // 5. Déconnexion à terre, douze secondes hors ligne, retour : le temps n'a pas couru.
        pasCD(30, "aterre : deconnexion a terre", () -> {
            restantAvant = entier(etat(nom(), true), "restant");
            LOG.info("[e2e] aterre : deconnexion de Dev a terre, il lui reste {} tics", restantAvant);
            mc.level.disconnect();
            mc.clearLevel();
            mc.setScreen(new TitleScreen());
        }, () -> mc.getOverlay() == null && mc.level == null && mc.screen instanceof TitleScreen && ecoule() > 12,
                () -> "titre jamais atteint, ecran " + mc.screen, () -> "Dev a terre se deconnecte et reste douze secondes hors ligne");
        pasCD(120, "aterre : reconnexion", () -> {
            LOG.info("[e2e] aterre : reconnexion a {}", E2eClient.hote());
            ConnectScreen.startConnecting(mc.screen, mc, ServerAddress.parseString(E2eClient.hote()),
                    new ServerData("e2e", E2eClient.hote(), false), false);
        }, () -> enJeu() && ecoule() > 3 && aTerreVu() && conforme(etat(nom(), false), Map.of("aterre", "true", "effet", "true",
                "vivant", "true", "op", "false")) && entier(lu, "restant") <= restantAvant
                && restantAvant - entier(lu, "restant") < 160,
                () -> "ecran " + mc.screen + ", a terre vu " + aTerreVu() + ", avant " + restantAvant + " ; " + ecarts,
                () -> "Dev revient a terre : il restait " + restantAvant + " tics, il en reste " + entier(lu, "restant")
                        + " apres douze secondes hors ligne (le temps ne court pas hors ligne)");
        pas("aterre : effet vu de duree comparable", () -> {}, () -> {
            var e = mc.player.getEffect(MedicalRegistry.DOWNED.get());
            return e != null && Math.abs(e.getDuration() - entier(etat(nom(), false), "restant")) < 100;
        }, () -> "duree client " + (enJeu() && mc.player.getEffect(MedicalRegistry.DOWNED.get()) != null
                ? mc.player.getEffect(MedicalRegistry.DOWNED.get()).getDuration() : -1) + ", serveur " + entier(lu, "restant"),
                () -> "la duree de l'effet vu du client suit le temps restant du serveur");

        if (etapeSeule) {
            // Dev reste à terre : la relance du serveur le relit. Le temps restant est noté avant l'arrêt.
            pasCD(10, "aterre : Dev a terre rendu operateur pour l'arret", () -> {
                restantAvant = entier(etat(nom(), true), "restant");
                ecrireFichier();
                rcon("op " + nom());
            }, () -> mc.player.hasPermissions(2), () -> "toujours sans droits",
                    () -> "Dev a terre (il reste " + restantAvant + " tics) rendu operateur pour l'arret du serveur");
            return;
        }
        suite();
        sortie("aterre : Dev soigne et rendu a son role");
    }

    /** Le garde-fou, le stéthoscope, le défibrillateur, le coup absurde et l'araignée (Dev revenu à terre). */
    private static void suite() {
        // 6. Le garde-fou : le temps est ramené à 5 s.
        pasCD(40, "aterre : garde-fou", () -> {
            lu = lire(rcon("e2eaterre reste " + nom() + " 100"));
            LOG.info("[e2e] aterre : temps ramene a 100 tics {}", lu);
        }, () -> ecoule() > 1.0 && !aTerreVu() && convalescentVu() && conforme(etat(nom(), false), Map.of("aterre", "false",
                "vivant", "true", "convalescent", "true", "blesse", "true", "pose", "aucune", "op", "false")),
                () -> "a terre vu " + aTerreVu() + ", convalescent vu " + convalescentVu() + " ; " + ecarts,
                () -> "garde-fou : Dev releve seul, vivant, blesse et convalescent (" + entier(lu, "convalescence")
                        + " tics), plus a terre, plus couche ; le serveur et le client en conviennent");
        pas("aterre : convalescent, sprint", () -> {
            retourAuCentre();
            noterDepart();
            mc.options.keyUp.setDown(true);
            mc.options.keySprint.setDown(true);
        }, () -> ecoule() > 2.0, () -> "", () -> "marche et sprint maintenus 2 s");
        pas("aterre : convalescent, sprint lu", () -> {
            boolean sprint = mc.player.isSprinting();
            mc.options.keyUp.setDown(false);
            mc.options.keySprint.setDown(false);
            LOG.info("[e2e] aterre : releve, 2 s de marche + sprint : {} bloc, sprint {}", fmt(parcouru()), sprint);
            sprintVu = sprint;
        }, () -> !sprintVu, () -> "le joueur convalescent sprinte",
                () -> "releve, convalescent : le sprint est coupe (" + fmt(parcouru()) + " bloc en 2 s)");

        // 7. Le vrai stéthoscope d'Hospitals, citoyen puis médecin sur un figurant.
        pasCD(20, "aterre : figurant et stethoscope", () -> {
            retourAuCentre();
            rcon("e2eaterre figurant Patient " + (origine.getX() + 0.5) + " " + (Y_DALLE + 1) + " " + (origine.getZ() + 2.5)
                    + " false");
            rcon("clear " + nom() + " " + STETHOSCOPE);
            rcon("give " + nom() + " " + STETHOSCOPE + " 1");
        }, () -> ecoule() > 2.0 && joueurVu("Patient") && compte(STETHOSCOPE) == 1, () -> "figurant vu " + joueurVu("Patient")
                + ", stethoscopes " + compte(STETHOSCOPE),
                () -> "un vrai stethoscope d'Hospitals en main de Dev (citoyen), un figurant debout a deux blocs");
        pas("aterre : stethoscope sur un figurant debout", () -> {
            BARRES.clear();
            tenir(STETHOSCOPE);
            mc.options.keyShift.setDown(false);
            regarder("Patient");
        }, () -> ecoule() > 0.8, () -> "", () -> "Dev vise le figurant");
        pas("aterre : clic stethoscope (debout)", E2eATerre::clicDroit, () -> {
            String respire = Component.translatable(Diagnosis.KEY_BREATHES).getString();
            String faible = Component.translatable(Diagnosis.KEY_BREATHES_FAINTLY).getString();
            return BARRES.stream().anyMatch(b -> b.contains(respire) && !b.contains(faible));
        }, () -> "stethoscope sur un joueur debout : barre d'action " + BARRES,
                () -> "vrai clic du stethoscope sur un joueur debout, citoyen : « " + BARRES.get(BARRES.size() - 1) + " »");
        pas("aterre : le figurant tombe", () -> {
            BARRES.clear();
            rcon("e2eaterre frapper Patient 1000 1");
            etat("Patient", true);
        }, () -> ecoule() > 1.0 && conforme(etat("Patient", false), Map.of("aterre", "true", "vivant", "true")),
                () -> ecarts, () -> "le figurant est a terre (coup d'un joueur d'essai)");
        pas("aterre : Dev vise le figurant a terre", () -> regarder("Patient"), () -> ecoule() > 0.8, () -> "",
                () -> "Dev vise le figurant a terre");
        pas("aterre : clic stethoscope (a terre)", E2eATerre::clicDroit, () -> {
            String faible = Component.translatable(Diagnosis.KEY_BREATHES_FAINTLY).getString();
            return BARRES.stream().anyMatch(b -> b.contains(faible));
        }, () -> "stethoscope sur un joueur a terre : barre d'action " + BARRES,
                () -> "vrai clic du stethoscope sur un joueur a terre, citoyen : « " + BARRES.get(BARRES.size() - 1) + " »");

        // 8. Dev médecin relève le figurant au défibrillateur fabriqué et rechargé.
        pasCD(30, "aterre : defibrillateur sur le figurant", () -> {
            rcon("role set " + nom() + " medecin");
            tenir(DEFIB);
            regarder("Patient");
        }, () -> ecoule() > 1.2 && conforme(etat(nom(), false), Map.of("role", "medecin")), () -> ecarts,
                () -> "Dev medecin, defibrillateur en main, face au figurant a terre");
        pas("aterre : choc", () -> {
            regarder("Patient");
            clicDroit();
        }, () -> ecoule() > 0.1, () -> "", () -> "vrai clic droit au defibrillateur (geste d'une seconde)");
        pasCD(20, "aterre : figurant releve", () -> {}, () -> ecoule() > 0.5 && conforme(etat("Patient", false),
                Map.of("aterre", "false", "vivant", "true", "convalescent", "true"))
                && charge().equals("2000"), () -> ecarts + " ; charge " + charge(),
                () -> "le figurant est releve au defibrillateur, convalescent ; la charge passe de 3000 a 2000");

        // 9. Le coup absurde (limite connue de First Aid, fait F1) et l'araignée (fait F5).
        pas("aterre : coup absurde", () -> {
            rcon("e2eaterre figurant Absurde " + (origine.getX() + 6.5) + " " + (Y_DALLE + 1) + " " + (origine.getZ() + 0.5)
                    + " false");
            lu = lire(rcon("e2eaterre frapper Absurde 340282350000000000000000000000000000000 1"));
        }, () -> ecoule() > 0.5, () -> "", () -> {
            boolean vivant = "true".equals(lu.get("vivant"));
            return "coup de Float.MAX_VALUE d'un joueur : " + (vivant ? "le joueur survit (la limite de First Aid ne se voit pas ici)"
                    : "le joueur meurt (limite connue de First Aid, fait F1)") + " ; " + lu;
        });
        pasCD(120, "aterre : araignee, temoin", () -> {
            rcon("difficulty easy");
            lu = lire(rcon("e2eaterre araignee " + (origine.getX() + 14) + " " + (Y_DALLE + 20) + " " + origine.getZ()));
        }, () -> {
            if (System.nanoTime() - derniereLecture < 1_000_000_000L) {
                return false;
            }
            derniereLecture = System.nanoTime();
            lu = lire(rcon("e2eaterre araignee_etat"));
            return entier(lu, "cibleAvant") > 20;
        }, () -> "l'araignee ne prend jamais le figurant pour cible en 120 s : " + lu,
                () -> "temoin : l'araignee dans le noir prend le figurant debout pour cible (" + entier(lu, "cibleAvant")
                        + " tics) ; il perd " + lu.get("pertesAvant") + " point(s)");
        pas("aterre : araignee, le figurant tombe", () -> lu = lire(rcon("e2eaterre araignee_aterre")),
                () -> ecoule() > 25, () -> "", () -> "le figurant tombe a terre devant l'araignee, 25 s de plus");
        pasCD(10, "aterre : araignee, lecture", () -> lu = lire(rcon("e2eaterre araignee_etat")),
                () -> "true".equals(lu.get("aTerre")) && entier(lu, "cibleApres") == 0 && entier(lu, "pertesApres") == 0,
                () -> "relevé de l'araignee : " + lu,
                () -> "araignee : le figurant a terre n'est plus sa cible (0 tic) et ne perd rien (0) pendant 25 s ; " + lu);
        pas("aterre : rangement des figurants", () -> {
            rcon("e2eaterre ranger");
            rcon("difficulty peaceful");
        }, () -> true, () -> "", () -> "figurants partis, araignee retiree, monde remis paisible");
    }

    /** Dev soigné, rendu à son rôle et opérateur, ramené à l'origine ; la dalle et la règle de régénération remises. */
    private static void sortie(String legende) {
        pasCD(20, legende, () -> {
            rcon("e2eaterre ranger");
            rcon("e2esoins soigner " + nom());
            rcon("e2eaterre apaiser " + nom());
            rcon("effect clear " + nom());
            rcon("role set " + nom() + " " + role);
            rcon("gamerule naturalRegeneration " + regen);
            rcon("clear " + nom() + " " + DEFIB);
            rcon("clear " + nom() + " " + STETHOSCOPE);
            rcon("op " + nom());
            rcon("tp " + nom() + " " + (origine.getX() + 0.5) + " " + (origine.getY()) + " " + (origine.getZ() + 0.5));
            dalle("minecraft:air", 6);
        }, () -> ecoule() > 1.0 && mc.player.hasPermissions(2) && !aTerreVu() && !blesseVu() && !convalescentVu()
                && conforme(etat(nom(), false), Map.of("aterre", "false", "blesse", "false", "role", role, "op", "true")),
                () -> "op " + (enJeu() && mc.player.hasPermissions(2)) + ", a terre vu " + aTerreVu() + ", blesse vu " + blesseVu()
                        + ", convalescent vu " + convalescentVu() + " ; " + ecarts + " ; relu : " + etat(nom(), true),
                () -> "Dev soigne, rendu " + role + " et operateur, ramene a son point de depart, dalle retiree");
    }

    // ================================================================================================
    // Relance (étape seule)
    // ================================================================================================

    static void relance() {
        commencer(true);
        pasCD(60, "aterre : toujours a terre apres la relance du serveur", () -> {
            lireFichier();
            LOG.info("[e2e] aterre : relance, role d'origine {}, origine {}, il restait {} tics", role, origine, restantAvant);
        }, () -> enJeu() && ecoule() > 2 && aTerreVu() && conforme(etat(nom(), false), Map.of("aterre", "true", "effet", "true",
                "vivant", "true", "role", "citoyen", "pose", "SWIMMING")) && entier(lu, "restant") > 0
                && entier(lu, "restant") <= restantAvant && restantAvant - entier(lu, "restant") < 400,
                () -> "a terre vu " + aTerreVu() + ", avant " + restantAvant + " ; " + ecarts,
                () -> "apres la relance du serveur, Dev est toujours a terre : effet vu du client, couche ; il restait "
                        + restantAvant + " tics, il en reste " + entier(lu, "restant"));
        pasCD(40, "aterre : garde-fou apres la relance", () -> {
            lu = lire(rcon("e2eaterre reste " + nom() + " 100"));
        }, () -> ecoule() > 1.0 && !aTerreVu() && convalescentVu() && conforme(etat(nom(), false), Map.of("aterre", "false",
                "vivant", "true", "convalescent", "true", "blesse", "true", "pose", "aucune")),
                () -> "a terre vu " + aTerreVu() + ", convalescent vu " + convalescentVu() + " ; " + ecarts,
                () -> "garde-fou apres la relance : Dev releve seul, blesse et convalescent");
        sortie("aterre : Dev soigne et rendu a son role apres la relance");
    }

    /** Après un échec en cours d'étape : Dev rendu opérateur, soigné et à son rôle (la suite de l'essai en dépend). */
    static void rangerAvantArret(Minecraft minecraft) {
        if (origine == null || index >= PAS.size() || minecraft.player == null) {
            return;
        }
        mc = minecraft;
        actif = false;
        mc.options.keyUp.setDown(false);
        mc.options.keySprint.setDown(false);
        mc.options.keyShift.setDown(false);
        if (seule) {
            rcon("op " + nom());
            rcon("e2eaterre ranger");
            return;
        }
        rcon("e2eaterre ranger");
        rcon("difficulty peaceful");
        rcon("e2esoins soigner " + nom());
        rcon("e2eaterre apaiser " + nom());
            rcon("effect clear " + nom());
        rcon("role set " + nom() + " " + role);
        rcon("gamerule naturalRegeneration " + regen);
        rcon("op " + nom());
        dalle("minecraft:air", 6);
    }
}
