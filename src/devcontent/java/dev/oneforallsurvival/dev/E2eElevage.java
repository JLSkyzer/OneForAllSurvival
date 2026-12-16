package dev.oneforallsurvival.dev;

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
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.phys.Vec3;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * L'étape « éleveur » du lot B de l'agriculteur sur le serveur dédié : un enclos laissé sans nourriture (le temps vécu est
 * porté d'un coup à des jours), tous les animaux sont vivants et affamés, l'agriculteur lit l'état exact d'un vrai clic
 * droit accroupi, remplit la mangeoire (vrai clic droit, vrai Maj+clic) et l'abreuvoir au seau : les animaux repartent,
 * rassasiés avec eau et espace. Il fume de la viande au fumoir à bois (le temps de fumage est joué par la console), puis
 * une vache en zone déchargée garde sa faim pendant 30 s de déchargement. À la relance, tout est relu.
 */
final class E2eElevage {

    private static final Logger LOG = LogManager.getLogger("oneforallsurvival-e2e");
    private static final String FICHIER = "e2e-elevage.txt";
    private static final int Y = 210;
    /** La vache lointaine : loin de tout joueur et de la dalle, dans un morceau qui ne sera plus chargé. */
    private static final int LOIN_DX = 1600;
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
    private static long loinAvant = -1;

    private E2eElevage() {}

    static String legende() {
        return index < PAS.size() ? PAS.get(index).legende() : "éleveur";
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

    private static BlockPos mangeoire() {
        return new BlockPos(origine.getX() - 2, Y + 1, origine.getZ() + 2);
    }

    private static BlockPos abreuvoir() {
        return new BlockPos(origine.getX() + 2, Y + 1, origine.getZ() + 2);
    }

    private static BlockPos fumoir() {
        return new BlockPos(origine.getX(), Y + 1, origine.getZ() + 3);
    }

    private static String ancre() {
        return origine.getX() + " " + (Y + 1) + " " + origine.getZ();
    }

    /** L'état lu au serveur, au plus une fois par seconde. */
    private static Map<String, String> etat() {
        long maintenant = System.nanoTime();
        if (maintenant - derniereLecture > 1_000_000_000L) {
            derniereLecture = maintenant;
            lu = lire(rcon("e2eelev etat " + ancre() + " " + nom()));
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

    private static boolean mainVide() {
        for (int i = 0; i < 9; i++) {
            if (mc.player.getInventory().getItem(i).isEmpty()) {
                mc.player.getInventory().selected = i;
                return true;
            }
        }
        return false;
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

    private static void viserBloc(String legende, Supplier<BlockPos> bloc, boolean mainVide, String tenu) {
        pas(15, legende + " : viser", () -> {
            mc.setScreen(null);
            if (mainVide) {
                mainVide();
            } else {
                tenir(tenu);
            }
            // L'abreuvoir est bas : viser un peu plus haut que son bord passerait par-dessus.
            viser(bloc.get().getCenter().add(0, mainVide ? 0.2 : -0.1, 0));
        }, () -> ecoule() > 1.0, () -> "", null);
    }

    /** Maj+clic sur la première case du menu, côté {@code cases}, qui porte {@code id} (du sac vers le bloc, ou l'inverse). */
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

    /** Le dernier texte de la barre d'action, lu par sa clé de langue. */
    private static String barreAction() {
        try {
            java.lang.reflect.Field f = net.minecraft.client.gui.Gui.class.getDeclaredField("overlayMessageString");
            f.setAccessible(true);
            Object message = f.get(mc.gui);
            if (message instanceof Component c && c.getContents() instanceof TranslatableContents t) {
                return t.getKey();
            }
            return message == null ? "" : message.toString();
        } catch (ReflectiveOperationException e) {
            return "illisible : " + e;
        }
    }

    private static void provisions(String legende, int n, String id) {
        // On vide d'abord l'objet : des graines ou du blé gardés des étapes précédentes (passe complète du 16/12 : 4 graines
        // au lieu de 2) fausseraient les comptes exacts de la mangeoire, qui prend toute la pile au Maj+clic.
        pas(15, legende, () -> {
            rcon("clear " + nom() + " " + id);
            LOG.info("[e2e] {}", rcon("give " + nom() + " " + id + " " + n));
        },
                () -> ecoule() > 1.5, () -> "", null);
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
        pas(30, "éleveur : Dev sans droits sur sa dalle", () -> {
            // Décalé de l'agriculteur, qui laisse le joueur sur sa dalle : même origine, donc mêmes cases (passe du 16/12).
            origine = mc.player.blockPosition().offset(24, 0, 0);
            role = lire(rcon("e2esoins parties " + nom())).getOrDefault("role", "citoyen");
            int x = origine.getX();
            int z = origine.getZ();
            rcon("gamemode spectator " + nom());
            rcon("tp " + nom() + " " + (x + 0.5) + " " + (Y + 1) + " " + (z + 0.5) + " 180 30");
            rcon("fill " + (x - 6) + " " + Y + " " + (z - 6) + " " + (x + 6) + " " + Y + " " + (z + 6) + " minecraft:smooth_stone");
            rcon("fill " + (x - 6) + " " + (Y + 1) + " " + (z - 6) + " " + (x + 6) + " " + (Y + 4) + " " + (z + 6) + " minecraft:air");
            rcon("setblock " + (x - 2) + " " + (Y + 1) + " " + (z + 2) + " oneforallsurvival:feeder");
            rcon("setblock " + (x + 2) + " " + (Y + 1) + " " + (z + 2) + " oneforallsurvival:trough");
            rcon("setblock " + x + " " + (Y + 1) + " " + (z + 3) + " oneforallsurvival:wood_smoker");
            String nue = "{NoAI:1b,PersistenceRequired:1b,Tags:[\"e2eelev\"]}";
            for (int i = -1; i <= 1; i++) {
                rcon("summon minecraft:cow " + (x + i + 0.5) + " " + (Y + 1) + " " + (z - 3.5) + " " + nue);
            }
            rcon("summon minecraft:chicken " + (x + 3.5) + " " + (Y + 1) + " " + (z - 3.5) + " " + nue);
            rcon("effect clear " + nom());
            rcon("e2esoins soigner " + nom());
            rcon("e2epaillasse sac_garder " + nom());
            rcon("gamemode survival " + nom());
            rcon("role set " + nom() + " agriculteur");
            rcon("deop " + nom());
        }, () -> ecoule() > 3.0 && !mc.player.hasPermissions(2) && mc.player.onGround()
                && Math.abs(mc.player.getY() - (Y + 1)) < 0.1 && entier("vivants") == 4,
                () -> "op " + mc.player.hasPermissions(2) + ", état " + lu,
                () -> "Dev sans droits, agriculteur, entre sa mangeoire, son abreuvoir, son fumoir et quatre animaux (" + lu + ")");
        pas(20, "éleveur : l'enclos sans nourriture pendant des jours", () -> rcon("e2eelev faim " + (24_000L * 1000L)),
                () -> ecoule() > 2.0 && entier("hungry") == 4 && entier("vivants") == 4,
                () -> "état " + lu,
                () -> "des jours sans repas : les 4 animaux sont vivants et affamés, aucun n'a disparu");
        pas(10, "éleveur : s'accroupir, main vide, face à une vache", () -> {
            mc.setScreen(null);
            mainVide();
            Cow vache = mc.level.getEntitiesOfClass(Cow.class, mc.player.getBoundingBox().inflate(8)).get(0);
            viser(vache.getBoundingBox().getCenter());
            mc.options.keyShift.setDown(true);
        }, () -> ecoule() > 1.0 && mc.player.isShiftKeyDown(), () -> "accroupi : " + mc.player.isShiftKeyDown(), null);
        pas(15, "éleveur : lire l'état exact d'un animal", () -> {
            Cow vache = mc.level.getEntitiesOfClass(Cow.class, mc.player.getBoundingBox().inflate(8)).get(0);
            mc.gameMode.interact(mc.player, vache, InteractionHand.MAIN_HAND);
        }, () -> ecoule() > 1.5 && barreAction().equals("message.oneforallsurvival.livestock.report"),
                () -> "barre d'action : " + barreAction(),
                () -> "l'agriculteur lit l'état exact à l'écran (vrai clic droit accroupi)");
        pas(5, "éleveur : se relever", () -> mc.options.keyShift.setDown(false), () -> ecoule() > 0.5, () -> "", null);
        provisions("éleveur : du blé pour la mangeoire", 4, "minecraft:wheat");
        provisions("éleveur : des graines pour la mangeoire", 2, "minecraft:wheat_seeds");
        provisions("éleveur : un seau d'eau", 1, "minecraft:water_bucket");
        viserBloc("éleveur : mangeoire", E2eElevage::mangeoire, true, null);
        pas(20, "éleveur : mangeoire, clic droit", E2eElevage::clicDroit,
                () -> mc.screen instanceof ContainerScreen && ecoule() > 1.5, () -> "écran " + mc.screen,
                () -> "la mangeoire s'ouvre d'un vrai clic droit");
        majClic("éleveur : maj+clic du blé", true, "minecraft:wheat");
        majClic("éleveur : maj+clic des graines", true, "minecraft:wheat_seeds");
        pas(30, "éleveur : mangeoire garnie, puis fermée", () -> mc.player.closeContainer(),
                () -> ecoule() > 1.0 && entier("ble") + entier("graines") >= 1,
                () -> "état " + lu, () -> "blé et graines dans la mangeoire (" + lu.get("ble") + " blé, " + lu.get("graines") + " graines)");
        pas(40, "éleveur : les animaux affamés mangent seuls", () -> {},
                () -> entier("hungry") == 0 && entier("vivants") == 4 && entier("ble") == 1 && entier("graines") == 1,
                () -> "état " + lu,
                () -> "la mangeoire a nourri les 4 animaux : plus un affamé, blé " + lu.get("ble") + " et graines " + lu.get("graines")
                        + " restants (un repas par animal)");
        viserBloc("éleveur : abreuvoir", E2eElevage::abreuvoir, false, "minecraft:water_bucket");
        pas(20, "éleveur : abreuvoir, seau d'eau", E2eElevage::clicDroit,
                () -> ecoule() > 1.5 && entier("eau") >= 1000, () -> "état " + lu,
                () -> "l'abreuvoir au seau : " + lu.get("eau") + " mB, niveau " + lu.get("niveau"));
        pas(40, "éleveur : avec eau et espace, ils se rassasient", () -> {
            // Les animaux relisent l'eau toutes les 10 secondes ; on les remet à « tout juste mangé » pour le montrer.
            rcon("e2eelev faim 0");
        }, () -> ecoule() > 2.0 && entier("sated") == 4 && entier("vivants") == 4, () -> "état " + lu,
                () -> "eau et espace réunis : les 4 animaux sont rassasiés");
        provisions("éleveur : de la viande crue à fumer", 2, "minecraft:beef");
        provisions("éleveur : du bois", 2, "minecraft:oak_log");
        provisions("éleveur : du sel", 2, "oneforallsurvival:salt");
        viserBloc("éleveur : fumoir", E2eElevage::fumoir, true, null);
        pas(20, "éleveur : fumoir à bois, clic droit", E2eElevage::clicDroit,
                () -> mc.screen instanceof dev.oneforallsurvival.food.client.SmokerScreen && ecoule() > 1.5,
                () -> "écran " + mc.screen, () -> "le fumoir à bois s'ouvre d'un vrai clic droit");
        majClic("éleveur : maj+clic du bœuf", true, "minecraft:beef");
        majClic("éleveur : maj+clic du bois", true, "minecraft:oak_log");
        majClic("éleveur : maj+clic du sel", true, "oneforallsurvival:salt");
        pas(20, "éleveur : le fumoir travaille sans courant", () -> {
            mc.player.closeContainer();
            rcon("e2eelev accelerer " + fumoir().getX() + " " + fumoir().getY() + " " + fumoir().getZ() + " 6100");
        }, () -> ecoule() > 2.0, () -> "", null);
        pas(20, "éleveur : rouvrir le fumoir", () -> {
            viser(fumoir().getCenter().add(0, 0.2, 0));
            clicDroit();
        }, () -> mc.screen instanceof dev.oneforallsurvival.food.client.SmokerScreen && ecoule() > 1.5,
                () -> "écran " + mc.screen, null);
        pas(10, "éleveur : prendre la ration", () -> {
            var menu = mc.player.containerMenu;
            for (int i = 4; i < 8; i++) {
                if (menu.slots.get(i).hasItem()) {
                    mc.gameMode.handleInventoryMouseClick(menu.containerId, i, 0, ClickType.QUICK_MOVE, mc.player);
                }
            }
        }, () -> ecoule() > 1.5 && entier("fumees") >= 1, () -> "état " + lu,
                () -> "la viande fumée salée est dans le sac (" + lu.get("fumees") + ")");
        pas(20, "éleveur : la vache lointaine, chargée", () -> {
            rcon("e2eelev loin " + (origine.getX() + LOIN_DX) + " " + origine.getZ() + " poser");
        }, () -> lire(rcon("e2eelev loin " + (origine.getX() + LOIN_DX) + " " + origine.getZ() + " poser"))
                .getOrDefault("vaches", "0").equals("1"), () -> "zone lointaine non chargée", null);
        pas(10, "éleveur : noter la faim de la vache lointaine", () -> {
            Map<String, String> r = lire(rcon("e2eelev loin " + (origine.getX() + LOIN_DX) + " " + origine.getZ() + " etat"));
            loinAvant = Long.parseLong(r.getOrDefault("since", "-1"));
        }, () -> loinAvant >= 80_000L, () -> "faim notée " + loinAvant, null);
        pas(30, "éleveur : la zone lointaine n'est plus chargée", () -> rcon("e2eelev loin "
                + (origine.getX() + LOIN_DX) + " " + origine.getZ() + " decharger"),
                () -> ecoule() > 1.0 && lire(rcon("e2eelev loin " + (origine.getX() + LOIN_DX) + " " + origine.getZ() + " etat"))
                        .getOrDefault("chargee", "1").equals("0"),
                () -> "zone encore chargée", () -> "la zone lointaine est déchargée");
        pas(60, "éleveur : 30 secondes de zone déchargée", () -> {}, () -> ecoule() > 30.0, () -> "", null);
        pas(30, "éleveur : la zone est rechargée, la faim n'a pas bougé", () -> rcon("e2eelev loin "
                + (origine.getX() + LOIN_DX) + " " + origine.getZ() + " recharger"),
                () -> {
                    Map<String, String> r = lire(rcon("e2eelev loin " + (origine.getX() + LOIN_DX) + " " + origine.getZ() + " etat"));
                    long apres = Long.parseLong(r.getOrDefault("since", "-1"));
                    return r.getOrDefault("vaches", "0").equals("1") && apres >= loinAvant && apres <= loinAvant + 100;
                },
                () -> "faim avant " + loinAvant + ", relue " + rcon("e2eelev loin " + (origine.getX() + LOIN_DX) + " " + origine.getZ() + " etat"),
                () -> "30 s en zone déchargée (600 ticks) : sa faim s'est figée, " + loinAvant + " avant et à peu près autant après");
        pas(30, "éleveur : sortie", () -> {
            mc.player.closeContainer();
            Map<String, String> e = etat();
            MEMOIRE.setProperty("ble", e.getOrDefault("ble", "-1"));
            MEMOIRE.setProperty("graines", e.getOrDefault("graines", "-1"));
            MEMOIRE.setProperty("eau", e.getOrDefault("eau", "-1"));
            MEMOIRE.setProperty("max", e.getOrDefault("max", "-1"));
            MEMOIRE.setProperty("role", role);
            MEMOIRE.setProperty("x", String.valueOf(origine.getX()));
            MEMOIRE.setProperty("y", String.valueOf(origine.getY()));
            MEMOIRE.setProperty("z", String.valueOf(origine.getZ()));
            try (var w = Files.newBufferedWriter(fichier(), StandardCharsets.UTF_8)) {
                MEMOIRE.store(w, "etape de l'eleveur");
            } catch (IOException ex) {
                LOG.error("[e2e] {} non ecrit", FICHIER, ex);
            }
            rangerSac(false);
        }, () -> ecoule() > 2.0 && mc.player.hasPermissions(2) && !MEMOIRE.getProperty("ble", "-1").equals("-1"),
                () -> "op " + mc.player.hasPermissions(2) + ", mémoire " + MEMOIRE,
                () -> "au disque pour la relance : mangeoire " + MEMOIRE.getProperty("ble") + " blé, " + MEMOIRE.getProperty("graines")
                        + " graines, abreuvoir " + MEMOIRE.getProperty("eau") + " mB, faim la plus grande " + MEMOIRE.getProperty("max"));
    }

    /** Dev rendu à son sac, à son rôle et opérateur. {@code tout} : la dalle et les animaux retirés aussi. */
    private static void rangerSac(boolean tout) {
        rcon("op " + nom());
        rcon("clear " + nom());
        rcon("e2epaillasse sac_rendre " + nom());
        rcon("role set " + nom() + " " + role);
        int x = origine.getX();
        int z = origine.getZ();
        rcon("tp " + nom() + " " + (x + 0.5) + " " + origine.getY() + " " + (z + 0.5));
        if (tout) {
            rcon("e2eelev ranger " + (x + LOIN_DX) + " " + z);
            rcon("fill " + (x - 6) + " " + (Y + 1) + " " + (z - 6) + " " + (x + 6) + " " + (Y + 4) + " " + (z + 6) + " minecraft:air");
            rcon("fill " + (x - 6) + " " + Y + " " + (z - 6) + " " + (x + 6) + " " + Y + " " + (z + 6) + " minecraft:air");
        }
    }

    /**
     * Juste avant l'arrêt, étape finie ou non : relit l'état et le garde pour la relance.
     */
    static void noterAvantArret(Minecraft minecraft) {
        if (origine == null || minecraft.player == null) {
            return;
        }
        mc = minecraft;
        // Les étapes qui suivent durent une demi-heure, pendant laquelle les vaches boivent, mangent et s'éloignent : ce que la
        // relance doit retrouver est l'état d'AVANT L'ARRÊT, relu ici, pas celui de la fin de l'étape (passe du 16/12).
        if (MEMOIRE.getProperty("ble") != null) {
            Map<String, String> e = lire(rcon("e2eelev etat " + ancre() + " " + nom()));
            for (String cle : new String[] {"ble", "graines", "eau", "max", "vivants"}) {
                MEMOIRE.setProperty(cle, e.getOrDefault(cle, "-1"));
            }
            try (var w = Files.newBufferedWriter(fichier(), StandardCharsets.UTF_8)) {
                MEMOIRE.store(w, "etape de l'eleveur, relue avant l'arret");
            } catch (IOException ex) {
                throw new IllegalStateException(ex);
            }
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
        pas(60, "éleveur : après la relance du serveur", () -> {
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
            rcon("tp " + nom() + " " + (x + 0.5) + " " + (Y + 1) + " " + (z + 0.5) + " 0 30");
            rcon("gamemode survival " + nom());
            rcon("role set " + nom() + " agriculteur");
            rcon("deop " + nom());
        }, () -> ecoule() > 4.0 && !mc.player.hasPermissions(2) && mc.player.onGround()
                && String.valueOf(entier("vivants")).equals(MEMOIRE.getProperty("vivants", "4"))
                && String.valueOf(entier("ble")).equals(MEMOIRE.getProperty("ble"))
                && String.valueOf(entier("graines")).equals(MEMOIRE.getProperty("graines"))
                && String.valueOf(entier("eau")).equals(MEMOIRE.getProperty("eau"))
                && entier("max") <= Long.parseLong(MEMOIRE.getProperty("max")) + 6000,
                () -> "lu " + lu + ", attendu " + MEMOIRE,
                () -> "après la relance : 4 animaux vivants, mangeoire " + lu.get("ble") + " blé et " + lu.get("graines")
                        + " graines, abreuvoir " + lu.get("eau") + " mB, faim la plus grande " + lu.get("max")
                        + " (avant l'arrêt : " + MEMOIRE.getProperty("max") + " ; l'arrêt du serveur ne compte pas)");
        pas(20, "éleveur : rangement", () -> {
            mc.player.closeContainer();
            rangerSac(true);
        }, () -> ecoule() > 2.0 && mc.player.hasPermissions(2), () -> "Dev pas rendu opérateur", null);
    }
}
