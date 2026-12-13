package dev.oneforallsurvival.farm.granary;

import dev.oneforallsurvival.bench.BenchNetwork;
import dev.oneforallsurvival.farm.FarmConfig;
import dev.oneforallsurvival.farm.GranaryStatementItem;
import dev.oneforallsurvival.role.Role;
import dev.oneforallsurvival.role.RoleSavedData;
import dev.oneforallsurvival.townhall.RecordAuthor;
import dev.oneforallsurvival.townhall.desk.TownPayment;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.network.PacketDistributor;

/** Les gestes aux onglets d'un grenier ouvert, et ce que les onglets montrent. */
public final class GranaryService {

    private static final String MESSAGE = GranaryBlock.MESSAGE;

    private GranaryService() {}

    public static void handle(ServerPlayer player, GranaryActionPacket packet) {
        if (!(player.containerMenu instanceof GranaryMenu menu) || menu.granary() == null || !menu.stillValid(player)
                || menu.granary().isRemoved()) {
            return;
        }
        GranaryBlockEntity granary = menu.granary();
        int page = 0;
        switch (packet.action()) {
            case DATA -> page = Math.max(0, packet.count());
            case ROLE -> {
                if (GranaryAccess.canSetRoles(player) && RoleSavedData.get(player.server).book().roles().stream()
                        .anyMatch(r -> r.id().equals(packet.text()))) {
                    granary.allowRole(packet.text(), packet.value() != 0L);
                }
            }
            case NAME -> {
                if (GranaryAccess.canName(player)) {
                    Optional<TownPayment.Payee> found = TownPayment.find(player.server, packet.text());
                    if (found.isPresent()) {
                        granary.name(found.get().id(), found.get().name());
                    } else {
                        player.sendSystemMessage(Component.translatable(MESSAGE + "unknown_player", packet.text()));
                    }
                }
            }
            case UNNAME -> {
                if (GranaryAccess.canName(player)) {
                    try {
                        granary.unname(UUID.fromString(packet.text()));
                    } catch (IllegalArgumentException ignored) {
                        // Un identifiant illisible ne retire personne.
                    }
                }
            }
            case STATEMENT -> copy(player, granary);
            case OFFER -> {
                if (GranaryTrade.canSetPrices(player) && !player.getMainHandItem().isEmpty()) {
                    if (!GranaryTrade.setOffer(player.server, RecordAuthor.of(player),
                            player.getMainHandItem().getItem(), packet.value(), packet.count(), "")) {
                        player.sendSystemMessage(Component.translatable(MESSAGE + "bad_offer"));
                    }
                }
            }
            case REMOVE_OFFER -> {
                if (GranaryTrade.canSetPrices(player)) {
                    GranaryTrade.removeOffer(player.server, RecordAuthor.of(player), packet.text(), "");
                }
            }
        }
        send(player, granary, page);
    }

    /** Une feuille de papier contre un relevé des dernières lignes. */
    private static void copy(ServerPlayer player, GranaryBlockEntity granary) {
        if (granary.ledger().size() == 0) {
            player.sendSystemMessage(Component.translatable(MESSAGE + "statement_empty"));
            return;
        }
        var inventory = player.getInventory();
        if (!player.isCreative()) {
            int slot = inventory.findSlotMatchingItem(new ItemStack(Items.PAPER));
            if (slot < 0) {
                player.sendSystemMessage(Component.translatable(MESSAGE + "statement_needs_paper"));
                return;
            }
            inventory.removeItem(slot, 1);
        }
        ItemStack statement = GranaryStatementItem.create(
                granary.ledger().newest(0, FarmConfig.granaryStatementLines()));
        if (!inventory.add(statement)) {
            player.drop(statement, false);
        }
        player.containerMenu.broadcastChanges();
        player.sendSystemMessage(Component.translatable(MESSAGE + "statement_done"));
    }

    public static void send(ServerPlayer player, GranaryBlockEntity granary, int page) {
        BenchNetwork.CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), data(player, granary, page));
    }

    public static GranaryDataPacket data(ServerPlayer player, GranaryBlockEntity granary, int page) {
        int size = granary.ledger().size();
        int pages = Math.max(1, (size + GranaryDataPacket.LINES_PER_PAGE - 1) / GranaryDataPacket.LINES_PER_PAGE);
        int shown = Math.min(page, pages - 1);
        List<GranaryDataPacket.Line> lines = granary.ledger()
                .newest(shown * GranaryDataPacket.LINES_PER_PAGE, GranaryDataPacket.LINES_PER_PAGE).stream()
                .map(l -> new GranaryDataPacket.Line(l.epochMillis(), l.day(), l.actorName(), l.automatic(),
                        l.kind() == GranaryLedger.Kind.WITHDRAW, l.itemId(), l.count()))
                .toList();
        List<GranaryDataPacket.RoleRow> roles = new ArrayList<>();
        for (Role role : RoleSavedData.get(player.server).book().roles()) {
            roles.add(new GranaryDataPacket.RoleRow(role.id(), role.label(), granary.allowedRoles().contains(role.id())));
        }
        List<GranaryDataPacket.Named> named = granary.named().entrySet().stream()
                .map(e -> new GranaryDataPacket.Named(e.getKey(), e.getValue())).limit(64).toList();
        List<GranaryDataPacket.OfferRow> offers = GranaryMarket.get(player.server).offers().entrySet().stream()
                .map(e -> new GranaryDataPacket.OfferRow(e.getKey(), e.getValue().price(), e.getValue().remaining()))
                .limit(64).toList();
        return new GranaryDataPacket(granary.getBlockPos(), shown, pages, lines, roles, named,
                GranaryAccess.canSetRoles(player), GranaryAccess.canName(player), GranaryTrade.canSetPrices(player),
                offers);
    }
}
