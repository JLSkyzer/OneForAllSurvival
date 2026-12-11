package dev.oneforallsurvival.townhall;

import dev.oneforallsurvival.grid.BreakerBlock;
import dev.oneforallsurvival.grid.MeterBlock;
import dev.oneforallsurvival.grid.supplier.PowerClient;
import dev.oneforallsurvival.grid.supplier.PowerPairing;
import dev.oneforallsurvival.grid.supplier.PowerStationBlock;
import dev.oneforallsurvival.grid.supplier.PowerStationBlockEntity;
import dev.oneforallsurvival.grid.supplier.PowerSupplier;
import dev.oneforallsurvival.grid.supplier.PowerSuppliers;
import dev.oneforallsurvival.phone.net.AntennaBlock;
import dev.oneforallsurvival.phone.net.AntennaBlockEntity;
import dev.oneforallsurvival.phone.net.OperatorActions;
import dev.oneforallsurvival.phone.net.PhoneOperators;
import dev.oneforallsurvival.role.RoleGate;
import dev.oneforallsurvival.role.RoleSavedData;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Block;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.level.BlockEvent;

/**
 * Les gestes de la mairie sur le réseau d'un autre (feature 107, lot maire M3) : une ligne au registre public, après
 * l'effet, une seule par geste, rien sur un refus ; puis un avis au fondateur, et au client touché quand le geste ne lui
 * a rien dit (client absent compris, à sa connexion).
 *
 * <p>Sur un <b>bloc</b> (bris, pose, bascule, jumelage), l'ingénieur fait son métier, même s'il est maire
 * ({@link #townHand}). Sur un <b>panneau</b>, le grade de maire prime ({@link #townPanel}). Fil du serveur.
 */
public final class FieldDecisions {

    private static final String MESSAGE = "message.oneforallsurvival.townhall.field.";

    private FieldDecisions() {}

    /** Au panneau : un vrai joueur, maire ou de l'équipe, qui n'est pas le fondateur du réseau. */
    public static boolean townPanel(ServerPlayer actor, UUID founder) {
        return !(actor instanceof FakePlayer) && RoleGate.canDoMayorWork(actor) && !actor.getUUID().equals(founder);
    }

    /** Sur un bloc : comme {@link #townPanel}, et pas un ingénieur (c'est son métier, il n'agit pas pour la ville). */
    public static boolean townHand(ServerPlayer actor, UUID founder) {
        return townPanel(actor, founder)
                && !RoleGate.isEngineer(RoleSavedData.get(actor.server).book(), actor.getUUID());
    }

    /**
     * Inscrit ce geste déjà fait et prévient ceux qu'il touche. L'appelant a jugé que c'est un geste de la ville
     * ({@link #townHand} ou {@link #townPanel}).
     *
     * @param network le nom du fournisseur ou de l'opérateur touché
     * @param client le client touché, ou nul (poste, antenne, fondation)
     * @param person son nom, ou celui du fondateur quand aucun client n'est touché
     */
    public static void record(ServerPlayer actor, FieldGesture gesture, String network, UUID founder,
            @Nullable UUID client, String person, String reason) {
        TownHall.decided(actor, RecordSubject.FIELD_ACTION, network, person, gesture.name(), 0L, reason);
        Component author = RecordAuthor.of(actor).kind() == RecordAuthor.Kind.MAYOR
                ? Component.translatable(MESSAGE + "mayor", actor.getGameProfile().getName())
                : Component.translatable(MESSAGE + "staff"); // question 2 : jamais le nom de l'équipe
        Component notice = Component.translatable(MESSAGE + gesture.key(), author, network);
        if (!founder.equals(actor.getUUID())) {
            tell(actor, gesture, founder, notice);
        }
        if (client != null && !client.equals(founder) && !client.equals(actor.getUUID())
                && (!gesture.tellsClient() || actor.server.getPlayerList().getPlayer(client) == null)) {
            tell(actor, gesture, client, notice);
        }
    }

    /** Tout de suite s'il est connecté, sinon à sa connexion, par le registre du réseau touché. */
    private static void tell(ServerPlayer actor, FieldGesture gesture, UUID player, Component notice) {
        if (gesture.phone()) {
            OperatorActions.notify(actor.server, PhoneOperators.get(actor.server), player, notice);
        } else {
            PowerPairing.tell(actor.server, PowerSuppliers.get(actor.server), player, notice);
        }
    }

    /** Un geste de bloc sur ce compteur ou ce disjoncteur : inscrit s'il est jumelé ici et si c'est la main de la ville. */
    public static void onPaired(ServerPlayer actor, ServerLevel level, net.minecraft.core.BlockPos pos,
            FieldGesture gesture) {
        PowerPairing.clientAt(level, pos).ifPresent(client -> PowerSuppliers.get(actor.server)
                .byId(client.supplierId()).ifPresent(supplier -> {
                    if (townHand(actor, supplier.founder())) {
                        record(actor, gesture, supplier, client);
                    }
                }));
    }

    private static void record(ServerPlayer actor, FieldGesture gesture, PowerSupplier supplier, PowerClient client) {
        record(actor, gesture, supplier.name(), supplier.founder(), client.player(), client.playerName(), "");
    }

    /**
     * Le bris d'un bloc de réseau. Écouté en dernier ({@code LOWEST}, sans les événements annulés) : tout refus est déjà
     * tombé, et le bloc est encore là, avec son jumelage. Un compteur jumelé cassé ne s'inscrit qu'ici (son détachement
     * n'écrit rien).
     */
    public static void onBreak(BlockEvent.BreakEvent event) {
        if (!(event.getPlayer() instanceof ServerPlayer actor) || actor instanceof FakePlayer
                || !(event.getLevel() instanceof ServerLevel level)) {
            return;
        }
        Block block = event.getState().getBlock();
        if (block instanceof MeterBlock) {
            onPaired(actor, level, event.getPos(), FieldGesture.BREAK_METER);
        } else if (block instanceof BreakerBlock) {
            onPaired(actor, level, event.getPos(), FieldGesture.BREAK_BREAKER);
        } else if (block instanceof PowerStationBlock
                && level.getBlockEntity(event.getPos()) instanceof PowerStationBlockEntity station) {
            station.supplier().filter(s -> townHand(actor, s.founder())).ifPresent(s -> record(actor,
                    FieldGesture.BREAK_STATION, s.name(), s.founder(), null, s.founderName(), ""));
        } else if (block instanceof AntennaBlock
                && level.getBlockEntity(event.getPos()) instanceof AntennaBlockEntity antenna) {
            antenna.operator().filter(o -> townHand(actor, o.founder())).ifPresent(o -> record(actor,
                    FieldGesture.BREAK_ANTENNA, o.name(), o.founder(), null, o.founderName(), ""));
        }
    }
}
