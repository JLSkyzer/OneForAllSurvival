package dev.oneforallsurvival.dev;

import dev.oneforallsurvival.bench.client.BenchClientState;
import dev.oneforallsurvival.bench.client.BenchScreen;
import dev.oneforallsurvival.bench.client.BenchStockScreen;
import dev.oneforallsurvival.farm.granary.GranaryMenu;
import dev.oneforallsurvival.farm.granary.client.GranaryClientData;
import dev.oneforallsurvival.farm.granary.client.GranaryScreen;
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
import net.minecraft.world.InteractionHand;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * L'étape du lot A de l'agriculteur sur le serveur dédié : Dev, sans droits et agriculteur, fabrique sa faucille à
 * l'établi (vrai clic droit, clic de l'écran), la sort du stock, récolte un champ mûr d'un vrai clic droit, dépose au
 * grenier qui le paie au prix de la ville, lit le registre et les achats à l'écran. À la relance du serveur, le grenier,
 * son registre, l'offre et ce que Dev doit rendre sont toujours là : reprendre puis reposer n'est pas payé.
 */
final class E2eAgri {

    private static final Logger LOG = LogManager.getLogger("oneforallsurvival-e2e");
    private static final String FICHIER = "e2e-agri.txt";
    private static final String FAUCILLE = "oneforallsurvival:sickle";
    private static final int Y = 210;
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

    private E2eAgri() {}

    static String legende() {
        return index < PAS.size() ? PAS.get(index).legende() : "agriculteur";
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

    private static BlockPos banc() {
        return new BlockPos(origine.getX() - 2, Y + 1, origine.getZ() + 2);
    }

    private static BlockPos grenier() {
        return new BlockPos(origine.getX() + 2, Y + 1, origine.getZ() + 2);
    }

    private static BlockPos champ() {
        return new BlockPos(origine.getX(), Y + 1, origine.getZ() - 2);
    }

    /** L'état lu au serveur, au plus une fois par seconde. */
    private static Map<String, String> etat() {
        long maintenant = System.nanoTime();
        if (maintenant - derniereLecture > 1_000_000_000L) {
            derniereLecture = maintenant;
            lu = lire(rcon("e2eagri etat " + champ().getX() + " " + champ().getY() + " " + champ().getZ() + " "
                    + grenier().getX() + " " + grenier().getZ() + " " + nom()));
        }
        return lu;
    }

    /** Le coffre-fort de Dev avant le geste à mesurer : une vente y est payée d'abord, s'il en a un. */
    private static int coffreAvant;

    /** Ce que Dev a encaissé depuis {@link #coffreAvant} : pièces en poche et au coffre-fort. */
    private static int encaisse() {
        return entier("pieces") + entier("coffre") - coffreAvant;
    }

    private static int entier(String cle) {
        return Integer.parseInt(etat().getOrDefault(cle, "-9"));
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

    private static void viserBloc(String legende, Supplier<BlockPos> bloc) {
        pas(15, legende + " : viser", () -> {
            mc.setScreen(null);
            mainVide();
            viser(bloc.get().getCenter().add(0, 0.3, 0));
        }, () -> ecoule() > 1.0, () -> "", null);
    }

    private static void ouvrirGrenier(String legende) {
        viserBloc(legende, E2eAgri::grenier);
        pas(20, legende + " : clic droit", E2eAgri::clicDroit, () -> mc.screen instanceof GranaryScreen && ecoule() > 1.5,
                () -> "écran " + mc.screen, () -> legende + " : le grenier s'ouvre d'un vrai clic droit");
    }

    /** Maj+clic sur la première case (du grenier ou du sac) qui porte {@code id}. */
    private static void majClic(String legende, boolean grenierVersSac, String id) {
        pas(10, legende, () -> {
            GranaryScreen e = (GranaryScreen) mc.screen;
            for (var slot : e.getMenu().slots) {
                if ((slot.index < GranaryMenu.PAGE_SLOTS) == grenierVersSac && slot.hasItem()
                        && BuiltInRegistries.ITEM.getKey(slot.getItem().getItem()).toString().equals(id)) {
                    mc.gameMode.handleInventoryMouseClick(e.getMenu().containerId, slot.index, 0,
                            ClickType.QUICK_MOVE, mc.player);
                    return;
                }
            }
        }, () -> ecoule() > 2.0, () -> "", null);
    }

    private static void onglet(String legende, int i) {
        pas(15, legende, () -> {
            GranaryScreen e = (GranaryScreen) mc.screen;
            e.mouseClicked(e.getGuiLeft() + i * 50 + 24, e.getGuiTop() - 6, 0);
        }, () -> mc.screen instanceof GranaryScreen e && GranaryClientData.of(e.getMenu().pos()) != null
                && ecoule() > 1.5, () -> "aucune réponse du serveur à l'onglet", null);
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
        pas(30, "agriculteur : Dev sans droits sur sa dalle", () -> {
            // 24 blocs à côté : la cave (E2eCave) pose son tonneau et sa presse sur les mêmes cases (x-2 et x+2, z+2) et,
            // jouée après, remplaçait le banc et le grenier ; à la relance le clic droit ouvrait la cave (passe du 16/12).
            origine = mc.player.blockPosition().offset(24, 0, 0);
            role = lire(rcon("e2esoins parties " + nom())).getOrDefault("role", "citoyen");
            int x = origine.getX();
            int z = origine.getZ();
            rcon("gamemode spectator " + nom());
            rcon("tp " + nom() + " " + (x + 0.5) + " " + (Y + 1) + " " + (z + 0.5) + " 180 30");
            rcon("fill " + (x - 5) + " " + Y + " " + (z - 5) + " " + (x + 5) + " " + Y + " " + (z + 5)
                    + " minecraft:smooth_stone");
            rcon("fill " + (x - 5) + " " + (Y + 1) + " " + (z - 5) + " " + (x + 5) + " " + (Y + 3) + " " + (z + 5)
                    + " minecraft:air");
            rcon("setblock " + (x - 2) + " " + (Y + 1) + " " + (z + 2) + " oneforallsurvival:farmer_bench");
            rcon("setblock " + (x + 2) + " " + (Y + 1) + " " + (z + 2) + " oneforallsurvival:granary");
            rcon("e2eagri champ " + x + " " + (Y + 1) + " " + (z - 2));
            rcon("effect clear " + nom());
            rcon("e2esoins soigner " + nom());
            rcon("e2epaillasse sac_garder " + nom());
            rcon("gamemode survival " + nom());
            rcon("role set " + nom() + " agriculteur");
            rcon("e2eagri tresor 1000");
            rcon("townhall granary price minecraft:wheat 2 200");
            rcon("deop " + nom());
        }, () -> ecoule() > 3.0 && !mc.player.hasPermissions(2) && mc.player.onGround()
                && Math.abs(mc.player.getY() - (Y + 1)) < 0.1,
                () -> "op " + mc.player.hasPermissions(2) + ", y " + mc.player.getY(),
                () -> "Dev sans droits, agriculteur, entre son établi, son grenier et un champ mûr");
        viserBloc("agriculteur : établi", E2eAgri::banc);
        pas(20, "agriculteur : établi, clic droit", E2eAgri::clicDroit,
                () -> mc.screen instanceof BenchScreen && !BenchClientState.catalog().isEmpty() && ecoule() > 1.5,
                () -> "écran " + mc.screen + ", catalogue " + BenchClientState.catalog().size(),
                () -> "l'établi d'agriculteur s'ouvre (" + BenchClientState.catalog().size() + " recettes)");
        pas(15, "agriculteur : provisions de la faucille", () -> LOG.info("[e2e] {}",
                rcon("e2epaillasse provisions " + nom() + " 1 " + FAUCILLE)), () -> ecoule() > 1.5, () -> "", null);
        pas(10, "agriculteur : choisir la faucille", () -> {
            BenchScreen e = (BenchScreen) mc.screen;
            e.selectById(BenchClientState.catalog().stream()
                    .filter(r -> BuiltInRegistries.ITEM.getKey(r.result().getItem()).toString().equals(FAUCILLE))
                    .findFirst().orElseThrow().id());
            e.setQuantity(1);
        }, () -> ecoule() > 1.0, () -> "", null);
        pas(60, "agriculteur : fabriquer", () -> {
            int[] p = ((BenchScreen) mc.screen).hoverPoint("crafter");
            mc.screen.mouseClicked(p[0], p[1], 0);
        }, () -> BenchClientState.queue().isEmpty() && BenchClientState.stockItems() >= 1 && ecoule() > 2.0,
                () -> "file " + BenchClientState.queue().size() + ", stock " + BenchClientState.stockItems(),
                () -> "la faucille est fabriquée et au stock");
        pas(15, "agriculteur : ouvrir le stock", () -> {
            int[] p = ((BenchScreen) mc.screen).hoverPoint("stock");
            mc.screen.mouseClicked(p[0], p[1], 0);
        }, () -> mc.screen instanceof BenchStockScreen && ecoule() > 1.5, () -> "écran " + mc.screen, null);
        pas(15, "agriculteur : prendre la faucille", () -> mc.gameMode.handleInventoryMouseClick(
                ((BenchStockScreen) mc.screen).getMenu().containerId, 0, 0, ClickType.QUICK_MOVE, mc.player),
                () -> entier("faucilles") == 1, () -> "état " + lu, () -> "la faucille est dans le sac");
        pas(15, "agriculteur : faucille en main, devant le champ", () -> {
            coffreAvant = entier("coffre");
            mc.player.closeContainer();
            tenir(FAUCILLE);
            viser(Vec3.atCenterOf(champ()).add(0, -0.3, 0));
        }, () -> ecoule() > 1.0 && tenir(FAUCILLE), () -> "pas de faucille dans la barre", null);
        pas(20, "agriculteur : vrai clic droit sur le champ", () -> {
            BlockPos vise = champ();
            mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND,
                    new BlockHitResult(Vec3.atCenterOf(vise), net.minecraft.core.Direction.UP, vise, false));
        }, () -> ecoule() > 1.5 && entier("jeune") >= 9 && entier("ble") + entier("ausol") >= 9,
                () -> "état " + etat(),
                () -> "faucille : les 9 plants récoltés et replantés, " + (entier("ble") + entier("ausol")) + " blés");
        pas(30, "agriculteur : ramasser le blé", () -> rcon("execute at " + nom() + " run tp @e[type=item,distance=..6] "
                + nom()), () -> entier("ble") >= 9, () -> "état " + lu, null);
        ouvrirGrenier("agriculteur : dépôt");
        majClic("agriculteur : maj+clic du blé vers le grenier", false, "minecraft:wheat");
        pas(15, "agriculteur : blé payé", () -> {
            MEMOIRE.setProperty("depot", etat().getOrDefault("grenier", "0"));
        }, () -> entier("grenier") >= 9 && entier("ble") == 0 && encaisse() == 2 * entier("grenier")
                && entier("tresor") == 1000 - 2 * entier("grenier"), () -> "état " + lu,
                () -> "le trésor paie le dépôt : " + lu.get("grenier") + " blés contre " + encaisse()
                        + " cuivres");
        onglet("agriculteur : onglet registre", 1);
        pas(10, "agriculteur : le registre nomme Dev", () -> {},
                () -> GranaryClientData.of(((GranaryScreen) mc.screen).getMenu().pos()).lines().stream()
                        .anyMatch(l -> l.name().equals(nom()) && !l.withdraw() && l.item().equals("minecraft:wheat")),
                () -> "lignes " + GranaryClientData.of(((GranaryScreen) mc.screen).getMenu().pos()).lines(),
                () -> "le registre à l'écran porte le dépôt de Dev");
        onglet("agriculteur : onglet achats", 3);
        pas(10, "agriculteur : l'offre à l'écran", () -> {},
                () -> GranaryClientData.of(((GranaryScreen) mc.screen).getMenu().pos()).offers().stream()
                        .anyMatch(o -> o.item().equals("minecraft:wheat") && o.price() == 2),
                () -> "offres " + GranaryClientData.of(((GranaryScreen) mc.screen).getMenu().pos()).offers(),
                () -> "l'achat de la ville se lit à l'onglet");
        onglet("agriculteur : retour au stock", 0);
        majClic("agriculteur : maj+clic du grenier vers le sac", true, "minecraft:wheat");
        pas(30, "agriculteur : sortie", () -> {
            mc.player.closeContainer();
            MEMOIRE.setProperty("grenier", etat().getOrDefault("grenier", "-1"));
            MEMOIRE.setProperty("lignes", lu.getOrDefault("lignes", "-1"));
            MEMOIRE.setProperty("voulu", lu.getOrDefault("voulu", "-1"));
            MEMOIRE.setProperty("dette", lu.getOrDefault("dette", "-1"));
            MEMOIRE.setProperty("role", role);
            MEMOIRE.setProperty("x", String.valueOf(origine.getX()));
            MEMOIRE.setProperty("y", String.valueOf(origine.getY()));
            MEMOIRE.setProperty("z", String.valueOf(origine.getZ()));
            try (var w = Files.newBufferedWriter(fichier(), StandardCharsets.UTF_8)) {
                MEMOIRE.store(w, "etape de l'agriculteur");
            } catch (IOException e) {
                LOG.error("[e2e] {} non ecrit", FICHIER, e);
            }
            rangerSac(false);
            rcon("e2eagri rendre");
            // Après « e2eagri rendre » (le trésor rendu à son état d'avant l'étape), la vente a bougé l'argent (coffre-fort de Dev, trésor, registre, /eco stats) après les notes d'avant l'arrêt des
            // étapes d'avant : leurs références de relance sont réécrites comme le fait l'étape de la police.
            try {
                String stats = rcon("eco stats").trim().replace('\n', '|');
                String ledger = rcon("eco ledger").split("\n")[0].trim();
                long coffre = E2eTresor.renoterAvantArret(mc);
                E2eCommerce.noterStatsAvantArret(mc, stats);
                E2eMonnaie.noterCoffreAvantArret(mc, coffre, stats, ledger);
                E2eElectricite.renoterRegistre(mc);
            } catch (IllegalStateException e) {
                LOG.info("[e2e] references de relance des etapes d'avant absentes (etape seule) : {}", e.getMessage());
            }
        }, () -> ecoule() > 2.0 && mc.player.hasPermissions(2) && Integer.parseInt(MEMOIRE.getProperty("dette")) > 0,
                () -> "op " + mc.player.hasPermissions(2) + ", mémoire " + MEMOIRE,
                () -> "au disque pour la relance : grenier " + MEMOIRE.getProperty("grenier") + ", "
                        + MEMOIRE.getProperty("lignes") + " ligne(s), Dev doit " + MEMOIRE.getProperty("dette")
                        + " blés");
    }

    /** Dev rendu à son sac, à son rôle et opérateur. {@code tout} : la dalle retirée aussi (rien ne la relit plus). */
    private static void rangerSac(boolean tout) {
        rcon("op " + nom());
        rcon("clear " + nom());
        rcon("e2epaillasse sac_rendre " + nom());
        rcon("role set " + nom() + " " + role);
        int x = origine.getX();
        int z = origine.getZ();
        rcon("tp " + nom() + " " + (x + 0.5) + " " + origine.getY() + " " + (z + 0.5));
        if (tout) {
            rcon("e2eagri ranger");
            rcon("fill " + (x - 5) + " " + (Y + 1) + " " + (z - 5) + " " + (x + 5) + " " + (Y + 3) + " " + (z + 5)
                    + " minecraft:air");
            rcon("fill " + (x - 5) + " " + Y + " " + (z - 5) + " " + (x + 5) + " " + Y + " " + (z + 5)
                    + " minecraft:air");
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
        pas(60, "agriculteur : après la relance du serveur", () -> {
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
            rcon("e2eagri tresor 1000");
            rcon("deop " + nom());
        }, () -> ecoule() > 3.0 && !mc.player.hasPermissions(2) && mc.player.onGround()
                && String.valueOf(entier("grenier")).equals(MEMOIRE.getProperty("grenier"))
                && String.valueOf(entier("lignes")).equals(MEMOIRE.getProperty("lignes"))
                && String.valueOf(entier("voulu")).equals(MEMOIRE.getProperty("voulu"))
                && String.valueOf(entier("dette")).equals(MEMOIRE.getProperty("dette")),
                () -> "lu " + lu + ", attendu " + MEMOIRE,
                () -> "après la relance : grenier " + lu.get("grenier") + ", " + lu.get("lignes")
                        + " ligne(s), offre " + lu.get("voulu") + " voulus, Dev doit " + lu.get("dette") + " blés");
        pas(15, "agriculteur : le blé repris revient dans le sac", () -> {
            int dette = Integer.parseInt(MEMOIRE.getProperty("dette"));
            rcon("op " + nom());
            rcon("give " + nom() + " minecraft:wheat " + dette);
            rcon("deop " + nom());
            coffreAvant = entier("coffre");
        }, () -> ecoule() > 2.0 && entier("ble") > 0, () -> "état " + lu, null);
        ouvrirGrenier("agriculteur : après la relance");
        majClic("agriculteur : reposer ce qui avait été pris", false, "minecraft:wheat");
        pas(20, "agriculteur : rien de payé", () -> {}, () -> entier("dette") == 0 && encaisse() == 0,
                () -> "état " + lu, () -> "reposer ce qu'on avait pris n'est pas payé, même après une relance");
        pas(20, "agriculteur : rangement", () -> {
            mc.player.closeContainer();
            rangerSac(true);
        }, () -> ecoule() > 2.0 && mc.player.hasPermissions(2), () -> "Dev pas rendu opérateur", null);
    }
}
