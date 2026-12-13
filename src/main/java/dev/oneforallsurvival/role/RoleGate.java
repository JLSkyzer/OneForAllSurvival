package dev.oneforallsurvival.role;

import java.util.UUID;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.common.util.FakePlayer;

/**
 * Réserves de rôle : tout geste réservé à un métier (ingénieur, médecin, rôle créé) passe par {@link #canDoWork} ou
 * {@link #require} ; les gestes de l'économie par ceux du maire.
 *
 * <p>Un faux joueur (déployeur, automate) n'a jamais de rôle, même au nom d'un joueur qui l'a ou de l'équipe ;
 * l'équipe (niveau 2) garde la main pour dépanner.
 */
public final class RoleGate {

    public static final String ENGINEER_ONLY_KEY = "message.oneforallsurvival.engineer_only";
    public static final String DOCTOR_ONLY_KEY = "message.oneforallsurvival.doctor_only";
    public static final String POLICE_ONLY_KEY = "message.oneforallsurvival.police_only";
    public static final String FARMER_ONLY_KEY = "message.oneforallsurvival.farmer_only";

    private RoleGate() {
    }

    /** Le joueur porte ce rôle au registre ; un rôle supprimé rend citoyen, un rôle inconnu n'est porté par personne. */
    public static boolean hasRole(RoleBook book, UUID player, String roleId) {
        return roleId != null && roleId.equals(book.roleOf(player).id());
    }

    /** Rôle tenu, ou équipe (niveau 2) ; jamais un faux joueur. */
    public static boolean canDoWork(ServerPlayer player, String roleId) {
        if (player instanceof FakePlayer) {
            return false;
        }
        return player.hasPermissions(2) || hasRole(RoleSavedData.get(player.server).book(), player.getUUID(), roleId);
    }

    /** Comme {@link #canDoWork} ; prévient le joueur par ce message en cas de refus. */
    public static boolean require(ServerPlayer player, String roleId, String messageKey) {
        if (canDoWork(player, roleId)) {
            return true;
        }
        player.sendSystemMessage(Component.translatable(messageKey));
        return false;
    }

    public static boolean isEngineer(RoleBook book, UUID player) {
        return hasRole(book, player, RoleBook.ENGINEER_ROLE_ID);
    }

    /** Ingénieur, ou opérateur (niveau 2) qui garde la main pour dépanner. */
    public static boolean canDoEngineerWork(ServerPlayer player) {
        return canDoWork(player, RoleBook.ENGINEER_ROLE_ID);
    }

    /** Comme {@link #canDoEngineerWork} ; prévient le joueur en cas de refus. */
    public static boolean requireEngineer(ServerPlayer player) {
        return require(player, RoleBook.ENGINEER_ROLE_ID, ENGINEER_ONLY_KEY);
    }

    public static boolean isDoctor(RoleBook book, UUID player) {
        return hasRole(book, player, RoleBook.DOCTOR_ROLE_ID);
    }

    /** Médecin, ou opérateur (niveau 2). */
    public static boolean canDoDoctorWork(ServerPlayer player) {
        return canDoWork(player, RoleBook.DOCTOR_ROLE_ID);
    }

    /** Comme {@link #canDoDoctorWork} ; prévient le joueur en cas de refus. */
    public static boolean requireDoctor(ServerPlayer player) {
        return require(player, RoleBook.DOCTOR_ROLE_ID, DOCTOR_ONLY_KEY);
    }

    public static boolean isPolice(RoleBook book, UUID player) {
        return hasRole(book, player, RoleBook.POLICE_ROLE_ID);
    }

    /** Policier, ou opérateur (niveau 2) ; jamais un faux joueur. */
    public static boolean canDoPoliceWork(ServerPlayer player) {
        return canDoWork(player, RoleBook.POLICE_ROLE_ID);
    }

    /** Comme {@link #canDoPoliceWork} ; prévient le joueur en cas de refus. */
    public static boolean requirePolice(ServerPlayer player) {
        return require(player, RoleBook.POLICE_ROLE_ID, POLICE_ONLY_KEY);
    }

    public static boolean isFarmer(RoleBook book, UUID player) {
        return hasRole(book, player, RoleBook.FARMER_ROLE_ID);
    }

    /** Agriculteur, ou opérateur (niveau 2) ; jamais un faux joueur. */
    public static boolean canDoFarmerWork(ServerPlayer player) {
        return canDoWork(player, RoleBook.FARMER_ROLE_ID);
    }

    /** Comme {@link #canDoFarmerWork} ; prévient le joueur en cas de refus. */
    public static boolean requireFarmer(ServerPlayer player) {
        return require(player, RoleBook.FARMER_ROLE_ID, FARMER_ONLY_KEY);
    }

    public static boolean isMayor(RoleBook book, UUID player) {
        return book.isMayor(player);
    }

    public static boolean isMayor(ServerPlayer player) {
        return isMayor(RoleSavedData.get(player.server).book(), player.getUUID());
    }

    /**
     * Maire, ou opérateur (niveau 2) : tant qu'aucun maire n'est nommé, seule l'équipe du serveur fait les
     * gestes du maire (cahier de l'économie, « Le maire »). Aucun geste ne s'en sert encore.
     */
    public static boolean canDoMayorWork(ServerPlayer player) {
        return player.hasPermissions(2) || isMayor(player);
    }
}
