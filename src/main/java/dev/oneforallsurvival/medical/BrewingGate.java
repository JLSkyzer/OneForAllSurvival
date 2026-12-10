package dev.oneforallsurvival.medical;

import dev.oneforallsurvival.bench.BenchKind;
import dev.oneforallsurvival.role.RoleGate;
import dev.oneforallsurvival.role.RoleSavedData;
import java.util.UUID;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.BrewingStandMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BrewingStandBlockEntity;
import net.minecraftforge.common.brewing.BrewingRecipeRegistry;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.entity.player.PlayerContainerEvent;

/**
 * L'alambic (lot M3) : un support de potions ne distille un soin réservé au médecin que si le dernier joueur qui l'a
 * ouvert est médecin. La distillation refusée ne démarre pas : ni combustible brûlé, ni ingrédient consommé.
 *
 * <p>Annuler {@code PotionBrewEvent.Pre} ne suffit pas : l'ingrédient reste et le support recommence sans fin en brûlant
 * du combustible. La décision se prend donc là où le support juge qu'il peut distiller (BrewingStandBlockEntityMixin).
 */
public final class BrewingGate {

    /** Dans les données persistantes du support : le dernier joueur qui l'a ouvert. */
    private static final String OPENER = "oneforallsurvival:brew_opener";
    /** Posé quand le refus a été dit, pour ne le dire qu'une fois. */
    private static final String TOLD = "oneforallsurvival:brew_refused";
    private static final int BOTTLES = 3;
    private static final int INGREDIENT = 3;

    private BrewingGate() {}

    public static void onContainerOpen(PlayerContainerEvent.Open event) {
        if (event.getEntity() instanceof ServerPlayer player && !(player instanceof FakePlayer)
                && event.getContainer() instanceof BrewingStandMenu menu
                && menu.getSlot(0).container instanceof BrewingStandBlockEntity stand) {
            CompoundTag data = stand.getPersistentData();
            data.putUUID(OPENER, player.getUUID());
            data.remove(TOLD);
            stand.setChanged();
        }
    }

    /** Appelé quand le support va démarrer ou terminer une distillation possible. */
    public static boolean allows(Level level, BrewingStandBlockEntity stand, NonNullList<ItemStack> items) {
        MinecraftServer server = level.getServer();
        if (server == null) {
            return true;
        }
        CompoundTag data = stand.getPersistentData();
        UUID opener = data.hasUUID(OPENER) ? data.getUUID(OPENER) : null;
        boolean allowed = BrewingRules.mayBrew(opener, reserved(items), id -> isDoctor(server, id));
        if (allowed) {
            if (data.contains(TOLD)) {
                data.remove(TOLD);
                stand.setChanged();
            }
        } else if (!data.contains(TOLD) && opener != null) {
            ServerPlayer player = server.getPlayerList().getPlayer(opener);
            if (player != null) {
                player.sendSystemMessage(Component.translatable("message.oneforallsurvival.brewing.doctor_only"));
                data.putBoolean(TOLD, true);
                stand.setChanged();
            }
        }
        return allowed;
    }

    /** Une des bouteilles donnerait un objet de la réserve des soins médicaux ou de la paillasse. */
    private static boolean reserved(NonNullList<ItemStack> items) {
        ItemStack ingredient = items.get(INGREDIENT);
        for (int i = 0; i < BOTTLES; i++) {
            ItemStack out = BrewingRecipeRegistry.getOutput(items.get(i), ingredient);
            if (!out.isEmpty() && (out.is(CareItems.Tags.MEDICAL) || out.is(BenchKind.DOCTOR.jobTag()))) {
                return true;
            }
        }
        return false;
    }

    /** Le rôle au registre, joueur connecté ou non ; connecté, l'équipe (niveau 2) passe aussi. */
    private static boolean isDoctor(MinecraftServer server, UUID id) {
        ServerPlayer player = server.getPlayerList().getPlayer(id);
        return player != null ? RoleGate.canDoDoctorWork(player)
                : RoleGate.isDoctor(RoleSavedData.get(server).book(), id);
    }
}
