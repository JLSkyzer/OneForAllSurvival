package dev.oneforallsurvival.dev;

import static dev.oneforallsurvival.dev.SaignementGestesGameTests.joueur;

import dev.oneforallsurvival.medical.BleedingRules;
import dev.oneforallsurvival.medical.BodyWounds;
import dev.oneforallsurvival.medical.Diagnosis;
import dev.oneforallsurvival.medical.DiagnosisPacket;
import dev.oneforallsurvival.medical.FractureRules;
import dev.oneforallsurvival.medical.InfectionRules;
import dev.oneforallsurvival.medical.MedicalConfig;
import dev.oneforallsurvival.medical.MedicalRegistry;
import dev.oneforallsurvival.medical.PillFamilies;
import dev.oneforallsurvival.medical.StethoscopeService;
import dev.oneforallsurvival.medical.TreatmentService;
import dev.oneforallsurvival.medical.Wound;
import dev.oneforallsurvival.medical.WoundKind;
import dev.oneforallsurvival.medical.WoundSigns;
import dev.oneforallsurvival.role.RoleBook;
import ichttt.mods.firstaid.api.enums.EnumPlayerPart;
import java.util.List;
import java.util.stream.Collectors;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/**
 * Voir et lire les blessures (lot M4, tâche 8 ; cahier, 40) : le médecin lit tout au stéthoscope, un citoyen « saigne »
 * et « boite » seulement, l'écran de soin montre la goutte et l'os sans jamais l'infection ni la fracture cachée, et le
 * client reçoit la famille des pilules.
 */
@GameTestHolder("oneforallsurvival")
@PrefixGameTestTemplate(false)
public final class VisibiliteBlessuresGameTests {

    private static final String LOT = "medecin_visibilite";
    private static final ResourceLocation MAKESHIFT = new ResourceLocation("oneforallsurvival", "makeshift_bandage");

    private VisibiliteBlessuresGameTests() {}

    @AfterBatch(batch = LOT)
    public static void apres(ServerLevel level) {
        SoinsGameTests.apres(level);
    }

    private static void blesser(ServerPlayer p, EnumPlayerPart part, WoundKind kind, int a, int b) {
        BodyWounds.add(p, new Wound(part, kind, p.server.overworld().getGameTime(), a, b));
    }

    /** Un saignement, une fracture cachée, un plâtre et une infection fiévreuse, sur quatre parties. */
    private static void toutPoser(ServerPlayer p) {
        blesser(p, EnumPlayerPart.LEFT_ARM, WoundKind.BLEED_SEVERE, 0, 0);
        blesser(p, EnumPlayerPart.LEFT_LEG, WoundKind.FRACTURE, FractureRules.HIDDEN, 0);
        blesser(p, EnumPlayerPart.RIGHT_LEG, WoundKind.FRACTURE, FractureRules.CAST | FractureRules.SPLINTED, 1);
        InfectionRules.State fievre = new InfectionRules.State(InfectionRules.Stage.FEVER, 0, 1, 0);
        blesser(p, EnumPlayerPart.BODY, WoundKind.INFECTION, fievre.a(), fievre.b());
    }

    private static void ecouter(JoueurDeTest soignant, JoueurDeTest patient) {
        StethoscopeService.forget(soignant.uuid());
        soignant.joueur().setItemInHand(InteractionHand.MAIN_HAND, StethoscopeGameTests.stethoscope());
        SoinsReservesGameTests.regarder(soignant.joueur(), patient.joueur());
        soignant.diagnosticsRecus();
        soignant.composantsRecus();
        soignant.joueur().interactOn(patient.joueur(), InteractionHand.MAIN_HAND);
    }

    /** Les clés de ce que le citoyen lit après « respire ». */
    private static List<String> lu(JoueurDeTest citoyen) {
        for (Component c : citoyen.composantsRecus()) {
            if (c.getContents() instanceof TranslatableContents t
                    && "message.oneforallsurvival.stethoscope.citizen".equals(t.getKey())) {
                return ((Component) t.getArgs()[1]).getSiblings().stream()
                        .filter(s -> s.getContents() instanceof TranslatableContents)
                        .map(s -> ((TranslatableContents) s.getContents()).getKey()
                                .substring("message.oneforallsurvival.stethoscope.".length()))
                        .collect(Collectors.toList());
            }
        }
        return null;
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void leMedecinLitToutesLesBlessures(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            JoueurDeTest medecin = joueur(s, "vi_doc", RoleBook.DOCTOR_ROLE_ID, 3.5);
            JoueurDeTest blesse = joueur(s, "vi_tout", RoleBook.DEFAULT_ROLE_ID, 5.0);
            toutPoser(blesse.joueur());
            blesse.joueur().addEffect(new MobEffectInstance(MedicalRegistry.PAINKILLER.get(), 600));
            ecouter(medecin, blesse);
            List<DiagnosisPacket> fiches = medecin.diagnosticsRecus();
            helper.assertTrue(fiches.size() == 1, "une fiche : " + fiches.size());
            Diagnosis d = fiches.get(0).diagnosis();
            helper.assertTrue(d.wounds().size() == 4, "quatre blessures : " + d.wounds());
            Diagnosis.WoundLine torse = d.wounds().get(0);
            helper.assertTrue(torse.part() == EnumPlayerPart.BODY && torse.kind() == WoundKind.INFECTION
                    && torse.state() == InfectionRules.Stage.FEVER.ordinal() && torse.doses() == 1
                    && torse.needed() == MedicalConfig.antibioticDoses(), "l'infection, son stade, ses doses : " + torse);
            Diagnosis.WoundLine bras = d.wounds().get(1);
            helper.assertTrue(bras.part() == EnumPlayerPart.LEFT_ARM && bras.kind() == WoundKind.BLEED_SEVERE,
                    "le saignement : " + bras);
            Diagnosis.WoundLine cachee = d.wounds().get(2);
            helper.assertTrue(cachee.kind() == WoundKind.FRACTURE && cachee.state() == FractureRules.HIDDEN,
                    "la fracture cachée, suspectée : " + cachee);
            Diagnosis.WoundLine platre = d.wounds().get(3);
            helper.assertTrue((platre.state() & FractureRules.CAST) != 0 && platre.doses() == 1
                    && platre.seconds() > 0 && platre.seconds() <= MedicalConfig.consolidationMinutes() * 60,
                    "le plâtre et le temps qui reste : " + platre);
            helper.assertTrue(d.effects().stream()
                    .anyMatch(e -> e.key().equals("effect.oneforallsurvival.painkiller")),
                    "l'antalgique, qui explique qu'il ne boite plus : " + d.effects());
        } finally {
            s.ranger();
        }
        helper.succeed();
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void leCitoyenLitSaigneEtBoiteSeulement(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            JoueurDeTest citoyen = joueur(s, "vi_cit", RoleBook.DEFAULT_ROLE_ID, 3.5);
            JoueurDeTest blesse = joueur(s, "vi_boite", RoleBook.DEFAULT_ROLE_ID, 5.0);
            toutPoser(blesse.joueur());
            ecouter(citoyen, blesse);
            helper.assertTrue(citoyen.diagnosticsRecus().isEmpty(), "aucune fiche pour un citoyen");
            helper.assertTrue(List.of("bleeds_and_limps").equals(lu(citoyen)), "saigne et boite");
            BodyWounds.remove(blesse.joueur(), w -> w.kind() == WoundKind.BLEED_SEVERE);
            ecouter(citoyen, blesse);
            helper.assertTrue(List.of("limps").equals(lu(citoyen)), "boite seul");
        } finally {
            s.ranger();
        }
        helper.succeed();
    }

    /** La fracture cachée et l'infection ne quittent le serveur ni par le stéthoscope, ni par l'écran de soin. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void leCitoyenNeRecoitNiFractureCacheeNiInfection(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            JoueurDeTest citoyen = joueur(s, "vi_aveu", RoleBook.DEFAULT_ROLE_ID, 3.5);
            JoueurDeTest blesse = joueur(s, "vi_cache", RoleBook.DEFAULT_ROLE_ID, 5.0);
            ServerPlayer p = blesse.joueur();
            blesser(p, EnumPlayerPart.LEFT_LEG, WoundKind.FRACTURE, FractureRules.HIDDEN, 0);
            InfectionRules.State grave = new InfectionRules.State(InfectionRules.Stage.SEVERE, 0, 0, 0);
            blesser(p, EnumPlayerPart.BODY, WoundKind.INFECTION, grave.a(), grave.b());
            ecouter(citoyen, blesse);
            helper.assertTrue(citoyen.diagnosticsRecus().isEmpty() && List.of().equals(lu(citoyen)), "rien à lire");
            // Un saignement pour ouvrir le soin : c'est la seule chose que les octets doivent porter.
            blesser(p, EnumPlayerPart.RIGHT_ARM, WoundKind.BLEED_LIGHT, 0, 0);
            long signes = ouvrirEtLire(helper, citoyen, blesse);
            long attendu = (long) WoundSigns.BLEEDING << (5 * EnumPlayerPart.RIGHT_ARM.ordinal());
            helper.assertTrue(signes == attendu, "la goutte seule, vu " + Long.toHexString(signes));
        } finally {
            s.ranger();
        }
        helper.succeed();
    }

    private static long ouvrirEtLire(GameTestHelper helper, JoueurDeTest soignant, JoueurDeTest blesse) {
        ServerPlayer h = soignant.joueur();
        TreatmentService.clear();
        h.setItemInHand(InteractionHand.MAIN_HAND, SoinsReservesGameTests.pile(MAKESHIFT, 1));
        h.setShiftKeyDown(true);
        SoinsReservesGameTests.regarder(h, blesse.joueur());
        soignant.soinsOuvertsRecus();
        SoinsReservesGameTests.utiliser(h);
        var ouverts = soignant.soinsOuvertsRecus();
        helper.assertTrue(ouverts.size() == 1, "écran ouvert : " + ouverts);
        return ouverts.get(0).signs();
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void lEcranDeSoinMontreLaGoutteEtLOs(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            JoueurDeTest citoyen = joueur(s, "vi_voit", RoleBook.DEFAULT_ROLE_ID, 3.5);
            JoueurDeTest blesse = joueur(s, "vi_saigne", RoleBook.DEFAULT_ROLE_ID, 5.0);
            ServerPlayer p = blesse.joueur();
            blesser(p, EnumPlayerPart.LEFT_ARM, WoundKind.BLEED_SEVERE, 0, 0);
            blesser(p, EnumPlayerPart.RIGHT_ARM, WoundKind.BLEED_LIGHT, 0, BleedingRules.TOURNIQUET);
            blesser(p, EnumPlayerPart.LEFT_FOOT, WoundKind.FRACTURE, FractureRules.SPLINTED, 0);
            blesser(p, EnumPlayerPart.LEFT_LEG, WoundKind.FRACTURE, FractureRules.HIDDEN, 0);
            InfectionRules.State grave = new InfectionRules.State(InfectionRules.Stage.SEVERE, 0, 0, 0);
            blesser(p, EnumPlayerPart.BODY, WoundKind.INFECTION, grave.a(), grave.b());
            long signes = ouvrirEtLire(helper, citoyen, blesse);
            helper.assertTrue(WoundSigns.at(signes, EnumPlayerPart.LEFT_ARM) == WoundSigns.BLEEDING, "goutte au bras");
            helper.assertTrue(WoundSigns.at(signes, EnumPlayerPart.RIGHT_ARM) == WoundSigns.TOURNIQUET, "garrot");
            helper.assertTrue(WoundSigns.at(signes, EnumPlayerPart.LEFT_FOOT)
                    == (WoundSigns.FRACTURE | WoundSigns.SPLINT), "os et attelle au pied");
            helper.assertTrue(WoundSigns.at(signes, EnumPlayerPart.LEFT_LEG) == 0, "rien de la fracture cachée");
            helper.assertTrue(WoundSigns.at(signes, EnumPlayerPart.BODY) == 0, "rien de l'infection");
        } finally {
            s.ranger();
        }
        helper.succeed();
    }

    /** À l'entrée en jeu, le client reçoit la liste des pilules classées, pour leur infobulle. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void laFamilleDesPilulesArriveAuClient(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            JoueurDeTest j = joueur(s, "vi_pilule", RoleBook.DEFAULT_ROLE_ID, 3.5);
            var listes = j.pilulesRecues();
            helper.assertTrue(!listes.isEmpty() && !PillFamilies.all().isEmpty()
                    && listes.get(listes.size() - 1).families().equals(PillFamilies.all()),
                    "la liste des pilules : " + listes);
        } finally {
            s.ranger();
        }
        helper.succeed();
    }
}
