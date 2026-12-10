package dev.oneforallsurvival.economy.town;

import dev.oneforallsurvival.economy.EconomyConfig;
import dev.oneforallsurvival.economy.town.TownFinances.Snapshot;
import dev.oneforallsurvival.townhall.AnnouncementRules;
import java.util.function.Supplier;
import javax.annotation.Nullable;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

/**
 * Serveur vers client : les comptes publics de la ville et la dernière annonce de la mairie (tableau de la mairie),
 * publics par nature. L'annonce est bornée à la construction, par le serveur, aux réglages
 * {@code announcementTitleMax} et {@code announcementTextMax} ({@link #of}) ; la lecture ne coupe rien.
 */
public record TownFinancesPacket(long balance, long owedTotal, int owedCount, @Nullable String announcementTitle,
        String announcementText, long announcementSeq) {

    /** Le plus grand titre que les réglages permettent : la limite de lecture. */
    private static final int TITLE_LIMIT = 64;
    /** Le plus grand texte que les réglages permettent : la limite de lecture. */
    private static final int TEXT_LIMIT = 500;

    public static TownFinancesPacket of(Snapshot snapshot) {
        return of(snapshot, EconomyConfig.announcementTitleMax(), EconomyConfig.announcementTextMax());
    }

    /** Le paquet de ces comptes, l'annonce tenue dans {@code titleMax} et {@code textMax} (« … » si coupée). */
    static TownFinancesPacket of(Snapshot snapshot, int titleMax, int textMax) {
        String title = snapshot.announcementTitle();
        return new TownFinancesPacket(snapshot.balance(), snapshot.owedTotal(), snapshot.owedCount(),
                title == null ? null : AnnouncementRules.shorten(title, Math.min(titleMax, TITLE_LIMIT)),
                title == null ? "" : AnnouncementRules.shorten(snapshot.announcementText(), Math.min(textMax, TEXT_LIMIT)),
                title == null ? 0L : snapshot.announcementSeq());
    }

    public Snapshot snapshot() {
        return new Snapshot(balance, owedTotal, owedCount, announcementTitle, announcementText, announcementSeq);
    }

    public void encode(FriendlyByteBuf buf) {
        buf.writeLong(balance);
        buf.writeLong(owedTotal);
        buf.writeVarInt(owedCount);
        buf.writeBoolean(announcementTitle != null);
        if (announcementTitle != null) {
            buf.writeUtf(announcementTitle, TITLE_LIMIT);
            buf.writeUtf(announcementText, TEXT_LIMIT);
            buf.writeVarLong(announcementSeq);
        }
    }

    public static TownFinancesPacket decode(FriendlyByteBuf buf) {
        long balance = buf.readLong();
        long owedTotal = buf.readLong();
        int owedCount = buf.readVarInt();
        if (!buf.readBoolean()) {
            return new TownFinancesPacket(balance, owedTotal, owedCount, null, "", 0L);
        }
        String title = buf.readUtf(TITLE_LIMIT);
        String text = buf.readUtf(TEXT_LIMIT);
        return new TownFinancesPacket(balance, owedTotal, owedCount, title, text, buf.readVarLong());
    }

    public static void handle(TownFinancesPacket packet, Supplier<NetworkEvent.Context> context) {
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                () -> () -> dev.oneforallsurvival.economy.client.TownFinancesCache.set(packet.snapshot()));
    }
}
