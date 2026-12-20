package dev.oneforallsurvival.medical;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import dev.oneforallsurvival.medical.InfectionRules.Config;
import dev.oneforallsurvival.medical.InfectionRules.Dose;
import dev.oneforallsurvival.medical.InfectionRules.Stage;
import dev.oneforallsurvival.medical.InfectionRules.State;
import org.junit.jupiter.api.Test;

class InfectionRulesTest {

    private static final Config C = new Config(0.02, 3, 5, 100, 200, 3, 40);

    @Test
    void lesMainsEtLInstrumentMultiplientLaChanceSansPasserUn() {
        assertEquals(0.02, InfectionRules.chance(false, false, C), 1e-9);
        assertEquals(0.06, InfectionRules.chance(true, false, C), 1e-9);
        assertEquals(0.10, InfectionRules.chance(false, true, C), 1e-9);
        assertEquals(0.30, InfectionRules.chance(true, true, C), 1e-9);
        assertEquals(1, InfectionRules.chance(true, true, new Config(0.5, 3, 5, 1, 1, 1, 0)), 1e-9);
        assertEquals(0, InfectionRules.chance(true, true, new Config(0, 3, 5, 1, 1, 1, 0)), 1e-9);
    }

    @Test
    void unReglageAbsurdeEstRefuse() {
        assertThrows(IllegalArgumentException.class, () -> new Config(Double.NaN, 3, 5, 1, 1, 1, 0));
        assertThrows(IllegalArgumentException.class, () -> new Config(1.5, 3, 5, 1, 1, 1, 0));
        assertThrows(IllegalArgumentException.class, () -> new Config(0.1, Double.NaN, 5, 1, 1, 1, 0));
        assertThrows(IllegalArgumentException.class, () -> new Config(0.1, 3, 0.5, 1, 1, 1, 0));
        assertThrows(IllegalArgumentException.class, () -> new Config(0.1, 3, 5, 0, 1, 1, 0));
        assertThrows(IllegalArgumentException.class, () -> new Config(0.1, 3, 5, 1, 1, 0, 0));
    }

    @Test
    void lesStadesAvancentAuTicPres() {
        assertEquals(Stage.LOCAL, InfectionRules.next(Stage.LOCAL, 99, C));
        assertEquals(Stage.FEVER, InfectionRules.next(Stage.LOCAL, 100, C));
        assertEquals(Stage.FEVER, InfectionRules.next(Stage.FEVER, 199, C));
        assertEquals(Stage.SEVERE, InfectionRules.next(Stage.FEVER, 200, C));
        assertEquals(Stage.SEVERE, InfectionRules.next(Stage.SEVERE, Integer.MAX_VALUE, C));

        State s = State.fresh();
        for (int i = 0; i < 99; i++) {
            s = InfectionRules.tick(s, C);
        }
        assertEquals(new State(Stage.LOCAL, 99, 0, 0), s);
        assertEquals(new State(Stage.FEVER, 0, 0, 0), InfectionRules.tick(s, C));
    }

    @Test
    void lesDosesAttendentLeurEcartEtGuerissentSaufLeStadeGrave() {
        InfectionRules.Taken une = InfectionRules.dose(State.fresh(), C);
        assertEquals(Dose.COUNTED, une.dose());
        assertEquals(new State(Stage.LOCAL, 0, 1, 40), une.state());
        assertEquals(Dose.TOO_SOON, InfectionRules.dose(une.state(), C).dose());
        State attente = une.state();
        for (int i = 0; i < 39; i++) {
            attente = InfectionRules.tick(attente, C);
        }
        assertEquals(Dose.TOO_SOON, InfectionRules.dose(attente, C).dose(), "un tic avant la fin");
        attente = InfectionRules.tick(attente, C);
        InfectionRules.Taken deux = InfectionRules.dose(attente, C);
        assertEquals(Dose.COUNTED, deux.dose());
        State fievre = new State(Stage.FEVER, 5, 2, 0);
        assertEquals(Dose.CURED, InfectionRules.dose(fievre, C).dose());
        assertEquals(Dose.SURGERY, InfectionRules.dose(new State(Stage.SEVERE, 5, 2, 0), C).dose());
    }

    @Test
    void lesSecondesRestantesSArrondissentAuSuperieur() {
        assertEquals(0, InfectionRules.secondsLeft(State.fresh()));
        assertEquals(1, InfectionRules.secondsLeft(new State(Stage.LOCAL, 0, 1, 1)));
        assertEquals(1, InfectionRules.secondsLeft(new State(Stage.LOCAL, 0, 1, 20)));
        assertEquals(2, InfectionRules.secondsLeft(new State(Stage.LOCAL, 0, 1, 21)));
        assertEquals(2, InfectionRules.secondsLeft(new State(Stage.LOCAL, 0, 1, 40)));
        assertEquals(120, InfectionRules.secondsLeft(new State(Stage.LOCAL, 0, 1, 2400)));
        assertEquals(119, InfectionRules.secondsLeft(new State(Stage.LOCAL, 0, 1, 2380)));
        assertEquals(120, InfectionRules.secondsLeft(new State(Stage.LOCAL, 0, 1, 2381)));
    }

    @Test
    void leRappelNArriveQuUneFoisAuTicOuLEcartFinit() {
        State s = InfectionRules.dose(State.fresh(), C).state();
        int rappels = 0;
        for (int i = 0; i < 200; i++) {
            State apres = InfectionRules.tick(s, C);
            if (InfectionRules.reminderDue(s, apres, C)) {
                rappels++;
                assertEquals(0, apres.gap());
                assertEquals(39, i, "au quarantième tic, pas avant");
            }
            s = apres;
        }
        assertEquals(1, rappels);
    }

    @Test
    void pasDeRappelSansDoseEnGraveSansEcartOuQuandLaDerniereDoseGuerit() {
        State sansDose = new State(Stage.LOCAL, 0, 0, 1);
        assertEquals(false, InfectionRules.reminderDue(sansDose, InfectionRules.tick(sansDose, C), C));
        State grave = new State(Stage.SEVERE, 0, 1, 1);
        assertEquals(false, InfectionRules.reminderDue(grave, InfectionRules.tick(grave, C), C));
        State bascule = new State(Stage.FEVER, 199, 1, 1);
        assertEquals(Stage.SEVERE, InfectionRules.tick(bascule, C).stage());
        assertEquals(false, InfectionRules.reminderDue(bascule, InfectionRules.tick(bascule, C), C), "grave au même tic");
        State sansEcart = new State(Stage.LOCAL, 0, 1, 0);
        assertEquals(false, InfectionRules.reminderDue(sansEcart, InfectionRules.tick(sansEcart, C), C));
        State derniere = new State(Stage.LOCAL, 0, 3, 1);
        assertEquals(false, InfectionRules.reminderDue(derniere, InfectionRules.tick(derniere, C), C), "déjà guérie");
        State avant = new State(Stage.LOCAL, 0, 2, 1);
        assertEquals(true, InfectionRules.reminderDue(avant, InfectionRules.tick(avant, C), C));
    }

    @Test
    void lEtatSeRangeDansDeuxEntiersPositifs() {
        for (State s : new State[] {State.fresh(), new State(Stage.FEVER, 123456, 20, 72000),
            new State(Stage.SEVERE, 7, 0, 1)}) {
            assertEquals(true, s.b() >= 0 && s.a() >= 0);
            assertEquals(s, State.decode(s.a(), s.b()));
        }
        assertEquals(Stage.SEVERE, State.decode(0, 3).stage(), "valeur corrompue bornée");
    }
}
