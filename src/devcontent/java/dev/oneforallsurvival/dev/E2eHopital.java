package dev.oneforallsurvival.dev;

import dev.oneforallsurvival.hospital.HospitalRegistry;
import dev.oneforallsurvival.hospital.client.ConsentScreen;
import dev.oneforallsurvival.hospital.xray.ClicheFrameEntity;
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
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * L'étape du lot M5 (tâche 11) sur le serveur dédié avec le pack : Dev, un vrai joueur sans droits, est refusé sur la
 * radiographie, le négatoscope, l'anesthésie, la centrifugeuse et le purificateur ; un médecin d'essai le radiographie,
 * pose le cliché, l'opère (courant coupé puis rétabli en plein geste) pendant qu'il accepte et dort sur son écran,
 * stérilise les instruments à l'autoclave alimenté par un vrai tuyau, lance la centrifugeuse ; le courant est coupé
 * traitement en cours. À la relance du serveur : coffret et salle, cliché au négatoscope et traitement intacts, qui
 * finit quand le courant revient.
 */
final class E2eHopital {

    private static final Logger LOG = LogManager.getLogger("oneforallsurvival-e2e");
    private static final String FICHIER = "e2e-hopital.txt";
    private static final int Y = 150;
    private static final Pattern CLE_VALEUR = Pattern.compile("(\\w+)=([^\\s]+)");

    private record Pas(String legende, Runnable action, BooleanSupplier pret, Supplier<String> echec,
            Supplier<String> succes, double delai) {}

    private static final List<Pas> PAS = new ArrayList<>();
    private static final List<String> CLES = new ArrayList<>();
    private static Minecraft mc;
    private static int index;
    private static boolean actionFaite;
    private static long debut;
    private static long derniereLecture;
    private static long lectureComparee;
    private static Map<String, String> lu = Map.of();
    private static BlockPos origine;
    private static BlockPos depart;
    private static BlockPos spawnAvant;
    private static String role = "ingenieur";
    private static String reponse = "";
    private static int progression;
    private static int faitesAvantCoupure;

    private E2eHopital() {}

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

    /** L'état de la salle, lu par la console au plus toutes les 700 ms. */
    private static Map<String, String> etat() {
        long maintenant = System.nanoTime();
        if (maintenant - derniereLecture > 700_000_000L) {
            derniereLecture = maintenant;
            lu = lire(E2eReseau.rcon("e2ehopital etat"));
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

    private static BlockPos p(BlockPos relatif) {
        return origine.offset(relatif);
    }

    private static void viser(Vec3 cible) {
        Vec3 d = cible.subtract(mc.player.getEyePosition());
        mc.player.setYRot((float) (Math.toDegrees(Math.atan2(d.z, d.x)) - 90.0));
        mc.player.setYHeadRot(mc.player.getYRot());
        mc.player.setXRot((float) -Math.toDegrees(Math.atan2(d.y, Math.sqrt(d.x * d.x + d.z * d.z))));
    }

    /** Placé par la console, devant le bloc (un bloc et demi au nord), les yeux dessus. */
    private static void devant(BlockPos relatif) {
        BlockPos b = p(relatif);
        rcon("tp " + nom() + " " + (b.getX() + 0.5) + " " + Y + " " + (b.getZ() - 1.3) + " 0 20");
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

    private static boolean tenirCliche() {
        for (int i = 0; i < 9; i++) {
            if (mc.player.getInventory().getItem(i).is(HospitalRegistry.CLICHE.get())) {
                mc.player.getInventory().selected = i;
                return true;
            }
        }
        return false;
    }

    private static ClicheFrameEntity cadre() {
        return mc.level.getEntitiesOfClass(ClicheFrameEntity.class,
                new AABB(p(HopitalScene.NEGATOSCOPE)).inflate(0.2)).stream().findFirst().orElse(null);
    }

    private static boolean refus() {
        return CLES.contains("message.oneforallsurvival.hospital.doctor_only");
    }

    /** Dev, sans droits, clique la station à main nue : refusé par le message, aucun écran. */
    private static void refuse(String nomStation, BlockPos relatif) {
        pas(15, "hôpital : Dev devant " + nomStation, () -> devant(relatif), () -> placeDevant(relatif) && ecoule() > 1.0,
                () -> "position " + mc.player.position(), null);
        pas(8, "hôpital : " + nomStation + " refusée à un citoyen", () -> {
            CLES.clear();
            tenirVide();
            clic(relatif);
        }, () -> refus() && ecoule() > 1.0 && mc.screen == null, () -> "messages " + CLES + ", écran " + mc.screen,
                () -> "citoyen refusé sur " + nomStation + " (message « réservé aux médecins », aucun écran)");
    }

    static void premierePhase() {
        PAS.clear();
        index = 0;
        actionFaite = false;
        pas(20, "hôpital : aire à l'écart", () -> {
            depart = mc.player.blockPosition();
            spawnAvant = mc.level.getSharedSpawnPos();
            role = lire(rcon("e2esoins parties " + nom())).getOrDefault("role", "ingenieur");
            origine = new BlockPos(depart.getX() - 180, Y, depart.getZ() + 180);
            mc.setScreen(null);
            rcon("gamemode spectator " + nom());
            rcon("tp " + nom() + " " + (origine.getX() + 0.5) + " " + (Y + 3) + " " + (origine.getZ() + 0.5) + " 0 20");
            rcon("e2ehopital origine " + origine.getX() + " " + origine.getY() + " " + origine.getZ());
        }, () -> ecoule() > 5 && mc.level.hasChunkAt(origine), () -> "chunks non chargés", null);
        pas(20, "hôpital : la salle, les vrais blocs d'Hospitals", () -> {
            reponse = rcon("e2ehopital scene");
            rcon("setworldspawn " + (origine.getX() + 2000) + " " + Y + " " + origine.getZ());
            rcon("gamemode survival " + nom());
            rcon("tp " + nom() + " " + (origine.getX() + 0.5) + " " + Y + " " + (origine.getZ() + 0.5) + " 0 10");
        }, () -> reponse.contains("scene=ok") && ecoule() > 2 && mc.player.onGround() && mc.player.getY() > Y - 0.5,
                () -> "réponse " + reponse + ", Dev " + mc.player.position(), null);
        pas(40, "hôpital : le fil de la source au coffret", () -> reponse = rcon("e2ehopital fil"),
                () -> entier("energie") >= 1000 && entier("salle") >= 5, () -> "état " + lu + ", " + reponse,
                () -> "le coffret s'alimente par un fil de Create Crafts & Additions (réserve " + lu.get("energie")
                        + " FE, salle " + lu.get("salle") + " blocs)");

        // Dev sans droits.
        pas(20, "hôpital : Dev désopé, citoyen, avec un cliché", () -> {
            rcon("e2esoins soigner " + nom());
            rcon("effect clear " + nom());
            rcon("role set " + nom() + " citoyen");
            rcon("give " + nom() + " oneforallsurvival:cliche 1");
            rcon("deop " + nom());
        }, () -> ecoule() > 2 && !mc.player.hasPermissions(2) && mc.player.getInventory().items.stream()
                .anyMatch(s -> s.is(HospitalRegistry.CLICHE.get())), () -> "Dev encore opérateur ou sans cliché", null);
        refuse("la machine de radiographie", HopitalScene.RADIO);
        refuse("la machine d'anesthésie", HopitalScene.ANESTHESIE);
        refuse("la centrifugeuse", HopitalScene.CENTRIFUGEUSE);
        refuse("le purificateur", HopitalScene.PURIFICATEUR);
        pas(15, "hôpital : Dev devant le négatoscope", () -> devant(HopitalScene.NEGATOSCOPE),
                () -> placeDevant(HopitalScene.NEGATOSCOPE) && ecoule() > 1.0, () -> "position " + mc.player.position(), null);
        pas(8, "hôpital : le négatoscope refusé à un citoyen", () -> {
            CLES.clear();
            tenirCliche();
            clic(HopitalScene.NEGATOSCOPE);
        }, () -> refus() && ecoule() > 1.0 && vaut("cliche", "false") && tenirCliche(),
                () -> "messages " + CLES + ", état " + lu, () -> "citoyen refusé au négatoscope, il garde son cliché");
        pas(10, "hôpital : retirer le cliché d'essai", () -> rcon("clear " + nom() + " oneforallsurvival:cliche"),
                () -> ecoule() > 1.0 && !tenirCliche(), () -> "cliché encore là", null);

        // Le médecin d'essai : radiographie et négatoscope.
        pas(20, "hôpital : Dev blessé devant le support, le médecin d'essai arrive", () -> {
            rcon("e2ehopital blesser " + nom());
            rcon("e2ehopital medecin");
            BlockPos s = p(HopitalScene.SUPPORT);
            rcon("tp " + nom() + " " + (s.getX() + 0.5) + " " + Y + " " + (s.getZ() - 0.5) + " 0 0");
        }, () -> ecoule() > 2 && mc.player.onGround(), () -> "Dev " + mc.player.position(), null);
        pas(10, "hôpital : la radiographie part", () -> {
            CLES.clear();
            reponse = rcon("e2ehopital radio");
        }, () -> reponse.contains("radio=STARTED") && CLES.contains("message.oneforallsurvival.xray.hold_still"),
                () -> "réponse " + reponse + ", messages " + CLES,
                () -> "radiographie lancée par le médecin, Dev prié de ne pas bouger");
        pas(15, "hôpital : le cliché est pris", () -> {},
                () -> CLES.contains("message.oneforallsurvival.xray.done_patient"), () -> "messages " + CLES,
                () -> "la pose finit, Dev l'apprend");
        pas(20, "hôpital : le cliché au négatoscope, allumé", () -> {
            reponse = rcon("e2ehopital cliche");
            devant(HopitalScene.NEGATOSCOPE);
        }, () -> reponse.contains("pose=DONE") && cadre() != null && cadre().isPowered() && vaut("allume", "true"),
                () -> reponse + ", cadre " + cadre() + ", état " + lu,
                () -> "Dev voit le cliché posé et allumé au négatoscope");

        // L'opération.
        pas(20, "hôpital : Dev s'allonge sur la table", () -> {
            tenirVide();
            BlockPos t = p(HopitalScene.TABLE);
            rcon("tp " + nom() + " " + (t.getX() + 0.5) + " " + Y + " " + (t.getZ() - 1.0) + " 0 40");
        }, () -> {
            if (ecoule() > 1.5 && !mc.player.hasEffect(HospitalRegistry.LYING.get()) && mc.player.tickCount % 20 == 0) {
                tenirVide();
                clic(HopitalScene.TABLE);
            }
            return mc.player.hasEffect(HospitalRegistry.LYING.get()) && mc.player.getPose() == Pose.SLEEPING;
        }, () -> "pose " + mc.player.getPose(), () -> "Dev allongé sur la table (pose couchée)");
        pas(15, "hôpital : la proposition d'opérer", () -> reponse = rcon("e2ehopital proposer " + nom()),
                () -> reponse.contains("offre=OFFERED") && mc.screen instanceof ConsentScreen && ecoule() > 1.5,
                () -> reponse + ", écran " + mc.screen, () -> "Dev reçoit le consentement à l'écran");
        pas(10, "hôpital : Dev accepte d'un clic", () -> {
            var b = ((ConsentScreen) mc.screen).layout().accept();
            mc.screen.mouseClicked(b.x() + b.w() / 2.0, b.y() + b.h() / 2.0, 0);
        }, () -> mc.player.hasEffect(HospitalRegistry.ANAESTHETISED.get()) && mc.screen == null,
                () -> "effets " + mc.player.getActiveEffects(), () -> "Dev endormi, consentement fermé");
        pas(10, "hôpital : premier instrument", () -> reponse = rcon("e2ehopital instrument"),
                () -> "1".equals(lire(reponse).get("faites")), () -> reponse, () -> "première étape faite : " + reponse);
        pas(15, "hôpital : courant coupé en pleine opération", () -> rcon("e2ehopital couper"),
                () -> vaut("alim", "false") && ecoule() > 2, () -> "état " + lu, null);
        pas(10, "hôpital : sans courant, l'instrument n'avance rien", () -> {
            faitesAvantCoupure = 1;
            reponse = rcon("e2ehopital instrument");
        }, () -> ("" + faitesAvantCoupure).equals(lire(reponse).get("faites"))
                && mc.player.hasEffect(HospitalRegistry.ANAESTHETISED.get()), () -> reponse,
                () -> "opération suspendue sans courant : " + reponse);
        pas(30, "hôpital : courant rétabli", () -> rcon("e2ehopital retablir"),
                () -> vaut("alim", "true") && ecoule() > 2, () -> "état " + lu, () -> "le courant revient par le fil");
        pas(40, "hôpital : les instruments jusqu'au bout", () -> {}, () -> {
            if (mc.player.hasEffect(HospitalRegistry.ANAESTHETISED.get()) && System.nanoTime() - derniereLecture > 700_000_000L) {
                derniereLecture = System.nanoTime();
                reponse = rcon("e2ehopital instrument");
            }
            return !mc.player.hasEffect(HospitalRegistry.ANAESTHETISED.get()) && ecoule() > 2;
        }, () -> reponse, () -> "Dev se réveille : l'opération est finie");
        pas(10, "hôpital : le saignement interne est traité", () -> reponse = rcon("e2ehopital blessures " + nom()),
                () -> reponse.contains("blessures=0"), () -> reponse, () -> "plus aucune blessure : " + reponse);

        // L'autoclave, puis la centrifugeuse laissée en cours sans courant.
        pas(15, "hôpital : instruments sales à l'autoclave", () -> reponse = rcon("e2ehopital steriliser"),
                () -> !lire(reponse).getOrDefault("mis", "0").equals("0"), () -> reponse,
                () -> "le médecin met les instruments sales à l'autoclave : " + reponse);
        pas(90, "hôpital : l'eau par le tuyau de Create", () -> reponse = rcon("e2ehopital eau"),
                () -> entier("eau") >= 250, () -> "état " + lu + ", " + reponse,
                () -> "l'eau potable arrive à l'autoclave par le tuyau (cuve " + lu.get("eau") + " mB)");
        pas(90, "hôpital : cycle de stérilisation", () -> {}, () -> entier("sales") == 0, () -> "état " + lu,
                () -> "instruments stériles après un cycle");
        pas(15, "hôpital : centrifugeuse lancée par le médecin", () -> reponse = rcon("e2ehopital centrifuger"),
                () -> reponse.contains("lance=STARTED") && vaut("tourne", "true"), () -> reponse + ", état " + lu,
                () -> "centrifugeuse en marche");
        pas(20, "hôpital : courant coupé, traitement en cours", () -> {}, () -> ecoule() > 6
                && progressionLue() > 0, () -> "état " + lu, null);
        pas(10, "hôpital : la coupure fige le traitement", () -> rcon("e2ehopital couper"), () -> {
            if (ecoule() < 2) {
                return false;
            }
            int maintenant = progressionLue();
            // La réponse est gardée 700 ms : la même lue deux fois ne prouve pas que le traitement est figé.
            if (derniereLecture == lectureComparee) {
                return false;
            }
            lectureComparee = derniereLecture;
            if (progression != maintenant) {
                progression = maintenant;
                return false;
            }
            return maintenant > 0 && vaut("tourne", "true");
        }, () -> "état " + lu, () -> "traitement figé à " + progression + " ticks, sans courant");
        pas(20, "hôpital : ranger avant l'arrêt", () -> {
            rcon("e2ehopital partir");
            ecrireFichier();
            ranger();
        }, () -> ecoule() > 2 && mc.player.hasPermissions(2), () -> "Dev pas réopéré", () -> "Dev rendu à son rôle");
    }

    private static int progressionLue() {
        String v = etat().get("centri");
        return v == null ? -1 : Integer.parseInt(v.substring(0, v.indexOf('/')));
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
        rcon("e2ehopital partir");
        ranger();
    }

    private static Path fichier() {
        return mc.gameDirectory.toPath().resolve(FICHIER);
    }

    private static void ecrireFichier() {
        try {
            Files.writeString(fichier(), origine.getX() + " " + origine.getY() + " " + origine.getZ() + "\n" + progression,
                    StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    static void relance() {
        PAS.clear();
        index = 0;
        actionFaite = false;
        pas(30, "hôpital : relance, retour dans la salle", () -> {
            try {
                List<String> l = Files.readAllLines(fichier(), StandardCharsets.UTF_8);
                String[] o = l.get(0).split(" ");
                origine = new BlockPos(Integer.parseInt(o[0]), Integer.parseInt(o[1]), Integer.parseInt(o[2]));
                progression = Integer.parseInt(l.get(1));
            } catch (IOException e) {
                throw new IllegalStateException(FICHIER + " illisible : le premier passage n'a pas été joué", e);
            }
            depart = mc.player.blockPosition();
            spawnAvant = mc.level.getSharedSpawnPos();
            role = lire(rcon("e2esoins parties " + nom())).getOrDefault("role", "ingenieur");
            rcon("gamemode spectator " + nom());
            rcon("tp " + nom() + " " + (origine.getX() + 0.5) + " " + (Y + 2.5) + " " + (origine.getZ() - 0.5) + " 0 25");
            rcon("e2ehopital origine " + origine.getX() + " " + origine.getY() + " " + origine.getZ());
        }, () -> ecoule() > 6 && mc.level.hasChunkAt(origine) && entier("salle") >= 5,
                () -> "état " + lu, () -> "après la relance, le coffret sert toujours sa salle (" + lu.get("salle") + " blocs)");
        // Au démarrage le coffret n'a encore reçu aucune charge (elles valent au tick suivant) : le reste de sa réserve
        // peut lui faire alimenter la centrifugeuse quelques ticks de plus (3 relevés à l'essai du 15/12, serveur chargé), pas davantage.
        pas(15, "hôpital : relance, cliché et traitement intacts", () -> {},
                () -> vaut("cliche", "true") && cadre() != null && progressionLue() >= progression
                        && progressionLue() <= progression + 5 && vaut("tourne", "true") && vaut("alim", "false"),
                () -> "état " + lu + ", traitement attendu à " + progression,
                () -> "cliché toujours au négatoscope et traitement figé à " + progressionLue() + " ticks (" + progression
                        + " avant l'arrêt)");
        pas(60, "hôpital : relance, le courant revient", () -> rcon("e2ehopital retablir"),
                () -> vaut("tourne", "false") && vaut("sorties", "true") && cadre() != null && cadre().isPowered(),
                () -> "état " + lu + ", cadre " + cadre(),
                () -> "le courant revient : le traitement finit, le résultat est dans les cases, le cliché se rallume");
        pas(20, "hôpital : ranger", () -> {
            rcon("gamemode survival " + nom());
            rcon("tp " + nom() + " " + (depart.getX() + 0.5) + " " + depart.getY() + " " + (depart.getZ() + 0.5));
        }, () -> ecoule() > 1, () -> "", null);
    }
}
