package dev.oneforallsurvival.medical;

import dev.oneforallsurvival.phone.social.PacketBounds;
import io.netty.handler.codec.DecoderException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.network.NetworkEvent;

/**
 * Serveur vers client (lot M4, tâche 8) : les familles des pilules utiles, pour que l'infobulle d'une pilule la nomme.
 * Envoyé à l'entrée en jeu et à chaque {@code /reload}. Rien n'est cru du client : c'est le serveur qui juge une prise.
 * {@code keepOriginal} : le serveur laisse les effets d'origine d'Hospitals ; sinon l'infobulle ne les annonce plus.
 */
public record PillFamiliesPacket(Map<ResourceLocation, PillRules.Family> families, boolean keepOriginal) {

    public static final int MAX = 256;

    public PillFamiliesPacket {
        List<Map.Entry<ResourceLocation, PillRules.Family>> kept =
                PacketBounds.first(new ArrayList<>(families.entrySet()), MAX);
        Map<ResourceLocation, PillRules.Family> copy = new LinkedHashMap<>();
        kept.forEach(e -> copy.put(e.getKey(), e.getValue()));
        families = java.util.Collections.unmodifiableMap(copy);
    }

    public void encode(FriendlyByteBuf buf) {
        buf.writeVarInt(families.size());
        families.forEach((item, family) -> {
            buf.writeResourceLocation(item);
            buf.writeByte(family.ordinal());
        });
        buf.writeBoolean(keepOriginal);
    }

    public static PillFamiliesPacket decode(FriendlyByteBuf buf) {
        int n = buf.readVarInt();
        if (n < 0 || n > MAX) {
            throw new DecoderException("trop de pilules : " + n);
        }
        Map<ResourceLocation, PillRules.Family> out = new LinkedHashMap<>();
        for (int i = 0; i < n; i++) {
            ResourceLocation item = buf.readResourceLocation();
            out.put(item, PacketBounds.pick(PillRules.Family.values(), buf.readUnsignedByte(), "famille"));
        }
        return new PillFamiliesPacket(out, buf.readBoolean());
    }

    public static void handle(PillFamiliesPacket packet, Supplier<NetworkEvent.Context> context) {
        context.get().setPacketHandled(true);
        packet.apply();
    }

    /** Ce que le client garde de la liste reçue. */
    public void apply() {
        // Les écrans (machine à gélules) demandent la famille à PillFamilies : le client n'a pas les données.
        PillFamilies.receive(families);
        CareClientState.pills(this);
    }
}
