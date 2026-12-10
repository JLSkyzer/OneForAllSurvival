package dev.oneforallsurvival.dev;

import dev.oneforallsurvival.police.PoliceRegistry;
import dev.oneforallsurvival.police.SearchMenu;
import dev.oneforallsurvival.police.SearchService;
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
 */
final class E2ePolice {

    private static final Logger LOG = LogManager.getLogger("oneforallsurvival-e2e");
    private static final String FICHIER = "e2e-police.txt";
    private static final String SUSPECT = "Suspect";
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
                    + origine.getY() + "\nz=" + origine.getZ() + "\ncompte=" + compte + "\njournal=" + lignesJournal + "\n",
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

        if (etapeSeule) {
            pas("police : le figurant menotte quitte avant l'arret", () -> {
                compte = (long) reel(lire("e2epolice etat " + SUSPECT), "compte");
                lignesJournal = (int) reel(lire("e2epolice journal " + SUSPECT), "n");
                ecrireFichier();
                rcon("e2eaterre ranger");
                rcon("e2epolice avec-paie");
                rcon("op " + nom());
            }, () -> ecoule() > 1 && mc.player.hasPermissions(2) && suspect() == null, () -> "op "
                    + mc.player.hasPermissions(2), () -> "le figurant, menotte depuis " + compte
                    + " ms, est parti ; journal " + lignesJournal + " lignes ; Dev operateur pour l'arret");
            return;
        }
        liberer("police");
    }

    /** Dev libère le figurant à la clé, puis tout est rendu : rôle, droits, objets, dalle. */
    private static void liberer(String prefixe) {
        pas(prefixe + " : cle en main", () -> {
            tenir(PoliceRegistry.HANDCUFFS_KEY.get());
            regarder();
        }, () -> {
            regarder();
            return ecoule() > 1;
        }, () -> "", () -> "Dev vise le figurant avec la cle");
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
                Map.of("lignes", "[CUFF;ESCORT_START;ESCORT_END;SEARCH;CONFISCATE]"))
                && (int) reel(lire("e2epolice journal " + SUSPECT), "n") == lignesJournal, () -> ecarts
                + " ; journal " + lire("e2epolice journal " + SUSPECT), () -> "casier relu : " + lu.get("lignes")
                + " ; journal " + lignesJournal + " lignes, comme avant l'arret");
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
