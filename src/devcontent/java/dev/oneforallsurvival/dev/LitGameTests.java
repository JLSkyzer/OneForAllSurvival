package dev.oneforallsurvival.dev;

import dev.oneforallsurvival.hospital.lying.LyingService;
import dev.oneforallsurvival.hospital.lying.LyingState;
import dev.oneforallsurvival.hospital.ward.BedService;
import dev.oneforallsurvival.medical.BodyWounds;
import dev.oneforallsurvival.medical.FractureRules;
import dev.oneforallsurvival.medical.FirstAidBody;
import dev.oneforallsurvival.medical.PartState;
import dev.oneforallsurvival.medical.Wound;
import dev.oneforallsurvival.medical.WoundKind;
import dev.oneforallsurvival.medical.record.MedicalRecords;
import dev.oneforallsurvival.medical.record.RecordKind;
import ichttt.mods.firstaid.api.enums.EnumPlayerPart;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/**
 * Le lit d'hôpital (lot M6, tâche 1) : on s'y allonge sans courant, toutes les parties y guérissent lentement, jamais
 * au-delà de leur maximum, sans guérir ni fracture ni infection, le temps connecté seul compte, on s'en relève en
 * s'accroupissant et le séjour s'écrit au dossier. Un lot par essai : un coffret voisin servirait la salle d'à côté.
 */
@GameTestHolder("oneforallsurvival")
@PrefixGameTestTemplate(false)
public final class LitGameTests {

    static final String REPOS = "hopital_lit_repos";
    static final String LENT = "hopital_lit_lent";
    static final String MAX = "hopital_lit_max";
    static final String OCCUPE = "hopital_lit_occupe";
    static final String RELEVE = "hopital_lit_releve";
    static final String CASSE = "hopital_lit_casse";
    static final String DECO = "hopital_lit_deco";
    static final String RETOUR = "hopital_lit_retour";

    private LitGameTests() {}

    @AfterBatch(batch = REPOS)
    public static void a(ServerLevel l) {
        SalleOutils.ranger(l);
    }

    @AfterBatch(batch = LENT)
    public static void b(ServerLevel l) {
        SalleOutils.ranger(l);
    }

    @AfterBatch(batch = MAX)
    public static void c(ServerLevel l) {
        SalleOutils.ranger(l);
    }

    @AfterBatch(batch = OCCUPE)
    public static void d(ServerLevel l) {
        SalleOutils.ranger(l);
    }

    @AfterBatch(batch = RELEVE)
    public static void e(ServerLevel l) {
        SalleOutils.ranger(l);
    }

    @AfterBatch(batch = CASSE)
    public static void f(ServerLevel l) {
        SalleOutils.ranger(l);
    }

    @AfterBatch(batch = DECO)
    public static void g(ServerLevel l) {
        SalleOutils.ranger(l);
    }

    @AfterBatch(batch = RETOUR)
    public static void h(ServerLevel l) {
        SalleOutils.ranger(l);
    }

    /** Sans coffret : main vide, debout, on se couche ; le bloc dit qui l'occupe ; un message le dit. */
    @GameTest(template = "test/plancher", batch = REPOS, timeoutTicks = 200)
    public static void onSAllongeAuLitSansCourant(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        SalleOutils.brancher();
        helper.setBlock(SalleOutils.LIT, SalleOutils.lit());
        JoueurDeTest j = SalleOutils.joueur(helper, s, "li_repos", 3.5, 5.5);
        ServerPlayer p = j.joueur();
        SalleOutils.cliquer(helper, j, SalleOutils.LIT, new ItemStack(Items.STICK), false);
        helper.assertTrue(!LyingService.isLying(p), "un objet en main ne couche personne");
        SalleOutils.cliquer(helper, j, SalleOutils.LIT, ItemStack.EMPTY, true);
        helper.assertTrue(!LyingService.isLying(p), "accroupi : on ne se couche pas");
        p.setShiftKeyDown(false);
        j.messagesRecus();
        InteractionResult r = SalleOutils.cliquer(helper, j, SalleOutils.LIT, ItemStack.EMPTY, false);
        helper.assertTrue(r.consumesAction(), "le clic est pris : " + r);
        LyingState etat = LyingState.get(p).orElse(null);
        helper.assertTrue(etat != null && etat.cause() == LyingService.Cause.BED, "couché sur le lit : " + etat);
        helper.assertTrue(BedService.occupant(helper.getLevel(), helper.absolutePos(SalleOutils.LIT))
                .map(p.getUUID()::equals).orElse(false), "le lit connaît son patient");
        helper.assertTrue(j.messagesRecus().contains("message.oneforallsurvival.bed.rest"), "le repos est dit");
        helper.startSequence()
                .thenIdle(10)
                .thenExecute(() -> {
                    helper.assertTrue(LyingService.isLying(p), "toujours couché");
                    helper.assertTrue(!SalleOutils.surveille(p) && !SalleOutils.perfuse(p), "aucun bonus sans appareil");
                })
                .thenSucceed();
    }

    /** Une période (une minute) : un point par partie, rien avant ; la vie vient du lit seul (First Aid ne régénère pas). */
    @GameTest(template = "test/plancher", batch = LENT, timeoutTicks = 1600)
    public static void leReposGueritLesPartiesLentement(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        SalleOutils.brancher();
        helper.setBlock(SalleOutils.LIT, SalleOutils.lit());
        JoueurDeTest j = SalleOutils.joueur(helper, s, "li_lent", 3.5, 5.5);
        ServerPlayer p = j.joueur();
        SalleOutils.blesser(p, 1f);
        SalleOutils.coucher(helper, j);
        helper.startSequence()
                .thenIdle(1150)
                .thenExecute(() -> SalleOutils.toutesLesParties(helper, p, 1f, "avant la minute"))
                .thenIdle(70)
                .thenExecute(() -> SalleOutils.toutesLesParties(helper, p, 2f, "après la minute"))
                .thenSucceed();
    }

    /** Jamais au-delà du maximum ; fracture et infection restent ce qu'elles sont. */
    @GameTest(template = "test/plancher", batch = MAX, timeoutTicks = 400)
    public static void ilNeSoigneNiAuDelaDuMaxNiFractureNiInfection(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        SalleOutils.brancher();
        SalleOutils.regler("bedHealSeconds", 1);
        helper.setBlock(SalleOutils.LIT, SalleOutils.lit());
        JoueurDeTest j = SalleOutils.joueur(helper, s, "li_max", 3.5, 5.5);
        ServerPlayer p = j.joueur();
        for (PartState partie : FirstAidBody.parts(p)) {
            FirstAidBody.set(p, partie.part(), partie.max() - 0.5f);
        }
        long depart = helper.getLevel().getGameTime();
        BodyWounds.add(p, new Wound(EnumPlayerPart.LEFT_LEG, WoundKind.FRACTURE, depart, FractureRules.OPEN, 0));
        BodyWounds.add(p, new Wound(EnumPlayerPart.RIGHT_ARM, WoundKind.INFECTION, depart, 0, 0));
        SalleOutils.coucher(helper, j);
        helper.startSequence()
                .thenIdle(120)
                .thenExecute(() -> {
                    for (PartState partie : FirstAidBody.parts(p)) {
                        helper.assertTrue(partie.current() <= partie.max() + 0.001f,
                                "au-delà du maximum : " + partie);
                    }
                    helper.assertTrue(BodyWounds.get(p).stream().anyMatch(w -> w.kind() == WoundKind.FRACTURE),
                            "la fracture reste");
                    helper.assertTrue(BodyWounds.get(p).stream().anyMatch(w -> w.kind() == WoundKind.INFECTION),
                            "l'infection reste");
                })
                .thenSucceed();
    }

    /**
     * Décision de Killian (16/12) : le lit soigne aussi les parties infectées d'un patient alité (leur vie remonte comme
     * celle des autres) ; il ne guérit pas l'infection elle-même, qui exige les antibiotiques.
     */
    @GameTest(template = "test/plancher", batch = MAX, timeoutTicks = 400)
    public static void leLitSoigneAussiUnePartieInfectee(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        SalleOutils.brancher();
        SalleOutils.regler("bedHealSeconds", 1);
        helper.setBlock(SalleOutils.LIT, SalleOutils.lit());
        JoueurDeTest j = SalleOutils.joueur(helper, s, "li_infecte", 3.5, 5.5);
        ServerPlayer p = j.joueur();
        FirstAidBody.set(p, EnumPlayerPart.RIGHT_ARM, 1f);
        BodyWounds.add(p, new Wound(EnumPlayerPart.RIGHT_ARM, WoundKind.INFECTION, helper.getLevel().getGameTime(), 0, 0));
        SalleOutils.coucher(helper, j);
        helper.startSequence()
                .thenIdle(120)
                .thenExecute(() -> {
                    float vie = FirstAidBody.parts(p).stream().filter(x -> x.part() == EnumPlayerPart.RIGHT_ARM)
                            .findFirst().orElseThrow().current();
                    helper.assertTrue(vie > 1.5f, "la partie infectée a guéri au lit : " + vie);
                    helper.assertTrue(BodyWounds.get(p).stream().anyMatch(w -> w.kind() == WoundKind.INFECTION),
                            "l'infection reste (seuls les antibiotiques la guérissent)");
                })
                .thenSucceed();
    }

    /** Un lit, une place : le second est refusé, avec un mot. */
    @GameTest(template = "test/plancher", batch = OCCUPE, timeoutTicks = 200)
    public static void unLitOccupeRefuse(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        SalleOutils.brancher();
        helper.setBlock(SalleOutils.LIT, SalleOutils.lit());
        JoueurDeTest premier = SalleOutils.joueur(helper, s, "li_un", 3.5, 5.5);
        JoueurDeTest second = SalleOutils.joueur(helper, s, "li_deux", 2.5, 5.5);
        SalleOutils.coucher(helper, premier);
        second.messagesRecus();
        SalleOutils.cliquer(helper, second, SalleOutils.LIT, ItemStack.EMPTY, false);
        helper.assertTrue(!LyingService.isLying(second.joueur()), "le lit n'a qu'une place");
        helper.assertTrue(second.messagesRecus().contains("message.oneforallsurvival.bed.occupied"), "le refus est dit");
        helper.succeed();
    }

    /** Accroupi : debout ; un séjour assez long est écrit au dossier, un très court non. */
    @GameTest(template = "test/plancher", batch = RELEVE, timeoutTicks = 300)
    public static void accroupiLibereEtLeSejourSEcrit(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        SalleOutils.brancher();
        SalleOutils.regler("bedRecordSeconds", 3);
        helper.setBlock(SalleOutils.LIT, SalleOutils.lit());
        JoueurDeTest j = SalleOutils.joueur(helper, s, "li_releve", 3.5, 5.5);
        ServerPlayer p = j.joueur();
        SalleOutils.coucher(helper, j);
        helper.startSequence()
                .thenIdle(20)
                .thenExecute(() -> p.setShiftKeyDown(true))
                .thenIdle(3)
                .thenExecute(() -> {
                    helper.assertTrue(!LyingService.isLying(p), "relevé");
                    helper.assertTrue(sejours(p) == 0, "une seconde au lit ne s'écrit pas");
                    p.setShiftKeyDown(false);
                    SalleOutils.coucher(helper, j);
                })
                .thenIdle(80)
                .thenExecute(() -> {
                    helper.assertTrue(sejours(p) == 0, "rien au dossier tant qu'on est couché");
                    p.setShiftKeyDown(true);
                })
                .thenIdle(3)
                .thenExecute(() -> helper.assertTrue(sejours(p) == 1, "un séjour au dossier : " + sejours(p)))
                .thenSucceed();
    }

    private static long sejours(ServerPlayer p) {
        return MedicalRecords.get(p.server).lines(p.getUUID()).stream().filter(l -> l.kind() == RecordKind.STAY).count();
    }

    /** Le lit cassé, ou devenu autre chose, relève. */
    @GameTest(template = "test/plancher", batch = CASSE, timeoutTicks = 200)
    public static void unLitCasseReveille(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        SalleOutils.brancher();
        helper.setBlock(SalleOutils.LIT, SalleOutils.lit());
        JoueurDeTest j = SalleOutils.joueur(helper, s, "li_casse", 3.5, 5.5);
        ServerPlayer p = j.joueur();
        SalleOutils.coucher(helper, j);
        helper.startSequence()
                .thenIdle(3)
                .thenExecute(() -> helper.setBlock(SalleOutils.LIT, Blocks.AIR))
                .thenIdle(3)
                .thenExecute(() -> {
                    helper.assertTrue(!LyingService.isLying(p), "lit cassé : debout");
                    helper.setBlock(SalleOutils.LIT, SalleOutils.lit());
                    SalleOutils.coucher(helper, j);
                    helper.setBlock(SalleOutils.LIT, Blocks.STONE);
                })
                .thenIdle(3)
                .thenExecute(() -> helper.assertTrue(!LyingService.isLying(p), "le lit est devenu de la pierre"))
                .thenSucceed();
    }

    /** Parti, le lit n'avance plus ; revenu, le repos reprend où il en était. */
    @GameTest(template = "test/plancher", batch = DECO, timeoutTicks = 800)
    public static void uneDeconnexionNeGueritPasLeTempsDeLAbsence(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        SalleOutils.brancher();
        SalleOutils.regler("bedHealSeconds", 5);
        helper.setBlock(SalleOutils.LIT, SalleOutils.lit());
        JoueurDeTest j = SalleOutils.joueur(helper, s, "li_deco", 3.5, 5.5);
        SalleOutils.blesser(j.joueur(), 1f);
        SalleOutils.coucher(helper, j);
        String nom = j.joueur().getGameProfile().getName();
        Vec3 place = helper.absoluteVec(new Vec3(3.5, 2.0, 3.5));
        AtomicReference<JoueurDeTest> retour = new AtomicReference<>();
        helper.startSequence()
                .thenIdle(60)
                .thenExecute(j::quitter)
                .thenIdle(200)
                .thenExecute(() -> {
                    retour.set(JoueurDeTest.rejoindre(helper.getLevel(), nom, place, false, x -> {}));
                    BlesseGameTests.sansProtectionDEntree(retour.get().joueur());
                    SalleOutils.vivre(helper, retour.get());
                    helper.assertTrue(LyingService.isLying(retour.get().joueur()), "revenu couché");
                    SalleOutils.toutesLesParties(helper, retour.get().joueur(), 1f, "l'absence ne soigne pas");
                })
                .thenIdle(30)
                .thenExecute(() -> SalleOutils.toutesLesParties(helper, retour.get().joueur(), 1f, "90 tics au lit"))
                .thenIdle(20)
                .thenExecute(() -> {
                    SalleOutils.toutesLesParties(helper, retour.get().joueur(), 2f, "110 tics au lit");
                    retour.get().quitter();
                })
                .thenSucceed();
    }

    /** Revenu quand un autre a pris le lit : relevé à côté ; le lit libre, il revient couché (essai de la déconnexion). */
    @GameTest(template = "test/plancher", batch = RETOUR, timeoutTicks = 200)
    public static void uneRelanceRevientLibreSiLeLitEstPris(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        SalleOutils.brancher();
        helper.setBlock(SalleOutils.LIT, SalleOutils.lit());
        JoueurDeTest j = SalleOutils.joueur(helper, s, "li_retour", 3.5, 5.5);
        SalleOutils.coucher(helper, j);
        String nom = j.joueur().getGameProfile().getName();
        Vec3 place = helper.absoluteVec(new Vec3(3.5, 2.0, 3.5));
        helper.startSequence()
                .thenIdle(5)
                .thenExecute(() -> {
                    j.quitter();
                    JoueurDeTest autre = SalleOutils.joueur(helper, s, "li_preneur", 2.5, 5.5);
                    SalleOutils.coucher(helper, autre);
                    JoueurDeTest retour = JoueurDeTest.rejoindre(helper.getLevel(), nom, place, false, x -> {});
                    BlesseGameTests.sansProtectionDEntree(retour.joueur());
                    helper.assertTrue(!LyingService.isLying(retour.joueur()), "le lit est pris : debout");
                    helper.assertTrue(LyingService.isLying(autre.joueur()), "le preneur reste");
                    retour.quitter();
                })
                .thenSucceed();
    }
}
