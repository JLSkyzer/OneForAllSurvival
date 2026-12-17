package dev.oneforallsurvival.casino.fairness;

import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.nbt.CompoundTag;

/**
 * Le réglage secret d'un jeu (cahier du casino, feature 122) : normal, en faveur du casino, ou en faveur d'un joueur désigné,
 * à une force sur trois. Un réglage « normal » n'a ni joueur ni force utile.
 */
public record RigSetting(Mode mode, Strength strength, @Nullable UUID target, String targetName) {

    public enum Mode { NONE, HOUSE, PLAYER }

    public enum Strength { LIGHT, MEDIUM, STRONG }

    public static final RigSetting NORMAL = new RigSetting(Mode.NONE, Strength.LIGHT, null, "");

    public RigSetting {
        mode = mode == null || (mode == Mode.PLAYER && target == null) ? Mode.NONE : mode;
        strength = strength == null || mode == Mode.NONE ? Strength.LIGHT : strength;
        target = mode == Mode.PLAYER ? target : null;
        targetName = mode == Mode.PLAYER && targetName != null ? targetName : "";
    }

    public boolean rigged() {
        return mode != Mode.NONE;
    }

    /** Le réglage favorise ce joueur. */
    public boolean favours(@Nullable UUID player) {
        return mode == Mode.PLAYER && player != null && player.equals(target);
    }

    public CompoundTag toTag() {
        CompoundTag tag = new CompoundTag();
        tag.putString("mode", mode.name());
        tag.putString("force", strength.name());
        if (target != null) {
            tag.putUUID("target", target);
        }
        tag.putString("targetName", targetName);
        return tag;
    }

    public static RigSetting fromTag(CompoundTag tag) {
        return new RigSetting(parse(Mode.class, tag.getString("mode"), Mode.NONE),
                parse(Strength.class, tag.getString("force"), Strength.LIGHT),
                tag.hasUUID("target") ? tag.getUUID("target") : null, tag.getString("targetName"));
    }

    static <E extends Enum<E>> E parse(Class<E> type, String name, E fallback) {
        for (E value : type.getEnumConstants()) {
            if (value.name().equals(name)) {
                return value;
            }
        }
        return fallback;
    }
}
