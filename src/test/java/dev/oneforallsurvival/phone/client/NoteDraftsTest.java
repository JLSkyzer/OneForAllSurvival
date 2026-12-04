package dev.oneforallsurvival.phone.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** Les brouillons de notes gardés quand le téléphone se range (lot T5) : à qui ils se rendent, et quand ils tombent. */
class NoteDraftsTest {

    private final UUID moi = UUID.randomUUID();
    private final UUID telephone = UUID.randomUUID();
    private final NoteDrafts.Key cle = new NoteDrafts.Key(moi, telephone, "OWNER:Maëlle");
    private final NoteDrafts.Draft brouillon = new NoteDrafts.Draft(null, "", "pain et sel");

    @Test
    void unBrouillonNeSeRendQuAuMemeJoueurSurLeMemeTelephone() {
        NoteDrafts drafts = new NoteDrafts();
        drafts.keep(cle, brouillon);
        assertTrue(drafts.get(new NoteDrafts.Key(moi, UUID.randomUUID(), cle.whose())).isEmpty(), "autre téléphone");
        assertTrue(drafts.get(new NoteDrafts.Key(UUID.randomUUID(), telephone, cle.whose())).isEmpty(), "autre joueur");
        assertEquals(Optional.of(brouillon), drafts.get(cle), "il reste après ces regards");
        drafts.keep(cle, null);
        assertTrue(drafts.get(cle).isEmpty());
    }

    @Test
    void unTelephoneEffaceOuPasseAUnAutreProprietairePerdSonBrouillon() {
        NoteDrafts drafts = new NoteDrafts();
        drafts.keep(cle, brouillon);
        drafts.erase(UUID.randomUUID());
        assertTrue(drafts.get(cle).isPresent());
        drafts.erase(telephone);
        assertTrue(drafts.get(cle).isEmpty(), "effacé avec le téléphone");
        drafts.keep(cle, brouillon);
        assertTrue(drafts.get(new NoteDrafts.Key(moi, telephone, "OWNER:Autre")).isEmpty(), "il a changé de mains");
        assertTrue(drafts.get(cle).isEmpty(), "et il ne revient pas");
    }

    @Test
    void leNombreDeBrouillonsEstBorne() {
        NoteDrafts drafts = new NoteDrafts();
        drafts.keep(cle, brouillon);
        for (int i = 0; i < NoteDrafts.MAX; i++) {
            drafts.keep(new NoteDrafts.Key(moi, UUID.randomUUID(), "x"), brouillon);
        }
        assertTrue(drafts.get(cle).isEmpty(), "le plus ancien est tombé");
    }

    @Test
    void leTelephoneDUneSessionEstReconnuUneFoisPuisRetenu() {
        NoteDrafts drafts = new NoteDrafts();
        assertTrue(drafts.phoneOf(3, Optional::empty).isEmpty(), "pas encore connu");
        assertEquals(Optional.of(telephone), drafts.phoneOf(3, () -> Optional.of(telephone)));
        assertEquals(Optional.of(telephone), drafts.phoneOf(3, () -> Optional.of(UUID.randomUUID())),
                "un autre téléphone pris en main ne le remplace pas");
        drafts.forgetSessions();
        assertTrue(drafts.phoneOf(3, Optional::empty).isEmpty());
    }

    @Test
    void leTexteNeSEcritPas() {
        assertFalse(brouillon.toString().contains("pain"));
    }
}
