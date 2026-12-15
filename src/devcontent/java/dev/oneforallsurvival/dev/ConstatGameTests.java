package dev.oneforallsurvival.dev;

import dev.oneforallsurvival.medical.AssaultTraces;
import dev.oneforallsurvival.medical.MedicalRegistry;
import dev.oneforallsurvival.medical.record.AssaultReportItem;
import dev.oneforallsurvival.medical.record.MedicalRecords;
import dev.oneforallsurvival.medical.record.RecordKind;
import dev.oneforallsurvival.medical.record.RecordLine;
import dev.oneforallsurvival.medical.record.RecordPackets;
import dev.oneforallsurvival.medical.record.RecordService;
import dev.oneforallsurvival.medical.record.RecordSnapshot;
import dev.oneforallsurvival.medical.record.RecordText;
import dev.oneforallsurvival.role.RoleBook;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/**
 * Le constat d'agression (lot P4, feature 57) : le médecin qui a ouvert le dossier d'une victime en établit un, d'après sa
 * dernière mise à terre. Nature, objet, lieu, date ; « mis à terre » et « achevé à terre » ; inscrit au dossier ; et
 * jamais le nom (ni l'identifiant) de l'agresseur, dans aucun texte produit.
 */
@GameTestHolder("oneforallsurvival")
@PrefixGameTestTemplate(false)
public final class ConstatGameTests {

    private static final String LOT = "police_constat";
    private static final ResourceLocation OUTIL = new ResourceLocation("oneforallsurvival", "test_record_tool");
    private static final String KEY = "message.oneforallsurvival.record.";
    /** Le pseudo de l'agresseur : cherché dans tout ce que le mod écrit. */
    private static final String AGRESSEUR = "Agresseur_Secret_7";

    private ConstatGameTests() {}

    @AfterBatch(batch = LOT)
    public static void apres(ServerLevel level) {
        SoinsGameTests.apres(level);
    }

    private static JoueurDeTest medecin(SoinsGameTests.Scene s, String nom, String role, double x, double z) {
        JoueurDeTest j = s.joueur(nom, role, new Vec3(x, 1, z));
        BlesseGameTests.sansProtectionDEntree(j.joueur());
        BlesseGameTests.soigner(j.joueur());
        j.joueur().setItemInHand(InteractionHand.MAIN_HAND, SoinsReservesGameTests.pile(OUTIL, 1));
        return j;
    }

    private static void ouvrir(GameTestHelper helper, JoueurDeTest soignant, ServerPlayer patient) {
        RecordService.forgetDelays(soignant.uuid());
        soignant.dossiersRecus();
        SoinsReservesGameTests.regarder(soignant.joueur(), patient);
        soignant.joueur().interactOn(patient, InteractionHand.MAIN_HAND);
        helper.assertTrue(soignant.dossiersRecus().size() == 1, "dossier ouvert");
        soignant.avisDossierRecus();
    }

    private static void demander(JoueurDeTest medecin, ServerPlayer patient) {
        RecordService.forgetDelays(patient.getUUID());
        medecin.envoyer(new RecordPackets.GiveReport(patient.getUUID()));
    }

    private static ItemStack constat(ServerPlayer p) {
        for (ItemStack st : p.getInventory().items) {
            if (st.is(MedicalRegistry.ASSAULT_REPORT.get())) {
                return st;
            }
        }
        return ItemStack.EMPTY;
    }

    private static ServerPlayer agresseur(SoinsGameTests.Scene s, ItemStack arme) {
        ServerPlayer a = BlesseGameTests.joueur(s, AGRESSEUR, 6.5, 6.5).joueur();
        a.setItemInHand(InteractionHand.MAIN_HAND, arme);
        return a;
    }

    private static void achever(GameTestHelper helper, ServerPlayer a, ServerPlayer victime) {
        helper.assertTrue(BlesseGameTests.avecJcJ(helper, () -> BlesseGameTests.frapper(victime,
                victime.damageSources().playerAttack(a), 3f)), "le coup d'achèvement porte");
    }

    /** Tout ce que le mod a écrit ou envoyé autour du constat, en une chaîne où le pseudo ne doit jamais paraître. */
    private static String tout(GameTestHelper helper, JoueurDeTest medecin, ServerPlayer victime, ServerPlayer a) {
        StringBuilder out = new StringBuilder();
        ItemStack c = constat(medecin.joueur());
        out.append(c.getTag());
        RecordSnapshot snap = AssaultReportItem.read(c).orElseThrow();
        out.append(snap);
        for (RecordLine l : snap.lines()) {
            out.append(l.textKey()).append(l.args()).append(l.authorName()).append(RecordText.text(l).getString());
        }
        List<Component> tip = new ArrayList<>();
        c.getItem().appendHoverText(c, null, tip, net.minecraft.world.item.TooltipFlag.NORMAL);
        tip.forEach(t -> out.append(t.getString()));
        for (RecordLine l : MedicalRecords.get(helper.getLevel().getServer()).lines(victime.getUUID())) {
            out.append(l.textKey()).append(l.args()).append(l.authorName()).append(RecordText.text(l).getString());
        }
        out.append(medecin.dossiersRecus());
        return out.toString();
    }

    private static void sansAgresseur(GameTestHelper helper, String texte, ServerPlayer a) {
        helper.assertTrue(!texte.contains(AGRESSEUR) && !texte.contains(a.getUUID().toString()),
                "le nom de l'agresseur ne figure nulle part : " + texte);
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void leConstatDitLaNatureLObjetLeLieuEtLHeure(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            JoueurDeTest m = medecin(s, "ct_m1", RoleBook.DOCTOR_ROLE_ID, 2.5, 3.5);
            ServerPlayer v = BlesseGameTests.joueur(s, "ct_v1", 4.5, 3.5).joueur();
            ServerPlayer a = agresseur(s, new ItemStack(Items.IRON_SWORD));
            ATerreGameTests.coupMortel(helper, a, v);
            ouvrir(helper, m, v);
            demander(m, v);
            ItemStack c = constat(m.joueur());
            helper.assertTrue(!c.isEmpty(), "le constat est remis au médecin");
            RecordSnapshot snap = AssaultReportItem.read(c).orElseThrow();
            helper.assertTrue(snap.lines().size() == 1, "une ligne : mis à terre : " + snap.lines());
            RecordLine l = snap.lines().get(0);
            helper.assertTrue(l.kind() == RecordKind.ASSAULT && l.textKey().endsWith("assault.downed"), "mis à terre");
            helper.assertTrue(l.args().get(0).equals("slashing"), "nature : " + l.args());
            helper.assertTrue(l.args().get(1).equals("minecraft:iron_sword"), "objet : " + l.args());
            helper.assertTrue(l.args().get(2).split(" ").length == 3, "lieu : " + l.args());
            helper.assertTrue(Long.parseLong(l.args().get(3)) > 0, "date : " + l.args());
            helper.assertTrue(m.avisDossierRecus().contains(KEY + "report_given"), "avis « constat remis »");
            helper.succeed();
        } finally {
            s.ranger();
        }
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void jamaisLeNomDeLAgresseur(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            JoueurDeTest m = medecin(s, "ct_m2", RoleBook.DOCTOR_ROLE_ID, 2.5, 3.5);
            ServerPlayer v = BlesseGameTests.joueur(s, "ct_v2", 4.5, 3.5).joueur();
            ServerPlayer a = agresseur(s, new ItemStack(Items.IRON_AXE));
            ATerreGameTests.coupMortel(helper, a, v);
            achever(helper, a, v);
            ouvrir(helper, m, v);
            demander(m, v);
            sansAgresseur(helper, tout(helper, m, v, a), a);
            helper.succeed();
        } finally {
            s.ranger();
        }
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void inscritAuDossierEtDistingueAcheve(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            JoueurDeTest m = medecin(s, "ct_m3", RoleBook.DOCTOR_ROLE_ID, 2.5, 3.5);
            ServerPlayer v = BlesseGameTests.joueur(s, "ct_v3", 4.5, 3.5).joueur();
            ServerPlayer a = agresseur(s, ItemStack.EMPTY);
            ATerreGameTests.coupMortel(helper, a, v);
            achever(helper, a, v);
            ouvrir(helper, m, v);
            demander(m, v);
            RecordSnapshot snap = AssaultReportItem.read(constat(m.joueur())).orElseThrow();
            helper.assertTrue(snap.lines().size() == 2, "mis à terre puis achevé : " + snap.lines());
            helper.assertTrue(snap.lines().get(0).textKey().endsWith("assault.downed")
                    && snap.lines().get(1).textKey().endsWith("assault.finished"), "les deux phases");
            helper.assertTrue(snap.lines().get(0).args().get(0).equals("blunt")
                    && snap.lines().get(0).args().get(1).equals("minecraft:air"), "à mains nues : contondante");
            long auDossier = MedicalRecords.get(helper.getLevel().getServer()).lines(v.getUUID()).stream()
                    .filter(l -> l.kind() == RecordKind.ASSAULT).count();
            helper.assertTrue(auDossier == 2, "inscrit au dossier : " + auDossier);
            RecordLine signee = MedicalRecords.get(helper.getLevel().getServer()).lines(v.getUUID()).stream()
                    .filter(l -> l.kind() == RecordKind.ASSAULT).findFirst().orElseThrow();
            helper.assertTrue(signee.author().equals(m.uuid()), "signé du médecin");
            demander(m, v);
            long encore = MedicalRecords.get(helper.getLevel().getServer()).lines(v.getUUID()).stream()
                    .filter(l -> l.kind() == RecordKind.ASSAULT).count();
            helper.assertTrue(encore == 2, "le même constat redemandé n'ajoute rien : " + encore);
            helper.succeed();
        } finally {
            s.ranger();
        }
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void sansMiseATerreOuSansDroitRienNeSort(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            JoueurDeTest m = medecin(s, "ct_m4", RoleBook.DOCTOR_ROLE_ID, 2.5, 3.5);
            ServerPlayer sain = BlesseGameTests.joueur(s, "ct_v4", 4.5, 3.5).joueur();
            ouvrir(helper, m, sain);
            demander(m, sain);
            helper.assertTrue(constat(m.joueur()).isEmpty(), "aucune mise à terre : aucun constat");
            helper.assertTrue(m.avisDossierRecus().contains(KEY + "report_none"), "avis « rien à constater »");
            // Un civil qui forge le paquet : refusé, rien d'écrit.
            JoueurDeTest civil = medecin(s, "ct_c4", RoleBook.DEFAULT_ROLE_ID, 2.5, 5.5);
            ServerPlayer a = agresseur(s, new ItemStack(Items.IRON_SWORD));
            ServerPlayer victime = BlesseGameTests.joueur(s, "ct_w4", 4.5, 5.5).joueur();
            ATerreGameTests.coupMortel(helper, a, victime);
            ouvrir(helper, m, victime);
            RecordService.forgetDelays(victime.getUUID());
            civil.envoyer(new RecordPackets.GiveReport(victime.getUUID()));
            helper.assertTrue(constat(civil.joueur()).isEmpty(), "un civil n'a pas de constat");
            long lignes = MedicalRecords.get(helper.getLevel().getServer()).lines(victime.getUUID()).stream()
                    .filter(l -> l.kind() == RecordKind.ASSAULT).count();
            helper.assertTrue(lignes == 0, "rien d'écrit au dossier : " + lignes);
            // Le registre caché garde l'agresseur, pour l'équipe seule.
            helper.assertTrue(AssaultTraces.get(helper.getLevel().getServer()).of(victime.getUUID()).stream()
                    .anyMatch(t -> t.aggressor().equals(a.getUUID())), "le registre caché garde l'agresseur");
            helper.succeed();
        } finally {
            s.ranger();
        }
    }
}
