package dev.oneforallsurvival.dev;

import dev.oneforallsurvival.farm.cellar.CellarBlockEntity;
import dev.oneforallsurvival.farm.cellar.CellarMenu;
import dev.oneforallsurvival.farm.cellar.client.CellarScreen;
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
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.phys.Vec3;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * L'étape « cave » du lot C de l'agriculteur sur le serveur dédié, avec de vrais clics : un citoyen charge le tonneau et
 * se voit refuser le lancement dans l'écran ; l'agriculteur le lance, l'ouvre pendant qu'il travaille sans rien casser,
 * reprend 4 vins (le temps du monde avancé par la console), fait du caillé, le presse en meule, la pose, la fait vieillir
 * et la découpe au couteau (trois portions). Un second vin reste en cours au tonneau, la meule entamée sur sa dalle : à la
 * relance du serveur, tout est relu, la dernière portion se coupe et le vin se termine.
 */
final class E2eCave {

    private static final Logger LOG = LogManager.getLogger("oneforallsurvival-e2e");
    private static final String FICHIER = "e2e-cave.txt";
    private static final int Y = 210;
    private static final int REFUS = CellarBlockEntity.NOTICE_FARMER_ONLY;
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

    private E2eCave() {}

    static String legende() {
        return index < PAS.size() ? PAS.get(index).legende() : "cave";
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

    private static BlockPos tonneau() {
        return new BlockPos(origine.getX() - 2, Y + 1, origine.getZ() + 2);
    }

    private static BlockPos meule() {
        return tonneau().east(2);
    }

    private static BlockPos presse() {
        return tonneau().east(4);
    }

    private static String ancre() {
        BlockPos t = tonneau();
        return t.getX() + " " + t.getY() + " " + t.getZ();
    }

    /** L'état lu au serveur, au plus une fois par seconde (et à nouveau après chaque pas). */
    private static Map<String, String> etat() {
        long maintenant = System.nanoTime();
        if (maintenant - derniereLecture > 700_000_000L) {
            derniereLecture = maintenant;
            lu = lire(rcon("e2ecave etat " + ancre() + " " + nom()));
        }
        return lu;
    }

    private static long entier(String cle) {
        return Long.parseLong(etat().getOrDefault(cle, "-9"));
    }

    private static void viser(Vec3 cible) {
        Vec3 d = cible.subtract(mc.player.getEyePosition());
        float lacet = (float) (Math.toDegrees(Math.atan2(d.z, d.x)) - 90.0);
        mc.player.setYRot(lacet);
        mc.player.setYHeadRot(lacet);
        mc.player.setXRot((float) -Math.toDegrees(Math.atan2(d.y, Math.sqrt(d.x * d.x + d.z * d.z))));
    }

    private static boolean tenir(String id) {
        for (int i = 0; i < 9; i++) {
            if (BuiltInRegistries.ITEM.getKey(mc.player.getInventory().getItem(i).getItem()).toString().equals(id)) {
                mc.player.getInventory().selected = i;
                return true;
            }
        }
        return false;
    }

    private static boolean mainVide() {
        for (int i = 0; i < 9; i++) {
            if (mc.player.getInventory().getItem(i).isEmpty()) {
                mc.player.getInventory().selected = i;
                return true;
            }
        }
        return false;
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

    private static void viserBloc(String legende, Supplier<BlockPos> bloc, double haut, String tenu) {
        pas(15, legende + " : viser", () -> {
            mc.setScreen(null);
            if (tenu == null) {
                mainVide();
            } else if (!tenir(tenu)) {
                throw new IllegalStateException(tenu + " absent des 9 premières cases");
            }
            viser(bloc.get().getCenter().add(0, haut, 0));
        }, () -> ecoule() > 1.0, () -> "", null);
    }

    private static void ouvrir(String legende, Supplier<BlockPos> bloc) {
        viserBloc(legende, bloc, 0.2, null);
        pas(20, legende + " : clic droit", E2eCave::clicDroit,
                () -> mc.screen instanceof CellarScreen && ecoule() > 1.5, () -> "écran " + mc.screen,
                () -> legende + " : l'écran s'ouvre d'un vrai clic droit");
    }

    /** Maj+clic sur la case qui porte {@code id}, côté sac ({@code depuisLeSac}) ou côté bloc. */
    private static void majClic(String legende, boolean depuisLeSac, String id) {
        pas(10, legende, () -> {
            var menu = mc.player.containerMenu;
            int blocs = menu.slots.size() - 36;
            for (var slot : menu.slots) {
                if ((slot.index >= blocs) == depuisLeSac && slot.hasItem()
                        && BuiltInRegistries.ITEM.getKey(slot.getItem().getItem()).toString().equals(id)) {
                    mc.gameMode.handleInventoryMouseClick(menu.containerId, slot.index, 0, ClickType.QUICK_MOVE, mc.player);
                    return;
                }
            }
        }, () -> ecoule() > 1.5, () -> "", null);
    }

    private static void bouton(String legende, int id) {
        pas(10, legende, () -> mc.gameMode.handleInventoryButtonClick(mc.player.containerMenu.containerId, id),
                () -> ecoule() > 0.5, () -> "", null);
    }

    private static void provisions(String legende, int n, String id) {
        pas(15, legende, () -> LOG.info("[e2e] {}", rcon("give " + nom() + " " + id + " " + n)),
                () -> ecoule() > 1.0, () -> "", null);
    }

    private static void avancerTemps(String legende, Supplier<BlockPos> bloc, int ticks) {
        pas(15, legende, () -> {
            mc.player.closeContainer();
            BlockPos p = bloc.get();
            rcon("e2ecave avancer " + p.getX() + " " + p.getY() + " " + p.getZ() + " " + ticks);
        }, () -> ecoule() > 1.0, () -> "", null);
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

    /** Charge le tonneau (baies et seau), l'écran déjà ouvert, puis le ferme si {@code fermer}. */
    private static void charger(String qui, String... objets) {
        for (String id : objets) {
            majClic(qui + " : maj+clic " + id, true, id);
        }
    }

    static void premierePhase() {
        commencer();
        MEMOIRE.clear();
        pas(30, "cave : Dev citoyen sans droits sur sa dalle", () -> {
            // Décalée de l'agriculteur et de l'élevage, dont elle suit les dalles (passe du 16/12).
            origine = mc.player.blockPosition().offset(24, 0, 0);
            role = lire(rcon("e2esoins parties " + nom())).getOrDefault("role", "citoyen");
            int x = origine.getX();
            int z = origine.getZ();
            rcon("gamemode spectator " + nom());
            rcon("tp " + nom() + " " + (x + 0.5) + " " + (Y + 1) + " " + (z + 0.5) + " 180 30");
            rcon("fill " + (x - 6) + " " + Y + " " + (z - 6) + " " + (x + 6) + " " + Y + " " + (z + 6) + " minecraft:smooth_stone");
            rcon("fill " + (x - 6) + " " + (Y + 1) + " " + (z - 6) + " " + (x + 6) + " " + (Y + 4) + " " + (z + 6) + " minecraft:air");
            rcon("setblock " + tonneau().getX() + " " + tonneau().getY() + " " + tonneau().getZ() + " oneforallsurvival:fermenting_barrel");
            rcon("setblock " + presse().getX() + " " + presse().getY() + " " + presse().getZ() + " oneforallsurvival:cheese_press");
            rcon("effect clear " + nom());
            rcon("e2esoins soigner " + nom());
            rcon("e2epaillasse sac_garder " + nom());
            rcon("gamemode survival " + nom());
            rcon("role set " + nom() + " citoyen");
            rcon("deop " + nom());
        }, () -> ecoule() > 3.0 && !mc.player.hasPermissions(2) && mc.player.onGround()
                && Math.abs(mc.player.getY() - (Y + 1)) < 0.1 && "ok".equals(etat().get("tonneau")) && "ok".equals(etat().get("presse")),
                () -> "op " + mc.player.hasPermissions(2) + ", état " + lu,
                () -> "Dev citoyen, sans droits, entre un tonneau et une presse (" + lu + ")");
        // Le refus au citoyen se montre sur les légumes en saumure (réservés) ; le vin, une boisson, se brasse par tous.
        provisions("cave : des carottes", 4, "minecraft:carrot");
        provisions("cave : du vinaigre", 1, "oneforallsurvival:vinegar");
        provisions("cave : du sel pour la saumure", 1, "oneforallsurvival:salt");
        provisions("cave : des baies sucrées", 8, "minecraft:sweet_berries");
        provisions("cave : un seau d'eau", 1, "minecraft:water_bucket");
        ouvrir("cave : tonneau (citoyen)", E2eCave::tonneau);
        charger("cave : citoyen", "minecraft:carrot", "oneforallsurvival:vinegar", "oneforallsurvival:salt");
        bouton("cave : le citoyen veut lancer", CellarMenu.BUTTON_START);
        pas(10, "cave : le refus se lit dans l'écran", () -> {},
                () -> mc.player.containerMenu instanceof CellarMenu m && m.notice() == REFUS && entier("tonneau_etat") == 0,
                () -> "notice " + (mc.player.containerMenu instanceof CellarMenu m ? m.notice() : -1) + ", état " + lu,
                () -> "un citoyen ne lance pas la saumure : le refus s'affiche dans l'écran et le tonneau reste au repos, sans que rien ne soit pris");
        majClic("cave : reprendre les carottes", false, "minecraft:carrot");
        majClic("cave : reprendre le vinaigre", false, "oneforallsurvival:vinegar");
        majClic("cave : reprendre le sel", false, "oneforallsurvival:salt");
        charger("cave : citoyen, le vin", "minecraft:sweet_berries", "minecraft:water_bucket");
        bouton("cave : le citoyen lance le vin", CellarMenu.BUTTON_START);
        pas(15, "cave : le vin travaille", () -> {}, () -> entier("tonneau_etat") == 1 && entier("tonneau_reste") > 47_000
                && entier("tonneau_entrees") == 0, () -> "état " + lu,
                () -> "fermentation lancée : 8 baies et un seau pris, reste " + lu.get("tonneau_reste") + " ticks sur 48 000");
        pas(10, "cave : fermer", () -> mc.player.closeContainer(), () -> ecoule() > 0.5, () -> "", null);
        ouvrir("cave : rouvrir le tonneau qui travaille", E2eCave::tonneau);
        pas(10, "cave : un clic ne casse rien", () -> {},
                () -> ecoule() > 1.0 && entier("tonneau_etat") == 1 && mc.player.containerMenu instanceof CellarMenu m
                        && m.state() == dev.oneforallsurvival.farm.cellar.CellarState.WORKING,
                () -> "état " + lu, () -> "rouvrir un tonneau qui travaille ne l'interrompt pas (toujours en cours)");
        avancerTemps("cave : 48 000 ticks de temps du monde", E2eCave::tonneau, 48_000);
        pas(15, "cave : Dev devient agriculteur", () -> rcon("role set " + nom() + " agriculteur"),
                () -> ecoule() > 1.0, () -> "", null);
        pas(15, "cave : le vin est prêt", () -> {}, () -> entier("tonneau_etat") == 2 && entier("tonneau_vin") == 1,
                () -> "état " + lu, () -> "après 48 000 ticks : la bouteille de vin est prête au tonneau, sans qu'on y ait touché");
        ouvrir("cave : rouvrir pour reprendre", E2eCave::tonneau);
        majClic("cave : reprendre le vin", false, "oneforallsurvival:berry_wine");
        majClic("cave : reprendre le seau", false, "minecraft:bucket");
        pas(15, "cave : le sac contient le vin", () -> {},
                () -> entier("sac_vin") == 1 && entier("tonneau_etat") == 0, () -> "état " + lu,
                () -> "la bouteille de vin dans le sac, tonneau au repos (" + lu.get("sac_vin") + ")");
        provisions("cave : un seau de lait", 1, "minecraft:milk_bucket");
        provisions("cave : du sel", 1, "oneforallsurvival:salt");
        pas(10, "cave : fermer", () -> mc.player.closeContainer(), () -> ecoule() > 0.5, () -> "", null);
        ouvrir("cave : tonneau pour le caillé", E2eCave::tonneau);
        charger("cave : caillé", "minecraft:milk_bucket", "oneforallsurvival:salt");
        bouton("cave : lancer le caillé", CellarMenu.BUTTON_START);
        pas(15, "cave : le caillé travaille", () -> {}, () -> entier("tonneau_etat") == 1, () -> "état " + lu, null);
        avancerTemps("cave : 6 000 ticks", E2eCave::tonneau, 6_000);
        ouvrir("cave : reprendre le caillé", E2eCave::tonneau);
        majClic("cave : reprendre le caillé", false, "oneforallsurvival:curd");
        majClic("cave : reprendre le seau", false, "minecraft:bucket");
        pas(15, "cave : le sac contient le caillé", () -> {}, () -> entier("sac_caille") == 4, () -> "état " + lu,
                () -> "4 caillés dans le sac");
        pas(10, "cave : fermer", () -> mc.player.closeContainer(), () -> ecoule() > 0.5, () -> "", null);
        ouvrir("cave : presse", E2eCave::presse);
        charger("cave : presse", "oneforallsurvival:curd");
        bouton("cave : mettre en affinage", CellarMenu.BUTTON_START);
        pas(15, "cave : la presse travaille", () -> {}, () -> entier("presse_etat") == 1, () -> "état " + lu,
                () -> "la presse travaille : reste " + lu.get("presse_reste") + " ticks");
        avancerTemps("cave : 6 000 ticks à la presse", E2eCave::presse, 6_000);
        ouvrir("cave : reprendre la meule", E2eCave::presse);
        majClic("cave : reprendre la meule", false, "oneforallsurvival:cheese_wheel");
        pas(15, "cave : le sac contient une meule", () -> {}, () -> entier("sac_meules") == 1, () -> "état " + lu,
                () -> "une meule de fromage jeune dans le sac");
        pas(10, "cave : fermer", () -> mc.player.closeContainer(), () -> ecoule() > 0.5, () -> "", null);
        // Poser la meule : clic droit sur le dessus de la dalle, à l'endroit prévu.
        viserBloc("cave : meule en main, viser la dalle", () -> meule().below(), 0.5, "oneforallsurvival:cheese_wheel");
        pas(15, "cave : poser la meule", E2eCave::clicDroit,
                () -> "ok".equals(etat().get("meule")) && entier("meule_stade") == 0 && entier("meule_coupe") == 0,
                () -> "état " + lu, () -> "la meule est posée, jeune et entière, d'un vrai clic droit");
        avancerTemps("cave : 30 000 ticks d'affinage", E2eCave::meule, 30_000);
        pas(15, "cave : la meule est affinée", () -> {},
                () -> entier("meule_stade") == 1 && entier("meule_age") >= 30_000 && entier("meule_age") < 31_000,
                () -> "état " + lu, () -> "la meule a vieilli seule : âge " + lu.get("meule_age") + ", affinée");
        provisions("cave : un couteau", 1, "farmersdelight:iron_knife");
        for (int i = 1; i <= 3; i++) {
            final int n = i;
            viserBloc("cave : couteau en main, viser la meule (" + n + ")", E2eCave::meule, 0.1, "farmersdelight:iron_knife");
            pas(15, "cave : couper la portion " + n, E2eCave::clicDroit,
                    () -> entier("meule_coupe") == n && entier("sac_affine") == n, () -> "état " + lu,
                    () -> "portion " + n + " coupée au couteau : " + lu.get("sac_affine") + " dans le sac, meule entamée");
        }
        provisions("cave : de quoi relancer un vin (baies)", 8, "minecraft:sweet_berries");
        provisions("cave : de quoi relancer un vin (seau)", 1, "minecraft:water_bucket");
        ouvrir("cave : tonneau pour le vin de la relance", E2eCave::tonneau);
        charger("cave : second vin", "minecraft:sweet_berries", "minecraft:water_bucket");
        bouton("cave : lancer le second vin", CellarMenu.BUTTON_START);
        pas(15, "cave : le second vin travaille", () -> {}, () -> entier("tonneau_etat") == 1, () -> "état " + lu, null);
        avancerTemps("cave : 30 000 ticks de vin", E2eCave::tonneau, 30_000);
        pas(30, "cave : sortie", () -> {
            mc.player.closeContainer();
            Map<String, String> e = etat();
            MEMOIRE.setProperty("reste", e.getOrDefault("tonneau_reste", "-1"));
            MEMOIRE.setProperty("age", e.getOrDefault("meule_age", "-1"));
            MEMOIRE.setProperty("coupe", e.getOrDefault("meule_coupe", "-1"));
            MEMOIRE.setProperty("role", role);
            MEMOIRE.setProperty("x", String.valueOf(origine.getX()));
            MEMOIRE.setProperty("y", String.valueOf(origine.getY()));
            MEMOIRE.setProperty("z", String.valueOf(origine.getZ()));
            try (var w = Files.newBufferedWriter(fichier(), StandardCharsets.UTF_8)) {
                MEMOIRE.store(w, "etape de la cave");
            } catch (IOException ex) {
                LOG.error("[e2e] {} non ecrit", FICHIER, ex);
            }
            rangerSac(false);
        }, () -> ecoule() > 2.0 && mc.player.hasPermissions(2) && !MEMOIRE.getProperty("reste", "-1").equals("-1"),
                () -> "op " + mc.player.hasPermissions(2) + ", mémoire " + MEMOIRE,
                () -> "au disque pour la relance : vin à finir dans " + MEMOIRE.getProperty("reste") + " ticks, meule d'âge "
                        + MEMOIRE.getProperty("age") + " entamée de " + MEMOIRE.getProperty("coupe") + " portions");
    }

    /** Dev rendu à son sac, à son rôle et opérateur. {@code tout} : la dalle et les blocs retirés aussi. */
    private static void rangerSac(boolean tout) {
        rcon("op " + nom());
        rcon("clear " + nom());
        rcon("e2epaillasse sac_rendre " + nom());
        rcon("role set " + nom() + " " + role);
        int x = origine.getX();
        int z = origine.getZ();
        rcon("tp " + nom() + " " + (x + 0.5) + " " + origine.getY() + " " + (z + 0.5));
        if (tout) {
            BlockPos t = tonneau();
            rcon("e2ecave ranger " + t.getX() + " " + t.getY() + " " + t.getZ());
            rcon("fill " + (x - 6) + " " + (Y + 1) + " " + (z - 6) + " " + (x + 6) + " " + (Y + 4) + " " + (z + 6) + " minecraft:air");
            rcon("fill " + (x - 6) + " " + Y + " " + (z - 6) + " " + (x + 6) + " " + Y + " " + (z + 6) + " minecraft:air");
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
        pas(60, "cave : après la relance du serveur", () -> {
            MEMOIRE.clear();
            try (var r = Files.newBufferedReader(fichier(), StandardCharsets.UTF_8)) {
                MEMOIRE.load(r);
            } catch (IOException e) {
                throw new IllegalStateException(FICHIER + " illisible : le premier passage n'a pas été joué", e);
            }
            origine = new BlockPos(Integer.parseInt(MEMOIRE.getProperty("x")),
                    Integer.parseInt(MEMOIRE.getProperty("y")), Integer.parseInt(MEMOIRE.getProperty("z")));
            role = MEMOIRE.getProperty("role");
            int x = origine.getX();
            int z = origine.getZ();
            rcon("e2epaillasse sac_garder " + nom());
            rcon("gamemode spectator " + nom());
            rcon("tp " + nom() + " " + (x + 0.5) + " " + (Y + 1) + " " + (z + 0.5) + " 180 30");
            rcon("gamemode survival " + nom());
            rcon("role set " + nom() + " agriculteur");
            rcon("deop " + nom());
        }, () -> {
            long reste = entier("tonneau_reste");
            long avant = Long.parseLong(MEMOIRE.getProperty("reste"));
            return ecoule() > 4.0 && !mc.player.hasPermissions(2) && mc.player.onGround() && entier("tonneau_etat") == 1
                    && reste <= avant && reste >= avant - 6000
                    && entier("meule_coupe") == Long.parseLong(MEMOIRE.getProperty("coupe"))
                    && entier("meule_age") >= Long.parseLong(MEMOIRE.getProperty("age"))
                    && entier("meule_age") <= Long.parseLong(MEMOIRE.getProperty("age")) + 6000;
        }, () -> "lu " + lu + ", attendu " + MEMOIRE,
                () -> "après la relance : le vin travaille encore (reste " + lu.get("tonneau_reste") + " ticks, avant l'arrêt "
                        + MEMOIRE.getProperty("reste") + ", l'arrêt du serveur ne compte pas), la meule est entamée de "
                        + lu.get("meule_coupe") + " portions, âge " + lu.get("meule_age") + " (avant : " + MEMOIRE.getProperty("age") + ")");
        viserBloc("cave : couteau, la dernière portion", E2eCave::meule, 0.1, null);
        provisions("cave : un couteau", 1, "farmersdelight:iron_knife");
        viserBloc("cave : couteau en main, viser la meule", E2eCave::meule, 0.1, "farmersdelight:iron_knife");
        pas(15, "cave : couper la dernière portion", E2eCave::clicDroit,
                () -> "absent".equals(etat().get("meule")) && entier("sac_affine") >= 1, () -> "état " + lu,
                () -> "la quatrième portion coupe la meule : plus de bloc, " + lu.get("sac_affine") + " portion(s) affinée(s) dans le sac");
        avancerTemps("cave : le vin se termine", E2eCave::tonneau, 20_000);
        pas(15, "cave : le second vin est prêt", () -> {}, () -> entier("tonneau_etat") == 2 && entier("tonneau_vin") == 1,
                () -> "état " + lu, () -> "le second vin est prêt après la relance : une bouteille");
        pas(20, "cave : rangement", () -> {
            mc.player.closeContainer();
            rangerSac(true);
        }, () -> ecoule() > 2.0 && mc.player.hasPermissions(2), () -> "Dev pas rendu opérateur", null);
    }
}
