package dev.oneforallsurvival.dev;

import dev.oneforallsurvival.medical.AssaultTraces;
import dev.oneforallsurvival.medical.DownedService;
import dev.oneforallsurvival.medical.DownedState;
import ichttt.mods.firstaid.api.enums.EnumPlayerPart;
import java.util.List;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.ServerOpListEntry;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/**
 * Achever un joueur à terre (lot M2, tâche 2 ; cahier, 38 B) : le coup d'un vrai joueur ne tue pas, ne rallonge ni ne
 * raccourcit le temps, interrompt le soin en cours, et laisse une trace cachée (une ligne par agresseur et par mise à
 * terre, le nombre de coups compté). Seule l'équipe (niveau 2) lit les traces et relève par commande.
 */
@GameTestHolder("oneforallsurvival")
@PrefixGameTestTemplate(false)
public final class AcheverGameTests {

    private static final String LOT = "medecin_achever";
    private static final float EPS = 1e-3f;

    private AcheverGameTests() {}

    @AfterBatch(batch = LOT)
    public static void apres(ServerLevel level) {
        SoinsGameTests.apres(level);
    }

    private static AssaultTraces traces(GameTestHelper helper) {
        return AssaultTraces.get(helper.getLevel().getServer());
    }

    private static long lignes(GameTestHelper helper, JoueurDeTest victime, AssaultTraces.Kind kind) {
        return traces(helper).of(victime.uuid()).stream().filter(t -> t.kind() == kind).count();
    }

    private static void coup(GameTestHelper helper, ServerPlayer agresseur, ServerPlayer victime) {
        helper.assertTrue(BlesseGameTests.avecJcJ(helper, () -> BlesseGameTests.frapper(victime,
                victime.damageSources().playerAttack(agresseur), 1000f)), "le coup doit porter");
    }

    /** Achever ne tue pas et ne retire rien : vivant, à terre, parties et effet inchangés. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void acheverNeTuePas(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            JoueurDeTest victime = BlesseGameTests.joueur(s, "ac_vict", 2.5, 3.5);
            ServerPlayer agresseur = BlesseGameTests.joueur(s, "ac_agr", 5.5, 3.5).joueur();
            ATerreGameTests.coupMortel(helper, agresseur, victime.joueur());
            ATerreGameTests.estATerre(helper, victime.joueur(), "avant d'achever");
            List<Float> avant = ATerreGameTests.parties(victime.joueur());
            for (int i = 0; i < 6; i++) {
                coup(helper, agresseur, victime.joueur());
            }
            ATerreGameTests.estATerre(helper, victime.joueur(), "achevé six fois");
            helper.assertTrue(avant.equals(ATerreGameTests.parties(victime.joueur())),
                    "rien ne part : " + avant + " → " + ATerreGameTests.parties(victime.joueur()));
        } finally {
            s.ranger();
        }
        helper.succeed();
    }

    /** Un coup ne change pas le temps restant (même instant), et le temps continue de descendre ensuite. */
    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 200)
    public static void acheverNeRallongePas(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        JoueurDeTest victime = BlesseGameTests.joueur(s, "ac_temps", 2.5, 3.5);
        ServerPlayer agresseur = BlesseGameTests.joueur(s, "ac_temps_a", 5.5, 3.5).joueur();
        ATerreGameTests.coupMortel(helper, agresseur, victime.joueur());
        int[] mesures = new int[3];
        helper.startSequence()
                .thenIdle(10)
                .thenExecute(() -> {
                    mesures[0] = DownedState.get(victime.joueur()).orElseThrow().ticksLeft();
                    coup(helper, agresseur, victime.joueur());
                    mesures[1] = DownedState.get(victime.joueur()).orElseThrow().ticksLeft();
                    helper.assertTrue(mesures[0] == mesures[1], "le coup ne touche pas au temps : " + mesures[0] + " → "
                            + mesures[1]);
                })
                .thenIdle(10)
                .thenExecute(() -> {
                    try {
                        mesures[2] = DownedState.get(victime.joueur()).orElseThrow().ticksLeft();
                        helper.assertTrue(mesures[2] < mesures[1], "le temps descend toujours : " + mesures[1] + " → "
                                + mesures[2]);
                        helper.assertTrue(mesures[2] > 0 && DownedService.isDowned(victime.joueur()), "toujours à terre");
                    } finally {
                        s.ranger();
                    }
                })
                .thenSucceed();
    }

    /** La mise à terre laisse sa ligne : agresseur, victime, objet tenu, type de dégât, lieu. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void uneMiseATerreLaisseUneTrace(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            JoueurDeTest victime = BlesseGameTests.joueur(s, "ac_dt", 2.5, 3.5);
            JoueurDeTest agresseur = BlesseGameTests.joueur(s, "ac_dt_a", 5.5, 3.5);
            agresseur.joueur().setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_SWORD));
            ATerreGameTests.coupMortel(helper, agresseur.joueur(), victime.joueur());
            List<AssaultTraces.Trace> lignes = traces(helper).of(victime.uuid());
            helper.assertTrue(lignes.size() == 1, "une ligne : " + lignes);
            AssaultTraces.Trace t = lignes.get(0);
            helper.assertTrue(t.kind() == AssaultTraces.Kind.DOWNED, "nature DOWNED : " + t);
            helper.assertTrue(t.aggressor().equals(agresseur.uuid()) && t.victim().equals(victime.uuid()),
                    "agresseur et victime");
            helper.assertTrue("minecraft:iron_sword".equals(t.item().toString()), "objet tenu : " + t.item());
            helper.assertTrue("minecraft:player_attack".equals(t.damageType().toString()), "type : " + t.damageType());
            helper.assertTrue(t.dimension().equals(helper.getLevel().dimension().location())
                    && t.pos().equals(victime.joueur().blockPosition()), "lieu : " + t.dimension() + " " + t.pos());
            helper.assertTrue(t.hits() == 1 && t.epochMillis() > 0L, "un coup, date réelle posée : " + t);
        } finally {
            s.ranger();
        }
        helper.succeed();
    }

    /** Achever laisse une ligne FINISHED, distincte de la DOWNED. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void acheverLaisseUneTrace(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            JoueurDeTest victime = BlesseGameTests.joueur(s, "ac_fin", 2.5, 3.5);
            JoueurDeTest agresseur = BlesseGameTests.joueur(s, "ac_fin_a", 5.5, 3.5);
            JoueurDeTest tiers = BlesseGameTests.joueur(s, "ac_fin_t", 5.5, 5.5);
            ATerreGameTests.coupMortel(helper, agresseur.joueur(), victime.joueur());
            helper.assertTrue(lignes(helper, victime, AssaultTraces.Kind.FINISHED) == 0, "pas d'achèvement encore");
            coup(helper, tiers.joueur(), victime.joueur());
            List<AssaultTraces.Trace> finies = traces(helper).of(victime.uuid()).stream()
                    .filter(t -> t.kind() == AssaultTraces.Kind.FINISHED).toList();
            helper.assertTrue(finies.size() == 1 && finies.get(0).hits() == 1
                    && finies.get(0).aggressor().equals(tiers.uuid()), "une ligne FINISHED au nom du tiers : " + finies);
            helper.assertTrue(lignes(helper, victime, AssaultTraces.Kind.DOWNED) == 1, "la DOWNED reste seule de sa nature");
        } finally {
            s.ranger();
        }
        helper.succeed();
    }

    /** Dix coups du même joueur : une seule ligne, dix coups comptés ; un autre joueur ouvre la sienne. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void frapperEnBoucleNeFaitQuUneLigne(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            JoueurDeTest victime = BlesseGameTests.joueur(s, "ac_boucle", 2.5, 3.5);
            JoueurDeTest agresseur = BlesseGameTests.joueur(s, "ac_boucle_a", 5.5, 3.5);
            JoueurDeTest autre = BlesseGameTests.joueur(s, "ac_boucle_b", 5.5, 5.5);
            ATerreGameTests.coupMortel(helper, agresseur.joueur(), victime.joueur());
            for (int i = 0; i < 10; i++) {
                coup(helper, agresseur.joueur(), victime.joueur());
            }
            coup(helper, autre.joueur(), victime.joueur());
            List<AssaultTraces.Trace> lignes = traces(helper).of(victime.uuid());
            helper.assertTrue(lignes.size() == 3, "mise à terre + une ligne par agresseur : " + lignes);
            AssaultTraces.Trace dix = lignes.stream().filter(t -> t.kind() == AssaultTraces.Kind.FINISHED
                    && t.aggressor().equals(agresseur.uuid())).findFirst().orElse(null);
            helper.assertTrue(dix != null && dix.hits() == 10, "dix coups comptés : " + dix);
            helper.assertTrue(lignes.stream().anyMatch(t -> t.kind() == AssaultTraces.Kind.FINISHED
                    && t.aggressor().equals(autre.uuid()) && t.hits() == 1), "l'autre agresseur a sa ligne");
        } finally {
            s.ranger();
        }
        helper.succeed();
    }

    /** Un coup d'un joueur interrompt le soin qu'un citoyen donne au joueur à terre (E8). */
    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 200)
    public static void acheverInterromptLeSoinEnCours(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        JoueurDeTest soignant = BlesseGameTests.joueur(s, "ac_soin_s", 2.5, 3.5);
        JoueurDeTest patient = BlesseGameTests.joueur(s, "ac_soin_p", 4.5, 3.5);
        JoueurDeTest agresseur = BlesseGameTests.joueur(s, "ac_soin_a", 5.5, 5.5);
        helper.startSequence()
                .thenExecute(() -> {
                    ATerreGameTests.coupMortel(helper, agresseur.joueur(), patient.joueur());
                    dev.oneforallsurvival.medical.FirstAidBody.set(patient.joueur(), EnumPlayerPart.LEFT_ARM, 0.5f);
                    SoinsGameTests.ouvrir(helper, soignant, patient, 3);
                    helper.assertTrue(SoinsGameTests.choisir(soignant, patient, EnumPlayerPart.LEFT_ARM),
                            "le soin d'un joueur à terre part");
                })
                .thenIdle(5)
                .thenExecute(() -> {
                    helper.assertTrue(dev.oneforallsurvival.medical.TreatmentService.running(soignant.uuid())
                            .isPresent(), "soin en cours");
                    coup(helper, agresseur.joueur(), patient.joueur());
                    helper.assertTrue(dev.oneforallsurvival.medical.TreatmentService.running(soignant.uuid())
                            .isEmpty(), "achevé : soin arrêté net");
                })
                .thenIdle(30)
                .thenExecute(() -> {
                    try {
                        helper.assertTrue(soignant.joueur().getMainHandItem().getCount() == 3,
                                "rien de consommé : " + soignant.joueur().getMainHandItem());
                        helper.assertTrue(DownedService.isDowned(patient.joueur()), "toujours à terre");
                        helper.assertTrue(Math.abs(BlesseGameTests.vie(patient.joueur(), EnumPlayerPart.LEFT_ARM) - 0.5f)
                                < EPS, "rien de soigné");
                    } finally {
                        s.ranger();
                    }
                })
                .thenSucceed();
    }

    private static CommandSourceStack source(JoueurDeTest j, int niveau) {
        return j.joueur().createCommandSourceStack().withPermission(niveau);
    }

    /**
     * Seule l'équipe (niveau 2) lit les traces : refusé à 0 et à 1, aucun message ne contient le nom de l'agresseur ;
     * l'équipe le lit.
     */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void seulLEquipeLitLesTraces(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        MinecraftServer serveur = helper.getLevel().getServer();
        JoueurDeTest victime = BlesseGameTests.joueur(s, "ac_cmd_v", 2.5, 3.5);
        JoueurDeTest agresseur = BlesseGameTests.joueur(s, "ac_cmd_a", 5.5, 3.5);
        JoueurDeTest equipe = BlesseGameTests.joueur(s, "ac_cmd_e", 5.5, 5.5);
        serveur.getPlayerList().getOps().add(new ServerOpListEntry(equipe.joueur().getGameProfile(), 4, false));
        try {
            ATerreGameTests.coupMortel(helper, agresseur.joueur(), victime.joueur());
            String nom = agresseur.joueur().getGameProfile().getName();
            for (String commande : List.of("medical traces", "medical traces @a[name=" + victime.joueur().getGameProfile().getName() + "]")) {
                for (int niveau : new int[] {0, 1}) {
                    victime.composantsRecus();
                    helper.assertTrue(serveur.getCommands().performPrefixedCommand(source(victime, niveau), commande)
                            == 0, "refusé au niveau " + niveau + " : " + commande);
                    for (Component c : victime.composantsRecus()) {
                        helper.assertTrue(!c.toString().contains(nom), "aucun nom d'agresseur au niveau " + niveau
                                + " : " + c);
                    }
                }
            }
            equipe.composantsRecus();
            helper.assertTrue(serveur.getCommands().performPrefixedCommand(source(equipe, 2), "medical traces @a[name="
                    + victime.joueur().getGameProfile().getName() + "]") > 0, "l'équipe lit");
            List<Component> lus = equipe.composantsRecus();
            helper.assertTrue(lus.stream().anyMatch(c -> c.toString().contains(nom)),
                    "l'équipe voit le nom de l'agresseur : " + lus);
        } finally {
            serveur.getPlayerList().getOps().remove(equipe.joueur().getGameProfile());
            s.ranger();
        }
        helper.succeed();
    }

    /** {@code /medical revive} relève un joueur à terre (niveau 2) ; refusé en dessous ; sans effet sur un joueur debout. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void lEquipeReleveParCommande(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        MinecraftServer serveur = helper.getLevel().getServer();
        JoueurDeTest victime = BlesseGameTests.joueur(s, "ac_rev_v", 2.5, 3.5);
        JoueurDeTest agresseur = BlesseGameTests.joueur(s, "ac_rev_a", 5.5, 3.5);
        try {
            ATerreGameTests.coupMortel(helper, agresseur.joueur(), victime.joueur());
            String commande = "medical revive " + victime.joueur().getGameProfile().getName();
            helper.assertTrue(serveur.getCommands().performPrefixedCommand(source(agresseur, 1), commande) == 0,
                    "refusé au niveau 1");
            helper.assertTrue(DownedService.isDowned(victime.joueur()), "toujours à terre après le refus");
            helper.assertTrue(serveur.getCommands().performPrefixedCommand(source(agresseur, 2), commande) == 1,
                    "relevé au niveau 2");
            ATerreGameTests.pasATerre(helper, victime.joueur(), "relevé par l'équipe");
            helper.assertTrue(victime.joueur().isAlive(), "vivant");
            helper.assertTrue(serveur.getCommands().performPrefixedCommand(source(agresseur, 2), commande) == 0,
                    "un joueur debout : rien à relever");
        } finally {
            s.ranger();
        }
        helper.succeed();
    }
}
