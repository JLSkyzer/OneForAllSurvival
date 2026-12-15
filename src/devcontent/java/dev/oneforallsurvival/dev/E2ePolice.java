package dev.oneforallsurvival.dev;

import dev.oneforallsurvival.police.PoliceRegistry;
import dev.oneforallsurvival.police.SearchMenu;
import dev.oneforallsurvival.police.SearchService;
import dev.oneforallsurvival.police.client.CellScreen;
import dev.oneforallsurvival.police.client.FineScreen;
import dev.oneforallsurvival.police.client.PoliceLayout;
import dev.oneforallsurvival.police.client.SearchScreen;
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
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * L'étape du lot Policier P1 (tâche 11) sur le serveur dédié avec le pack : Dev, désopé et policier, face à un figurant
 * citoyen. La matraque (vrais clics) sous First Aid, répétée : jamais de mort, tête et torse gardent un point ; puis
 * l'étourdissement, les menottes, l'escorte et son rattrapage, la fouille et la confiscation par l'écran, le casier. Étape
 * seule ({@code E2E_POLICE_SEULE}) : le figurant reste menotté, quitte avant l'arrêt ; la relance le relit menotté, son
 * temps de contrainte n'ayant pas couru hors ligne, puis Dev le libère avec la clé.
 *
 * <p>Lot P2 (tâche 9), avec un second figurant : le taser sous First Aid, deux contraventions du carnet (l'une reste due,
 * l'autre est prélevée et créditée au trésor), la cellule et cinq minutes par l'écran. Étape seule : il reste détenu avec
 * son amende due, et la relance les relit, temps de peine figé hors ligne. Passage complet : tout est soldé dans le même
 * passage, et les références de relance que l'amende a changées sont réécrites.
 */
final class E2ePolice {

    private static final Logger LOG = LogManager.getLogger("oneforallsurvival-e2e");
    private static final String FICHIER = "e2e-police.txt";
    private static final String SUSPECT = "Suspect";
    private static final String PREVENU = "Prevenu";
    private static final Pattern CLE_VALEUR = Pattern.compile("(\\w+)=([^\\s]+)");
    private static final int Y_DALLE = 200;
    private static final int RAYON = 14;

    private record Pas(String legende, Runnable action, BooleanSupplier pret, Supplier<String> echec,
            Supplier<String> succes, double delai) {}

    private static final List<Pas> PAS = new ArrayList<>();
    private static Minecraft mc;
    private static int index;
    private static boolean actionFaite;
    private static long debut;
    private static long dernierNs;
    /** Le rythme des clics, à part : {@link #conforme} remet {@code dernierNs} à zéro à chaque lecture. */
    private static long clicNs;
    private static Map<String, String> lu = Map.of();
    private static String ecarts = "";
    private static BlockPos origine;
    private static String role = "citoyen";
    private static String regen = "true";
    private static boolean seule;
    private static long compte;
    private static float sommeAvant;
    private static int coups;
    private static int lignesJournal;
    private static long reste;
    /** Lignes du registre de l'enregistreur du lot P5 à l'arrêt (entrées et trous), relues après la relance. */
    private static int p5Lignes;
    private static String amendes = "";
    private static long tresorAvant;

    private E2ePolice() {}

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
            E2eClient.pass(pas.succes().get());
            index++;
            actionFaite = false;
        } else if (ecoule() > pas.delai()) {
            rcon("op " + nom());
            rcon("e2epolice avec-paie");
            E2eClient.fail(pas.legende() + " : " + pas.echec().get());
        }
        return false;
    }

    private static void pas(String legende, Runnable action, BooleanSupplier pret, Supplier<String> echec,
            Supplier<String> succes) {
        PAS.add(new Pas(legende, action, pret, echec, succes, 25));
    }

    private static double ecoule() {
        return (System.nanoTime() - debut) / 1e9;
    }

    private static String rcon(String commande) {
        return E2eReseau.rcon(commande);
    }

    private static String nom() {
        return mc.player.getGameProfile().getName();
    }

    private static Map<String, String> lire(String commande) {
        Map<String, String> out = new LinkedHashMap<>();
        Matcher m = CLE_VALEUR.matcher(rcon(commande));
        while (m.find()) {
            out.put(m.group(1), m.group(2));
        }
        return out;
    }

    /** Lit par la console au plus une fois par demi-seconde et compare ; garde les écarts pour le message d'échec. */
    private static boolean conforme(String commande, Map<String, String> attendu) {
        if (System.nanoTime() - dernierNs < 500_000_000L) {
            return false;
        }
        dernierNs = System.nanoTime();
        lu = lire(commande);
        List<String> e = TelephoneBilan.ecarts(lu, attendu);
        ecarts = String.join(" ; ", e) + " (lu : " + lu + ")";
        return e.isEmpty();
    }

    private static double reel(Map<String, String> m, String cle) {
        try {
            return Double.parseDouble(m.getOrDefault(cle, "-1"));
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    private static void methode(String nomMethode) {
        try {
            java.lang.reflect.Method m = Minecraft.class.getDeclaredMethod(nomMethode);
            m.setAccessible(true);
            m.invoke(mc);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private static void clicDroit() {
        methode("startUseItem");
    }

    private static void clicGauche() {
        methode("startAttack");
    }

    private static Player suspect() {
        for (Player p : mc.level.players()) {
            if (p != mc.player && SUSPECT.equals(p.getGameProfile().getName())) {
                return p;
            }
        }
        return null;
    }

    private static void regarder() {
        Player p = suspect();
        if (p != null) {
            Vec3 d = p.getBoundingBox().getCenter().subtract(mc.player.getEyePosition());
            double h = Math.sqrt(d.x * d.x + d.z * d.z);
            mc.player.setYRot((float) (Math.toDegrees(Math.atan2(d.z, d.x)) - 90.0));
            mc.player.setXRot((float) -Math.toDegrees(Math.atan2(d.y, h)));
            mc.player.setYHeadRot(mc.player.getYRot());
        }
    }

    /** Met en main la pile de cet objet de la barre ; {@code null} : une case vide. */
    private static void tenir(net.minecraft.world.item.Item objet) {
        for (int i = 0; i < 9; i++) {
            var pile = mc.player.getInventory().getItem(i);
            if (objet == null ? pile.isEmpty() : pile.is(objet)) {
                mc.player.getInventory().selected = i;
                return;
            }
        }
        LOG.error("[e2e] police : pas de {} dans la barre", objet == null ? "case vide" : objet);
    }

    private static int compteObjet(net.minecraft.world.item.Item objet) {
        return mc.player.getInventory().countItem(objet);
    }

    private static String place(double dx, double dz) {
        return (origine.getX() + dx) + " " + (Y_DALLE + 1) + " " + (origine.getZ() + dz);
    }

    private static void dalle(String bloc, int haut) {
        int x = origine.getX();
        int z = origine.getZ();
        rcon("fill " + (x - RAYON) + " " + Y_DALLE + " " + (z - RAYON) + " " + (x + RAYON) + " " + Y_DALLE + " "
                + (z + RAYON) + " " + bloc);
        rcon("fill " + (x - RAYON) + " " + (Y_DALLE + 1) + " " + (z - RAYON) + " " + (x + RAYON) + " " + (Y_DALLE + haut)
                + " " + (z + RAYON) + " minecraft:air");
    }

    private static void ecrireFichier() {
        try {
            Files.writeString(fichier(), "role=" + role + "\nregen=" + regen + "\nx=" + origine.getX() + "\ny="
                    + origine.getY() + "\nz=" + origine.getZ() + "\ncompte=" + compte + "\njournal=" + lignesJournal
                    + "\nreste=" + reste + "\np5lignes=" + p5Lignes + "\n",
                    StandardCharsets.UTF_8);
        } catch (IOException e) {
            LOG.error("[e2e] {} non ecrit", FICHIER, e);
        }
    }

    private static Path fichier() {
        return mc.gameDirectory.toPath().resolve(FICHIER);
    }

    private static void lireFichier() {
        Properties p = new Properties();
        try (var lecteur = Files.newBufferedReader(fichier(), StandardCharsets.UTF_8)) {
            p.load(lecteur);
        } catch (IOException e) {
            throw new IllegalStateException(FICHIER + " illisible : le premier passage de l'etape n'a pas ete joue", e);
        }
        role = p.getProperty("role", "citoyen");
        regen = p.getProperty("regen", "true");
        compte = Long.parseLong(p.getProperty("compte", "0"));
        lignesJournal = Integer.parseInt(p.getProperty("journal", "0"));
        reste = Long.parseLong(p.getProperty("reste", "0"));
        p5Lignes = Integer.parseInt(p.getProperty("p5lignes", "0"));
        origine = new BlockPos(Integer.parseInt(p.getProperty("x")), Integer.parseInt(p.getProperty("y")),
                Integer.parseInt(p.getProperty("z")));
    }

    private static void commencer(boolean etapeSeule) {
        PAS.clear();
        index = 0;
        actionFaite = false;
        seule = etapeSeule;
    }

    private static void figurant() {
        rcon("e2eaterre figurant " + SUSPECT + " " + place(0.5, 2.5) + " false");
    }

    static void premierePhase(boolean etapeSeule) {
        commencer(etapeSeule);
        // Les positions du lot P3 se calculent quand les étapes se construisent : l'origine doit déjà être connue.
        origine = net.minecraft.client.Minecraft.getInstance().player.blockPosition();
        pas("police : depart", () -> {
            origine = mc.player.blockPosition();
            role = lire("e2esoins parties " + nom()).getOrDefault("role", "citoyen");
            Matcher m = Pattern.compile("(true|false)\\s*$").matcher(rcon("gamerule naturalRegeneration"));
            regen = m.find() ? m.group(1) : "true";
            ecrireFichier();
            rcon("e2eaterre ranger");
            rcon("e2epolice libre");
            rcon("gamerule naturalRegeneration false");
            rcon("difficulty peaceful");
            dalle("minecraft:smooth_stone", 5);
            rcon("effect clear " + nom());
            rcon("e2esoins soigner " + nom());
            rcon("gamemode survival " + nom());
            rcon("tp " + nom() + " " + place(0.5, 0.5) + " 0 10");
        }, () -> ecoule() > 1.5 && mc.player.onGround() && Math.abs(mc.player.getY() - (Y_DALLE + 1)) < 0.6,
                () -> "y " + mc.player.getY(), () -> "Dev sur une dalle a y=" + Y_DALLE);
        pas("police : Dev policier sans droits, suspect citoyen", () -> {
            figurant();
            rcon("role set " + SUSPECT + " citoyen");
            rcon("e2epolice sans-paie");
            rcon("role set " + nom() + " policier");
            rcon("deop " + nom());
            for (String objet : List.of("police_baton", "handcuffs", "handcuffs_key", "evidence_bag")) {
                rcon("clear " + nom() + " oneforallsurvival:" + objet);
            }
            rcon("e2epolice poches " + nom());
            rcon("give " + nom() + " oneforallsurvival:police_baton 1");
            rcon("give " + nom() + " oneforallsurvival:handcuffs 1");
            rcon("give " + nom() + " oneforallsurvival:handcuffs_key 1");
            rcon("give " + SUSPECT + " minecraft:diamond 3");
        }, () -> ecoule() > 2 && suspect() != null && !mc.player.hasPermissions(2)
                && compteObjet(PoliceRegistry.HANDCUFFS.get()) == 1 && compteObjet(PoliceRegistry.POLICE_BATON.get()) == 1
                && conforme("e2esoins parties " + nom(), Map.of("role", "policier")), () -> ecarts,
                () -> "Dev policier sans droits, matraque, menottes et cle ; figurant citoyen a deux blocs");

        // La matraque sous First Aid : beaucoup de coups, jamais d'étourdissement (tirage 99).
        pas("police : matraque repetee sous First Aid", () -> {
            rcon("e2epolice matraque 99");
            sommeAvant = (float) reel(lire("e2esoins parties " + SUSPECT), "somme");
            coups = 0;
            dernierNs = 0;
            tenir(PoliceRegistry.POLICE_BATON.get());
            regarder();
        }, () -> {
            regarder();
            if (ecoule() > 1 && System.nanoTime() - dernierNs > 700_000_000L) {
                dernierNs = System.nanoTime();
                clicGauche();
                coups++;
            }
            return coups >= 30;
        }, () -> "coups " + coups, () -> "30 vrais coups de matraque sur le figurant");
        pas("police : membres apres les coups", () -> dernierNs = 0, () -> {
            if (ecoule() < 1.5) {
                return false;
            }
            lu = lire("e2esoins parties " + SUSPECT);
            return "true".equals(lu.get("vivant")) && reel(lu, "HEAD") >= 1 && reel(lu, "BODY") >= 1
                    && reel(lu, "somme") < sommeAvant;
        }, () -> "avant " + sommeAvant + ", lu " + lu, () -> "sous First Aid le figurant vit, tete " + lu.get("HEAD")
                + " et torse " + lu.get("BODY") + " ; somme " + sommeAvant + " -> " + lu.get("somme") + " ; " + lu);

        // L'étourdissement (tirage 0) puis les menottes.
        pas("police : coup qui etourdit", () -> {
            rcon("e2esoins soigner " + SUSPECT);
            rcon("e2epolice matraque 0");
            clicNs = 0;
            regarder();
        }, () -> {
            regarder();
            if (ecoule() > 1.5 && System.nanoTime() - clicNs > 1_200_000_000L) {
                clicNs = System.nanoTime();
                clicGauche();
            }
            return conforme("e2epolice etat " + SUSPECT, Map.of("etourdi", "true"));
        }, () -> ecarts, () -> "le figurant est etourdi par un vrai coup (tirage force)");
        pas("police : menotter", () -> {
            rcon("e2epolice libre");
            tenir(PoliceRegistry.HANDCUFFS.get());
            regarder();
            clicNs = 0;
        }, () -> {
            regarder();
            if (ecoule() > 0.5 && compteObjet(PoliceRegistry.HANDCUFFS.get()) == 1 && clicNs == 0) {
                clicDroit();
                clicNs = System.nanoTime();
            }
            return ecoule() > 1 && conforme("e2epolice etat " + SUSPECT, Map.of("menotte", "true"))
                    && compteObjet(PoliceRegistry.HANDCUFFS.get()) == 0;
        }, () -> ecarts, () -> "menottes posees par un vrai clic droit sur le figurant etourdi, parties de la barre de Dev");

        // L'escorte : un clic, un éloignement, le figurant rattrapé ; un second clic.
        pas("police : escorter", () -> {
            lu = Map.of();
            tenir(null);
            regarder();
        }, () -> ecoule() > 1, () -> "", () -> "Dev vise le figurant, main vide");
        pas("police : debut de l'escorte", E2ePolice::clicDroit,
                () -> conforme("e2epolice etat " + SUSPECT, Map.of("escorte", nom())), () -> ecarts,
                () -> "escorte commencee par un vrai clic");
        pas("police : rattrapage", () -> rcon("tp " + nom() + " " + place(10.5, 0.5) + " 90 10"), () -> {
            if (ecoule() < 3) {
                return false;
            }
            lu = lire("e2epolice etat " + SUSPECT);
            double d = Math.hypot(reel(lu, "x") - mc.player.getX(), reel(lu, "z") - mc.player.getZ());
            return d <= 3.3;
        }, () -> "lu " + lu, () -> "Dev a 10 blocs : le figurant escorte est replace pres de lui (x=" + lu.get("x") + ")");
        pas("police : lacher", () -> regarder(), () -> {
            regarder();
            return ecoule() > 1;
        }, () -> "", () -> "Dev vise le figurant");
        pas("police : fin de l'escorte", E2ePolice::clicDroit,
                () -> conforme("e2epolice etat " + SUSPECT, Map.of("escorte", "-")), () -> ecarts,
                () -> "un second clic lache le figurant");

        // La fouille et la confiscation par l'écran.
        pas("police : sac vide et accroupi", () -> {
            rcon("give " + nom() + " oneforallsurvival:evidence_bag 1");
            tenir(null);
            mc.options.keyShift.setDown(true);
        }, () -> {
            regarder();
            return ecoule() > 1.5 && mc.player.isShiftKeyDown() && compteObjet(PoliceRegistry.EVIDENCE_BAG.get()) == 1;
        }, () -> "accroupi " + mc.player.isShiftKeyDown(), () -> "Dev accroupi, un sac vide en poche");
        pas("police : fouiller", () -> {
            tenir(null);
            clicDroit();
        }, () -> mc.screen instanceof SearchScreen && ecoule() > 1.5, () -> "ecran " + mc.screen,
                () -> "ecran de la fouille ouvert par un vrai clic accroupi");
        pas("police : confisquer les diamants", () -> {
            SearchScreen e = (SearchScreen) mc.screen;
            for (int i = 0; i < SearchMenu.TARGET_SLOTS; i++) {
                var slot = e.getMenu().slots.get(i);
                if (slot.getItem().is(Items.DIAMOND)) {
                    double x = e.getGuiLeft() + slot.x + 8;
                    double y = e.getGuiTop() + slot.y + 8;
                    e.mouseClicked(x, y, 0);
                    e.mouseReleased(x, y, 0);
                    return;
                }
            }
            LOG.error("[e2e] police : aucun diamant a l'ecran de fouille");
        }, () -> mc.screen instanceof SearchScreen s && s.getMenu().status() == SearchService.Outcome.DONE
                && conforme("e2epolice sacs " + nom(), Map.of("n", "1")) && lu.getOrDefault("sacs", "").contains("/3*"),
                () -> ecarts, () -> "diamants confisques dans un sac scelle : " + lu.get("sacs"));
        pas("police : fermer la fouille", () -> {
            mc.options.keyShift.setDown(false);
            mc.player.closeContainer();
        }, () -> mc.screen == null, () -> "ecran " + mc.screen, () -> "fouille fermee");
        pas("police : casier", () -> dernierNs = 0, () -> conforme("e2epolice casier " + SUSPECT,
                Map.of("lignes", "[CUFF;ESCORT_START;ESCORT_END;SEARCH;CONFISCATE]")), () -> ecarts,
                () -> "casier du figurant : " + lu.get("lignes"));

        lotP2();
        lotP3();
        lotP4();
        lotP5();

        if (etapeSeule) {
            pas("police : le figurant menotte quitte avant l'arret", () -> {
                compte = (long) reel(lire("e2epolice etat " + SUSPECT), "compte");
                lignesJournal = (int) reel(lire("e2epolice journal " + SUSPECT), "n");
                reste = (long) reel(lire("e2epolice detention " + PREVENU), "reste");
                ecrireFichier();
                rcon("e2eaterre ranger");
                rcon("e2epolice avec-paie");
                rcon("op " + nom());
            }, () -> ecoule() > 1 && mc.player.hasPermissions(2) && suspect() == null, () -> "op "
                    + mc.player.hasPermissions(2), () -> "le figurant, menotte depuis " + compte
                    + " ms, est parti ; journal " + lignesJournal + " lignes ; Dev operateur pour l'arret ; "
                    + PREVENU + " detenu (" + reste + " ms restants) avec son amende due");
            return;
        }
        solder("police");
        liberer("police");
        // Une amende prélevée crédite le trésor et déplace des pièces : les références des relances, déjà notées par
        // les étapes d'avant, sont réécrites.
        pas("police : references de relance reecrites (monnaie, commerce, tresor, electricite)", () -> {
            String stats = rcon("eco stats").trim().replace('\n', '|');
            String ledger = rcon("eco ledger").split("\n")[0].trim();
            long coffre = E2eTresor.renoterAvantArret(mc);
            E2eCommerce.noterStatsAvantArret(mc, stats);
            E2eMonnaie.noterCoffreAvantArret(mc, coffre, stats, ledger);
            // L'amende créditée au trésor a changé le total public que l'électricité compare après minuit.
            E2eElectricite.renoterRegistre(mc);
        }, () -> ecoule() >= 1.0, () -> "", () -> "references reecrites apres l'amende (monnaie, commerce, tresor, electricite)");
    }

    // --- Lot P3 : serrure, bande, avis de recherche, mandat --------------------------------------------------------

    private static BlockPos p3(int dx, int dy, int dz) {
        return new BlockPos(origine.getX() + dx, Y_DALLE + 1 + dy, origine.getZ() + dz);
    }

    private static String p3xyz(BlockPos p) {
        return p.getX() + " " + p.getY() + " " + p.getZ();
    }

    private static final String P3_ETABLI = "oneforallsurvival:";

    /** Vise ce point puis fait un vrai clic droit avec l'objet donné ({@code null} : main vide). */
    private static void p3Clic(String legende, net.minecraft.world.item.Item objet, double px, double pz, int lacet,
            Vec3 cible, BooleanSupplier fini) {
        pas(legende + " (viser)", () -> {
            rcon("tp " + nom() + " " + place(px, pz) + " " + lacet + " 0");
            tenir(objet);
        }, () -> {
            viser(cible);
            return ecoule() > 1.5;
        }, () -> "", () -> "vise");
        boolean[] clique = {false};
        pas(legende, () -> {
            clique[0] = false;
            dernierNs = 0;
        }, () -> {
            viser(cible);
            if (!clique[0]) {
                clique[0] = true;
                clicDroit();
                return false;
            }
            return ecoule() > 1.0 && fini.getAsBoolean();
        }, () -> "ecran " + mc.screen + " " + ecarts, () -> "fait");
    }

    private static void lotP3() {
        pas("police P3 : coffre, poteaux et mur poses ; serrure, bande, affiche en main", () -> {
            rcon("setblock " + p3xyz(p3(4, 0, 4)) + " minecraft:chest[facing=north]");
            rcon("setblock " + p3xyz(p3(2, 0, 8)) + " minecraft:oak_log");
            rcon("setblock " + p3xyz(p3(6, 0, 8)) + " minecraft:oak_log");
            rcon("fill " + p3xyz(p3(10, 0, 4)) + " " + p3xyz(p3(10, 1, 4)) + " minecraft:stone_bricks");
            for (String objet : List.of("lock", "crime_tape 2", "wanted_poster")) {
                rcon("give " + nom() + " " + P3_ETABLI + objet);
            }
        }, () -> ecoule() > 2 && compteObjet(PoliceRegistry.CRIME_TAPE.get()) == 2, () -> "",
                () -> "scene du lot P3 posee");
        p3Clic("police P3 : serrure posee sur le coffre", PoliceRegistry.LOCK.get(), 4.5, 2.5, 0,
                Vec3.atCenterOf(p3(4, 0, 4)).add(0, 0.1, -0.45),
                () -> conforme("e2eserrure serrure " + p3xyz(p3(4, 0, 4)), Map.of("posee", "true"))
                        && compteObjet(PoliceRegistry.KEY.get()) == 1);
        p3Clic("police P3 : bande attachee", PoliceRegistry.CRIME_TAPE.get(), 4.0, 6.5, 45,
                Vec3.atCenterOf(p3(2, 0, 8)).add(0.5, 0, 0), () -> true);
        p3Clic("police P3 : bande tendue", PoliceRegistry.CRIME_TAPE.get(), 4.5, 6.5, -45,
                Vec3.atCenterOf(p3(6, 0, 8)).add(-0.5, 0, 0),
                () -> conforme("e2eserrure bandes", Map.of("nombre", "1")));
        p3Clic("police P3 : affiche posee, formulaire ouvert", PoliceRegistry.WANTED_POSTER_ITEM.get(), 8.0, 4.5, -90,
                Vec3.atCenterOf(p3(10, 1, 4)).add(-0.5, 0, 0),
                () -> mc.screen instanceof dev.oneforallsurvival.police.client.PosterScreen);
        pas("police P3 : avis ecrit et affiche", () -> {
            String[] textes = {SUSPECT, "vol", "", ""};
            int i = 0;
            for (var enfant : mc.screen.children()) {
                if (enfant instanceof net.minecraft.client.gui.components.EditBox champ && i < 4) {
                    champ.setValue(textes[i++]);
                }
            }
            for (var enfant : List.copyOf(mc.screen.children())) {
                if (enfant instanceof net.minecraft.client.gui.components.Button bouton && bouton.active) {
                    mc.screen.mouseClicked(bouton.getX() + 4, bouton.getY() + 4, 0);
                    break;
                }
            }
            dernierNs = 0;
        }, () -> conforme("e2eserrure affiche " + p3xyz(p3(9, 1, 4)), Map.of("ecrite", "true", "close", "false")),
                () -> ecarts, () -> "avis " + lu.get("numero"));
        pas("police P3 : mandat de zone delivre par l'equipe", () -> {
            rcon("execute positioned " + p3xyz(p3(4, 0, 4)) + " run police warrant zone 4 essai");
            dernierNs = 0;
        }, () -> conforme("e2eserrure mandats", Map.of("nombre", "1")), () -> ecarts, () -> "un mandat en cours");
        if (!seule) {
            relireP3("police P3 : dans le meme passage");
        }
    }

    /** Relit serrure, bande, affiche et mandat, puis retire tout. */
    private static void relireP3(String legende) {
        pas(legende + ", serrure, bande, affiche et mandat relus", () -> {
            rcon("tp " + nom() + " " + place(4.5, 2.5) + " 0 10");
            dernierNs = 0;
        }, () -> ecoule() > 2 && conforme("e2eserrure serrure " + p3xyz(p3(4, 0, 4)), Map.of("posee", "true",
                "forcee", "false")) && lire("e2eserrure bandes").getOrDefault("nombre", "").equals("1")
                && lire("e2eserrure affiche " + p3xyz(p3(9, 1, 4))).getOrDefault("ecrite", "").equals("true")
                && lire("e2eserrure mandats").getOrDefault("nombre", "").equals("1"), () -> ecarts + " ; bandes "
                + lire("e2eserrure bandes") + " ; mandats " + lire("e2eserrure mandats"), () -> "tout est la");
        pas(legende + " : rangement du lot P3", () -> {
            rcon("e2eserrure ranger");
            rcon("fill " + p3xyz(p3(2, 0, 4)) + " " + p3xyz(p3(10, 1, 8)) + " minecraft:air");
            for (String objet : List.of("lock", "key", "crime_tape", "wanted_poster")) {
                rcon("clear " + nom() + " " + P3_ETABLI + objet);
            }
            dernierNs = 0;
        }, () -> conforme("e2eserrure mandats", Map.of("nombre", "0")), () -> ecarts, () -> "lot P3 range");
    }

    // --- Lot P4 : taches de sang, lampe UV, écouvillon --------------------------------------------------------------

    /** Le sol (la dalle) sous la tache, à 2 blocs du policier. */
    private static BlockPos tache() {
        return p3(7, -1, 0);
    }

    private static void lotP4() {
        pas("police P4 : une tache de sang au sol ; lampe UV chargee dans l'autre main, ecouvillons en main", () -> {
            rcon("e2epolice purge-taches");
            rcon("e2epolice tache " + p3xyz(tache()));
            rcon("clear " + nom() + " oneforallsurvival:swab");
            rcon("clear " + nom() + " oneforallsurvival:uv_lamp");
            rcon("give " + nom() + " oneforallsurvival:swab 3");
            rcon("item replace entity " + nom() + " weapon.offhand with oneforallsurvival:uv_lamp{energy:3000}");
            dernierNs = 0;
        }, () -> ecoule() > 2 && conforme("e2epolice preuves " + nom(), Map.of("ecouvillons", "3", "echantillons", "0")),
                () -> ecarts + " " + lu, () -> "tache posee, lampe en main gauche, 3 ecouvillons");
        p3Clic("police P4 : la tache est prelevee a l'ecouvillon (lampe UV dans l'autre main)",
                PoliceRegistry.SWAB.get(), 7.5, -2.0, 0, Vec3.atCenterOf(tache()).add(0, 0.5, 0),
                () -> conforme("e2epolice preuves " + nom(), Map.of("echantillons", "1", "ecouvillons", "2",
                        "prelevees", "1", "nomOuGroupe", "false")));
        p3Clic("police P4 : la meme tache ne se preleve pas deux fois", PoliceRegistry.SWAB.get(), 7.5, -2.0, 0,
                Vec3.atCenterOf(tache()).add(0, 0.5, 0),
                () -> conforme("e2epolice preuves " + nom(), Map.of("echantillons", "1", "ecouvillons", "2",
                        "prelevees", "1", "nomOuGroupe", "false")));
        if (!seule) {
            relireP4("police P4 : dans le meme passage");
        }
    }

    /** Relit la tache prélevée et l'échantillon, puis retire tout. */
    private static void relireP4(String legende) {
        pas(legende + ", tache prelevee et echantillon sans nom relus", () -> {
            rcon("tp " + nom() + " " + place(7.5, -2.0) + " 0 10");
            dernierNs = 0;
        }, () -> ecoule() > 2 && conforme("e2epolice preuves " + nom(), Map.of("echantillons", "1",
                "prelevees", "1", "nomOuGroupe", "false")), () -> ecarts + " " + lu,
                () -> "tache prelevee et echantillon relus : " + lu);
        pas(legende + " : rangement du lot P4", () -> {
            rcon("e2epolice purge-taches");
            for (String objet : List.of("swab", "uv_lamp", "blood_sample")) {
                rcon("clear " + nom() + " oneforallsurvival:" + objet);
            }
            dernierNs = 0;
        }, () -> conforme("e2epolice preuves " + nom(), Map.of("taches", "0", "echantillons", "0", "ecouvillons",
                "0")), () -> ecarts, () -> "lot P4 range");
    }

    // --- Lot P5 : sifflet, transmetteur d'alarme, enregistreur de passage ---------------------------------------------

    private static BlockPos p5Alarme() {
        return p3(3, 0, 12);
    }

    private static BlockPos p5Signal() {
        return p3(3, 0, 13);
    }

    private static BlockPos p5Enregistreur() {
        return p3(9, 0, 12);
    }

    private static String p5Dedans() {
        return place(9.5, 12.5);
    }

    private static boolean p5Alertes(String n, String types) {
        Map<String, String> m = lire("e2epolice5 alertes");
        lu = m;
        return n.equals(m.get("n")) && (types == null || types.equals(m.get("types")));
    }

    private static boolean p5Journal(String action, int n) {
        return String.valueOf(n).equals(lire("e2epolice5 journal " + action).get("n"));
    }

    private static void lotP5() {
        // L'alimentateur d'essai du serveur remplace le réseau électrique : « couper le courant » est simulé ici.
        pas("police P5 : transmetteur nomme et enregistreur poses, sifflet donne", () -> {
            rcon("e2epolice5 effacer");
            rcon("e2epolice5 alarme " + p3xyz(p5Alarme()) + " " + nom() + " Bijouterie");
            rcon("e2epolice5 enregistreur " + p3xyz(p5Enregistreur()) + " " + nom() + " autre");
            rcon("clear " + nom() + " oneforallsurvival:whistle");
            rcon("give " + nom() + " oneforallsurvival:whistle");
            rcon("tp " + nom() + " " + place(0.5, 0.5) + " 0 -45");
        }, () -> ecoule() > 2 && compteObjet(PoliceRegistry.WHISTLE.get()) == 1
                && conforme("e2epolice5 etat " + p3xyz(p5Alarme()), Map.of("genre", "alarme", "sous", "false",
                        "nom", "Bijouterie")), () -> ecarts,
                () -> "transmetteur « Bijouterie » sans courant, sifflet en main");
        pas("police P5 : sans courant, le signal ne sonne pas", () -> rcon("setblock " + p3xyz(p5Signal())
                + " minecraft:redstone_block"), () -> ecoule() > 2 && p5Alertes("0", null) && p5Journal("ALARM", 0),
                () -> "alertes " + lu, () -> "sans courant, le transmetteur reste muet : aucune alerte, aucune ligne");
        pas("police P5 : sous courant", () -> {
            rcon("setblock " + p3xyz(p5Signal()) + " minecraft:air");
            rcon("e2epolice5 courant " + p3xyz(p5Alarme()) + " on");
        }, () -> ecoule() > 2 && conforme("e2epolice5 etat " + p3xyz(p5Alarme()), Map.of("etat", "RUNNING",
                "sous", "true")), () -> ecarts, () -> "le transmetteur est sous courant");
        pas("police P5 : le signal sonne", () -> rcon("setblock " + p3xyz(p5Signal()) + " minecraft:redstone_block"),
                () -> ecoule() > 1.5 && p5Alertes("1", "[ALARM]") && p5Journal("ALARM", 1), () -> "alertes " + lu,
                () -> "une alerte ALARM « Bijouterie » et une ligne au journal");
        pas("police P5 : coupure de courant", () -> {
            rcon("e2epolice5 effacer");
            rcon("setblock " + p3xyz(p5Signal()) + " minecraft:air");
            rcon("e2epolice5 courant " + p3xyz(p5Alarme()) + " off");
        }, () -> ecoule() > 2 && conforme("e2epolice5 etat " + p3xyz(p5Alarme()), Map.of("sous", "false")),
                () -> ecarts, () -> "courant coupe : le transmetteur n'est plus sous courant");
        pas("police P5 : apres la coupure, le signal est muet", () -> rcon("setblock " + p3xyz(p5Signal())
                + " minecraft:redstone_block"), () -> ecoule() > 2 && p5Alertes("0", null) && p5Journal("ALARM", 1),
                () -> "alertes " + lu, () -> "apres la coupure : aucune alerte, la ligne du journal est restee a 1");
        boolean[] souffle = {false};
        pas("police P5 : sifflet (vrai clic droit)", () -> {
            rcon("setblock " + p3xyz(p5Signal()) + " minecraft:air");
            rcon("e2epolice5 effacer");
            souffle[0] = false;
            tenir(PoliceRegistry.WHISTLE.get());
        }, () -> {
            if (!souffle[0] && ecoule() > 1) {
                souffle[0] = true;
                clicDroit();
                return false;
            }
            return souffle[0] && ecoule() > 2.5 && p5Alertes("1", "[WHISTLE]") && p5Journal("WHISTLE", 1);
        }, () -> "alertes " + lu, () -> "un coup de sifflet : une alerte WHISTLE et une ligne au journal");
        pas("police P5 : enregistreur sous courant", () -> {
            rcon("e2epolice5 effacer");
            rcon("e2epolice5 courant " + p3xyz(p5Enregistreur()) + " on");
        }, () -> ecoule() > 2 && conforme("e2epolice5 etat " + p3xyz(p5Enregistreur()), Map.of("genre",
                "enregistreur", "etat", "RUNNING", "entrees", "0")), () -> ecarts,
                () -> "enregistreur en marche, registre vide");
        pas("police P5 : entree a visage decouvert", () -> rcon("tp " + nom() + " " + p5Dedans() + " 0 -45"),
                () -> ecoule() > 2 && conforme("e2epolice5 etat " + p3xyz(p5Enregistreur()), Map.of("entrees", "1",
                        "masques", "0")), () -> ecarts, () -> "une entree notee, nom lu : " + lu.get("noms"));
        pas("police P5 : sortie, citrouille sculptee", () -> {
            rcon("tp " + nom() + " " + place(0.5, 0.5) + " 0 -45");
            rcon("item replace entity " + nom() + " armor.head with minecraft:carved_pumpkin");
        }, () -> ecoule() > 2, () -> "", () -> "Dev hors de la zone, une citrouille sculptee sur la tete");
        pas("police P5 : entree sous la citrouille", () -> rcon("tp " + nom() + " " + p5Dedans() + " 0 -45"),
                () -> ecoule() > 2 && conforme("e2epolice5 etat " + p3xyz(p5Enregistreur()), Map.of("entrees", "2",
                        "masques", "1")), () -> ecarts, () -> "seconde entree : inconnu masque, noms " + lu.get("noms"));
        pas("police P5 : le policier lit un enregistreur qui n'est pas le sien (viser)", () -> {
            rcon("item replace entity " + nom() + " armor.head with minecraft:air");
            rcon("tp " + nom() + " " + place(9.5, 8.5) + " 0 0");
            tenir(null);
        }, () -> {
            viser(Vec3.atCenterOf(p5Enregistreur()).add(0, 0, -0.45));
            return ecoule() > 1.5;
        }, () -> "", () -> "vise");
        boolean[] lit = {false};
        pas("police P5 : lecture, ecran ouvert et ligne au journal", () -> lit[0] = false, () -> {
            viser(Vec3.atCenterOf(p5Enregistreur()).add(0, 0, -0.45));
            if (!lit[0]) {
                lit[0] = true;
                clicDroit();
                return false;
            }
            return ecoule() > 2 && mc.screen instanceof dev.oneforallsurvival.police.recorder.client.RecorderScreen
                    && p5Journal("RECORDER_READ", 1);
        }, () -> "ecran " + mc.screen, () -> "l'ecran de lecture s'ouvre, RECORDER_READ au journal");
        pas("police P5 : ecran ferme, courant coupe dix secondes (le trou)", () -> {
            mc.setScreen(null);
            rcon("e2epolice5 courant " + p3xyz(p5Enregistreur()) + " off");
        }, () -> ecoule() > 13, () -> "", () -> "enregistreur coupe treize secondes, Dev hors zone");
        pas("police P5 : courant revenu, le trou est note", () -> rcon("e2epolice5 courant "
                + p3xyz(p5Enregistreur()) + " on"), () -> {
            if (ecoule() < 2) {
                return false;
            }
            boolean ok = conforme("e2epolice5 etat " + p3xyz(p5Enregistreur()), Map.of("trous", "1", "entrees", "2"));
            if (ok) {
                p5Lignes = (int) reel(lu, "lignes");
            }
            return ok;
        }, () -> ecarts, () -> "un trou au registre, " + p5Lignes + " lignes en tout");
        if (!seule) {
            relireP5("police P5 : dans le meme passage", false);
        }
    }

    /** Relit le registre (lignes et trou), puis retire tout le lot P5. */
    private static void relireP5(String legende, boolean apresRelance) {
        pas(legende + ", registre relu", () -> {
            rcon("tp " + nom() + " " + place(0.5, 0.5) + " 0 10");
            dernierNs = 0;
        }, () -> ecoule() > 2 && conforme("e2epolice5 etat " + p3xyz(p5Enregistreur()), Map.of("genre",
                "enregistreur", "lignes", String.valueOf(p5Lignes), "trous", "1", "entrees", "2"))
                && (!apresRelance || p5Alertes("0", null)), () -> ecarts + " ; alertes " + lu,
                () -> "registre intact : " + p5Lignes + " lignes dont un trou"
                        + (apresRelance ? ", alertes effacees par la relance (en memoire)" : ""));
        pas(legende + " : rangement du lot P5", () -> {
            rcon("e2epolice5 ranger");
            rcon("fill " + p3xyz(p3(2, 0, 10)) + " " + p3xyz(p3(10, 1, 14)) + " minecraft:air");
            rcon("clear " + nom() + " oneforallsurvival:whistle");
            rcon("item replace entity " + nom() + " armor.head with minecraft:air");
            dernierNs = 0;
        }, () -> ecoule() > 1.5, () -> "", () -> "lot P5 range");
    }

    // --- Lot P2 : taser, contraventions, cellule ---------------------------------------------------------------------

    private static Player prevenu() {
        for (Player p : mc.level.players()) {
            if (p != mc.player && PREVENU.equals(p.getGameProfile().getName())) {
                return p;
            }
        }
        return null;
    }

    private static void viser(Vec3 point) {
        Vec3 d = point.subtract(mc.player.getEyePosition());
        double h = Math.sqrt(d.x * d.x + d.z * d.z);
        mc.player.setYRot((float) (Math.toDegrees(Math.atan2(d.z, d.x)) - 90.0));
        mc.player.setXRot((float) -Math.toDegrees(Math.atan2(d.y, h)));
        mc.player.setYHeadRot(mc.player.getYRot());
    }

    private static void viserPrevenu() {
        Player p = prevenu();
        if (p != null) {
            viser(p.getBoundingBox().getCenter());
        }
    }

    private static BlockPos porteCellule() {
        return new BlockPos(origine.getX() - 7, Y_DALLE + 1, origine.getZ());
    }

    /** La place du détenu, au milieu de la cellule. */
    private static String dedans() {
        return place(-8.5, 0.5);
    }

    private static void figurantPrevenu(String ou) {
        rcon("e2eaterre figurant " + PREVENU + " " + ou + " false");
    }

    private static long tresor() {
        return (long) reel(lire("e2etresor tresor"), "total");
    }

    /** Une contravention par le vrai carnet : clic sur la personne, ligne du barème, confirmation. */
    private static void verbaliser(int ligne, String attendu, String quoi) {
        pas("police P2 : carnet, " + quoi, () -> {
            tenir(PoliceRegistry.FINE_BOOK.get());
            viserPrevenu();
        }, () -> {
            viserPrevenu();
            return ecoule() > 11;
        }, () -> "", () -> "delai des contraventions passe, " + PREVENU + " vise");
        pas("police P2 : carnet ouvert, " + quoi, () -> {
            Player p = prevenu();
            if (p != null) {
                mc.gameMode.interact(mc.player, p, net.minecraft.world.InteractionHand.MAIN_HAND);
            }
        }, () -> mc.screen instanceof FineScreen && ecoule() > 1, () -> "ecran " + mc.screen,
                () -> "le carnet s'ouvre sur le bareme");
        pas("police P2 : motif choisi, " + quoi, () -> {
            var b = PoliceLayout.fine(mc.screen.width, mc.screen.height).rows().get(ligne);
            mc.screen.mouseClicked(b.x() + b.w() / 2.0, b.y() + b.h() / 2.0, 0);
        }, () -> ecoule() > 0.8, () -> "", () -> "confirmation affichee");
        pas("police P2 : contravention dressee, " + quoi, () -> {
            var b = PoliceLayout.fine(mc.screen.width, mc.screen.height).other();
            mc.screen.mouseClicked(b.x() + b.w() / 2.0, b.y() + b.h() / 2.0, 0);
            dernierNs = 0;
        }, () -> conforme("e2epolice amende " + PREVENU, Map.of("statuts", attendu)), () -> ecarts,
                () -> quoi + " : amendes " + lu.get("statuts") + " de " + lu.get("montants") + " cuivres");
        pas("police P2 : carnet ferme, " + quoi, () -> {
            if (mc.screen != null) {
                mc.setScreen(null);
            }
        }, () -> mc.screen == null, () -> "ecran " + mc.screen, () -> "ecran ferme");
    }

    private static void lotP2() {
        pas("police P2 : second figurant, la cellule, taser et carnet", () -> {
            int x = origine.getX();
            int z = origine.getZ();
            String porte = "oneforallsurvival:cell_door[facing=west,locked=true,half=";
            rcon("fill " + (x - 11) + " " + (Y_DALLE + 1) + " " + (z - 2) + " " + (x - 7) + " " + (Y_DALLE + 3) + " "
                    + (z + 2) + " minecraft:stone_bricks");
            rcon("fill " + (x - 10) + " " + (Y_DALLE + 1) + " " + (z - 1) + " " + (x - 8) + " " + (Y_DALLE + 2) + " "
                    + (z + 1) + " minecraft:air");
            rcon("setblock " + (x - 7) + " " + (Y_DALLE + 1) + " " + z + " " + porte + "lower]");
            rcon("setblock " + (x - 7) + " " + (Y_DALLE + 2) + " " + z + " " + porte + "upper]");
            figurantPrevenu(place(0.5, -4.5));
            rcon("role set " + PREVENU + " citoyen");
            rcon("clear " + PREVENU);
            rcon("e2esoins soigner " + PREVENU);
            rcon("clear " + nom() + " oneforallsurvival:taser");
            rcon("clear " + nom() + " oneforallsurvival:fine_book");
            rcon("give " + nom() + " oneforallsurvival:taser{energy:6000}");
            rcon("give " + nom() + " oneforallsurvival:fine_book");
            rcon("tp " + nom() + " " + place(0.5, -0.5) + " 180 10");
        }, () -> ecoule() > 3 && prevenu() != null && compteObjet(PoliceRegistry.TASER.get()) == 1
                && compteObjet(PoliceRegistry.FINE_BOOK.get()) == 1, () -> "figurant " + prevenu(),
                () -> PREVENU + " a quatre blocs, porte de cellule posee verrouillee");

        pas("police P2 : taser sous First Aid", () -> {
            sommeAvant = (float) reel(lire("e2esoins parties " + PREVENU), "somme");
            tenir(PoliceRegistry.TASER.get());
            clicNs = 0;
            dernierNs = 0;
        }, () -> {
            viserPrevenu();
            if (ecoule() > 1.5 && clicNs == 0) {
                clicDroit();
                clicNs = System.nanoTime();
            }
            return clicNs != 0 && conforme("e2epolice etat " + PREVENU, Map.of("etourdi", "true"));
        }, () -> ecarts, () -> "un vrai tir : le figurant est etourdi");
        pas("police P2 : membres apres le tir", () -> dernierNs = 0, () -> {
            if (ecoule() < 1.0) {
                return false;
            }
            lu = lire("e2esoins parties " + PREVENU);
            int charge = dev.oneforallsurvival.machine.ItemBattery.stored(mc.player.getMainHandItem(), 6000);
            return "true".equals(lu.get("vivant")) && reel(lu, "HEAD") >= 1 && reel(lu, "BODY") >= 1
                    && reel(lu, "somme") <= sommeAvant && reel(lu, "somme") >= sommeAvant - 1.5 && charge == 5000;
        }, () -> "avant " + sommeAvant + ", lu " + lu, () -> "sous First Aid : vivant, somme " + sommeAvant + " -> "
                + lu.get("somme") + ", torse " + lu.get("BODY") + " ; batterie 6000 -> 5000");

        pas("police P2 : menotter le prevenu", () -> {
            rcon("e2epolice matraque 0");
            rcon("clear " + nom() + " oneforallsurvival:handcuffs");
            rcon("give " + nom() + " oneforallsurvival:handcuffs 1");
            clicNs = 0;
            dernierNs = 0;
        }, () -> {
            viserPrevenu();
            // L'étourdissement du taser est passé le temps de recevoir les menottes : la personne est de nouveau tirée.
            if (ecoule() > 6 && clicNs == 0 && compteObjet(PoliceRegistry.HANDCUFFS.get()) == 1) {
                tenir(PoliceRegistry.TASER.get());
                clicDroit();
                clicNs = System.nanoTime();
            }
            if (clicNs != 0 && System.nanoTime() - clicNs > 800_000_000L
                    && compteObjet(PoliceRegistry.HANDCUFFS.get()) == 1) {
                Player p = prevenu();
                if (p != null && mc.player.distanceTo(p) > 2.5) {
                    rcon("tp " + nom() + " " + place(0.5, -2.5) + " 180 10");
                } else {
                    tenir(PoliceRegistry.HANDCUFFS.get());
                    clicDroit();
                }
                clicNs = System.nanoTime() - 400_000_000L;
            }
            return clicNs != 0 && conforme("e2epolice etat " + PREVENU, Map.of("menotte", "true"));
        }, () -> ecarts, () -> "menottes posees sur le figurant etourdi par le taser");

        pas("police P2 : tresor releve", () -> tresorAvant = tresor(), () -> true, () -> "",
                () -> "tresor " + tresorAvant);
        verbaliser(2, "[DUE]", "sans une piece, l'amende reste due");
        pas("police P2 : le prevenu a de quoi payer", () -> rcon("give " + PREVENU + " oneforallsurvival:silver_coin 64"),
                () -> ecoule() > 1, () -> "", () -> "640 cuivres en poche");
        verbaliser(0, "[DUE;PAID]", "avec des pieces, l'amende est prelevee");
        pas("police P2 : le tresor est credite", () -> rcon("clear " + PREVENU), () -> ecoule() > 1
                && tresor() > tresorAvant, () -> "tresor " + tresor() + ", avant " + tresorAvant,
                () -> "tresor " + tresorAvant + " -> " + tresor() + " ; poches du figurant videes, l'autre amende reste due");
        // Le trésor revient à son niveau d'avant : l'étape du trésor, relue après minuit, attend le même solde qu'avant (vide).
        pas("police P2 : le tresor est rendu a son niveau d'avant", () -> {
            long recu = tresor() - tresorAvant;
            if (recu > 0) {
                rcon("eco treasury take " + recu + " Amende de l'essai rendue");
            }
        }, () -> ecoule() > 1 && tresor() == tresorAvant, () -> "tresor " + tresor() + ", avant " + tresorAvant,
                () -> "tresor revenu a " + tresor());

        pas("police P2 : incarceration, la porte", () -> {
            rcon("tp " + PREVENU + " " + dedans());
            rcon("tp " + nom() + " " + place(-5.0, 0.5) + " 90 10");
            tenir(null);
        }, () -> {
            viser(Vec3.atCenterOf(porteCellule()).add(0.4, 0.4, 0));
            return ecoule() > 1.5;
        }, () -> "", () -> "Dev devant la porte verrouillee, le menotte derriere");
        pas("police P2 : ecran de la cellule", E2ePolice::clicDroit,
                () -> mc.screen instanceof CellScreen && ecoule() > 1, () -> "ecran " + mc.screen,
                () -> "l'ecran de la cellule s'ouvre par un vrai clic sur la porte verrouillee");
        pas("police P2 : cinq minutes", () -> {
            var b = PoliceLayout.cell(mc.screen.width, mc.screen.height, 1, 0, 5).durations().get(0);
            mc.screen.mouseClicked(b.x() + b.w() / 2.0, b.y() + b.h() / 2.0, 0);
            dernierNs = 0;
        }, () -> conforme("e2epolice detention " + PREVENU, Map.of("detenu", "true", "duree", "300000", "verrou",
                "true")), () -> ecarts, () -> "detention de cinq minutes, reste " + lu.get("reste") + " ms");
        pas("police P2 : ecran ferme", () -> {
            if (mc.screen != null) {
                mc.setScreen(null);
            }
        }, () -> mc.screen == null, () -> "ecran " + mc.screen, () -> "ecran ferme");
    }

    private static void relancerP2() {
        pas("police P2 : relance, le detenu revient", () -> {
            rcon("tp " + nom() + " " + place(-5.0, 0.5) + " 90 10");
            figurantPrevenu(dedans());
            dernierNs = 0;
        }, () -> ecoule() > 2 && prevenu() != null && conforme("e2epolice detention " + PREVENU, Map.of("detenu",
                "true", "verrou", "true")) && reel(lu, "reste") <= reste && reste - reel(lu, "reste") < 6000,
                () -> ecarts + " ; avant l'arret " + reste + " ms", () -> "toujours detenu apres la relance : " + reste
                        + " ms avant l'arret, " + lu.get("reste") + " ms au retour");
        pas("police P2 : l'amende due relue", () -> dernierNs = 0, () -> conforme("e2epolice amende " + PREVENU,
                Map.of("statuts", "[DUE;PAID]")), () -> ecarts, () -> "amendes relues : " + lu.get("statuts") + " de "
                + lu.get("montants"));
        pas("police P2 : la peine ne court pas hors ligne", () -> {
            reste = (long) reel(lire("e2epolice detention " + PREVENU), "reste");
            rcon("e2eaterre ranger");
        }, () -> ecoule() > 12, () -> "", () -> "detenu deconnecte douze secondes");
        pas("police P2 : retour du detenu", () -> {
            figurantPrevenu(dedans());
            figurant();
            dernierNs = 0;
        }, () -> ecoule() > 2 && prevenu() != null && suspect() != null
                && conforme("e2epolice detention " + PREVENU, Map.of("detenu", "true")) && reel(lu, "reste") <= reste
                && reste - reel(lu, "reste") < 6000, () -> ecarts + " ; avant " + reste + " ms",
                () -> reste + " -> " + lu.get("reste") + " ms apres douze secondes hors ligne");
    }

    /** L'amende due notée payée à la main, la peine levée par l'équipe, la cellule retirée. */
    private static void solder(String prefixe) {
        pas(prefixe + " P2 : amende due notee payee a la main", () -> {
            String ids = lire("e2epolice amende " + PREVENU).getOrDefault("ids", "[]");
            String premier = ids.replace("[", "").replace("]", "").split(";")[0];
            mc.player.connection.sendCommand("police fine paid " + premier);
            dernierNs = 0;
        }, () -> {
            lu = lire("e2epolice amende " + PREVENU);
            return !lu.getOrDefault("statuts", "DUE").contains("DUE");
        }, () -> "amendes " + lu, () -> "plus d'amende due : " + lu.get("statuts"));
        pas(prefixe + " P2 : peine levee, cellule retiree", () -> {
            rcon("police release " + PREVENU);
            dernierNs = 0;
        }, () -> {
            if (!conforme("e2epolice detention " + PREVENU, Map.of("detenu", "false"))) {
                return false;
            }
            int x = origine.getX();
            int z = origine.getZ();
            rcon("fill " + (x - 11) + " " + (Y_DALLE + 1) + " " + (z - 2) + " " + (x - 7) + " " + (Y_DALLE + 3) + " "
                    + (z + 2) + " minecraft:air");
            rcon("clear " + nom() + " oneforallsurvival:taser");
            rcon("clear " + nom() + " oneforallsurvival:fine_book");
            // L'incarcération a rendu à Dev les menottes du prévenu : la clé, ensuite, en rend une paire à lui seul.
            rcon("clear " + nom() + " oneforallsurvival:handcuffs");
            return true;
        }, () -> ecarts, () -> "l'equipe libere le detenu ; cellule retiree");
    }

    /** Dev libère le figurant à la clé, puis tout est rendu : rôle, droits, objets, dalle. */
    private static void liberer(String prefixe) {
        // La cellule a emmené Dev loin du figurant : les deux reviennent à portée de main.
        pas(prefixe + " : cle en main", () -> {
            rcon("tp " + SUSPECT + " " + place(0.5, 2.5));
            rcon("tp " + nom() + " " + place(0.5, 0.5) + " 0 10");
            tenir(PoliceRegistry.HANDCUFFS_KEY.get());
        }, () -> {
            regarder();
            return ecoule() > 1.5 && suspect() != null && mc.player.distanceTo(suspect()) < 2.8;
        }, () -> "figurant " + suspect(), () -> "Dev vise le figurant avec la cle");
        pas(prefixe + " : ouvrir les menottes", E2ePolice::clicDroit,
                () -> conforme("e2epolice etat " + SUSPECT, Map.of("menotte", "false"))
                        && compteObjet(PoliceRegistry.HANDCUFFS.get()) == 1,
                () -> ecarts + " ; menottes de Dev " + compteObjet(PoliceRegistry.HANDCUFFS.get()),
                () -> "la cle libere le figurant, les menottes reviennent a Dev");
        pas(prefixe + " : rangement", () -> {
            rcon("op " + nom());
            rcon("e2eaterre ranger");
            for (String objet : List.of("police_baton", "handcuffs", "handcuffs_key", "evidence_bag")) {
                rcon("clear " + nom() + " oneforallsurvival:" + objet);
            }
            rcon("e2epolice rendre " + nom());
            rcon("role set " + nom() + " " + role);
            rcon("e2epolice avec-paie");
            rcon("gamerule naturalRegeneration " + regen);
            rcon("tp " + nom() + " " + (origine.getX() + 0.5) + " " + origine.getY() + " " + (origine.getZ() + 0.5));
            dalle("minecraft:air", 5);
        }, () -> ecoule() > 1.5 && mc.player.hasPermissions(2)
                && conforme("e2esoins parties " + nom(), Map.of("role", role)), () -> ecarts,
                () -> "Dev rendu " + role + " et operateur, dalle retiree");
    }

    static void relance() {
        commencer(true);
        pas("police : relance, Dev policier sans droits", () -> {
            lireFichier();
            rcon("e2epolice libre");
            rcon("deop " + nom());
            rcon("tp " + nom() + " " + place(0.5, 0.5) + " 0 10");
        }, () -> ecoule() > 3 && !mc.player.hasPermissions(2), () -> "toujours operateur",
                () -> "Dev revenu sur la dalle");
        pas("police : le figurant revient menotte", E2ePolice::figurant, () -> {
            if (ecoule() < 2 || suspect() == null) {
                return false;
            }
            return conforme("e2epolice etat " + SUSPECT, Map.of("menotte", "true"))
                    && reel(lu, "compte") >= compte && reel(lu, "compte") - compte < 6000;
        }, () -> ecarts + " ; avant l'arret " + compte + " ms", () -> "apres la relance du serveur le figurant est"
                + " toujours menotte : " + compte + " ms avant l'arret, " + lu.get("compte") + " ms au retour");
        pas("police : le temps hors ligne ne compte pas", () -> {
            compte = (long) reel(lire("e2epolice etat " + SUSPECT), "compte");
            rcon("e2eaterre ranger");
        }, () -> ecoule() > 12, () -> "", () -> "figurant deconnecte douze secondes");
        pas("police : retour apres douze secondes", E2ePolice::figurant, () -> {
            if (ecoule() < 2 || suspect() == null) {
                return false;
            }
            return conforme("e2epolice etat " + SUSPECT, Map.of("menotte", "true"))
                    && reel(lu, "compte") >= compte && reel(lu, "compte") - compte < 6000;
        }, () -> ecarts + " ; avant " + compte + " ms", () -> "menotte, " + compte + " -> " + lu.get("compte")
                + " ms apres douze secondes hors ligne");
        pas("police : casier et journal relus", () -> dernierNs = 0, () -> conforme("e2epolice casier " + SUSPECT,
                Map.of("lignes", "[CUFF;ESCORT_START;ESCORT_END;SEARCH;CONFISCATE;POSTER_POST]"))
                && (int) reel(lire("e2epolice journal " + SUSPECT), "n") == lignesJournal, () -> ecarts
                + " ; journal " + lire("e2epolice journal " + SUSPECT), () -> "casier relu : " + lu.get("lignes")
                + " ; journal " + lignesJournal + " lignes, comme avant l'arret");
        relancerP2();
        relireP3("police P3 : apres la relance du serveur");
        relireP4("police P4 : apres la relance du serveur");
        relireP5("police P5 : apres la relance du serveur", true);
        solder("police relance");
        liberer("police relance");
    }

    /** Après un échec en cours d'étape : Dev rendu opérateur et à son rôle (la suite de l'essai en dépend). */
    static void rangerAvantArret(Minecraft minecraft) {
        if (origine == null || index >= PAS.size() || minecraft.player == null) {
            return;
        }
        mc = minecraft;
        mc.options.keyShift.setDown(false);
        rcon("op " + nom());
        rcon("e2epolice libre");
        rcon("e2eaterre ranger");
        rcon("role set " + nom() + " " + role);
        if (!seule) {
            rcon("gamerule naturalRegeneration " + regen);
            dalle("minecraft:air", 5);
        }
    }
}
