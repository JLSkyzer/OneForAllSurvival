package dev.oneforallsurvival.medical;

import net.minecraft.server.level.ServerPlayer;

/**
 * Les plâtres arrivés au bout : évalués à chaque tic d'un joueur connecté et à sa connexion, sur le temps du monde
 * principal, qui court sans lui.
 */
public final class ConsolidationService {

    private ConsolidationService() {}

    public static void tick(ServerPlayer player) {
        check(player, FractureService.now(player));
    }

    /** Guérit les plâtres consolidés à cet instant du monde. */
    public static void check(ServerPlayer player, long now) {
        if (!player.isAlive()) {
            return;
        }
        for (Wound w : BodyWounds.get(player)) {
            if (w.kind() == WoundKind.FRACTURE && (w.a() & FractureRules.CAST) != 0
                    && ConsolidationRules.remaining(w.sinceGameTime(), now, MedicalConfig.consolidationMinutes(), w.b(),
                            MedicalConfig.corticoidBonusMinutes()) == 0L) {
                WoundsService.cure(player, o -> o.part() == w.part() && o.kind() == WoundKind.FRACTURE);
                FractureService.tell(player, "healed", w.part());
                FractureService.record(player, null, "healed", w.part());
                MedicalSounds.careDone(player);
            }
        }
    }
}
