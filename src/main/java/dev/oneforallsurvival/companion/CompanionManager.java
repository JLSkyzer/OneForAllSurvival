package dev.oneforallsurvival.companion;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

/** Faire apparaître et disparaître les compagnons : la règle de {@code /compagnon}, hors de toute commande. */
public final class CompanionManager {

    private CompanionManager() {}

    /**
     * Bascule : si le joueur a déjà ce compagnon (dans n'importe quel monde), il disparaît ; sinon il apparaît à côté du joueur.
     *
     * @return vrai s'il vient d'apparaître, faux s'il vient de disparaître
     */
    public static boolean toggle(ServerPlayer owner, CompanionKind kind) {
        List<CompanionEntity> existing = find(owner.getServer(), owner, kind);
        if (!existing.isEmpty()) {
            existing.forEach(CompanionEntity::discard);
            return false;
        }
        spawn(owner, kind);
        return true;
    }

    public static CompanionEntity spawn(ServerPlayer owner, CompanionKind kind) {
        ServerLevel level = owner.serverLevel();
        CompanionEntity companion = CompanionRegistry.COMPANION.get().create(level);
        companion.setKind(kind);
        companion.setOwner(owner.getUUID());
        companion.placeNear(owner);
        level.addFreshEntity(companion);
        return companion;
    }

    /** Les compagnons de ce joueur et de ce personnage, dans tous les mondes chargés. */
    public static List<CompanionEntity> find(MinecraftServer server, ServerPlayer owner, CompanionKind kind) {
        List<CompanionEntity> found = new ArrayList<>();
        for (ServerLevel level : server.getAllLevels()) {
            for (CompanionEntity companion : level.getEntities(CompanionRegistry.COMPANION.get(),
                    c -> owner.getUUID().equals(c.ownerId()) && c.kind() == kind && !c.isRemoved())) {
                found.add(companion);
            }
        }
        return found;
    }

    /**
     * Le joueur a changé de monde : son compagnon le rejoint, sauf s'il en a déjà un tout neuf là-bas. Le premier disparaît
     * dans tous les cas ; jamais deux du même personnage pour un même joueur.
     */
    static void followAcrossDimension(ServerPlayer owner, CompanionEntity old) {
        CompanionKind kind = old.kind();
        boolean alreadyThere = false;
        for (CompanionEntity companion : find(owner.getServer(), owner, kind)) {
            if (companion != old && companion.level() == owner.level()) {
                alreadyThere = true;
            }
        }
        old.discard();
        if (!alreadyThere) {
            spawn(owner, kind);
        }
    }
}
