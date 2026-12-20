package dev.oneforallsurvival.phone.message;

import dev.oneforallsurvival.phone.call.ContactRules;
import dev.oneforallsurvival.phone.net.SimNumbers;
import java.util.Objects;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;

/**
 * Ce qu'un message porte en plus du texte (bouton « + » de Messages) : une position, un message vocal ou un contact.
 * Une photo reste dans {@link Message#photo()}. Règle pure (NBT et bornes), sans serveur.
 *
 * @param kind le genre
 * @param ref {@link Kind#VOICE} : l'identifiant du fichier du vocal ; nul sinon
 * @param x {@link Kind#LOCATION} : le bloc x
 * @param z {@link Kind#LOCATION} : le bloc z
 * @param n {@link Kind#VOICE} : la durée en millisecondes
 * @param label {@link Kind#LOCATION} : la dimension (« minecraft:overworld ») ; {@link Kind#CONTACT} : le nom
 * @param value {@link Kind#CONTACT} : le numéro (dix chiffres) ; vide sinon
 */
public record Extra(Kind kind, @Nullable UUID ref, int x, int z, int n, String label, String value) {

    public enum Kind { LOCATION, VOICE, CONTACT }

    /** Borne d'une dimension écrite. */
    public static final int MAX_DIMENSION = 64;
    /** Plus long vocal que le protocole sait décrire (millisecondes) : 10 minutes. */
    public static final int MAX_VOICE_MILLIS = 600_000;

    public Extra {
        Objects.requireNonNull(kind, "kind");
        label = label == null ? "" : label;
        value = value == null ? "" : value;
        switch (kind) {
            case LOCATION -> {
                ref = null;
                n = 0;
                value = "";
                label = label.length() > MAX_DIMENSION ? label.substring(0, MAX_DIMENSION) : label;
            }
            case VOICE -> {
                Objects.requireNonNull(ref, "ref");
                x = 0;
                z = 0;
                n = Math.max(1, Math.min(n, MAX_VOICE_MILLIS));
                label = "";
                value = "";
            }
            case CONTACT -> {
                ref = null;
                x = 0;
                z = 0;
                n = 0;
                label = label.length() > ContactRules.MAX_NAME ? label.substring(0, ContactRules.MAX_NAME) : label;
            }
        }
    }

    public static Extra location(String dimension, int x, int z) {
        return new Extra(Kind.LOCATION, null, x, z, 0, dimension, "");
    }

    public static Extra voice(UUID id, int millis) {
        return new Extra(Kind.VOICE, id, 0, 0, millis, "", "");
    }

    public static Extra contact(String name, String number) {
        return new Extra(Kind.CONTACT, null, 0, 0, 0, name, number);
    }

    /** Ni le nom, ni le numéro, ni l'identifiant, ni les coordonnées dans un journal : le genre seul. */
    @Override
    public String toString() {
        return "Extra[" + kind + "]";
    }

    CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        tag.putString("kind", kind.name());
        switch (kind) {
            case LOCATION -> {
                tag.putInt("x", x);
                tag.putInt("z", z);
                tag.putString("dim", label);
            }
            case VOICE -> {
                tag.putUUID("ref", ref);
                tag.putInt("ms", n);
            }
            case CONTACT -> {
                tag.putString("name", label);
                tag.putString("number", value);
            }
        }
        return tag;
    }

    /** Relit un extra ; nul s'il est illisible (genre inconnu, champ absent, numéro qui n'en est pas un). */
    @Nullable
    static Extra load(CompoundTag tag) {
        Kind kind;
        try {
            kind = Kind.valueOf(tag.getString("kind"));
        } catch (IllegalArgumentException e) {
            return null;
        }
        switch (kind) {
            case LOCATION -> {
                if (!tag.contains("x", Tag.TAG_ANY_NUMERIC) || !tag.contains("z", Tag.TAG_ANY_NUMERIC)
                        || tag.getString("dim").isEmpty()) {
                    return null;
                }
                return location(tag.getString("dim"), tag.getInt("x"), tag.getInt("z"));
            }
            case VOICE -> {
                if (!tag.hasUUID("ref") || !tag.contains("ms", Tag.TAG_ANY_NUMERIC) || tag.getInt("ms") <= 0) {
                    return null;
                }
                return voice(tag.getUUID("ref"), tag.getInt("ms"));
            }
            default -> {
                String number = tag.getString("number");
                if (SimNumbers.parse(number).filter(number::equals).isEmpty()) {
                    return null;
                }
                return contact(tag.getString("name"), number);
            }
        }
    }
}
