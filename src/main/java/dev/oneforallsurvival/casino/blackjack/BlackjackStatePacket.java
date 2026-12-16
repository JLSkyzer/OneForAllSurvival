package dev.oneforallsurvival.casino.blackjack;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

/**
 * Serveur vers client : l'état d'une table de blackjack, pour tout joueur à 32 blocs ou moins (les cartes posées sur la table se
 * dessinent dans le monde) et pour celui qui a son écran ouvert (ses gestes permis, ses bornes, son dernier gain).
 *
 * <p>Le client ne reçoit que ce qui est retourné : la carte cachée de la banque vaut -1 jusqu'à son retournement, le sabot ne part
 * jamais. Chaque carte porte son âge en tics (le temps écoulé depuis qu'elle est posée, négatif si elle est encore en route) :
 * le client en tire l'animation, donc un joueur qui arrive en cours de manche reprend au bon moment. {@code code} = résultat du
 * dernier geste du joueur (0 : aucun, sinon {@code Outcome.ordinal() + 1}).
 */
public record BlackjackStatePacket(BlockPos pos, String casino, int phase, int remaining, List<CardView> dealer,
        int holeAge, List<SeatView> seats, int turnSeat, int turnHand, int mySeat, int mask, long min, long max, long floor,
        long ceiling, boolean manage, long lastStaked, long lastPaid, int players, long tableTotal, int code) {

    /** Une carte vue : {@code card} vaut -1 si elle est face cachée ; {@code age} en tics. */
    public record CardView(int card, int age) {}

    public static final int DONE = 1;
    public static final int DOUBLED = 2;
    public static final int SPLIT_HAND = 4;

    /** Une main : ses cartes, sa mise, ses drapeaux ({@code DONE}, {@code DOUBLED}, {@code SPLIT_HAND}) et son résultat (-1 : pas encore jugée). */
    public record HandView(List<CardView> cards, long stake, int flags, int outcome) {}

    /** Une place occupée : son numéro de 0 à 4 et ses mains. */
    public record SeatView(int index, long staked, List<HandView> hands) {}

    public void encode(FriendlyByteBuf buf) {
        buf.writeBlockPos(pos);
        buf.writeUtf(casino, 64);
        buf.writeByte(phase);
        buf.writeVarInt(remaining);
        writeCards(buf, dealer);
        buf.writeInt(holeAge);
        buf.writeByte(seats.size());
        for (SeatView seat : seats) {
            buf.writeByte(seat.index);
            buf.writeVarLong(seat.staked);
            buf.writeByte(seat.hands.size());
            for (HandView hand : seat.hands) {
                writeCards(buf, hand.cards);
                buf.writeVarLong(hand.stake);
                buf.writeByte(hand.flags);
                buf.writeByte(hand.outcome);
            }
        }
        buf.writeByte(turnSeat);
        buf.writeByte(turnHand);
        buf.writeByte(mySeat);
        buf.writeByte(mask);
        buf.writeVarLong(min);
        buf.writeVarLong(max);
        buf.writeVarLong(floor);
        buf.writeVarLong(ceiling);
        buf.writeBoolean(manage);
        buf.writeLong(lastStaked);
        buf.writeLong(lastPaid);
        buf.writeVarInt(players);
        buf.writeVarLong(tableTotal);
        buf.writeByte(code);
    }

    private static void writeCards(FriendlyByteBuf buf, List<CardView> cards) {
        buf.writeByte(cards.size());
        for (CardView card : cards) {
            buf.writeByte(card.card);
            buf.writeInt(card.age);
        }
    }

    private static List<CardView> readCards(FriendlyByteBuf buf) {
        int size = Math.min(buf.readByte(), 32);
        List<CardView> cards = new ArrayList<>();
        for (int i = 0; i < size; i++) {
            cards.add(new CardView(buf.readByte(), buf.readInt()));
        }
        return cards;
    }

    public static BlackjackStatePacket decode(FriendlyByteBuf buf) {
        BlockPos pos = buf.readBlockPos();
        String casino = buf.readUtf(64);
        int phase = buf.readByte();
        int remaining = buf.readVarInt();
        List<CardView> dealer = readCards(buf);
        int holeAge = buf.readInt();
        int seatCount = Math.min(buf.readByte(), BlackjackTable.SEATS);
        List<SeatView> seats = new ArrayList<>();
        for (int i = 0; i < seatCount; i++) {
            int index = buf.readByte();
            long staked = buf.readVarLong();
            int handCount = Math.min(buf.readByte(), 4);
            List<HandView> hands = new ArrayList<>();
            for (int h = 0; h < handCount; h++) {
                List<CardView> cards = readCards(buf);
                hands.add(new HandView(cards, buf.readVarLong(), buf.readByte(), buf.readByte()));
            }
            seats.add(new SeatView(index, staked, hands));
        }
        return new BlackjackStatePacket(pos, casino, phase, remaining, dealer, holeAge, seats, buf.readByte(),
                buf.readByte(), buf.readByte(), buf.readByte(), buf.readVarLong(), buf.readVarLong(), buf.readVarLong(),
                buf.readVarLong(), buf.readBoolean(), buf.readLong(), buf.readLong(), buf.readVarInt(), buf.readVarLong(),
                buf.readByte());
    }

    public static void handle(BlackjackStatePacket packet, Supplier<NetworkEvent.Context> context) {
        context.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                () -> () -> dev.oneforallsurvival.casino.client.BlackjackClient.accept(packet)));
        context.get().setPacketHandled(true);
    }
}
