package dev.oneforallsurvival.police;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import org.junit.jupiter.api.Test;

/** Les règles pures du sac de preuves : chaîne de garde bornée, sans doublon de suite, et sac descellé définitif. */
class EvidenceBagTest {

    private static EvidenceBag.Custody porteur(int n) {
        return new EvidenceBag.Custody(new UUID(1L, n), "p" + n, n);
    }

    @Test
    void laChaineEstBorneeEtGardeLeScelleur() {
        List<EvidenceBag.Custody> chaine = new ArrayList<>();
        for (int i = 0; i < 100; i++) {
            chaine = EvidenceBag.append(chaine, porteur(i), 32);
        }
        assertEquals(32, chaine.size());
        assertEquals("p0", chaine.get(0).name(), "le scelleur est toujours gardé");
        assertEquals("p69", chaine.get(1).name(), "les plus anciens ensuite sont partis");
        assertEquals("p99", chaine.get(31).name());
    }

    @Test
    void leMemePorteurDeSuiteNeFaitQuUneEntree() {
        List<EvidenceBag.Custody> chaine = EvidenceBag.append(List.of(), porteur(1), 32);
        assertSame(chaine, EvidenceBag.append(chaine, new EvidenceBag.Custody(new UUID(1L, 1), "autre nom", 50), 32));
        chaine = EvidenceBag.append(chaine, porteur(2), 32);
        chaine = EvidenceBag.append(chaine, porteur(1), 32);
        assertEquals(3, chaine.size(), "revenu après un autre : une nouvelle entrée");
    }

    @Test
    void laChaineSEcritEtSeRelit() {
        CompoundTag data = new CompoundTag();
        data.putString("case", "2026-0001");
        assertTrue(EvidenceBag.note(data, porteur(1), 32));
        assertFalse(EvidenceBag.note(data, porteur(1), 32), "même porteur : rien ne change");
        assertTrue(EvidenceBag.note(data, porteur(2), 32));
        assertEquals(List.of(porteur(1), porteur(2)), EvidenceBag.custody(data.copy()));
    }

    @Test
    void unSacDescelleNeSeRescellePas() {
        assertTrue(EvidenceBag.blank(null), "un sac neuf se scelle");
        CompoundTag data = new CompoundTag();
        data.putString("case", "2026-0001");
        data.put("content", new CompoundTag());
        EvidenceBag.note(data, porteur(1), 32);
        assertFalse(EvidenceBag.blank(data), "un sac scellé ne se rescelle pas");
        EvidenceBag.markUnsealed(data, porteur(2), true);
        assertFalse(EvidenceBag.blank(data), "un sac descellé non plus");
        assertFalse(data.contains("content"), "il est vide");
        assertTrue(data.getBoolean("unsealed") && data.getBoolean("outsider"));
        assertFalse(EvidenceBag.note(data, porteur(3), 32), "la chaîne d'un sac descellé ne bouge plus");
    }

    @Test
    void unObjetInterditSeVoitAussiDansUnContenant() {
        Set<String> interdits = Set.of("m:coin", "m:bag");
        CompoundTag diamant = pile("minecraft:diamond");
        assertFalse(EvidenceBag.holds(diamant, interdits));
        assertTrue(EvidenceBag.holds(pile("m:coin"), interdits));
        CompoundTag boite = pile("minecraft:shulker_box");
        ListTag items = new ListTag();
        items.add(diamant.copy());
        items.add(pile("m:bag"));
        CompoundTag block = new CompoundTag();
        block.put("Items", items);
        CompoundTag tag = new CompoundTag();
        tag.put("BlockEntityTag", block);
        boite.put("tag", tag);
        assertTrue(EvidenceBag.holds(boite, interdits));
    }

    private static CompoundTag pile(String id) {
        CompoundTag tag = new CompoundTag();
        tag.putString("id", id);
        tag.putByte("Count", (byte) 1);
        return tag;
    }
}
