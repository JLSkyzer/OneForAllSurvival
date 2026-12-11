package dev.oneforallsurvival.medical;

import java.util.List;
import java.util.function.Predicate;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;

/**
 * Le seul service qui fait vivre les blessures durables ({@link BodyWounds}) : tic des joueurs connectés, connexion,
 * changement de dimension, clone, mort, guérison par l'équipe. Chaque genre (saignement, fracture, infection) vient
 * compléter {@link #tick} et {@link #refresh} ; le socle n'a aucune règle de genre.
 */
public final class WoundsService {

    private WoundsService() {}

    /** Retire les blessures qui répondent au filtre et remet les vues à jour ; rend leur nombre. */
    public static int cure(ServerPlayer player, Predicate<Wound> filter) {
        int cured = BodyWounds.remove(player, filter);
        if (cured > 0) {
            refresh(player);
        }
        return cured;
    }

    /** Un tic d'un joueur connecté qui porte des blessures. */
    private static void tick(ServerPlayer player, List<Wound> wounds) {
        BleedingService.tick(player);
        InfectionService.tick(player, FractureService.now(player));
        ConsolidationService.tick(player);
        if (WoundViews.stale(player)) {
            refresh(player);
        }
    }

    /** Remet les vues d'après l'état (effets, ralentissements), perdues à la connexion, au clone, à la dimension. */
    static void refresh(ServerPlayer player) {
        WoundViews.refresh(player);
    }

    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        for (ServerPlayer player : event.getServer().getPlayerList().getPlayers()) {
            List<Wound> wounds = BodyWounds.get(player);
            if (!wounds.isEmpty()) {
                tick(player, wounds);
            }
        }
    }

    public static void onLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            // Un plâtre a pu finir pendant l'absence.
            ConsolidationService.tick(player);
            refresh(player);
        }
    }

    public static void onChangedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            refresh(player);
        }
    }

    /**
     * Forge recopie les données persistantes sur le nouveau joueur avant cet événement : après une mort elles ont déjà
     * été effacées par {@link #onLivingDeath}, sinon (retour de l'End) l'état suit. La connexion du nouveau joueur
     * n'existe pas forcément encore : rien n'est envoyé ici.
     */
    public static void onClone(PlayerEvent.Clone event) {
        if (event.getEntity() instanceof ServerPlayer player && player.connection != null) {
            refresh(player);
        }
    }

    /** La mort efface tout (priorité la plus basse : une mort annulée par un autre mod n'efface rien). */
    public static void onLivingDeath(LivingDeathEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            BodyWounds.clear(player);
        }
    }
}
