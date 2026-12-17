package dev.oneforallsurvival.casino.roulette;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

/**
 * Serveur vers client : les jetons posés sur une table de roulette et le temps avant le lancer, pour tout joueur à
 * {@link RouletteTables#NEAR_RANGE} blocs ou moins. Aucune identité : chaque joueur n'est qu'une couleur.
 * {@code remaining} vaut 0 hors du compte à rebours ; {@code myColor} est la couleur de celui qui reçoit, -1 s'il ne mise pas.
 */
public record RouletteBoardPacket(BlockPos pos, int remaining, int myColor, List<Chip> chips) {

    /** Les jetons d'un joueur sur une mise. */
    public record Chip(int color, int kind, int p0, int p1, long units) {}

    private static final int MAX_CHIPS = 4096;

    public void encode(FriendlyByteBuf buf) {
        buf.writeBlockPos(pos);
        buf.writeVarInt(remaining);
        buf.writeVarInt(myColor + 1);
        buf.writeVarInt(Math.min(chips.size(), MAX_CHIPS));
        for (int i = 0; i < chips.size() && i < MAX_CHIPS; i++) {
            Chip chip = chips.get(i);
            buf.writeVarInt(chip.color);
            buf.writeByte(chip.kind);
            buf.writeByte(chip.p0);
            buf.writeByte(chip.p1);
            buf.writeVarLong(chip.units);
        }
    }

    public static RouletteBoardPacket decode(FriendlyByteBuf buf) {
        BlockPos pos = buf.readBlockPos();
        int remaining = buf.readVarInt();
        int mine = buf.readVarInt() - 1;
        int size = Math.min(buf.readVarInt(), MAX_CHIPS);
        List<Chip> chips = new ArrayList<>();
        for (int i = 0; i < size; i++) {
            chips.add(new Chip(buf.readVarInt(), buf.readByte(), buf.readByte(), buf.readByte(), buf.readVarLong()));
        }
        return new RouletteBoardPacket(pos, remaining, mine, chips);
    }

    public static void handle(RouletteBoardPacket packet, Supplier<NetworkEvent.Context> context) {
        context.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                () -> () -> dev.oneforallsurvival.casino.client.RouletteBoards.accept(packet)));
        context.get().setPacketHandled(true);
    }
}
