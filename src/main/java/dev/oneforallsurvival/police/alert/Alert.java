package dev.oneforallsurvival.police.alert;

import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.GlobalPos;

/**
 * Une alerte ouverte (lot P5) : pour les joueurs d'un rôle, un type, une étiquette, un lieu, et l'appelant s'il y en a un
 * (sifflet, appel d'urgence). Elle est gardée en mémoire du serveur par {@link RoleAlerts}.
 */
public final class Alert {

    private final int id;
    private final String role;
    private final AlertKind kind;
    private final String label;
    private final GlobalPos at;
    @Nullable
    private final UUID source;
    private final long created;

    Alert(int id, String role, AlertKind kind, String label, GlobalPos at, @Nullable UUID source, long created) {
        this.id = id;
        this.role = role;
        this.kind = kind;
        this.label = label;
        this.at = at;
        this.source = source;
        this.created = created;
    }

    public int id() {
        return id;
    }

    /** L'identifiant du rôle qui reçoit l'alerte. */
    public String role() {
        return role;
    }

    public AlertKind kind() {
        return kind;
    }

    /** L'étiquette de repli : le nom du transmetteur, ou le nom de l'appelant tel qu'un voisin le lit. */
    public String label() {
        return label;
    }

    public GlobalPos at() {
        return at;
    }

    /** L'appelant, s'il y en a un : il ne reçoit jamais sa propre alerte. */
    @Nullable
    public UUID source() {
        return source;
    }

    /** Le tick du monde où l'alerte est née. */
    public long created() {
        return created;
    }

    @Override
    public String toString() {
        return "Alert[#" + id + " " + role + " " + kind + "]";
    }
}
