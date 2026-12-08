package dev.oneforallsurvival.medical;

import ichttt.mods.firstaid.api.enums.EnumPlayerPart;
import java.util.Objects;

/**
 * Une partie du corps telle que First Aid la tient : vie actuelle et vie maximale, en points de partie.
 *
 * @param part    la partie
 * @param current sa vie actuelle
 * @param max     sa vie maximale
 */
public record PartState(EnumPlayerPart part, float current, int max) {

    public PartState {
        Objects.requireNonNull(part, "part");
    }
}
