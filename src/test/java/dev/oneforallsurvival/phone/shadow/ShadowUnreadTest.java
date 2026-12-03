package dev.oneforallsurvival.phone.shadow;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** La pastille d'Ombre (lot T5, tâche 8) : par téléphone et par canal, en mémoire. */
class ShadowUnreadTest {

    private final ShadowUnread unread = new ShadowUnread();
    private final UUID auteur = UUID.randomUUID();
    private final UUID lecteur = UUID.randomUUID();

    @Test
    void unMessageMarqueLesAutresMembresJusquALOuvertureDuCanal() {
        unread.posted("quai", Set.of(auteur, lecteur), auteur);
        unread.posted("port", Set.of(lecteur), auteur);
        assertFalse(unread.any(auteur), "jamais l'auteur");
        assertTrue(unread.has(lecteur, "quai"));
        unread.opened(lecteur, "quai");
        assertFalse(unread.has(lecteur, "quai"));
        assertTrue(unread.any(lecteur));
        unread.opened(lecteur, "port");
        assertFalse(unread.any(lecteur));
    }

    @Test
    void quitterFermerEffacerEtViderOublient() {
        unread.posted("quai", Set.of(auteur, lecteur), null);
        unread.opened(auteur, "quai");
        unread.posted("quai", Set.of(auteur, lecteur), null);
        unread.closed("quai");
        assertFalse(unread.any(auteur));
        assertFalse(unread.any(lecteur));
        unread.posted("quai", Set.of(lecteur), auteur);
        unread.erased(lecteur);
        assertFalse(unread.any(lecteur));
        unread.posted("quai", Set.of(lecteur), auteur);
        unread.clear();
        assertFalse(unread.any(lecteur));
    }
}
