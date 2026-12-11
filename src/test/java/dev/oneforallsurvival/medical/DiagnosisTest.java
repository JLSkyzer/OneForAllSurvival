package dev.oneforallsurvival.medical;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.oneforallsurvival.medical.Diagnosis.EffectLine;
import dev.oneforallsurvival.medical.Diagnosis.WoundLine;
import ichttt.mods.firstaid.api.enums.EnumPlayerPart;
import java.util.ArrayList;
import java.util.List;
import java.util.OptionalInt;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import org.junit.jupiter.api.Test;

/** Lot M2, tâche 7 : ce que le stéthoscope dit, et ses bornes. */
class DiagnosisTest {

    private static List<PartState> parts() {
        List<PartState> out = new ArrayList<>();
        for (EnumPlayerPart p : EnumPlayerPart.VALUES) {
            out.add(new PartState(p, 2f, 4));
        }
        return out;
    }

    @Test
    void leMedecinLitLesHuitPartiesEtLeTempsARelever() {
        Diagnosis d = Diagnosis.forDoctor(parts(), true, 6000, 1200, List.of(), List.of());
        assertEquals(8, d.parts().size());
        assertTrue(d.wounded());
        assertEquals(OptionalInt.of(300), d.downedSeconds());
        assertEquals(OptionalInt.of(60), d.convalescenceSeconds());
        assertTrue(d.downed());
    }

    @Test
    void pasAterrePasDeTempsAterre() {
        Diagnosis d = Diagnosis.forDoctor(parts(), false, -1, 0, List.of(), List.of());
        assertFalse(d.downed());
        assertEquals(OptionalInt.empty(), d.convalescenceSeconds());
    }

    @Test
    void lesSecondesSArrondissentVersLeHautEtZeroResteZero() {
        assertEquals(0, Diagnosis.secondsOf(0));
        assertEquals(1, Diagnosis.secondsOf(1));
        assertEquals(1, Diagnosis.secondsOf(20));
        assertEquals(2, Diagnosis.secondsOf(21));
        assertEquals(0, Diagnosis.secondsOf(-5));
        // À zéro tic restant, le joueur est encore à terre : la durée vaut 0, pas « absente ».
        assertEquals(OptionalInt.of(0), Diagnosis.forDoctor(parts(), false, 0, 0, List.of(), List.of()).downedSeconds());
    }

    @Test
    void lesDureesEtLesEffetsSontBornes() {
        List<EffectLine> many = new ArrayList<>();
        for (int i = 0; i < 100; i++) {
            many.add(new EffectLine("effect.minecraft.speed", i, 10));
        }
        Diagnosis d = Diagnosis.forDoctor(parts(), false, Integer.MAX_VALUE, Integer.MAX_VALUE, many, List.of());
        assertEquals(Diagnosis.MAX_EFFECTS, d.effects().size());
        assertEquals(Diagnosis.MAX_SECONDS, d.downedSeconds().getAsInt());
        assertEquals(Diagnosis.MAX_SECONDS, d.convalescenceSeconds().getAsInt());
        EffectLine e = new EffectLine("x".repeat(500), 9999, 9_999_999);
        assertEquals(Diagnosis.MAX_KEY, e.key().length());
        assertEquals(Diagnosis.MAX_AMPLIFIER, e.amplifier());
        assertEquals(Diagnosis.MAX_SECONDS, e.seconds());
        assertEquals(Diagnosis.INFINITE, new EffectLine("a", 0, -40).seconds());
    }

    @Test
    void auPlusHuitParties() {
        List<PartState> trop = new ArrayList<>(parts());
        trop.add(new PartState(EnumPlayerPart.HEAD, 1f, 4));
        assertEquals(8, Diagnosis.forDoctor(trop, false, -1, 0, List.of(), List.of()).parts().size());
    }

    /** Q6 : un citoyen lit « respire », ou « respire faiblement » à terre ; jamais « ne respire pas ». */
    @Test
    void unCitoyenLitQueLeBlesseRespire() {
        TranslatableContents debout = (TranslatableContents) Diagnosis.forCitizen(false, false, false).getContents();
        TranslatableContents aTerre = (TranslatableContents) Diagnosis.forCitizen(true, false, false).getContents();
        assertEquals("message.oneforallsurvival.stethoscope.breathes", debout.getKey());
        assertEquals("message.oneforallsurvival.stethoscope.breathes_faintly", aTerre.getKey());
        assertTrue(Diagnosis.forCitizen(false, false, false).getSiblings().isEmpty(), "rien d'autre sans blessure");
    }

    /** Lot M4 : il lit aussi ce qui se voit, « saigne » et « boite », et rien d'autre. */
    @Test
    void unCitoyenLitSaigneEtBoite() {
        assertEquals("message.oneforallsurvival.stethoscope.bleeds", ajout(true, false));
        assertEquals("message.oneforallsurvival.stethoscope.limps", ajout(false, true));
        assertEquals("message.oneforallsurvival.stethoscope.bleeds_and_limps", ajout(true, true));
    }

    private static String ajout(boolean saigne, boolean boite) {
        List<Component> suite = Diagnosis.forCitizen(false, saigne, boite).getSiblings();
        return ((TranslatableContents) suite.get(suite.size() - 1).getContents()).getKey();
    }

    @Test
    void lesBlessuresSeLisentDeLaTeteAuxPiedsAvecCeQuiResteDeConsolidation() {
        List<Wound> blessures = List.of(
                new Wound(EnumPlayerPart.LEFT_FOOT, WoundKind.BLEED_LIGHT, 0, 0, BleedingRules.SLOWED),
                new Wound(EnumPlayerPart.LEFT_LEG, WoundKind.FRACTURE, 1000, FractureRules.CAST, 1),
                new Wound(EnumPlayerPart.HEAD, WoundKind.INFECTION, 0, 0,
                        new InfectionRules.State(InfectionRules.Stage.FEVER, 0, 2, 0).b()));
        List<WoundLine> lues = Diagnosis.woundLines(blessures, 1000 + 20 * 60, 30, 10, 3);
        assertEquals(List.of(EnumPlayerPart.HEAD, EnumPlayerPart.LEFT_LEG, EnumPlayerPart.LEFT_FOOT),
                lues.stream().map(WoundLine::part).toList());
        assertEquals(new WoundLine(EnumPlayerPart.HEAD, WoundKind.INFECTION, 1, 0, 2, 3), lues.get(0));
        // 30 minutes, moins une écoulée, moins 10 pour la dose de corticoïde.
        assertEquals(new WoundLine(EnumPlayerPart.LEFT_LEG, WoundKind.FRACTURE, FractureRules.CAST, 19 * 60, 1, 0),
                lues.get(1));
        assertEquals(BleedingRules.SLOWED, lues.get(2).state());
    }
}
