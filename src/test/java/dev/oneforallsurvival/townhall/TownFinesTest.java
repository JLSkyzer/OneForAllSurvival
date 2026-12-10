package dev.oneforallsurvival.townhall;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.OptionalLong;
import java.util.concurrent.atomic.AtomicReference;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import org.junit.jupiter.api.Test;

/** Le barème des amendes : motifs de la config, montants du maire au lendemain, bornes à la relecture. */
class TownFinesTest {

    private static final long MAX = 5_000L;

    private final AtomicReference<List<String>> config =
            new AtomicReference<>(List.of("tapage;Tapage;50", "vol;Vol;500"));

    private TownFines fines() {
        return TownFines.detached(config::get, MAX);
    }

    @Test
    void leDefautDeLaConfigTantQueRienNEstFixe() {
        TownFines fines = TownFines.detached();
        assertEquals(List.of("tapage", "degradation", "vol", "agression", "refus"),
                fines.motifs().stream().map(TownFines.Motif::id).toList());
        assertEquals(OptionalLong.of(50L), fines.amount("tapage"));
        assertEquals(OptionalLong.of(300L), fines.amount("refus"));
        assertEquals(OptionalLong.empty(), fines.motifs().get(0).next());
        assertEquals(OptionalLong.empty(), fines.amount("inconnu"));
        assertFalse(fines.applyNext(), "rien n'attend");
    }

    @Test
    void leMontantDuLendemainEntreALaCloture() {
        TownFines fines = fines();
        assertTrue(fines.setNext("vol", 800L));
        assertEquals(OptionalLong.of(500L), fines.amount("vol"), "rien ne change le jour même");
        assertEquals(OptionalLong.of(800L), fines.motifs().get(1).next());
        assertTrue(fines.applyNext());
        assertEquals(OptionalLong.of(800L), fines.amount("vol"));
        assertEquals(OptionalLong.empty(), fines.motifs().get(1).next());
        assertFalse(fines.setNext("inconnu", 10L), "motif inconnu refusé");
    }

    @Test
    void lesMontantsSontBornes() {
        TownFines fines = fines();
        fines.setNext("tapage", 999_999L);
        fines.setNext("vol", -3L);
        fines.applyNext();
        assertEquals(OptionalLong.of(MAX), fines.amount("tapage"));
        assertEquals(OptionalLong.of(0L), fines.amount("vol"));
    }

    @Test
    void uneEntreeMalEcriteEstIgnoree() {
        config.set(List.of("tapage;Tapage;50", "sans montant;x", "VOL;Majuscules;10", "vide;;10",
                "prix;Prix;dix", "neg;Négatif;-1", "tapage;Doublon;60", "refus;Refus d'obtempérer;300"));
        assertEquals(List.of("tapage", "refus"), fines().motifs().stream().map(TownFines.Motif::id).toList());
        assertEquals("Tapage", fines().motifs().get(0).label());
    }

    @Test
    void unMotifRetireDeLaConfigDisparait() {
        TownFines fines = fines();
        fines.setNext("vol", 800L);
        fines.applyNext();
        config.set(List.of("tapage;Tapage;50"));
        assertEquals(List.of("tapage"), fines.motifs().stream().map(TownFines.Motif::id).toList());
        assertEquals(OptionalLong.empty(), fines.amount("vol"));
        config.set(List.of("vol;Vol;500"));
        assertEquals(OptionalLong.of(800L), fines.amount("vol"), "le montant fixé revient avec le motif");
    }

    @Test
    void laRelectureGardeEtBorne() {
        TownFines fines = fines();
        fines.setNext("vol", 800L);
        fines.applyNext();
        fines.setNext("tapage", 70L);
        CompoundTag saved = fines.save(new CompoundTag());
        TownFines lu = TownFines.load(saved, config::get, MAX);
        assertEquals(OptionalLong.of(800L), lu.amount("vol"));
        assertEquals(OptionalLong.of(70L), lu.motifs().get(0).next());
        TownFines abaisse = TownFines.load(saved, config::get, 100L);
        assertEquals(OptionalLong.of(100L), abaisse.amount("vol"), "borne abaissée par l'équipe");

        ListTag list = saved.getList("fines", 10);
        for (int i = 0; i < 1_000; i++) {
            CompoundTag one = new CompoundTag();
            one.putString("id", "m" + i);
            one.putLong("now", 1L);
            list.add(one);
        }
        assertTrue(TownFines.load(saved, config::get, MAX).save(new CompoundTag()).getList("fines", 10).size() <= 256);
    }
}
