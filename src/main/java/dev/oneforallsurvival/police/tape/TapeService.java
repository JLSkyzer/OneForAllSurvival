package dev.oneforallsurvival.police.tape;

import dev.oneforallsurvival.bench.BenchNetwork;
import dev.oneforallsurvival.economy.EconomyClock;
import dev.oneforallsurvival.identity.NameVisibility;
import dev.oneforallsurvival.police.PoliceAction;
import dev.oneforallsurvival.police.PoliceJournal;
import dev.oneforallsurvival.police.lock.LockProtection;
import dev.oneforallsurvival.role.RoleGate;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.network.PacketDistributor;

/** Tendre, franchir, lire, couper et retirer la bande (feature 58). Fil du serveur. */
public final class TapeService {

    static final String MESSAGE = "message.oneforallsurvival.crime_tape.";
    /** Portée du clic sur une bande, un peu au-dessus de celle du jeu pour le retard du réseau. */
    static final double REACH = 5.5;
    private static final String ANCHOR = "TapeAnchor";
    /** Un même passant n'est pas inscrit deux fois en moins de dix secondes (celui qui piétine sur la ligne). */
    private static final long AGAIN_MILLIS = 10_000L;
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("dd/MM HH:mm", Locale.ROOT);

    /** Où se tenait chaque joueur au tick d'avant, dans quelle dimension. */
    private static final Map<UUID, Last> LAST = new HashMap<>();

    private record Last(ServerLevel level, Vec3 pos) {}

    private TapeService() {}

    static void attach(ServerPlayer player, ItemStack roll, Vec3 click, Direction face) {
        if (!RoleGate.requirePolice(player) || !LockProtection.able(player)) {
            return;
        }
        // Un cheveu devant la face : la bande ne s'enfonce pas dans le bloc.
        Vec3 point = click.add(Vec3.atLowerCornerOf(face.getNormal()).scale(0.02));
        String dimension = player.level().dimension().location().toString();
        CompoundTag anchor = roll.getTagElement(ANCHOR);
        if (anchor == null || !anchor.getString("dim").equals(dimension)) {
            CompoundTag made = roll.getOrCreateTagElement(ANCHOR);
            made.putString("dim", dimension);
            made.putDouble("x", point.x);
            made.putDouble("y", point.y);
            made.putDouble("z", point.z);
            say(player, "anchored");
            return;
        }
        double[] a = {anchor.getDouble("x"), anchor.getDouble("y"), anchor.getDouble("z")};
        double[] b = {point.x, point.y, point.z};
        roll.removeTagKey(ANCHOR);
        if (!TapeRules.placeable(a, b)) {
            say(player, "too_far");
            return;
        }
        ServerLevel level = player.serverLevel();
        if (TapeStore.get(level).add(a, b) == null) {
            say(player, "full");
            return;
        }
        if (!player.getAbilities().instabuild) {
            roll.shrink(1);
        }
        level.playSound(null, player.blockPosition(), SoundEvents.WOOL_PLACE, SoundSource.BLOCKS, 1.0F, 1.2F);
        PoliceJournal.record(player, null, PoliceAction.TAPE_PLACE, "bande tendue");
        sync(level);
    }

    /** Le clic sur une bande : {@code strike} pour le clic gauche. Le serveur revérifie la portée. */
    public static void act(ServerPlayer player, int id, boolean strike) {
        ServerLevel level = player.serverLevel();
        TapeStore store = TapeStore.get(level);
        TapeStore.Tape tape = store.byId(id);
        if (tape == null || !LockProtection.able(player) || !within(player, tape)) {
            return;
        }
        boolean police = RoleGate.canDoPoliceWork(player);
        if (!strike) {
            if (police) {
                read(player, tape);
            } else {
                say(player, "scene");
            }
            return;
        }
        if (police) {
            if (!player.isShiftKeyDown()) {
                say(player, "sneak_to_remove");
                return;
            }
            store.remove(id);
            PoliceJournal.record(player, null, PoliceAction.TAPE_REMOVE, "bande retirée");
            say(player, "removed");
        } else if (!tape.cut()) {
            store.note(tape, new TapeStore.Passage(EconomyClock.now(), nameOf(player), true));
            store.cut(tape);
            level.playSound(null, player.blockPosition(), SoundEvents.SHEEP_SHEAR, SoundSource.PLAYERS, 1.0F, 1.0F);
        } else {
            return;
        }
        sync(level);
    }

    private static boolean within(ServerPlayer player, TapeStore.Tape tape) {
        Vec3 eye = player.getEyePosition();
        Vec3 look = player.getLookAngle();
        return TapeRules.aim(new double[] {eye.x, eye.y, eye.z}, new double[] {look.x, look.y, look.z}, REACH,
                tape.a(), tape.b(), 0.5) >= 0;
    }

    private static void read(ServerPlayer player, TapeStore.Tape tape) {
        player.sendSystemMessage(Component.translatable(MESSAGE + (tape.passages().isEmpty() ? "empty" : "title")));
        for (TapeStore.Passage p : tape.passages()) {
            player.sendSystemMessage(Component.translatable(MESSAGE + (p.cut() ? "line.cut" : "line.crossed"),
                    TIME.format(Instant.ofEpochMilli(p.time()).atZone(ZoneId.systemDefault())),
                    p.name().isEmpty() ? NameVisibility.maskedName() : Component.literal(p.name())));
        }
    }

    private static String nameOf(ServerPlayer player) {
        return NameVisibility.hidesName(player) ? "" : player.getGameProfile().getName();
    }

    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase == TickEvent.Phase.END && event.player instanceof ServerPlayer player) {
            walked(player);
        }
    }

    /** Le pas fait depuis le tick d'avant : chaque bande franchie note le passant. */
    public static void walked(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        Vec3 now = player.position();
        Last last = LAST.put(player.getUUID(), new Last(level, now));
        if (last == null || last.level() != level || player.isSpectator() || last.pos().equals(now)
                // Une téléportation ne franchit rien.
                || last.pos().distanceToSqr(now) > 25.0) {
            return;
        }
        TapeStore store = TapeStore.get(level);
        if (store.isEmpty()) {
            return;
        }
        double[] from = {last.pos().x, last.pos().y, last.pos().z};
        double[] to = {now.x, now.y, now.z};
        for (TapeStore.Tape tape : store.all()) {
            if (!tape.cut() && TapeRules.crosses(from, to, tape.a(), tape.b(), player.getBbHeight())) {
                String name = nameOf(player);
                long time = EconomyClock.now();
                boolean again = tape.passages().stream()
                        .anyMatch(p -> !p.cut() && p.name().equals(name) && time - p.time() < AGAIN_MILLIS);
                if (!again) {
                    store.note(tape, new TapeStore.Passage(time, name, false));
                }
            }
        }
    }

    public static TapeSyncPacket of(ServerLevel level) {
        List<TapeSyncPacket.Line> lines = TapeStore.get(level).all().stream()
                .map(t -> new TapeSyncPacket.Line(t.id(), t.a(), t.b(), t.cut())).toList();
        return new TapeSyncPacket(lines);
    }

    static void sync(ServerLevel level) {
        BenchNetwork.CHANNEL.send(PacketDistributor.DIMENSION.with(level::dimension), of(level));
    }

    private static void sendTo(PlayerEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            LAST.remove(player.getUUID());
            BenchNetwork.CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), of(player.serverLevel()));
        }
    }

    public static void onLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        sendTo(event);
    }

    public static void onChangedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        sendTo(event);
    }

    public static void onRespawn(PlayerEvent.PlayerRespawnEvent event) {
        sendTo(event);
    }

    public static void onLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        LAST.remove(event.getEntity().getUUID());
    }

    private static void say(ServerPlayer player, String key) {
        player.displayClientMessage(Component.translatable(MESSAGE + key), true);
    }
}
