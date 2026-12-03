package dev.oneforallsurvival.mixin;

import java.util.List;
import net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * Les entrées d'un paquet de la liste des joueurs : la cagoule en donne une copie dont les noms des joueurs masqués sont
 * remplacés ({@code identity.MaskedNames}). Le paquet n'a pas de constructeur qui prenne des entrées toutes faites.
 */
@Mixin(ClientboundPlayerInfoUpdatePacket.class)
public interface PlayerInfoUpdatePacketAccessor {

    @Mutable
    @Accessor("entries")
    void oneforall$setEntries(List<ClientboundPlayerInfoUpdatePacket.Entry> entries);
}
