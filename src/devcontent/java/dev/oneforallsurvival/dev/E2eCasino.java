package dev.oneforallsurvival.dev;

import dev.oneforallsurvival.casino.CasinoNpcEntity;
import dev.oneforallsurvival.casino.CasinoTrade;
import dev.oneforallsurvival.casino.client.CasinoShopScreen;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * L'étape du lot C1 du casino sur le serveur dédié (jouée seule, {@code E2E_CASINO_SEULE}) : Dev, simple citoyen avec 1 000
 * cuivres, clique le PNJ vendeur d'un vrai clic droit, règle ses jetons avec les vrais boutons de l'écran et achète ;
 * puis, devant le PNJ racheteur, un rachat que le coffre ne peut pas payer est annulé en entier (jetons et pièces intacts,
 * alerte au registre), et le même rachat passe quand le coffre est rempli. À la relance du serveur, le casino, son coffre,
 * ses PNJ et son registre sont relus du disque et un nouvel achat fonctionne encore. L'étape ne compare que ses propres
 * lignes : aucune valeur globale (économie, trésor, {@code /eco stats}).
 */
final class E2eCasino {

    private static final Logger LOG = LogManager.getLogger("oneforallsurvival-e2e");
    private static final String FICHIER = "e2e-casino.txt";
    private static final int Y = 236;
    private static final Pattern CLE_VALEUR = Pattern.compile("(\\w+)=([^\\s]+)");
    /** Rangée des boutons de l'écran d'échange (ordre de {@code CasinoShopScreen#init}). */
    private static final int MOINS_1 = 0;
    private static final int PLUS_1 = 1;
    private static final int PLUS_5 = 3;
    private static final int PLUS_25 = 5;
    private static final int CLEF = 6;
    private static final int ACTION = 7;

    private record Pas(String legende, Runnable action, BooleanSupplier pret, Supplier<String> echec,
            Supplier<String> succes, double delai) {}

    private static final List<Pas> PAS = new ArrayList<>();
    private static final Properties MEMOIRE = new Properties();
    private static Minecraft mc;
    private static int index;
    private static boolean actionFaite;
    private static long debut;
    private static long derniereLecture;
    private static Map<String, String> lu = Map.of();
    private static BlockPos origine;
    private static String role = "citoyen";

    private E2eCasino() {}

    static String legende() {
        return index < PAS.size() ? PAS.get(index).legende() : "casino";
    }

    static boolean avancer(Minecraft minecraft) {
        mc = minecraft;
        if (index >= PAS.size()) {
            return true;
        }
        Pas pas = PAS.get(index);
        if (!actionFaite) {
            LOG.info("[e2e] pas : {}", pas.legende());
            pas.action().run();
            actionFaite = true;
            debut = System.nanoTime();
            derniereLecture = 0L;
            return false;
        }
        if (pas.pret().getAsBoolean()) {
            if (pas.succes() != null) {
                E2eClient.pass(pas.succes().get());
            }
            index++;
            actionFaite = false;
        } else if (ecoule() > pas.delai()) {
            rcon("op " + nom());
            E2eClient.fail(pas.legende() + " : " + pas.echec().get());
        }
        return false;
    }

    private static double ecoule() {
        return (System.nanoTime() - debut) / 1e9;
    }

    private static void pas(double delai, String legende, Runnable action, BooleanSupplier pret, Supplier<String> echec,
            Supplier<String> succes) {
        PAS.add(new Pas(legende, action, pret, echec, succes, delai));
    }

    private static String rcon(String commande) {
        return E2eReseau.rcon(commande);
    }

    private static String nom() {
        return mc.player.getGameProfile().getName();
    }

    private static Map<String, String> lire(String reponse) {
        Map<String, String> out = new LinkedHashMap<>();
        Matcher m = CLE_VALEUR.matcher(reponse);
        while (m.find()) {
            out.put(m.group(1), m.group(2).strip());
        }
        return out;
    }

    private static String coin() {
        return origine.getX() + " " + Y + " " + origine.getZ();
    }

    /** L'état lu au serveur, au plus une fois par seconde. */
    private static Map<String, String> etat() {
        long maintenant = System.nanoTime();
        if (maintenant - derniereLecture > 1_000_000_000L) {
            derniereLecture = maintenant;
            lu = lire(rcon("e2ecasino etat " + coin() + " " + nom()));
        }
        return lu;
    }

    private static long entier(String cle) {
        return Long.parseLong(etat().getOrDefault(cle, "-9"));
    }

    private static Vec3 pnj(boolean vendeur) {
        return new Vec3(origine.getX() + (vendeur ? 3.5 : 5.5), Y + 1.0, origine.getZ() + 1.5);
    }

    private static void viser(Vec3 cible) {
        Vec3 d = cible.subtract(mc.player.getEyePosition());
        float lacet = (float) (Math.toDegrees(Math.atan2(d.z, d.x)) - 90.0);
        mc.player.setYRot(lacet);
        mc.player.setYHeadRot(lacet);
        mc.player.setXRot((float) -Math.toDegrees(Math.atan2(d.y, Math.sqrt(d.x * d.x + d.z * d.z))));
    }

    /** Le vrai clic droit du jeu ({@code Minecraft.startUseItem}), sur ce que le regard vise. */
    private static void clicDroit() {
        try {
            java.lang.reflect.Method m = Minecraft.class.getDeclaredMethod("startUseItem");
            m.setAccessible(true);
            m.invoke(mc);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private static CasinoShopScreen ecran() {
        return (CasinoShopScreen) mc.screen;
    }

    /** Appuie sur le bouton d'après son rang dans l'écran : la vraie fonction du bouton, donc le vrai paquet. */
    private static void appuyer(int rang, int fois) {
        List<Button> boutons = mc.screen.children().stream().filter(Button.class::isInstance).map(Button.class::cast).toList();
        for (int i = 0; i < fois; i++) {
            boutons.get(rang).onPress();
        }
    }

    /** Vise un PNJ et ouvre son écran d'un vrai clic droit. */
    private static void ouvrir(String legende, boolean vendeur, Supplier<String> succes) {
        pas(15, legende + " : viser", () -> {
            mc.setScreen(null);
            for (int i = 0; i < 9; i++) {
                if (mc.player.getInventory().getItem(i).isEmpty()) {
                    mc.player.getInventory().selected = i;
                    break;
                }
            }
            viser(pnj(vendeur).add(0.0, 0.9, 0.0));
        }, () -> ecoule() > 1.0, () -> "", null);
        pas(20, legende + " : clic droit", E2eCasino::clicDroit,
                () -> mc.screen instanceof CasinoShopScreen s
                        && s.getMenu().kind() == (vendeur ? CasinoNpcEntity.VENDOR : CasinoNpcEntity.BUYER) && ecoule() > 1.5,
                () -> "écran " + mc.screen + ", regard sur " + mc.hitResult + ", joueur en " + mc.player.position(), succes);
    }

    private static Path fichier() {
        return mc.gameDirectory.toPath().resolve(FICHIER);
    }

    private static void commencer() {
        PAS.clear();
        index = 0;
        actionFaite = false;
        lu = Map.of();
        derniereLecture = 0L;
    }

    static void premierePhase() {
        commencer();
        MEMOIRE.clear();
        pas(40, "casino : Dev citoyen avec 1 000 cuivres devant les deux PNJ", () -> {
            origine = mc.player.blockPosition().offset(14, 0, 14);
            role = lire(rcon("e2esoins parties " + nom())).getOrDefault("role", "citoyen");
            int x = origine.getX();
            int z = origine.getZ();
            rcon("gamemode spectator " + nom());
            rcon("e2ecasino ranger " + coin());
            rcon("e2ecasino bati " + coin());
            rcon("tp " + nom() + " " + (x + 4.5) + " " + (Y + 1) + " " + (z + 3.5) + " 0 0");
            rcon("effect clear " + nom());
            rcon("e2esoins soigner " + nom());
            rcon("e2epaillasse sac_garder " + nom());
            rcon("clear " + nom());
            rcon("e2ecasino coffre 0");
            rcon("e2ecasino joueur " + nom() + " 1000");
            rcon("gamemode survival " + nom());
            rcon("role set " + nom() + " citoyen");
            rcon("deop " + nom());
        }, () -> ecoule() > 4.0 && !mc.player.hasPermissions(2) && mc.player.onGround()
                && entier("bloc") == 1 && entier("note") == 1 && entier("pnj") == 2 && entier("pieces") == 1000
                && entier("jetons") == 0 && entier("coffre") == 0,
                () -> "op " + mc.player.hasPermissions(2) + ", état " + lu,
                () -> "Dev citoyen sans droits, 1 000 cuivres, coffre posé et noté, deux PNJ : " + lu);

        // 1. L'achat : vrai clic droit sur le vendeur, vrais boutons.
        ouvrir("casino vendeur", true, () -> "un citoyen ouvre l'écran du vendeur d'un vrai clic droit");
        pas(30, "casino : achat de 38 jetons (25 + 2 x 5 + 3)", () -> {
            appuyer(PLUS_25, 1);
            appuyer(PLUS_5, 2);
            appuyer(PLUS_1, 3);
            appuyer(ACTION, 1);
        }, () -> ecoule() > 1.0 && entier("coffre") == 380 && entier("jetons") == 38 && entier("pieces") == 620
                && entier("vendus") == 38 && entier("ventes") == 1
                && ecran().getMenu().lastResult() == CasinoTrade.Result.DONE.ordinal() + 1,
                () -> "état " + lu + ", résultat écran " + ecran().getMenu().lastResult(),
                () -> "achat : le coffre gagne exactement 380 cuivres, le client perd 380 (620 restent) et porte 38 jetons ; "
                        + "une ligne de vente au registre, l'écran dit « fait »");

        // 2. Le rachat impayable : annulé en entier, l'alerte au registre.
        pas(20, "casino : le coffre n'a plus que 100 cuivres", () -> {
            mc.player.closeContainer();
            rcon("e2ecasino coffre 100");
        }, () -> ecoule() > 2.0 && entier("coffre") == 100, () -> "état " + lu, null);
        ouvrir("casino racheteur", false, () -> "un citoyen ouvre l'écran du racheteur d'un vrai clic droit");
        pas(30, "casino : rachat de 38 jetons que le coffre ne peut pas payer", () -> {
            appuyer(CLEF, 1); // « Tout mettre »
            appuyer(ACTION, 1);
        }, () -> ecoule() > 1.0 && entier("refus") == 1 && entier("alertes") == 1 && entier("jetons") == 38
                && entier("pieces") == 620 && entier("coffre") == 100 && entier("rachetes") == 0
                && ecran().getMenu().lastResult() == CasinoTrade.Result.REFUSED.ordinal() + 1,
                () -> "état " + lu + ", résultat écran " + ecran().getMenu().lastResult(),
                () -> "rachat refusé : annulé en entier (38 jetons gardés, 620 cuivres, coffre 100), une ligne refus et une "
                        + "ligne alerte au registre, l'écran dit « refusé »");

        // 3. Le coffre se remplit : le même rachat passe, au prix de vente.
        pas(30, "casino : le coffre rempli, le rachat passe", () -> {
            rcon("e2ecasino coffre 1000");
            appuyer(CLEF, 1);
            appuyer(ACTION, 1);
        }, () -> ecoule() > 2.0 && entier("coffre") == 620 && entier("jetons") == 0 && entier("pieces") == 1000
                && entier("rachetes") == 38 && entier("rachats") == 1 && entier("circ") == 0
                && ecran().getMenu().lastResult() == CasinoTrade.Result.DONE.ordinal() + 1,
                () -> "état " + lu + ", résultat écran " + ecran().getMenu().lastResult(),
                () -> "rachat : le coffre perd exactement 380 cuivres (1 000 vers 620), le client les retrouve (1 000), plus de "
                        + "jetons, 38 vendus et 38 rachetés : 0 en circulation");

        // 4. Pour la relance : l'état noté, la salle laissée en place.
        pas(30, "casino : sortie", () -> {
            mc.player.closeContainer();
            for (String cle : new String[] {"coffre", "vendus", "rachetes", "lignes", "pnj", "refus", "alertes"}) {
                MEMOIRE.setProperty(cle, String.valueOf(entier(cle)));
            }
            MEMOIRE.setProperty("role", role);
            MEMOIRE.setProperty("x", String.valueOf(origine.getX()));
            MEMOIRE.setProperty("z", String.valueOf(origine.getZ()));
            try (var w = Files.newBufferedWriter(fichier(), StandardCharsets.UTF_8)) {
                MEMOIRE.store(w, "etape du casino");
            } catch (IOException e) {
                LOG.error("[e2e] {} non ecrit", FICHIER, e);
            }
            rangerSac(false);
        }, () -> ecoule() > 2.0 && mc.player.hasPermissions(2), () -> "op " + mc.player.hasPermissions(2),
                () -> "au disque pour la relance : coffre " + MEMOIRE.getProperty("coffre") + ", "
                        + MEMOIRE.getProperty("vendus") + " vendus, " + MEMOIRE.getProperty("rachetes") + " rachetés, "
                        + MEMOIRE.getProperty("lignes") + " lignes au registre");
    }

    /** Dev rendu à son sac, à son rôle et opérateur. {@code tout} : la salle retirée aussi. */
    private static void rangerSac(boolean tout) {
        rcon("op " + nom());
        rcon("clear " + nom());
        rcon("e2ecasino joueur " + nom() + " 0");
        rcon("e2epaillasse sac_rendre " + nom());
        rcon("role set " + nom() + " " + role);
        rcon("tp " + nom() + " " + (origine.getX() - 8.5) + " " + (Y + 1) + " " + (origine.getZ() + 2.5));
        if (tout) {
            rcon("e2ecasino ranger " + coin());
        }
    }

    static void rangerAvantArret(Minecraft minecraft) {
        if (origine == null || index >= PAS.size() || minecraft.player == null) {
            return;
        }
        mc = minecraft;
        rangerSac(false);
    }

    static void relance() {
        commencer();
        pas(60, "casino : après la relance du serveur", () -> {
            MEMOIRE.clear();
            try (var r = Files.newBufferedReader(fichier(), StandardCharsets.UTF_8)) {
                MEMOIRE.load(r);
            } catch (IOException e) {
                throw new IllegalStateException(FICHIER + " illisible : le premier passage n'a pas été joué", e);
            }
            origine = new BlockPos(Integer.parseInt(MEMOIRE.getProperty("x")), Y, Integer.parseInt(MEMOIRE.getProperty("z")));
            role = MEMOIRE.getProperty("role");
            rcon("e2epaillasse sac_garder " + nom());
            rcon("gamemode spectator " + nom());
            rcon("tp " + nom() + " " + (origine.getX() + 4.5) + " " + (Y + 1) + " " + (origine.getZ() + 3.5) + " 0 0");
            rcon("clear " + nom());
            rcon("e2ecasino joueur " + nom() + " 1000");
            rcon("gamemode survival " + nom());
            rcon("role set " + nom() + " citoyen");
            rcon("deop " + nom());
        }, () -> ecoule() > 4.0 && !mc.player.hasPermissions(2) && mc.player.onGround()
                && entier("casino") == 1 && entier("bloc") == 1 && entier("note") == 1
                && String.valueOf(entier("coffre")).equals(MEMOIRE.getProperty("coffre"))
                && String.valueOf(entier("vendus")).equals(MEMOIRE.getProperty("vendus"))
                && String.valueOf(entier("rachetes")).equals(MEMOIRE.getProperty("rachetes"))
                && String.valueOf(entier("lignes")).equals(MEMOIRE.getProperty("lignes"))
                && String.valueOf(entier("pnj")).equals(MEMOIRE.getProperty("pnj")),
                () -> "lu " + lu + ", attendu " + MEMOIRE,
                () -> "après la relance : casino, coffre posé, " + lu.get("pnj") + " PNJ, coffre " + lu.get("coffre")
                        + ", " + lu.get("lignes") + " lignes au registre, tout relu du disque");
        ouvrir("casino vendeur après la relance", true, () -> "le PNJ relu du disque s'ouvre encore d'un vrai clic droit");
        pas(30, "casino : un achat de 5 jetons après la relance", () -> {
            appuyer(PLUS_1, 5);
            appuyer(ACTION, 1);
        }, () -> ecoule() > 1.0 && entier("jetons") == 5 && entier("pieces") == 950
                && entier("coffre") == Long.parseLong(MEMOIRE.getProperty("coffre")) + 50
                && entier("vendus") == Long.parseLong(MEMOIRE.getProperty("vendus")) + 5,
                () -> "état " + lu + ", attendu coffre " + MEMOIRE.getProperty("coffre") + " + 50",
                () -> "achat de 5 jetons après la relance : le coffre gagne exactement 50 cuivres, le client perd 50");
        pas(20, "casino : rangement", () -> {
            mc.player.closeContainer();
            rangerSac(true);
        }, () -> ecoule() > 2.0 && mc.player.hasPermissions(2), () -> "Dev pas rendu opérateur", null);
    }
}
