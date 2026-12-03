package dev.oneforallsurvival.phone.store;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Set;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.Test;

/** Les applis de chaque téléphone : liées au phone_id, achat noté, désinstaller garde l'achat, remise à zéro. */
class PhoneAppsTest {

    private static final UUID TEL_A = new UUID(1, 1);
    private static final UUID TEL_B = new UUID(2, 2);

    @Test
    void installerEstParTelephone() {
        PhoneApps a = new PhoneApps();
        assertTrue(a.install(TEL_A, StoreApp.NOTES, true));
        assertTrue(a.isInstalled(TEL_A, StoreApp.NOTES));
        assertTrue(a.owned(TEL_A, StoreApp.NOTES));
        assertFalse(a.isInstalled(TEL_B, StoreApp.NOTES));
        assertEquals(Set.of(StoreApp.NOTES), a.installed(TEL_A));
        assertEquals(Set.of(), a.installed(TEL_B));
    }

    @Test
    void installerDeuxFoisNecritRien() {
        PhoneApps a = new PhoneApps();
        assertTrue(a.install(TEL_A, StoreApp.MAP, true));
        assertFalse(a.install(TEL_A, StoreApp.MAP, true));
        assertFalse(a.install(TEL_A, StoreApp.MAP, false));
    }

    @Test
    void desinstallerGardeLAchat() {
        PhoneApps a = new PhoneApps();
        a.install(TEL_A, StoreApp.ADS, true);
        assertTrue(a.uninstall(TEL_A, StoreApp.ADS));
        assertFalse(a.uninstall(TEL_A, StoreApp.ADS));
        assertFalse(a.isInstalled(TEL_A, StoreApp.ADS));
        assertTrue(a.owned(TEL_A, StoreApp.ADS));
    }

    @Test
    void reinstallationGratuiteNeNoteAucunAchat() {
        PhoneApps a = new PhoneApps();
        a.install(TEL_A, StoreApp.ADS, false);
        assertFalse(a.owned(TEL_A, StoreApp.ADS));
    }

    @Test
    void effacerVideTout() {
        PhoneApps a = new PhoneApps();
        a.install(TEL_A, StoreApp.ADS, true);
        a.install(TEL_B, StoreApp.MAP, true);
        a.erase(TEL_A);
        assertFalse(a.owned(TEL_A, StoreApp.ADS));
        assertTrue(a.isInstalled(TEL_B, StoreApp.MAP));
        assertEquals(1, a.phones());
    }

    @Test
    void disqueAller_retourEtCorruption() {
        PhoneApps a = new PhoneApps();
        a.install(TEL_A, StoreApp.ADS, true);
        a.install(TEL_A, StoreApp.NOTES, true);
        a.uninstall(TEL_A, StoreApp.NOTES);
        PhoneApps back = PhoneApps.load(a.save(new CompoundTag()));
        assertEquals(Set.of(StoreApp.ADS), back.installed(TEL_A));
        assertTrue(back.owned(TEL_A, StoreApp.NOTES));

        CompoundTag bad = new CompoundTag();
        bad.putString("phones", "x");
        assertEquals(0, PhoneApps.load(bad).phones());
    }

    @Test
    void toStringSansIdentifiant() {
        PhoneApps a = new PhoneApps();
        a.install(TEL_A, StoreApp.ADS, true);
        assertFalse(a.toString().contains(TEL_A.toString()));
        assertFalse(a.toString().contains("annonces"));
    }
}
