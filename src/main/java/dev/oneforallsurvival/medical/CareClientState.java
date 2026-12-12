package dev.oneforallsurvival.medical;

import java.util.Map;
import java.util.Optional;
import java.util.Set;
import javax.annotation.Nullable;
import net.minecraft.resources.ResourceLocation;

/**
 * Ce que le client a reçu du soin ciblé : la dernière ouverture, le dernier avancement, et les objets dont le mod prend
 * le soin sur un joueur (tâche 4). Simple dépôt, sans classe du client ; rien n'y est cru par le serveur.
 */
public final class CareClientState {

    @Nullable
    private static volatile CarePackets.Open lastOpen;
    @Nullable
    private static volatile CarePackets.Progress lastProgress;
    private static volatile Set<ResourceLocation> takeoverSelf = Set.of();
    private static volatile Set<ResourceLocation> takeoverOthers = Set.of();
    private static volatile Map<ResourceLocation, PillRules.Family> pills = Map.of();
    private static volatile boolean keepOriginalEffects;

    private CareClientState() {}

    static void open(CarePackets.Open packet) {
        lastOpen = packet;
    }

    static void progress(CarePackets.Progress packet) {
        lastProgress = packet;
    }

    static void takeover(CarePackets.Takeover packet) {
        takeoverSelf = Set.copyOf(packet.self());
        takeoverOthers = Set.copyOf(packet.others());
    }

    /**
     * Le serveur prend-il le soin de cet objet sur un joueur ({@code self} : sur soi ; sinon sur un autre) ? Vu de la
     * dernière liste reçue ; faux avant toute liste.
     */
    public static boolean takesOver(@Nullable ResourceLocation item, boolean self) {
        return item != null && (self ? takeoverSelf : takeoverOthers).contains(item);
    }

    static void pills(PillFamiliesPacket packet) {
        pills = packet.families();
        keepOriginalEffects = packet.keepOriginal();
    }

    /** Le serveur laisse-t-il aux pilules utiles les effets d'Hospitals ? Faux avant toute liste. */
    public static boolean keepOriginalEffects() {
        return keepOriginalEffects;
    }

    /** La famille d'une pilule d'après la dernière liste reçue ; vide avant toute liste. */
    public static Optional<PillRules.Family> family(@Nullable ResourceLocation item) {
        return item == null ? Optional.empty() : Optional.ofNullable(pills.get(item));
    }

    /** Oublie tout (déconnexion). */
    public static void clear() {
        lastOpen = null;
        lastProgress = null;
        takeoverSelf = Set.of();
        takeoverOthers = Set.of();
        pills = Map.of();
        keepOriginalEffects = false;
    }

    @Nullable
    public static CarePackets.Open lastOpen() {
        return lastOpen;
    }

    @Nullable
    public static CarePackets.Progress lastProgress() {
        return lastProgress;
    }
}
