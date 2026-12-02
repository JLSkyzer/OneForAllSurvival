package dev.oneforallsurvival.phone.call;

import io.netty.handler.codec.DecoderException;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import javax.annotation.Nullable;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;

/**
 * Serveur vers client (lot T4, tâche 8, id 38) : ce que le jeu de l'un doit savoir pour dessiner le personnage de
 * l'autre pendant un appel en FaceTime. Jamais une image, jamais une position : le profil de skin une fois
 * ({@link Kind#PROFILE}), puis la pose de tête, relative au corps, et l'état « parle » ({@link Kind#POSE}).
 *
 * <p>Envoyé seulement à l'autre bout d'un appel décroché dont la caméra du joueur montré est allumée
 * ({@link FaceTimePoses}). Borné à la construction (jamais un envoi que la lecture refuse) : au plus
 * {@value #MAX_PROPERTIES} propriétés de skin, chacune de taille bornée (une propriété trop grosse est écartée, jamais
 * coupée, sa signature n'aurait plus de sens) ; angles finis et limités. {@link #toString()} ne montre ni nom ni
 * propriété ni signature : seulement le genre et le numéro d'appel.
 *
 * @param callId le numéro de l'appel
 * @param kind {@link Kind#PROFILE} : {@code name} et {@code textures} ; {@link Kind#POSE} : les angles et « parle »
 * @param name le nom de profil du joueur montré ({@link Kind#PROFILE} seulement) ; vide sinon
 * @param textures les propriétés de skin ({@link Kind#PROFILE} seulement, au plus {@value #MAX_PROPERTIES}) ; vide sinon
 * @param headYaw lacet de la tête relatif au corps, degrés, entre -{@value #MAX_YAW} et {@value #MAX_YAW}
 * @param headPitch tangage de la tête, degrés, entre -{@value #MAX_PITCH} et {@value #MAX_PITCH}
 * @param talking sa voix passe en ce moment
 */
public record PhoneFaceTimePacket(int callId, Kind kind, String name, List<Property> textures, float headYaw,
        float headPitch, boolean talking) {

    public static final int MAX_PROPERTIES = 2;
    public static final int MAX_NAME = 32;
    public static final int MAX_VALUE = 2048;
    public static final int MAX_SIGNATURE = 1024;
    public static final int MAX_YAW = 90;
    public static final int MAX_PITCH = 90;

    public enum Kind { PROFILE, POSE }

    /** Une propriété de profil (le nom est « textures » pour une skin). Aucun texte dans {@link #toString()}. */
    public record Property(String name, String value, @Nullable String signature) {

        public Property {
            name = PhoneCallActionPacket.bound(name, MAX_NAME);
            value = value == null ? "" : value;
        }

        /** Entre-t-elle dans les bornes du réseau ? Sinon elle est écartée, pas coupée. */
        boolean fits() {
            return value.length() <= MAX_VALUE && (signature == null || signature.length() <= MAX_SIGNATURE);
        }

        @Override
        public String toString() {
            return "Property[***]";
        }
    }

    public PhoneFaceTimePacket {
        if (kind == null) {
            throw new IllegalArgumentException("kind");
        }
        if (kind == Kind.PROFILE) {
            name = PhoneCallActionPacket.bound(name, MAX_NAME);
            List<Property> kept = new ArrayList<>();
            if (textures != null) {
                for (Property property : textures) {
                    if (kept.size() == MAX_PROPERTIES) {
                        break;
                    }
                    if (property != null && property.fits()) {
                        kept.add(property);
                    }
                }
            }
            textures = List.copyOf(kept);
            headYaw = 0f;
            headPitch = 0f;
            talking = false;
        } else {
            name = "";
            textures = List.of();
            headYaw = clamp(headYaw, MAX_YAW);
            headPitch = clamp(headPitch, MAX_PITCH);
        }
    }

    /** Le profil du joueur montré, envoyé une fois à l'autre bout. */
    public static PhoneFaceTimePacket profile(int callId, String name, List<Property> textures) {
        return new PhoneFaceTimePacket(callId, Kind.PROFILE, name, textures, 0f, 0f, false);
    }

    /** La pose du joueur montré. */
    public static PhoneFaceTimePacket pose(int callId, float headYaw, float headPitch, boolean talking) {
        return new PhoneFaceTimePacket(callId, Kind.POSE, "", List.of(), headYaw, headPitch, talking);
    }

    /** Un angle fini dans {@code [-max, max]} ; ce qui n'est pas un nombre vaut 0. */
    static float clamp(float degrees, int max) {
        if (Float.isNaN(degrees) || Float.isInfinite(degrees)) {
            return 0f;
        }
        return Math.max(-max, Math.min(max, degrees));
    }

    /** Ni nom, ni propriété, ni signature : le genre et le numéro d'appel suffisent à un journal. */
    @Override
    public String toString() {
        return "PhoneFaceTimePacket[callId=" + callId + ", kind=" + kind + "]";
    }

    // ---------------------------------------------------------------------------------------------
    // Réseau
    // ---------------------------------------------------------------------------------------------

    public void encode(FriendlyByteBuf buf) {
        buf.writeVarInt(callId);
        buf.writeByte(kind.ordinal());
        if (kind == Kind.PROFILE) {
            buf.writeUtf(name, MAX_NAME);
            buf.writeVarInt(textures.size());
            for (Property p : textures) {
                buf.writeUtf(p.name(), MAX_NAME);
                buf.writeUtf(p.value(), MAX_VALUE);
                buf.writeBoolean(p.signature() != null);
                if (p.signature() != null) {
                    buf.writeUtf(p.signature(), MAX_SIGNATURE);
                }
            }
        } else {
            buf.writeFloat(headYaw);
            buf.writeFloat(headPitch);
            buf.writeBoolean(talking);
        }
    }

    public static PhoneFaceTimePacket decode(FriendlyByteBuf buf) {
        int callId = buf.readVarInt();
        int ordinal = buf.readUnsignedByte();
        if (ordinal >= Kind.values().length) {
            throw new DecoderException("genre de FaceTime inconnu : " + ordinal);
        }
        Kind kind = Kind.values()[ordinal];
        if (kind == Kind.PROFILE) {
            String name = buf.readUtf(MAX_NAME);
            int count = buf.readVarInt();
            if (count < 0 || count > MAX_PROPERTIES) {
                throw new DecoderException("propriétés de skin : " + count + " (au plus " + MAX_PROPERTIES + ")");
            }
            List<Property> textures = new ArrayList<>(count);
            for (int i = 0; i < count; i++) {
                String propertyName = buf.readUtf(MAX_NAME);
                String value = buf.readUtf(MAX_VALUE);
                String signature = buf.readBoolean() ? buf.readUtf(MAX_SIGNATURE) : null;
                textures.add(new Property(propertyName, value, signature));
            }
            return profile(callId, name, textures);
        }
        return pose(callId, buf.readFloat(), buf.readFloat(), buf.readBoolean());
    }

    /**
     * Côté client, sur son fil principal : le profil et la pose rejoignent la vue FaceTime (lot T4, tâche 9). Aucune
     * écriture de skin de notre part, aucun journal.
     */
    public static void handle(PhoneFaceTimePacket packet, Supplier<NetworkEvent.Context> context) {
        net.minecraftforge.fml.DistExecutor.unsafeRunWhenOn(net.minecraftforge.api.distmarker.Dist.CLIENT,
                () -> () -> dev.oneforallsurvival.phone.client.facetime.FaceTimeClient.accept(packet));
    }
}
