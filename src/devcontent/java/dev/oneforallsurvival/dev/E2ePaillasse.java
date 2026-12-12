package dev.oneforallsurvival.dev;

import dev.oneforallsurvival.bench.client.BenchClientState;
import dev.oneforallsurvival.bench.client.BenchScreen;
import dev.oneforallsurvival.medical.record.client.RecordScreen;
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
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.registries.ForgeRegistries;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * L'étape du lot M3 (tâche 8) sur le serveur dédié avec le pack : Dev, un vrai joueur sans droits, commande à l'établi
 * d'ingénieur puis, médecin, à la paillasse une vraie recette de Medical Remedies (clic droit sur le bloc, clics de
 * l'écran), se déconnecte, et la file avance sans lui ; il écrit dans son dossier avec la planchette d'Hospitals. Sur le
 * vrai {@code RecipeManager}, aucune recette des mods du médecin ne reste à la table hors décor, le sol d'Hospitals s'y
 * assemble ; aucun objet du pack ne montre de groupe sanguin. À la relance du serveur : files, stocks et dossier
 * toujours là (l'atelier d'ingénieur relu, au besoin, d'une sauvegarde remise au format d'avant les métiers).
 */
final class E2ePaillasse {

    private static final Logger LOG = LogManager.getLogger("oneforallsurvival-e2e");
    private static final String FICHIER = "e2e-paillasse.txt";
    private static final String KIT = "marbledsfirstaid:first_aid_kit";
    private static final String NOTE = "Allergie notee a l'essai.";
    private static final int FOIS_KIT = 20;
    private static final int Y_DALLE = 200;
    private static final Pattern CLE_VALEUR = Pattern.compile("(\\w+)=([^\\s]+)");
    /** Un groupe écrit seul (« O+ », « AB− »…) ou les mots anglais et français qui le disent. */
    private static final Pattern GROUPE = Pattern.compile(
            "(?<![\\p{L}\\p{N}])(AB|A|B|O)([+\\-−])(?![\\p{L}\\p{N}])|(?i)\\b(positive|negative|positif|négatif)\\b");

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
    private static String role = "ingenieur";
    private static String recetteIngenieur = "";

    private E2ePaillasse() {}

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
            out.put(m.group(1), m.group(2));
        }
        return out;
    }

    /** La réponse d'une commande, au plus une fois par seconde quand un pas interroge à chaque tic. */
    private static Map<String, String> interroger(String commande) {
        long maintenant = System.nanoTime();
        if (maintenant - derniereLecture > 1_000_000_000L) {
            derniereLecture = maintenant;
            lu = lire(rcon(commande));
        }
        return lu;
    }

    private static int entier(Map<String, String> vu, String cle) {
        return Integer.parseInt(vu.getOrDefault(cle, "-1"));
    }

    private static Map<String, String> atelier(String resultat) {
        return lire(rcon("e2epaillasse atelier " + nom() + " " + resultat));
    }

    private static BlockPos banc(boolean medecin) {
        return new BlockPos(origine.getX() + (medecin ? 2 : -2), Y_DALLE + 1, origine.getZ());
    }

    private static void viser(Vec3 cible) {
        Vec3 d = cible.subtract(mc.player.getEyePosition());
        float lacet = (float) (Math.toDegrees(Math.atan2(d.z, d.x)) - 90.0);
        mc.player.setYRot(lacet);
        mc.player.setYHeadRot(lacet);
        mc.player.setXRot((float) -Math.toDegrees(Math.atan2(d.y, Math.sqrt(d.x * d.x + d.z * d.z))));
    }

    /** Une case vide de la barre : le clic sur un établi se fait main vide. */
    private static boolean mainVide() {
        for (int i = 0; i < 9; i++) {
            if (mc.player.getInventory().getItem(i).isEmpty()) {
                mc.player.getInventory().selected = i;
                return true;
            }
        }
        return false;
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

    private static void ouvrir(boolean medecin, String legende) {
        pas(15, legende + " : viser", () -> {
            mc.setScreen(null);
            mainVide();
            mc.options.keyShift.setDown(false);
            viser(banc(medecin).getCenter().add(0, 0.2, 0));
        }, () -> ecoule() > 1.0, () -> "", null);
        pas(20, legende + " : clic droit", E2ePaillasse::clicDroit,
                () -> mc.screen instanceof BenchScreen && !BenchClientState.catalog().isEmpty() && ecoule() > 1.5,
                () -> "écran " + mc.screen + ", catalogue " + BenchClientState.catalog().size(),
                () -> legende + " ouvert par un vrai clic droit (" + BenchClientState.catalog().size() + " recettes)");
    }

    /** La recette choisie à l'écran, la quantité réglée, le bouton « Fabriquer » cliqué. */
    private static void commander(String legende, Supplier<String> resultat, int fois) {
        pas(15, legende + " : provisions", () -> {
            String r = rcon("e2epaillasse provisions " + nom() + " " + fois + " " + resultat.get());
            LOG.info("[e2e] paillasse : {}", r);
            MEMOIRE.setProperty(resultat.get() + ".parFois", lire(r).getOrDefault("parFois", "1"));
            MEMOIRE.setProperty(resultat.get() + ".avant", String.valueOf(total(resultat.get())));
        }, () -> ecoule() > 1.5, () -> "", null);
        pas(10, legende + " : choisir", () -> {
            BenchScreen e = (BenchScreen) mc.screen;
            e.selectById(BenchClientState.catalog().stream()
                    .filter(r -> BuiltInRegistries.ITEM.getKey(r.result().getItem()).toString().equals(resultat.get()))
                    .findFirst().orElseThrow().id());
            e.setQuantity(fois);
        }, () -> ecoule() > 1.0, () -> "", null);
        pas(20, legende + " : fabriquer", () -> {
            int[] p = ((BenchScreen) mc.screen).hoverPoint("crafter");
            mc.screen.mouseClicked(p[0], p[1], 0);
        }, () -> {
            if (ecoule() < 1.0) {
                return false;
            }
            return total(resultat.get()) - Integer.parseInt(MEMOIRE.getProperty(resultat.get() + ".avant"))
                    == fois * Integer.parseInt(MEMOIRE.getProperty(resultat.get() + ".parFois"));
        }, () -> "atelier " + atelier(resultat.get()),
                () -> legende + " : " + fois + " fois " + resultat.get() + " en file par le bouton de l'écran");
    }

    /** File et stock de ce résultat, tous métiers confondus (le métier ne se mélange pas : un résultat, un établi). */
    private static int total(String resultat) {
        Map<String, String> vu = atelier(resultat);
        return entier(vu, "engineer_total") + entier(vu, "doctor_total");
    }

    private static Path fichier() {
        return mc.gameDirectory.toPath().resolve(FICHIER);
    }

    private static void ecrireFichier() {
        MEMOIRE.setProperty("role", role);
        MEMOIRE.setProperty("x", String.valueOf(origine.getX()));
        MEMOIRE.setProperty("y", String.valueOf(origine.getY()));
        MEMOIRE.setProperty("z", String.valueOf(origine.getZ()));
        MEMOIRE.setProperty("recetteIngenieur", recetteIngenieur);
        try (var w = Files.newBufferedWriter(fichier(), StandardCharsets.UTF_8)) {
            MEMOIRE.store(w, "etape de la paillasse");
        } catch (IOException e) {
            LOG.error("[e2e] {} non ecrit", FICHIER, e);
        }
    }

    private static void commencer() {
        PAS.clear();
        index = 0;
        actionFaite = false;
    }

    private static void verifierLeJeu() {
        pas(15, "paillasse : table du vrai RecipeManager", () -> lu = lire(rcon("e2epaillasse table")),
                () -> entier(lu, "medecin") == 0 && entier(lu, "decor") > 0
                        && "hospitals:vinyl_floor_white_type_1".equals(lu.get("assemble")),
                () -> String.valueOf(lu),
                () -> "aucune recette des mods du médecin à la table hors décor (" + lu.get("decor")
                        + " recettes de décor), le sol d'Hospitals s'y assemble");
        List<String> vus = new ArrayList<>();
        List<String> fautes = new ArrayList<>();
        pas(15, "paillasse : aucun groupe sanguin dans les noms et infobulles", () -> {
            for (Map.Entry<net.minecraft.resources.ResourceKey<Item>, Item> e : ForgeRegistries.ITEMS.getEntries()) {
                ResourceLocation id = e.getKey().location();
                if (!List.of("hospitals", "marbledsfirstaid", "firstaid", "oneforallsurvival").contains(id.getNamespace())) {
                    continue;
                }
                var pile = e.getValue().getDefaultInstance();
                List<String> lignes = new ArrayList<>();
                lignes.add(pile.getHoverName().getString());
                pile.getTooltipLines(mc.player, TooltipFlag.NORMAL).forEach(c -> lignes.add(c.getString()));
                if (id.getPath().contains("bloodbag")) {
                    vus.add(lignes.get(0));
                }
                String texte = String.join(" | ", lignes);
                if (GROUPE.matcher(texte).find()) {
                    fautes.add(id + " : " + texte);
                }
            }
        }, () -> fautes.isEmpty() && !vus.isEmpty(), () -> "groupes lisibles " + fautes + ", poches " + vus.size(),
                () -> vus.size() + " poches de sang du pack, noms lus « " + vus.stream().distinct().toList()
                        + " » : aucun groupe sur aucun objet");
    }

    static void premierePhase() {
        commencer();
        MEMOIRE.clear();
        pas(30, "paillasse : Dev desope sur sa dalle, deux etablis poses", () -> {
            origine = mc.player.blockPosition();
            Map<String, String> avant = lire(rcon("e2esoins parties " + nom()));
            role = avant.getOrDefault("role", "ingenieur");
            int x = origine.getX();
            int z = origine.getZ();
            rcon("gamemode spectator " + nom());
            rcon("tp " + nom() + " " + (x + 0.5) + " " + (Y_DALLE + 1) + " " + (z + 0.5) + " 0 10");
            rcon("fill " + (x - 4) + " " + Y_DALLE + " " + (z - 4) + " " + (x + 4) + " " + Y_DALLE + " " + (z + 4)
                    + " minecraft:smooth_stone");
            rcon("fill " + (x - 4) + " " + (Y_DALLE + 1) + " " + (z - 4) + " " + (x + 4) + " " + (Y_DALLE + 3) + " " + (z + 4)
                    + " minecraft:air");
            rcon("setblock " + (x + 2) + " " + (Y_DALLE + 1) + " " + z + " oneforallsurvival:doctor_bench");
            rcon("setblock " + (x - 2) + " " + (Y_DALLE + 1) + " " + z + " oneforallsurvival:engineer_bench");
            rcon("effect clear " + nom());
            rcon("e2esoins soigner " + nom());
            rcon("e2epaillasse sac_garder " + nom());
            rcon("tp " + nom() + " " + (x + 0.5) + " " + (Y_DALLE + 1) + " " + (z + 0.5) + " 0 10");
            rcon("gamemode survival " + nom());
            rcon("role set " + nom() + " ingenieur");
            rcon("deop " + nom());
        }, () -> ecoule() > 2.0 && !mc.player.hasPermissions(2) && mc.player.onGround()
                && Math.abs(mc.player.getY() - (Y_DALLE + 1)) < 0.1,
                () -> "op " + mc.player.hasPermissions(2) + ", y " + mc.player.getY(),
                () -> "Dev sans droits, en survie, entre l'établi d'ingénieur et la paillasse");
        // L'ingénieur : une recette quelconque de son catalogue, la première par identifiant.
        ouvrir(false, "paillasse : établi d'ingénieur");
        pas(10, "paillasse : recette d'ingenieur retenue", () -> recetteIngenieur = BenchClientState.catalog().stream()
                .filter(r -> r.ingredients().stream().allMatch(i -> i.isEmpty()
                        || i.getItems().length > 0 && i.getItems()[0].getMaxStackSize() > 1))
                // Un seul chemin pour ce résultat : les provisions et l'écran visent la même recette.
                .filter(r -> BenchClientState.catalog().stream().filter(o -> o.result().is(r.result().getItem())).count() == 1)
                .sorted(java.util.Comparator.comparing(r -> r.id().toString()))
                .map(r -> BuiltInRegistries.ITEM.getKey(r.result().getItem()).toString()).findFirst().orElseThrow(),
                () -> !recetteIngenieur.isEmpty(), () -> "", null);
        commander("paillasse : ingénieur", () -> recetteIngenieur, 2);
        // Le médecin : une vraie recette de Medical Remedies à la paillasse.
        pas(15, "paillasse : Dev medecin", () -> {
            mc.player.closeContainer();
            rcon("clear " + nom());
            rcon("role set " + nom() + " medecin");
        }, () -> ecoule() > 1.5, () -> "", null);
        ouvrir(true, "paillasse : la paillasse");
        commander("paillasse : médecin", () -> KIT, FOIS_KIT);
        // La déconnexion : la file avance sans le joueur.
        pas(30, "paillasse : deconnexion", () -> {
            MEMOIRE.setProperty("stockAvant", atelier(KIT).getOrDefault("doctor_stock", "-1"));
            mc.player.closeContainer();
            mc.level.disconnect();
            mc.clearLevel();
            mc.setScreen(new TitleScreen());
        }, () -> mc.getOverlay() == null && mc.level == null && mc.screen instanceof TitleScreen && ecoule() > 25,
                () -> "titre jamais atteint, écran " + mc.screen, () -> "Dev se déconnecte et reste dehors 25 s");
        pas(120, "paillasse : reconnexion", () -> ConnectScreen.startConnecting(mc.screen, mc,
                ServerAddress.parseString(E2eClient.hote()), new ServerData("e2e", E2eClient.hote(), false), false),
                () -> {
                    if (mc.player == null || mc.level == null || ecoule() < 3) {
                        return false;
                    }
                    Map<String, String> vu = interroger("e2epaillasse atelier " + nom() + " " + KIT);
                    return entier(vu, "doctor_stock") >= Integer.parseInt(MEMOIRE.getProperty("stockAvant")) + 2
                            && entier(vu, "doctor_total") == FOIS_KIT
                                    * Integer.parseInt(MEMOIRE.getProperty(KIT + ".parFois"));
                },
                () -> "stock avant " + MEMOIRE.getProperty("stockAvant") + ", lu " + lu,
                () -> "la file a avancé sans Dev : stock " + MEMOIRE.getProperty("stockAvant") + " -> "
                        + lu.get("doctor_stock") + " trousses, rien de perdu (" + lu.get("doctor_total") + ")");
        // Le dossier : la planchette d'Hospitals, une note.
        pas(15, "paillasse : planchette en main", () -> {
            mc.setScreen(null);
            rcon("give " + nom() + " hospitals:clipboard 1");
        }, () -> {
            Item planchette = ForgeRegistries.ITEMS.getValue(new ResourceLocation("hospitals", "clipboard"));
            for (int i = 0; i < 9; i++) {
                if (mc.player.getInventory().getItem(i).is(planchette)) {
                    mc.player.getInventory().selected = i;
                    mc.player.setXRot(-80f);
                    return ecoule() > 1.0;
                }
            }
            return false;
        }, () -> "pas de planchette dans la barre", null);
        pas(20, "paillasse : ouvrir son dossier", E2ePaillasse::clicDroit,
                () -> mc.screen instanceof RecordScreen && ecoule() > 1.0, () -> "écran " + mc.screen,
                () -> "la planchette d'Hospitals ouvre le dossier de Dev (regard en l'air)");
        pas(20, "paillasse : note", () -> {
            MEMOIRE.setProperty("notesAvant",
                    lire(rcon("e2epaillasse dossier " + nom())).getOrDefault("notes", "-1"));
            RecordScreen e = (RecordScreen) mc.screen;
            for (char c : NOTE.toCharArray()) {
                e.charTyped(c, 0);
            }
            var bouton = e.layout().add();
            e.mouseClicked(bouton.x() + bouton.w() / 2.0, bouton.y() + bouton.h() / 2.0, 0);
        }, () -> mc.screen instanceof RecordScreen e && e.rows().stream().anyMatch(r -> r.text().contains("Allergie"))
                && ecoule() > 1.0, () -> "écran " + mc.screen, () -> "note ajoutée et relue à l'écran du dossier");
        verifierLeJeu();
        pas(30, "paillasse : sortie", () -> {
            mc.setScreen(null);
            Map<String, String> dossier = lire(rcon("e2epaillasse dossier " + nom()));
            MEMOIRE.setProperty("notes", dossier.getOrDefault("notes", "-1"));
            MEMOIRE.setProperty("lignes", dossier.getOrDefault("lignes", "-1"));
            MEMOIRE.setProperty("totalKit", String.valueOf(total(KIT)));
            MEMOIRE.setProperty("totalIngenieur", String.valueOf(total(recetteIngenieur)));
            ecrireFichier();
            ranger();
        }, () -> ecoule() > 2.0 && mc.player.hasPermissions(2)
                && Integer.parseInt(MEMOIRE.getProperty("notes")) == Integer.parseInt(MEMOIRE.getProperty("notesAvant")) + 1,
                () -> "op " + mc.player.hasPermissions(2) + ", notes " + MEMOIRE.getProperty("notes"),
                () -> "Dev rendu " + role + " et opérateur ; au disque pour la relance : "
                        + MEMOIRE.getProperty("totalKit") + " trousses, " + MEMOIRE.getProperty("totalIngenieur")
                        + " " + recetteIngenieur + ", " + MEMOIRE.getProperty("lignes") + " ligne(s) de dossier");
    }

    /**
     * Passage complet : l'étape des blessures, jouée après celle-ci, écrit des lignes (fracture, infection) au dossier de
     * Dev. Le nombre de lignes et de notes de la référence de relance est réécrit d'après le dossier d'aujourd'hui.
     */
    static void renoterDossier(Minecraft minecraft) {
        mc = minecraft;
        if (!Files.exists(fichier())) {
            return;
        }
        Map<String, String> dossier = lire(rcon("e2epaillasse dossier " + nom()));
        MEMOIRE.setProperty("notes", dossier.getOrDefault("notes", "-1"));
        MEMOIRE.setProperty("lignes", dossier.getOrDefault("lignes", "-1"));
        ecrireFichier();
    }

    /** Dev rendu à son sac, à son rôle, opérateur, ramené à l'origine ; la dalle et ses établis retirés. */
    private static void ranger() {
        rcon("op " + nom());
        rcon("clear " + nom());
        rcon("e2epaillasse sac_rendre " + nom());
        rcon("role set " + nom() + " " + role);
        int x = origine.getX();
        int z = origine.getZ();
        rcon("tp " + nom() + " " + (x + 0.5) + " " + origine.getY() + " " + (z + 0.5));
        rcon("fill " + (x - 4) + " " + Y_DALLE + " " + (z - 4) + " " + (x + 4) + " " + (Y_DALLE + 3) + " " + (z + 4)
                + " minecraft:air");
    }

    /** Après un échec en cours d'étape : Dev rendu opérateur, à son sac et à son rôle (la suite de l'essai en dépend). */
    static void rangerAvantArret(Minecraft minecraft) {
        if (origine == null || index >= PAS.size() || minecraft.player == null) {
            return;
        }
        mc = minecraft;
        ranger();
    }

    static void relance() {
        commencer();
        pas(60, "paillasse : files, stocks et dossier apres la relance du serveur", () -> {
            MEMOIRE.clear();
            try (var r = Files.newBufferedReader(fichier(), StandardCharsets.UTF_8)) {
                MEMOIRE.load(r);
            } catch (IOException e) {
                throw new IllegalStateException(FICHIER + " illisible : le premier passage n'a pas été joué", e);
            }
            recetteIngenieur = MEMOIRE.getProperty("recetteIngenieur");
        }, () -> {
            if (mc.player == null || ecoule() < 3) {
                return false;
            }
            Map<String, String> kit = atelier(KIT);
            Map<String, String> ing = atelier(recetteIngenieur);
            Map<String, String> dossier = lire(rcon("e2epaillasse dossier " + nom()));
            lu = new LinkedHashMap<>(kit);
            lu.put("ingenieur", String.valueOf(entier(ing, "engineer_total")));
            lu.put("lignes", dossier.getOrDefault("lignes", "-1"));
            lu.put("notes", dossier.getOrDefault("notes", "-1"));
            return String.valueOf(entier(kit, "doctor_total")).equals(MEMOIRE.getProperty("totalKit"))
                    && String.valueOf(entier(ing, "engineer_total")).equals(MEMOIRE.getProperty("totalIngenieur"))
                    && lu.get("lignes").equals(MEMOIRE.getProperty("lignes"))
                    && lu.get("notes").equals(MEMOIRE.getProperty("notes"));
        }, () -> "lu " + lu + ", attendu " + MEMOIRE, () -> "après la relance du serveur : "
                + MEMOIRE.getProperty("totalKit") + " trousses chez le médecin (" + lu.get("doctor_stock") + " au stock), "
                + MEMOIRE.getProperty("totalIngenieur") + " " + recetteIngenieur + " chez l'ingénieur, "
                + MEMOIRE.getProperty("lignes") + " ligne(s) de dossier dont " + MEMOIRE.getProperty("notes") + " note(s)");
        verifierLeJeu();
    }
}
