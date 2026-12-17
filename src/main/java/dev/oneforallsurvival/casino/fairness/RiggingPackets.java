package dev.oneforallsurvival.casino.fairness;

import dev.oneforallsurvival.bench.BenchNetwork;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.PacketDistributor;

/**
 * Les paquets de la triche et du contrôle d'équité (protocole 42). Le serveur ne croit rien du client : joueur près du jeu,
 * gérant de ce casino pour le réglage, policier pour le procès-verbal. Un joueur qui n'est pas gérant n'a <b>aucune</b>
 * réponse : le réglage secret ne part jamais chez lui.
 */
public final class RiggingPackets {

    /** Au-delà, le joueur n'est plus devant le jeu. */
    private static final double REACH_SQR = 8.0D * 8.0D;
    private static final int MAX_NAME = 16;

    private RiggingPackets() {}

    private static Optional<FairnessService.GameRef> near(ServerPlayer player, BlockPos pos) {
        if (player.distanceToSqr(pos.getX() + 0.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D) > REACH_SQR
                || !player.serverLevel().isLoaded(pos)) {
            return Optional.empty();
        }
        return FairnessService.resolve(player.serverLevel(), pos);
    }

    /** Ce que le gérant lit de son jeu ; vide pour tout autre joueur. */
    public static Optional<State> stateFor(ServerPlayer player, BlockPos pos, int code) {
        return near(player, pos).filter(ref -> FairnessService.mayRig(player, ref)).map(ref -> {
            RigSetting setting = FairnessService.setting(player.server, ref.pos());
            return new State(pos, ref.game().id(), setting.mode().ordinal(), setting.strength().ordinal(),
                    setting.targetName(), code);
        });
    }

    private static void reply(ServerPlayer player, BlockPos pos, int code) {
        stateFor(player, pos, code).ifPresent(state ->
                BenchNetwork.CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), state));
    }

    /** Client vers serveur : l'écran d'un jeu vient de s'ouvrir. */
    public record Query(BlockPos pos) {
        public void encode(FriendlyByteBuf buf) {
            buf.writeBlockPos(pos);
        }

        public static Query decode(FriendlyByteBuf buf) {
            return new Query(buf.readBlockPos());
        }

        public static void handle(Query packet, Supplier<NetworkEvent.Context> context) {
            ServerPlayer player = context.get().getSender();
            if (player != null) {
                reply(player, packet.pos, 0);
            }
            context.get().setPacketHandled(true);
        }
    }

    /** Client vers serveur : un gérant change le réglage. */
    public record Set(BlockPos pos, int mode, int strength, String target) {
        public void encode(FriendlyByteBuf buf) {
            buf.writeBlockPos(pos);
            buf.writeByte(mode);
            buf.writeByte(strength);
            buf.writeUtf(target, MAX_NAME);
        }

        public static Set decode(FriendlyByteBuf buf) {
            return new Set(buf.readBlockPos(), buf.readByte(), buf.readByte(), buf.readUtf(MAX_NAME));
        }

        public static void handle(Set packet, Supplier<NetworkEvent.Context> context) {
            ServerPlayer player = context.get().getSender();
            if (player != null) {
                apply(player, packet);
            }
            context.get().setPacketHandled(true);
        }

        private static final long COOLDOWN_MILLIS = 2_000L;
        private static final Map<UUID, Long> LAST_CHANGE = new HashMap<>();

        /** Le geste sans le réseau ; vide si le paquet n'a rien à faire (pas gérant, loin, valeurs fausses). */
        public static Optional<FairnessService.Result> apply(ServerPlayer player, Set packet) {
            if (packet.mode < 0 || packet.mode >= RigSetting.Mode.values().length || packet.strength < 0
                    || packet.strength >= RigSetting.Strength.values().length) {
                return Optional.empty();
            }
            Optional<FairnessService.GameRef> ref = near(player, packet.pos);
            if (ref.isEmpty() || !FairnessService.mayRig(player, ref.get())) {
                return Optional.empty();
            }
            // Un changement toutes les deux secondes au plus : ni rafale dans la trace, ni recherche de nom en boucle.
            long now = System.currentTimeMillis();
            Long last = LAST_CHANGE.put(player.getUUID(), now);
            FairnessService.Result result = last != null && now - last < COOLDOWN_MILLIS ? FairnessService.Result.WAIT
                    : FairnessService.rig(player, ref.get(), RigSetting.Mode.values()[packet.mode],
                            RigSetting.Strength.values()[packet.strength], packet.target);
            reply(player, packet.pos, result.ordinal() + 1);
            return Optional.of(result);
        }
    }

    /** Serveur vers client : le réglage, pour un gérant seulement. {@code code} : 0, ou 1 + le {@code Result} du geste. */
    public record State(BlockPos pos, String game, int mode, int strength, String target, int code) {
        public void encode(FriendlyByteBuf buf) {
            buf.writeBlockPos(pos);
            buf.writeUtf(game);
            buf.writeByte(mode);
            buf.writeByte(strength);
            buf.writeUtf(target, MAX_NAME);
            buf.writeByte(code);
        }

        public static State decode(FriendlyByteBuf buf) {
            return new State(buf.readBlockPos(), buf.readUtf(), buf.readByte(), buf.readByte(), buf.readUtf(MAX_NAME),
                    buf.readByte());
        }

        public static void handle(State packet, Supplier<NetworkEvent.Context> context) {
            context.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                    () -> () -> dev.oneforallsurvival.casino.client.FairClient.state(packet)));
            context.get().setPacketHandled(true);
        }
    }

    /** Serveur vers client : un rapport à afficher ; {@code canSeal} : le policier peut en dresser le procès-verbal. */
    public record Report(CompoundTag report, boolean canSeal) {
        public void encode(FriendlyByteBuf buf) {
            buf.writeNbt(report);
            buf.writeBoolean(canSeal);
        }

        public static Report decode(FriendlyByteBuf buf) {
            CompoundTag tag = buf.readNbt();
            return new Report(tag == null ? new CompoundTag() : tag, buf.readBoolean());
        }

        public static void handle(Report packet, Supplier<NetworkEvent.Context> context) {
            context.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                    () -> () -> dev.oneforallsurvival.casino.client.FairClient.report(packet)));
            context.get().setPacketHandled(true);
        }
    }

    /** Client vers serveur : dresser le procès-verbal du dernier contrôle. */
    public record Seal() {
        public void encode(FriendlyByteBuf buf) {}

        public static Seal decode(FriendlyByteBuf buf) {
            return new Seal();
        }

        public static void handle(Seal packet, Supplier<NetworkEvent.Context> context) {
            ServerPlayer player = context.get().getSender();
            if (player != null) {
                FairnessControl.seal(player);
            }
            context.get().setPacketHandled(true);
        }
    }
}
