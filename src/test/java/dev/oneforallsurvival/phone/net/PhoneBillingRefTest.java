package dev.oneforallsurvival.phone.net;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** La référence d'une facture d'abonnement (lot T6, tâche 2) : écrite à l'émission, relue à chaque présentation. */
class PhoneBillingRefTest {

    private static final UUID SIM = UUID.fromString("12345678-1234-1234-1234-123456789abc");
    private static final long JOUR = LocalDate.of(2026, 6, 14).toEpochDay();

    private static PhoneBilling.Ref ref(String nom) {
        return new PhoneBilling.Ref("abcdef123456", SIM, 20, JOUR, 10L, "0612345678", nom);
    }

    @Test
    void laReferenceFaitLAllerRetour() {
        PhoneBilling.Ref ref = ref("Mairie");
        assertEquals("1/abcdef123456/" + SIM + "/20/" + JOUR + "/10/0612345678/Mairie", ref.encode());
        assertEquals(ref, PhoneBilling.Ref.parse(ref.encode()).orElseThrow());
        assertEquals(LocalDate.of(2026, 6, 14), ref.day());
    }

    @Test
    void leNomPeutContenirUneBarre() {
        assertEquals("Port / Nord/Sud",
                PhoneBilling.Ref.parse(ref("Port / Nord/Sud").encode()).orElseThrow().operatorName());
    }

    @Test
    void uneReferenceAbimeeOuDUneVersionInconnueNeSeLitPas() {
        String bonne = ref("Mairie").encode();
        assertTrue(PhoneBilling.Ref.parse(bonne).isPresent(), "témoin");
        String[] abimees = {null, "", "1/", "1/abcdef123456", "2/" + bonne.substring(2), bonne.substring(2),
                bonne.replace(SIM.toString(), "pas-un-uuid"), bonne.replace("/20/", "/vingt/"),
                bonne.replace("/10/", "/dix/"), "1//" + SIM + "/0/1/7/0612345678/Mairie",
                "1/abcdef123456/" + SIM + "/0/1/7//Mairie"};
        for (String abimee : abimees) {
            assertTrue(PhoneBilling.Ref.parse(abimee).isEmpty(), "lue alors qu'abîmée : " + abimee);
        }
    }
}
