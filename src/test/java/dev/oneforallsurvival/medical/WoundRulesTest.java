package dev.oneforallsurvival.medical;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import ichttt.mods.firstaid.api.enums.EnumPlayerPart;
import java.util.List;
import org.junit.jupiter.api.Test;

class WoundRulesTest {

    private static Wound w(EnumPlayerPart part, WoundKind kind) {
        return Wound.of(part, kind, 10L);
    }

    @Test
    void uneFamilleParPartie() {
        List<Wound> one = WoundRules.add(List.of(), w(EnumPlayerPart.LEFT_ARM, WoundKind.BLEED_LIGHT)).orElseThrow();
        assertTrue(WoundRules.add(one, w(EnumPlayerPart.LEFT_ARM, WoundKind.BLEED_SEVERE)).isEmpty());
        assertTrue(WoundRules.add(one, w(EnumPlayerPart.LEFT_ARM, WoundKind.BLEED_LIGHT)).isEmpty());
        List<Wound> three = WoundRules.add(one, w(EnumPlayerPart.LEFT_ARM, WoundKind.FRACTURE)).orElseThrow();
        three = WoundRules.add(three, w(EnumPlayerPart.LEFT_ARM, WoundKind.INFECTION)).orElseThrow();
        assertEquals(3, three.size());
        assertEquals(2, WoundRules.add(one, w(EnumPlayerPart.RIGHT_ARM, WoundKind.BLEED_SEVERE)).orElseThrow().size());
    }

    @Test
    void lInterneAuTorseSeulLaFractureSurUnMembre() {
        for (EnumPlayerPart part : EnumPlayerPart.VALUES) {
            boolean trunk = part == EnumPlayerPart.HEAD || part == EnumPlayerPart.BODY;
            assertEquals(part == EnumPlayerPart.BODY, WoundRules.allowed(part, WoundKind.BLEED_INTERNAL), part.name());
            assertEquals(!trunk, WoundRules.allowed(part, WoundKind.FRACTURE), part.name());
            assertTrue(WoundRules.allowed(part, WoundKind.BLEED_LIGHT), part.name());
            assertTrue(WoundRules.allowed(part, WoundKind.BLEED_SEVERE), part.name());
            assertTrue(WoundRules.allowed(part, WoundKind.INFECTION), part.name());
        }
        assertTrue(WoundRules.add(List.of(), w(EnumPlayerPart.HEAD, WoundKind.FRACTURE)).isEmpty());
        assertTrue(WoundRules.add(List.of(), w(EnumPlayerPart.LEFT_LEG, WoundKind.BLEED_INTERNAL)).isEmpty());
    }

    @Test
    void remplacerPrendLaPlaceDeSaFamilleSeulement() {
        List<Wound> list = List.of(w(EnumPlayerPart.BODY, WoundKind.BLEED_LIGHT),
                w(EnumPlayerPart.BODY, WoundKind.INFECTION));
        Wound internal = new Wound(EnumPlayerPart.BODY, WoundKind.BLEED_INTERNAL, 50L, 1, 2);
        assertEquals(List.of(internal, list.get(1)), WoundRules.replace(list, internal).orElseThrow());
        assertTrue(WoundRules.replace(list, w(EnumPlayerPart.HEAD, WoundKind.BLEED_LIGHT)).isEmpty());
        assertTrue(WoundRules.replace(list, w(EnumPlayerPart.BODY, WoundKind.FRACTURE)).isEmpty());
    }

    @Test
    void retirerRendUneListeNeuve() {
        List<Wound> list = List.of(w(EnumPlayerPart.BODY, WoundKind.BLEED_LIGHT),
                w(EnumPlayerPart.LEFT_LEG, WoundKind.FRACTURE));
        assertEquals(List.of(list.get(1)),
                WoundRules.without(list, x -> x.kind().family() == WoundKind.Family.BLEEDING));
        assertEquals(2, list.size());
        assertThrows(UnsupportedOperationException.class,
                () -> WoundRules.without(list, x -> false).add(list.get(0)));
        assertFalse(WoundRules.find(list, EnumPlayerPart.HEAD, WoundKind.Family.BLEEDING).isPresent());
    }

    @Test
    void lesChampsNegatifsSontRamenesAZero() {
        Wound wound = new Wound(EnumPlayerPart.HEAD, WoundKind.INFECTION, -5L, -1, -2);
        assertEquals(new Wound(EnumPlayerPart.HEAD, WoundKind.INFECTION, 0L, 0, 0), wound);
        assertThrows(NullPointerException.class, () -> Wound.of(null, WoundKind.INFECTION, 0L));
    }
}
