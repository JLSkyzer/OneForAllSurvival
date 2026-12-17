package dev.oneforallsurvival.dev;

import com.mojang.blaze3d.platform.NativeImage;
import dev.oneforallsurvival.economy.CoinMath;
import dev.oneforallsurvival.phone.PhoneRegistry;
import dev.oneforallsurvival.phone.net.OperatorActionPacket.Action;
import dev.oneforallsurvival.phone.net.OperatorView;
import dev.oneforallsurvival.phone.net.PhoneBillingRules;
import dev.oneforallsurvival.phone.net.client.OperatorPanelLayout;
import dev.oneforallsurvival.phone.net.client.OperatorPanelScreen;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.annotation.Nullable;
import javax.imageio.ImageIO;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.lwjgl.glfw.GLFW;

/**
 * Étape « téléphone » de {@link E2eClient} (lot T2, tâche 13 ; développement seulement, jamais empaquetée) : le réseau
 * téléphonique vu par un vrai client contre un serveur dédié avec le pack complet.
 *
 * <p><b>Ordre.</b> Au premier passage, juste avant l'étape du trésor (E3) : elle note le tarif du lendemain avant que le
 * trésor n'avance l'horloge de l'économie de deux minuits, qui le font entrer en vigueur au démarrage de la relance. À la
 * relance, après l'électricité (E6) et avant les quêtes, qui restent les dernières. Ses joueurs simulés
 * ({@code Fondatrice}, {@code Usager}, {@code Voisin}) entrent sans somme de départ ; elle ne prend pas {@code Abonne},
 * dont l'étape de l'électricité attend la première entrée (leçon du 2026-11-15). Les seules pièces créées sont les 100
 * cuivres que {@code Photographe} reçoit pour ses achats à l'App Store ({@link E2eEcosysteme}, lot T5), au premier
 * passage seulement.
 *
 * <p><b>Aire</b> à part, close, couverte, éclairée, loin du départ : la boîte A (Mairie, l'allée de Dev) et la boîte B
 * (Lagon), chaque antenne sur la première colonne de son chunk, Lagon à 48 blocs (un autre chunk). Dev (ingénieur, survie,
 * non opérateur) pose Mairie d'un vrai clic, la nomme et règle tout au panneau par de vrais clics ; la console bâtit,
 * alimente et fait jouer les joueurs simulés ({@link E2eTelephoneServeur}).
 */
final class E2eTelephone {

    private static final Logger LOG = LogManager.getLogger("oneforallsurvival-e2e");
    private static final String FICHIER = "e2e-telephone.txt";
    private static final String CAPTURES = "captures-t2";
    private static final double DELAI = 25;
    private static final int Y_AIRE = 150;
    static final String MAIRIE = "Mairie";
    private static final String LAGON = "Lagon";
    private static final String FONDATRICE = "Fondatrice";
    static final String USAGER = "Usager";
    private static final String VOISIN = "Voisin";
    private static final long TARIF = 7;
    private static final String OUTIL = "oneforallsurvival:maintenance_tool";
    private static final String ANTENNE = "oneforallsurvival:antenna";
    private static final String PANNEAU = "message.oneforallsurvival.operator_panel.";
    private static final Pattern CLE_VALEUR = Pattern.compile("(\\w+)=(\\[[^\\]]*\\]|\\{[^}]*\\}|[^ ]+)");

    private record Pas(String legende, Runnable action, BooleanSupplier pret, Supplier<String> echec, Supplier<String> succes,
            double delai) {}

    private static final List<Pas> PAS = new ArrayList<>();
    private static int index;
    private static boolean actionFaite;
    private static long debut;

    static Minecraft mc;
    private static BlockPos depart;
    private static BlockPos o;
    private static boolean airePrete;
    private static final List<String> CHAT = new ArrayList<>();

    private static String reponse = "";
    private static List<String> casesAvant = List.of();
    private static int tenueAvant;
    private static long porteAvant;
    private static String difficulteAvant = "peaceful";
    private static String naissancesAvant = "true";
    private static String roleDevAvant = "citoyen";
    private static String maireAvant = "aucun";
    /** La seconde main de Dev était vide au départ : l'étape y met l'outil de maintenance, elle la vide en sortant. */
    private static boolean secondeMainAvant;
    /**
     * Vrai du départ de Dev vers l'aire (spectateur) jusqu'à son retour : un échec dans cet intervalle laisse son mode,
     * ses droits et les règles du monde à rendre ({@link #rangerAvantArret}).
     */
    private static boolean enCours;
    private static int chatAvant;
    private static int cartesAvant;
    private static String idDemandeUsager = "";
    private static String idDemandeVoisin = "";
    private static String idAnonyme = "";
    private static String idM2 = "";
    private static String idM = "";
    private static long fondee;
    private static int largeurAvant;
    private static int hauteurAvant;
    private static int echelleAvant;
    static final Map<String, String> VU = new LinkedHashMap<>();

    private E2eTelephone() {}

    static String legende() {
        return index < PAS.size() ? PAS.get(index).legende() : "Fin de l'étape du téléphone";
    }

    static void recevoir(Component message) {
        cles(message, CHAT);
    }

    private static void cles(Component c, List<String> out) {
        if (c.getContents() instanceof TranslatableContents t) {
            out.add(t.getKey());
            for (Object arg : t.getArgs()) {
                if (arg instanceof Component inner) {
                    cles(inner, out);
                }
            }
        }
        for (Component enfant : c.getSiblings()) {
            cles(enfant, out);
        }
    }

    // ================================================================================================
    // Disposition : boîte A, intérieur (0, 0, 0) à (14, 3, 8) ; boîte B, intérieur (48, 0, 0) à (54, 3, 8)
    // ================================================================================================

    static BlockPos p(int dx, int dy, int dz) {
        return o.offset(dx, dy, dz);
    }

    static BlockPos mairie() {
        return p(2, 0, 4);
    }

    /**
     * La source de Mairie, à deux blocs de l'antenne vers +x (un bloc d'air entre elles, même chunk : l'origine est
     * alignée en x et en z, et le pas qui la choisit le vérifie) : elle ne la touche
     * pas, l'antenne ne reçoit que par le fil (revue de la tâche 13, C1 : collée, elle la remplissait directement).
     */
    private static BlockPos sourceMairie() {
        return p(4, 0, 2);
    }

    private static BlockPos mairie2() {
        return p(5, 0, 1);
    }

    private static BlockPos lagon() {
        return p(50, 0, 4);
    }

    private static BlockPos sourceLagon() {
        return p(50, 0, 3);
    }

    static BlockPos alleeA() {
        return p(5, 0, 4);
    }

    private static BlockPos alleeB() {
        return p(53, 0, 4);
    }

    // ================================================================================================
    // Déroulement (même mécanique que les étapes des quêtes, du trésor et de l'électricité)
    // ================================================================================================

    static boolean avancer(Minecraft minecraft) {
        mc = minecraft;
        if (index >= PAS.size()) {
            return true;
        }
        if (airePrete && (mc.player.isDeadOrDying() || mc.player.getY() < o.getY() - 3)) {
            E2eClient.fail("le joueur est mort ou tombe dans le vide : vie " + mc.player.getHealth() + ", position " + mc.player.position()
                    + ", pas " + legende());
            return false;
        }
        Pas pas = PAS.get(index);
        if (!actionFaite) {
            LOG.info("[e2e] pas : {}", pas.legende());
            try {
                pas.action().run();
            } catch (RuntimeException e) {
                LOG.error("[e2e] exception dans l'action : {}", pas.legende(), e);
                E2eClient.fail(pas.legende() + " : " + e.getMessage());
                return false;
            }
            actionFaite = true;
            debut = System.nanoTime();
            return false;
        }
        boolean pret;
        try {
            pret = pas.pret().getAsBoolean();
        } catch (RuntimeException e) {
            pret = false;
            if (ecoule() > pas.delai()) {
                LOG.error("[e2e] exception en attendant : {}", pas.legende(), e);
            }
        }
        if (pret) {
            if (pas.succes() != null) {
                String texte;
                try {
                    texte = pas.succes().get();
                } catch (RuntimeException e) {
                    LOG.error("[e2e] controle en echec : {}", pas.legende(), e);
                    E2eClient.fail(pas.legende() + " : " + e.getMessage());
                    return false;
                }
                E2eClient.pass(texte);
            }
            index++;
            actionFaite = false;
        } else if (ecoule() > pas.delai()) {
            String detail;
            try {
                detail = pas.echec().get();
            } catch (RuntimeException e) {
                detail = "(" + e + ")";
            }
            E2eClient.fail(pas.legende() + " : " + detail);
        }
        return false;
    }

    static double ecoule() {
        return (System.nanoTime() - debut) / 1e9;
    }

    static void pas(String legende, Runnable action, BooleanSupplier pret, Supplier<String> echec, Supplier<String> succes) {
        PAS.add(new Pas(legende, action, pret, echec, succes, DELAI));
    }

    static void pasD(double delai, String legende, Runnable action, BooleanSupplier pret, Supplier<String> echec,
            Supplier<String> succes) {
        PAS.add(new Pas(legende, action, pret, echec, succes, delai));
    }

    // ================================================================================================
    // Outils
    // ================================================================================================

    private static String nom() {
        return mc.player.getGameProfile().getName();
    }

    static String xyz(BlockPos p) {
        return p.getX() + " " + p.getY() + " " + p.getZ();
    }

    private static String court(BlockPos p) {
        return p.getX() + "," + p.getY() + "," + p.getZ();
    }

    private static boolean operateur() {
        return mc.player.hasPermissions(2);
    }

    static String rcon(String commandeConsole) {
        return E2eReseau.rcon(commandeConsole);
    }

    static Map<String, String> lire(String texte) {
        Map<String, String> out = new LinkedHashMap<>();
        Matcher m = CLE_VALEUR.matcher(texte);
        while (m.find()) {
            out.put(m.group(1), m.group(2));
        }
        return out;
    }

    private static String sansCrochets(String s) {
        return s != null && s.length() >= 2 && (s.startsWith("[") || s.startsWith("{")) ? s.substring(1, s.length() - 1) : s;
    }

    static List<String> liste(String s) {
        List<String> out = new ArrayList<>();
        for (String x : sansCrochets(s == null ? "" : s).split(";")) {
            if (!x.isBlank()) {
                out.add(x);
            }
        }
        return out;
    }

    static long num(Map<String, String> m, String cle) {
        String v = m.get(cle);
        if (v == null) {
            throw new IllegalStateException("cle " + cle + " absente de " + m);
        }
        return Long.parseLong(v);
    }

    static String sans(String reponseRcon) {
        return reponseRcon.replace(" FIN_E2E", "").trim();
    }

    private static Map<String, String> operateurLu(String op) {
        return lire(rcon("e2etel operateur " + op));
    }

    private static Map<String, String> antenneLue(BlockPos pos) {
        return lire(rcon("e2etel antenne " + xyz(pos)));
    }

    static Map<String, String> etatDe(String qui) {
        return lire(rcon("e2etel etat " + qui));
    }

    /** Les antennes d'un opérateur lu : position → [en service, détail, FE du jour, principale]. */
    private static Map<String, String[]> antennesDe(Map<String, String> op) {
        Map<String, String[]> out = new LinkedHashMap<>();
        for (String a : liste(op.get("antennes"))) {
            String[] t = a.split(":");
            out.put(t[0], new String[] {t[1], t[2], t[3], t[4]});
        }
        return out;
    }

    private static Path fichier() {
        return Minecraft.getInstance().gameDirectory.toPath().resolve(FICHIER);
    }

    static Map<String, String> lireFichier() {
        Map<String, String> lu = new LinkedHashMap<>();
        try {
            for (String l : Files.readAllLines(fichier(), StandardCharsets.UTF_8)) {
                int i = l.indexOf('=');
                if (i > 0) {
                    lu.put(l.substring(0, i), l.substring(i + 1));
                }
            }
        } catch (IOException e) {
            throw new IllegalStateException("premiere phase absente : " + fichier(), e);
        }
        return lu;
    }

    private static BlockPos position(String xyz) {
        String[] t = xyz.split(" ");
        return new BlockPos(Integer.parseInt(t[0]), Integer.parseInt(t[1]), Integer.parseInt(t[2]));
    }

    static boolean pres(BlockPos bloc) {
        return Math.abs(mc.player.getX() - (bloc.getX() + 0.5)) < 1.0 && Math.abs(mc.player.getZ() - (bloc.getZ() + 0.5)) < 1.0
                && Math.abs(mc.player.getY() - bloc.getY()) < 2.5;
    }

    static void placerJoueur(BlockPos bloc, float yaw, float pitch) {
        rcon("tp " + nom() + " " + (bloc.getX() + 0.5) + " " + bloc.getY() + " " + (bloc.getZ() + 0.5) + " " + yaw + " " + pitch);
    }

    private static String tr(String cle, Object... args) {
        return Component.translatable(cle, args).getString();
    }

    private static String fmt(long cuivres) {
        return CoinMath.format(cuivres).getString();
    }

    private static long valeurPortee() {
        long n = 0;
        for (ItemStack s : mc.player.getInventory().items) {
            n += CoinMath.valueOf(s) + dev.oneforallsurvival.economy.Purse.total(s);
        }
        return n + CoinMath.valueOf(mc.player.getOffhandItem());
    }

    private static List<String> cases() {
        List<String> out = new ArrayList<>();
        for (int i = 0; i < 36; i++) {
            ItemStack s = mc.player.getInventory().getItem(i);
            boolean argent = CoinMath.valueOf(s) > 0 || s.getItem() instanceof dev.oneforallsurvival.economy.PurseItem;
            out.add(s.isEmpty() || argent ? "" : BuiltInRegistries.ITEM.getKey(s.getItem()) + "x" + s.getCount());
        }
        return out;
    }

    /** Retire case par case ce que l'étape a mis dans une case vide au départ, et rend la case tenue (leçon du 2026-11-19). */
    private static String rangerInventaire() {
        List<String> maintenant = cases();
        List<String> retires = new ArrayList<>();
        for (int i = 0; i < 36 && i < casesAvant.size(); i++) {
            if (casesAvant.get(i).isEmpty() && !maintenant.get(i).isEmpty()) {
                rcon("item replace entity " + nom() + " container." + i + " with minecraft:air");
                retires.add(maintenant.get(i) + " (case " + i + ")");
            }
        }
        mc.player.getInventory().selected = tenueAvant;
        return String.join(", ", retires);
    }

    private static int fente(Predicate<ItemStack> voulu) {
        for (int i = 0; i < 9; i++) {
            if (voulu.test(mc.player.getInventory().getItem(i))) {
                return i;
            }
        }
        for (int i = 9; i < 36; i++) {
            if (voulu.test(mc.player.getInventory().getItem(i))) {
                int cible = 8;
                for (int h = 8; h >= 0; h--) {
                    if (mc.player.getInventory().getItem(h).isEmpty()) {
                        cible = h;
                        break;
                    }
                }
                mc.gameMode.handleInventoryMouseClick(mc.player.inventoryMenu.containerId, i, cible, ClickType.SWAP, mc.player);
                return voulu.test(mc.player.getInventory().getItem(cible)) ? cible : -1;
            }
        }
        return -1;
    }

    private static void tenir(String id) {
        int f = fente(s -> BuiltInRegistries.ITEM.getKey(s.getItem()).toString().equals(id));
        if (f < 0) {
            throw new IllegalStateException(id + " absent de l'inventaire");
        }
        mc.player.getInventory().selected = f;
    }

    private static void tenirVide() {
        for (int i = 8; i >= 0; i--) {
            if (mc.player.getInventory().getItem(i).isEmpty()) {
                mc.player.getInventory().selected = i;
                return;
            }
        }
        for (int i = 9; i < 36; i++) {
            if (mc.player.getInventory().getItem(i).isEmpty()) {
                mc.gameMode.handleInventoryMouseClick(mc.player.inventoryMenu.containerId, i, 8, ClickType.SWAP, mc.player);
                mc.player.getInventory().selected = 8;
                return;
            }
        }
        throw new IllegalStateException("aucune case libre dans l'inventaire");
    }

    private static int compter(String id) {
        int n = 0;
        for (ItemStack s : mc.player.getInventory().items) {
            if (!s.isEmpty() && BuiltInRegistries.ITEM.getKey(s.getItem()).toString().equals(id)) {
                n += s.getCount();
            }
        }
        return n;
    }

    private static void clic(BlockPos pos, Direction face) {
        Vec3 point = Vec3.atCenterOf(pos).add(face.getStepX() * 0.5, face.getStepY() * 0.5, face.getStepZ() * 0.5);
        var res = mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND, new BlockHitResult(point, face, pos, false));
        LOG.info("[e2e] clic droit en {} face {}, main {}, seconde main {} : {}", pos, face, mc.player.getMainHandItem(),
                mc.player.getOffhandItem(), res);
    }

    static void fermer() {
        if (mc.screen instanceof OperatorPanelScreen s) {
            s.onClose();
        }
        if (mc.player.containerMenu != mc.player.inventoryMenu) {
            mc.player.closeContainer();
        }
        mc.setScreen(null);
    }

    private static boolean chunksPrets(BlockPos centre) {
        for (int dx = -16; dx <= 16; dx += 16) {
            for (int dz = -16; dz <= 16; dz += 16) {
                if (!mc.level.getChunkSource().hasChunk((centre.getX() + dx) >> 4, (centre.getZ() + dz) >> 4)) {
                    return false;
                }
            }
        }
        return true;
    }

    private static String dernierMot(String texte) {
        String[] t = texte.trim().split("\\s+");
        return t[t.length - 1].toLowerCase(java.util.Locale.ROOT);
    }

    private static int chatCompte(String cle, int depuis) {
        int n = 0;
        for (int i = depuis; i < CHAT.size(); i++) {
            if (CHAT.get(i).equals(cle)) {
                n++;
            }
        }
        return n;
    }

    static String capturer(String nom) {
        Path dossier = mc.gameDirectory.toPath().resolve(CAPTURES);
        Path fichier = dossier.resolve(nom + ".png");
        try (NativeImage image = Screenshot.takeScreenshot(mc.getMainRenderTarget())) {
            Files.createDirectories(dossier);
            int l = image.getWidth();
            int h = image.getHeight();
            BufferedImage img = new BufferedImage(l, h, BufferedImage.TYPE_INT_RGB);
            for (int y = 0; y < h; y++) {
                for (int x = 0; x < l; x++) {
                    int px = image.getPixelRGBA(x, y);
                    img.setRGB(x, y, ((px & 0xFF) << 16) | (px & 0xFF00) | ((px >> 16) & 0xFF));
                }
            }
            ImageIO.write(img, "png", fichier.toFile());
        } catch (IOException e) {
            throw new IllegalStateException("capture impossible : " + fichier, e);
        }
        LOG.info("[e2e] capture {}", fichier);
        return fichier.toString();
    }

    // ================================================================================================
    // Le panneau de l'opérateur (vrais clics : méthodes de l'écran, comme la souris)
    // ================================================================================================

    private static OperatorPanelScreen panneau() {
        if (!(mc.screen instanceof OperatorPanelScreen s)) {
            throw new IllegalStateException("panneau ferme : ecran " + mc.screen);
        }
        return s;
    }

    private static boolean panneauOuvert() {
        return mc.screen instanceof OperatorPanelScreen;
    }

    private static OperatorView vue() {
        return panneau().view();
    }

    private static void cliquerEn(@Nullable double[] c, String quoi) {
        if (c == null) {
            throw new IllegalStateException("commande absente du panneau : " + quoi);
        }
        mc.screen.mouseMoved(c[0], c[1]);
        boolean pris = mc.screen.mouseClicked(c[0], c[1], GLFW.GLFW_MOUSE_BUTTON_LEFT);
        mc.screen.mouseReleased(c[0], c[1], GLFW.GLFW_MOUSE_BUTTON_LEFT);
        LOG.info("[e2e] clic gauche sur {} du panneau en ({}, {}) : {}", quoi, (int) c[0], (int) c[1], pris);
    }

    private static void onglet(OperatorPanelLayout.Tab t) {
        cliquerEn(panneau().centreOf(t, null, ""), "onglet " + t);
    }

    private static void bouton(Action action, String arg) {
        cliquerEn(panneau().centreOf(null, action, arg), action + " " + arg);
    }

    private static void taper(String texte) {
        for (char c : texte.toCharArray()) {
            mc.screen.charTyped(c, 0);
        }
    }

    private static String antennesVues(OperatorView v) {
        StringBuilder sb = new StringBuilder();
        for (OperatorView.AntennaLine a : v.antennas()) {
            sb.append(court(a.pos())).append(' ').append(a.state()).append(' ').append(a.load().standby()).append('+')
                    .append(a.load().clients()).append('+').append(a.load().traffic()).append(a.main() ? " principale" : "").append("; ");
        }
        return sb.toString().trim();
    }

    /** Dev, à {@code ou}, ouvre l'antenne en {@code antenne} d'un vrai clic droit, main vide. */
    private static void ouvrirPanneau(String quand, Supplier<BlockPos> ou, float yaw, Supplier<BlockPos> antenne) {
        pas(quand + "Dev se place devant l'antenne", () -> {
            fermer();
            placerJoueur(ou.get(), yaw, 20);
        }, () -> ecoule() >= 0.8 && pres(ou.get()), () -> "joueur en " + mc.player.blockPosition(), null);
        pas(quand + "Clic droit sur l'antenne, main vide : le panneau s'ouvre", () -> {
            tenirVide();
            clic(antenne.get(), Direction.EAST);
        }, () -> panneauOuvert() && ecoule() >= 1.0, () -> "ecran " + mc.screen, () -> "panneau ouvert : « " + vue().name() + " », "
                + vue().antennas().size() + " antenne(s), droits " + vue().rights());
    }

    /** Le texte du panneau à cette taille : textes coupés et boutons hors du cadre, avec les textes du jeu. */
    private static String miseEnPage(int l, int h) {
        OperatorPanelLayout.Texts textes = new OperatorPanelLayout.Texts() {
            @Override
            public String t(String key, Object... args) {
                return I18n.get(key, args);
            }

            @Override
            public String coins(long amount) {
                return CoinMath.format(amount).getString();
            }

            @Override
            public String number(long value) {
                return Long.toString(value);
            }
        };
        OperatorPanelLayout.Layout lay = OperatorPanelLayout.of(l, h, mc.font::width, vue(), textes, panneau().status());
        int coupes = 0;
        int dehors = 0;
        for (OperatorPanelLayout.Pane pane : lay.panes()) {
            for (OperatorPanelLayout.Row r : pane.rows()) {
                for (OperatorPanelLayout.Text t : r.texts()) {
                    coupes += t.cut() ? 1 : 0;
                }
                for (OperatorPanelLayout.Button b : r.buttons()) {
                    coupes += b.label().cut() ? 1 : 0;
                    dehors += lay.frame().contains(b.box()) ? 0 : 1;
                }
            }
        }
        // Revue de la tâche 13 : un bouton hors du cadre fait échouer le pas (un texte coupé, lui, a sa bulle).
        if (dehors > 0 || lay.frame().w() > l || lay.frame().h() > h) {
            throw new IllegalStateException(dehors + " bouton(s) hors du cadre a " + l + " x " + h + " (cadre " + lay.frame() + ")");
        }
        return "cadre " + lay.frame().w() + "x" + lay.frame().h() + ", " + coupes + " texte(s) coupe(s) (en bulle), " + dehors
                + " bouton(s) hors du cadre";
    }

    // ================================================================================================
    // Les gestes répétés
    // ================================================================================================

    private static void relever(String quand) {
        pas(quand + "Départ de l'étape : position, inventaire, règles du monde, rôle de Dev et maire relevés", () -> {
            fermer();
            depart = mc.player.blockPosition();
            casesAvant = cases();
            tenueAvant = mc.player.getInventory().selected;
            porteAvant = valeurPortee();
            difficulteAvant = dernierMot(rcon("difficulty"));
            naissancesAvant = dernierMot(rcon("gamerule doMobSpawning"));
            Map<String, String> m = lire(rcon("e2etresor maire"));
            roleDevAvant = m.getOrDefault("roleDev", "citoyen");
            maireAvant = m.getOrDefault("nom", "aucun");
            secondeMainAvant = mc.player.getOffhandItem().isEmpty();
        }, () -> ecoule() >= 1.0, () -> "", () -> {
            // Le sac du client suit le serveur avec un peu de retard (un « /eco take » juste avant lisait encore 500 cuivres) :
            // la valeur de départ est relue après l'attente, pas à l'instant du relevé.
            porteAvant = valeurPortee();
            return "depart " + depart.toShortString() + " ; porte " + porteAvant + " ; difficulte "
                + difficulteAvant + ", naissances " + naissancesAvant + ", role de Dev " + roleDevAvant + ", maire " + maireAvant;
        });
    }

    private static void allerALAire(String quand) {
        pas(quand + "Le joueur, en spectateur, se rend à l'aire du téléphone (loin de tout ; les chunks se chargent)", () -> {
            // Dès le passage en spectateur (relecture de la tâche 13, N3) : un échec avant la survie rend aussi le mode.
            enCours = true;
            fermer();
            rcon("gamemode spectator " + nom());
            rcon("tp " + nom() + " " + (o.getX() + 7.5) + " " + (o.getY() + 1) + " " + (o.getZ() + 4.5));
        }, () -> ecoule() >= 4 && chunksPrets(alleeA()), () -> "chunks de l'aire non recus, joueur en " + mc.player.blockPosition(),
                () -> "aire du telephone en " + o.toShortString() + " (joueur parti de " + depart.toShortString() + ")");
    }

    private static void survie(String quand) {
        pas(quand + "Dev, ingénieur, en survie et non opérateur", () -> {
            enCours = true;
            if (DEV.equals(maireAvant)) {
                rcon("role mayor remove");
            }
            rcon("role set " + nom() + " ingenieur");
            rcon("gamemode survival " + nom());
            rcon("deop " + nom());
            placerJoueur(alleeA(), 90, 20);
        }, () -> ecoule() >= 1.5 && !operateur() && pres(alleeA())
                && mc.gameMode.getPlayerMode() == net.minecraft.world.level.GameType.SURVIVAL,
                () -> "operateur " + operateur() + ", joueur en " + mc.player.blockPosition() + ", mode " + mc.gameMode.getPlayerMode(),
                () -> {
                    airePrete = true;
                    Map<String, String> m = lire(rcon("e2etresor maire"));
                    return "Dev en survie, operateur = " + operateur() + ", role " + m.get("roleDev") + ", maire " + m.get("nom");
                });
    }

    static final String DEV = "Dev";

    private static void rentrer(String quand) {
        pas(quand + "Dev quitte l'aire : objets de l'étape retirés case par case, règles du monde, rôle et maire rendus ; il "
                + "rentre, opérateur", () -> {
            airePrete = false;
            fermer();
            reponse = rangerInventaire();
            if (secondeMainAvant) {
                rcon("item replace entity " + nom() + " weapon.offhand with minecraft:air");
            }
            rcon("difficulty " + difficulteAvant);
            rcon("gamerule doMobSpawning " + naissancesAvant);
            rcon("role set " + nom() + " " + roleDevAvant);
            if (DEV.equals(maireAvant)) {
                rcon("role mayor set " + nom());
            }
            rcon("op " + nom());
            rcon("gamemode survival " + nom());
            rcon("tp " + nom() + " " + (depart.getX() + 0.5) + " " + depart.getY() + " " + (depart.getZ() + 0.5));
        }, () -> ecoule() >= 1.5 && operateur() && mc.player.blockPosition().distSqr(depart) < 9 && cases().equals(casesAvant)
                && (!secondeMainAvant || mc.player.getOffhandItem().isEmpty()),
                () -> "cases " + cases() + " (avant " + casesAvant + "), operateur " + operateur(), () -> {
                    if (valeurPortee() != porteAvant) {
                        throw new IllegalStateException("Dev porte " + valeurPortee() + " (avant " + porteAvant + ")");
                    }
                    Map<String, String> m = lire(rcon("e2etresor maire"));
                    enCours = false;
                    return "objets de l'etape retires case par case (" + reponse + ") ; chaque case du sac et de la barre comme au depart ; "
                            + "seconde main vide ; Dev porte " + valeurPortee() + " cuivres comme avant ; role " + m.get("roleDev")
                            + ", maire " + m.get("nom") + " ; il rentre, operateur";
                });
    }

    // ================================================================================================
    // Messages (lot T3, tâche 11) : Usager (Mairie) et Fondatrice (Lagon), par les vrais paquets de l'application
    // ================================================================================================

    /** Vérifie des paires {@code clé, valeur attendue} dans une réponse de console ; sinon, la réponse (sans texte) dit pourquoi. */
    static void attendu(String reponseRcon, String... paires) {
        Map<String, String> r = lire(reponseRcon);
        for (int i = 0; i < paires.length; i += 2) {
            if (!paires[i + 1].equals(r.get(paires[i]))) {
                throw new IllegalStateException(paires[i] + " = " + r.get(paires[i]) + " (attendu " + paires[i + 1] + ") dans "
                        + sans(reponseRcon));
            }
        }
    }

    private static final String[] CLES_FIL = {"nDe", "filDe", "nonLusDe", "nVers", "filVers", "nonLusVers"};

    private static void messages() {
        pas("Messages : Usager écrit à Fondatrice (en ligne, son écran fermé) : rangé des deux côtés, barre d'action et son chez elle",
                () -> reponse = rcon("e2etel msg fermer " + FONDATRICE) + " | " + rcon("e2etel msg envoyer " + USAGER + " " + FONDATRICE + " un"),
                () -> ecoule() >= 0.5, () -> "", () -> {
                    String r = reponse.split(" \\| ")[1];
                    attendu(r, "issue", "DELIVERED", "texteOk", "true", "genresDe", "[OUTCOME;THREAD;LIST]", "genresVers", "[LIST]",
                            "barreVers", "true", "sonVers", "true", "nDe", "1", "filDe", "[OUT.SENT]", "nonLusDe", "0", "nVers", "1",
                            "filVers", "[IN.SENT]", "nonLusVers", "1");
                    return "message 1 : " + sans(r);
                });
        pas("Messages : « Usager écrit… » arrive chez Fondatrice seulement si son écran est ouvert (écran fermé : rien)", () ->
                reponse = rcon("e2etel msg ecrit " + USAGER + " " + FONDATRICE), () -> ecoule() >= 0.5, () -> "", () -> {
                    attendu(reponse, "signal", "false", "ecranVers", "false");
                    return "ecran ferme : " + sans(reponse);
                });
        pas("Messages : Fondatrice ouvre sa conversation (écran déverrouillé) : le non lu repasse à 0, fil et liste lui reviennent", () ->
                reponse = rcon("e2etel msg ouvrir " + FONDATRICE + " " + USAGER), () -> ecoule() >= 2.5, () -> "", () -> {
                    attendu(reponse, "nonLusAvant", "1", "nonLusApres", "0", "genres", "[THREAD;LIST]");
                    return "ouverte : " + sans(reponse);
                });
        pas("Messages : « Usager écrit… » arrive chez Fondatrice, écran ouvert (les deux secondes du frein sont passées)", () ->
                reponse = rcon("e2etel msg ecrit " + USAGER + " " + FONDATRICE), () -> ecoule() >= 0.5, () -> "", () -> {
                    attendu(reponse, "signal", "true", "ecranVers", "true");
                    return "ecran ouvert : " + sans(reponse);
                });
        pas("Messages : Fondatrice répond ; l'écran d'Usager est ouvert : ni barre d'action ni son, la liste à jour", () ->
                reponse = rcon("e2etel msg envoyer " + FONDATRICE + " " + USAGER + " deux"), () -> ecoule() >= 0.5, () -> "", () -> {
                    attendu(reponse, "issue", "DELIVERED", "texteOk", "true", "genresVers", "[LIST]", "barreVers", "false", "sonVers",
                            "false", "nDe", "2", "filDe", "[IN.SENT;OUT.SENT]", "nonLusDe", "0", "nVers", "2", "filVers",
                            "[OUT.SENT;IN.SENT]", "nonLusVers", "1");
                    return "reponse : " + sans(reponse);
                });
        pasD(30, "Messages : la source de Lagon est coupée (réserve vidée) : Lagon hors service", () ->
                reponse = rcon("e2etel source " + xyz(sourceLagon()) + " false") + " | " + rcon("e2etel vider " + xyz(lagon())),
                () -> ecoule() >= 1.0 && "0".equals(operateurLu(LAGON).get("enService")), () -> reponse + " ; " + antenneLue(lagon()),
                () -> "source de Lagon coupee : " + antenneLue(lagon()));
        pas("Messages : Usager écrit à Fondatrice, antenne de Lagon hors tension : « non distribué », rien chez elle", () ->
                reponse = rcon("e2etel msg envoyer " + USAGER + " " + FONDATRICE + " trois"), () -> ecoule() >= 0.5, () -> "", () -> {
                    attendu(reponse, "issue", "UNDELIVERED", "texteOk", "true", "genresVers", "[]", "barreVers", "false", "nDe", "3",
                            "filDe", "[OUT.SENT;IN.SENT;OUT.UNDELIVERED]", "nonLusDe", "1", "nVers", "2", "filVers", "[IN.SENT;OUT.SENT]",
                            "nonLusVers", "0");
                    if ("-".equals(lire(reponse).get("cle"))) {
                        throw new IllegalStateException("aucune raison donnee : " + sans(reponse));
                    }
                    return "non distribue : " + sans(reponse);
                });
        pasD(30, "Messages : la source de Lagon est rétablie : Lagon de nouveau en service", () ->
                reponse = rcon("e2etel source " + xyz(sourceLagon()) + " true"),
                () -> ecoule() >= 1.0 && "1".equals(operateurLu(LAGON).get("enService")), () -> reponse + " ; " + antenneLue(lagon()),
                () -> "Lagon retablie : " + antenneLue(lagon()));
        pas("Messages : Usager renvoie le message non distribué : il part (même identifiant), Fondatrice le reçoit non lu", () ->
                reponse = rcon("e2etel msg renvoyer " + USAGER + " " + FONDATRICE), () -> ecoule() >= 0.5, () -> "", () -> {
                    attendu(reponse, "issue", "DELIVERED", "memeId", "true", "nDe", "3", "filDe", "[OUT.SENT;IN.SENT;OUT.SENT]", "nVers", "3",
                            "filVers", "[IN.SENT;OUT.SENT;IN.SENT]", "nonLusVers", "1");
                    return "renvoye : " + sans(reponse);
                });
        pas("Messages : Fondatrice se déconnecte ; Usager lui écrit : le serveur garde le message pour elle", () ->
                reponse = rcon("e2etel quitter " + FONDATRICE) + " | " + rcon("e2etel msg envoyer " + USAGER + " " + FONDATRICE + " quatre"),
                () -> ecoule() >= 0.5, () -> "", () -> {
                    String r = reponse.split(" \\| ")[1];
                    attendu(reponse.split(" \\| ")[0], "nom", FONDATRICE);
                    attendu(r, "issue", "DELIVERED", "genresVers", "hors_ligne", "nDe", "4", "nVers", "4", "nonLusVers", "2");
                    return "hors ligne : " + sans(r);
                });
        pas("Messages : Fondatrice revient : son téléphone a gardé la conversation, deux messages non lus ; elle l'ouvre", () ->
                reponse = rcon("e2etel entrer " + FONDATRICE + " " + xyz(p(52, 0, 6))) + " | " + rcon("e2etel msg fil " + FONDATRICE + " " + USAGER)
                        + " | " + rcon("e2etel msg ouvrir " + FONDATRICE + " " + USAGER),
                () -> ecoule() >= 1.0, () -> "", () -> {
                    String[] r = reponse.split(" \\| ");
                    attendu(r[1], "nDe", "4", "filDe", "[IN.SENT;OUT.SENT;IN.SENT;IN.SENT]", "nonLusDe", "2", "nVers", "4", "filVers",
                            "[OUT.SENT;IN.SENT;OUT.SENT;OUT.SENT]");
                    attendu(r[2], "nonLusAvant", "2", "nonLusApres", "0");
                    return "revenue : " + sans(r[1]) + " ; ouverte : " + sans(r[2]);
                });
        pas("Photos : le canal du mod est au protocole 34 ; Forge refuse 10 à 33 et accepte 34 (réflexion, serveur dédié)", () ->
                reponse = rcon("e2etel protocole"), () -> ecoule() >= 0.3, () -> "", () -> {
                    attendu(reponse, "version", "44", "refuses", "[10:true;11:true;12:true;13:true;14:true;15:true;16:true;17:true;18:true;19:true;20:true;21:true;22:true;23:true;24:true;25:true;26:true;27:true;28:true;29:true;30:true;31:true;32:true;33:true;34:true;35:true;36:true;37:true;38:true;39:true;40:true;41:true;42:true;43:true;]",
                            "accepte25", "true");
                    return sans(reponse);
                });
        pas("Messages : l'état des deux fils relevé avant l'arrêt (sans texte)", () ->
                reponse = rcon("e2etel msg fil " + USAGER + " " + FONDATRICE), () -> ecoule() >= 0.3, () -> "", () -> {
                    attendu(reponse, "nDe", "4", "nonLusDe", "1", "nVers", "4", "nonLusVers", "0");
                    VU.put("msgFil", sans(reponse).replace("MSG_FIL ", ""));
                    return sans(reponse);
                });
    }

    // ================================================================================================
    // Photos et FaceTime (lot T4, tâche 10) : Photographe (Mairie) et Fondatrice (Lagon), Voisin en tiers, Dev en vrai client
    // ================================================================================================

    static final String PHOTOGRAPHE = "Photographe";

    /** Empreinte courte d'une image (jamais l'image elle-même dans un journal ni un fichier d'état). */
    private static String empreinte(byte[] octets) {
        try {
            return java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(octets)).substring(0, 16);
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    static Map<String, String> sonde(String commande) {
        reponse = rcon(commande);
        return lire(reponse);
    }

    private static String joindre(List<String> l) {
        return "[" + String.join(";", l) + "]";
    }

    /** Photos, galeries, fils, retrait et FaceTime : après les messages, avant le joueur sans droit. */
    private static void photosEtFaceTime() {
        // --- Photographe, avec une carte de Mairie.
        pas("Photos : Photographe (simulé, carte de Mairie) entre dans l'aire A, prend un téléphone et glisse sa carte", () ->
                reponse = rcon("e2etel entrer " + PHOTOGRAPHE + " " + xyz(p(8, 0, 6))) + " | " + rcon("e2etel telephone " + PHOTOGRAPHE)
                        + " | " + rcon("e2etel remettre " + MAIRIE + " " + PHOTOGRAPHE) + " | " + rcon("e2etel glisser " + PHOTOGRAPHE),
                () -> ecoule() >= 1.0, () -> "", () -> {
                    String[] r = reponse.split(" \\| ");
                    Map<String, String> e = etatDe(PHOTOGRAPHE);
                    if (!"true".equals(lire(r[2]).get("mise")) || !"ACTIVE".equals(e.get("sim")) || !MAIRIE.equals(e.get("operateur"))
                            || num(e, "barres") < 1) {
                        throw new IllegalStateException(sans(reponse) + " ; " + e);
                    }
                    return "Photographe : sim " + e.get("sim") + ", " + e.get("operateur") + ", " + e.get("barres") + " barres";
                });

        // --- Un envoi morcelé d'une image de la taille d'un écran (900 000 octets, une trentaine de morceaux), par les vrais paquets.
        pas("Photos : Photographe envoie une image de 900 000 octets (taille d'un écran), en selfie, par morceaux (vrais paquets)", () ->
                reponse = rcon("e2etel photo envoyer " + PHOTOGRAPHE + " 1 1 900000 true"), () -> ecoule() >= 0.3, () -> "", () -> {
                    Map<String, String> r = lire(reponse);
                    long octets = num(r, "octets");
                    if (octets < 890_000 || octets > 910_000 || num(r, "morceaux") != (octets + 29_999) / 30_000) {
                        throw new IllegalStateException(sans(reponse));
                    }
                    VU.put("t4Sha1", r.get("sha"));
                    VU.put("t4Morceaux", r.get("morceaux"));
                    return sans(reponse);
                });
        pasD(15, "Photos : l'issue arrive quand l'écriture est publiée : STORED, entrée d'index à son nom et au téléphone de sa session, galerie à jour",
                () -> {}, () -> !"-".equals(sonde("e2etel photo issue " + PHOTOGRAPHE + " 1").get("issue")), () -> reponse, () -> {
                    attendu(reponse, "issue", "STORED", "entreeOk", "true", "galerieVue", "1", "galerieServeur", "1", "quota", "1",
                            "enCours", "false", "retenus", "0");
                    VU.put("t4P1", lire(reponse).get("photo"));
                    return "issue : " + sans(reponse);
                });
        pasD(15, "Photos : le fichier est relu sur le fil des entrées-sorties : les octets sont ceux envoyés",
                () -> rcon("e2etel photo relu " + VU.get("t4P1") + " " + VU.get("t4Sha1") + " true"),
                () -> "true".equals(sonde("e2etel photo relu " + VU.get("t4P1") + " " + VU.get("t4Sha1") + " false").get("pret")),
                () -> reponse, () -> {
                    attendu(reponse, "present", "true", "identique", "true");
                    return "relu : " + sans(reponse);
                });

        // --- Des morceaux hors bornes : rien d'écrit, rien de retenu.
        pas("Photos : morceau hors ordre, trop court, total menteur, trop gros, fin incomplète, image qui n'est pas un JPEG, second envoi en même temps",
                () -> reponse = rcon("e2etel photo hors " + PHOTOGRAPHE), () -> ecoule() >= 0.3, () -> "", () -> {
                    attendu(reponse, "horsOrdre", "INVALID", "court", "INVALID", "menteur", "INVALID", "gros", "INVALID",
                            "bonsMorceauxSilencieux", "true", "incomplet", "INVALID", "pasJpeg", "INVALID", "ouvert", "true",
                            "double", "INVALID", "premierGarde", "true", "enCours", "false", "retenus", "0", "quotaInchange", "true",
                            "fichiersInchanges", "true");
                    return "tous refusés, rien d'écrit : " + sans(reponse);
                });

        // --- Six photos par minute au plus : la septième de la minute est refusée.
        pas("Photos : six images de plus d'affilée (le frein est de six par minute, la première en comptait une)", () ->
                reponse = rcon("e2etel photo rafale " + PHOTOGRAPHE + " 6 10"), () -> ecoule() >= 0.3, () -> "", null);
        pasD(15, "Photos : cinq passent, la dernière est refusée TOO_FAST (« Attends un peu »), le quota compte six photos",
                () -> {}, () -> num(sonde("e2etel photo rafale-bilan " + PHOTOGRAPHE), "n") == 6, () -> reponse, () -> {
                    Map<String, String> r = lire(reponse);
                    if (!liste(r.get("issues")).equals(List.of("STORED", "STORED", "STORED", "STORED", "STORED", "TOO_FAST"))
                            || liste(r.get("ids")).size() != 5 || num(r, "quota") != 6) {
                        throw new IllegalStateException(sans(reponse));
                    }
                    VU.put("t4Ids", r.get("ids"));
                    VU.put("t4Shas", r.get("shas"));
                    return "rafale : " + sans(reponse);
                });

        // --- Quota atteint : le début de l'envoi est refusé, rien n'est réservé ni écrit.
        pas("Photos : quota atteint (plafond abaissé au nombre de photos du joueur) : « Mémoire pleine » dès le début de l'envoi", () -> {
            VU.put("t4FichiersAvantQuota", lire(rcon("e2etel photo quota " + PHOTOGRAPHE + " true")).get("fichiers"));
            rcon("e2etel photo envoyer " + PHOTOGRAPHE + " 200 20 0 false");
        }, () -> ecoule() >= 0.5, () -> "", null);
        pasD(15, "Photos : l'issue PLAYER_FULL, aucune photo de plus, aucun fichier, aucune mémoire retenue", () -> {},
                () -> !"-".equals(sonde("e2etel photo issue " + PHOTOGRAPHE + " 200").get("issue")), () -> reponse, () -> {
                    attendu(reponse, "issue", "PLAYER_FULL", "photo", "-", "quota", "6", "enCours", "false", "retenus", "0", "fichiers",
                            VU.get("t4FichiersAvantQuota"));
                    return "quota atteint : " + sans(reponse);
                });
        pas("Photos : le plafond du jeu est rendu", () -> reponse = rcon("e2etel photo quota " + PHOTOGRAPHE + " false"),
                () -> ecoule() >= 0.3, () -> "", () -> {
                    attendu(reponse, "actif", "false");
                    return sans(reponse);
                });

        // --- Partage dans Messages entre deux opérateurs : coût d'antenne, droit de voir, Voisin repoussé.
        pas("Photos : Photographe (Mairie) partage sa première photo à Fondatrice (Lagon) dans Messages : livrée, 400 FE sur chaque antenne du trajet",
                () -> reponse = rcon("e2etel photo partager " + PHOTOGRAPHE + " " + FONDATRICE + " " + VOISIN + " " + VU.get("t4P1")
                        + " regarde_le_phare " + xyz(mairie()) + " " + xyz(lagon())), () -> ecoule() >= 0.5, () -> "", () -> {
                    attendu(reponse, "issue", "DELIVERED", "coutA", "400", "coutB", "400", "voitDe", "true", "voitVers", "true", "voitTiers",
                            "false", "nonLusVers", "1", "filDe", "[out:" + VU.get("t4P1") + ":SENT:false]", "filVers",
                            "[in:" + VU.get("t4P1") + ":SENT:false]");
                    return "partagée : " + sans(reponse);
                });
        pas("Photos : Fondatrice (autre opérateur) demande l'image : tous les morceaux, octets identiques ; Voisin et une photo inconnue : la même réponse",
                () -> {
                    VU.put("t4Inconnue", java.util.UUID.randomUUID().toString());
                    rcon("e2etel photo fetch " + FONDATRICE + " " + VU.get("t4P1"));
                    rcon("e2etel photo fetch " + VOISIN + " " + VU.get("t4P1"));
                    rcon("e2etel photo fetch " + VOISIN + " " + VU.get("t4Inconnue"));
                }, () -> ecoule() >= 1.0, () -> "", () -> {
                    sonde("e2etel photo fetch-bilan " + FONDATRICE + " " + VU.get("t4P1") + " " + VU.get("t4Sha1"));
                    attendu(reponse, "morceaux", VU.get("t4Morceaux"), "complet", "true", "identique", "true", "manquants", "0");
                    String lue = sans(reponse);
                    String tiers = sans(rcon("e2etel photo fetch-bilan " + VOISIN + " " + VU.get("t4P1") + " " + VU.get("t4Sha1")));
                    String inconnue = sans(rcon("e2etel photo fetch-bilan " + VOISIN + " " + VU.get("t4Inconnue") + " " + VU.get("t4Sha1")));
                    if (!tiers.equals(inconnue)) {
                        throw new IllegalStateException("Voisin : photo connue « " + tiers + " », photo inconnue « " + inconnue + " »");
                    }
                    attendu(tiers, "morceaux", "0", "complet", "false", "manquants", "1");
                    return "Fondatrice : " + lue + " ; Voisin, même réponse pour une photo inconnue : " + tiers;
                });
        pas("Photos : Fondatrice enregistre la photo reçue : sa galerie la cite, sans fichier, entrée d'index ni quota de plus", () ->
                reponse = rcon("e2etel photo enregistrer " + FONDATRICE + " " + VU.get("t4P1")), () -> ecoule() >= 0.5, () -> "", () -> {
                    attendu(reponse, "dansGalerie", "true", "galerieAvant", "0", "galerieApres", "1", "galerieVue", "1", "indexInchange", "true",
                            "fichiersInchanges", "true", "quotaAuteurInchange", "true", "quotaMoiInchange", "true");
                    return sans(reponse);
                });
        pas("Photos : une deuxième photo (avec légende) part à Fondatrice, qui l'enregistre aussi", () -> {
            String p2 = liste(VU.get("t4Ids")).get(0);
            reponse = rcon("e2etel photo partager " + PHOTOGRAPHE + " " + FONDATRICE + " " + VOISIN + " " + p2 + " deux "
                    + xyz(mairie()) + " " + xyz(lagon())) + " | " + rcon("e2etel photo enregistrer " + FONDATRICE + " " + p2);
        }, () -> ecoule() >= 0.5, () -> "", () -> {
            String[] r = reponse.split(" \\| ");
            attendu(r[0], "issue", "DELIVERED", "coutA", "400", "coutB", "400", "nonLusVers", "2");
            attendu(r[1], "dansGalerie", "true", "galerieApres", "2", "indexInchange", "true", "fichiersInchanges", "true");
            return sans(reponse);
        });

        // --- Le retrait par l'équipe (console) : disparue partout, ne revient pas, quota de l'auteur libéré.
        pas("Photos : l'équipe retire la deuxième photo (« /phone photos retirer » par la console)", () ->
                reponse = rcon("phone photos retirer " + liste(VU.get("t4Ids")).get(0)), () -> ecoule() >= 0.5, () -> "", null);
        pasD(15, "Photos : retirée : plus vivante, fichier effacé, quota de l'auteur libéré (5), plus citée par aucune galerie, toujours par les fils",
                () -> {}, () -> {
                    Map<String, String> r = sonde("e2etel photo etat " + liste(VU.get("t4Ids")).get(0) + " " + PHOTOGRAPHE);
                    return "false".equals(r.get("vivante")) && "false".equals(r.get("fichier"));
                }, () -> reponse, () -> {
                    attendu(reponse, "entree", "true", "vivante", "false", "fichier", "false", "quota", "5", "citeeParGalerie", "false",
                            "citeeParFil", "true");
                    return sans(reponse);
                });
        pas("Photos : l'auteur et Fondatrice l'oublient (image retirée de leur cache) et l'auteur est prévenu ; le fil montre « photo retirée »", () -> {
            String p2 = liste(VU.get("t4Ids")).get(0);
            reponse = rcon("e2etel photo apres-retrait " + PHOTOGRAPHE + " " + p2) + " | " + rcon("e2etel photo apres-retrait " + FONDATRICE + " " + p2)
                    + " | " + rcon("e2etel photo fil " + FONDATRICE + " " + PHOTOGRAPHE + " true") + " | "
                    + rcon("e2etel photo fetch " + FONDATRICE + " " + p2);
        }, () -> ecoule() >= 0.8, () -> "", () -> {
            String[] r = reponse.split(" \\| ");
            String p2 = liste(VU.get("t4Ids")).get(0);
            attendu(r[0], "oublis", "1", "avis", "true");
            attendu(r[1], "oublis", "1");
            attendu(r[2], "vue", "[in:" + VU.get("t4P1") + ":false;in:" + p2 + ":true]");
            String apres = sans(rcon("e2etel photo fetch-bilan " + FONDATRICE + " " + p2 + " " + VU.get("t4Sha1")));
            attendu(apres, "morceaux", "0", "complet", "false", "manquants", "1");
            return "retirée partout : " + sans(r[0]) + " ; " + sans(r[1]) + " ; fil de Fondatrice " + sans(r[2]) + " ; demande : " + apres;
        });

        // --- Une photo ôtée de la galerie sans qu'aucun fil la cite : elle attend le balayage.
        pas("Photos : Photographe ôte la troisième photo de sa galerie (aucun fil ne la cite) : elle attend le balayage", () ->
                reponse = rcon("e2etel photo supprimer " + PHOTOGRAPHE + " " + liste(VU.get("t4Ids")).get(1)), () -> ecoule() >= 0.5, () -> "", () -> {
                    attendu(reponse, "dansGalerie", "false", "citeeParGalerie", "false", "citeeParFil", "false");
                    Map<String, String> e = lire(rcon("e2etel photo etat " + liste(VU.get("t4Ids")).get(1) + " " + PHOTOGRAPHE));
                    if (!"true".equals(e.get("vivante")) || !"true".equals(e.get("fichier"))) {
                        throw new IllegalStateException("la photo orpheline doit attendre le balayage : " + e);
                    }
                    return "orpheline : " + sans(reponse) + " ; toujours vivante, fichier là";
                });

        // --- Le vrai client charge la galerie d'un téléphone qui lui est propre.
        galerieDeDev("", false);

        // --- FaceTime.
        faceTime();

        // --- Relevés avant l'arrêt : photos vivantes, galeries, fils (relus à la relance), puis Photographe s'en va.
        pas("Photos : photos vivantes, galeries et fils relevés avant l'arrêt", () -> {}, () -> ecoule() >= 0.3, () -> "", () -> {
            List<String> toutes = new ArrayList<>(List.of(VU.get("t4P1")));
            toutes.addAll(liste(VU.get("t4Ids")));
            List<String> vivantes = new ArrayList<>();
            for (String id : toutes) {
                if ("true".equals(lire(rcon("e2etel photo etat " + id + " " + PHOTOGRAPHE)).get("vivante"))) {
                    vivantes.add(id);
                }
            }
            VU.put("t4Vivantes", joindre(vivantes));
            VU.put("t4Retiree", liste(VU.get("t4Ids")).get(0));
            VU.put("t4Orpheline", liste(VU.get("t4Ids")).get(1));
            String telP = lire(rcon("e2etel photo telid " + PHOTOGRAPHE)).get("phone");
            String telF = lire(rcon("e2etel photo telid " + FONDATRICE)).get("phone");
            VU.put("t4PhoneFondatrice", telF);
            VU.put("t4GaleriePhotographe", lire(rcon("e2etel photo galerie " + telP)).get("ids"));
            VU.put("t4GalerieFondatrice", lire(rcon("e2etel photo galerie " + telF)).get("ids"));
            VU.put("t4FilPhotographe", lire(rcon("e2etel photo fil " + PHOTOGRAPHE + " " + FONDATRICE + " false")).get("reg"));
            VU.put("t4FilFondatrice", lire(rcon("e2etel photo fil " + FONDATRICE + " " + PHOTOGRAPHE + " false")).get("reg"));
            if (vivantes.size() != 5 || vivantes.contains(VU.get("t4Retiree")) || liste(VU.get("t4GaleriePhotographe")).size() != 4
                    || liste(VU.get("t4GalerieFondatrice")).size() != 1) {
                throw new IllegalStateException("vivantes " + vivantes + " ; galeries " + VU.get("t4GaleriePhotographe") + " "
                        + VU.get("t4GalerieFondatrice"));
            }
            return "vivantes " + vivantes.size() + " (la retirée n'en est pas) ; galerie de Photographe " + liste(VU.get("t4GaleriePhotographe")).size()
                    + " photos, de Fondatrice " + liste(VU.get("t4GalerieFondatrice")).size() + " ; fils " + VU.get("t4FilPhotographe");
        });
        pas("Photos : Photographe se déconnecte (son téléphone, sa galerie et ses photos restent au serveur)", () ->
                reponse = rcon("e2etel quitter " + PHOTOGRAPHE), () -> ecoule() >= 0.5, () -> "", () -> {
                    attendu(reponse, "nom", PHOTOGRAPHE);
                    return sans(reponse);
                });
    }

    /**
     * Le vrai client (Dev) : un téléphone dans sa barre, la galerie demandée comme le fait l'appli Photos (geste
     * {@code LIST}), reçue par le client, puis les images demandées et relues. À la relance, le téléphone porte le même
     * identifiant (celui du premier passage), sa galerie vient du disque.
     */
    private static void galerieDeDev(String quand, boolean relance) {
        pas(quand + "Photos : Dev reçoit un téléphone " + (relance ? "du premier passage (même identifiant)" : "neuf, avec deux photos à son nom dans sa galerie"),
                () -> {
                    fermer();
                    reponse = rcon("e2etel photo devtel " + DEV + " " + (relance ? lireFichier().get("t4DevPhone") : "-") + " " + (relance ? 0 : 2));
                }, () -> ecoule() >= 0.8, () -> "", () -> {
                    Map<String, String> r = lire(reponse);
                    if (r.get("case") == null) {
                        throw new IllegalStateException(sans(reponse));
                    }
                    VU.put("t4DevCase", r.get("case"));
                    if (!relance) {
                        VU.put("t4DevPhone", r.get("phone"));
                        VU.put("t4DevPhotos", r.get("photos"));
                        VU.put("t4DevShas", r.get("shas"));
                        VU.put("t4DevOctets", r.get("octets"));
                    }
                    return sans(reponse);
                });
        pas(quand + "Photos : Dev tient le téléphone (la case tenue est choisie par le client)", () ->
                mc.player.getInventory().selected = Integer.parseInt(VU.get("t4DevCase")),
                () -> ecoule() >= 0.8 && mc.player.getMainHandItem().is(PhoneRegistry.PHONE.get()),
                () -> "main " + mc.player.getMainHandItem(), null);
        pasD(20, quand + "Photos : le serveur ouvre le téléphone de Dev : l'écran du téléphone s'ouvre chez lui, déverrouillé",
                () -> reponse = rcon("e2etel photo devouvrir " + DEV),
                () -> ecoule() >= 1.0 && dev.oneforallsurvival.phone.client.PhoneClient.last()
                        .filter(s -> s.lock() == dev.oneforallsurvival.phone.PhoneStatePacket.Lock.UNLOCKED).isPresent()
                        && mc.screen != null && mc.screen.getClass().getName().startsWith("dev.oneforallsurvival.phone.client.Phone"),
                () -> reponse + " ; écran " + mc.screen + " ; état " + dev.oneforallsurvival.phone.client.PhoneClient.last(),
                () -> "écran " + mc.screen.getClass().getSimpleName() + ", session " + dev.oneforallsurvival.phone.client.PhoneClient.last().get().session()
                        + " : " + sans(reponse));
        pasD(20, quand + "Photos : le client demande la galerie (geste « LIST » de l'appli Photos) et la reçoit, dans l'ordre du serveur", () ->
                dev.oneforallsurvival.bench.BenchNetwork.CHANNEL.sendToServer(dev.oneforallsurvival.phone.photo.PhoneMediaUploadPacket.list(
                        dev.oneforallsurvival.phone.client.PhoneClient.last().orElseThrow().session())),
                () -> ecoule() >= 0.5 && dev.oneforallsurvival.phone.photo.client.PhotoClient.galleryLoaded()
                        && dev.oneforallsurvival.phone.photo.client.PhotoClient.gallery().size() == liste(
                                lire(rcon("e2etel photo galerie " + (relance ? lireFichier().get("t4DevPhone") : VU.get("t4DevPhone")))).get("ids")).size(),
                () -> "galerie du client " + dev.oneforallsurvival.phone.photo.client.PhotoClient.gallery().size(), () -> {
                    List<String> vues = new ArrayList<>();
                    for (var ref : dev.oneforallsurvival.phone.photo.client.PhotoClient.gallery()) {
                        vues.add(ref.id().toString());
                    }
                    List<String> serveur = liste(lire(rcon("e2etel photo galerie " + (relance ? lireFichier().get("t4DevPhone") : VU.get("t4DevPhone")))).get("ids"));
                    List<String> voulues = new ArrayList<>(liste(relance ? lireFichier().get("t4DevPhotos") : VU.get("t4DevPhotos")));
                    java.util.Collections.reverse(voulues);
                    if (!vues.equals(serveur) || !vues.equals(voulues) || vues.size() != 2) {
                        throw new IllegalStateException("client " + vues + " ; serveur " + serveur + " ; attendues (la plus récente en tête) " + voulues);
                    }
                    return "galerie reçue : " + vues.size() + " photos, ordre du serveur";
                });
        pasD(20, quand + "Photos : le client demande les deux images : reçues en entier, empreintes et tailles identiques à celles du serveur", () -> {
            int session = dev.oneforallsurvival.phone.client.PhoneClient.last().orElseThrow().session();
            for (var ref : dev.oneforallsurvival.phone.photo.client.PhotoClient.gallery()) {
                dev.oneforallsurvival.phone.photo.client.PhotoClient.request(ref.id());
                dev.oneforallsurvival.bench.BenchNetwork.CHANNEL.sendToServer(dev.oneforallsurvival.phone.photo.PhoneMediaUploadPacket.fetch(session, ref.id()));
            }
        }, () -> {
            for (var ref : dev.oneforallsurvival.phone.photo.client.PhotoClient.gallery()) {
                if (dev.oneforallsurvival.phone.photo.client.PhotoClient.image(ref.id()) == null) {
                    return false;
                }
            }
            return ecoule() >= 0.5;
        }, () -> "images reçues : " + dev.oneforallsurvival.phone.photo.client.PhotoClient.gallery().stream()
                .filter(r -> dev.oneforallsurvival.phone.photo.client.PhotoClient.image(r.id()) != null).count(), () -> {
            List<String> ids = liste(relance ? lireFichier().get("t4DevPhotos") : VU.get("t4DevPhotos"));
            List<String> shas = liste(relance ? lireFichier().get("t4DevShas") : VU.get("t4DevShas"));
            List<String> octets = liste(relance ? lireFichier().get("t4DevOctets") : VU.get("t4DevOctets"));
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < ids.size(); i++) {
                byte[] image = dev.oneforallsurvival.phone.photo.client.PhotoClient.image(java.util.UUID.fromString(ids.get(i)));
                if (image == null || !empreinte(image).equals(shas.get(i)) || image.length != Integer.parseInt(octets.get(i))) {
                    throw new IllegalStateException("image " + i + " : " + (image == null ? "absente" : image.length + " octets, empreinte " + empreinte(image))
                            + " (attendu " + octets.get(i) + " octets, " + shas.get(i) + ")");
                }
                sb.append(image.length).append(" octets ").append(empreinte(image)).append(" ; ");
            }
            return "images du client identiques à celles du serveur : " + sb;
        });
        pasD(15, quand + "Photos : Dev ferme l'écran du téléphone : le serveur ferme la session", () -> fermer(),
                () -> ecoule() >= 0.5 && "false".equals(etatDe(DEV).get("session")), () -> "écran " + mc.screen + " ; " + etatDe(DEV),
                () -> "session fermée, écran " + mc.screen);
    }

    /** Une fenêtre de mesure de la batterie : Δ de charge sur Δ de tics du serveur, pour les deux bouts. */
    private static long[] releveBatterie(String nom) {
        Map<String, String> e = lire(rcon("e2etel facetime etat " + nom + " " + xyz(mairie()) + " " + xyz(lagon())));
        return new long[] {num(e, "pile"), num(e, "tic")};
    }

    private static void faceTime() {
        pas("FaceTime : trafic des antennes avant l'appel relevé (la veille)", () -> {}, () -> ecoule() >= 0.3, () -> "", () -> {
            Map<String, String> e = sonde("e2etel facetime etat " + PHOTOGRAPHE + " " + xyz(mairie()) + " " + xyz(lagon()));
            attendu(reponse, "appel", "0", "traficA", "0", "traficB", "0", "appelsA", "0", "visiosA", "0", "appelsB", "0", "visiosB", "0");
            VU.put("t4VeilleA", e.get("totalA"));
            VU.put("t4VeilleB", e.get("totalB"));
            VU.put("t4DrainAppel", e.get("drainAppel"));
            VU.put("t4DrainVisio", e.get("drainVisio"));
            return "la veille : " + sans(reponse);
        });
        pas("FaceTime : Photographe compose en FaceTime (vrai geste DIAL_FACETIME) : ça sonne, aucune caméra pendant la sonnerie", () ->
                reponse = rcon("e2etel facetime composer " + PHOTOGRAPHE + " " + FONDATRICE), () -> ecoule() >= 1.0, () -> "", () -> {
                    attendu(reponse, "etat", "RINGING", "cameraAppelant", "false", "cameraAppele", "false");
                    Map<String, String> e = lire(rcon("e2etel facetime etat " + PHOTOGRAPHE + " " + xyz(mairie()) + " " + xyz(lagon())));
                    attendu(rcon("e2etel facetime etat " + PHOTOGRAPHE + " " + xyz(mairie()) + " " + xyz(lagon())), "traficA", "9", "appelsA", "1",
                            "visiosA", "0", "traficB", "9", "appelsB", "1", "visiosB", "0");
                    return "sonne : " + sans(reponse) + " ; une poignée d'appel sur chaque antenne (" + e.get("traficA") + " FE/t)";
                });
        pas("FaceTime : Fondatrice décroche : la caméra de l'appelant s'allume ; les deux antennes passent à 24 FE/t, une seule poignée FACETIME", () -> {
            reponse = rcon("e2etel facetime tete " + PHOTOGRAPHE + " 20") + " | " + rcon("e2etel facetime decrocher " + FONDATRICE);
        }, () -> ecoule() >= 1.5, () -> "", () -> {
            attendu(reponse.split(" \\| ")[1], "etat", "ACTIVE", "cameraAppelant", "true", "cameraAppele", "false");
            String e = rcon("e2etel facetime etat " + PHOTOGRAPHE + " " + xyz(mairie()) + " " + xyz(lagon()));
            attendu(e, "traficA", "24", "appelsA", "0", "visiosA", "1", "traficB", "24", "appelsB", "0", "visiosB", "1");
            return "en FaceTime : " + sans(e);
        });
        pas("FaceTime : Fondatrice reçoit le profil puis la pose (tangage 20) ; Photographe ne reçoit rien de lui-même", () ->
                reponse = rcon("e2etel facetime poses " + FONDATRICE) + " | " + rcon("e2etel facetime poses " + PHOTOGRAPHE),
                () -> ecoule() >= 0.3, () -> "", () -> {
                    String[] r = reponse.split(" \\| ");
                    attendu(r[0], "profils", "1", "tangage", "20");
                    attendu(r[1], "profils", "0", "poses", "0");
                    if (num(lire(r[0]), "poses") < 1) {
                        throw new IllegalStateException(sans(reponse));
                    }
                    return "Fondatrice : " + sans(r[0]) + " ; Photographe : " + sans(r[1]);
                });
        pas("FaceTime : Photographe parle (micro simulé) : « parle » vrai dans la pose reçue par Fondatrice", () -> {
            rcon("e2etel facetime poses " + FONDATRICE);
            rcon("e2etel facetime tete " + PHOTOGRAPHE + " -15");
            rcon("e2etel facetime parler " + PHOTOGRAPHE);
        }, () -> ecoule() >= 0.4, () -> "", () -> {
            sonde("e2etel facetime poses " + FONDATRICE);
            attendu(reponse, "tangage", "-15", "parleUneFois", "true", "profils", "0");
            return sans(reponse);
        });
        pas("FaceTime : écrans fermés, batterie des deux bouts relevée au départ d'une fenêtre de 6 s", () -> {
            rcon("e2etel msg fermer " + PHOTOGRAPHE);
            rcon("e2etel msg fermer " + FONDATRICE);
        }, () -> ecoule() >= 1.5, () -> "", () -> {
            VU.put("t4Pile0P", Arrays.toString(releveBatterie(PHOTOGRAPHE)));
            VU.put("t4Pile0F", Arrays.toString(releveBatterie(FONDATRICE)));
            return "départ : Photographe " + VU.get("t4Pile0P") + ", Fondatrice " + VU.get("t4Pile0F") + " (charge, tic)";
        });
        pas("FaceTime : après 6 s, la batterie des deux bouts baisse au rythme du FaceTime (4 FE par tic, au bloc de vingt tics près)", () -> {},
                () -> ecoule() >= 6.0, () -> "", () -> {
                    return verifierBatterie("FaceTime", "t4DrainVisio");
                });

        pas("FaceTime : Fondatrice allume sa caméra : les deux se voient ; toujours une seule poignée à 24 FE/t", () -> {
            rcon("e2etel facetime poses " + PHOTOGRAPHE);
            reponse = rcon("e2etel facetime camera " + FONDATRICE + " true");
        }, () -> ecoule() >= 1.5, () -> "", () -> {
            attendu(reponse, "cameraAppelant", "true", "cameraAppele", "true");
            String e = rcon("e2etel facetime etat " + PHOTOGRAPHE + " " + xyz(mairie()) + " " + xyz(lagon()));
            attendu(e, "traficA", "24", "visiosA", "1", "appelsA", "0", "traficB", "24", "visiosB", "1");
            String p = rcon("e2etel facetime poses " + PHOTOGRAPHE);
            attendu(p, "profils", "1");
            return "deux caméras : " + sans(e) + " ; Photographe reçoit le profil de Fondatrice : " + sans(p);
        });
        pas("FaceTime : les deux coupent leur caméra : retour à 9 FE/t (appel), poignée d'appel seule, plus aucune pose envoyée", () -> {
            rcon("e2etel facetime camera " + PHOTOGRAPHE + " false");
            rcon("e2etel facetime camera " + FONDATRICE + " false");
        }, () -> ecoule() >= 1.5, () -> "", () -> {
            String e = rcon("e2etel facetime etat " + PHOTOGRAPHE + " " + xyz(mairie()) + " " + xyz(lagon()));
            attendu(e, "etat", "ACTIVE", "cameraAppelant", "false", "cameraAppele", "false", "traficA", "9", "appelsA", "1", "visiosA", "0",
                    "traficB", "9", "appelsB", "1", "visiosB", "0");
            // Les compteurs de poses se vident à la lecture : ce qui est arrivé avant la coupure ne compte pas pour le pas suivant.
            rcon("e2etel facetime poses " + FONDATRICE);
            rcon("e2etel facetime poses " + PHOTOGRAPHE);
            return "caméras coupées : " + sans(e);
        });
        pas("FaceTime : caméras coupées, écrans fermés, Photographe bouge la tête et parle : aucune pose ni à Fondatrice ni à lui", () -> {
            rcon("e2etel msg fermer " + PHOTOGRAPHE);
            rcon("e2etel msg fermer " + FONDATRICE);
            rcon("e2etel facetime tete " + PHOTOGRAPHE + " 30");
            rcon("e2etel facetime parler " + PHOTOGRAPHE);
        }, () -> ecoule() >= 1.5, () -> "", () -> {
            String a = rcon("e2etel facetime poses " + FONDATRICE);
            String b = rcon("e2etel facetime poses " + PHOTOGRAPHE);
            attendu(a, "profils", "0", "poses", "0");
            attendu(b, "profils", "0", "poses", "0");
            VU.put("t4Pile0P", Arrays.toString(releveBatterie(PHOTOGRAPHE)));
            VU.put("t4Pile0F", Arrays.toString(releveBatterie(FONDATRICE)));
            return "rien reçu : " + sans(a) + " ; " + sans(b);
        });
        pas("FaceTime : après 6 s sans caméra, la batterie baisse au rythme d'un appel (2 FE par tic)", () -> {},
                () -> ecoule() >= 6.0, () -> "", () -> verifierBatterie("appel", "t4DrainAppel"));

        pas("FaceTime : Photographe rallume sa caméra : de nouveau 24 FE/t sur les deux antennes", () ->
                rcon("e2etel facetime camera " + PHOTOGRAPHE + " true"), () -> ecoule() >= 1.5, () -> "", () -> {
                    String e = rcon("e2etel facetime etat " + PHOTOGRAPHE + " " + xyz(mairie()) + " " + xyz(lagon()));
                    attendu(e, "traficA", "24", "visiosA", "1", "traficB", "24", "visiosB", "1");
                    return "en FaceTime avant de raccrocher : " + sans(e);
                });
        pas("FaceTime : Fondatrice raccroche (vrai geste HANGUP) : plus d'appel, plus aucune poignée, consommation des deux antennes revenue à la veille, plus de pose", () -> {
            rcon("e2etel facetime raccrocher " + FONDATRICE);
            rcon("e2etel facetime poses " + FONDATRICE);
            rcon("e2etel facetime tete " + PHOTOGRAPHE + " -5");
        }, () -> ecoule() >= 1.5, () -> "", () -> {
            String e = rcon("e2etel facetime etat " + PHOTOGRAPHE + " " + xyz(mairie()) + " " + xyz(lagon()));
            attendu(e, "appel", "0", "etat", "-", "traficA", "0", "appelsA", "0", "visiosA", "0", "traficB", "0", "appelsB", "0", "visiosB", "0",
                    "totalA", VU.get("t4VeilleA"), "totalB", VU.get("t4VeilleB"));
            String poses = rcon("e2etel facetime poses " + FONDATRICE);
            attendu(poses, "profils", "0", "poses", "0");
            String f = rcon("e2etel facetime etat " + FONDATRICE + " " + xyz(mairie()) + " " + xyz(lagon()));
            attendu(f, "appel", "0");
            return "après l'appel : " + sans(e) + " ; " + sans(poses);
        });
    }

    /** Les deux bouts ont perdu de la batterie au rythme voulu depuis la fenêtre relevée (un bloc de vingt tics près). */
    private static String verifierBatterie(String genre, String cleDrain) {
        long drain = Long.parseLong(VU.get(cleDrain));
        StringBuilder sb = new StringBuilder();
        for (String nom : new String[] {PHOTOGRAPHE, FONDATRICE}) {
            long[] avant = parseReleve(VU.get(nom.equals(PHOTOGRAPHE) ? "t4Pile0P" : "t4Pile0F"));
            long[] apres = releveBatterie(nom);
            long tics = apres[1] - avant[1];
            long perdu = avant[0] - apres[0];
            long attendu = drain * tics;
            if (tics < 100 || Math.abs(perdu - attendu) > drain * 20) {
                throw new IllegalStateException(nom + " en " + genre + " : " + perdu + " FE perdus en " + tics + " tics (attendu " + attendu
                        + " FE à " + drain + " FE/tic, au bloc de vingt tics près)");
            }
            sb.append(nom).append(" ").append(perdu).append(" FE en ").append(tics).append(" tics (attendu ").append(attendu).append(") ; ");
        }
        return genre + " : " + sb;
    }

    private static long[] parseReleve(String texte) {
        String[] t = texte.replace("[", "").replace("]", "").split(",");
        return new long[] {Long.parseLong(t[0].trim()), Long.parseLong(t[1].trim())};
    }

    // ------------------------------------------------------------------------------------------------
    // Relance : photos, galeries, fils et retrait relus, balayage de minuit joué, FaceTime sans trace
    // ------------------------------------------------------------------------------------------------

    /** Ce que le serveur dit de chaque photo du premier passage, comparé à ce qui était vivant à l'arrêt ; vide si tout est bon. */
    private static String verdictPhotos() {
        Map<String, String> f = lireFichier();
        List<String> toutes = new ArrayList<>(List.of(f.get("t4P1")));
        toutes.addAll(liste(f.get("t4Ids")));
        List<String> vivantesArret = liste(f.get("t4Vivantes"));
        int attendues = 0;
        for (String id : toutes) {
            Map<String, String> r = lire(rcon("e2etel photo etat " + id + " " + PHOTOGRAPHE));
            if (id.equals(f.get("t4Retiree"))) {
                if (!"true".equals(r.get("entree")) || !"false".equals(r.get("vivante")) || !"false".equals(r.get("fichier"))) {
                    return "photo retirée par l'équipe revenue ou fichier présent : " + r;
                }
            } else if (id.equals(f.get("t4Orpheline"))) {
                // Balayée au démarrage (horloge d'un jour plus tard) ; peut l'avoir été plus tôt (minuit joué par l'étape du trésor).
                if (!"false".equals(r.get("entree")) || !"false".equals(r.get("fichier"))) {
                    return "photo orpheline pas encore balayée : " + r;
                }
            } else {
                attendues++;
                if (!vivantesArret.contains(id) || !"true".equals(r.get("vivante")) || !"true".equals(r.get("fichier"))) {
                    return "photo gardée disparue ou sans fichier : " + id + " " + r;
                }
            }
        }
        Map<String, String> q = lire(rcon("e2etel photo etat " + toutes.get(0) + " " + PHOTOGRAPHE));
        return num(q, "quota") == attendues ? "" : "quota " + q.get("quota") + " (attendu " + attendues + ")";
    }

    /** Les photos gardées du premier passage (ni la retirée ni l'orpheline) : identifiant et empreinte. */
    private static List<String[]> gardees(Map<String, String> f) {
        List<String[]> out = new ArrayList<>();
        out.add(new String[] {f.get("t4P1"), f.get("t4Sha1")});
        List<String> ids = liste(f.get("t4Ids"));
        List<String> shas = liste(f.get("t4Shas"));
        for (int i = 0; i < ids.size(); i++) {
            if (!ids.get(i).equals(f.get("t4Retiree")) && !ids.get(i).equals(f.get("t4Orpheline"))) {
                out.add(new String[] {ids.get(i), shas.get(i)});
            }
        }
        return out;
    }

    private static void photosRelance() {
        pas("Relance (photos) : Photographe revient dans l'aire A : sa carte de Mairie vit toujours", () ->
                reponse = rcon("e2etel entrer " + PHOTOGRAPHE + " " + xyz(p(8, 0, 6))), () -> ecoule() >= 0.8, () -> "", () -> {
                    Map<String, String> e = etatDe(PHOTOGRAPHE);
                    if (!"ACTIVE".equals(e.get("sim")) || !MAIRIE.equals(e.get("operateur"))) {
                        throw new IllegalStateException(sans(reponse) + " ; " + e);
                    }
                    return "Photographe : " + e.get("sim") + ", " + e.get("operateur");
                });
        pasD(40, "Relance (photos) : photos relues au serveur : celles gardées vivantes, la retirée toujours retirée (fichier effacé), l'orpheline balayée au démarrage, quota juste",
                () -> {}, () -> verdictPhotos().isEmpty(), E2eTelephone::verdictPhotos, () -> {
                    Map<String, String> f = lireFichier();
                    return "retirée " + f.get("t4Retiree").substring(0, 8) + " toujours retirée, orpheline " + f.get("t4Orpheline").substring(0, 8)
                            + " balayée, vivantes à l'arrêt " + liste(f.get("t4Vivantes")).size();
                });
        pasD(30, "Relance (photos) : les fichiers gardés sont relus sur le fil des entrées-sorties : octets identiques à ceux du premier passage", () -> {},
                () -> {
                    for (String[] paire : gardees(lireFichier())) {
                        if (!"true".equals(sonde("e2etel photo relu " + paire[0] + " " + paire[1] + " false").get("pret"))) {
                            return false;
                        }
                    }
                    return true;
                }, () -> "relectures pas finies", () -> {
                    int bons = 0;
                    for (String[] paire : gardees(lireFichier())) {
                        attendu(rcon("e2etel photo relu " + paire[0] + " " + paire[1] + " false"), "present", "true", "identique", "true");
                        bons++;
                    }
                    return bons + " fichiers relus, identiques à ceux envoyés au premier passage";
                });
        pas("Relance (photos) : galeries relues : celle de Photographe (4 photos), celle de Fondatrice (la première seulement) ; fils relus identiques, photo retirée marquée", () -> {},
                () -> ecoule() >= 0.3, () -> "", () -> {
                    Map<String, String> f = lireFichier();
                    String telP = lire(rcon("e2etel photo telid " + PHOTOGRAPHE)).get("phone");
                    String gP = lire(rcon("e2etel photo galerie " + telP)).get("ids");
                    String gF = lire(rcon("e2etel photo galerie " + f.get("t4PhoneFondatrice"))).get("ids");
                    String filP = lire(rcon("e2etel photo fil " + PHOTOGRAPHE + " " + FONDATRICE + " false")).get("reg");
                    String filF = lire(rcon("e2etel photo fil " + FONDATRICE + " " + PHOTOGRAPHE + " false")).get("reg");
                    if (!gP.equals(f.get("t4GaleriePhotographe")) || !gF.equals(f.get("t4GalerieFondatrice"))) {
                        throw new IllegalStateException("galeries : " + gP + " et " + gF + " (avant l'arrêt " + f.get("t4GaleriePhotographe") + " et "
                                + f.get("t4GalerieFondatrice") + ")");
                    }
                    if (!filP.equals(f.get("t4FilPhotographe")) || !filF.equals(f.get("t4FilFondatrice")) || !filP.contains(f.get("t4Retiree") + ":SENT:true")) {
                        throw new IllegalStateException("fils : " + filP + " et " + filF + " (avant l'arrêt " + f.get("t4FilPhotographe") + " et "
                                + f.get("t4FilFondatrice") + ")");
                    }
                    return "galeries identiques (" + liste(gP).size() + " et " + liste(gF).size() + " photos), fils identiques : " + filP;
                });
        pas("Relance (photos) : minuit : une photo sans aucune citation, vieillie, et le jour du dernier balayage reculé (le crochet du tic joue le balayage)", () ->
                reponse = rcon("e2etel photo orpheline " + PHOTOGRAPHE), () -> ecoule() >= 0.8, () -> "", () -> {
                    attendu(reponse, "issue", "STORED");
                    VU.put("t4Minuit", lire(reponse).get("photo"));
                    Map<String, String> e = lire(rcon("e2etel photo etat " + VU.get("t4Minuit") + " " + PHOTOGRAPHE));
                    if (!"true".equals(e.get("fichier")) || !"true".equals(e.get("vivante"))) {
                        throw new IllegalStateException("orpheline pas écrite : " + e);
                    }
                    return "orpheline rangée : " + sans(reponse) + " ; état " + e;
                });
        pasD(40, "Relance (photos) : le balayage de minuit supprime l'orpheline (entrée et fichier partis), les photos citées restent, le quota revient", () ->
                reponse = rcon("e2etel photo minuit " + VU.get("t4Minuit")),
                () -> ecoule() >= 1.0 && "false".equals(lire(rcon("e2etel photo etat " + VU.get("t4Minuit") + " " + PHOTOGRAPHE)).get("entree")),
                () -> reponse + " ; " + sans(rcon("e2etel photo etat " + VU.get("t4Minuit") + " " + PHOTOGRAPHE)), () -> {
                    Map<String, String> e = lire(rcon("e2etel photo etat " + VU.get("t4Minuit") + " " + PHOTOGRAPHE));
                    String reste = verdictPhotos();
                    if (!"false".equals(e.get("fichier")) || !reste.isEmpty()) {
                        throw new IllegalStateException("après minuit : " + e + " ; " + reste);
                    }
                    return "minuit joué (" + sans(reponse) + ") : orpheline supprimée, photos gardées intactes, quota " + e.get("quota");
                });
        pas("Relance (FaceTime) : aucun appel ni poignée ne survit à l'arrêt : les deux antennes à 0 FE/t de trafic", () -> {},
                () -> ecoule() >= 0.3, () -> "", () -> {
                    String a = rcon("e2etel facetime trafic " + xyz(mairie()));
                    String b = rcon("e2etel facetime trafic " + xyz(lagon()));
                    attendu(a, "trafic", "0", "appels", "0", "visios", "0", "appelsEnCours", "0");
                    attendu(b, "trafic", "0", "appels", "0", "visios", "0", "appelsEnCours", "0");
                    return "Mairie : " + sans(a) + " ; Lagon : " + sans(b);
                });
        galerieDeDev("Relance : ", true);
    }

    // ================================================================================================
    // Premier passage
    // ================================================================================================

    static void premierePhase() {
        relever("");
        pas("Origine de l'aire choisie (antennes sur la première colonne de leur chunk, sources dans le même chunk)", () -> {
            int x = depart.getX() + 640;
            x -= Math.floorMod(x + 2, 16);
            // Aligné en z aussi (relecture de la tâche 13, N1) : Mairie en z mod 16 = 4, sa source en 2, celle de Lagon en 3.
            int z = depart.getZ() + 640;
            z -= Math.floorMod(z, 16);
            o = new BlockPos(x, Y_AIRE, z);
        }, () -> true, () -> "", () -> {
            if (!new ChunkPos(mairie()).equals(new ChunkPos(sourceMairie()))
                    || !new ChunkPos(lagon()).equals(new ChunkPos(sourceLagon()))) {
                throw new IllegalStateException("une source hors du chunk de son antenne : Mairie " + new ChunkPos(mairie())
                        + ", sa source " + new ChunkPos(sourceMairie()) + " ; Lagon " + new ChunkPos(lagon()) + ", sa source "
                        + new ChunkPos(sourceLagon()));
            }
            return "Mairie en " + court(mairie()) + " (x mod 16 = " + Math.floorMod(mairie().getX(), 16) + ", z mod 16 = "
                    + Math.floorMod(mairie().getZ(), 16) + "), chunk " + new ChunkPos(mairie()) + " comme sa source ; Lagon en "
                    + court(lagon()) + " (x mod 16 = " + Math.floorMod(lagon().getX(), 16) + "), chunk " + new ChunkPos(lagon())
                    + " comme sa source";
        });
        allerALAire("");
        pas("Deux aires closes, couvertes et éclairées (A : Mairie et l'allée de Dev ; B : Lagon, un autre chunk)", () -> {
            rcon("difficulty peaceful");
            rcon("gamerule doMobSpawning false");
            rcon("kill @e[type=!player,x=" + (o.getX() - 1) + ",y=" + (o.getY() - 1) + ",z=" + (o.getZ() - 1) + ",dx=57,dy=6,dz=11]");
            rcon("fill " + xyz(p(-1, -1, -1)) + " " + xyz(p(15, 4, 9)) + " stone hollow");
            rcon("fill " + xyz(p(47, -1, -1)) + " " + xyz(p(55, 4, 9)) + " stone hollow");
            for (int x = 1; x <= 13; x += 4) {
                rcon("setblock " + xyz(p(x, 4, 4)) + " glowstone");
                rcon("setblock " + xyz(p(x, 4, 7)) + " glowstone");
            }
            rcon("setblock " + xyz(p(52, 4, 4)) + " glowstone");
        }, () -> ecoule() >= 1.0 && mc.level.getBlockState(p(-1, 2, 4)).is(net.minecraft.world.level.block.Blocks.STONE)
                && mc.level.getBlockState(p(15, 4, 4)).is(net.minecraft.world.level.block.Blocks.STONE),
                () -> "murs " + mc.level.getBlockState(p(-1, 2, 4)), () -> "aires closes : A " + court(p(-1, -1, -1)) + " a "
                        + court(p(15, 4, 9)) + ", B " + court(p(47, -1, -1)) + " a " + court(p(55, 4, 9)));

        // --- Lagon : fondée par Fondatrice (simulée), sa source d'énergie créative, sa propre ligne.
        pas("Fondatrice (simulée) entre, pose son antenne et fonde « " + LAGON + " » par la console ; sa source est posée", () -> {
            reponse = rcon("e2etel entrer " + FONDATRICE + " " + xyz(p(52, 0, 6))) + " | "
                    + rcon("e2etel fonder " + FONDATRICE + " " + xyz(lagon()) + " " + LAGON) + " | "
                    + rcon("e2etel source " + xyz(sourceLagon()) + " true") + " | "
                    + rcon("e2etel cartes " + LAGON + " 40");
        }, () -> ecoule() >= 1.0, () -> "", () -> {
            String[] r = reponse.split(" \\| ");
            if (!"true".equals(lire(r[0]).get("sansDepart")) || !"FOUNDED".equals(lire(r[1]).get("resultat"))
                    || !r[2].contains("creative_energy") || num(lire(r[3]), "total") != 40) {
                throw new IllegalStateException(reponse);
            }
            return "Lagon : " + sans(reponse);
        });
        pasD(20, "Lagon en service (sa source la nourrit)", () -> {},
                () -> ecoule() >= 1.0 && "1".equals(operateurLu(LAGON).get("enService")),
                () -> "Lagon " + operateurLu(LAGON) + " ; antenne " + antenneLue(lagon()),
                () -> "Lagon en service : " + antenneLue(lagon()));
        pas("Fondatrice prend un téléphone, s'émet une carte de Lagon et la glisse", () -> {
            reponse = rcon("e2etel telephone " + FONDATRICE) + " | " + rcon("e2etel emettre " + FONDATRICE) + " | "
                    + rcon("e2etel glisser " + FONDATRICE);
        }, () -> ecoule() >= 0.5, () -> "", () -> {
            Map<String, String> e = etatDe(FONDATRICE);
            if (!"ACTIVE".equals(e.get("sim")) || !LAGON.equals(e.get("operateur")) || num(e, "barres") != 4) {
                throw new IllegalStateException(reponse + " ; " + e);
            }
            return "Fondatrice : " + sans(reponse) + " ; son telephone : sim " + e.get("sim") + ", " + e.get("operateur") + ", "
                    + e.get("barres") + " barres";
        });

        // --- Dev ingénieur : sans outil, pas de panneau sur l'antenne d'un autre ; avec l'outil, le panneau.
        survie("");
        pas("Dev, outil de maintenance absent des deux mains, se place devant l'antenne de Lagon", () -> {
            placerJoueur(alleeB(), 90, 20);
        }, () -> ecoule() >= 0.8 && pres(alleeB()), () -> "joueur en " + mc.player.blockPosition(), () -> {
            if (compter(OUTIL) > 0 || !mc.player.getOffhandItem().isEmpty()) {
                throw new IllegalStateException("Dev porte deja un outil de maintenance");
            }
            return "Dev devant Lagon, sans outil";
        });
        pasD(10, "Clic droit sur l'antenne de Lagon sans outil : aucun panneau (« Antenne de Lagon »)", () -> {
            chatAvant = CHAT.size();
            tenirVide();
            clic(lagon(), Direction.EAST);
        }, () -> ecoule() >= 2.0 && chatCompte("message.oneforallsurvival.antenna.of", chatAvant) >= 1,
                () -> "le clic n'a rien rendu (aucun « antenna.of ») : chat " + CHAT.subList(chatAvant, CHAT.size()), () -> {
            Map<String, String> e = etatDe(DEV);
            if (panneauOuvert() || !"false".equals(e.get("panneau"))) {
                throw new IllegalStateException("panneau ouvert sans outil : ecran " + mc.screen + " ; " + e);
            }
            return "sans outil : aucun panneau (client " + mc.screen + ", serveur panneau=" + e.get("panneau") + ") ; message "
                    + CHAT.subList(chatAvant, CHAT.size()) + " (« " + tr("message.oneforallsurvival.antenna.of", LAGON) + " »)";
        });
        pas("Dev reçoit l'outil de maintenance dans sa main secondaire", () ->
                rcon("item replace entity " + nom() + " weapon.offhand with " + OUTIL),
                () -> mc.player.getOffhandItem().is(dev.oneforallsurvival.repair.RepairRegistry.MAINTENANCE_TOOL.get()),
                () -> "seconde main " + mc.player.getOffhandItem(), () -> "outil de maintenance en seconde main");
        ouvrirPanneau("Avec l'outil : ", E2eTelephone::alleeB, 90, E2eTelephone::lagon);
        pas("Panneau de Lagon pour l'ingénieur : ni cartes ni tarif à lui ; deux pages de cartes", () -> {}, () -> ecoule() >= 0.5,
                () -> "", () -> {
                    OperatorView v = vue();
                    if (!LAGON.equals(v.name()) || v.rights().cards() || v.rights().tariff() || v.rights().till() || v.cardPages() != 2) {
                        throw new IllegalStateException("vue " + v.name() + " droits " + v.rights() + " pages " + v.cardPages());
                    }
                    return "panneau de Lagon ouvert par l'ingenieur outille : droits " + v.rights() + ", " + v.cardTotal() + " cartes sur "
                            + v.cardPages() + " pages ; antennes " + antennesVues(v);
                });
        pas("Onglet « Cartes » (vrai clic)", () -> onglet(OperatorPanelLayout.Tab.CARDS),
                () -> panneauOuvert() && panneau().tab() == OperatorPanelLayout.Tab.CARDS && ecoule() >= 0.5, () -> "onglet " + panneau().tab(),
                () -> "onglet Cartes : page " + (vue().cardPage() + 1) + " sur " + vue().cardPages() + " ; capture "
                        + capturer("t2_panneau_lagon_cartes_page1"));
        pas("Page suivante des cartes (vrai clic, après la molette jusqu'en bas de la liste)", () -> {
            // La molette (trois lignes par cran) jusqu'à ce que le bouton de page soit à l'écran, en bas des 32 cartes.
            double[] c = null;
            for (int i = 0; i < 80 && c == null; i++) {
                mc.screen.mouseScrolled(mc.getWindow().getGuiScaledWidth() / 2.0, mc.getWindow().getGuiScaledHeight() / 2.0, -1);
                c = panneau().centreOf(null, Action.PAGE, "");
            }
            // Sur la première page, le seul bouton de page est « Suivante ».
            cliquerEn(c, "page suivante");
        }, () -> panneauOuvert() && vue().cardPage() == 1 && ecoule() >= 0.8, () -> "page " + vue().cardPage(),
                () -> "page " + (vue().cardPage() + 1) + " sur " + vue().cardPages() + " : " + vue().cards().size() + " carte(s) ; capture "
                        + capturer("t2_panneau_lagon_cartes_page2"));
        pas("Échap ferme le panneau de Lagon", () -> panneau().keyPressed(GLFW.GLFW_KEY_ESCAPE, 1, 0),
                () -> !panneauOuvert() && ecoule() >= 0.8 && "false".equals(etatDe(DEV).get("panneau")), () -> "ecran " + mc.screen,
                () -> "Echap : panneau ferme, le serveur le sait");

        // --- Mairie : pose par Dev (vrai clic), nom tapé au panneau.
        pas("Dev reçoit deux antennes et se place dans l'allée de l'aire A", () -> {
            rcon("give " + nom() + " " + ANTENNE + " 2");
            placerJoueur(alleeA(), 90, 30);
        }, () -> ecoule() >= 1.0 && pres(alleeA()) && compter(ANTENNE) >= 2, () -> "antennes " + compter(ANTENNE), null);
        pas("Dev pose son antenne d'un vrai clic droit sur le sol", () -> {
            tenir(ANTENNE);
            clic(mairie().below(), Direction.UP);
        }, () -> ecoule() >= 1.0 && mc.level.getBlockState(mairie()).is(PhoneRegistry.ANTENNA.get()),
                () -> "bloc " + mc.level.getBlockState(mairie()), () -> "antenne posee par Dev en " + court(mairie()) + " ; serveur : "
                        + sans(rcon("e2etel antenne " + xyz(mairie()))));
        ouvrirPanneau("Antenne neuve : ", E2eTelephone::alleeA, 90, E2eTelephone::mairie);
        pas("Antenne neuve : le panneau demande un nom ; Dev tape « " + MAIRIE + " » et appuie sur Entrée", () -> {
            if (!vue().operatorId().isEmpty() || !vue().rights().name()) {
                throw new IllegalStateException("antenne deja fondee ou sans droit au nom : " + vue().rights());
            }
            VU.put("neuve", capturer("t2_panneau_antenne_neuve"));
            taper(MAIRIE);
            panneau().keyPressed(GLFW.GLFW_KEY_ENTER, 28, 0);
        }, () -> panneauOuvert() && MAIRIE.equals(vue().name()) && ecoule() >= 1.0, () -> "vue « " + vue().name() + " »", () -> {
            Map<String, String> m = operateurLu(MAIRIE);
            if (!("[" + MAIRIE + "]").equals(m.get("nom")) || !DEV.equals(m.get("fondateur"))) {
                throw new IllegalStateException("operateur " + m);
            }
            fondee = System.currentTimeMillis();
            return "nom tape (" + MAIRIE.length() + " caracteres) et Entree : le serveur fonde " + m.get("nom") + " au nom de " + m.get("fondateur")
                    + " ; ligne d'etat « " + panneau().status() + " » ; captures " + VU.get("neuve") + ", " + capturer("t2_panneau_mairie_fondee");
        });

        // --- Le fil de Crafts & Additions de la source à l'antenne.
        // Revue de la tâche 13 (C1) : la source ne touche pas l'antenne ; sans fil, rien ne passe (réserve vide, hors
        // service) ; la bobine tirée, l'antenne se remplit par le fil seul.
        pasD(15, "Source d'énergie créative à deux blocs de l'antenne, connecteurs posés sur le dessus, sans fil : rien ne passe (3 s)", () -> {
            fermer();
            reponse = rcon("e2etel source " + xyz(sourceMairie()) + " true") + " | " + rcon("e2etel fil " + xyz(sourceMairie()) + " "
                    + xyz(mairie()) + " 1");
        }, () -> ecoule() >= 3.0, () -> reponse, () -> {
            Map<String, String> a = antenneLue(mairie());
            String journal = reponse.toLowerCase(java.util.Locale.ROOT);
            if (!"false".equals(a.get("enService")) || num(a, "reserve") != 0 || !"0".equals(operateurLu(MAIRIE).get("enService"))
                    || !reponse.contains("creative_energy") || journal.split("connector_sur", -1).length - 1 != 2) {
                throw new IllegalStateException("sans fil : " + a + " ; " + reponse);
            }
            return "sans fil (source a " + court(sourceMairie()) + ", antenne a " + court(mairie()) + ", un bloc d'air entre elles) : "
                    + sans(reponse) + " ; antenne : enService=" + a.get("enService") + ", reserve=" + a.get("reserve") + ", etat " + a.get("etat");
        });
        pasD(30, "Bobine de cuivre tirée d'un connecteur à l'autre : l'antenne de Mairie se remplit par le fil et entre en service", () ->
                reponse = rcon("e2etel fil " + xyz(sourceMairie()) + " " + xyz(mairie()) + " 2"),
                () -> ecoule() >= 1.0 && "1".equals(operateurLu(MAIRIE).get("enService")) && num(antenneLue(mairie()), "reserve") > 0,
                () -> reponse + " ; antenne " + antenneLue(mairie()), () -> {
                    String journal = reponse.toLowerCase(java.util.Locale.ROOT);
                    if (!journal.contains("connector:pull,connector:push") || journal.split("->_consume", -1).length - 1 < 2) {
                        throw new IllegalStateException("bobine : " + reponse);
                    }
                    return "fil tire (deux clics de bobine CONSUME) : " + sans(reponse) + " ; Mairie en service par le fil : "
                            + sans(rcon("e2etel antenne " + xyz(mairie())));
                });
        // --- Le tarif du lendemain.
        ouvrirPanneau("Tarif : ", E2eTelephone::alleeA, 90, E2eTelephone::mairie);
        pas("Onglet « Tarif » (vrai clic)", () -> onglet(OperatorPanelLayout.Tab.TARIFF),
                () -> panneauOuvert() && panneau().tab() == OperatorPanelLayout.Tab.TARIFF && ecoule() >= 0.5, () -> "onglet " + panneau().tab(),
                null);
        pas("Clic dans le champ du tarif ; Dev tape " + TARIF, () -> {
            cliquerEn(panneau().centreOf(null, null, ""), "champ du tarif");
            taper(Long.toString(TARIF));
        }, () -> ecoule() >= 0.5, () -> "", null);
        pas("Clic sur « Enregistrer » : le tarif vaut au lendemain", () -> bouton(Action.SET_TARIFF, ""),
                () -> panneauOuvert() && vue().nextTariff() != null && vue().nextTariff() == TARIF && ecoule() >= 1.0,
                () -> "demain " + vue().nextTariff(), () -> {
                    String attendu = tr(PANNEAU + "tariff_set", CoinMath.format(TARIF));
                    Map<String, String> m = operateurLu(MAIRIE);
                    if (!attendu.equals(panneau().status()) || vue().tariff() != 0 || num(m, "tarifDemain") != TARIF || num(m, "tarif") != 0) {
                        throw new IllegalStateException("ligne « " + panneau().status() + " » (attendu « " + attendu + " ») ; tarif du jour "
                                + vue().tariff() + " ; serveur " + m);
                    }
                    VU.put("jourTarif", lire(rcon("e2etel jour")).get("jour"));
                    return "tarif tape (" + TARIF + ") et enregistre : ligne d'etat « " + panneau().status() + " », tarif du jour "
                            + fmt(vue().tariff()) + " ; serveur : tarif " + m.get("tarif") + ", demain " + m.get("tarifDemain") + " (jour "
                            + VU.get("jourTarif") + ") ; capture " + capturer("t2_panneau_tarif_au_lendemain");
                });

        // --- Demandes de carte (Usager et Voisin, par leur feuille « Carte SIM »).
        pas("Usager et Voisin (simulés) entrent dans l'aire A, prennent un téléphone et demandent une carte à Mairie", () -> {
            reponse = rcon("e2etel entrer " + USAGER + " " + xyz(p(10, 0, 6))) + " | " + rcon("e2etel telephone " + USAGER) + " | "
                    + rcon("e2etel demander " + USAGER + " " + MAIRIE) + " | " + rcon("e2etel entrer " + VOISIN + " " + xyz(p(12, 0, 6)))
                    + " | " + rcon("e2etel telephone " + VOISIN) + " | " + rcon("e2etel demander " + VOISIN + " " + MAIRIE);
        }, () -> ecoule() >= 1.5 && panneauOuvert() && vue().requests().size() == 2, () -> reponse + " ; demandes vues "
                + (panneauOuvert() ? vue().requests().size() : -1), () -> {
                    for (OperatorView.RequestLine r : vue().requests()) {
                        if (USAGER.equals(r.playerName())) {
                            idDemandeUsager = r.id().toString();
                        } else if (VOISIN.equals(r.playerName())) {
                            idDemandeVoisin = r.id().toString();
                        }
                    }
                    String[] r = reponse.split(" \\| ");
                    if (!"SIM_REQUESTED".equals(lire(r[2]).get("dernier")) || !"SIM_REQUESTED".equals(lire(r[5]).get("dernier"))
                            || idDemandeUsager.isEmpty() || idDemandeVoisin.isEmpty()) {
                        throw new IllegalStateException(reponse);
                    }
                    return "demandes faites par la feuille (REQUEST_SIM) : " + sans(reponse) + " ; le panneau de Dev les montre a son relevé";
                });
        pas("Onglet « Cartes » (vrai clic)", () -> onglet(OperatorPanelLayout.Tab.CARDS),
                () -> panneauOuvert() && panneau().tab() == OperatorPanelLayout.Tab.CARDS && ecoule() >= 0.5, () -> "onglet",
                () -> "onglet Cartes : demandes " + vue().requests().size() + " ; capture " + capturer("t2_panneau_mairie_demandes"));
        pas("Vrai clic sur « Émettre une SIM sans nom »", () -> {
            cartesAvant = vue().cardTotal();
            bouton(Action.ISSUE_ANONYMOUS, "");
        }, () -> panneauOuvert() && vue().cardTotal() == cartesAvant + 1 && ecoule() >= 1.0, () -> "cartes " + vue().cardTotal(), () -> {
            for (OperatorView.CardLine c : vue().cards()) {
                if (c.holderName().isEmpty()) {
                    idAnonyme = c.simId().toString();
                }
            }
            String attendu = tr(PANNEAU + "issued_anonymous");
            if (idAnonyme.isEmpty() || !attendu.equals(panneau().status())) {
                throw new IllegalStateException("ligne « " + panneau().status() + " » ; cartes " + vue().cards());
            }
            return "SIM sans nom emise : ligne d'etat « " + panneau().status() + " » ; " + vue().cardTotal() + " carte(s) ; elle est dans "
                    + "l'inventaire de Dev (" + compter("oneforallsurvival:sim_card") + " carte(s))";
        });
        pas("Vrai clic sur « Émettre » pour la demande d'Usager", () -> bouton(Action.ISSUE, idDemandeUsager),
                () -> panneauOuvert() && vue().requests().size() == 1 && ecoule() >= 1.0, () -> "demandes " + vue().requests().size(), () -> {
                    String attendu = tr(PANNEAU + "issued", USAGER);
                    if (!attendu.equals(panneau().status())) {
                        throw new IllegalStateException("ligne « " + panneau().status() + " »");
                    }
                    return "carte emise pour Usager : « " + panneau().status() + " » ; demandes restantes " + vue().requests().size();
                });
        pas("Vrai clic sur « Refuser » pour la demande de Voisin", () -> bouton(Action.REFUSE, idDemandeVoisin),
                () -> panneauOuvert() && vue().requests().isEmpty() && ecoule() >= 1.0, () -> "demandes " + vue().requests().size(), () -> {
                    String attendu = tr(PANNEAU + "refused", VOISIN);
                    if (!attendu.equals(panneau().status())) {
                        throw new IllegalStateException("ligne « " + panneau().status() + " »");
                    }
                    return "demande de Voisin refusee : « " + panneau().status() + " » ; capture " + capturer("t2_panneau_mairie_cartes_emises");
                });

        // --- La carte d'Usager : tendue de la main à la main, une copie créative, glissée ; la copie est morte.
        pas("Dev tend la carte à Usager ; une copie créative en est faite chez Voisin ; Usager glisse la sienne", () -> {
            reponse = rcon("e2etel donner " + DEV + " " + USAGER) + " | " + rcon("e2etel copier " + USAGER + " " + VOISIN) + " | "
                    + rcon("e2etel glisser " + USAGER);
        }, () -> ecoule() >= 0.5, () -> "", () -> {
            String[] r = reponse.split(" \\| ");
            Map<String, String> g = lire(r[2]);
            if (!"true".equals(lire(r[0]).get("remis")) || !"true".equals(lire(r[1]).get("mise")) || !"ACTIVE".equals(g.get("validite"))) {
                throw new IllegalStateException(reponse);
            }
            return sans(reponse);
        });
        pas("Voisin glisse la copie dans son téléphone : refusée, une seule ligne", () -> reponse = rcon("e2etel glisser " + VOISIN),
                () -> ecoule() >= 0.5, () -> "", () -> {
                    Map<String, String> g = lire(reponse);
                    Map<String, String> u = etatDe(USAGER);
                    Map<String, String> v = etatDe(VOISIN);
                    // Le geste a bien eu lieu et a été refusé pour une carte morte (revue, I2) : ni « REFUS », ni « ABSENT ».
                    if (!reponse.startsWith("GLISSER") || !"REFUSED".equals(g.get("issue")) || !"SIM_UNKNOWN".equals(g.get("dernier"))
                            || "ACTIVE".equals(g.get("validite")) || !"ACTIVE".equals(u.get("sim")) || !"NONE".equals(v.get("sim"))
                            || !v.get("cartes").contains(":false")) {
                        throw new IllegalStateException(reponse + " ; Usager " + u + " ; Voisin " + v);
                    }
                    return "copie refusee : " + sans(reponse) + " ; Usager : sim " + u.get("sim") + " (" + u.get("operateur") + ", "
                            + u.get("barres") + " barres) ; Voisin : sim " + v.get("sim") + ", copie " + v.get("cartes") + " (non authentique)";
                });

        // --- Remplacer la SIM sans nom (dans l'inventaire de Dev).
        ouvrirPanneau("Remplacer : ", E2eTelephone::alleeA, 90, E2eTelephone::mairie);
        pas("Onglet « Cartes » (vrai clic)", () -> onglet(OperatorPanelLayout.Tab.CARDS),
                () -> panneauOuvert() && panneau().tab() == OperatorPanelLayout.Tab.CARDS && ecoule() >= 0.5, () -> "onglet", null);
        pas("Vrai clic sur « Remplacer » pour la SIM sans nom : une nouvelle pile, l'ancienne ne vaut plus rien", () -> {
            cartesAvant = compter("oneforallsurvival:sim_card");
            bouton(Action.REPLACE, idAnonyme);
        }, () -> panneauOuvert() && compter("oneforallsurvival:sim_card") == cartesAvant + 1 && ecoule() >= 1.0,
                () -> "cartes de Dev " + compter("oneforallsurvival:sim_card"), () -> {
                    Map<String, String> e = etatDe(DEV);
                    List<String> c = liste(e.get("cartes"));
                    long vivantes = c.stream().filter(x -> x.endsWith(":true")).count();
                    long mortes = c.stream().filter(x -> x.endsWith(":false")).count();
                    if (vivantes != 1 || mortes != 1) {
                        throw new IllegalStateException("cartes de Dev " + e.get("cartes"));
                    }
                    return "« " + panneau().status() + " » ; Dev porte " + c.size() + " cartes : 1 authentique (la nouvelle), 1 morte (l'ancienne)";
                });

        // --- Désigner l'antenne principale.
        pas("Dev pose une seconde antenne de Mairie (vrai clic, sans source)", () -> {
            fermer();
            tenir(ANTENNE);
            clic(mairie2().below(), Direction.UP);
        }, () -> ecoule() >= 1.0 && mc.level.getBlockState(mairie2()).is(PhoneRegistry.ANTENNA.get())
                && antennesDe(operateurLu(MAIRIE)).size() == 2,
                () -> "bloc " + mc.level.getBlockState(mairie2()) + " ; " + operateurLu(MAIRIE),
                () -> "seconde antenne de Mairie en " + court(mairie2()) + " : " + operateurLu(MAIRIE).get("antennes"));
        ouvrirPanneau("Désigner : ", E2eTelephone::alleeA, 90, E2eTelephone::mairie);
        pas("Vrai clic sur « Désigner » pour la seconde antenne", () -> {
            for (OperatorView.AntennaLine a : vue().antennas()) {
                if (a.pos().equals(mairie2())) {
                    idM2 = a.id().toString();
                } else {
                    idM = a.id().toString();
                }
            }
            onglet(OperatorPanelLayout.Tab.NETWORK);
            bouton(Action.SET_MAIN, idM2);
        }, () -> panneauOuvert() && vue().antennas().stream().anyMatch(a -> a.main() && a.pos().equals(mairie2())) && ecoule() >= 1.0,
                () -> "antennes " + antennesVues(vue()), () -> {
                    String[] m2 = antennesDe(operateurLu(MAIRIE)).get(court(mairie2()));
                    if (m2 == null || !"true".equals(m2[3])) {
                        throw new IllegalStateException(operateurLu(MAIRIE).toString());
                    }
                    return "« " + panneau().status() + " » ; serveur : principale en " + court(mairie2()) + " ; capture "
                            + capturer("t2_panneau_designer");
                });
        pas("Vrai clic sur « Désigner » pour la première : elle redevient la principale", () -> bouton(Action.SET_MAIN, idM),
                () -> panneauOuvert() && vue().antennas().stream().anyMatch(a -> a.main() && a.pos().equals(mairie())) && ecoule() >= 1.0,
                () -> "antennes " + antennesVues(vue()), () -> "principale rendue a " + court(mairie()) + " : " + antennesVues(vue()));

        // --- Le panneau à 320 × 240.
        pas("Le panneau à l'interface de 320 × 240 (fenêtre 640 × 480, échelle 2 ; en mémoire seulement)", () -> {
            largeurAvant = mc.getWindow().getWidth();
            hauteurAvant = mc.getWindow().getHeight();
            echelleAvant = mc.options.guiScale().get();
            onglet(OperatorPanelLayout.Tab.CARDS);
            GLFW.glfwSetWindowSize(mc.getWindow().getWindow(), 640, 480);
            mc.options.guiScale().set(2);
            mc.resizeDisplay();
        }, () -> ecoule() >= 1.5 && mc.getWindow().getGuiScaledWidth() == 320 && mc.getWindow().getGuiScaledHeight() == 240,
                () -> "interface " + mc.getWindow().getGuiScaledWidth() + "x" + mc.getWindow().getGuiScaledHeight(), () -> {
                    String cartes = capturer("t2_panneau_320x240_cartes");
                    return "320 x 240 : " + miseEnPage(320, 240) + " ; capture " + cartes;
                });
        pas("À 320 × 240 : onglets « Réseau » et « Tarif »", () -> onglet(OperatorPanelLayout.Tab.NETWORK), () -> ecoule() >= 0.8, () -> "",
                () -> {
                    String reseau = capturer("t2_panneau_320x240_reseau");
                    onglet(OperatorPanelLayout.Tab.TARIFF);
                    return "capture " + reseau;
                });
        pas("À 320 × 240 : « Tarif », puis retour à la taille d'avant", () -> {}, () -> ecoule() >= 0.8, () -> "", () -> {
            String tarif = capturer("t2_panneau_320x240_tarif");
            GLFW.glfwSetWindowSize(mc.getWindow().getWindow(), largeurAvant, hauteurAvant);
            mc.options.guiScale().set(echelleAvant);
            mc.resizeDisplay();
            return "capture " + tarif + " ; fenetre rendue a " + largeurAvant + " x " + hauteurAvant + ", echelle " + echelleAvant;
        });

        // --- Consommation : panneau = console = veille + 6 x cartes actives.
        pasD(10, "Consommation de Mairie : panneau = console = veille + 6 × cartes actives", () -> {}, () -> ecoule() >= 2.0
                && mc.getWindow().getWidth() == largeurAvant, () -> "", () -> {
            Map<String, String> m = operateurLu(MAIRIE);
            long actives = num(m, "actives");
            String[] a = antennesDe(m).get(court(mairie()));
            OperatorView.AntennaLine vueA = vue().antennas().stream().filter(x -> x.pos().equals(mairie())).findFirst().orElseThrow();
            String console = a[1];
            String panneauVu = vueA.load().standby() + "+" + vueA.load().clients() + "+" + vueA.load().traffic();
            long attendu = 40 + 6 * actives;
            if (!console.equals(panneauVu) || vueA.load().total() != attendu) {
                throw new IllegalStateException("panneau " + panneauVu + " ; console " + console + " ; actives " + actives);
            }
            VU.put("conso", panneauVu);
            return "Mairie : panneau " + panneauVu + " FE/t = console " + console + " = 40 + 6 x " + actives + " cartes actives = " + attendu
                    + " FE/t ; capture " + capturer("t2_panneau_consommation");
        });

        // --- Les barres d'Usager à 100 blocs.
        pas("Usager replacé à 100 blocs de Mairie (teleportTo) : 3 barres relues", () -> {
            fermer();
            reponse = rcon("e2etel placer " + USAGER + " " + xyz(mairie().east(100)));
        }, () -> ecoule() >= 0.5, () -> "", () -> {
            Map<String, String> r = lire(reponse);
            if (num(r, "barres") != 3 || !"ACTIVE".equals(r.get("sim"))) {
                throw new IllegalStateException(reponse);
            }
            String retour = sans(rcon("e2etel placer " + USAGER + " " + xyz(p(10, 0, 6))));
            return "a 100 blocs : " + sans(reponse) + " ; ramene dans l'aire : " + retour;
        });

        // --- Le trajet d'un appel : Mairie → Lagon, puis Lagon hors tension.
        pas("Trajet d'Usager (Mairie) vers Fondatrice (Lagon), les deux antennes en service : il passe", () ->
                reponse = rcon("e2etel appel " + USAGER + " " + FONDATRICE), () -> ecoule() >= 0.3, () -> "", () -> {
                    if (!"oui".equals(lire(reponse).get("trajet"))) {
                        throw new IllegalStateException(reponse);
                    }
                    return "temoin : " + sans(reponse);
                });
        pasD(30, "La source de Lagon est coupée par la console (réserve vidée) : Lagon hors service", () ->
                reponse = rcon("e2etel source " + xyz(sourceLagon()) + " false") + " | " + rcon("e2etel vider " + xyz(lagon())),
                () -> ecoule() >= 1.0 && "0".equals(operateurLu(LAGON).get("enService")), () -> reponse + " ; " + antenneLue(lagon()),
                () -> "source de Lagon coupee : " + sans(reponse) + " ; antenne " + sans(rcon("e2etel antenne " + xyz(lagon()))));
        pas("Trajet Mairie → Lagon : en échec, « Antenne de Lagon hors tension »", () ->
                reponse = rcon("e2etel appel " + USAGER + " " + FONDATRICE), () -> ecoule() >= 0.3, () -> "", () -> {
                    Map<String, String> r = lire(reponse);
                    if (!"CALLEE_ANTENNA_DOWN".equals(r.get("raison")) || !LAGON.equals(r.get("operateur"))) {
                        throw new IllegalStateException(reponse);
                    }
                    return sans(reponse) + " : « " + tr(r.get("cle"), LAGON) + " »";
                });
        pasD(30, "La source de Lagon est rétablie : Lagon de nouveau en service", () ->
                reponse = rcon("e2etel source " + xyz(sourceLagon()) + " true"),
                () -> ecoule() >= 1.0 && "1".equals(operateurLu(LAGON).get("enService")), () -> reponse + " ; " + antenneLue(lagon()),
                () -> "Lagon retablie : " + sans(rcon("e2etel antenne " + xyz(lagon()))));

        messages();
        photosEtFaceTime();
        E2eEcosysteme.premiere();

        // --- Le joueur sans droit.
        pas("Voisin (sans droit) tente d'ouvrir puis de casser l'antenne de Mairie : refusé", () ->
                reponse = rcon("e2etel intrus " + VOISIN + " " + xyz(mairie())), () -> ecoule() >= 0.5, () -> "", () -> {
                    Map<String, String> r = lire(reponse);
                    if (!"false".equals(r.get("panneau")) || !"false".equals(r.get("casse")) || !"true".equals(r.get("antenneLa"))
                            || !r.get("messagesClic").contains("message.oneforallsurvival.antenna.of")) {
                        throw new IllegalStateException(reponse);
                    }
                    return "refuse : " + sans(reponse);
                });

        abonnement();

        // --- Avant l'arrêt : la seconde antenne retirée, l'état écrit, tous les joueurs simulés partis.
        pas("La seconde antenne de Mairie est retirée par la console ; Mairie garde une antenne", () ->
                rcon("setblock " + xyz(mairie2()) + " air"), () -> ecoule() >= 1.0 && antennesDe(operateurLu(MAIRIE)).size() == 1,
                () -> operateurLu(MAIRIE).toString(), () -> "Mairie : " + operateurLu(MAIRIE).get("antennes"));
        pas("Le réseau vu en jeu (Mairie, son fil et sa source)", () -> {
            fermer();
            placerJoueur(p(6, 0, 6), 120, 15);
        }, () -> ecoule() >= 2.0 && pres(p(6, 0, 6)), () -> "joueur en " + mc.player.blockPosition(), () -> "capture " + capturer("t2_mairie_en_jeu"));
        pas("Avant l'arrêt : opérateurs, cartes et antennes écrits dans " + FICHIER, () -> {}, () -> ecoule() >= 0.5, () -> "", () -> {
            Map<String, String> m = operateurLu(MAIRIE);
            Map<String, String> l = operateurLu(LAGON);
            Map<String, String> u = etatDe(USAGER);
            Map<String, String> j = lire(rcon("e2etel jour"));
            long relance = num(j, "decalage") + 24 * 60;
            List<String> lignes = new ArrayList<>();
            lignes.add("origine=" + xyz(o));
            lignes.add("mairie=" + xyz(mairie()));
            lignes.add("lagon=" + xyz(lagon()));
            lignes.add("idMairie=" + m.get("id"));
            lignes.add("idLagon=" + l.get("id"));
            lignes.add("tarifDemain=" + m.get("tarifDemain"));
            lignes.add("tarif=" + m.get("tarif"));
            lignes.add("jour=" + j.get("jour"));
            lignes.add("activesMairie=" + m.get("actives"));
            lignes.add("activesLagon=" + l.get("actives"));
            lignes.add("anonyme=" + idAnonyme);
            lignes.add("consommation=" + VU.get("conso"));
            lignes.add("usagerSim=" + u.get("sim"));
            lignes.add("msgFil=" + VU.get("msgFil"));
            VU.forEach((cle, valeur) -> {
                if (cle.startsWith("t4") || cle.startsWith("t5") || cle.startsWith("t6")) {
                    lignes.add(cle + "=" + valeur);
                }
            });
            lignes.add("fondee=" + fondee);
            try {
                Files.write(fichier(), lignes, StandardCharsets.UTF_8);
            } catch (IOException e) {
                throw new IllegalStateException(e);
            }
            if (E2eClient.telephoneSeul()) {
                LOG.info("[e2e] horloge pour la relance : -Pe2eHorloge={}", relance);
            }
            return "ecrit dans " + fichier() + " : " + String.join(" ; ", lignes) + (E2eClient.telephoneSeul()
                    ? " ; relance a lancer avec -Pe2eHorloge=" + relance + " (un jour de plus)" : "");
        });
        pas("Fondatrice, Usager et Voisin se déconnectent", () -> reponse = rcon("e2etel quitter " + FONDATRICE) + " | "
                + rcon("e2etel quitter " + USAGER) + " | " + rcon("e2etel quitter " + VOISIN), () -> ecoule() >= 0.5, () -> "", () -> {
                    if (reponse.split("PARTI", -1).length - 1 != 3) {
                        throw new IllegalStateException(reponse);
                    }
                    return "deconnectes : " + sans(reponse);
                });
        rentrer("");
    }

    // ================================================================================================
    // Abonnement (lot T6, tâche 8)
    // ================================================================================================

    private static final String LOCATAIRE = "Locataire";
    private static final String INSOLVABLE = "Insolvable";
    private static final String SUSPENDU = "Suspendu";
    /** Les débiteurs que le relevé du serveur étiquette ({@code e2etel duo abonnements}) : la liste est entre guillemets. */
    private static final String ABONNES = "\"" + LOCATAIRE + "," + INSOLVABLE + "," + SUSPENDU + "," + USAGER + ",Photographe\"";

    /**
     * Le coin des abonnés : à quatre chunks de l'antenne de Mairie, donc hors de ce que son ticket charge (le chunk forcé
     * et ses voisins à deux chunks au plus), aligné sur sa frontière de chunk en x comme en z (leçon du 2026-11-25).
     */
    private static BlockPos coinAbonnes(int dx, int dz) {
        return p(-62 + dx, 0, dz);
    }

    /** Ce que le relevé du serveur dit des abonnements : une ligne par facture, {@code étiquette:jour:montant:statut:refus:taxe}. */
    private static Map<String, String> abonnementsDuServeur() {
        return lire(rcon("e2etel duo abonnements " + ABONNES));
    }

    /** Les factures du relevé d'une étiquette, dans l'ordre des jours. */
    private static List<String[]> facturesDe(Map<String, String> r, String etiquette) {
        List<String[]> out = new ArrayList<>();
        for (String ligne : liste(r.get("parAbonne"))) {
            String[] t = ligne.split(":");
            if (t[0].equals(etiquette)) {
                out.add(t);
            }
        }
        return out;
    }

    /**
     * Premier passage : trois abonnés neufs (somme de départ, coffre-fort, carte nominative de Mairie), chacun d'un cas :
     * {@value #LOCATAIRE} paie sur son coffre-fort, {@value #INSOLVABLE} n'a rien, {@value #SUSPENDU} a sa carte suspendue.
     * Tous repartent : l'abonnement est prélevé absent. À l'étape seule, deux minuits sont joués ici (le tarif de 7 entre
     * en vigueur, puis le jour suivant est facturé) ; au passage complet, ce sont ceux de l'étape du trésor.
     */
    private static void abonnement() {
        pasD(40, "Abonnement : un coin d'essai à quatre chunks de Mairie est chargé (forceload), son sol de pierre posé", () -> {
            BlockPos c = coinAbonnes(0, 0);
            reponse = rcon("forceload add " + c.getX() + " " + c.getZ());
        }, () -> ecoule() >= 1.0 && "true".equals(lire(rcon("e2eelec chunk " + xyz(coinAbonnes(0, 1)))).get("charge")),
                () -> reponse + " ; " + rcon("e2eelec chunk " + xyz(coinAbonnes(0, 1))), () -> {
                    rcon("fill " + xyz(coinAbonnes(0, 0).below()) + " " + xyz(coinAbonnes(3, 3).below()) + " stone");
                    return "coin des abonnés chargé en " + coinAbonnes(0, 0).toShortString() + " : " + sans(rcon("e2eelec chunk " + xyz(coinAbonnes(0, 1))))
                            + " (chunk de Mairie : " + new ChunkPos(mairie()) + ", celui du coin : " + new ChunkPos(coinAbonnes(0, 0)) + ")";
                });
        pasD(40, "Abonnement : Locataire, Insolvable et Suspendu entrent (somme de départ pour deux), rangent leurs pièces au coffre-fort, "
                + "reçoivent une carte de Mairie ; la carte de Suspendu est suspendue ; tous repartent", () -> {
            StringBuilder b = new StringBuilder();
            String[] qui = {LOCATAIRE, INSOLVABLE, SUSPENDU};
            for (int i = 0; i < qui.length; i++) {
                boolean depart = !INSOLVABLE.equals(qui[i]);
                b.append(rcon("e2eelec entrer " + qui[i] + " " + xyz(coinAbonnes(1, i + 1)) + " " + depart)).append(" | ");
                b.append(rcon("e2eelec coffre " + qui[i] + " " + xyz(coinAbonnes(0, i + 1)))).append(" | ");
                b.append(rcon("e2etel remettre " + MAIRIE + " " + qui[i])).append(" | ");
            }
            b.append(rcon("e2etel duo abonnement " + SUSPENDU + " suspendre")).append(" | ");
            for (String q : qui) {
                b.append(rcon("e2eelec quitter " + q)).append(" | ");
            }
            reponse = b.toString();
        }, () -> ecoule() >= 1.5, () -> reponse, () -> {
            String[] r = reponse.split(" \\| ");
            Map<String, String> coffreL = lire(r[1]);
            Map<String, String> coffreI = lire(r[4]);
            Map<String, String> coffreS = lire(r[7]);
            long depart = num(lire(r[0]), "porte");
            if (depart <= 0 || num(coffreL, "porte") != 0 || !"true".equals(coffreL.get("pose")) || num(coffreL, "total") != depart
                    || num(lire(r[3]), "porte") != 0 || !"true".equals(coffreI.get("pose")) || num(coffreI, "total") != 0
                    || !"true".equals(coffreS.get("pose")) || num(coffreS, "total") != depart
                    || !"true".equals(lire(r[2]).get("mise")) || !"true".equals(lire(r[5]).get("mise")) || !"true".equals(lire(r[8]).get("mise"))
                    || !r[9].contains("changees=1") || !r[9].contains("vers=SUSPENDED") || reponse.split("PARTI", -1).length - 1 != 3) {
                throw new IllegalStateException(reponse);
            }
            VU.put("t6Locataire", Long.toString(depart));
            Map<String, String> m = operateurLu(MAIRIE);
            return "Locataire et Suspendu : " + depart + " cuivres chacun, rangés au coffre-fort ; Insolvable : rien ; trois cartes de Mairie remises, "
                    + "celle de Suspendu suspendue (états " + m.get("etats") + ", tarif " + m.get("tarif") + ", demain " + m.get("tarifDemain") + ") ; "
                    + "partis tous les trois";
        });
        pas("Abonnement : le coin est rendu (plus de chunk forcé)", () -> rcon("forceload remove " + coinAbonnes(0, 0).getX() + " "
                + coinAbonnes(0, 0).getZ()), () -> ecoule() >= 0.5, () -> "", () -> "forceload retiré en " + coinAbonnes(0, 0).toShortString());
        if (E2eClient.telephoneSeul()) {
            abonnementMinuits();
        }
    }

    /**
     * Étape seule : le tarif de demain (7) est déjà noté ; un premier minuit le fait entrer en vigueur (le jour clos était à 0 :
     * aucune facture), un second facture le jour suivant. Passage complet : ces minuits sont ceux de l'étape du trésor.
     */
    private static void abonnementMinuits() {
        String[] avant = new String[1];
        for (int n = 1; n <= 2; n++) {
            int minuit = n;
            pasD(120, "Abonnement : minuit " + n + " (horloge à 3 s de la frontière du jour)", () -> {
                avant[0] = lire(rcon("e2eelec jour")).get("presente");
                reponse = rcon("e2etresor horloge frontiere 3");
            }, () -> ecoule() >= 2.0 && !avant[0].equals(lire(rcon("e2eelec jour")).get("presente")),
                    () -> "pas de clôture : " + rcon("e2eelec jour") + " ; " + rcon("e2etresor horloge"), () -> {
                        Map<String, String> r = abonnementsDuServeur();
                        Map<String, String> m = operateurLu(MAIRIE);
                        if (minuit == 1) {
                            if (num(r, "factures") != 0 || num(m, "tarif") != TARIF || !"-".equals(m.get("tarifDemain"))) {
                                throw new IllegalStateException("premier minuit : " + r + " ; " + m);
                            }
                            return "premier minuit : le tarif de " + TARIF + " est en vigueur, aucune facture (le jour clos était à 0) : " + sans(rcon("e2eelec jour"));
                        }
                        String attendu = "[Insolvable:J:7:DUE:1:0;Locataire:J:7:PAID:0:0;Photographe:J:7:DUE:1:0;Usager:J:7:DUE:1:0]";
                        List<String> jours = new ArrayList<>();
                        for (String l : liste(r.get("parAbonne"))) {
                            jours.add(l.split(":")[1]);
                        }
                        String lu = "[" + String.join(";", liste(r.get("parAbonne"))) + "]";
                        if (jours.isEmpty() || jours.stream().distinct().count() != 1
                                || !lu.replace(jours.get(0), "J").equals(attendu) || num(r, "payees") != 1 || num(r, "dues") != 3
                                || num(r, "dueTotal") != 3 * TARIF || num(r, "fondateur") != 0 || num(r, "sansNom") != 0
                                || num(r, "caisse") != TARIF || num(r, "payeTotal") != TARIF || num(r, "tresor") != 0) {
                            throw new IllegalStateException("second minuit : " + r);
                        }
                        VU.put("t6Jour1", jours.get(0));
                        return "second minuit, une facture de " + TARIF + " pour chaque carte à titulaire nommé de Mairie (ni Dev, fondateur, ni la SIM sans nom, "
                                + "ni Suspendu, carte suspendue) : " + sans(rcon("e2etel duo abonnements " + ABONNES));
                    });
        }
    }

    /**
     * Relance, avant que Dev ne s'approche : l'abonnement du démarrage (le jour ayant tourné avant l'arrêt) a été prélevé sur le
     * coffre-fort de Locataire, absent, dans un chunk non chargé ; Insolvable est refusé ; Suspendu, Dev et la SIM sans nom ne
     * sont pas facturés ; le jour sans réseau n'a aucune facture. Tout se calcule sur le relevé du serveur.
     */
    private static void abonnementRelanceServeur() {
        pas("Relance (abonnement) : le coin des abonnés n'est pas chargé ; deux factures par carte à titulaire nommé (un jour d'écart, rien pour le jour "
                + "sans réseau), Locataire prélevé sur son coffre-fort absent, les autres dues", () -> {}, () -> ecoule() >= 0.5, () -> "", () -> {
                    Map<String, String> ch = lire(rcon("e2eelec chunk " + xyz(coinAbonnes(0, 1))));
                    if (!"false".equals(ch.get("charge"))) {
                        throw new IllegalStateException("le coin des abonnés est chargé : " + ch);
                    }
                    Map<String, String> r = abonnementsDuServeur();
                    Map<String, String> m = operateurLu(MAIRIE);
                    long jourPresente = java.time.LocalDate.parse(lire(rcon("e2eelec jour")).get("presente")).toEpochDay();
                    // Le trésor n'est à zéro que seul : le passage complet y a déjà versé (étape du trésor) ; la taxe est de 0 %, payeTotal = caisse le prouve.
                    // Par étiquette : jour, montant, statut, refus.
                    String[][] cas = {{LOCATAIRE, "PAID"}, {INSOLVABLE, "DUE"}, {USAGER, "DUE"}, {"Photographe", "DUE"}};
                    long jour1 = -1;
                    for (String[] c : cas) {
                        List<String[]> f = facturesDe(r, c[0]);
                        if (f.size() != 2) {
                            throw new IllegalStateException(c[0] + " : " + f.size() + " facture(s) au lieu de 2 : " + r);
                        }
                        long d1 = Long.parseLong(f.get(0)[1]);
                        long d2 = Long.parseLong(f.get(1)[1]);
                        jour1 = jour1 < 0 ? d1 : jour1;
                        if (d1 != jour1 || d2 != d1 + 1 || d2 > jourPresente) {
                            throw new IllegalStateException(c[0] + " : jours " + d1 + " et " + d2 + " (premier jour " + jour1 + ", dernier présenté " + jourPresente + ")");
                        }
                        for (String[] x : f) {
                            long refusAttendus = "DUE".equals(c[1]) ? jourPresente - Long.parseLong(x[1]) + 1 : 0;
                            if (Long.parseLong(x[2]) != TARIF || !c[1].equals(x[3]) || Long.parseLong(x[4]) != refusAttendus || !"0".equals(x[5])) {
                                throw new IllegalStateException(c[0] + " : " + String.join(":", x) + " (statut attendu " + c[1] + ", refus " + refusAttendus + ")");
                            }
                        }
                    }
                    // Le rattrapage : l'étape seule ferme un seul jour au démarrage, le passage complet deux (le second sans réseau, sans facture).
                    long jourSansReseau = E2eClient.telephoneSeul() ? 0 : 1;
                    if (jourPresente - (jour1 + 1) != jourSansReseau) {
                        throw new IllegalStateException("dernier jour présenté " + jourPresente + " ; dernière facture " + (jour1 + 1) + " (attendu " + jourSansReseau + " jour(s) sans facture)");
                    }
                    if (!facturesDe(r, SUSPENDU).isEmpty() || !facturesDe(r, "?").isEmpty() || num(r, "factures") != 8 || num(r, "payees") != 2
                            || num(r, "dues") != 6 || num(r, "dueTotal") != 6 * TARIF || num(r, "fondateur") != 0 || num(r, "sansNom") != 0
                            || num(r, "caisse") != 2 * TARIF || num(r, "payeTotal") != 2 * TARIF || (E2eClient.telephoneSeul() && num(r, "tresor") != 0) || num(m, "caisse") != 2 * TARIF) {
                        throw new IllegalStateException("relevé : " + r + " ; Mairie " + m);
                    }
                    long depart = Long.parseLong(lireFichier().get("t6Locataire"));
                    long coffreL = num(lire(rcon("e2etresor coffre " + LOCATAIRE)), "total");
                    long coffreI = num(lire(rcon("e2etresor coffre " + INSOLVABLE)), "total");
                    long coffreS = num(lire(rcon("e2etresor coffre " + SUSPENDU)), "total");
                    if (coffreL != depart - 2 * TARIF || coffreI != 0 || coffreS != depart) {
                        throw new IllegalStateException("coffres-forts : Locataire " + coffreL + " (attendu " + (depart - 2 * TARIF) + "), Insolvable " + coffreI
                                + ", Suspendu " + coffreS + " (attendu " + depart + ")");
                    }
                    return "coin des abonnés non chargé (" + sans(rcon("e2eelec chunk " + xyz(coinAbonnes(0, 1)))) + ") ; " + sans(rcon("e2etel duo abonnements " + ABONNES))
                            + " ; coffre-fort de Locataire " + depart + " -> " + coffreL + ", Suspendu " + coffreS + ", Insolvable " + coffreI + " ; dernier jour présenté "
                            + jourPresente + " (" + jourSansReseau + " jour sans réseau, aucune facture)";
                });
        pas("Relance (abonnement) : Locataire, Insolvable et Suspendu se connectent : prélevé deux fois (« coffre-fort »), refusé deux fois, rien du tout", () -> {
            StringBuilder b = new StringBuilder();
            String[] qui = {LOCATAIRE, INSOLVABLE, SUSPENDU};
            for (int i = 0; i < qui.length; i++) {
                b.append(rcon("e2eelec entrer " + qui[i] + " " + xyz(p(8, 0, 1 + i)) + " false")).append(" | ");
                b.append(rcon("e2eelec quitter " + qui[i])).append(" | ");
            }
            reponse = b.toString();
        }, () -> ecoule() >= 0.8, () -> reponse, () -> {
            String[] r = reponse.split(" \\| ");
            String cleL = "message.oneforallsurvival.debit.paid.safe";
            String cleI = "message.oneforallsurvival.debit.refused";
            String l = lire(r[0]).get("connexion");
            String i = lire(r[2]).get("connexion");
            String s = lire(r[4]).get("connexion");
            if (l.split(cleL, -1).length - 1 != 2 || l.contains(cleI) || i.split(cleI, -1).length - 1 != 2 || i.contains(cleL)
                    || s.contains(cleL) || s.contains(cleI)) {
                throw new IllegalStateException("avis à la connexion : Locataire " + l + " ; Insolvable " + i + " ; Suspendu " + s);
            }
            return "à la connexion : Locataire " + l + " ; Insolvable " + i + " ; Suspendu " + s;
        });
    }

    /**
     * Relance, Dev devant l'antenne : le panneau (vrai clic droit) donne le régime et l'impayé de chaque carte et le total ; puis,
     * si le client a MCEF, l'appli « Antenne » de la page le montre aussi (sans MCEF, le dit).
     */
    private static void abonnementRelance() {
        long impayeCarte = 2 * TARIF;
        ouvrirPanneau("Relance (abonnement) : ", E2eTelephone::alleeA, 90, E2eTelephone::mairie);
        pas("Relance (abonnement) : le panneau donne à chaque carte son régime et son impayé, et le total des impayés", () -> {}, () -> ecoule() >= 0.5,
                () -> "", () -> {
                    OperatorView v = vue();
                    StringBuilder b = new StringBuilder();
                    long dus = 0;
                    boolean fondateurLu = false;
                    boolean sansNomLu = false;
                    for (OperatorView.CardLine c : v.cards()) {
                        if (c.state() == dev.oneforallsurvival.phone.net.SimCard.State.DEACTIVATED) {
                            continue;
                        }
                        dus += c.unpaid();
                        b.append(c.holderName().isEmpty() ? "(sans nom)" : c.holderName()).append(':').append(c.regime()).append(':').append(c.state())
                                .append(':').append(c.unpaid()).append("; ");
                        switch (c.holderName()) {
                            case "" -> sansNomLu |= c.regime() == PhoneBillingRules.Regime.PREPAID && c.unpaid() == 0;
                            case DEV -> fondateurLu |= c.regime() == PhoneBillingRules.Regime.FOUNDER;
                            case INSOLVABLE, USAGER, "Photographe" -> {
                                if (c.regime() != PhoneBillingRules.Regime.BILLED || c.unpaid() != impayeCarte) {
                                    throw new IllegalStateException(c.holderName() + " : " + c.regime() + ", impayé " + c.unpaid() + " (attendu " + impayeCarte + ")");
                                }
                            }
                            case LOCATAIRE -> {
                                if (c.regime() != PhoneBillingRules.Regime.BILLED || c.unpaid() != 0) {
                                    throw new IllegalStateException("Locataire : " + c.regime() + ", impayé " + c.unpaid());
                                }
                            }
                            case SUSPENDU -> {
                                if (c.regime() != PhoneBillingRules.Regime.BILLED || c.unpaid() != 0
                                        || c.state() != dev.oneforallsurvival.phone.net.SimCard.State.SUSPENDED) {
                                    throw new IllegalStateException("Suspendu : " + c.regime() + ", " + c.state() + ", impayé " + c.unpaid());
                                }
                            }
                            default -> {
                            }
                        }
                    }
                    if (!fondateurLu || !sansNomLu || v.unpaidTotal() != 3 * impayeCarte || dus != v.unpaidTotal() || v.taxPercent() != 0) {
                        throw new IllegalStateException("panneau : fondateur " + fondateurLu + ", sans nom " + sansNomLu + ", total " + v.unpaidTotal()
                                + " (cartes " + dus + "), taxe " + v.taxPercent() + " ; " + b);
                    }
                    return "panneau : total des impayés " + v.unpaidTotal() + " cuivres, taxe " + v.taxPercent() + " % ; cartes : " + b;
                });
        pas("Relance (abonnement) : onglet « Cartes » du panneau (vrai clic)", () -> onglet(OperatorPanelLayout.Tab.CARDS),
                () -> ecoule() >= 1.0 && panneau().tab() == OperatorPanelLayout.Tab.CARDS, () -> "onglet " + panneau().tab(),
                () -> "onglet Cartes ; capture " + capturer("t6_panneau_impayes"));
        pas("Relance (abonnement) : le panneau se ferme", () -> fermer(), () -> ecoule() >= 0.5 && mc.screen == null, () -> "écran " + mc.screen, null);
        // La page : l'appli « Antenne » du téléphone de Dev (carte de Mairie déjà glissée par l'étape de l'écosystème).
        // La case d'avant n'est plus sûre après les étapes précédentes : on prend le premier téléphone de la barre.
        // Barre pleine (passage complet) : « main vide » (tenirVide) a rangé le téléphone de la case 8 dans le sac ; on l'y
        // reprend par le même échange de case, pour le ramener en case 8.
        pas("Relance (abonnement) : Dev reprend le téléphone en main", () -> {
                    for (int i = 0; i < 9; i++) {
                        if (mc.player.getInventory().getItem(i).is(PhoneRegistry.PHONE.get())) {
                            mc.player.getInventory().selected = i;
                            return;
                        }
                    }
                    for (int i = 9; i < 36; i++) {
                        if (mc.player.getInventory().getItem(i).is(PhoneRegistry.PHONE.get())) {
                            mc.gameMode.handleInventoryMouseClick(mc.player.inventoryMenu.containerId, i, 8, ClickType.SWAP, mc.player);
                            mc.player.getInventory().selected = 8;
                            return;
                        }
                    }
                    mc.player.getInventory().selected = Integer.parseInt(VU.get("t4DevCase"));
                },
                () -> ecoule() >= 0.8 && mc.player.getMainHandItem().is(PhoneRegistry.PHONE.get()), () -> "main " + mc.player.getMainHandItem() + " ; barre " + mc.player.getInventory().items.subList(0, 9), null);
        pasD(30, "Relance (abonnement) : le téléphone de Dev s'ouvre", () -> reponse = rcon("e2etel photo devouvrir " + DEV),
                () -> ecoule() >= 1.5 && E2eEcosysteme.telephoneOuvert() && (E2eEcosysteme.web() == null || E2eEcosysteme.web().pageReady()),
                () -> reponse + " ; écran " + mc.screen, () -> "écran " + mc.screen.getClass().getSimpleName()
                        + (E2eEcosysteme.web() == null ? " (client sans MCEF : l'appli « Antenne » n'est pas ouverte par la page dans ce passage)" : ""));
        E2eEcosysteme.toucher("Relance (abonnement) : Page : Dev touche l'icône de l'appli « Antenne »", "app-antenna", "op-tab-cards");
        E2eEcosysteme.toucher("Relance (abonnement) : Page : Dev touche l'onglet « Cartes »", "op-tab-cards", "op-tab-cards");
        E2eEcosysteme.dansLaPage("Relance (abonnement) : Page : l'appli « Antenne » montre l'impayé de chaque carte et le total",
                "(function(){return{l:[].map.call(document.querySelectorAll('#ant-card-list .ant-item'),function(c){return c.textContent;}).join(';'),"
                        + "t:(document.getElementById('ant-unpaid')||{}).textContent||''};})()",
                x -> {
                    String total = "Impayés : " + E2eEcosysteme.enPieces(3 * impayeCarte);
                    String dette = "Impayé " + E2eEcosysteme.enPieces(impayeCarte);
                    String l = x.get("l").getAsString();
                    long lignes = 0;
                    for (String carte : l.split(";")) {
                        if ((carte.contains(INSOLVABLE) || carte.contains(USAGER) || carte.contains("Photographe")) && carte.contains(dette)) {
                            lignes++;
                        }
                    }
                    return x.get("t").getAsString().replace('\u00a0', ' ').equals(total.replace('\u00a0', ' ')) && lignes == 3
                            && l.contains("Prépayée") && l.contains("Gratuite");
                }, "t6_page_impayes");
        E2eEcosysteme.toucher("Relance (abonnement) : Page : Dev ferme l'appli", "op-close", "app-antenna");
        pasD(15, "Relance (abonnement) : Dev ferme le téléphone", () -> fermer(),
                () -> ecoule() >= 0.8 && "false".equals(etatDe(DEV).get("session")), () -> "écran " + mc.screen, () -> "session fermée");
    }

    // ================================================================================================
    // Relance
    // ================================================================================================

    static void relance() {
        relever("Relance : ");
        pas("Relance : état de la première phase relu", () -> {
            Map<String, String> f = lireFichier();
            o = position(f.get("origine"));
        }, () -> true, () -> "", () -> "premiere phase : " + lireFichier());
        pasD(30, "Relance : Mairie et Lagon en service sans joueur à côté (tickets revalidés au démarrage)", () -> {},
                () -> ecoule() >= 1.0 && "true".equals(antenneLue(mairie()).get("enService"))
                        && "true".equals(antenneLue(lagon()).get("enService")),
                () -> "Mairie " + antenneLue(mairie()) + " ; Lagon " + antenneLue(lagon()), () -> {
                    Map<String, String> a = antenneLue(mairie());
                    Map<String, String> b = antenneLue(lagon());
                    if (num(a, "plusPres") < 300 || num(b, "plusPres") < 300 || !"true".equals(a.get("ticket"))
                            || !"true".equals(b.get("ticket"))) {
                        throw new IllegalStateException(a + " ; " + b);
                    }
                    return "Mairie : " + sans(rcon("e2etel antenne " + xyz(mairie()))) + " ; Lagon : " + sans(rcon("e2etel antenne " + xyz(lagon())));
                });
        pas("Relance : opérateurs, cartes et tarif appliqués (calculés sur l'état relu)", () -> {}, () -> true, () -> "", () -> {
            Map<String, String> f = lireFichier();
            Map<String, String> m = operateurLu(MAIRIE);
            Map<String, String> l = operateurLu(LAGON);
            String jour = lire(rcon("e2etel jour")).get("jour");
            boolean passe = java.time.LocalDate.parse(jour).isAfter(java.time.LocalDate.parse(f.get("jour")));
            // L'étape seule joue ses minuits avant l'arrêt (lot T6) : le tarif de demain est alors déjà entré en vigueur.
            boolean enAttente = !"-".equals(f.get("tarifDemain"));
            long tarifAttendu = passe && enAttente ? Long.parseLong(f.get("tarifDemain")) : Long.parseLong(f.get("tarif"));
            String demainAttendu = passe ? "-" : f.get("tarifDemain");
            if (!passe || num(m, "tarif") != tarifAttendu || !demainAttendu.equals(m.get("tarifDemain"))
                    || num(m, "actives") != Long.parseLong(f.get("activesMairie"))
                    || num(l, "actives") != Long.parseLong(f.get("activesLagon")) || !m.get("cartes").contains(f.get("anonyme") + ":-:ACTIVE")) {
                throw new IllegalStateException("jour " + jour + " (premiere phase " + f.get("jour") + ") ; Mairie " + m + " ; Lagon " + l);
            }
            return "jour " + jour + " (premiere phase " + f.get("jour") + ") : tarif de Mairie " + m.get("tarif") + " (attendu " + tarifAttendu
                    + "), demain " + m.get("tarifDemain") + " ; cartes actives Mairie " + m.get("actives") + ", Lagon " + l.get("actives")
                    + " ; SIM sans nom toujours ACTIVE";
        });
        abonnementRelanceServeur();
        pas("Relance : Usager et Voisin reviennent ; la ligne d'Usager vit (jeton relu), la copie de Voisin reste morte", () -> {
            reponse = rcon("e2etel entrer " + USAGER + " " + xyz(p(10, 0, 6))) + " | " + rcon("e2etel entrer " + VOISIN + " "
                    + xyz(p(12, 0, 6))) + " | " + rcon("e2etel glisser " + VOISIN);
        }, () -> ecoule() >= 0.5, () -> "", () -> {
            Map<String, String> u = etatDe(USAGER);
            Map<String, String> v = etatDe(VOISIN);
            Map<String, String> g = lire(reponse.split(" \\| ")[2]);
            if (!"ACTIVE".equals(u.get("sim")) || num(u, "barres") != 4 || !MAIRIE.equals(u.get("operateur")) || "ACTIVE".equals(g.get("validite"))
                    || !"REFUSED".equals(g.get("issue")) || !"SIM_UNKNOWN".equals(g.get("dernier"))
                    || !v.get("cartes").contains(":false")) {
                throw new IllegalStateException(reponse + " ; Usager " + u + " ; Voisin " + v);
            }
            return "Usager : sim " + u.get("sim") + ", " + u.get("operateur") + ", " + u.get("barres") + " barres ; Voisin : copie "
                    + v.get("cartes") + ", glissee de nouveau : " + g.get("issue") + " / " + g.get("validite");
        });
        pas("Relance : les messages ont survécu à l'arrêt : le fil d'Usager et son miroir chez Fondatrice (hors ligne) sont relus tels quels", () ->
                reponse = rcon("e2etel msg miroir " + USAGER + " " + FONDATRICE), () -> ecoule() >= 0.5, () -> "", () -> {
                    Map<String, String> avant = lire(lireFichier().get("msgFil"));
                    Map<String, String> apres = lire(reponse);
                    for (String cle : CLES_FIL) {
                        if (!avant.get(cle).equals(apres.get(cle))) {
                            throw new IllegalStateException(cle + " : " + apres.get(cle) + " (avant l'arret " + avant.get(cle) + ")");
                        }
                    }
                    attendu(reponse, "conversations", "1");
                    return "relu : " + sans(reponse) + " (avant l'arret : " + avant + ")";
                });
        photosRelance();
        E2eEcosysteme.relance();
        abonnementRelance();
        pas("Relance : un maire simulé tente « /operator remove Lagon » sans motif lisible : refusé", () ->
                reponse = rcon("e2etel maire motifvide " + LAGON), () -> ecoule() >= 0.3, () -> "", () -> {
                    Map<String, String> r = lire(reponse);
                    if (!"true".equals(r.get("elu")) || !"0".equals(r.get("demande")) || !"true".equals(r.get("existe"))
                            || !r.get("clesDemande").contains("remove_reason_required")) {
                        throw new IllegalStateException(reponse);
                    }
                    return "motif vide refuse : " + sans(reponse) + " (« " + tr("command.oneforallsurvival.operator.remove_reason_required") + " »)";
                });
        pas("Relance : le maire simulé supprime « Lagon » (/operator remove … puis confirm)", () -> {
            // La caisse de Lagon avant la suppression : ce que le fondateur doit recevoir (0 au lot T2, aucun dépôt).
            VU.put("caisseLagon", operateurLu(LAGON).get("caisse"));
            reponse = rcon("e2etel maire supprimer " + LAGON + " fin de l'essai du telephone");
        }, () -> ecoule() >= 0.3, () -> "", () -> {
            Map<String, String> r = lire(reponse);
            if (!"1".equals(r.get("demande")) || !"1".equals(r.get("confirme")) || !"false".equals(r.get("existe"))
                    || !r.get("clesConfirme").contains("command.oneforallsurvival.operator.removed") || !"0".equals(VU.get("caisseLagon"))) {
                throw new IllegalStateException(reponse + " ; caisse avant " + VU.get("caisseLagon"));
            }
            return "Lagon supprime : " + sans(reponse) + " ; caisse avant la suppression " + VU.get("caisseLagon");
        });
        pas("Relance : toutes les cartes de Lagon sont désactivées au registre", () -> {}, () -> ecoule() >= 0.3, () -> "", () -> {
            Map<String, String> f = lireFichier();
            Map<String, String> c = lire(rcon("e2etel cartesde " + f.get("idLagon")));
            long attendu = Long.parseLong(f.get("activesLagon"));
            if (num(c, "total") != attendu || num(c, "desactivees") != attendu || num(c, "actives") != 0 || num(c, "suspendues") != 0
                    || !"false".equals(c.get("operateurExiste"))) {
                throw new IllegalStateException("cartes de Lagon : " + c + " (" + attendu + " attendues, toutes desactivees)");
            }
            return "cartes de Lagon relues au registre : " + sans(rcon("e2etel cartesde " + f.get("idLagon")));
        });
        pas("Relance : Usager écrit à Fondatrice dont l'opérateur est supprimé : non distribué, rien chez elle", () ->
                reponse = rcon("e2etel msg envoyer " + USAGER + " " + FONDATRICE + " cinq"), () -> ecoule() >= 0.5, () -> "", () -> {
                    attendu(reponse, "issue", "UNDELIVERED", "texteOk", "true", "nDe", "5");
                    Map<String, String> r = lire(reponse);
                    if (!r.get("filDe").endsWith("OUT.UNDELIVERED]") || "-".equals(r.get("cle"))) {
                        throw new IllegalStateException(sans(reponse));
                    }
                    return "operateur supprime : " + sans(reponse);
                });
        pasD(20, "Relance : l'antenne de Lagon s'arrête (STOPPED), désinscrite, ticket rendu", () -> {},
                () -> ecoule() >= 1.0 && "STOPPED".equals(antenneLue(lagon()).get("etat")), () -> antenneLue(lagon()).toString(), () -> {
                    Map<String, String> a = antenneLue(lagon());
                    if (!"false".equals(a.get("inscrite")) || !"false".equals(a.get("ticket")) || !"false".equals(a.get("enService"))) {
                        throw new IllegalStateException("antenne de Lagon " + a);
                    }
                    return "Lagon : " + sans(rcon("e2etel antenne " + xyz(lagon())));
                });
        pas("Relance : Fondatrice revient : sa carte de Lagon est désactivée ; l'avis et la caisse (0) lui arrivent", () ->
                reponse = rcon("e2etel entrer " + FONDATRICE + " " + xyz(p(52, 0, 6))), () -> ecoule() >= 0.5, () -> "", () -> {
                    Map<String, String> e = lire(reponse);
                    Map<String, String> s = etatDe(FONDATRICE);
                    Map<String, String> att = lire(rcon("e2etel attente " + FONDATRICE));
                    if (!e.get("connexion").contains("message.oneforallsurvival.operator.removed_founder")
                            || !"DEACTIVATED".equals(s.get("sim")) || num(att, "valeur") != 0 || num(e, "porte") != 0) {
                        throw new IllegalStateException(reponse + " ; telephone " + s + " ; attente " + att);
                    }
                    return "Fondatrice a la connexion : " + e.get("connexion") + " ; son telephone : sim " + s.get("sim") + " ; en attente "
                            + att.get("valeur") + " cuivre, porte " + e.get("porte") + " (caisse de Lagon : 0, aucun depot au lot T2)";
                });
        pas("Relance : Fondatrice, Usager, Voisin et Photographe se déconnectent", () -> reponse = rcon("e2etel quitter " + FONDATRICE) + " | "
                + rcon("e2etel quitter " + USAGER) + " | " + rcon("e2etel quitter " + VOISIN) + " | " + rcon("e2etel quitter " + PHOTOGRAPHE),
                () -> ecoule() >= 0.5, () -> "",
                () -> "deconnectes : " + sans(reponse));
    }

    /**
     * Avant le {@code /stop}, même après un échec (revue de la tâche 13, I1) : Dev redevient opérateur d'abord (sinon
     * le {@code /stop} est refusé et le serveur reste allumé), puis son mode, la difficulté, la règle des naissances, son
     * rôle, le maire et sa seconde main sont rendus, et les joueurs simulés de l'étape sortent.
     */
    static void rangerAvantArret(Minecraft minecraft) {
        if (minecraft.player == null || depart == null) {
            return;
        }
        mc = minecraft;
        try {
            rcon("op " + nom());
            rcon("e2etel quitter " + FONDATRICE);
            rcon("e2etel quitter " + USAGER);
            rcon("e2etel quitter " + VOISIN);
            rcon("e2etel quitter " + PHOTOGRAPHE);
            rcon("e2eelec quitter " + LOCATAIRE);
            rcon("e2eelec quitter " + INSOLVABLE);
            rcon("e2eelec quitter " + SUSPENDU);
            // Le coin des abonnés est rendu par son étape ; ne PAS refaire « forceload remove » ici : sur un chunk qui n'est
            // plus forcé, le jeu remet à zéro l'indicateur « à écrire » des chunks forcés, et les tickets des antennes
            // (Forge) ne sont alors jamais écrits au monde (constaté le 06/12 : relance sans ticket).
            if (!enCours) {
                // L'étape est finie (ou pas commencée) : ses réglages sont déjà rendus ; ceux des étapes suivantes restent.
                return;
            }
            rcon("gamemode survival " + nom());
            rcon("difficulty " + difficulteAvant);
            rcon("gamerule doMobSpawning " + naissancesAvant);
            rcon("role set " + nom() + " " + roleDevAvant);
            if (DEV.equals(maireAvant)) {
                rcon("role mayor set " + nom());
            }
            if (secondeMainAvant) {
                rcon("item replace entity " + nom() + " weapon.offhand with minecraft:air");
            }
        } catch (RuntimeException e) {
            LOG.error("[e2e] rcon impossible avant l'arret", e);
        }
    }
}
