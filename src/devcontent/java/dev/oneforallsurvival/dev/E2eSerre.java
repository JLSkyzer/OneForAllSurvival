package dev.oneforallsurvival.dev;

import dev.oneforallsurvival.farm.greenhouse.GreenhouseControllerBlockEntity;
import dev.oneforallsurvival.farm.greenhouse.GreenhouseScan;
import dev.oneforallsurvival.farm.greenhouse.client.GreenhouseScreen;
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
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * L'étape du lot D de l'agriculteur sur le serveur dédié (jouée seule, {@code E2E_SERRE_SEULE}) : Dev, simple citoyen, ouvre
 * d'un vrai clic droit l'écran d'un contrôleur de serre, voit la serre complète et alimentée pousser plus vite, voit la vitre
 * cassée nommée à l'écran (rien ne pousse en plus), puis le courant coupé et rendu sans qu'une culture ou une terre soit perdue.
 * À la relance du serveur, le contrôleur, ses cultures et son eau sont relus du disque. L'étape ne compare que ses propres
 * lignes : aucune valeur globale (économie, trésor).
 */
final class E2eSerre {

    private static final Logger LOG = LogManager.getLogger("oneforallsurvival-e2e");
    private static final String FICHIER = "e2e-serre.txt";
    private static final int Y = 230;
    private static final Pattern CLE_VALEUR = Pattern.compile("(\\w+)=([^\\s]+)");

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
    private static int extrasRef;
    private static int culturesRef;
    private static int terresRef;

    private E2eSerre() {}

    static String legende() {
        return index < PAS.size() ? PAS.get(index).legende() : "serre";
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

    private static BlockPos controleur() {
        return new BlockPos(origine.getX() + 1, Y + 1, origine.getZ() + 1);
    }

    /** L'état lu au serveur, au plus une fois par seconde. */
    private static Map<String, String> etat() {
        long maintenant = System.nanoTime();
        if (maintenant - derniereLecture > 1_000_000_000L) {
            derniereLecture = maintenant;
            lu = lire(rcon("e2eserre etat " + coin()));
        }
        return lu;
    }

    private static int entier(String cle) {
        return Integer.parseInt(etat().getOrDefault(cle, "-9"));
    }

    private static String texte(String cle) {
        return etat().getOrDefault(cle, "?");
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

    /** Ouvre l'écran du contrôleur d'un vrai clic droit, la main vide, et attend le premier relevé du serveur. */
    private static void ouvrir(String legende, BooleanSupplier relevePret, Supplier<String> echec, Supplier<String> succes) {
        pas(15, legende + " : viser", () -> {
            mc.setScreen(null);
            for (int i = 0; i < 9; i++) {
                if (mc.player.getInventory().getItem(i).isEmpty()) {
                    mc.player.getInventory().selected = i;
                    break;
                }
            }
            viser(controleur().getCenter());
        }, () -> ecoule() > 1.0, () -> "", null);
        pas(20, legende + " : clic droit", E2eSerre::clicDroit,
                () -> mc.screen instanceof GreenhouseScreen e && e.getMenu().pos().equals(controleur()) && ecoule() > 2.0
                        && relevePret.getAsBoolean(), echec, succes);
    }

    private static GreenhouseScreen ecran() {
        return (GreenhouseScreen) mc.screen;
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
        pas(40, "serre : Dev citoyen, une serre de verre alimentée", () -> {
            origine = mc.player.blockPosition().offset(10, 0, 0);
            role = lire(rcon("e2esoins parties " + nom())).getOrDefault("role", "citoyen");
            int x = origine.getX();
            int z = origine.getZ();
            rcon("gamemode spectator " + nom());
            rcon("e2eserre ranger " + coin());
            rcon("e2eserre bati " + coin());
            rcon("e2eserre courant " + coin() + " on");
            rcon("e2eserre reglage 20");
            // Dans le couloir de pierre (z + 2), en face du contrôleur : la main vide, comme un citoyen.
            rcon("tp " + nom() + " " + (x + 1.5) + " " + (Y + 1) + " " + (z + 2.5) + " 180 20");
            rcon("effect clear " + nom());
            rcon("e2esoins soigner " + nom());
            rcon("e2epaillasse sac_garder " + nom());
            rcon("clear " + nom());
            rcon("gamemode survival " + nom());
            rcon("role set " + nom() + " citoyen");
            rcon("deop " + nom());
        }, () -> ecoule() > 4.0 && !mc.player.hasPermissions(2) && mc.player.onGround()
                && "COMPLETE".equals(texte("releve")) && entier("suivies") > 0,
                () -> "op " + mc.player.hasPermissions(2) + ", y " + mc.player.getY() + ", état " + lu,
                () -> "Dev citoyen sans droits, dans une serre de verre : relevé " + lu.get("releve") + ", "
                        + lu.get("suivies") + " cultures suivies, " + lu.get("etat"));

        // 1. Ouverte à tous, complète : l'écran le dit.
        ouvrir("serre complète", () -> ecran().getMenu().status() == GreenhouseScan.Status.COMPLETE,
                () -> "écran " + mc.screen + ", relevé " + (mc.screen instanceof GreenhouseScreen e ? e.getMenu().status() : "-")
                        + ", regard sur " + mc.hitResult + ", joueur en " + mc.player.position(),
                () -> "un citoyen ouvre l'écran du contrôleur d'un vrai clic droit : serre complète, "
                        + ecran().getMenu().value(GreenhouseControllerBlockEntity.DATA_CELLS) + " cases, "
                        + ecran().getMenu().value(GreenhouseControllerBlockEntity.DATA_CROPS) + " cultures");
        pas(40, "serre : alimentée et complète, elle pousse plus vite", () -> {
            mc.player.closeContainer();
            extrasRef = entier("extras");
        }, () -> ecoule() > 3.0 && entier("extras") - extrasRef >= 3 && "RUNNING".equals(texte("etat")),
                () -> "extras " + (entier("extras") - extrasRef) + " en " + String.format("%.0f", ecoule()) + " s, état " + lu,
                () -> "serre en marche : " + (entier("extras") - extrasRef) + " croissances en plus en "
                        + String.format("%.0f", ecoule()) + " s (multiplicateur d'essai x20)");

        // 2. Une vitre cassée : l'écran nomme l'ouverture, rien ne pousse en plus.
        pas(20, "serre : une vitre du mur est cassée", () -> {
            rcon("e2eserre vitre " + coin() + " casse");
            culturesRef = entier("cultures");
            terresRef = entier("terres");
        }, () -> ecoule() > 2.0 && "OPEN".equals(texte("releve")),
                () -> "relevé " + lu, null);
        ouvrir("serre ouverte", () -> ecran().getMenu().status() == GreenhouseScan.Status.OPEN,
                () -> "écran " + mc.screen + ", relevé " + (mc.screen instanceof GreenhouseScreen e ? e.getMenu().status() : "-"),
                () -> {
                    BlockPos attendu = origine.offset(0, Y - origine.getY() + 2, 3);
                    BlockPos dit = ecran().getMenu().openingAt();
                    LOG.info("[e2e] ouverture dite {} pour une vitre cassée en {}", dit, attendu);
                    return "l'écran dit « ouverte » et nomme l'ouverture près de " + dit.getX() + ", " + dit.getY() + ", "
                            + dit.getZ() + " (vitre cassée en " + attendu.getX() + ", " + attendu.getY() + ", "
                            + attendu.getZ() + ")";
                });
        pas(15, "serre : l'ouverture nommée est la bonne", () -> {}, () -> {
            BlockPos attendu = new BlockPos(origine.getX(), Y + 2, origine.getZ() + 3);
            return ecran().getMenu().openingAt().distManhattan(attendu) <= 2;
        }, () -> "l'écran nomme " + ecran().getMenu().openingAt() + " au lieu de près de " + origine.offset(0, Y - origine.getY() + 2, 3),
                () -> "la position affichée est à moins de 2 blocs de la vitre cassée");
        pas(40, "serre : ouverte, plus de croissance en plus ; rien perdu", () -> {
            mc.player.closeContainer();
            extrasRef = entier("extras");
        }, () -> ecoule() > 10.0 && entier("extras") == extrasRef && "STOPPED".equals(texte("etat"))
                && entier("cultures") == culturesRef && entier("terres") == terresRef,
                () -> "extras " + (entier("extras") - extrasRef) + ", état " + lu + ", cultures " + culturesRef + ", terres "
                        + terresRef,
                () -> "ouverte : à l'arrêt, 0 croissance en plus en 10 s, " + culturesRef + " cultures et " + terresRef
                        + " terres intactes");

        // 3. Refermée puis coupée : le courant qui s'en va ne tue personne.
        pas(40, "serre : refermée, elle repart", () -> rcon("e2eserre vitre " + coin() + " pose"),
                () -> ecoule() > 3.0 && "RUNNING".equals(texte("etat")) && "COMPLETE".equals(texte("releve")),
                () -> "état " + lu, () -> "la vitre remise : la serre repart (relevé relu en moins de 3 s)");
        pas(30, "serre : courant coupé", () -> {
            extrasRef = entier("extras");
            rcon("e2eserre courant " + coin() + " off");
        }, () -> ecoule() > 12.0 && "NO_POWER".equals(texte("etat")) && entier("extras") == extrasRef,
                () -> "état " + lu + ", extras " + (entier("extras") - extrasRef),
                () -> "sans courant : état NO_POWER, 0 croissance en plus en 12 s");
        pas(10, "serre : la coupure n'a rien tué", () -> {},
                () -> entier("cultures") == culturesRef && entier("terres") == terresRef,
                () -> "cultures " + entier("cultures") + " au lieu de " + culturesRef + ", terres " + entier("terres")
                        + " au lieu de " + terresRef,
                () -> "après la coupure : " + culturesRef + " cultures et " + terresRef + " terres, aucune perdue");
        pas(40, "serre : courant rendu, elle repart", () -> {
            rcon("e2eserre courant " + coin() + " on");
            extrasRef = entier("extras");
        }, () -> ecoule() > 3.0 && "RUNNING".equals(texte("etat")) && entier("extras") - extrasRef >= 2,
                () -> "état " + lu + ", extras " + (entier("extras") - extrasRef),
                () -> "courant rendu : elle pousse de nouveau (" + (entier("extras") - extrasRef) + " en plus)");

        // 4. Pour la relance : de l'eau, le courant coupé pour que rien ne bouge, l'état noté.
        pas(30, "serre : eau potable, puis arrêt à plat", () -> {
            rcon("e2eserre courant " + coin() + " off");
            rcon("e2eserre eau " + coin() + " 1000");
        }, () -> ecoule() > 3.0 && entier("eau") == 1000 && "NO_POWER".equals(texte("etat")),
                () -> "état " + lu, () -> "1000 mB d'eau potable dans le réservoir, la serre sans courant (rien ne bouge)");
        pas(30, "serre : sortie", () -> {
            mc.player.closeContainer();
            MEMOIRE.setProperty("cultures", String.valueOf(entier("cultures")));
            MEMOIRE.setProperty("terres", String.valueOf(entier("terres")));
            MEMOIRE.setProperty("suivies", String.valueOf(entier("suivies")));
            MEMOIRE.setProperty("eau", String.valueOf(entier("eau")));
            MEMOIRE.setProperty("role", role);
            MEMOIRE.setProperty("x", String.valueOf(origine.getX()));
            MEMOIRE.setProperty("y", String.valueOf(mc.player.blockPosition().getY()));
            MEMOIRE.setProperty("z", String.valueOf(origine.getZ()));
            try (var w = Files.newBufferedWriter(fichier(), StandardCharsets.UTF_8)) {
                MEMOIRE.store(w, "etape de la serre");
            } catch (IOException e) {
                LOG.error("[e2e] {} non ecrit", FICHIER, e);
            }
            rangerSac(false);
        }, () -> ecoule() > 2.0 && mc.player.hasPermissions(2),
                () -> "op " + mc.player.hasPermissions(2),
                () -> "au disque pour la relance : " + MEMOIRE.getProperty("cultures") + " cultures, "
                        + MEMOIRE.getProperty("terres") + " terres, " + MEMOIRE.getProperty("eau") + " mB");
    }

    /** Dev rendu à son sac, à son rôle et opérateur. {@code tout} : la serre retirée aussi (rien ne la relit plus). */
    private static void rangerSac(boolean tout) {
        rcon("op " + nom());
        rcon("clear " + nom());
        rcon("e2epaillasse sac_rendre " + nom());
        rcon("role set " + nom() + " " + role);
        rcon("tp " + nom() + " " + (origine.getX() - 8.5) + " " + (Y + 1) + " " + (origine.getZ() + 2.5));
        if (tout) {
            rcon("e2eserre ranger " + coin());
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
        pas(60, "serre : après la relance du serveur", () -> {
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
            rcon("tp " + nom() + " " + (origine.getX() + 2.5) + " " + (Y + 1) + " " + (origine.getZ() + 2.5) + " 180 20");
            rcon("gamemode survival " + nom());
            rcon("role set " + nom() + " citoyen");
            rcon("deop " + nom());
        }, () -> ecoule() > 4.0 && !mc.player.hasPermissions(2) && mc.player.onGround()
                && !"absent".equals(texte("controleur"))
                && String.valueOf(entier("cultures")).equals(MEMOIRE.getProperty("cultures"))
                && String.valueOf(entier("terres")).equals(MEMOIRE.getProperty("terres"))
                && String.valueOf(entier("eau")).equals(MEMOIRE.getProperty("eau")),
                () -> "lu " + lu + ", attendu " + MEMOIRE,
                () -> "après la relance : le contrôleur est relu du disque, " + lu.get("cultures") + " cultures, "
                        + lu.get("terres") + " terres, " + lu.get("eau") + " mB d'eau");
        ouvrir("serre après la relance", () -> ecran().getMenu().status() == GreenhouseScan.Status.COMPLETE,
                () -> "écran " + mc.screen + ", relevé " + (mc.screen instanceof GreenhouseScreen e ? e.getMenu().status() : "-"),
                () -> "relue du disque, la serre est toujours complète à l'écran (" + ecran().getMenu().value(
                        GreenhouseControllerBlockEntity.DATA_CROPS) + " cultures suivies, eau "
                        + ecran().getMenu().value(GreenhouseControllerBlockEntity.DATA_WATER) + " mB)");
        pas(20, "serre : rangement", () -> {
            mc.player.closeContainer();
            rangerSac(true);
        }, () -> ecoule() > 2.0 && mc.player.hasPermissions(2), () -> "Dev pas rendu opérateur", null);
    }
}
