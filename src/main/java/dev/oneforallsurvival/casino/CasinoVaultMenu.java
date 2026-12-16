package dev.oneforallsurvival.casino;

import dev.oneforallsurvival.economy.Coin;
import dev.oneforallsurvival.economy.CoinAccountMenu;
import java.util.EnumMap;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/** Le menu du coffre du casino : le même que celui du coffre-fort ({@link CoinAccountMenu}), sur le compte du casino. */
public final class CasinoVaultMenu extends CoinAccountMenu {

    private final BlockPos pos;
    @Nullable
    private final String casino;
    @Nullable
    private final CasinoAccounts accounts;

    public CasinoVaultMenu(int containerId, Inventory inventory, BlockPos pos, @Nullable String casino,
            @Nullable CasinoAccounts accounts) {
        super(CasinoRegistry.VAULT_MENU.get(), containerId, inventory, -1);
        this.pos = pos.immutable();
        this.casino = casino;
        this.accounts = accounts;
    }

    public static CasinoVaultMenu fromNetwork(int containerId, Inventory inventory, FriendlyByteBuf buf) {
        return new CasinoVaultMenu(containerId, inventory, buf.readBlockPos(), null, null);
    }

    @Override
    protected boolean isServerSide() {
        return accounts != null && casino != null;
    }

    @Override
    protected EnumMap<Coin, Long> liveContents() {
        return new CasinoStore(accounts, casino).contents();
    }

    @Override
    public boolean usesPurses() {
        return true;
    }

    public BlockPos pos() {
        return pos;
    }

    @Nullable
    public String casino() {
        return casino;
    }

    /** Le bloc est là, le joueur à portée et toujours ayant droit : un gérant retiré ferme l'écran. */
    @Override
    public boolean stillValid(Player player) {
        if (!player.level().getBlockState(pos).is(CasinoRegistry.VAULT.get())) {
            return false;
        }
        if (player.distanceToSqr(Vec3.atCenterOf(pos)) > CasinoVaultBlock.MAX_DISTANCE_SQR) {
            return false;
        }
        if (casino == null) {
            return true;
        }
        return player.level() instanceof ServerLevel level
                && CasinoVaultBlock.noted(level, pos).filter(casino::equalsIgnoreCase).isPresent()
                && CasinoRules.mayOpen(player, casino);
    }
}
