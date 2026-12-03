package dev.oneforallsurvival.nickname;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.oneforallsurvival.nickname.NicknamePolicy.Settings;
import dev.oneforallsurvival.nickname.NicknameRules.Refusal;
import dev.oneforallsurvival.nickname.NicknameRules.Verdict;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class NicknamePolicyTest {

    private static final long MINUTE = 60_000L;
    private static final Settings SETTINGS = new Settings(3, 20, 10 * MINUTE);

    private final UUID robin = UUID.randomUUID();
    private final UUID maelle = UUID.randomUUID();
    private NicknameData data;
    private Map<String, UUID> realNames;

    @BeforeEach
    void init() {
        data = new NicknameData();
        data.noteRealName(robin, "Robin");
        data.noteRealName(maelle, "Ma\u00EBlle");
        realNames = data.realNameKeys();
    }

    private Verdict check(UUID who, String requested, boolean staff, long now) {
        return NicknamePolicy.check(data, who, requested, staff, now, SETTINGS, realNames);
    }

    @Test
    void acceptsAFreeName() {
        Verdict v = check(robin, "Capitaine", false, 1_000);
        assertTrue(v.ok());
        assertEquals("Capitaine", v.nickname());
        assertNull(v.refusal());
    }

    @Test
    void refusesTheRealNameOfAnotherPlayerWhateverTheCaseAccentsOrSpaces() {
        for (String attempt : new String[] {"Ma\u00EBlle", "maelle", "MAELLE", "Mae lle", "Mae_lle", "ma\u00EBLLE",
                "Mae\u0308lle"}) {
            assertEquals(Refusal.REAL_NAME, check(robin, attempt, false, 1_000).refusal(), attempt);
        }
    }

    @Test
    void aPlayerMayDressHisOwnRealNameDifferently() {
        assertTrue(check(robin, "ROBIN", false, 1_000).ok());
    }

    @Test
    void refusesANicknameAlreadyTakenIgnoringCaseAccentsAndSpaces() {
        data.set(maelle, "Capitaine \u00C9clair", 0, true);
        for (String attempt : new String[] {"Capitaine \u00C9clair", "capitaine eclair", "CAPITAINE ECLAIR",
                "CapitaineEclair", "Capitaine_Eclair"}) {
            assertEquals(Refusal.TAKEN, check(robin, attempt, false, 1_000).refusal(), attempt);
        }
    }

    @Test
    void theTeamBypassesTheRealNameRuleAndTheDelayButNotTheShapeNorTheDuplicates() {
        data.set(robin, "Capitaine", 5_000, true);
        assertTrue(check(robin, "Maelle", true, 5_001).ok(), "ni ressemblance ni délai pour l'équipe");
        assertEquals(Refusal.INVISIBLE, check(robin, "Cap\u200Bitaine2", true, 5_001).refusal());
        assertEquals(Refusal.TOO_SHORT, check(robin, "ab", true, 5_001).refusal());
        data.set(maelle, "Pirate", 0, true);
        assertEquals(Refusal.TAKEN, check(robin, "pirate", true, 5_001).refusal());
    }

    @Test
    void theDelayCountsFromTheLastChangeAndGivesTheTimeLeft() {
        data.set(robin, "Capitaine", 100 * MINUTE, true);
        Verdict early = check(robin, "Pirate", false, 100 * MINUTE + 4 * MINUTE);
        assertEquals(Refusal.COOLDOWN, early.refusal());
        assertEquals(Long.toString(6 * MINUTE), early.argument());
        assertEquals(Refusal.COOLDOWN, check(robin, "Pirate", false, 100 * MINUTE + 10 * MINUTE - 1).refusal());
        assertTrue(check(robin, "Pirate", false, 100 * MINUTE + 10 * MINUTE).ok());
    }

    @Test
    void thereIsNoDelayBeforeTheFirstNickname() {
        assertTrue(check(robin, "Capitaine", false, 0).ok());
        assertTrue(check(robin, "Capitaine", false, 1).ok());
    }

    @Test
    void aTeamChangeDoesNotStartTheDelay() {
        data.set(robin, "Capitaine", 100 * MINUTE, false);
        assertEquals(0, data.changedAt(robin));
        assertTrue(check(robin, "Pirate", false, 100 * MINUTE + 1).ok());
    }

    @Test
    void resettingKeepsTheDelay() {
        data.set(robin, "Capitaine", 100 * MINUTE, true);
        assertTrue(data.reset(robin));
        assertFalse(data.reset(robin), "déjà retiré");
        assertEquals(Refusal.COOLDOWN, check(robin, "Pirate", false, 101 * MINUTE).refusal());
    }

    @Test
    void refusesTheSameNicknameTwice() {
        data.set(robin, "Capitaine", 0, true);
        assertEquals(Refusal.SAME, check(robin, "Capitaine", false, 100 * MINUTE).refusal());
        assertTrue(check(robin, "capitaine", false, 100 * MINUTE).ok(), "une autre casse est un changement");
    }

    @Test
    void aZeroDelayMeansNoDelay() {
        data.set(robin, "Capitaine", 100 * MINUTE, true);
        Settings none = new Settings(3, 20, 0);
        assertTrue(NicknamePolicy.check(data, robin, "Pirate", false, 100 * MINUTE, none, realNames).ok());
    }
}
