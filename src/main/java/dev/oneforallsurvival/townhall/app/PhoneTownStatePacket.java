package dev.oneforallsurvival.townhall.app;

import dev.oneforallsurvival.townhall.desk.TownDeskStatePacket;
import io.netty.handler.codec.DecoderException;
import java.util.function.Supplier;
import javax.annotation.Nullable;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

/**
 * Serveur vers client (lot Maire M4) : la réponse de l'appli Mairie.
 *
 * @param session la session du téléphone à qui l'on répond
 * @param issue {@code OK}, sinon pourquoi rien n'est montré
 * @param write ce joueur peut agir depuis ce téléphone (maire ou équipe, sur le sien)
 * @param balance le solde du trésor, en cuivres
 * @param desk l'instantané de l'onglet, avec l'issue du geste ; nul si {@code issue} n'est pas {@code OK}
 */
public record PhoneTownStatePacket(int session, Issue issue, boolean write, long balance,
        @Nullable TownDeskStatePacket desk) {

    public enum Issue { OK, NOT_ALLOWED, NO_SESSION, LOCKED, NO_BATTERY, NO_NETWORK, UNKNOWN_APP, TOO_FAST }

    public PhoneTownStatePacket {
        balance = Math.max(0L, balance);
        desk = issue == Issue.OK ? desk : null;
    }

    static PhoneTownStatePacket refused(int session, Issue issue) {
        return new PhoneTownStatePacket(session, issue, false, 0L, null);
    }

    public void encode(FriendlyByteBuf buf) {
        buf.writeVarInt(session);
        buf.writeEnum(issue);
        buf.writeBoolean(write);
        buf.writeVarLong(balance);
        buf.writeBoolean(desk != null);
        if (desk != null) {
            desk.encode(buf);
        }
    }

    public static PhoneTownStatePacket decode(FriendlyByteBuf buf) {
        int session = buf.readVarInt();
        Issue issue = buf.readEnum(Issue.class);
        boolean write = buf.readBoolean();
        long balance = buf.readVarLong();
        boolean has = buf.readBoolean();
        if (has != (issue == Issue.OK)) {
            throw new DecoderException("mairie : " + issue + " et un instantané " + has);
        }
        return new PhoneTownStatePacket(session, issue, write, balance, has ? TownDeskStatePacket.decode(buf) : null);
    }

    /** Ni nom, ni montant. */
    @Override
    public String toString() {
        return "PhoneTownStatePacket[" + issue + (desk == null ? "" : ", onglet " + desk.tab()) + "]";
    }

    public static void handle(PhoneTownStatePacket packet, Supplier<NetworkEvent.Context> context) {
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                () -> () -> dev.oneforallsurvival.phone.client.PhoneClient.acceptTown(packet));
    }
}
