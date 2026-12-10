package dev.oneforallsurvival.bench;

import com.mojang.logging.LogUtils;
import dev.oneforallsurvival.role.RoleGate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Abilities;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.phys.Vec3;
import org.slf4j.Logger;

/**
 * Les commandes aux établis de métier : payer d'avance, mettre en file, annuler. Tout ou rien : une commande qui
 * ne peut pas être payée en entier ne prélève rien.
 */
public final class BenchOrders {

    private static final Logger LOGGER = LogUtils.getLogger();

    /** Distance maximale (au carré) entre le joueur et l'établi, en blocs. */
    public static final double MAX_DISTANCE_SQR = 8.0 * 8.0;
    public static final int MAX_COUNT = 64;

    private BenchOrders() {}

    /** Le métier de l'établi posé là ; un autre bloc, ou une position non chargée : l'ingénieur. */
    public static BenchKind kindAt(ServerPlayer player, BlockPos bench) {
        return player.level().isLoaded(bench)
                ? BenchKind.byBlock(BuiltInRegistries.BLOCK.getKey(player.level().getBlockState(bench).getBlock()))
                : BenchKind.ENGINEER;
    }

    /** Commande à l'établi posé en {@code bench} : son bloc dit le métier. */
    public static OrderResult order(ServerPlayer player, ResourceLocation recipeId, int count, BlockPos bench) {
        return order(player, kindAt(player, bench), recipeId, count, bench);
    }

    /**
     * Commande {@code count} exemplaires d'une recette de l'établi de ce métier. Chaque exemplaire devient une entrée
     * de la file de ce métier, payée par des piles prélevées dans l'inventaire du joueur.
     */
    public static OrderResult order(ServerPlayer player, BenchKind kind, ResourceLocation recipeId, int count,
            BlockPos bench) {
        if (!RoleGate.canDoWork(player, kind.roleId())) {
            return OrderResult.WRONG_ROLE;
        }
        if (player.distanceToSqr(Vec3.atCenterOf(bench)) > MAX_DISTANCE_SQR) {
            return OrderResult.TOO_FAR;
        }
        if (count < 1 || count > MAX_COUNT) {
            return OrderResult.BAD_COUNT;
        }
        Optional<BenchRecipe> found = BenchCatalog.current().byId(recipeId);
        if (found.isEmpty() || BenchCatalog.current().kindOf(recipeId).orElse(null) != kind) {
            return OrderResult.UNKNOWN_RECIPE;
        }
        BenchRecipe recipe = found.get();
        PlayerWorkshop workshop = WorkshopSavedData.get(player.server).of(player.getUUID(), kind);
        if ((long) workshop.queue().size() + count > BenchConfig.maxQueue()) {
            return OrderResult.QUEUE_FULL;
        }

        // Plan unité par unité sur une copie de l'inventaire : rien n'est touché tant que tout n'est pas payable.
        Inventory inventory = player.getInventory();
        List<ItemStack> simulated = new ArrayList<>(inventory.items.size());
        for (ItemStack stack : inventory.items) {
            simulated.add(stack.copy());
        }
        int[] taken = new int[simulated.size()];
        List<WorkshopEntry> entries = new ArrayList<>(count);
        long totalTicks = (long) recipe.seconds() * 20L;
        for (int unit = 0; unit < count; unit++) {
            Optional<int[]> plan = Withdrawal.plan(recipe.ingredients(), simulated);
            if (plan.isEmpty()) {
                return OrderResult.MISSING_INGREDIENTS;
            }
            List<ItemStack> paid = new ArrayList<>();
            List<ItemStack> remainders = new ArrayList<>();
            int[] slots = plan.get();
            for (int i = 0; i < slots.length; i++) {
                Ingredient ingredient = recipe.ingredients().get(i);
                if (slots[i] < 0 || ingredient == Ingredient.EMPTY) {
                    continue; // un ingrédient vide ne coûte rien
                }
                ItemStack source = simulated.get(slots[i]);
                ItemStack one = source.copyWithCount(1);
                paid.add(one);
                ItemStack remainder = one.getCraftingRemainingItem();
                if (!remainder.isEmpty()) {
                    remainders.add(remainder);
                }
                source.shrink(1);
                taken[slots[i]]++;
            }
            entries.add(new WorkshopEntry(UUID.randomUUID(), recipe.id(), recipe.result(), paid, remainders,
                    (int) Math.min(totalTicks, Integer.MAX_VALUE), 0.0, player.level().dimension(), bench, false));
        }

        // Tout est payable : on prélève, puis on met en file.
        for (int s = 0; s < taken.length; s++) {
            if (taken[s] > 0) {
                inventory.items.get(s).shrink(taken[s]);
            }
        }
        inventory.setChanged();
        for (WorkshopEntry entry : entries) {
            workshop.add(entry);
        }
        player.inventoryMenu.broadcastChanges();
        BenchNetwork.sendQueue(player, kind);
        return OrderResult.OK;
    }

    /**
     * Annule une fabrication du joueur : les piles payées reviennent dans son inventaire, et ce qui n'y
     * entre pas va au stock, au même tick. Aucune pile n'est jamais jetée. Pas de contrôle de distance,
     * mais le rôle est requis, et un joueur déconnecté ne peut pas annuler.
     *
     * @return vrai si l'entrée existait et a été annulée
     */
    public static boolean cancel(ServerPlayer player, UUID entryId) {
        return cancel(player, null, entryId);
    }

    /** Comme {@link #cancel(ServerPlayer, UUID)}, limitée à la file de ce métier ({@code null} : toutes). */
    static boolean cancel(ServerPlayer player, @Nullable BenchKind kind, UUID entryId) {
        if (player.connection == null || !player.connection.connection.isConnected()
                || player.server.getPlayerList().getPlayer(player.getUUID()) != player) {
            return false;
        }
        Optional<PlayerWorkshop> held = WorkshopSavedData.get(player.server).holding(player.getUUID(), entryId);
        if (held.isEmpty() || kind != null && held.get().kind() != kind
                || !RoleGate.canDoWork(player, held.get().kind().roleId())) {
            return false;
        }
        PlayerWorkshop workshop = held.get();
        Optional<WorkshopEntry> removed = workshop.cancel(entryId);
        if (removed.isEmpty()) {
            return false;
        }
        for (ItemStack paid : removed.get().paid()) {
            deliver(player, workshop, paid);
        }
        player.inventoryMenu.broadcastChanges();
        BenchNetwork.sendQueue(player, workshop.kind());
        return true;
    }

    /**
     * Inventaire d'abord, le reste au stock ; une erreur imprévue envoie au stock ce qui n'est pas entré plutôt
     * que de le perdre. Un joueur mort n'a plus d'inventaire où ranger : tout va au stock.
     */
    private static void deliver(ServerPlayer player, PlayerWorkshop workshop, ItemStack paid) {
        if (!player.isAlive()) {
            workshop.addToStock(paid.copy());
            return;
        }
        ItemStack left = paid.copy();
        // Inventory.add d'un joueur créatif jette sans rien dire ce qui ne tient pas (lu dans le bytecode :
        // « instabuild » vide la pile et répond vrai). Un rendu ne doit rien perdre : on l'ajoute comme en survie.
        Abilities abilities = player.getAbilities();
        boolean creative = abilities.instabuild;
        abilities.instabuild = false;
        try {
            player.getInventory().add(left);
        } catch (RuntimeException e) {
            // « left » garde ce qui n'est pas entré : le recopier depuis « paid » doublerait ce qui l'est déjà.
            LOGGER.error("Etabli : rendu d'une pile annulee interrompu, le reste va au stock", e);
        } finally {
            abilities.instabuild = creative;
        }
        if (!left.isEmpty()) {
            workshop.addToStock(left);
        }
    }
}
