package dev.oneforallsurvival.substance;

import com.mojang.brigadier.arguments.StringArgumentType;
import dev.oneforallsurvival.economy.EconomyClock;
import dev.oneforallsurvival.police.PoliceAction;
import dev.oneforallsurvival.police.PoliceConfig;
import dev.oneforallsurvival.police.PoliceLog;
import dev.oneforallsurvival.police.Restraint;
import dev.oneforallsurvival.role.RoleGate;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.Commands;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;

/**
 * Le dépistage : le policier vise un joueur à moins de deux blocs, le joueur accepte ou refuse par un lien du tchat ; un
 * menotté ne peut pas refuser. Le refus, le silence jusqu'au délai et le départ du serveur sont un refus, inscrit au
 * journal et au casier. Le résultat devient un procès-verbal, remis au policier et noté au casier. Il lit ce que le
 * serveur a noté : il ne se trompe jamais. Aucune loi n'est codée : le test ne fait rien d'autre.
 */
public final class DrugTests {

    public static final double REACH = 2.0;
    private static final String KEY = "message.oneforallsurvival.drugtest.";
    private static final DateTimeFormatter TIME =
            DateTimeFormatter.ofPattern("dd/MM/yy HH:mm 'UTC'", Locale.ROOT).withZone(ZoneOffset.UTC);

    private record Request(UUID police, DrugTestKind kind, long deadline, String code) {}

    /** Par personne visée : une demande à la fois. Fil du serveur, en mémoire. */
    private static final Map<UUID, Request> PENDING = new HashMap<>();

    /** Ce qu'a donné une demande. */
    public enum Outcome { DONE, ASKED, NOT_POLICE, TOO_FAR, BUSY }

    public static Outcome test(ServerPlayer police, ServerPlayer target, DrugTestKind kind) {
        if (!RoleGate.requirePolice(police)) {
            return Outcome.NOT_POLICE;
        }
        if (police == target || police.level() != target.level() || police.distanceTo(target) > REACH) {
            police.displayClientMessage(Component.translatable(KEY + "too_far"), true);
            return Outcome.TOO_FAR;
        }
        if (Restraint.isCuffed(target)) {
            PENDING.remove(target.getUUID());
            perform(police, target, kind);
            return Outcome.DONE;
        }
        if (PENDING.containsKey(target.getUUID())) {
            police.displayClientMessage(Component.translatable(KEY + "busy", PoliceLog.visibleName(target)), true);
            return Outcome.BUSY;
        }
        String code = Long.toString(ThreadLocalRandom.current().nextLong(1L << 30), 36);
        long deadline = police.server.getTickCount() + PoliceConfig.surrenderSeconds() * 20L;
        PENDING.put(target.getUUID(), new Request(police.getUUID(), kind, deadline, code));
        PoliceLog.gesture(police, target, PoliceAction.DRUG_TEST_ASKED, "dépistage demandé (" + label(kind) + ")");
        target.sendSystemMessage(Component.translatable(KEY + "asked." + kind.key(), police.getDisplayName(),
                        PoliceConfig.surrenderSeconds())
                .append(" ").append(link("accept", "/depistage accepter " + code, ChatFormatting.GREEN))
                .append(" ").append(link("refuse", "/depistage refuser " + code, ChatFormatting.RED)));
        police.displayClientMessage(Component.translatable(KEY + "sent", PoliceLog.visibleName(target)), true);
        return Outcome.ASKED;
    }

    private static Component link(String key, String command, ChatFormatting color) {
        return Component.translatable(KEY + key).withStyle(Style.EMPTY.withColor(color).withUnderlined(true)
                .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, command)));
    }

    private static String label(DrugTestKind kind) {
        return kind == DrugTestKind.BREATH ? "éthylotest" : "test salivaire";
    }

    /** La réponse de la personne visée. Faux si la demande n'existe plus. */
    public static boolean answer(ServerPlayer target, String code, boolean accepted) {
        Request request = PENDING.get(target.getUUID());
        if (request == null || !request.code().equals(code)) {
            target.sendSystemMessage(Component.translatable(KEY + "invalid"));
            return false;
        }
        PENDING.remove(target.getUUID());
        ServerPlayer police = target.server.getPlayerList().getPlayer(request.police());
        if (police == null) {
            target.sendSystemMessage(Component.translatable(KEY + "invalid"));
            return false;
        }
        if (!accepted) {
            refused(police, target, request.kind(), "refus");
        } else if (police.level() != target.level() || police.distanceTo(target) > REACH + 2) {
            // Trop loin au moment de répondre : rien n'est mesuré, et rien n'est reproché.
            police.sendSystemMessage(Component.translatable(KEY + "too_far"));
            target.sendSystemMessage(Component.translatable(KEY + "too_far"));
            return false;
        } else {
            perform(police, target, request.kind());
        }
        return true;
    }

    private static void refused(ServerPlayer police, ServerPlayer target, DrugTestKind kind, String how) {
        PoliceLog.gesture(police, target, PoliceAction.DRUG_TEST_REFUSED,
                "dépistage refusé (" + label(kind) + ", " + how + ")");
        police.sendSystemMessage(Component.translatable(KEY + "refused", PoliceLog.visibleName(target)));
        target.sendSystemMessage(Component.translatable(KEY + "you_refused"));
    }

    private static String result(ServerPlayer target, DrugTestKind kind) {
        if (kind == DrugTestKind.BREATH) {
            return "ivresse : palier " + Intoxication.level(target) + " sur " + IntoxicationRules.MAX_LEVEL;
        }
        boolean dream = Substances.tookWithinHour(target, Substances.DREAM);
        boolean dust = Substances.tookWithinHour(target, Substances.DUST);
        return "herbe-songe : " + (dream ? "positif" : "négatif") + ", poussière d'épave : "
                + (dust ? "positif" : "négatif") + " (dernière heure)";
    }

    private static void perform(ServerPlayer police, ServerPlayer target, DrugTestKind kind) {
        String result = result(target, kind);
        String name = PoliceLog.visibleName(target).getString();
        PoliceLog.gesture(police, target, PoliceAction.DRUG_TEST, label(kind) + " : " + result);
        ItemStack report = report(name, police.getGameProfile().getName(), label(kind), result, EconomyClock.now());
        if (!police.getInventory().add(report)) {
            police.drop(report, false);
        }
        police.sendSystemMessage(Component.translatable(KEY + "result", PoliceLog.visibleName(target), result));
        target.sendSystemMessage(Component.translatable(KEY + "tested", police.getDisplayName()));
    }

    /** Le procès-verbal : un livre écrit, que tout le monde lit et que la police joint au dossier. */
    static ItemStack report(String subject, String officer, String test, String result, long now) {
        ItemStack book = new ItemStack(Items.WRITTEN_BOOK);
        CompoundTag tag = book.getOrCreateTag();
        tag.putString("title", "Procès-verbal");
        tag.putString("author", "Police");
        tag.putBoolean("resolved", true);
        ListTag pages = new ListTag();
        String text = "Procès-verbal de dépistage\n\nPersonne : " + subject + "\nAgent : " + officer + "\nDate : "
                + TIME.format(Instant.ofEpochMilli(now)) + "\nTest : " + test + "\n\nRésultat : " + result;
        pages.add(StringTag.valueOf(Component.Serializer.toJson(Component.literal(text))));
        tag.put("pages", pages);
        book.setHoverName(Component.literal("Procès-verbal : " + subject).withStyle(s -> s.withItalic(false)));
        return book;
    }

    private static void expire(MinecraftServer server) {
        for (Iterator<Map.Entry<UUID, Request>> it = PENDING.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<UUID, Request> entry = it.next();
            if (server.getTickCount() < entry.getValue().deadline()) {
                continue;
            }
            it.remove();
            ServerPlayer target = server.getPlayerList().getPlayer(entry.getKey());
            ServerPlayer police = server.getPlayerList().getPlayer(entry.getValue().police());
            if (target != null && police != null) {
                refused(police, target, entry.getValue().kind(), "sans réponse");
            }
        }
    }

    /** Essais : fait passer le délai de la demande visant ce joueur. */
    public static void expireNow(ServerPlayer target) {
        Request request = PENDING.get(target.getUUID());
        if (request != null) {
            PENDING.put(target.getUUID(), new Request(request.police(), request.kind(), 0, request.code()));
            expire(target.server);
        }
    }

    public static String pendingCode(ServerPlayer target) {
        Request request = PENDING.get(target.getUUID());
        return request == null ? "" : request.code();
    }

    @SubscribeEvent
    public void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase == TickEvent.Phase.END && !PENDING.isEmpty()) {
            expire(event.getServer());
        }
    }

    @SubscribeEvent
    public void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer target)) {
            return;
        }
        Request request = PENDING.remove(target.getUUID());
        ServerPlayer police = request == null ? null : target.server.getPlayerList().getPlayer(request.police());
        if (police != null) {
            refused(police, target, request.kind(), "parti du serveur");
        }
    }

    @SubscribeEvent
    public void onServerStopped(ServerStoppedEvent event) {
        PENDING.clear();
    }

    @SubscribeEvent
    public void onCommands(RegisterCommandsEvent event) {
        var root = Commands.literal("depistage");
        for (boolean accept : new boolean[] {true, false}) {
            root.then(Commands.literal(accept ? "accepter" : "refuser")
                    .then(Commands.argument("code", StringArgumentType.word()).executes(ctx ->
                            answer(ctx.getSource().getPlayerOrException(), StringArgumentType.getString(ctx, "code"),
                                    accept) ? 1 : 0)));
        }
        event.getDispatcher().register(root);
    }
}
