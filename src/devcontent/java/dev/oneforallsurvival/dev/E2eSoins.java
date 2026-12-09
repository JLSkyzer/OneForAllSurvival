package dev.oneforallsurvival.dev;

import dev.oneforallsurvival.medical.MedicalRegistry;
import dev.oneforallsurvival.role.RoleGate;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.concurrent.CopyOnWriteArrayList;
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
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientChatReceivedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * L'étape du lot M1 (tâche 8) sur le serveur dédié avec le pack : Dev, un vrai joueur, est désopé par la console et
 * remis citoyen ; il tombe de 40 blocs (vrai chemin de la chute) et reste blessé, au plancher ; il se déconnecte et revient
 * blessé ; un vrai objet de Medical Remedies (stimpack, soin médical) lui est refusé, avec le message ; un médecin simulé
 * (joueur de test du serveur) le soigne avec le même objet. Étape seule ({@code E2E_SOINS_SEULE}) : Dev retombe et finit
 * le premier passage blessé ; à la relance du serveur il l'est toujours, puis il est soigné et rendu à son rôle. Au
 * passage complet, l'étape passe avant le lot 5 et soigne Dev en sortant (la persistance après la relance est prouvée par
 * l'étape seule).
 */
@Mod.EventBusSubscriber(modid = "oneforallsurvival", bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
final class E2eSoins {

    private static final Logger LOG = LogManager.getLogger("oneforallsurvival-e2e");
    private static final String FICHIER = "e2e-soins.txt";
    private static final double DELAI = 25;
    private static final ResourceLocation STIMPACK = new ResourceLocation("marbledsfirstaid", "stimpack");
    private static final Pattern CLE_VALEUR = Pattern.compile("(\\w+)=([^\\s]+)");
    private static final Pattern REGLE = Pattern.compile("(true|false)\\s*$");
    private static final int Y_DALLE = 200;
    private static final String PLANCHER = "6.80";

    private record Pas(String legende, Runnable action, BooleanSupplier pret, Supplier<String> echec, Supplier<String> succes,
            double delai, boolean critique) {}

    private static final List<Pas> PAS = new ArrayList<>();
    /** Les clés des messages de la discussion reçus pendant l'étape (jamais leur texte). */
    private static final List<String> CHAT = new CopyOnWriteArrayList<>();
    private static volatile boolean actif;
    private static Minecraft mc;
    private static int index;
    private static boolean actionFaite;
    private static long debut;
    private static long derniereLecture;
    private static Map<String, String> lu = Map.of();
    private static String ecarts = "";
    private static BlockPos origine;
    private static String role = "ingenieur";
    private static String regen = "true";
    private static String partie;
    private static float partieAvant;
    private static boolean seule;

    private E2eSoins() {}

    // ================================================================================================
    // Déroulement
    // ================================================================================================

    /** Avance d'un pas ; vrai quand la séquence est finie. */
    static boolean avancer(Minecraft minecraft) {
        mc = minecraft;
        if (index >= PAS.size()) {
            actif = false;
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
            String detail = pas.legende() + " : " + pas.echec().get();
            if (pas.critique()) {
                // L'essai s'arrête : Dev est rendu opérateur pour que le rangement et /stop passent.
                rcon("op " + nom());
                E2eClient.fail(detail);
            } else {
                E2eClient.failSoft(detail);
                index++;
                actionFaite = false;
            }
        }
        return false;
    }

    private static double ecoule() {
        return (System.nanoTime() - debut) / 1e9;
    }

    private static void pas(String legende, Runnable action, BooleanSupplier pret, Supplier<String> echec, Supplier<String> succes) {
        PAS.add(new Pas(legende, action, pret, echec, succes, DELAI, false));
    }

    private static void pasCD(double delai, String legende, Runnable action, BooleanSupplier pret, Supplier<String> echec,
            Supplier<String> succes) {
        PAS.add(new Pas(legende, action, pret, echec, succes, delai, true));
    }

    private static void commencer(boolean etapeSeule) {
        PAS.clear();
        CHAT.clear();
        index = 0;
        actionFaite = false;
        seule = etapeSeule;
        actif = true;
    }

    @SubscribeEvent
    public static void onChat(ClientChatReceivedEvent event) {
        if (actif && event instanceof ClientChatReceivedEvent.System s && !s.isOverlay()
                && event.getMessage().getContents() instanceof TranslatableContents t) {
            CHAT.add(t.getKey());
        }
    }

    // ================================================================================================
    // Aides
    // ================================================================================================

    private static String rcon(String commande) {
        return E2eReseau.rcon(commande);
    }

    private static String nom() {
        return mc.player.getGameProfile().getName();
    }

    private static boolean enJeu() {
        return mc.player != null && mc.level != null;
    }

    private static boolean blesseVu() {
        return enJeu() && mc.player.hasEffect(MedicalRegistry.WOUNDED.get());
    }

    /** Les parties de Dev lues par la console, au plus une fois par seconde quand un pas interroge à chaque tic. */
    private static Map<String, String> parties(boolean forcer) {
        long maintenant = System.nanoTime();
        if (forcer || maintenant - derniereLecture > 1_000_000_000L) {
            derniereLecture = maintenant;
            lu = lire(rcon("e2esoins parties " + nom()));
        }
        return lu;
    }

    private static Map<String, String> lire(String reponse) {
        Map<String, String> out = new LinkedHashMap<>();
        Matcher m = CLE_VALEUR.matcher(reponse);
        while (m.find()) {
            out.put(m.group(1), m.group(2));
        }
        return out;
    }

    /** Vrai si toutes les valeurs attendues sont lues ; sinon les écarts sont notés dans {@link #ecarts}. */
    private static boolean conforme(Map<String, String> vu, Map<String, String> attendu) {
        List<String> e = TelephoneBilan.ecarts(vu, attendu);
        ecarts = String.join(" ; ", e) + " (lu : " + vu + ")";
        return e.isEmpty();
    }

    private static int compteClient() {
        Item objet = ForgeRegistries.ITEMS.getValue(STIMPACK);
        return mc.player.getInventory().countItem(objet);
    }

    private static int compteServeur() {
        String n = lire(rcon("e2esoins compte " + nom() + " " + STIMPACK)).getOrDefault("n", "-1");
        return Integer.parseInt(n);
    }

    /** Le stimpack pris dans la barre (vraie case choisie, comme la molette). */
    private static boolean tenirStimpack() {
        Item objet = ForgeRegistries.ITEMS.getValue(STIMPACK);
        for (int i = 0; i < 9; i++) {
            if (mc.player.getInventory().getItem(i).is(objet)) {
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

    /** Une dalle de pierre de 5 × 5 à y=200 (le médecin simulé entre à 1,5 bloc) au-dessus de Dev, de l'air au-dessus ; Dev placé 40 blocs plus haut. */
    private static void chute() {
        int x = origine.getX();
        int z = origine.getZ();
        rcon("fill " + (x - 2) + " " + Y_DALLE + " " + (z - 2) + " " + (x + 2) + " " + Y_DALLE + " " + (z + 2) + " minecraft:smooth_stone");
        rcon("fill " + (x - 2) + " " + (Y_DALLE + 1) + " " + (z - 2) + " " + (x + 2) + " " + (Y_DALLE + 45) + " " + (z + 2) + " minecraft:air");
        rcon("tp " + nom() + " " + (x + 0.5) + " " + (Y_DALLE + 41) + " " + (z + 0.5) + " 0 10");
    }

    private static void retirerDalle() {
        int x = origine.getX();
        int z = origine.getZ();
        rcon("fill " + (x - 2) + " " + Y_DALLE + " " + (z - 2) + " " + (x + 2) + " " + Y_DALLE + " " + (z + 2) + " minecraft:air");
    }

    private static Path fichier() {
        return mc.gameDirectory.toPath().resolve(FICHIER);
    }

    private static void ecrireFichier() {
        try {
            Files.writeString(fichier(), "role=" + role + "\nregen=" + regen + "\nx=" + origine.getX() + "\ny=" + origine.getY()
                    + "\nz=" + origine.getZ() + "\n", StandardCharsets.UTF_8);
        } catch (IOException e) {
            LOG.error("[e2e] {} non ecrit", FICHIER, e);
        }
    }

    private static void lireFichier() {
        Properties p = new Properties();
        try {
            p.load(Files.newBufferedReader(fichier(), StandardCharsets.UTF_8));
        } catch (IOException e) {
            throw new IllegalStateException(FICHIER + " illisible : le premier passage de l'etape n'a pas ete joue", e);
        }
        role = p.getProperty("role", "ingenieur");
        regen = p.getProperty("regen", "true");
        origine = new BlockPos(Integer.parseInt(p.getProperty("x")), Integer.parseInt(p.getProperty("y")),
                Integer.parseInt(p.getProperty("z")));
    }

    // ================================================================================================
    // Premier passage
    // ================================================================================================

    /** Le premier passage ; {@code etapeSeule} : Dev finit blessé pour la relance, sinon il est soigné en sortant. */
    static void premierePhase(boolean etapeSeule) {
        commencer(etapeSeule);
        pasCD(10, "soins : Dev desope, citoyen, au calme", () -> {
            origine = mc.player.blockPosition();
            Map<String, String> avant = parties(true);
            role = avant.getOrDefault("role", "ingenieur");
            Matcher m = REGLE.matcher(rcon("gamerule naturalRegeneration"));
            regen = m.find() ? m.group(1) : "true";
            LOG.info("[e2e] soins : depart {} a {}, role {}, regeneration naturelle {}", avant, origine, role, regen);
            rcon("deop " + nom());
            rcon("gamemode survival " + nom());
            rcon("gamerule naturalRegeneration false");
            rcon("effect clear " + nom());
            rcon("e2esoins soigner " + nom());
            rcon("role set " + nom() + " citoyen");
            rcon("clear " + nom() + " " + STIMPACK);
            rcon("give " + nom() + " " + STIMPACK + " 2");
            ecrireFichier();
        }, () -> ecoule() > 1.0 && !mc.player.hasPermissions(2) && compteClient() == 2
                && conforme(parties(false), Map.of("role", "citoyen", "op", "false", "blesse", "false", "vivant", "true")),
                () -> "op client " + mc.player.hasPermissions(2) + ", stimpacks " + compteClient() + " ; " + ecarts,
                () -> "Dev sans droits (desope par la console), citoyen, sain, deux stimpacks de Medical Remedies");
        chuteEtControle("soins : chute de 40 blocs");
        // La déconnexion et le retour : Dev revient blessé.
        pasCD(30, "soins : deconnexion", () -> {
            LOG.info("[e2e] soins : deconnexion du client blesse");
            mc.level.disconnect();
            mc.clearLevel();
            mc.setScreen(new TitleScreen());
        }, () -> mc.getOverlay() == null && mc.level == null && mc.screen instanceof TitleScreen && ecoule() > 2,
                () -> "titre jamais atteint, ecran " + mc.screen, () -> "Dev blesse se deconnecte");
        pasCD(120, "soins : reconnexion", () -> {
            LOG.info("[e2e] soins : reconnexion a {}", E2eClient.hote());
            ConnectScreen.startConnecting(mc.screen, mc, ServerAddress.parseString(E2eClient.hote()),
                    new ServerData("e2e", E2eClient.hote(), false), false);
        }, () -> enJeu() && ecoule() > 3 && blesseVu() && conforme(parties(false), Map.of("blesse", "true", "effet", "true",
                "vivant", "true", "somme", PLANCHER, "op", "false", "role", "citoyen")),
                () -> "ecran " + mc.screen + ", Blesse vu du client " + blesseVu() + " ; " + ecarts,
                () -> "Dev revient blesse apres sa deconnexion : effet vu du client, parties au plancher (" + PLANCHER + ")");
        // Le vrai objet de Medical Remedies refusé au citoyen : message, rien de consommé.
        pas("soins : stimpack refuse au citoyen", () -> {
            CHAT.clear();
            if (!tenirStimpack()) {
                LOG.error("[e2e] soins : pas de stimpack dans la barre");
            }
            mc.options.keyShift.setDown(false);
            clicDroit();
        }, () -> ecoule() > 1.5 && CHAT.contains(RoleGate.DOCTOR_ONLY_KEY) && !(mc.screen instanceof
                dev.oneforallsurvival.medical.client.CareScreen) && compteClient() == 2 && compteServeur() == 2,
                () -> "messages " + CHAT + ", ecran " + mc.screen + ", stimpacks client " + compteClient() + ", serveur "
                        + compteServeur(),
                () -> "stimpack refuse a Dev citoyen par un vrai clic : message « " + net.minecraft.network.chat.Component
                        .translatable(RoleGate.DOCTOR_ONLY_KEY).getString() + " », aucun ecran, rien de consomme ("
                        + CHAT.stream().filter(RoleGate.DOCTOR_ONLY_KEY::equals).count() + " message)");
        // Le médecin simulé soigne la partie la plus basse de Dev avec un stimpack.
        pas("soins : medecin simule", () -> {
            Map<String, String> avant = parties(true);
            partie = null;
            partieAvant = Float.MAX_VALUE;
            for (String p : List.of("HEAD", "BODY", "LEFT_ARM", "RIGHT_ARM", "LEFT_LEG", "RIGHT_LEG", "LEFT_FOOT", "RIGHT_FOOT")) {
                float v = Float.parseFloat(avant.getOrDefault(p, "99"));
                if (v < partieAvant) {
                    partieAvant = v;
                    partie = p;
                }
            }
            lu = lire(rcon("e2esoins medecin " + nom() + " \"" + STIMPACK + "\" " + partie));
            LOG.info("[e2e] soins : medecin simule sur {} a {} : {}", partie, partieAvant, lu);
        }, () -> conforme(lu, Map.of("ouvert", "true", "choisi", "true", "role", "medecin")),
                () -> ecarts, () -> "un medecin simule ouvre le soin de Dev avec un stimpack et choisit " + partie);
        pas("soins : soin du medecin fini", () -> {}, () -> {
            if (System.nanoTime() - derniereLecture < 1_000_000_000L) {
                return false;
            }
            derniereLecture = System.nanoTime();
            lu = lire(rcon("e2esoins medecin_fin"));
            return conforme(lu, Map.of("fini", "true", "enCours", "false", "pile", "1"));
        }, () -> ecarts, () -> "soin du medecin fini, un stimpack consomme chez le medecin");
        pas("soins : Dev relit sa partie soignee", () -> {}, () -> {
            if (ecoule() < 1.5) {
                return false;
            }
            Map<String, String> apres = parties(false);
            float serveur = Float.parseFloat(apres.getOrDefault(partie, "-1"));
            float client = dev.oneforallsurvival.medical.FirstAidBody.part(mc.player,
                    ichttt.mods.firstaid.api.enums.EnumPlayerPart.valueOf(partie)).orElseThrow().current();
            ecarts = String.format(java.util.Locale.ROOT, "%s avant %.2f, serveur %.2f, client %.2f ; %s", partie, partieAvant,
                    serveur, client, apres);
            return serveur > partieAvant + 0.5f && Math.abs(client - serveur) < 0.01f && compteClient() == 2;
        }, () -> ecarts + ", stimpacks de Dev " + compteClient(), () -> "soin du medecin lu par Dev : " + ecarts);
        if (etapeSeule) {
            // Dev retombe pour finir le premier passage blessé.
            chuteEtControle("soins : nouvelle chute avant l'arret");
            pasCD(10, "soins : Dev rendu operateur pour l'arret", () -> rcon("op " + nom()),
                    () -> mc.player.hasPermissions(2), () -> "toujours sans droits",
                    () -> "Dev blesse rendu operateur pour l'arret du serveur (rangement, /stop)");
        } else {
            sortie("soins : Dev soigne et rendu a son role");
        }
    }

    private static void chuteEtControle(String legende) {
        pasCD(30, legende, E2eSoins::chute, () -> ecoule() > 1.0 && mc.player.onGround() && mc.player.getY() < Y_DALLE + 2
                && blesseVu() && conforme(parties(false), Map.of("blesse", "true", "effet", "true", "vivant", "true", "somme",
                        PLANCHER, "op", "false")),
                () -> "y " + mc.player.getY() + ", au sol " + mc.player.onGround() + ", Blesse vu du client " + blesseVu()
                        + ", vie " + mc.player.getHealth() + " ; " + ecarts,
                () -> "vraie chute de 40 blocs : Dev vivant, blesse, au plancher (" + PLANCHER + "), effet vu du client");
    }

    /** Dev soigné, rendu à son rôle et opérateur, ramené à l'origine ; la dalle et la règle de regénération remises. */
    private static void sortie(String legende) {
        pasCD(15, legende, () -> {
            rcon("e2esoins soigner " + nom());
            rcon("effect clear " + nom());
            rcon("role set " + nom() + " " + role);
            rcon("gamerule naturalRegeneration " + regen);
            rcon("clear " + nom() + " " + STIMPACK);
            rcon("op " + nom());
            rcon("tp " + nom() + " " + (origine.getX() + 0.5) + " " + origine.getY() + " " + (origine.getZ() + 0.5));
            retirerDalle();
        }, () -> ecoule() > 1.0 && mc.player.hasPermissions(2) && !blesseVu()
                && conforme(parties(false), Map.of("blesse", "false", "effet", "false", "role", role, "op", "true")),
                () -> "op " + mc.player.hasPermissions(2) + ", Blesse vu " + blesseVu() + " ; " + ecarts,
                () -> "Dev soigne, rendu " + role + " et operateur, ramene a son point de depart");
    }

    // ================================================================================================
    // Relance (étape seule)
    // ================================================================================================

    static void relance() {
        commencer(true);
        pasCD(60, "soins : toujours blesse apres la relance du serveur", () -> {
            lireFichier();
            LOG.info("[e2e] soins : relance, role d'origine {}, origine {}", role, origine);
        }, () -> enJeu() && ecoule() > 2 && blesseVu() && conforme(parties(false), Map.of("blesse", "true", "effet", "true",
                "vivant", "true", "somme", PLANCHER, "role", "citoyen")),
                () -> "Blesse vu du client " + (enJeu() && blesseVu()) + " ; " + ecarts,
                () -> "apres la relance du serveur, Dev est toujours blesse : effet vu du client, parties au plancher ("
                        + PLANCHER + ")");
        sortie("soins : Dev soigne et rendu a son role apres la relance");
    }

    /** Après un échec en cours d'étape : Dev rendu opérateur, soigné et à son rôle (la suite de l'essai en dépend). */
    static void rangerAvantArret(Minecraft minecraft) {
        if (origine == null || index >= PAS.size() || minecraft.player == null) {
            return;
        }
        mc = minecraft;
        actif = false;
        if (seule) {
            rcon("op " + nom());
            return;
        }
        rcon("e2esoins soigner " + nom());
        rcon("effect clear " + nom());
        rcon("role set " + nom() + " " + role);
        rcon("gamerule naturalRegeneration " + regen);
        rcon("op " + nom());
        retirerDalle();
    }
}
