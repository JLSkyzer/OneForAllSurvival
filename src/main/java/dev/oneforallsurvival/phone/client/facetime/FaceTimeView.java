package dev.oneforallsurvival.phone.client.facetime;

import dev.oneforallsurvival.phone.call.PhoneFaceTimePacket;
import java.util.List;
import javax.annotation.Nullable;

/**
 * Ce que le client sait de l'autre bout d'un appel en FaceTime (lot T4, tâche 9), sans Minecraft (testable) : le
 * profil de skin reçu une fois, puis la pose de tête, lissée à la cadence du jeu. Le serveur n'envoie qu'une pose qui
 * <b>change</b> (une pose qui n'arrive pas n'est pas une perte : la tête garde sa dernière cible) ; chaque nouvelle pose
 * part de ce qui est montré à cet instant, jamais d'un saut. Le temps est donné ({@code nowMs}), jamais lu ici.
 *
 * <p>Le premier paquet fixe l'appel suivi ; un paquet d'un autre appel est ignoré ; un appel nouveau repart de zéro ({@link #follow}). Rien
 * n'est écrit au journal : ni nom, ni propriété, ni signature.
 */
public final class FaceTimeView {

    /** Durée d'un déplacement de tête vers sa cible : la période d'envoi du serveur (2 tics = 100 ms). */
    public static final long EASE_MS = 100L;

    /** Ce que le dessin montre à un instant : angles de la tête (degrés, relatifs au corps) et « parle ». */
    public record Sample(float yaw, float pitch, boolean talking) {}

    private int callId;
    private String name = "";
    private List<PhoneFaceTimePacket.Property> textures = List.of();
    private boolean profiled;

    private float fromYaw;
    private float fromPitch;
    private float toYaw;
    private float toPitch;
    private long movedAt;
    private boolean talking;

    /** Suit cet appel : tout ce qui venait d'un autre est oublié. {@code 0} : plus d'appel suivi. */
    public void follow(int newCallId) {
        if (newCallId != callId) {
            clear();
            callId = newCallId;
        }
    }

    /** Oublie tout (fin d'appel, caméra coupée, déconnexion). */
    public void clear() {
        callId = 0;
        name = "";
        textures = List.of();
        profiled = false;
        fromYaw = fromPitch = toYaw = toPitch = 0f;
        movedAt = 0L;
        talking = false;
    }

    public int callId() {
        return callId;
    }

    /** Reçoit un paquet du serveur ; faux s'il n'est pas de l'appel suivi (rien n'est changé). */
    public boolean accept(PhoneFaceTimePacket packet, long nowMs) {
        if (packet.callId() <= 0 || (callId != 0 && packet.callId() != callId)) {
            return false;
        }
        // Le profil peut arriver avant l'état d'appel qui dit la caméra allumée : le premier paquet fixe l'appel.
        callId = packet.callId();
        if (packet.kind() == PhoneFaceTimePacket.Kind.PROFILE) {
            name = packet.name();
            textures = packet.textures();
            profiled = true;
            return true;
        }
        Sample shown = sample(nowMs);
        fromYaw = shown.yaw();
        fromPitch = shown.pitch();
        toYaw = packet.headYaw();
        toPitch = packet.headPitch();
        movedAt = nowMs;
        talking = packet.talking();
        return true;
    }

    /** Un profil est arrivé pour cet appel. */
    public boolean profiled() {
        return profiled;
    }

    /** Le nom de profil de l'autre bout (vide avant le profil). */
    public String name() {
        return name;
    }

    public List<PhoneFaceTimePacket.Property> textures() {
        return textures;
    }

    /** La tête à l'instant {@code nowMs} : un pas linéaire de {@link #EASE_MS} de l'ancienne vers la nouvelle cible. */
    public Sample sample(long nowMs) {
        float t = movedAt == 0L ? 1f : Math.max(0f, Math.min(1f, (nowMs - movedAt) / (float) EASE_MS));
        return new Sample(fromYaw + (toYaw - fromYaw) * t, fromPitch + (toPitch - fromPitch) * t, talking);
    }

    @Nullable
    @Override
    public String toString() {
        return "FaceTimeView[callId=" + callId + ", profiled=" + profiled + "]";
    }
}
