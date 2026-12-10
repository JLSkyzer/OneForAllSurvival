package dev.oneforallsurvival.bench;

import dev.oneforallsurvival.role.RoleGate;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.game.ClientboundContainerSetSlotPacket;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/**
 * Le menu d'un établi de métier : aucune case, seulement l'établi d'origine, que les paquets de commande doivent
 * citer. Il ne reste ouvert que si le bloc de ce métier est là, à portée, et si le joueur a encore le rôle.
 * Une même classe pour tous les métiers, un {@code MenuType} par métier.
 */
public final class BenchMenu extends AbstractContainerMenu {

    /** Une seconde de ticks entre deux envois de la file au joueur. */
    private static final int QUEUE_SYNC_TICKS = 20;

    private final BlockPos pos;
    private final BenchKind kind;
    private final Player player;
    private int ticksSinceSync;
    /** Ce que le client connaît de l'inventaire du joueur (côté serveur seulement) ; null : rien d'envoyé. */
    private final ItemStack[] sentInventory = new ItemStack[36];

    public BenchMenu(int containerId, Inventory inventory, BlockPos pos, BenchKind kind) {
        super(BenchRegistry.menu(kind), containerId);
        this.pos = pos.immutable();
        this.kind = kind;
        this.player = inventory.player;
    }

    public BlockPos pos() {
        return pos;
    }

    /** Le métier de l'établi ouvert. */
    public BenchKind kind() {
        return kind;
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        return ItemStack.EMPTY;
    }

    @Override
    public boolean stillValid(Player player) {
        return usable(player, pos, kind);
    }

    /**
     * Le joueur peut-il se servir de cet établi : à portée, le bloc du métier est là, et il a son rôle. Les menus de
     * l'établi (commande, stock) posent tous la même condition. La portée se vérifie d'abord : lire le bloc
     * d'une position lointaine peut forcer le chargement de son chunk.
     */
    static boolean usable(Player player, BlockPos pos, BenchKind kind) {
        if (player.distanceToSqr(Vec3.atCenterOf(pos)) > BenchOrders.MAX_DISTANCE_SQR) {
            return false;
        }
        if (!player.level().getBlockState(pos).is(BenchRegistry.block(kind))) {
            return false;
        }
        return !(player instanceof ServerPlayer serverPlayer) || RoleGate.canDoWork(serverPlayer, kind.roleId());
    }

    /** Côté serveur, renvoie la file au joueur une fois par seconde tant que le menu est ouvert. */
    @Override
    public void broadcastChanges() {
        super.broadcastChanges();
        if (player instanceof ServerPlayer serverPlayer) {
            syncInventory(serverPlayer);
            if (++ticksSinceSync >= QUEUE_SYNC_TICKS) {
                ticksSinceSync = 0;
                BenchNetwork.sendQueue(serverPlayer, kind);
            }
        }
    }

    /**
     * Ce menu n'a aucune case : le serveur ne synchronise donc pas l'inventaire du joueur à travers lui, et
     * le client n'accepte, d'un menu ouvert, que les mises à jour de la barre d'action. Sans cet envoi, les
     * ingrédients prélevés par une commande (ou rendus par une annulation) resteraient affichés à leur
     * ancien nombre dans le reste de l'inventaire jusqu'à la fermeture. Le paquet « -2 » écrit directement
     * dans l'inventaire du client, case par case, sans passer par un menu. Le mécanisme vanille
     * ({@code inventoryMenu.broadcastChanges()}) ne suffit pas : le client n'applique un paquet d'identifiant 0
     * qu'aux cases de la barre d'action tant qu'un autre menu est ouvert (lu dans {@code handleContainerSetSlot}).
     */
    private void syncInventory(ServerPlayer serverPlayer) {
        var items = serverPlayer.getInventory().items;
        for (int i = 0; i < sentInventory.length && i < items.size(); i++) {
            ItemStack current = items.get(i);
            if (sentInventory[i] == null || !ItemStack.matches(sentInventory[i], current)) {
                serverPlayer.connection.send(new ClientboundContainerSetSlotPacket(-2, 0, i, current));
                sentInventory[i] = current.copy();
            }
        }
    }
}
