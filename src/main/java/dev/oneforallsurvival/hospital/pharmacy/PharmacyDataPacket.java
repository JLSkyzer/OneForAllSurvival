package dev.oneforallsurvival.hospital.pharmacy;

import dev.oneforallsurvival.bench.BenchNetwork;
import io.netty.handler.codec.DecoderException;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkEvent;

/** Serveur vers client : les compositions et les pilules de la pharmacie, pour les écrans. */
public record PharmacyDataPacket(PharmacyData.Table table) {

    private static final int MAX_FAMILIES = 16;
    private static final int MAX_INGREDIENTS = 8;
    private static final int MAX_PILLS = 512;

    public static void register() {
        BenchNetwork.CHANNEL
                .messageBuilder(PharmacyDataPacket.class, BenchNetwork.ID_PHARMACY_DATA, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(PharmacyDataPacket::encode).decoder(PharmacyDataPacket::decode)
                .consumerMainThread(PharmacyDataPacket::handle).add();
    }

    public void encode(FriendlyByteBuf buf) {
        List<PharmacyData.Family> families = table.families().subList(0, Math.min(MAX_FAMILIES, table.families().size()));
        buf.writeVarInt(families.size());
        for (PharmacyData.Family family : families) {
            buf.writeUtf(family.id());
            List<PharmacyData.Ingredient> ingredients =
                    family.ingredients().subList(0, Math.min(MAX_INGREDIENTS, family.ingredients().size()));
            buf.writeVarInt(ingredients.size());
            for (PharmacyData.Ingredient ingredient : ingredients) {
                buf.writeBoolean(ingredient.tag() != null);
                buf.writeResourceLocation(ingredient.tag() != null ? ingredient.tag() : ingredient.item());
                buf.writeVarInt(ingredient.count());
            }
        }
        List<ResourceLocation> pills = table.pills().subList(0, Math.min(MAX_PILLS, table.pills().size()));
        buf.writeVarInt(pills.size());
        pills.forEach(buf::writeResourceLocation);
        PharmacyData.Amounts amounts = table.amounts();
        for (int value : new int[] {amounts.flaskPills(), amounts.substancePerPreparation(), amounts.pillsPerSubstance(),
                amounts.weighSeconds(), amounts.isolateSeconds(), amounts.capsuleSeconds(), amounts.fillSeconds()}) {
            buf.writeVarInt(value);
        }
    }

    private static int bounded(FriendlyByteBuf buf, int max, String what) {
        int n = buf.readVarInt();
        if (n < 0 || n > max) {
            throw new DecoderException("trop de " + what + " : " + n);
        }
        return n;
    }

    public static PharmacyDataPacket decode(FriendlyByteBuf buf) {
        List<PharmacyData.Family> families = new ArrayList<>();
        for (int i = bounded(buf, MAX_FAMILIES, "familles"); i > 0; i--) {
            String id = buf.readUtf(64);
            List<PharmacyData.Ingredient> ingredients = new ArrayList<>();
            for (int j = bounded(buf, MAX_INGREDIENTS, "ingrédients"); j > 0; j--) {
                boolean tag = buf.readBoolean();
                ResourceLocation name = buf.readResourceLocation();
                ingredients.add(new PharmacyData.Ingredient(tag ? null : name, tag ? name : null, buf.readVarInt()));
            }
            families.add(new PharmacyData.Family(id, List.copyOf(ingredients)));
        }
        List<ResourceLocation> pills = new ArrayList<>();
        for (int i = bounded(buf, MAX_PILLS, "pilules"); i > 0; i--) {
            pills.add(buf.readResourceLocation());
        }
        PharmacyData.Amounts amounts = new PharmacyData.Amounts(buf.readVarInt(), buf.readVarInt(), buf.readVarInt(),
                buf.readVarInt(), buf.readVarInt(), buf.readVarInt(), buf.readVarInt());
        return new PharmacyDataPacket(new PharmacyData.Table(List.copyOf(families), List.copyOf(pills), amounts));
    }

    public static void handle(PharmacyDataPacket packet, Supplier<NetworkEvent.Context> context) {
        context.get().setPacketHandled(true);
        PharmacyData.set(packet.table());
    }
}
