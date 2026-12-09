package dev.oneforallsurvival.townhall;

import dev.oneforallsurvival.role.RoleSavedData;
import javax.annotation.Nullable;
import java.util.UUID;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.server.level.ServerPlayer;

/**
 * Qui a pris une décision : le maire (par son pseudo du moment), l'équipe du serveur (sans nom à l'affichage, question 2
 * de Killian) ou le système. {@code toString} ne dit pas l'identifiant (leçon du 20/11/2026).
 */
public record RecordAuthor(@Nullable UUID id, String name, Kind kind) {

    public enum Kind { MAYOR, STAFF, SYSTEM }

    private static final int MAX_NAME = 32;

    public RecordAuthor {
        name = name == null ? "" : name.length() <= MAX_NAME ? name : name.substring(0, MAX_NAME);
    }

    /** Un joueur maire est le maire, même opérateur ; tout autre joueur est l'équipe. */
    public static RecordAuthor of(ServerPlayer player) {
        boolean mayor = RoleSavedData.get(player.server).book().isMayor(player.getUUID());
        return new RecordAuthor(player.getUUID(), player.getGameProfile().getName(),
                mayor ? Kind.MAYOR : Kind.STAFF);
    }

    /** Un joueur, comme {@link #of(ServerPlayer)} ; toute autre source (console, RCON, bloc) est l'équipe, sans nom. */
    public static RecordAuthor of(CommandSourceStack source) {
        if (source.getEntity() instanceof ServerPlayer player) {
            return of(player);
        }
        return new RecordAuthor(null, "", Kind.STAFF);
    }

    /** L'équipe du serveur, quel que soit le joueur (une correction n'est jamais un geste du maire). */
    public static RecordAuthor staff(CommandSourceStack source) {
        if (source.getEntity() instanceof ServerPlayer player) {
            return new RecordAuthor(player.getUUID(), player.getGameProfile().getName(), Kind.STAFF);
        }
        return new RecordAuthor(null, "", Kind.STAFF);
    }

    public static RecordAuthor system() {
        return new RecordAuthor(null, "", Kind.SYSTEM);
    }

    @Override
    public String toString() {
        return "RecordAuthor[" + kind + (name.isEmpty() ? "" : " " + name) + "]";
    }
}
