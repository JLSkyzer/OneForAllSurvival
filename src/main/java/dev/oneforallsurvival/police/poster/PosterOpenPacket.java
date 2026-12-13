package dev.oneforallsurvival.police.poster;

import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

/** L'écran d'une affiche, serveur vers client : sans numéro, le formulaire d'une affaire neuve. */
public record PosterOpenPacket(BlockPos pos, String number, String name, String reason, String description,
        String reward, String officer, boolean closed) {

    public void encode(FriendlyByteBuf buf) {
        buf.writeBlockPos(pos);
        buf.writeUtf(number, 16);
        buf.writeUtf(name, PosterRules.NAME);
        buf.writeUtf(reason, PosterRules.REASON);
        buf.writeUtf(description, PosterRules.DESCRIPTION);
        buf.writeUtf(reward, PosterRules.REWARD);
        buf.writeUtf(officer, 64);
        buf.writeBoolean(closed);
    }

    public static PosterOpenPacket decode(FriendlyByteBuf buf) {
        return new PosterOpenPacket(buf.readBlockPos(), buf.readUtf(16), buf.readUtf(PosterRules.NAME),
                buf.readUtf(PosterRules.REASON), buf.readUtf(PosterRules.DESCRIPTION),
                buf.readUtf(PosterRules.REWARD), buf.readUtf(64), buf.readBoolean());
    }

    public static void handle(PosterOpenPacket packet, Supplier<NetworkEvent.Context> context) {
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                () -> () -> dev.oneforallsurvival.police.client.PosterScreen.open(packet));
    }
}
