package dev.oneforallsurvival.dev;

import dev.oneforallsurvival.medical.Diagnosis;
import dev.oneforallsurvival.medical.DiagnosisPacket;
import dev.oneforallsurvival.medical.StethoscopeService;
import dev.oneforallsurvival.medical.WoundKind;
import dev.oneforallsurvival.medical.WoundNature;
import dev.oneforallsurvival.role.RoleBook;
import ichttt.mods.firstaid.api.enums.EnumPlayerPart;
import java.util.List;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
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
 * La nature du dernier coup au stéthoscope (lot P4, feature 57) : un coup d'épée est tranchant, un coup de poing
 * contondant, une chute, un taser ; le médecin la lit, un citoyen jamais ; un saignement ne l'efface pas.
 */
@GameTestHolder("oneforallsurvival")
@PrefixGameTestTemplate(false)
public final class StethoscopeNatureGameTests {

    private static final String LOT = "police_nature";

    private StethoscopeNatureGameTests() {}

    @AfterBatch(batch = LOT)
    public static void apres(ServerLevel level) {
        SoinsGameTests.apres(level);
    }

    private static JoueurDeTest medecin(SoinsGameTests.Scene s, String nom) {
        JoueurDeTest m = s.joueur(nom, RoleBook.DOCTOR_ROLE_ID, new Vec3(2.5, 1, 3.5));
        BlesseGameTests.sansProtectionDEntree(m.joueur());
        m.joueur().setItemInHand(InteractionHand.MAIN_HAND, StethoscopeGameTests.stethoscope());
        return m;
    }

    private static Diagnosis fiche(GameTestHelper helper, JoueurDeTest medecin, ServerPlayer patient) {
        StethoscopeService.forget(medecin.uuid());
        medecin.diagnosticsRecus();
        SoinsReservesGameTests.regarder(medecin.joueur(), patient);
        medecin.joueur().interactOn(patient, InteractionHand.MAIN_HAND);
        List<DiagnosisPacket> recus = medecin.diagnosticsRecus();
        helper.assertTrue(recus.size() == 1, "une fiche : " + recus.size());
        return recus.get(0).diagnosis();
    }

    private static void coup(GameTestHelper helper, ServerPlayer agresseur, ServerPlayer victime, ItemStack arme) {
        agresseur.setItemInHand(InteractionHand.MAIN_HAND, arme);
        helper.assertTrue(BlesseGameTests.avecJcJ(helper, () -> BlesseGameTests.frapper(victime,
                victime.damageSources().playerAttack(agresseur), 3f)), "le coup doit porter");
    }

    private static void nature(GameTestHelper helper, Diagnosis d, WoundNature attendue) {
        helper.assertTrue(d.lastBlow().isPresent() && d.lastBlow().get().nature() == attendue,
                "nature attendue " + attendue + " : " + d.lastBlow());
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void unCoupDEpeeEstTranchant(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            JoueurDeTest m = medecin(s, "pn_m1");
            JoueurDeTest v = BlesseGameTests.joueur(s, "pn_v1", 4.5, 3.5);
            ServerPlayer a = BlesseGameTests.joueur(s, "pn_a1", 6.5, 6.5).joueur();
            coup(helper, a, v.joueur(), new ItemStack(Items.IRON_SWORD));
            nature(helper, fiche(helper, m, v.joueur()), WoundNature.SLASHING);
            helper.succeed();
        } finally {
            s.ranger();
        }
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void unCoupDePoingEstContondant(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            JoueurDeTest m = medecin(s, "pn_m2");
            JoueurDeTest v = BlesseGameTests.joueur(s, "pn_v2", 4.5, 3.5);
            ServerPlayer a = BlesseGameTests.joueur(s, "pn_a2", 6.5, 6.5).joueur();
            coup(helper, a, v.joueur(), ItemStack.EMPTY);
            nature(helper, fiche(helper, m, v.joueur()), WoundNature.BLUNT);
            helper.succeed();
        } finally {
            s.ranger();
        }
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void uneChuteUnTaserEtUneBrulure(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            JoueurDeTest m = medecin(s, "pn_m3");
            JoueurDeTest v = BlesseGameTests.joueur(s, "pn_v3", 4.5, 3.5);
            ServerPlayer p = v.joueur();
            helper.assertTrue(BlesseGameTests.frapper(p, p.damageSources().fall(), 3f), "la chute porte");
            nature(helper, fiche(helper, m, p), WoundNature.FALL);
            helper.assertTrue(BlesseGameTests.frapper(p, BlesseGameTests.type(p, ResourceKey.create(
                    Registries.DAMAGE_TYPE, new ResourceLocation("oneforallsurvival", "police_taser"))), 1f),
                    "le taser porte");
            nature(helper, fiche(helper, m, p), WoundNature.ELECTRIC);
            helper.assertTrue(BlesseGameTests.frapper(p, p.damageSources().lava(), 2f), "la lave porte");
            nature(helper, fiche(helper, m, p), WoundNature.BURN);
            helper.succeed();
        } finally {
            s.ranger();
        }
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void unSaignementNEffacePasLaNature(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            JoueurDeTest m = medecin(s, "pn_m4");
            JoueurDeTest v = BlesseGameTests.joueur(s, "pn_v4", 4.5, 3.5);
            ServerPlayer a = BlesseGameTests.joueur(s, "pn_a4", 6.5, 6.5).joueur();
            coup(helper, a, v.joueur(), new ItemStack(Items.IRON_AXE));
            SoinsReservesGameTests.regarder(m.joueur(), v.joueur());
            SaignementGameTests.saigne(v.joueur(), EnumPlayerPart.LEFT_ARM, WoundKind.BLEED_LIGHT);
            SaignementGameTests.tics(v.joueur(), 800);
            nature(helper, fiche(helper, m, v.joueur()), WoundNature.SLASHING);
            helper.succeed();
        } finally {
            s.ranger();
        }
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void unCitoyenNeLitJamaisLaNature(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            JoueurDeTest c = s.joueur("pn_c5", RoleBook.DEFAULT_ROLE_ID, new Vec3(2.5, 1, 3.5));
            BlesseGameTests.sansProtectionDEntree(c.joueur());
            c.joueur().setItemInHand(InteractionHand.MAIN_HAND, StethoscopeGameTests.stethoscope());
            JoueurDeTest v = BlesseGameTests.joueur(s, "pn_v5", 4.5, 3.5);
            ServerPlayer a = BlesseGameTests.joueur(s, "pn_a5", 6.5, 6.5).joueur();
            coup(helper, a, v.joueur(), new ItemStack(Items.IRON_SWORD));
            StethoscopeService.forget(c.uuid());
            c.diagnosticsRecus();
            c.composantsRecus();
            SoinsReservesGameTests.regarder(c.joueur(), v.joueur());
            c.joueur().interactOn(v.joueur(), InteractionHand.MAIN_HAND);
            helper.assertTrue(c.diagnosticsRecus().isEmpty(), "aucune fiche pour un citoyen");
            List<Component> lues = c.composantsRecus();
            helper.assertTrue(lues.stream().noneMatch(x -> x.toString().contains("wound_nature")
                    && !x.toString().isEmpty()), "aucune nature lue : " + lues);
            helper.succeed();
        } finally {
            s.ranger();
        }
    }
}
