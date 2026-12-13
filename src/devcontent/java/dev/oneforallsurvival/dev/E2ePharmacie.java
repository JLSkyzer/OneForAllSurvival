package dev.oneforallsurvival.dev;

import dev.oneforallsurvival.bench.BenchNetwork;
import dev.oneforallsurvival.hospital.HospitalPackets;
import dev.oneforallsurvival.hospital.HospitalRegistry;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * L'étape du lot M6 (tâche 11) sur le serveur dédié avec le pack : Dev, un vrai joueur sans droits, s'allonge sur le lit
 * d'hôpital et se repose, le moniteur et la perfusion posée par un médecin d'essai l'aident, la coupure les retire sans
 * arrêter le repos ; il ne peut rien produire (clic refusé, paquet forgé sans effet) ; le médecin d'essai conduit la
 * chaîne complète jusqu'au flacon. À la relance du serveur : perche, kit entamé et contenus des machines intacts.
 */
final class E2ePharmacie {

    private static final Logger LOG = LogManager.getLogger("oneforallsurvival-e2e");
    private static final String FICHIER = "e2e-pharmacie.txt";
    private static final int Y = 150;
    private static final Pattern CLE_VALEUR = Pattern.compile("(\\w+)=([^\\s]+)");
    private static final String[] MACHINES = {"balance", "isolateur", "gelules", "embouteilleuse"};

    private record Pas(String legende, Runnable action, BooleanSupplier pret, Supplier<String> echec,
            Supplier<String> succes, double delai) {}

    private static final List<Pas> PAS = new ArrayList<>();
    private static final List<String> CLES = new ArrayList<>();
    private static Minecraft mc;
    private static int index;
    private static boolean actionFaite;
    private static long debut;
    private static long derniereLecture;
    private static Map<String, String> lu = Map.of();
    private static BlockPos origine;
    private static BlockPos depart;
    private static BlockPos spawnAvant;
    private static String role = "ingenieur";
    private static String reponse = "";
    private static double vieAvant;
    private static final Map<String, String> RESTE = new LinkedHashMap<>();

    private E2ePharmacie() {}

    static String legende() {
        return index < PAS.size() ? PAS.get(index).legende() : "Fin de l'étape";
    }

    static void recevoir(Component message) {
        if (message.getContents() instanceof TranslatableContents t) {
            CLES.add(t.getKey());
        }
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
        String r = E2eReseau.rcon(commande);
        LOG.info("[e2e] rcon : {} -> {}", commande, r);
        return r;
    }

    private static String nom() {
        return mc.player.getGameProfile().getName();
    }

    private static Map<String, String> lire(String texte) {
        Map<String, String> out = new LinkedHashMap<>();
        Matcher m = CLE_VALEUR.matcher(texte);
        while (m.find()) {
            out.put(m.group(1), m.group(2));
        }
        return out;
    }

    /** L'état de la chambre, lu par la console au plus toutes les 700 ms. */
    private static Map<String, String> etat() {
        long maintenant = System.nanoTime();
        if (maintenant - derniereLecture > 700_000_000L) {
            derniereLecture = maintenant;
            lu = lire(E2eReseau.rcon("e2epharmacie etat"));
        }
        return lu;
    }

    private static boolean vaut(String cle, String valeur) {
        return valeur.equals(etat().get(cle));
    }

    private static int entier(String cle) {
        String v = etat().get(cle);
        return v == null ? -1 : Integer.parseInt(v);
    }

    /** Ce que porte la dernière case (la sortie) de cette machine, en nombre ; 0 quand elle est vide ou illisible. */
    private static int sortie(String machine) {
        String v = etat().get(machine);
        if (v == null) {
            return 0;
        }
        // La case du produit : la première après les entrées (la balance rend ses récipients dans la suivante).
        String[] cases = v.split("\\+", -1);
        int produit = machine.equals("balance") ? 3 : machine.equals("embouteilleuse") ? 2 : 1;
        String derniere = produit < cases.length ? cases[produit] : "";
        int x = derniere.lastIndexOf('x');
        if (x < 0) {
            return 0;
        }
        String n = derniere.substring(x + 1);
        int fin = n.indexOf('~');
        return Integer.parseInt(fin < 0 ? n : n.substring(0, fin));
    }

    private static double vie() {
        return Double.parseDouble(lire(rcon("e2epharmacie vie " + nom())).getOrDefault("vie", "-1"));
    }

    private static BlockPos p(BlockPos relatif) {
        return origine.offset(relatif);
    }

    private static void viser(Vec3 cible) {
        Vec3 d = cible.subtract(mc.player.getEyePosition());
        mc.player.setYRot((float) (Math.toDegrees(Math.atan2(d.z, d.x)) - 90.0));
        mc.player.setYHeadRot(mc.player.getYRot());
        mc.player.setXRot((float) -Math.toDegrees(Math.atan2(d.y, Math.sqrt(d.x * d.x + d.z * d.z))));
    }

    private static void devant(BlockPos relatif) {
        BlockPos b = p(relatif);
        rcon("tp " + nom() + " " + (b.getX() + 0.5) + " " + Y + " " + (b.getZ() - 1.3) + " 0 30");
    }

    private static boolean placeDevant(BlockPos relatif) {
        BlockPos b = p(relatif);
        return Math.abs(mc.player.getX() - (b.getX() + 0.5)) < 0.3 && Math.abs(mc.player.getZ() - (b.getZ() - 1.3)) < 0.3
                && mc.player.onGround();
    }

    private static void clic(BlockPos relatif) {
        BlockPos b = p(relatif);
        viser(Vec3.atCenterOf(b));
        var res = mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(b), Direction.NORTH, b, false));
        LOG.info("[e2e] clic droit en {}, main {} : {}", b, mc.player.getMainHandItem(), res);
    }

    private static void tenirVide() {
        for (int i = 8; i >= 0; i--) {
            if (mc.player.getInventory().getItem(i).isEmpty()) {
                mc.player.getInventory().selected = i;
                return;
            }
        }
    }

    private static boolean aBonus() {
        return mc.player.hasEffect(HospitalRegistry.MONITORED.get()) && mc.player.hasEffect(HospitalRegistry.PERFUSED.get());
    }

    private static boolean sansBonus() {
        return !mc.player.hasEffect(HospitalRegistry.MONITORED.get())
                && !mc.player.hasEffect(HospitalRegistry.PERFUSED.get());
    }

    private static void refuse(String nomStation, BlockPos relatif) {
        pas(15, "pharmacie : Dev devant " + nomStation, () -> devant(relatif),
                () -> placeDevant(relatif) && ecoule() > 1.0, () -> "position " + mc.player.position(), null);
        pas(8, "pharmacie : " + nomStation + " refusée à un citoyen", () -> {
            CLES.clear();
            tenirVide();
            clic(relatif);
        }, () -> CLES.contains("message.oneforallsurvival.hospital.doctor_only") && ecoule() > 1.0 && mc.screen == null,
                () -> "messages " + CLES + ", écran " + mc.screen,
                () -> "citoyen refusé sur " + nomStation + " (message « réservé aux médecins », aucun écran)");
    }

    /** Le médecin d'essai lance la machine ; on attend sa sortie à {@code attendu}. */
    private static void produire(String machine, int attendu, double delai) {
        pas(10, "pharmacie : le médecin lance " + machine, () -> reponse = rcon("e2epharmacie lancer " + machine),
                () -> reponse.contains("lance=true"), () -> reponse + ", état " + lu, null);
        pas(delai, "pharmacie : " + machine + " produit " + attendu, () -> {},
                () -> sortie(machine) >= attendu && vaut(machine + "Tourne", "false"), () -> "état " + lu,
                () -> machine + " : " + lu.get(machine));
    }

    static void premierePhase() {
        PAS.clear();
        index = 0;
        actionFaite = false;
        pas(20, "pharmacie : aire à l'écart", () -> {
            depart = mc.player.blockPosition();
            spawnAvant = mc.level.getSharedSpawnPos();
            role = lire(rcon("e2esoins parties " + nom())).getOrDefault("role", "ingenieur");
            origine = new BlockPos(depart.getX() + 180, Y, depart.getZ() - 180);
            mc.setScreen(null);
            rcon("gamemode spectator " + nom());
            rcon("tp " + nom() + " " + (origine.getX() + 0.5) + " " + (Y + 3) + " " + (origine.getZ() + 0.5) + " 0 20");
            rcon("e2epharmacie origine " + origine.getX() + " " + origine.getY() + " " + origine.getZ());
        }, () -> ecoule() > 5 && mc.level.hasChunkAt(origine), () -> "chunks non chargés", null);
        pas(20, "pharmacie : la chambre et la pharmacie, les vrais blocs d'Hospitals", () -> {
            reponse = rcon("e2epharmacie scene");
            rcon("setworldspawn " + (origine.getX() + 2000) + " " + Y + " " + origine.getZ());
            rcon("gamemode survival " + nom());
            rcon("tp " + nom() + " " + (origine.getX() + 0.5) + " " + Y + " " + (origine.getZ() - 1.5) + " 0 10");
        }, () -> reponse.contains("scene=ok") && ecoule() > 2 && mc.player.onGround() && mc.player.getY() > Y - 0.5,
                () -> "réponse " + reponse + ", Dev " + mc.player.position(), null);
        pas(40, "pharmacie : le fil de la source au coffret", () -> reponse = rcon("e2epharmacie fil"),
                () -> entier("energie") >= 1000 && entier("salle") >= 6, () -> "état " + lu + ", " + reponse,
                () -> "le coffret sert la chambre et la pharmacie par son fil (salle " + lu.get("salle") + " blocs)");
        pas(20, "pharmacie : Dev désopé, citoyen, mains vides", () -> {
            rcon("e2esoins soigner " + nom());
            rcon("effect clear " + nom());
            rcon("role set " + nom() + " citoyen");
            rcon("e2epharmacie medecin");
            rcon("deop " + nom());
        }, () -> ecoule() > 2 && !mc.player.hasPermissions(2), () -> "Dev encore opérateur", null);

        refuse("la balance", SejourScene.BALANCE);
        pas(20, "pharmacie : la balance garnie par le médecin, Dev devant", () -> {
            rcon("e2epharmacie garnir balance");
            devant(SejourScene.BALANCE);
        }, () -> placeDevant(SejourScene.BALANCE) && ecoule() > 1.5 && !vaut("balance", "-+-+-+-+-"),
                () -> "état " + lu, null);
        pas(10, "pharmacie : un paquet « Lancer » forgé par Dev n'a aucun effet", () -> BenchNetwork.CHANNEL.sendToServer(
                new HospitalPackets.Action(p(SejourScene.BALANCE), HospitalPackets.ACTION_START)),
                () -> ecoule() > 2 && vaut("balanceTourne", "false") && sortie("balance") == 0, () -> "état " + lu,
                () -> "Dev ne peut rien produire : paquet forgé sans effet");

        // Le repos : Dev blessé, couché d'un vrai clic ; perfusion du médecin ; coupure.
        pas(20, "pharmacie : Dev blessé, devant le lit", () -> {
            rcon("e2epharmacie blesser " + nom());
            devant(SejourScene.LIT);
        }, () -> placeDevant(SejourScene.LIT) && ecoule() > 1.5, () -> "position " + mc.player.position(), null);
        pas(15, "pharmacie : Dev s'allonge d'un clic", () -> {
            tenirVide();
            clic(SejourScene.LIT);
        }, () -> mc.player.hasEffect(HospitalRegistry.LYING.get()) && mc.player.getPose() == Pose.SLEEPING
                && vaut("lit", nom()), () -> "pose " + mc.player.getPose() + ", état " + lu,
                () -> "Dev, sans droits, se repose sur le lit");
        pas(15, "pharmacie : le médecin pose la perfusion", () -> {
            CLES.clear();
            reponse = rcon("e2epharmacie perfuser");
        }, () -> entier("goutte") > 0 && aBonus() && CLES.contains("message.oneforallsurvival.bed.boost.both"),
                () -> reponse + ", état " + lu + ", messages " + CLES,
                () -> "moniteur et perfusion : repos accéléré, annoncé au patient");
        pas(5, "pharmacie : la vie au repos", () -> vieAvant = vie(), () -> true, () -> "", null);
        pas(80, "pharmacie : Dev guérit au lit", () -> {}, () -> ecoule() > 8 && vie() > vieAvant,
                () -> "vie " + vieAvant + " puis " + vie(), () -> "la vie remonte au lit (" + vieAvant + " puis plus)");
        pas(15, "pharmacie : courant coupé", () -> {
            CLES.clear();
            rcon("e2epharmacie couper");
        }, () -> sansBonus() && CLES.contains("message.oneforallsurvival.bed.boost.none") && vaut("alim", "false"),
                () -> "effets " + mc.player.getActiveEffects() + ", messages " + CLES + ", état " + lu,
                () -> "coupure : les bonus s'arrêtent et le patient l'apprend");
        // Le repos rend un point par partie et par minute : plus d'une minute d'attente possible.
        pas(80, "pharmacie : sans courant, le repos continue", () -> vieAvant = vie(),
                () -> ecoule() > 10 && vie() > vieAvant && mc.player.hasEffect(HospitalRegistry.LYING.get()),
                () -> "vie " + vieAvant + " puis " + vie(), () -> "le repos ordinaire continue sans courant");
        pas(30, "pharmacie : courant rétabli", () -> rcon("e2epharmacie retablir"),
                () -> vaut("alim", "true") && aBonus(), () -> "état " + lu + ", effets " + mc.player.getActiveEffects(),
                () -> "le courant revient : les bonus aussi");

        // La chaîne complète par le médecin, Dev restant couché.
        produire("balance", 1, 20);
        produire("balance", 2, 20);
        pas(10, "pharmacie : les préparations reprises", () -> reponse = rcon("e2epharmacie reprendre balance"),
                () -> reponse.contains("x2"), () -> reponse, null);
        produire("isolateur", 1, 40);
        produire("isolateur", 2, 40);
        pas(10, "pharmacie : les substances reprises", () -> reponse = rcon("e2epharmacie reprendre isolateur"),
                () -> reponse.contains("x2"), () -> reponse, null);
        pas(10, "pharmacie : la pilule choisie", () -> {
            rcon("e2epharmacie garnir gelules");
            reponse = rcon("e2epharmacie choisir 0");
        }, () -> reponse.contains("choisi=true"), () -> reponse + ", état " + lu, null);
        produire("gelules", 8, 35);
        produire("gelules", 16, 35);
        pas(10, "pharmacie : les pilules reprises", () -> reponse = rcon("e2epharmacie reprendre gelules"),
                () -> reponse.contains("x16"), () -> reponse, null);
        produire("embouteilleuse", 1, 30);

        pas(15, "pharmacie : Dev se relève", () -> mc.options.keyShift.setDown(true),
                () -> !mc.player.hasEffect(HospitalRegistry.LYING.get()) && vaut("lit", "-"), () -> "état " + lu,
                () -> "Dev se relève en s'accroupissant");
        pas(5, "pharmacie : accroupi relâché", () -> mc.options.keyShift.setDown(false), () -> ecoule() > 1.0, () -> "", null);
        refuse("l'embouteilleuse", SejourScene.EMBOUTEILLEUSE);

        pas(10, "pharmacie : la balance garnie, sans lancer, avant l'arrêt", () -> {
            rcon("e2epharmacie reste");
            reponse = rcon("e2epharmacie garnir balance");
            derniereLecture = 0;
        }, () -> String.valueOf(etat().get("balance")).contains("dandelion"), () -> reponse + ", état " + lu,
                () -> "des ingrédients restent dans la balance");

        pas(20, "pharmacie : noter ce qui reste, ranger avant l'arrêt", () -> {
            rcon("e2epharmacie partir");
            derniereLecture = 0;
            RESTE.clear();
            for (String cle : new String[] {"goutte", "balance", "isolateur", "gelules", "embouteilleuse"}) {
                RESTE.put(cle, etat().get(cle));
            }
            ecrireFichier();
            ranger();
        }, () -> ecoule() > 2 && mc.player.hasPermissions(2), () -> "Dev pas réopéré",
                () -> "Dev rendu à son rôle ; restent " + RESTE);
    }

    /** Dev revient à son rôle, opérateur, au point de départ ; le monde retrouve son point d'apparition. */
    private static void ranger() {
        rcon("op " + nom());
        rcon("e2esoins soigner " + nom());
        rcon("effect clear " + nom());
        rcon("role set " + nom() + " " + role);
        rcon("setworldspawn " + spawnAvant.getX() + " " + spawnAvant.getY() + " " + spawnAvant.getZ());
        rcon("tp " + nom() + " " + (depart.getX() + 0.5) + " " + depart.getY() + " " + (depart.getZ() + 0.5));
        rcon("gamemode survival " + nom());
    }

    static void rangerAvantArret(Minecraft minecraft) {
        if (origine == null || depart == null || index >= PAS.size() || minecraft.player == null) {
            return;
        }
        mc = minecraft;
        mc.options.keyShift.setDown(false);
        rcon("e2epharmacie partir");
        ranger();
    }

    private static Path fichier() {
        return mc.gameDirectory.toPath().resolve(FICHIER);
    }

    private static void ecrireFichier() {
        StringBuilder s = new StringBuilder(origine.getX() + " " + origine.getY() + " " + origine.getZ());
        RESTE.forEach((cle, valeur) -> s.append('\n').append(cle).append('=').append(valeur));
        try {
            Files.writeString(fichier(), s.toString(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Une machine vidée n'est pas gardée au coffret : « ? » après la relance vaut des cases toutes vides. */
    private static boolean pareil(String avant, String apres) {
        return avant.equals(apres) || "?".equals(apres) && avant.replace("+", "").replace("-", "").isEmpty();
    }

    static void relance() {
        PAS.clear();
        index = 0;
        actionFaite = false;
        pas(30, "pharmacie : relance, retour dans la chambre", () -> {
            try {
                List<String> l = Files.readAllLines(fichier(), StandardCharsets.UTF_8);
                String[] o = l.get(0).split(" ");
                origine = new BlockPos(Integer.parseInt(o[0]), Integer.parseInt(o[1]), Integer.parseInt(o[2]));
                RESTE.clear();
                for (String ligne : l.subList(1, l.size())) {
                    int egal = ligne.indexOf('=');
                    RESTE.put(ligne.substring(0, egal), ligne.substring(egal + 1));
                }
            } catch (IOException e) {
                throw new IllegalStateException(FICHIER + " illisible : le premier passage n'a pas été joué", e);
            }
            depart = mc.player.blockPosition();
            spawnAvant = mc.level.getSharedSpawnPos();
            role = lire(rcon("e2esoins parties " + nom())).getOrDefault("role", "ingenieur");
            rcon("gamemode spectator " + nom());
            rcon("tp " + nom() + " " + (origine.getX() + 0.5) + " " + (Y + 2.5) + " " + (origine.getZ() - 1.5) + " 0 25");
            rcon("e2epharmacie origine " + origine.getX() + " " + origine.getY() + " " + origine.getZ());
        }, () -> ecoule() > 6 && mc.level.hasChunkAt(origine) && entier("salle") >= 6, () -> "état " + lu,
                () -> "après la relance, le coffret sert toujours la chambre et la pharmacie (" + lu.get("salle") + " blocs)");
        pas(15, "pharmacie : relance, perche et contenus intacts", () -> {},
                () -> RESTE.entrySet().stream().allMatch(e -> pareil(e.getValue(), etat().get(e.getKey()))),
                () -> "avant l'arrêt " + RESTE + ", après " + lu,
                () -> "kit entamé (" + lu.get("goutte") + " ticks) et contenus des quatre machines identiques : " + RESTE);
        pas(20, "pharmacie : ranger", () -> {
            rcon("gamemode survival " + nom());
            rcon("tp " + nom() + " " + (depart.getX() + 0.5) + " " + depart.getY() + " " + (depart.getZ() + 0.5));
        }, () -> ecoule() > 1, () -> "", null);
    }
}
