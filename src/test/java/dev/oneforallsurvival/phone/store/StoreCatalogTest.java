package dev.oneforallsurvival.phone.store;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import org.junit.jupiter.api.Test;

/** Le catalogue de l'App Store : vide au départ, prix bornés, appli inconnue et NBT corrompu ignorés au chargement. */
class StoreCatalogTest {

    @Test
    void videAuDepart() {
        StoreCatalog c = new StoreCatalog();
        assertEquals(0, c.size());
        assertFalse(c.published(StoreApp.NOTES));
        assertTrue(c.price(StoreApp.NOTES).isEmpty());
    }

    @Test
    void prixBornes() {
        StoreCatalog c = new StoreCatalog();
        assertFalse(c.publish(StoreApp.NOTES, 0));
        assertFalse(c.publish(StoreApp.NOTES, -5));
        assertFalse(c.publish(StoreApp.NOTES, StoreCatalog.MAX_PRICE + 1));
        assertFalse(c.published(StoreApp.NOTES));
        assertTrue(c.publish(StoreApp.NOTES, StoreCatalog.MIN_PRICE));
        assertTrue(c.publish(StoreApp.MAP, StoreCatalog.MAX_PRICE));
        assertEquals(StoreCatalog.MAX_PRICE, c.price(StoreApp.MAP).getAsLong());
    }

    /** Lot Maire M4 : seule l'appli Mairie peut être publiée gratuite, et le prix 0 survit au disque. */
    @Test
    void seuleLaMairieEstGratuite() {
        StoreCatalog c = new StoreCatalog();
        for (StoreApp app : StoreApp.values()) {
            assertEquals(app == StoreApp.MAIRIE, StoreCatalog.validPrice(app, 0L), app.name());
        }
        assertFalse(c.publish(StoreApp.MAIRIE, -1));
        assertTrue(c.publish(StoreApp.MAIRIE, 0));
        StoreCatalog back = StoreCatalog.load(c.save(new CompoundTag()));
        assertEquals(0L, back.price(StoreApp.MAIRIE).getAsLong());
        assertTrue(back.published(StoreApp.MAIRIE));
    }

    @Test
    void changerLePrixEtRetirer() {
        StoreCatalog c = new StoreCatalog();
        c.publish(StoreApp.ADS, 10);
        c.publish(StoreApp.ADS, 25);
        assertEquals(25, c.price(StoreApp.ADS).getAsLong());
        assertEquals(1, c.size());
        assertTrue(c.withdraw(StoreApp.ADS));
        assertFalse(c.withdraw(StoreApp.ADS));
        assertEquals(List.of(), c.apps());
    }

    @Test
    void disqueAller_retour() {
        StoreCatalog c = new StoreCatalog();
        c.publish(StoreApp.ADS, 10);
        c.publish(StoreApp.NOTES, 30);
        StoreCatalog back = StoreCatalog.load(c.save(new CompoundTag()));
        assertEquals(List.of(StoreApp.ADS, StoreApp.NOTES), back.apps());
        assertEquals(30, back.price(StoreApp.NOTES).getAsLong());
    }

    @Test
    void appliInconnueEtPrixHorsBornesIgnoresAuChargement() {
        CompoundTag tag = new CompoundTag();
        ListTag list = new ListTag();
        list.add(ligne("annonces", 10));
        list.add(ligne("calculatrice", 10));
        list.add(ligne("carte", 0));
        list.add(ligne("notes", StoreCatalog.MAX_PRICE + 1));
        list.add(new CompoundTag());
        tag.put("apps", list);
        StoreCatalog c = StoreCatalog.load(tag);
        assertEquals(List.of(StoreApp.ADS), c.apps());
    }

    @Test
    void nbtCorrompuNeLevePas() {
        CompoundTag tag = new CompoundTag();
        tag.putString("apps", "pas une liste");
        assertEquals(0, StoreCatalog.load(tag).size());
        assertEquals(0, StoreCatalog.load(new CompoundTag()).size());
    }

    @Test
    void identifiantDAppli() {
        assertEquals(StoreApp.NOTES, StoreApp.fromId("Notes").orElseThrow());
        assertTrue(StoreApp.fromId(null).isEmpty());
        assertTrue(StoreApp.fromId("").isEmpty());
        assertTrue(StoreApp.fromId("x".repeat(StoreApp.MAX_ID_LENGTH + 1)).isEmpty());
        assertTrue(StoreApp.fromId("notes ").isEmpty());
    }

    private static CompoundTag ligne(String app, long price) {
        CompoundTag t = new CompoundTag();
        t.putString("app", app);
        t.putLong("price", price);
        return t;
    }
}
