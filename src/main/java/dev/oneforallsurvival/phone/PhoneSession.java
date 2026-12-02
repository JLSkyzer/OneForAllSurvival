package dev.oneforallsurvival.phone;

import dev.oneforallsurvival.machine.ItemBattery;
import dev.oneforallsurvival.phone.PhoneStatePacket.Lock;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.world.InteractionHand;

/**
 * Un téléphone ouvert par un joueur, côté serveur seulement (jamais sauvegardé : un redémarrage ou une déconnexion
 * ferme tout). Le numéro {@link #id} grandit à chaque ouverture : un geste qui porte un autre numéro est périmé.
 * L'état du verrou de la session ({@link #lock}) est celui que ce joueur a atteint ; ce que le téléphone sait (code,
 * blocage, réglages) vit dans {@link PhoneData}.
 */
public final class PhoneSession {

    private final int id;
    private final UUID phoneId;
    private final InteractionHand hand;
    private final ItemBattery.Prepaid prepaid = new ItemBattery.Prepaid();
    private Lock lock;
    /** Le sel du code qui a déverrouillé cette session (ou qu'elle a posé) : un autre sel, et elle n'est plus ouverte. */
    @Nullable private String unlockedSalt;
    /** Le pourcentage de batterie que le client connaît (dernier état envoyé) : un autre déclenche un {@code UPDATE}. */
    private int shownPercent;
    /** La vue réseau que le client connaît (dernier état envoyé) : le relevé du signal n'envoie qu'une vue différente. */
    private PhoneNetView shownNet = PhoneNetView.NONE;
    /** Les tics depuis le dernier relevé du signal ({@code signalRefreshTicks}). */
    private int sinceRefresh;
    /** Le tic du serveur où le viseur de l'appareil photo s'est ouvert (lot T4, tâche 5) ; {@code -1} : viseur fermé. */
    private long cameraSince = -1L;

    PhoneSession(int id, UUID phoneId, InteractionHand hand, Lock lock) {
        this.id = id;
        this.phoneId = phoneId;
        this.hand = hand;
        this.lock = lock;
    }

    public int id() {
        return id;
    }

    public UUID phoneId() {
        return phoneId;
    }

    public InteractionHand hand() {
        return hand;
    }

    public Lock lock() {
        return lock;
    }

    void setLock(Lock lock) {
        this.lock = lock;
        if (lock != Lock.UNLOCKED) {
            unlockedSalt = null;
        }
    }

    /** Déverrouille la session par le code dont {@code salt} est le sel. */
    void unlock(String salt) {
        this.lock = Lock.UNLOCKED;
        this.unlockedSalt = salt;
    }

    @Nullable String unlockedSalt() {
        return unlockedSalt;
    }

    int shownPercent() {
        return shownPercent;
    }

    void showPercent(int percent) {
        this.shownPercent = percent;
    }

    PhoneNetView shownNet() {
        return shownNet;
    }

    void showNet(PhoneNetView net) {
        this.shownNet = net;
    }

    /** Compte un tic ; vrai (et repart de zéro) quand {@code every} tics sont passés depuis le dernier relevé. */
    boolean refreshDue(int every) {
        if (++sinceRefresh >= Math.max(1, every)) {
            sinceRefresh = 0;
            return true;
        }
        return false;
    }

    /** Le viseur est-il ouvert ? Le téléphone reste en main, l'écran est fermé : la session continue, batterie comprise. */
    public boolean cameraOpen() {
        return cameraSince >= 0L;
    }

    /** Le tic d'ouverture du viseur, ou {@code -1}. */
    public long cameraSince() {
        return cameraSince;
    }

    void openCamera(long tick) {
        this.cameraSince = Math.max(0L, tick);
    }

    void closeCamera() {
        this.cameraSince = -1L;
    }

    /** Les tics d'écran déjà payés (dépense par blocs, tâche 6). */
    public ItemBattery.Prepaid prepaid() {
        return prepaid;
    }
}
