package dev.oneforallsurvival.dev;

import dev.oneforallsurvival.bench.client.BenchClientState;
import dev.oneforallsurvival.bench.client.BenchScreen;
import dev.oneforallsurvival.medical.MedicalRegistry;
import dev.oneforallsurvival.medical.WoundSigns;
import dev.oneforallsurvival.medical.client.CareScreen;
import ichttt.mods.firstaid.api.enums.EnumPlayerPart;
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
import java.util.stream.Collectors;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.phys.Vec3;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * L'étape du lot M4 (tâche 9) sur le serveur dédié avec le pack : Dev, un vrai joueur sans droits, saigne, a une jambe
 * cassée et un bras infecté ; son écran de soin le montre (jamais l'infection) ; il se déconnecte et les retrouve ;
 * médecin, il commande le plâtre et des pilules à la paillasse ; aucune de ces recettes n'est à la table ; il avale un
 * vrai paracétamol d'Hospitals, dont l'infobulle dit la famille et qui ne fait que ce que le mod définit ; rien ne le
 * tue. Étape seule ({@code E2E_BLESSURES_SEULE}) : il finit le premier passage blessé, et la relance du serveur les
 * retrouve.
 */
final class E2eBlessures {

    private static final Logger LOG = LogManager.getLogger("oneforallsurvival-e2e");
    private static final String FICHIER = "e2e-blessures.txt";
    private static final String BANDAGE = "oneforallsurvival:makeshift_bandage";
    private static final String PLATRE = "oneforallsurvival:medical_cast";
    private static final String PARACETAMOL = "hospitals:pill_1";
    private static final String ANTIBIOTIQUE = "hospitals:pill_11";
    private static final int Y_DALLE = 200;
    private static final Pattern CLE_VALEUR = Pattern.compile("(\\w+)=([^\\s]+)");

    private record Pas(String legende, Runnable action, BooleanSupplier pret, Supplier<String> echec,
            Supplier<String> succes, double delai) {}

    private static final List<Pas> PAS = new ArrayList<>();
    private static Minecraft mc;
    private static int index;
    private static boolean actionFaite;
    private static long debut;
    private static long derniereLecture;
    private static Map<String, String> lu = Map.of();
    private static BlockPos origine;
    private static String role = "ingenieur";
    private static String regen = "true";
    private static String blessures = "";
    private static boolean seule;

    private E2eBlessures() {}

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

    /** Les blessures de Dev lues par la console, au plus une fois par seconde. */
    private static Map<String, String> etat() {
        long maintenant = System.nanoTime();
        if (maintenant - derniereLecture > 1_000_000_000L) {
            derniereLecture = maintenant;
            lu = lire(rcon("e2eblessures etat " + nom()));
        }
        return lu;
    }

    private static boolean iconesVues() {
        return mc.player != null && mc.player.hasEffect(MedicalRegistry.BLEEDING.get())
                && mc.player.hasEffect(MedicalRegistry.FRACTURE.get())
                && mc.player.hasEffect(MedicalRegistry.INFECTED.get());
    }

    private static boolean tenir(String objet) {
        for (int i = 0; i < 9; i++) {
            if (BuiltInRegistries.ITEM.getKey(mc.player.getInventory().getItem(i).getItem()).toString().equals(objet)) {
                mc.player.getInventory().selected = i;
                return true;
            }
        }
        return false;
    }

    private static void clicDroit() {
        try {
            java.lang.reflect.Method m = Minecraft.class.getDeclaredMethod("startUseItem");
            m.setAccessible(true);
            m.invoke(mc);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private static void viser(Vec3 cible) {
        Vec3 d = cible.subtract(mc.player.getEyePosition());
        float lacet = (float) (Math.toDegrees(Math.atan2(d.z, d.x)) - 90.0);
        mc.player.setYRot(lacet);
        mc.player.setYHeadRot(lacet);
        mc.player.setXRot((float) -Math.toDegrees(Math.atan2(d.y, Math.sqrt(d.x * d.x + d.z * d.z))));
    }

    private static Map<String, String> atelier(String resultat) {
        return lire(rcon("e2epaillasse atelier " + nom() + " " + resultat));
    }

    private static int total(String resultat) {
        return Integer.parseInt(atelier(resultat).getOrDefault("doctor_total", "-1"));
    }

    private static void commander(String resultat) {
        int[] avant = new int[1];
        int[] parFois = {1};
        pas(15, "blessures : provisions de " + resultat, () -> {
            parFois[0] = Integer.parseInt(lire(rcon("e2epaillasse provisions " + nom() + " 1 " + resultat))
                    .getOrDefault("parFois", "1"));
            avant[0] = total(resultat);
        }, () -> ecoule() > 1.5, () -> "", null);
        pas(10, "blessures : choisir " + resultat, () -> {
            BenchScreen e = (BenchScreen) mc.screen;
            e.selectById(BenchClientState.catalog().stream()
                    .filter(r -> BuiltInRegistries.ITEM.getKey(r.result().getItem()).toString().equals(resultat))
                    .findFirst().orElseThrow().id());
            e.setQuantity(1);
        }, () -> ecoule() > 1.0, () -> "", null);
        pas(20, "blessures : fabriquer " + resultat, () -> {
            int[] p = ((BenchScreen) mc.screen).hoverPoint("crafter");
            mc.screen.mouseClicked(p[0], p[1], 0);
        }, () -> ecoule() > 1.0 && total(resultat) - avant[0] == parFois[0], () -> "atelier " + atelier(resultat),
                () -> resultat + " commandé à la paillasse du médecin par le bouton de l'écran");
    }

    // ================================================================================================
    // Premier passage
    // ================================================================================================

    static void premierePhase(boolean etapeSeule) {
        PAS.clear();
        index = 0;
        actionFaite = false;
        seule = etapeSeule;
        pas(20, "blessures : Dev desope, citoyen, au calme", () -> {
            origine = mc.player.blockPosition();
            role = lire(rcon("e2esoins parties " + nom())).getOrDefault("role", "ingenieur");
            Matcher m = Pattern.compile("(true|false)\\s*$").matcher(rcon("gamerule naturalRegeneration"));
            regen = m.find() ? m.group(1) : "true";
            int x = origine.getX();
            int z = origine.getZ();
            rcon("gamemode spectator " + nom());
            rcon("tp " + nom() + " " + (x + 0.5) + " " + (Y_DALLE + 1) + " " + (z + 0.5) + " 0 10");
            rcon("fill " + (x - 4) + " " + Y_DALLE + " " + (z - 4) + " " + (x + 4) + " " + Y_DALLE + " " + (z + 4)
                    + " minecraft:smooth_stone");
            rcon("fill " + (x - 4) + " " + (Y_DALLE + 1) + " " + (z - 4) + " " + (x + 4) + " " + (Y_DALLE + 3) + " "
                    + (z + 4) + " minecraft:air");
            rcon("setblock " + (x + 2) + " " + (Y_DALLE + 1) + " " + z + " oneforallsurvival:doctor_bench");
            rcon("gamerule naturalRegeneration false");
            rcon("effect clear " + nom());
            rcon("e2esoins soigner " + nom());
            rcon("e2epaillasse sac_garder " + nom());
            rcon("tp " + nom() + " " + (x + 0.5) + " " + (Y_DALLE + 1) + " " + (z + 0.5) + " 0 10");
            rcon("gamemode survival " + nom());
            rcon("role set " + nom() + " citoyen");
            rcon("deop " + nom());
        }, () -> ecoule() > 2.0 && !mc.player.hasPermissions(2) && mc.player.onGround(),
                () -> "op " + mc.player.hasPermissions(2) + ", y " + mc.player.getY(),
                () -> "Dev sans droits, citoyen, à côté d'une paillasse du médecin");
        pas(20, "blessures : saignement, fracture, infection", () -> rcon("e2eblessures blesser " + nom()),
                () -> iconesVues() && ecoule() > 1.5 && "3".equals(etat().get("n")),
                () -> "icônes " + iconesVues() + ", " + lu,
                () -> "hémorragie, fracture et infection posées, leurs trois icônes chez le client : " + lu.get("liste"));
        pas(15, "blessures : bandage en main", () -> {
            rcon("give " + nom() + " " + BANDAGE + " 2");
            mc.options.keyShift.setDown(false);
        }, () -> ecoule() > 1.0 && tenir(BANDAGE), () -> "pas de bandage", null);
        pas(20, "blessures : ecran de soin sur soi", () -> {
            mc.player.setXRot(-80f);
            clicDroit();
        }, () -> mc.screen instanceof CareScreen && ecoule() > 1.0, () -> "écran " + mc.screen, null);
        pas(10, "blessures : signes a l'ecran", () -> {}, () -> {
            long s = ((CareScreen) mc.screen).opening().signs();
            return WoundSigns.at(s, EnumPlayerPart.LEFT_ARM) == WoundSigns.BLEEDING
                    && WoundSigns.at(s, EnumPlayerPart.LEFT_LEG) == WoundSigns.FRACTURE
                    && WoundSigns.at(s, EnumPlayerPart.RIGHT_ARM) == 0;
        }, () -> "signes " + Long.toHexString(((CareScreen) mc.screen).opening().signs()),
                () -> "écran de soin : goutte au bras gauche, os à la jambe gauche, rien sur le bras infecté");
        pas(30, "blessures : deconnexion", () -> {
            mc.setScreen(null);
            blessures = etat().getOrDefault("liste", "?");
            derniereLecture = 0;
            blessures = etat().getOrDefault("liste", "?");
            mc.level.disconnect();
            mc.clearLevel();
            mc.setScreen(new TitleScreen());
        }, () -> mc.getOverlay() == null && mc.level == null && mc.screen instanceof TitleScreen && ecoule() > 3,
                () -> "écran " + mc.screen, () -> "Dev blessé se déconnecte");
        pas(120, "blessures : reconnexion", () -> ConnectScreen.startConnecting(mc.screen, mc,
                ServerAddress.parseString(E2eClient.hote()), new ServerData("e2e", E2eClient.hote(), false), false),
                () -> mc.player != null && mc.level != null && ecoule() > 3 && iconesVues()
                        && blessures.equals(etat().get("liste")),
                () -> "avant " + blessures + ", lu " + lu,
                () -> "après sa reconnexion les trois blessures sont intactes : " + blessures);
        // La paillasse : le plâtre et deux pilules, par un médecin.
        pas(20, "blessures : Dev medecin", () -> {
            rcon("clear " + nom());
            rcon("role set " + nom() + " medecin");
            mc.setScreen(null);
        }, () -> ecoule() > 1.5, () -> "", null);
        pas(15, "blessures : viser la paillasse", () -> {
            viser(new BlockPos(origine.getX() + 2, Y_DALLE + 1, origine.getZ()).getCenter().add(0, 0.2, 0));
        }, () -> ecoule() > 1.0, () -> "", null);
        pas(20, "blessures : ouvrir la paillasse", E2eBlessures::clicDroit,
                () -> mc.screen instanceof BenchScreen && !BenchClientState.catalog().isEmpty() && ecoule() > 1.5,
                () -> "écran " + mc.screen, () -> "paillasse du médecin ouverte par un vrai clic droit");
        commander(PLATRE);
        commander(PARACETAMOL);
        commander(ANTIBIOTIQUE);
        pas(15, "blessures : aucune recette a la table", () -> {
            mc.player.closeContainer();
            lu = lire(rcon("e2eblessures table"));
        }, () -> "0".equals(lu.get("n")), () -> "recettes de table " + lu,
                () -> "ni le plâtre ni une pilule utile ne se fabriquent à la table d'artisanat (vrai RecipeManager)");
        // Le vrai paracétamol : infobulle, puis avalé.
        pas(15, "blessures : paracetamol en main", () -> {
            rcon("clear " + nom());
            rcon("give " + nom() + " " + PARACETAMOL + " 1");
        }, () -> ecoule() > 1.0 && tenir(PARACETAMOL), () -> "pas de pilule", null);
        // Le regard est levé un pas avant le clic : le viseur du jeu n'est relu qu'au tic suivant, et resterait sur la
        // paillasse.
        pas(10, "blessures : infobulle de la pilule", () -> mc.player.setXRot(-80f), () -> infobulle().contains("antalgique")
                || infobulle().contains("painkiller"), () -> "infobulle : " + infobulle(),
                () -> "infobulle du paracétamol : sa famille, reçue du serveur");
        pas(20, "blessures : avaler le paracetamol", () -> {
            mc.player.setXRot(-80f);
            mc.options.keyUse.setDown(true);
            clicDroit();
        }, () -> {
            if (ecoule() < 3.0 || !mc.player.getMainHandItem().isEmpty()) {
                return false;
            }
            mc.options.keyUse.setDown(false);
            return mc.player.hasEffect(MedicalRegistry.PAINKILLER.get()) && !mc.player.hasEffect(MobEffects.REGENERATION)
                    && !mc.player.hasEffect(MobEffects.DAMAGE_BOOST) && !mc.player.hasEffect(MobEffects.HEALTH_BOOST);
        }, () -> "pile " + mc.player.getMainHandItem() + ", écran " + mc.screen + ", effets "
                + mc.player.getActiveEffectsMap().keySet(),
                () -> "paracétamol d'Hospitals avalé par un vrai clic : antalgique, ni régénération, ni force, ni bonus"
                        + " de vie");
        pas(20, "blessures : rien ne tue", () -> rcon("effect give " + nom() + " minecraft:hunger 10 200 true"),
                () -> {
                    if (ecoule() < 12) {
                        return false;
                    }
                    derniereLecture = 0;
                    return "true".equals(etat().get("vivant")) && "false".equals(lu.get("aterre"))
                            && mc.player.getHealth() > 0;
                }, () -> "lu " + lu + ", vie " + mc.player.getHealth(),
                () -> "toujours vivant et debout après douze secondes de saignement, d'infection et de faim (vie "
                        + mc.player.getHealth() + ")");
        if (etapeSeule) {
            pas(15, "blessures : blessures remises avant l'arret", () -> {
                rcon("effect clear " + nom());
                rcon("e2eblessures soigner " + nom());
                rcon("e2eblessures blesser " + nom());
                derniereLecture = 0;
                blessures = etat().getOrDefault("liste", "?");
                ecrireFichier();
                rcon("op " + nom());
            }, () -> mc.player.hasPermissions(2) && ecoule() > 1.0, () -> "toujours sans droits",
                    () -> "Dev blessé reste ainsi pour l'arrêt du serveur : " + blessures);
        } else {
            sortie();
        }
    }

    private static String infobulle() {
        return mc.player.getMainHandItem().getTooltipLines(mc.player, TooltipFlag.Default.NORMAL).stream()
                .map(c -> c.getString()).collect(Collectors.joining(" / "));
    }

    private static void sortie() {
        pas(20, "blessures : sortie", E2eBlessures::ranger,
                () -> ecoule() > 2.0 && mc.player.hasPermissions(2) && !mc.player.hasEffect(MedicalRegistry.BLEEDING.get()),
                () -> "op " + mc.player.hasPermissions(2),
                () -> "Dev soigné, rendu " + role + " et opérateur, à son sac et à son point de départ");
    }

    /** Dev soigné, rendu à son sac, à son rôle, opérateur, ramené à l'origine ; la dalle et la paillasse retirées. */
    private static void ranger() {
        mc.options.keyUse.setDown(false);
        rcon("op " + nom());
        rcon("effect clear " + nom());
        rcon("e2eblessures soigner " + nom());
        rcon("e2esoins soigner " + nom());
        rcon("clear " + nom());
        rcon("e2epaillasse sac_rendre " + nom());
        rcon("role set " + nom() + " " + role);
        rcon("gamerule naturalRegeneration " + regen);
        int x = origine.getX();
        int z = origine.getZ();
        rcon("tp " + nom() + " " + (x + 0.5) + " " + origine.getY() + " " + (z + 0.5));
        rcon("fill " + (x - 4) + " " + Y_DALLE + " " + (z - 4) + " " + (x + 4) + " " + (Y_DALLE + 3) + " " + (z + 4)
                + " minecraft:air");
    }

    static void rangerAvantArret(Minecraft minecraft) {
        if (origine == null || index >= PAS.size() || minecraft.player == null) {
            return;
        }
        mc = minecraft;
        ranger();
    }

    // ================================================================================================
    // Relance (étape seule)
    // ================================================================================================

    private static Path fichier() {
        return mc.gameDirectory.toPath().resolve(FICHIER);
    }

    private static void ecrireFichier() {
        try {
            Files.writeString(fichier(), String.join("\n", role, regen, String.valueOf(origine.getX()),
                    String.valueOf(origine.getY()), String.valueOf(origine.getZ()), blessures), StandardCharsets.UTF_8);
        } catch (IOException e) {
            LOG.error("[e2e] {} non ecrit", FICHIER, e);
        }
    }

    static void relance() {
        PAS.clear();
        index = 0;
        actionFaite = false;
        seule = true;
        pas(60, "blessures : intactes apres la relance du serveur", () -> {
            try {
                List<String> l = Files.readAllLines(fichier(), StandardCharsets.UTF_8);
                role = l.get(0);
                regen = l.get(1);
                origine = new BlockPos(Integer.parseInt(l.get(2)), Integer.parseInt(l.get(3)), Integer.parseInt(l.get(4)));
                blessures = l.get(5);
            } catch (IOException e) {
                throw new IllegalStateException(FICHIER + " illisible : le premier passage n'a pas été joué", e);
            }
        }, () -> mc.player != null && ecoule() > 3 && iconesVues() && blessures.equals(etat().get("liste")),
                () -> "avant " + blessures + ", lu " + lu,
                () -> "après la relance du serveur, les trois blessures sont intactes : " + blessures);
        sortie();
    }
}
