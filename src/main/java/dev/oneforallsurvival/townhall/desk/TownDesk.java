package dev.oneforallsurvival.townhall.desk;

import dev.oneforallsurvival.economy.EconomyClock;
import dev.oneforallsurvival.economy.invoice.InvoiceRegistry;
import dev.oneforallsurvival.economy.town.TownBlockRules;
import dev.oneforallsurvival.economy.town.TreasuryActionPacket;
import dev.oneforallsurvival.economy.town.TreasuryMenu;
import dev.oneforallsurvival.grid.supplier.PowerCommands;
import dev.oneforallsurvival.grid.supplier.PowerSuppliers;
import dev.oneforallsurvival.phone.net.OperatorCommands;
import dev.oneforallsurvival.phone.net.PhoneOperators;
import dev.oneforallsurvival.townhall.Announcements;
import dev.oneforallsurvival.townhall.TownFines;
import dev.oneforallsurvival.townhall.TownHallCommands;
import dev.oneforallsurvival.townhall.TownTaxes;
import java.util.Optional;
import dev.oneforallsurvival.police.warrant.WarrantRules;
import dev.oneforallsurvival.police.warrant.WarrantStore;
import dev.oneforallsurvival.police.warrant.Warrants;
import javax.annotation.Nullable;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.common.util.FakePlayer;

/**
 * La porte unique des gestes du bureau du maire (lot M2) : le droit d'abord, puis le motif, puis la méthode qui existe
 * déjà (commande de la mairie, de l'électricité ou du téléphone) avec la source du joueur : aucune règle recopiée, et
 * chaque geste s'inscrit au registre comme sa commande. Un refus n'écrit rien.
 *
 * <p>Le droit : un joueur réel et connecté, maire ou équipe, qui a le menu du bureau ouvert et toujours valide
 * ({@link TreasuryMenu#stillValid} : bloc posé à l'emplacement noté, 8 blocs, droit d'ouvrir). Le client ne décide
 * rien. Fil du serveur.
 */
public final class TownDesk {

    /** Issue d'un geste du bureau. */
    public enum Result {
        DONE, NOT_OPEN, NOT_ALLOWED, BAD_REASON, BAD_VALUE, NOT_FOUND, INSUFFICIENT, DAILY_LIMIT
    }

    private TownDesk() {}

    /** Ce joueur peut-il agir au bureau maintenant ? {@code DONE}, sinon le refus. */
    public static Result check(ServerPlayer player) {
        if (player instanceof FakePlayer || player.connection == null
                || player.server.getPlayerList().getPlayer(player.getUUID()) != player) {
            return Result.NOT_ALLOWED;
        }
        if (!TownBlockRules.mayOpenTreasury(player)) {
            return Result.NOT_ALLOWED;
        }
        if (!(player.containerMenu instanceof TreasuryMenu menu) || !menu.stillValid(player)) {
            return Result.NOT_OPEN;
        }
        return Result.DONE;
    }

    /**
     * Fait le geste {@code action}. Le motif est obligatoire (règles d'une dépense publique,
     * {@link TreasuryActionPacket#validReason}), sauf pour une annonce, dont le texte est la ligne du registre.
     * Ce que portent {@code target}, {@code value} et {@code text} : voir {@link DeskAction}.
     */
    public static Result apply(ServerPlayer player, DeskAction action, @Nullable String target, long value,
            @Nullable String text, @Nullable String reason) {
        Result allowed = check(player);
        if (allowed != Result.DONE) {
            return allowed;
        }
        return run(player, action, target, value, text, reason);
    }

    /**
     * Le geste lui-même, motif compris : le bureau ({@link #apply}) et l'appli Mairie du téléphone (lot M4) passent par
     * ici. L'appelant a déjà jugé d'où le joueur agit ; chaque commande rejuge le droit.
     */
    public static Result run(ServerPlayer player, DeskAction action, @Nullable String target, long value,
            @Nullable String text, @Nullable String reason) {
        String name = target == null ? "" : target;
        String body = text == null ? "" : text;
        String why = "";
        if (action != DeskAction.ANNOUNCE && action != DeskAction.WARRANT_COPY) {
            Optional<String> valid = TreasuryActionPacket.validReason(reason);
            if (valid.isEmpty()) {
                return Result.BAD_REASON;
            }
            why = valid.get();
        }
        MinecraftServer server = player.server;
        CommandSourceStack source = player.createCommandSourceStack();
        return switch (action) {
            case PAY_PLAYER -> TownPayment.pay(player, name, value, why);
            case SALES_TAX -> percent(value) ? of(TownHallCommands.setSalesTax(source, TownTaxes.get(server),
                    (int) value, why)) : Result.BAD_VALUE;
            case WEALTH_TAX -> percent(value) ? of(TownHallCommands.setWealthTax(source, TownTaxes.get(server),
                    (int) value, why)) : Result.BAD_VALUE;
            case POWER_TAX -> percent(value) ? of(PowerCommands.setTax(source, PowerSuppliers.get(server),
                    (int) value, why)) : Result.BAD_VALUE;
            case PHONE_TAX -> percent(value) ? of(OperatorCommands.setTax(source, PhoneOperators.get(server),
                    (int) value, why)) : Result.BAD_VALUE;
            case POWER_CAP -> of(PowerCommands.setCap(source, PowerSuppliers.get(server), value, why));
            case PHONE_CAP -> of(OperatorCommands.setCap(source, PhoneOperators.get(server), value, why));
            case FINE -> of(TownHallCommands.setFine(source, TownFines.get(server), name, value, why));
            case SUPPLIER_PRICE -> of(PowerCommands.setTariff(source, PowerSuppliers.get(server), name, true, value,
                    why));
            case SUPPLIER_SUBSCRIPTION -> of(PowerCommands.setTariff(source, PowerSuppliers.get(server), name,
                    false, value, why));
            case SUPPLIER_OWNER -> of(PowerCommands.setOwner(source, PowerSuppliers.get(server), name, body, why));
            case SUPPLIER_REMOVE_ASK -> of(PowerCommands.requestRemove(source, PowerSuppliers.get(server), name, why,
                    EconomyClock.now()));
            case SUPPLIER_REMOVE_CONFIRM -> of(PowerCommands.confirmRemove(source, PowerSuppliers.get(server),
                    InvoiceRegistry.get(server), name, EconomyClock.now()));
            case OPERATOR_TARIFF -> of(OperatorCommands.setTariff(source, PhoneOperators.get(server), name, value,
                    why));
            case OPERATOR_OWNER -> of(OperatorCommands.setOwner(source, PhoneOperators.get(server), name, body, why));
            case OPERATOR_REMOVE_ASK -> of(OperatorCommands.requestRemove(source, PhoneOperators.get(server), name,
                    why, EconomyClock.now()));
            case OPERATOR_REMOVE_CONFIRM -> of(OperatorCommands.confirmRemove(source, PhoneOperators.get(server),
                    name, EconomyClock.now()));
            case ANNOUNCE -> of(TownHallCommands.announce(source, Announcements.get(server), name, body));
            case WARRANT_PLAYER -> against(player, source, name, why);
            case WARRANT_ZONE -> zone(player, source, name, value, why);
            case WARRANT_REVOKE -> Warrants.revoke(source, (int) value, why) ? Result.DONE : Result.NOT_FOUND;
            case WARRANT_COPY -> Warrants.give(player, (int) value) ? Result.DONE : Result.NOT_FOUND;
        };
    }

    /** Le papier va à qui délivre : il le remet au policier. */
    private static Result issued(ServerPlayer player, Optional<WarrantStore.Warrant> warrant) {
        if (warrant.isEmpty()) {
            return Result.BAD_VALUE;
        }
        Warrants.give(player, warrant.get().id());
        return Result.DONE;
    }

    private static Result against(ServerPlayer player, CommandSourceStack source, String name, String why) {
        var who = Warrants.person(player.server, name.strip());
        return who.isEmpty() ? Result.NOT_FOUND : issued(player,
                Warrants.issueForPlayer(source, who.get().getKey(), who.get().getValue(), why));
    }

    private static Result zone(ServerPlayer player, CommandSourceStack source, String where, long radius, String why) {
        String[] parts = where.strip().split("\\s+");
        if (parts.length != 2 || radius < WarrantRules.RADIUS_MIN || radius > WarrantRules.RADIUS_MAX) {
            return Result.BAD_VALUE;
        }
        try {
            return issued(player, Warrants.issueForZone(source, Integer.parseInt(parts[0]),
                    Integer.parseInt(parts[1]), (int) radius, why));
        } catch (NumberFormatException e) {
            return Result.BAD_VALUE;
        }
    }

    private static boolean percent(long value) {
        return value >= 0L && value <= Integer.MAX_VALUE;
    }

    private static Result of(TownHallCommands.Result result) {
        return switch (result) {
            case DONE -> Result.DONE;
            case NOT_ALLOWED -> Result.NOT_ALLOWED;
            case BAD_REASON -> Result.BAD_REASON;
            case OUT_OF_RANGE -> Result.BAD_VALUE;
            case NO_SUCH_LINE, UNKNOWN_MOTIF -> Result.NOT_FOUND;
        };
    }

    private static Result of(PowerCommands.Result result) {
        return switch (result) {
            case DONE, REQUESTED -> Result.DONE;
            case NOT_ALLOWED -> Result.NOT_ALLOWED;
            case BAD_REASON -> Result.BAD_REASON;
            case OUT_OF_RANGE, ABOVE_CAP, HAS_SUPPLIER -> Result.BAD_VALUE;
            case UNKNOWN_SUPPLIER, UNKNOWN_PLAYER, NO_REQUEST, EXPIRED -> Result.NOT_FOUND;
        };
    }

    private static Result of(OperatorCommands.Result result) {
        return switch (result) {
            case DONE, REQUESTED -> Result.DONE;
            case NOT_ALLOWED -> Result.NOT_ALLOWED;
            case BAD_REASON, REASON_REQUIRED -> Result.BAD_REASON;
            case OUT_OF_RANGE, ABOVE_CAP, HAS_OPERATOR, TILL_REFUSED -> Result.BAD_VALUE;
            case UNKNOWN_OPERATOR, UNKNOWN_PLAYER, NO_REQUEST, EXPIRED -> Result.NOT_FOUND;
        };
    }

    private static Result of(Announcements.Outcome outcome) {
        return switch (outcome) {
            case PUBLISHED -> Result.DONE;
            case NOT_ALLOWED -> Result.NOT_ALLOWED;
            case EMPTY, TOO_LONG, NO_SEPARATOR -> Result.BAD_VALUE;
            case DAILY_LIMIT -> Result.DAILY_LIMIT;
        };
    }
}
