package dev.oneforallsurvival.dev;

import dev.oneforallsurvival.casino.CasinoNpcEntity;
import dev.oneforallsurvival.casino.CasinoTrade;
import dev.oneforallsurvival.casino.blackjack.BlackjackTables;
import dev.oneforallsurvival.casino.client.BlackjackScreen;
import dev.oneforallsurvival.casino.client.CasinoShopScreen;
import dev.oneforallsurvival.casino.ChipValue;
import dev.oneforallsurvival.casino.client.DiceScreen;
import dev.oneforallsurvival.casino.dice.DiceTable;
import dev.oneforallsurvival.casino.client.RouletteScreen;
import dev.oneforallsurvival.casino.client.SlotScreen;
import dev.oneforallsurvival.casino.slots.SlotMachines;
import dev.oneforallsurvival.casino.roulette.RouletteBet;
import dev.oneforallsurvival.casino.roulette.RouletteLayout;
import dev.oneforallsurvival.casino.roulette.RouletteTables;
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
import dev.oneforallsurvival.casino.CasinoRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * L'étape du lot C1 du casino sur le serveur dédié (jouée seule, {@code E2E_CASINO_SEULE}) : Dev, simple citoyen avec 1 000
 * cuivres, clique le PNJ vendeur d'un vrai clic droit, règle ses jetons avec les vrais boutons de l'écran et achète ;
 * puis, devant le PNJ racheteur, un rachat que le coffre ne peut pas payer est annulé en entier (jetons et pièces intacts,
 * alerte au registre), et le même rachat passe quand le coffre est rempli. À la relance du serveur, le casino, son coffre,
 * ses PNJ et son registre sont relus du disque et un nouvel achat fonctionne encore. L'étape ne compare que ses propres
 * lignes : aucune valeur globale (économie, trésor, {@code /eco stats}).
 *
 * <p>Lot C2 (la roulette) : la même étape continue à la table. Dev ouvre le tapis d'un vrai clic droit, choisit un jeton,
 * clique les cases (vrais gestes de l'écran, vrais paquets), attend le vrai compte à rebours (60 à 80 s) puis le résultat :
 * le serveur tire le numéro (ici imposé par {@code e2ecasino tirage} pour fixer les montants) et paie ; le registre note le
 * lancer et l'alerte de trésorerie part (les jetons en circulation dépassent le coffre). Une mise hors bornes est refusée et
 * ses jetons restent en main ; un lancer sur le 0 perd la mise. Une mise est laissée sur le tapis pour la relance : le
 * serveur la relit du disque, le client la revoit à l'écran et la table la paie.
 *
 * <p>Lot C4 (le blackjack) : avant cette mise laissée, Dev ouvre la table de blackjack d'un vrai clic droit, mise avec les vrais
 * boutons de l'écran et joue trois mains : un blackjack d'entrée (3 contre 2), un doublé gagné (jetons de la valeur exacte
 * pris), une mise trop haute refusée puis reprise. Les cartes sont imposées par {@code e2ecasino bjcartes} pour fixer les
 * montants, le reste (mises, gestes, paquets, paiement, registre) est le vrai jeu. À la relance, la table de blackjack est
 * relue du disque, au repos, et une main s'y joue encore.
 *
 * <p>Lot C5 (le duel de dés) : entre la roulette et sa relance, Dev ouvre d'un vrai clic droit la table de dés, pose un défi de 20 avec les
 * vrais boutons de l'écran ; un adversaire simulé (un vrai joueur du serveur, mené par {@code e2ecasino desadv|desmiser|deslancer}) pose la
 * même mise ; Dev lance d'un vrai clic sur « Lancer les dés », l'adversaire lance, les dés sont imposés par {@code e2ecasino destirage} pour
 * fixer les montants. Premier duel : Dev gagne (38 sur 40, commission de 2). Second (10 contre 10, il ne reste que 2 jetons de 5 à Dev) : une égalité relance, puis l'adversaire gagne 19. Le serveur
 * paie tout seul à la fin du résultat, au vrai tic. À la relance, la table de dés est relue du disque.
 */
final class E2eCasino {

    private static final Logger LOG = LogManager.getLogger("oneforallsurvival-e2e");
    private static final String FICHIER = "e2e-casino.txt";
    private static final int Y = 236;
    private static final Pattern CLE_VALEUR = Pattern.compile("(\\w+)=([^\\s]+)");
    /** Rangée des boutons de l'écran d'échange (ordre de {@code CasinoShopScreen#init}). */
    private static final int MOINS_1 = 0;
    private static final int PLUS_1 = 1;
    private static final int PLUS_5 = 3;
    private static final int PLUS_25 = 5;
    private static final int CLEF = 6;
    private static final int ACTION = 7;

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
    /** Les lignes d'alerte au registre avant le lancer de la roulette. */
    private static long alertesAvant;
    /** Les jetons de Dev avant le blackjack, et les comptes du casino avant la première main de blackjack. */
    private static long reserve;
    private static long lancersAvant;
    private static long misesAvant;
    private static long payesAvant;
    private static long regAvant;
    /** Les lancers comptés avant un tour de la machine à sous. */
    private static long lancersMachine;

    private E2eCasino() {}

    static String legende() {
        return index < PAS.size() ? PAS.get(index).legende() : "casino";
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

    private static String coin() {
        return origine.getX() + " " + Y + " " + origine.getZ();
    }

    /** L'état lu au serveur, au plus une fois par seconde. */
    private static Map<String, String> etat() {
        long maintenant = System.nanoTime();
        if (maintenant - derniereLecture > 1_000_000_000L) {
            derniereLecture = maintenant;
            lu = lire(rcon("e2ecasino etat " + coin() + " " + nom()));
        }
        return lu;
    }

    private static long entier(String cle) {
        return Long.parseLong(etat().getOrDefault(cle, "-9"));
    }

    private static Vec3 pnj(boolean vendeur) {
        return new Vec3(origine.getX() + (vendeur ? 3.5 : 5.5), Y + 1.0, origine.getZ() + 1.5);
    }

    private static void viser(Vec3 cible) {
        Vec3 d = cible.subtract(mc.player.getEyePosition());
        float lacet = (float) (Math.toDegrees(Math.atan2(d.z, d.x)) - 90.0);
        mc.player.setYRot(lacet);
        mc.player.setYHeadRot(lacet);
        mc.player.setXRot((float) -Math.toDegrees(Math.atan2(d.y, Math.sqrt(d.x * d.x + d.z * d.z))));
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

    private static CasinoShopScreen ecran() {
        return (CasinoShopScreen) mc.screen;
    }

    /** Appuie sur le bouton d'après son rang dans l'écran : la vraie fonction du bouton, donc le vrai paquet. */
    private static void appuyer(int rang, int fois) {
        List<Button> boutons = mc.screen.children().stream().filter(Button.class::isInstance).map(Button.class::cast).toList();
        for (int i = 0; i < fois; i++) {
            boutons.get(rang).onPress();
        }
    }

    private static RouletteScreen tapis() {
        return (RouletteScreen) mc.screen;
    }

    private static DiceScreen des() {
        return (DiceScreen) mc.screen;
    }

    /** Les valeurs d'avant le duel de dés : ce que le duel change se compare à ces valeurs, jamais à un chiffre global. */
    private static long desJetons;
    private static long desLancers;
    private static long desMises;
    private static long desPayes;
    private static long desRegistre;

    private static void notePourDes() {
        desJetons = entier("jetons");
        desLancers = entier("lancers");
        desMises = entier("mises");
        desPayes = entier("payes");
        desRegistre = entier("regLancers");
    }

    /** Le dé d'une place, tel que l'écran l'a reçu du serveur. */
    private static boolean desLances(int place, int premier, int second) {
        return des().state() != null && des().state().seats().stream()
                .anyMatch(s -> s.index() == place && s.first() == premier && s.second() == second);
    }

    /** Vise le dessus de la table de dés et ouvre son écran d'un vrai clic droit. */
    private static void ouvrirDes(String legende) {
        pas(15, legende + " : viser la table de dés", () -> {
            mc.setScreen(null);
            for (int i = 0; i < 9; i++) {
                if (mc.player.getInventory().getItem(i).isEmpty()) {
                    mc.player.getInventory().selected = i;
                    break;
                }
            }
            viser(new Vec3(origine.getX() + 2.0, Y + 1.85, origine.getZ() + 3.5));
        }, () -> ecoule() > 1.0, () -> "", null);
        pas(20, legende + " : clic droit sur la table de dés", E2eCasino::clicDroit,
                () -> mc.screen instanceof DiceScreen s && s.state() != null && ecoule() > 1.5,
                () -> "écran " + mc.screen + ", regard sur " + mc.hitResult + ", joueur en " + mc.player.position(),
                () -> "un citoyen ouvre l'écran du duel de dés d'un vrai clic droit sur la table (phase reçue du serveur : "
                        + des().state().phase() + ")");
    }

    /** Dev pose un défi de 20 (quatre jetons de 5) avec le vrai bouton « Miser ». */
    private static void defiDeDes(String legende, int cinq) {
        pas(30, legende + " : 20 jetons de défi", () -> {
            notePourDes();
            des().keyPressed(50, 0, 0); // touche 2 : le jeton de 5
            for (int i = 0; i < cinq; i++) {
                des().betButton().onPress();
            }
        }, () -> ecoule() > 1.5 && entier("jetons") == desJetons - 5L * cinq && entier("dmoi") == 5 * cinq && "OFFER".equals(etat().get("dphase"))
                && des().state() != null && des().state().phase() == DiceTable.Phase.OFFER.ordinal() && des().state().offered() == 5L * cinq,
                () -> "état " + lu + ", écran " + des().state(),
                () -> "défi de " + 5 * cinq + " posé d'un vrai clic : les jetons quittent l'inventaire tout de suite (" + (desJetons - 5L * cinq)
                        + " en main), l'offre est ouverte pour tout le monde (mise à égaler : " + 5 * cinq + ")");
        pas(30, legende + " : l'adversaire accepte avec la même mise", () -> rcon("e2ecasino desmiser " + coin() + " " + cinq),
                () -> ecoule() > 1.5 && "ROLLING".equals(etat().get("dphase")) && entier("dpot") == 10 * cinq
                        && des().state() != null && des().state().phase() == DiceTable.Phase.ROLLING.ordinal()
                        && des().state().canThrow() && des().throwButton().visible && des().throwButton().active,
                () -> "état " + lu + ", écran " + des().state(),
                () -> "l'adversaire pose la même mise : le duel est lancé (pot de " + 10 * cinq + "), le bouton « Lancer les dés » est actif pour Dev");
    }

    /** Clique la case de cette mise sur le tapis : le vrai gestionnaire de l'écran, donc le vrai paquet. */
    private static void clicTapis(RouletteBet mise) {
        int[] c = RouletteLayout.center(mise);
        RouletteScreen ecran = tapis();
        ecran.mouseClicked(ecran.getGuiLeft() + RouletteScreen.CLOTH_X + c[0], ecran.getGuiTop() + RouletteScreen.CLOTH_Y + c[1], 0);
    }

    private static SlotScreen machineEcran() {
        return (SlotScreen) mc.screen;
    }

    /** Clique {@code fois} fois le jeton {@code i} de l'écran de la machine (0 : 1, 1 : 5, 2 : 25), d'un vrai clic de souris. */
    private static void clicJeton(int i, int fois) {
        SlotScreen ecran = machineEcran();
        int[] c = ecran.chipCenter(i);
        for (int k = 0; k < fois; k++) {
            ecran.mouseClicked(c[0], c[1], 0);
        }
    }

    /** Tire le levier : le vrai bouton de l'écran, donc le vrai paquet. */
    private static void tirerLevier() {
        machineEcran().pullButton().onPress();
    }

    /** Clic droit de souris sur le jeton {@code i} : retire un jeton de la mise. */
    private static void retirerJeton(int i, int fois) {
        SlotScreen ecran = machineEcran();
        int[] c = ecran.chipCenter(i);
        for (int k = 0; k < fois; k++) {
            ecran.mouseClicked(c[0], c[1], 1);
        }
    }

    /** Vise la machine à sous et ouvre son écran d'un vrai clic droit. */
    private static void ouvrirMachine(String legende) {
        pas(15, legende + " : viser la machine", () -> {
            mc.setScreen(null);
            for (int i = 0; i < 9; i++) {
                if (mc.player.getInventory().getItem(i).isEmpty()) {
                    mc.player.getInventory().selected = i;
                    break;
                }
            }
            viser(new Vec3(origine.getX() + 1.5, Y + 1.5, origine.getZ() + 5.5));
        }, () -> ecoule() > 1.0, () -> "", null);
        pas(20, legende + " : clic droit sur la machine", E2eCasino::clicDroit,
                () -> mc.screen instanceof SlotScreen s && s.state() != null && ecoule() > 1.5,
                () -> "écran " + mc.screen + ", regard sur " + mc.hitResult + ", joueur en " + mc.player.position(),
                () -> "un citoyen ouvre la machine à sous d'un vrai clic droit (cagnotte reçue du serveur : "
                        + machineEcran().state().pool() + " jetons)");
    }

    /** Vise le dessus de la table de roulette et ouvre son tapis d'un vrai clic droit. */
    private static void ouvrirTable(String legende) {
        pas(15, legende + " : viser la table", () -> {
            mc.setScreen(null);
            for (int i = 0; i < 9; i++) {
                if (mc.player.getInventory().getItem(i).isEmpty()) {
                    mc.player.getInventory().selected = i;
                    break;
                }
            }
            viser(new Vec3(origine.getX() + 4.5, Y + 1.85, origine.getZ() + 5.5));
        }, () -> ecoule() > 1.0, () -> "", null);
        pas(20, legende + " : clic droit sur la table", E2eCasino::clicDroit,
                () -> mc.screen instanceof RouletteScreen s && s.state() != null && ecoule() > 1.5,
                () -> "écran " + mc.screen + ", regard sur " + mc.hitResult + ", joueur en " + mc.player.position(),
                () -> "un citoyen ouvre le tapis de la roulette d'un vrai clic droit sur la table (état reçu du serveur : "
                        + tapis().state().phase() + ")");
    }

    /** Le lancer de la table de l'étape, tel que le jeu de Dev le connaît. */
    private static dev.oneforallsurvival.casino.client.RouletteSpins.View lancerRoulette() {
        return dev.oneforallsurvival.casino.client.RouletteSpins.view(new BlockPos(origine.getX() + 4, Y + 1, origine.getZ() + 5));
    }

    private static BlackjackScreen blackjack() {
        return (BlackjackScreen) mc.screen;
    }

    /** Vise le dessus de la table de blackjack (bloc principal) et ouvre son écran d'un vrai clic droit. */
    private static void ouvrirBlackjack(String legende) {
        pas(15, legende + " : viser la table de blackjack", () -> {
            mc.setScreen(null);
            for (int i = 0; i < 9; i++) {
                if (mc.player.getInventory().getItem(i).isEmpty()) {
                    mc.player.getInventory().selected = i;
                    break;
                }
            }
            viser(new Vec3(origine.getX() + 1.5, Y + 1.85, origine.getZ() + 4.5));
        }, () -> ecoule() > 1.0, () -> "", null);
        pas(20, legende + " : clic droit sur la table de blackjack", E2eCasino::clicDroit,
                () -> mc.screen instanceof BlackjackScreen s && s.state() != null && ecoule() > 1.5,
                () -> "écran " + mc.screen + ", regard sur " + mc.hitResult + ", joueur en " + mc.player.position(),
                () -> "un citoyen ouvre l'écran du blackjack d'un vrai clic droit sur la table (phase reçue du serveur : "
                        + blackjack().state().phase() + ")");
    }

    /** Vise un PNJ et ouvre son écran d'un vrai clic droit. */
    private static void ouvrir(String legende, boolean vendeur, Supplier<String> succes) {
        pas(15, legende + " : viser", () -> {
            mc.setScreen(null);
            for (int i = 0; i < 9; i++) {
                if (mc.player.getInventory().getItem(i).isEmpty()) {
                    mc.player.getInventory().selected = i;
                    break;
                }
            }
            viser(pnj(vendeur).add(0.0, 0.9, 0.0));
        }, () -> ecoule() > 1.0, () -> "", null);
        pas(20, legende + " : clic droit", E2eCasino::clicDroit,
                () -> mc.screen instanceof CasinoShopScreen s
                        && s.getMenu().kind() == (vendeur ? CasinoNpcEntity.VENDOR : CasinoNpcEntity.BUYER) && ecoule() > 1.5,
                () -> "écran " + mc.screen + ", regard sur " + mc.hitResult + ", joueur en " + mc.player.position(), succes);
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
        pas(40, "casino : Dev citoyen avec 1 000 cuivres devant les deux PNJ", () -> {
            origine = mc.player.blockPosition().offset(14, 0, 14);
            role = lire(rcon("e2esoins parties " + nom())).getOrDefault("role", "citoyen");
            int x = origine.getX();
            int z = origine.getZ();
            rcon("gamemode spectator " + nom());
            rcon("e2ecasino ranger " + coin());
            rcon("e2ecasino bati " + coin());
            rcon("tp " + nom() + " " + (x + 4.5) + " " + (Y + 1) + " " + (z + 3.5) + " 0 0");
            rcon("effect clear " + nom());
            rcon("e2esoins soigner " + nom());
            rcon("e2epaillasse sac_garder " + nom());
            rcon("clear " + nom());
            rcon("e2ecasino coffre 0");
            rcon("e2ecasino joueur " + nom() + " 1000");
            rcon("gamemode survival " + nom());
            rcon("role set " + nom() + " citoyen");
            rcon("deop " + nom());
        }, () -> ecoule() > 4.0 && !mc.player.hasPermissions(2) && mc.player.onGround()
                && entier("bloc") == 1 && entier("note") == 1 && entier("pnj") == 2 && entier("pieces") == 1000
                && entier("jetons") == 0 && entier("coffre") == 0,
                () -> "op " + mc.player.hasPermissions(2) + ", état " + lu,
                () -> "Dev citoyen sans droits, 1 000 cuivres, coffre posé et noté, deux PNJ : " + lu);

        // 1. L'achat : vrai clic droit sur le vendeur, vrais boutons.
        ouvrir("casino vendeur", true, () -> "un citoyen ouvre l'écran du vendeur d'un vrai clic droit");
        pas(30, "casino : achat de 38 jetons (25 + 2 x 5 + 3)", () -> {
            appuyer(PLUS_25, 1);
            appuyer(PLUS_5, 2);
            appuyer(PLUS_1, 3);
            appuyer(ACTION, 1);
        }, () -> ecoule() > 1.0 && entier("coffre") == 380 && entier("jetons") == 38 && entier("pieces") == 620
                && entier("vendus") == 38 && entier("ventes") == 1
                && ecran().getMenu().lastResult() == CasinoTrade.Result.DONE.ordinal() + 1,
                () -> "état " + lu + ", résultat écran " + ecran().getMenu().lastResult(),
                () -> "achat : le coffre gagne exactement 380 cuivres, le client perd 380 (620 restent) et porte 38 jetons ; "
                        + "une ligne de vente au registre, l'écran dit « fait »");

        // 2. Le rachat impayable : annulé en entier, l'alerte au registre.
        pas(20, "casino : le coffre n'a plus que 100 cuivres", () -> {
            mc.player.closeContainer();
            rcon("e2ecasino coffre 100");
        }, () -> ecoule() > 2.0 && entier("coffre") == 100, () -> "état " + lu, null);
        ouvrir("casino racheteur", false, () -> "un citoyen ouvre l'écran du racheteur d'un vrai clic droit");
        pas(30, "casino : rachat de 38 jetons que le coffre ne peut pas payer", () -> {
            appuyer(CLEF, 1); // « Tout mettre »
            appuyer(ACTION, 1);
        }, () -> ecoule() > 1.0 && entier("refus") == 1 && entier("alertes") == 1 && entier("jetons") == 38
                && entier("pieces") == 620 && entier("coffre") == 100 && entier("rachetes") == 0
                && ecran().getMenu().lastResult() == CasinoTrade.Result.REFUSED.ordinal() + 1,
                () -> "état " + lu + ", résultat écran " + ecran().getMenu().lastResult(),
                () -> "rachat refusé : annulé en entier (38 jetons gardés, 620 cuivres, coffre 100), une ligne refus et une "
                        + "ligne alerte au registre, l'écran dit « refusé »");

        // 3. Le coffre se remplit : le même rachat passe, au prix de vente.
        pas(30, "casino : le coffre rempli, le rachat passe", () -> {
            rcon("e2ecasino coffre 1000");
            appuyer(CLEF, 1);
            appuyer(ACTION, 1);
        }, () -> ecoule() > 2.0 && entier("coffre") == 620 && entier("jetons") == 0 && entier("pieces") == 1000
                && entier("rachetes") == 38 && entier("rachats") == 1 && entier("circ") == 0
                && ecran().getMenu().lastResult() == CasinoTrade.Result.DONE.ordinal() + 1,
                () -> "état " + lu + ", résultat écran " + ecran().getMenu().lastResult(),
                () -> "rachat : le coffre perd exactement 380 cuivres (1 000 vers 620), le client les retrouve (1 000), plus de "
                        + "jetons, 38 vendus et 38 rachetés : 0 en circulation");

        // 3 bis. La roulette (lot C2).
        pas(30, "roulette : la table posée et 65 jetons en main", () -> {
            mc.player.closeContainer();
            alertesAvant = entier("alertes");
            rcon("e2ecasino table " + coin());
            rcon("e2ecasino jetons " + nom() + " 65");
            rcon("e2ecasino tirage 17");
        }, () -> ecoule() > 2.0 && entier("tbloc") == 1 && entier("tnote") == 1 && entier("jetons") == 65
                && "IDLE".equals(etat().get("tphase")),
                () -> "état " + lu, () -> "table de roulette posée et notée (au repos), Dev porte 65 jetons : " + lu);
        ouvrirTable("roulette");
        pas(30, "roulette : 25 jetons sur le 17 et 5 sur le noir", () -> {
            tapis().keyPressed(51, 0, 0); // touche 3 : le jeton de 25
            clicTapis(RouletteBet.straight(17).orElseThrow());
            tapis().keyPressed(50, 0, 0); // touche 2 : le jeton de 5
            clicTapis(RouletteBet.simple(RouletteBet.Kind.BLACK).orElseThrow());
        }, () -> ecoule() > 1.5 && entier("jetons") == 35 && entier("tmoi") == 30 && "BETTING".equals(etat().get("tphase"))
                && tapis().state() != null && tapis().state().mine().size() == 2 && tapis().state().remaining() > 0,
                () -> "état " + lu + ", écran " + tapis().state(),
                () -> "deux mises posées d'un vrai clic : les jetons quittent l'inventaire tout de suite (35 en main, 30 sur le "
                        + "tapis), le compte à rebours est ouvert (" + tapis().state().remaining() / 20 + " s restantes)");
        pas(100, "roulette : la roue tourne, le tapis tait le numéro", () -> {}, () -> tapis().state() != null
                && tapis().state().phase() == dev.oneforallsurvival.casino.roulette.RouletteTable.Phase.RESULT.ordinal()
                && tapis().state().winning() == -1 && lancerRoulette() != null,
                () -> "état " + lu + ", écran " + tapis().state(),
                () -> "le compte à rebours fini, le jeu de Dev a reçu le lancer (" + lancerRoulette().packet()
                        + ") et le tapis ne dit pas encore le numéro");
        pas(30, "roulette : la bille se pose sur le 17", () -> {}, () -> lancerRoulette() != null
                && lancerRoulette().age(0.0F) >= lancerRoulette().packet().spinTicks() + 10
                && tapis().state() != null && tapis().state().winning() == 17,
                () -> "écran " + tapis().state(),
                () -> {
                    var pose = lancerRoulette().spin().at(lancerRoulette().age(0.0F));
                    return "au bout de " + lancerRoulette().packet().spinTicks() + " tics la bille est posée, dessinée dans la case "
                            + dev.oneforallsurvival.casino.roulette.RouletteWheel.numberUnder(pose.ball(), pose.wheel())
                            + " ; le tapis affiche alors " + tapis().state().winning();
                });
        pas(75, "roulette : le vrai compte à rebours, le lancer tombe sur le 17", () -> {}, () -> entier("lancers") == 1
                && entier("jetons") == 945 && tapis().state() != null && tapis().state().lastPaid() == 910,
                () -> "état " + lu + ", écran " + tapis().state(),
                () -> "lancer au bout de son compte à rebours : le 17 sort (noir), 25 sur le plein paient 900 et 5 sur le noir "
                        + "paient 10 : Dev porte 945 jetons ; l'écran dit misé " + tapis().state().lastStaked() + ", reçu "
                        + tapis().state().lastPaid() + " ; le casino compte 1 lancer, 30 misés, 910 payés et le registre le note : "
                        + lu);
        pas(20, "roulette : l'alerte de trésorerie du gros gain", () -> {}, () -> entier("alertes") == alertesAvant + 1 && entier("regLancers") == 1
                && entier("mises") == 30 && entier("payes") == 910,
                () -> "état " + lu,
                () -> "les jetons en circulation (8 800 cuivres) dépassent le coffre (620) : une alerte de plus au registre : " + lu);
        pas(30, "roulette : une mise hors bornes est refusée, ses jetons restent en main", () -> {
            rcon("e2ecasino tirage 0");
            tapis().keyPressed(51, 0, 0);
            for (int i = 0; i < 5; i++) {
                clicTapis(RouletteBet.straight(3).orElseThrow());
            }
        }, () -> ecoule() > 2.0 && entier("tmoi") == 100 && entier("jetons") == 845
                && tapis().state() != null && tapis().state().code() == RouletteTables.Outcome.ABOVE_MAX.ordinal() + 1,
                () -> "état " + lu + ", écran " + tapis().state(),
                () -> "4 x 25 posés sur le 3 (le maximum de la table : 100), le cinquième refusé : rien n'est pris (845 en main) et "
                        + "l'écran dit « mise trop haute »");
        pas(30, "roulette : le lancer tombe sur le 0 : la mise est perdue", () -> {
            rcon("e2ecasino hater " + coin());
            rcon("e2ecasino hater " + coin());
        }, () -> ecoule() > 2.0 && entier("lancers") == 2 && entier("jetons") == 845 && entier("mises") == 130
                && entier("payes") == 910 && entier("regLancers") == 2 && "IDLE".equals(etat().get("tphase"))
                && "0".equals(etat().get("tnum")),
                () -> "état " + lu,
                () -> "le 0 sort : les 100 jetons du 3 sont perdus (845 en main), 2 lancers, 130 misés, 910 payés : " + lu);
        // 3 ter. La machine à sous (lot C6), jouée avant la mise laissée à la roulette pour que son compte à rebours ne parte pas.
        pas(30, "machine à sous : posée, 300 jetons en main", () -> {
            mc.player.closeContainer();
            rcon("e2ecasino machine " + coin());
            rcon("e2ecasino joueur " + nom() + " 0");
            rcon("e2ecasino jetons " + nom() + " 300");
        }, () -> ecoule() > 2.0 && entier("mbloc") == 1 && entier("mnote") == 1 && entier("jetons") == 300
                && "IDLE".equals(etat().get("mphase")) && entier("mcagnotte") == 20,
                () -> "état " + lu, () -> "machine à sous posée et notée au repos, cagnotte de départ 20 jetons, Dev porte 300 jetons : " + lu);
        ouvrirMachine("machine à sous");
        pas(40, "machine à sous : 100 jetons, trois prunes, la cagnotte grossit", () -> {
            lancersMachine = entier("lancers");
            rcon("e2ecasino sous plum,plum,plum");
            clicJeton(2, 4);
            tirerLevier();
        }, () -> ecoule() > 3.0 && entier("lancers") == lancersMachine + 1 && "IDLE".equals(etat().get("mphase"))
                && entier("jetons") == 200 && entier("mcagnotte") == 22 && machineEcran().state() != null
                && !machineEcran().state().spinning() && machineEcran().state().lastStaked() == 100
                && machineEcran().state().lastPaid() == 0,
                () -> "état " + lu + ", écran " + machineEcran().state(),
                () -> "tour perdu : 100 jetons misés d'un vrai clic et du vrai levier, 200 en main, la cagnotte passe de 20 à 22 "
                        + "(2 % de la mise) ; l'écran dit misé 100, reçu 0");
        pas(40, "machine à sous : 25 jetons, trois BAR paient 2 000", () -> {
            lancersMachine = entier("lancers");
            rcon("e2ecasino sous bar,bar,bar");
            retirerJeton(2, 3);
            tirerLevier();
        }, () -> ecoule() > 3.0 && entier("lancers") == lancersMachine + 1 && "IDLE".equals(etat().get("mphase"))
                && entier("jetons") == 2175 && machineEcran().state() != null && machineEcran().state().lastPaid() == 2000,
                () -> "état " + lu + ", écran " + machineEcran().state(),
                () -> "BAR BAR BAR : 80 fois la mise de 25, 2 000 jetons payés à la fin des rouleaux (2 175 en main)");
        pas(40, "machine à sous : 100 jetons, trois diamants gagnent la cagnotte", () -> {
            lancersMachine = entier("lancers");
            rcon("e2ecasino sous diamond,diamond,diamond");
            clicJeton(2, 3);
            tirerLevier();
        }, () -> ecoule() > 3.0 && entier("lancers") == lancersMachine + 1 && "IDLE".equals(etat().get("mphase"))
                && entier("jetons") == 2099 && entier("mcagnotte") == 20 && machineEcran().state() != null
                && machineEcran().state().lastPaid() == 24,
                () -> "état " + lu + ", écran " + machineEcran().state(),
                () -> "JACKPOT : la cagnotte (22 + 0,5 + 2 jetons de ces deux mises) paie 24 jetons, elle repart du montant de départ "
                        + "(20) ; Dev porte 2 099 jetons");
        pas(30, "machine à sous : une mise trop haute est refusée", () -> {
            clicJeton(2, 1);
            tirerLevier();
        }, () -> ecoule() > 2.0 && entier("jetons") == 2099 && machineEcran().state() != null
                && machineEcran().state().code() == SlotMachines.Outcome.ABOVE_MAX.ordinal() + 1,
                () -> "état " + lu + ", écran " + machineEcran().state(),
                () -> "125 jetons (maximum de la machine : 100) : refusé, rien n'est pris (2 099 en main), l'écran dit « mise trop haute »");
        pas(40, "machine à sous : un dernier tour perdu avant la relance", () -> {
            retirerJeton(2, 1);
            lancersMachine = entier("lancers");
            rcon("e2ecasino sous plum,plum,plum");
            tirerLevier();
        }, () -> ecoule() > 3.0 && entier("lancers") == lancersMachine + 1 && "IDLE".equals(etat().get("mphase"))
                && entier("jetons") == 1999 && entier("mcagnotte") == 22,
                () -> "état " + lu + ", écran " + machineEcran().state(),
                () -> "dernier tour perdu (100 jetons) : la cagnotte vaut 22 jetons, notée pour la relance : " + lu);
        pas(20, "machine à sous : retour à la roulette", () -> {
            mc.player.closeContainer();
            rcon("e2ecasino sous aucun");
            rcon("e2ecasino joueur " + nom() + " 0");
            rcon("e2ecasino jetons " + nom() + " 845");
        }, () -> ecoule() > 2.0 && entier("jetons") == 845, () -> "état " + lu, () -> "845 jetons rendus pour la suite : " + lu);
        ouvrirTable("roulette (relance)");

        // 3 ter. Le blackjack (lot C4), roulette au repos : trois mains aux vrais boutons.
        pas(30, "blackjack : la table posée et 65 jetons en main", () -> {
            mc.player.closeContainer();
            reserve = entier("jetons");
            rcon("e2ecasino bj " + coin());
            rcon("e2ecasino joueur " + nom() + " 0");
            rcon("e2ecasino jetons " + nom() + " 65");
        }, () -> ecoule() > 2.0 && entier("bbloc") == 1 && entier("bnote") == 1 && entier("jetons") == 65
                && "IDLE".equals(etat().get("bphase")) && "IDLE".equals(etat().get("tphase")),
                () -> "état " + lu, () -> "table de blackjack posée et notée (au repos), Dev porte 65 jetons : " + lu);
        ouvrirBlackjack("blackjack");
        pas(30, "blackjack : deux jetons de 5 misés, blackjack d'entrée", () -> {
            lancersAvant = entier("lancers");
            misesAvant = entier("mises");
            payesAvant = entier("payes");
            regAvant = entier("regLancers");
            rcon("e2ecasino bjcartes " + coin() + " 0_8_12_6"); // as et roi pour Dev, 9 et 7 pour la banque
            blackjack().keyPressed(50, 0, 0); // touche 2 : le jeton de 5
            blackjack().betButton().onPress();
            blackjack().betButton().onPress();
        }, () -> ecoule() > 1.5 && entier("jetons") == 55 && entier("bmoi") == 10 && "BETTING".equals(etat().get("bphase"))
                && blackjack().state() != null && blackjack().state().mySeat() == 0 && blackjack().state().remaining() > 0,
                () -> "état " + lu + ", écran " + blackjack().state(),
                () -> "10 unités misées de deux vrais clics : les jetons quittent l'inventaire tout de suite (55 en main), "
                        + "Dev a la place 1 et le compte à rebours est ouvert (" + blackjack().state().remaining() / 20 + " s)");
        pas(20, "blackjack : distribution (échéances avancées par le serveur)", () -> {
            rcon("e2ecasino bjhater " + coin());
            rcon("e2ecasino bjhater " + coin());
        }, () -> ecoule() > 2.0 && "RESULT".equals(etat().get("bphase")) && blackjack().state() != null
                && blackjack().state().seats().size() == 1
                && blackjack().state().seats().get(0).hands().get(0).cards().size() == 2
                && blackjack().state().seats().get(0).hands().get(0).cards().get(0).card() == 0
                && blackjack().state().seats().get(0).hands().get(0).cards().get(1).card() == 12
                && blackjack().state().seats().get(0).hands().get(0).outcome() == 1,
                () -> "état " + lu + ", écran " + blackjack().state(),
                () -> "l'écran montre l'as et le roi de Dev et le verdict « blackjack » : la main est jugée sans qu'il joue");
        pas(20, "blackjack : le paiement du blackjack, 3 contre 2", () -> rcon("e2ecasino bjfin " + coin()),
                () -> ecoule() > 2.0 && "IDLE".equals(etat().get("bphase")) && entier("jetons") == 80
                        && entier("lancers") == lancersAvant + 1 && entier("regLancers") == regAvant + 1
                        && entier("mises") == misesAvant + 10 && entier("payes") == payesAvant + 25
                        && blackjack().state() != null && blackjack().state().lastStaked() == 10
                        && blackjack().state().lastPaid() == 25,
                () -> "état " + lu + ", écran " + blackjack().state(),
                () -> "10 misés, 25 payés (mise + 3 contre 2) : Dev porte 80 jetons, le casino compte 1 manche de plus, 10 misés et "
                        + "25 payés ; l'écran dit misé 10, reçu 25 : " + lu);
        pas(30, "blackjack : un jeton de 5 misé, le double sera possible", () -> {
            rcon("e2ecasino jetons " + nom() + " 10"); // deux jetons de 5 pour la valeur exacte du double
            rcon("e2ecasino bjcartes " + coin() + " 4_9_5_6_12"); // 5 + 6 contre 10 + 7 ; la carte du double : un roi
            blackjack().keyPressed(50, 0, 0);
            blackjack().betButton().onPress();
        }, () -> ecoule() > 2.0 && entier("jetons") == 85 && entier("bmoi") == 5 && "BETTING".equals(etat().get("bphase")),
                () -> "état " + lu, () -> "5 unités misées, 85 en main (dont 2 jetons de 5 pour doubler) : " + lu);
        pas(20, "blackjack : la distribution laisse la main à Dev", () -> {
            rcon("e2ecasino bjhater " + coin());
            rcon("e2ecasino bjhater " + coin());
        }, () -> ecoule() > 2.0 && "PLAYING".equals(etat().get("bphase")) && blackjack().state() != null
                && blackjack().state().turnSeat() == 0 && blackjack().doubleButton().active && blackjack().hitButton().active
                && blackjack().standButton().active && !blackjack().splitButton().active,
                () -> "état " + lu + ", écran " + blackjack().state(),
                () -> "c'est son tour : Tirer, Rester et Doubler sont actifs, Partager grisé (5 et 6 ne font pas une paire)");
        pas(20, "blackjack : doubler (vrai bouton)", () -> blackjack().doubleButton().onPress(),
                () -> ecoule() > 2.0 && entier("jetons") == 80 && entier("bmoi") == 10,
                () -> "état " + lu + ", écran " + blackjack().state(),
                () -> "doubler prend un jeton de 5 de plus exactement : 80 en main, 10 sur la table");
        pas(20, "blackjack : la banque reste sur 17, le double est payé", () -> rcon("e2ecasino bjfin " + coin()),
                () -> ecoule() > 2.0 && "IDLE".equals(etat().get("bphase")) && entier("jetons") == 100
                        && entier("lancers") == lancersAvant + 2 && entier("regLancers") == regAvant + 2
                        && entier("mises") == misesAvant + 20 && entier("payes") == payesAvant + 45
                        && blackjack().state() != null && blackjack().state().lastStaked() == 10
                        && blackjack().state().lastPaid() == 20,
                () -> "état " + lu + ", écran " + blackjack().state(),
                () -> "21 contre 17 : la mise doublée (10) paie 20, Dev porte 100 jetons ; le casino compte 2 manches, 20 misés, "
                        + "45 payés : " + lu);
        pas(30, "blackjack : une mise trop haute est refusée", () -> {
            rcon("e2ecasino joueur " + nom() + " 0");
            rcon("e2ecasino jetons " + nom() + " 100"); // 4 jetons de 25 : la composition des gains précédents varie
            blackjack().keyPressed(51, 0, 0); // touche 3 : le jeton de 25
            for (int i = 0; i < 5; i++) {
                blackjack().betButton().onPress();
            }
        }, () -> ecoule() > 2.0 && entier("bmoi") == 100 && entier("jetons") == 0 && blackjack().state() != null
                && blackjack().state().code() == BlackjackTables.Outcome.ABOVE_MAX.ordinal() + 1,
                () -> "état " + lu + ", écran " + blackjack().state(),
                () -> "4 x 25 misés (le maximum de la table : 100), le cinquième refusé : l'écran dit « mise trop haute »");
        pas(20, "blackjack : Tout reprendre (vrai bouton)", () -> blackjack().takeBackButton().onPress(),
                () -> ecoule() > 2.0 && entier("bmoi") == 0 && entier("jetons") == 100 && "IDLE".equals(etat().get("bphase")),
                () -> "état " + lu, () -> "la mise est reprise en entier (100 jetons) et la table se rendort : " + lu);
        pas(20, "blackjack : les jetons rendus à la roulette", () -> {
            mc.player.closeContainer();
            rcon("e2ecasino joueur " + nom() + " 0");
            rcon("e2ecasino jetons " + nom() + " " + reserve);
        }, () -> ecoule() > 2.0 && entier("jetons") == reserve, () -> "état " + lu + ", réserve " + reserve, null);
        ouvrirTable("roulette (reprise)");
        // 3 ter. Le duel de dés (lot C5).
        pas(30, "dés : la table posée, l'adversaire en place avec 100 jetons", () -> {
            mc.player.closeContainer();
            rcon("e2ecasino des " + coin());
            rcon("e2ecasino desadv " + coin() + " 100");
            rcon("e2ecasino destirage 6 6 1 1 3 4 6 1 2 2 5 6");
        }, () -> ecoule() > 2.0 && entier("dbloc") == 1 && entier("dnote") == 1 && "IDLE".equals(etat().get("dphase"))
                && entier("dadvj") == 100,
                () -> "état " + lu, () -> "table de dés posée et notée (au repos), l'adversaire attend avec 100 jetons : " + lu);
        ouvrirDes("dés");
        defiDeDes("dés, premier duel", 4);
        pas(30, "dés, premier duel : Dev lance (6 et 6)", () -> des().throwButton().onPress(),
                () -> ecoule() > 1.5 && entier("dlances") == 1 && desLances(0, 6, 6) && !des().throwButton().active,
                () -> "état " + lu + ", écran " + des().state(),
                () -> "Dev lance d'un vrai clic : le serveur tire 6 et 6 (imposés pour fixer les montants), l'écran reçoit les mêmes faces ; "
                        + "plus de bouton actif : un seul lancer par tour");
        pas(30, "dés, premier duel : l'adversaire lance (1 et 1) : Dev gagne", () -> rcon("e2ecasino deslancer " + coin()),
                () -> ecoule() > 1.0 && "RESULT".equals(etat().get("dphase")) && entier("dgagnant") == 0
                        && des().state() != null && des().state().winner() == 0 && desLances(1, 1, 1),
                () -> "état " + lu + ", écran " + des().state(),
                () -> "12 contre 2 : Dev gagne, l'écran le dit (place 1) ; rien n'est encore payé (" + (desJetons - 20) + " en main)");
        pas(30, "dés, premier duel : le vrai paiement du serveur à la fin du résultat", () -> {},
                () -> entier("jetons") == desJetons - 20 + 38 && entier("lancers") == desLancers + 1
                        && entier("mises") == desMises + 40 && entier("payes") == desPayes + 38
                        && entier("regLancers") == desRegistre + 1 && "IDLE".equals(etat().get("dphase"))
                        && entier("dadvj") == 80 && des().state() != null && des().state().lastStaked() == 20L
                        && des().state().lastPaid() == 38L,
                () -> "état " + lu + ", écran " + des().state(),
                () -> "pot de 40, commission de 2 (5 %) : Dev reçoit 38 (" + lu.get("jetons") + " en main), l'adversaire n'a plus que 80 ; "
                        + "le casino compte 1 duel de plus (40 misés, 38 payés) et le registre le note ; l'écran dit misé 20, reçu 38");
        defiDeDes("dés, second duel", 2);
        pas(30, "dés, second duel : Dev lance (3 et 4)", () -> des().throwButton().onPress(),
                () -> ecoule() > 1.5 && entier("dlances") == 1 && desLances(0, 3, 4),
                () -> "état " + lu + ", écran " + des().state(), () -> "Dev lance : 3 et 4, soit 7");
        pas(30, "dés, second duel : l'adversaire lance (6 et 1) : égalité", () -> rcon("e2ecasino deslancer " + coin()),
                () -> ecoule() > 1.0 && "TIE".equals(etat().get("dphase")) && des().state() != null
                        && des().state().phase() == DiceTable.Phase.TIE.ordinal(),
                () -> "état " + lu + ", écran " + des().state(), () -> "7 contre 7 : égalité, rien n'est payé, l'écran l'annonce");
        pas(30, "dés, second duel : l'égalité relance les deux joueurs", () -> {},
                () -> "ROLLING".equals(etat().get("dphase")) && entier("degal") == 1 && entier("dlances") == 0 && entier("dpot") == 20
                        && des().state() != null && des().state().ties() == 1 && des().state().canThrow()
                        && entier("lancers") == desLancers,
                () -> "état " + lu + ", écran " + des().state(),
                () -> "après quelques secondes les dés sont retirés et les deux joueurs relancent (1 égalité, pot de 20 intact, aucun duel noté)");
        pas(30, "dés, second duel : Dev relance (2 et 2)", () -> des().throwButton().onPress(),
                () -> ecoule() > 1.5 && entier("dlances") == 1 && desLances(0, 2, 2),
                () -> "état " + lu + ", écran " + des().state(), () -> "Dev relance : 2 et 2, soit 4");
        pas(30, "dés, second duel : l'adversaire relance (5 et 6) : l'adversaire gagne", () -> rcon("e2ecasino deslancer " + coin()),
                () -> ecoule() > 1.0 && "RESULT".equals(etat().get("dphase")) && entier("dgagnant") == 1
                        && des().state() != null && des().state().winner() == 1,
                () -> "état " + lu + ", écran " + des().state(), () -> "4 contre 11 : la place 2 gagne");
        pas(30, "dés, second duel : le paiement va à l'adversaire", () -> {},
                () -> entier("jetons") == desJetons - 10 && entier("lancers") == desLancers + 1 && entier("mises") == desMises + 20
                        && entier("payes") == desPayes + 19 && entier("regLancers") == desRegistre + 1
                        && "IDLE".equals(etat().get("dphase")) && entier("dadvj") == 89 && des().state() != null
                        && des().state().lastStaked() == 10L && des().state().lastPaid() == 0L,
                () -> "état " + lu + ", écran " + des().state(),
                () -> "Dev perd ses 10 (" + lu.get("jetons") + " en main), l'adversaire reçoit 19 (pot de 20, commission de 1 : 5 % arrondis vers le bas) "
                        + "et a 89 ; le casino compte 1 duel de plus (20 misés, 19 payés) ; l'écran dit misé 10, reçu 0");
        pas(15, "dés : tirage remis, retour à la roulette", () -> {
            mc.player.closeContainer();
            rcon("e2ecasino destirage reset");
        }, () -> ecoule() > 1.0, () -> "", null);
        ouvrirTable("roulette, retour");
        triche();
        ouvrirTable("roulette, après le contrôle");
        pas(30, "roulette : une mise laissée sur le tapis pour la relance", () -> {
            // Les duels de dés ont usé les jetons de 5 de Dev (la mise de 10 en demande deux) : deux de plus, puis le compte du moment.
            rcon("e2ecasino cinq " + nom() + " 2");
            desJetons = entier("jetons");
            rcon("e2ecasino tirage 22");
            tapis().keyPressed(50, 0, 0);
            clicTapis(RouletteBet.straight(22).orElseThrow());
            clicTapis(RouletteBet.straight(22).orElseThrow());
        }, () -> ecoule() > 2.0 && entier("tmoi") == 10 && entier("jetons") == desJetons - 10 && "BETTING".equals(etat().get("tphase")),
                () -> "état " + lu, () -> "10 jetons sur le 22, compte à rebours ouvert : " + lu);

        // 4. Pour la relance : l'état noté, la salle laissée en place.
        pas(30, "casino : sortie", () -> {
            mc.player.closeContainer();
            for (String cle : new String[] {"coffre", "vendus", "rachetes", "lignes", "pnj", "refus", "alertes", "lancers",
                    "mises", "payes", "regLancers", "tmoi", "mcagnotte"}) {
                MEMOIRE.setProperty(cle, String.valueOf(entier(cle)));
            }
            MEMOIRE.setProperty("truque", String.valueOf(etat().get("truque")));
            MEMOIRE.setProperty("role", role);
            MEMOIRE.setProperty("x", String.valueOf(origine.getX()));
            MEMOIRE.setProperty("z", String.valueOf(origine.getZ()));
            try (var w = Files.newBufferedWriter(fichier(), StandardCharsets.UTF_8)) {
                MEMOIRE.store(w, "etape du casino");
            } catch (IOException e) {
                LOG.error("[e2e] {} non ecrit", FICHIER, e);
            }
            rangerSac(false);
        }, () -> ecoule() > 2.0 && mc.player.hasPermissions(2), () -> "op " + mc.player.hasPermissions(2),
                () -> "au disque pour la relance : coffre " + MEMOIRE.getProperty("coffre") + ", "
                        + MEMOIRE.getProperty("vendus") + " vendus, " + MEMOIRE.getProperty("rachetes") + " rachetés, "
                        + MEMOIRE.getProperty("lignes") + " lignes au registre");
    }

    /**
     * Lot C8 (features 122 et 123) : Dev n'est d'abord que client, il ne voit pas l'onglet caché ; nommé gérant, il truque la
     * roulette avec les vrais boutons ; devenu policier, il contrôle la table avec le contrôleur d'équité et dresse le
     * procès-verbal. La preuve statistique est celle des GameTests et de JUnit ; ici, les gestes, les paquets et les écrans.
     */
    private static void triche() {
        pas(15, "triche : un client ne voit pas l'onglet du gérant", () -> {},
                () -> ecoule() > 1.0 && mc.screen instanceof RouletteScreen && coulisses() != null && !coulisses().visible,
                () -> "écran " + mc.screen + ", onglet " + coulisses(),
                () -> "l'écran de la roulette d'un client n'a aucun onglet visible");
        pas(15, "triche : Dev nommé gérant du casino", () -> {
            mc.player.closeContainer();
            rcon("casino statut add " + nom() + " Etape-Casino");
        }, () -> ecoule() > 1.0, () -> "", null);
        ouvrirTable("roulette, gérant");
        pas(30, "triche : le gérant voit l'onglet « Coulisses »", () -> {},
                () -> ecoule() > 1.0 && coulisses() != null && coulisses().visible,
                () -> "onglet " + coulisses(), () -> "le serveur a répondu au gérant : l'onglet caché apparaît");
        pas(20, "triche : réglage « en faveur du casino », fort, appliqué avec les vrais boutons", () -> {
            coulisses().onPress();
            appuyer(0, 1); // mode : normal -> casino
            appuyer(1, 2); // force : légère -> forte
            appuyer(2, 1); // « Appliquer »
        }, () -> ecoule() > 2.0 && "HOUSE:STRONG".equals(etat().get("truque"))
                && mc.screen instanceof dev.oneforallsurvival.casino.client.RiggingScreen,
                () -> "état " + lu + ", écran " + mc.screen,
                () -> "le serveur tient le réglage HOUSE, fort : " + lu.get("truque"));
        pas(15, "triche : Dev quitte la table et devient policier, contrôleur en main", () -> {
            appuyer(3, 1); // « Retour »
            mc.player.closeContainer();
            mc.setScreen(null);
            rcon("casino statut remove " + nom() + " Etape-Casino");
            rcon("role set " + nom() + " policier");
            rcon("item replace entity " + nom() + " hotbar.0 with oneforallsurvival:fairness_tester");
            mc.player.getInventory().selected = 0;
        }, () -> ecoule() > 1.5 && mc.player.getMainHandItem().is(CasinoRegistry.FAIRNESS_TESTER.get()),
                () -> "main " + mc.player.getMainHandItem(), null);
        pas(15, "triche : viser la table", () -> viser(new Vec3(origine.getX() + 4.5, Y + 1.85, origine.getZ() + 5.5)),
                () -> ecoule() > 1.0, () -> "", null);
        pas(30, "triche : le contrôle d'un vrai clic droit, puis le rapport", E2eCasino::clicDroit,
                () -> mc.screen instanceof dev.oneforallsurvival.casino.client.FairReportScreen s && ecoule() > 4.0
                        && s.report().setting().mode() == dev.oneforallsurvival.casino.fairness.RigSetting.Mode.HOUSE
                        && s.report().setting().strength() == dev.oneforallsurvival.casino.fairness.RigSetting.Strength.STRONG
                        && nom().equals(s.report().setBy()) && !s.report().history().isEmpty(),
                () -> "écran " + mc.screen + ", regard sur " + mc.hitResult,
                () -> "après quelques secondes, le rapport dit : réglage en faveur du casino, fort, posé par " + nom()
                        + ", avec son historique");
        pas(20, "triche : le procès-verbal", () -> appuyer(0, 1),
                () -> ecoule() > 1.5 && mc.player.getInventory().items.stream()
                        .anyMatch(s -> s.is(CasinoRegistry.FAIRNESS_REPORT.get())),
                () -> "inventaire sans procès-verbal", () -> "le procès-verbal est dans l'inventaire du policier");
        pas(15, "triche : Dev rangé, redevenu citoyen", () -> {
            mc.setScreen(null);
            rcon("clear " + nom() + " oneforallsurvival:fairness_tester");
            rcon("clear " + nom() + " oneforallsurvival:fairness_report");
            rcon("role set " + nom() + " citoyen");
        }, () -> ecoule() > 1.0, () -> "", null);
    }

    /** L'onglet caché de l'écran de jeu ouvert, ou rien. */
    private static Button coulisses() {
        if (mc.screen == null) {
            return null;
        }
        String libelle = net.minecraft.network.chat.Component.translatable("gui.oneforallsurvival.casino.fair.tab").getString();
        return mc.screen.children().stream().filter(Button.class::isInstance).map(Button.class::cast)
                .filter(b -> libelle.equals(b.getMessage().getString())).findFirst().orElse(null);
    }

    /** Dev rendu à son sac, à son rôle et opérateur. {@code tout} : la salle retirée aussi. */
    private static void rangerSac(boolean tout) {
        rcon("op " + nom());
        rcon("clear " + nom());
        rcon("e2ecasino joueur " + nom() + " 0");
        rcon("e2epaillasse sac_rendre " + nom());
        rcon("role set " + nom() + " " + role);
        rcon("tp " + nom() + " " + (origine.getX() - 8.5) + " " + (Y + 1) + " " + (origine.getZ() + 2.5));
        if (tout) {
            rcon("e2ecasino ranger " + coin());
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
        pas(60, "casino : après la relance du serveur", () -> {
            MEMOIRE.clear();
            try (var r = Files.newBufferedReader(fichier(), StandardCharsets.UTF_8)) {
                MEMOIRE.load(r);
            } catch (IOException e) {
                throw new IllegalStateException(FICHIER + " illisible : le premier passage n'a pas été joué", e);
            }
            origine = new BlockPos(Integer.parseInt(MEMOIRE.getProperty("x")), Y, Integer.parseInt(MEMOIRE.getProperty("z")));
            role = MEMOIRE.getProperty("role");
            rcon("e2epaillasse sac_garder " + nom());
            rcon("gamemode spectator " + nom());
            rcon("tp " + nom() + " " + (origine.getX() + 4.5) + " " + (Y + 1) + " " + (origine.getZ() + 3.5) + " 0 0");
            rcon("clear " + nom());
            rcon("e2ecasino joueur " + nom() + " 1000");
            rcon("gamemode survival " + nom());
            rcon("role set " + nom() + " citoyen");
            rcon("deop " + nom());
        }, () -> ecoule() > 4.0 && !mc.player.hasPermissions(2) && mc.player.onGround()
                && entier("casino") == 1 && entier("bloc") == 1 && entier("note") == 1
                && String.valueOf(etat().get("truque")).equals(MEMOIRE.getProperty("truque"))
                && String.valueOf(entier("coffre")).equals(MEMOIRE.getProperty("coffre"))
                && String.valueOf(entier("vendus")).equals(MEMOIRE.getProperty("vendus"))
                && String.valueOf(entier("rachetes")).equals(MEMOIRE.getProperty("rachetes"))
                && entier("lignes") == Long.parseLong(MEMOIRE.getProperty("lignes")) + 1
                && String.valueOf(entier("pnj")).equals(MEMOIRE.getProperty("pnj"))
                && entier("bbloc") == 1 && entier("bnote") == 1 && entier("bmoi") == 0 && "IDLE".equals(etat().get("bphase"))
                && entier("mbloc") == 1 && entier("mnote") == 1 && "IDLE".equals(etat().get("mphase"))
                && String.valueOf(entier("mcagnotte")).equals(MEMOIRE.getProperty("mcagnotte"))
                && entier("tbloc") == 1 && entier("tnote") == 1 && entier("tmoi") == 0 && "IDLE".equals(etat().get("tphase"))
                && entier("dbloc") == 1 && entier("dnote") == 1 && "IDLE".equals(etat().get("dphase"))
                && entier("lancers") == Long.parseLong(MEMOIRE.getProperty("lancers")) + 1
                && entier("regLancers") == Long.parseLong(MEMOIRE.getProperty("regLancers")) + 1
                && entier("mises") == Long.parseLong(MEMOIRE.getProperty("mises")) + 10
                && entier("payes") - Long.parseLong(MEMOIRE.getProperty("payes")) == (entier("tnum") == 22 ? 360 : 0),
                () -> "lu " + lu + ", attendu " + MEMOIRE,
                () -> "après la relance : casino, coffre posé, " + lu.get("pnj") + " PNJ, coffre " + lu.get("coffre")
                        + ", " + lu.get("lignes") + " lignes au registre, tout relu du disque ; la table relue a tiré toute seule le "
                        + lu.get("tnum") + " (vrai tirage du serveur) et payé la mise de 10 jetons laissée avant l'arrêt : "
                        + lu.get("payes") + " jetons payés en tout ; la table de blackjack relue est posée, notée et au repos ; la machine à sous est relue au repos avec sa cagnotte de "
                        + lu.get("mcagnotte") + " jetons");
        ouvrir("casino vendeur après la relance", true, () -> "le PNJ relu du disque s'ouvre encore d'un vrai clic droit");
        pas(30, "casino : un achat de 5 jetons après la relance", () -> {
            appuyer(PLUS_1, 5);
            appuyer(ACTION, 1);
        }, () -> ecoule() > 1.0 && entier("jetons") == 5 && entier("pieces") == 950
                && entier("coffre") == Long.parseLong(MEMOIRE.getProperty("coffre")) + 50
                && entier("vendus") == Long.parseLong(MEMOIRE.getProperty("vendus")) + 5,
                () -> "état " + lu + ", attendu coffre " + MEMOIRE.getProperty("coffre") + " + 50",
                () -> "achat de 5 jetons après la relance : le coffre gagne exactement 50 cuivres, le client perd 50");
        ouvrirBlackjack("blackjack après la relance");
        pas(30, "blackjack : une main après la relance, 5 misés", () -> {
            rcon("e2ecasino jetons " + nom() + " 20");
            lancersAvant = entier("lancers");
            payesAvant = entier("payes");
            rcon("e2ecasino bjcartes " + coin() + " 0_8_12_6");
            blackjack().keyPressed(50, 0, 0);
            blackjack().betButton().onPress();
        }, () -> ecoule() > 2.0 && entier("jetons") == 20 && entier("bmoi") == 5 && "BETTING".equals(etat().get("bphase")),
                () -> "état " + lu, () -> "la table relue accepte une mise : 5 misés, 20 en main : " + lu);
        pas(20, "blackjack : la main se joue et se paie après la relance", () -> {
            rcon("e2ecasino bjhater " + coin());
            rcon("e2ecasino bjhater " + coin());
            rcon("e2ecasino bjfin " + coin());
        }, () -> ecoule() > 2.0 && "IDLE".equals(etat().get("bphase")) && entier("jetons") == 32
                && entier("lancers") == lancersAvant + 1 && entier("payes") == payesAvant + 12,
                () -> "état " + lu,
                () -> "blackjack d'entrée après la relance : 5 misés, 12 payés (5 + 7, la moitié arrondie vers le bas) : Dev porte 32 "
                        + "jetons et le casino compte la manche : " + lu);
        pas(20, "casino : rangement", () -> {
            mc.player.closeContainer();
            rcon("e2ecasino tirage -1");
            rangerSac(true);
        }, () -> ecoule() > 2.0 && mc.player.hasPermissions(2), () -> "Dev pas rendu opérateur", null);
    }
}
