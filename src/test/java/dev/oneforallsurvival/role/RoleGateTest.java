package dev.oneforallsurvival.role;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.UUID;
import net.minecraft.ChatFormatting;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** La réserve de rôle lue sur le registre seul ({@link RoleGate#hasRole}), sans serveur. */
class RoleGateTest {

    private RoleBook book;
    private UUID joueur;

    @BeforeEach
    void init() {
        book = RoleBook.withBuiltins();
        joueur = UUID.randomUUID();
    }

    @Test
    void unMedecinEstMedecin() {
        book.assign(joueur, RoleBook.DOCTOR_ROLE_ID);
        assertTrue(RoleGate.hasRole(book, joueur, RoleBook.DOCTOR_ROLE_ID));
        assertTrue(RoleGate.isDoctor(book, joueur));
        assertFalse(RoleGate.isEngineer(book, joueur));
    }

    @Test
    void unCitoyenNEstPasMedecin() {
        assertFalse(RoleGate.isDoctor(book, joueur));
        assertTrue(RoleGate.hasRole(book, joueur, RoleBook.DEFAULT_ROLE_ID));
    }

    @Test
    void unRoleSupprimeRendCitoyen() {
        book.createRole("pompier", "Pompier", ChatFormatting.DARK_RED);
        book.assign(joueur, "pompier");
        assertTrue(RoleGate.hasRole(book, joueur, "pompier"));
        book.deleteRole("pompier");
        assertFalse(RoleGate.hasRole(book, joueur, "pompier"));
        assertTrue(RoleGate.hasRole(book, joueur, RoleBook.DEFAULT_ROLE_ID));
    }

    @Test
    void unRoleInconnuNEstJamaisPorte() {
        assertFalse(RoleGate.hasRole(book, joueur, "inconnu"));
        assertFalse(RoleGate.hasRole(book, joueur, null));
    }

    @Test
    void leMedecinEstUnRoleCodeEnDur() {
        assertTrue(book.role(RoleBook.DOCTOR_ROLE_ID).orElseThrow().builtin());
    }

    @Test
    void hasRoleLitLeRoleDuPolicier() {
        book.assign(joueur, RoleBook.POLICE_ROLE_ID);
        assertTrue(RoleGate.hasRole(book, joueur, "policier"));
        assertTrue(RoleGate.isPolice(book, joueur));
        assertFalse(RoleGate.hasRole(book, joueur, "ingenieur"));
        assertFalse(RoleGate.isEngineer(book, joueur));
        assertFalse(RoleGate.isPolice(book, UUID.randomUUID()), "un citoyen par défaut n'est pas policier");
        assertTrue(book.role(RoleBook.POLICE_ROLE_ID).orElseThrow().builtin());
    }
}
