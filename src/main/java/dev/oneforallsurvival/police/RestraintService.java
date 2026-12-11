package dev.oneforallsurvival.police;

import dev.oneforallsurvival.bench.BenchNetwork;
import dev.oneforallsurvival.police.cell.CellService;
import dev.oneforallsurvival.role.RoleGate;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.DoubleSupplier;
import java.util.function.LongSupplier;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.ChatFormatting;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.network.PacketDistributor;

/**
 * Les menottes (lot P1) : poser, demander la reddition, ouvrir (clé, lutte, délai, mort, équipe) et compter le temps.
 *
 * <p>Le délai est un temps <b>connecté</b> : une seconde est ajoutée au compte du menotté chaque fois que le serveur
 * l'échantillonne en ligne (écart plafonné à 60 s, comme {@code RoleTimeTracker}) ; une déconnexion crédite jusqu'à
 * l'instant puis oublie, une reconnexion repart de zéro : rien ne compte hors ligne. Le compte vit avec les menottes dans
 * le playerdata ({@link Restraint}). Le menotté perd 60 % de sa vitesse de marche ; la règle des gestes est
 * {@link PoliceRestraints}. Un geste sur un joueur à terre est toujours refusé ({@link PoliceRestraints#mayAct}).
 *
 * <p>Fil du serveur seulement. L'horloge et le tirage de la lutte sont injectables pour les essais.
 */
public final class RestraintService {

    /** Le résultat d'une tentative de pose. */
    public enum Outcome { DONE, NOT_ALLOWED, TOO_FAR, ALREADY, STANDING, ASKED }

    /** Pourquoi les menottes s'ouvrent. */
    public enum Reason { KEY, STRUGGLE, TIMEOUT, DEATH, STAFF, JAILED }

    private static final String KEY = PoliceRestraints.KEY;
    private static final String SPEED_MODIFIER_ID = "5d1f0e3a-92c4-4b6e-8a71-3c0b94e2f6d8";
    private static final int SAMPLE_PERIOD_TICKS = 20;
    /** Écart compté au plus entre deux échantillons d'un joueur (comme la paie). */
    static final long MAX_GAP_MILLIS = 60_000L;
    private static final String SURRENDER_COMMAND = "/police surrender ";
    /** La clé de touche de lutte (inscrite côté client à la tâche 5) : la phrase du joueur nomme la touche réelle. */
    static final String STRUGGLE_KEY = "key.oneforallsurvival.struggle";

    /** Par joueur menotté : l'instant jusqu'où son temps est compté. */
    private static final Map<UUID, Long> LAST = new HashMap<>();
    /** Les menottés qui maintiennent la touche de lutte : le tic du serveur de la dernière fois qu'ils l'ont dit. */
    private static final Map<UUID, Integer> STRUGGLING = new HashMap<>();
    /** Sans nouvelle depuis plus de tics que cela (2 s), la touche est tenue pour relâchée. */
    public static final int STRUGGLE_TIMEOUT_TICKS = 40;
    private static LongSupplier clock = System::currentTimeMillis;
    private static DoubleSupplier roll = () -> java.util.concurrent.ThreadLocalRandom.current().nextDouble(100.0);
    private static int tickCounter;

    /** La source des menottes que {@link PoliceRestraints} lit : l'état du playerdata. */
    static final PoliceRestraints.Cuffs CUFFS = new PoliceRestraints.Cuffs() {
        @Override
        public boolean isCuffed(Player player) {
            return Restraint.isCuffed(player);
        }

        @Override
        public boolean release(ServerPlayer player) {
            return unlock(player, null, false).isPresent();
        }
    };

    private RestraintService() {}

    // --- Réglages d'essai ------------------------------------------------------------------------------------------

    /** Pour les essais : l'horloge du compte (millisecondes) ; {@code null} rend l'heure réelle. */
    public static void useClock(LongSupplier source) {
        clock = source == null ? System::currentTimeMillis : source;
    }

    /** Pour les essais : le tirage de la lutte, de 0 à 100 ; {@code null} rend le hasard. */
    public static void useRoll(DoubleSupplier source) {
        roll = source == null ? () -> java.util.concurrent.ThreadLocalRandom.current().nextDouble(100.0) : source;
    }

    /** Pour les essais et l'arrêt : oublie les comptes en mémoire et les demandes. */
    public static void reset() {
        LAST.clear();
        STRUGGLING.clear();
        EscortService.reset();
        tickCounter = 0;
        SurrenderRequests.clear();
    }

    // --- Poser -----------------------------------------------------------------------------------------------------

    /**
     * Le policier tient des menottes ({@code hand}) et agit sur {@code target} : un étourdi est menotté aussitôt ; un joueur
     * debout reçoit une demande de reddition ({@code ASKED}) ; rien ne se pose sur un joueur qui ne s'est pas rendu.
     */
    public static Outcome cuff(ServerPlayer police, ServerPlayer target, InteractionHand hand) {
        if (police == target || !RoleGate.requirePolice(police) || PoliceRestraints.level(police) != RestraintRules.Level.FREE
                || !police.getItemInHand(hand).is(PoliceRegistry.HANDCUFFS.get())) {
            return Outcome.NOT_ALLOWED;
        }
        if (!PoliceRestraints.mayAct(police, target)) {
            return Outcome.NOT_ALLOWED;
        }
        Component name = PoliceLog.visibleName(target);
        if (Restraint.isCuffed(target)) {
            police.displayClientMessage(Component.translatable(KEY + "already", name), true);
            return Outcome.ALREADY;
        }
        if (outOfReach(police, target)) {
            police.displayClientMessage(Component.translatable(KEY + "too_far", name), true);
            return Outcome.TOO_FAR;
        }
        if (StunEffect.isStunned(target)) {
            put(police, target, police.getItemInHand(hand), "étourdi");
            return Outcome.DONE;
        }
        ask(police, target);
        return Outcome.ASKED;
    }

    private static void ask(ServerPlayer police, ServerPlayer target) {
        String code = SurrenderRequests.ask(police, target, police.server.overworld().getGameTime());
        PoliceLog.gesture(police, target, PoliceAction.SURRENDER_ASKED, "demande de reddition");
        MutableComponent link = Component.translatable(KEY + "surrender_link").withStyle(Style.EMPTY
                .withColor(ChatFormatting.GREEN).withUnderlined(true)
                .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, SURRENDER_COMMAND + code))
                .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT,
                        Component.translatable(KEY + "surrender_hover", police.getDisplayName()))));
        target.sendSystemMessage(Component.translatable(KEY + "surrender_asked", police.getDisplayName(),
                PoliceConfig.surrenderSeconds()).append(" ").append(link));
        police.displayClientMessage(Component.translatable(KEY + "surrender_sent", PoliceLog.visibleName(target)), true);
    }

    /**
     * La cible accepte la demande de code {@code code}. Menottée aussitôt si le policier est encore à portée avec des
     * menottes ; sinon rien ne se pose. Vrai si les menottes sont posées.
     */
    public static boolean surrender(ServerPlayer target, String code) {
        long tick = target.server.overworld().getGameTime();
        Optional<UUID> id = SurrenderRequests.accept(target, code.toLowerCase(java.util.Locale.ROOT), tick);
        if (id.isEmpty()) {
            target.sendSystemMessage(Component.translatable(KEY + "surrender_invalid"));
            return false;
        }
        ServerPlayer police = target.server.getPlayerList().getPlayer(id.get());
        if (police == null || !RoleGate.canDoPoliceWork(police) || PoliceRestraints.level(police) != RestraintRules.Level.FREE
                || Restraint.isCuffed(target) || !PoliceRestraints.mayAct(police, target)) {
            target.sendSystemMessage(Component.translatable(KEY + "surrender_invalid"));
            return false;
        }
        if (outOfReach(police, target)) {
            target.sendSystemMessage(Component.translatable(KEY + "surrender_far", police.getDisplayName()));
            return false;
        }
        ItemStack cuffs = findCuffs(police);
        if (cuffs.isEmpty()) {
            target.sendSystemMessage(Component.translatable(KEY + "surrender_no_cuffs", police.getDisplayName()));
            return false;
        }
        PoliceLog.gesture(police, target, PoliceAction.SURRENDERED, "reddition acceptée");
        put(police, target, cuffs, "reddition");
        return true;
    }

    /** Plus loin que la portée, ou dans une autre dimension : la distance seule ne compare pas les mondes. */
    private static boolean outOfReach(ServerPlayer police, ServerPlayer target) {
        return police.level() != target.level() || police.distanceTo(target) > PoliceConfig.actionReach();
    }

    private static ItemStack findCuffs(ServerPlayer police) {
        for (InteractionHand hand : InteractionHand.values()) {
            if (police.getItemInHand(hand).is(PoliceRegistry.HANDCUFFS.get())) {
                return police.getItemInHand(hand);
            }
        }
        for (ItemStack stack : police.getInventory().items) {
            if (stack.is(PoliceRegistry.HANDCUFFS.get())) {
                return stack;
            }
        }
        return ItemStack.EMPTY;
    }

    /** Pose : prend un exemplaire de la pile du policier, écrit l'état, la lenteur, le journal, les messages. */
    private static void put(ServerPlayer police, ServerPlayer target, ItemStack source, String how) {
        ItemStack cuffs = source.copy();
        cuffs.setCount(1);
        source.shrink(1);
        Restraint.write(target, new Restraint(police.getUUID(), police.getGameProfile().getName(), 0L, cuffs,
                dev.oneforallsurvival.economy.EconomyClock.now()));
        LAST.put(target.getUUID(), clock.getAsLong());
        target.setSprinting(false);
        syncSpeed(target);
        sync(target);
        // La ligne du casier ne montre que ce détail : il dit le geste, puis ce qui l'a permis.
        PoliceLog.gesture(police, target, PoliceAction.CUFF, "menotté (" + how + ")");
        target.sendSystemMessage(Component.translatable(KEY + "cuffed_you", police.getDisplayName(),
                Component.keybind(STRUGGLE_KEY)));
        police.sendSystemMessage(Component.translatable(KEY + "cuffed_other", PoliceLog.visibleName(target)));
    }

    // --- Ouvrir ----------------------------------------------------------------------------------------------------

    /**
     * Ouvre les menottes de {@code target}. {@code by} : qui les ouvre (le porteur de la clé, l'équipe), sinon personne
     * (lutte, délai, mort). À la clé, les menottes vont à celui qui tient la clé ; autrement elles tombent aux pieds du
     * joueur. Une ligne au journal et au casier, un avis aux personnes connectées. Faux si rien n'était posé.
     */
    public static boolean release(ServerPlayer target, Reason reason, ServerPlayer by) {
        Optional<Restraint> was = unlock(target, reason == Reason.KEY || reason == Reason.JAILED ? by : null, true);
        if (was.isEmpty()) {
            return false;
        }
        // L'incarcération parle et s'écrit d'elle-même (CellService).
        if (reason == Reason.JAILED) {
            return true;
        }
        PoliceAction action = switch (reason) {
            case KEY -> PoliceAction.UNCUFF_KEY;
            case STRUGGLE -> PoliceAction.UNCUFF_STRUGGLE;
            case TIMEOUT -> PoliceAction.UNCUFF_TIMEOUT;
            case DEATH -> PoliceAction.UNCUFF_DEATH;
            case STAFF -> PoliceAction.UNCUFF_STAFF;
            case JAILED -> PoliceAction.JAIL;
        };
        ServerPlayer author = by != null ? by : target;
        PoliceLog.gesture(author, target, action, switch (reason) {
            case KEY -> "menottes ouvertes à la clé";
            case STRUGGLE -> "menottes ouvertes en se débattant";
            case TIMEOUT -> "menottes ouvertes au délai";
            case DEATH -> "menottes ouvertes par la mort";
            case STAFF -> "menottes ouvertes par l'équipe";
            case JAILED -> "menottes ouvertes à l'incarcération";
        });
        if (reason != Reason.DEATH) {
            target.sendSystemMessage(Component.translatable(KEY + "released_" + reason.name().toLowerCase(java.util.Locale.ROOT)));
        }
        Component name = PoliceLog.visibleName(target);
        ServerPlayer cuffedBy = target.server.getPlayerList().getPlayer(was.get().by());
        if (cuffedBy != null && cuffedBy != target) {
            cuffedBy.sendSystemMessage(Component.translatable(KEY + "released_other", name));
        }
        if (by != null && by != target && by != cuffedBy) {
            by.sendSystemMessage(Component.translatable(KEY + "released_other", name));
        }
        return true;
    }

    /**
     * Retire l'état et la lenteur, et rend les menottes : à {@code holder} (clé) dans son inventaire, sinon aux pieds du
     * joueur. Sans journal. Rend l'état retiré. {@code announce} : faux pour la libération à terre, qui parle d'elle-même.
     */
    private static Optional<Restraint> unlock(ServerPlayer target, ServerPlayer holder, boolean announce) {
        Optional<Restraint> was = Restraint.read(target);
        if (was.isEmpty()) {
            return was;
        }
        Restraint.write(target, null);
        LAST.remove(target.getUUID());
        STRUGGLING.remove(target.getUUID());
        syncSpeed(target);
        EscortService.released(target);
        sync(target);
        ItemStack cuffs = was.get().cuffs().copy();
        if (!cuffs.isEmpty()) {
            if (holder != null && holder.getInventory().add(cuffs)) {
                return was;
            }
            (holder != null && !cuffs.isEmpty() ? holder : target).spawnAtLocation(cuffs);
        }
        return was;
    }

    // --- Lutte -----------------------------------------------------------------------------------------------------

    /**
     * La touche « se débattre » est maintenue ({@code true}) ou relâchée ; sans effet sur un joueur libre. Maintenue, elle
     * doit être redite : sans nouvelle depuis plus de {@link #STRUGGLE_TIMEOUT_TICKS} tics elle est tenue pour relâchée
     * (un client figé, ou dont le relâchement s'est perdu, ne se débat pas pour toujours).
     */
    public static void struggle(ServerPlayer player, boolean holding) {
        if (holding && Restraint.isCuffed(player)) {
            STRUGGLING.put(player.getUUID(), player.server.getTickCount());
        } else {
            STRUGGLING.remove(player.getUUID());
        }
    }

    public static boolean isStruggling(ServerPlayer player) {
        Integer said = STRUGGLING.get(player.getUUID());
        if (said == null) {
            return false;
        }
        if (player.server.getTickCount() - said > STRUGGLE_TIMEOUT_TICKS) {
            STRUGGLING.remove(player.getUUID());
            return false;
        }
        return true;
    }

    // --- Ce que le client apprend ----------------------------------------------------------------------------------

    /** Envoie au joueur son état de contrainte (bandeau, sprint, écrans) : à la pose, à l'ouverture, à la connexion. */
    public static void sync(ServerPlayer player) {
        RestraintStatePacket state = Restraint.read(player)
                .map(r -> new RestraintStatePacket(true, r.connectedMillis(),
                        EscortService.escortOfCuffed(player.getUUID())))
                .orElseGet(RestraintStatePacket::free);
        BenchNetwork.CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), state);
    }

    // --- Temps connecté --------------------------------------------------------------------------------------------

    /** Toutes les 20 tics du serveur : un échantillon à l'heure de l'horloge. */
    public static void tick(MinecraftServer server) {
        if (++tickCounter < SAMPLE_PERIOD_TICKS) {
            return;
        }
        tickCounter = 0;
        sample(server, clock.getAsLong());
    }

    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase == TickEvent.Phase.END) {
            tick(event.getServer());
        }
    }

    /**
     * Crédite chaque menotté connecté jusqu'à {@code now}, puis ouvre ceux dont le délai est atteint et ceux qui se
     * débattent avec succès. Une horloge qui recule ne compte rien.
     */
    public static void sample(MinecraftServer server, long now) {
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            if (!Restraint.isCuffed(player)) {
                continue;
            }
            Restraint restraint = Restraint.read(player).orElse(null);
            if (restraint == null) {
                continue;
            }
            Long last = LAST.get(player.getUUID());
            // En cellule le délai est suspendu : les menottes d'un détenu ne s'ouvrent pas d'elles-mêmes.
            long gap = last == null || CellService.isJailed(player) ? 0L
                    : Math.min(Math.max(0L, now - last), MAX_GAP_MILLIS);
            LAST.put(player.getUUID(), now);
            long connected = restraint.connectedMillis() + gap;
            syncSpeed(player);
            if (RestraintRules.timedOut(connected, PoliceConfig.handcuffTimeoutMinutes())) {
                Restraint.write(player, restraint.withConnectedMillis(connected));
                release(player, Reason.TIMEOUT, null);
            } else if (isStruggling(player)
                    && RestraintRules.struggles(roll.getAsDouble(), RestraintRules.strugglePercent(connected))) {
                Restraint.write(player, restraint.withConnectedMillis(connected));
                release(player, Reason.STRUGGLE, null);
            } else if (gap > 0L) {
                Restraint.write(player, restraint.withConnectedMillis(connected));
            }
        }
    }

    /** Connexion : le compte repart de maintenant (rien hors ligne) et la lenteur se remet. */
    public static void onLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            loggedIn(player);
        }
    }

    static void loggedIn(ServerPlayer player) {
        if (Restraint.isCuffed(player)) {
            LAST.put(player.getUUID(), clock.getAsLong());
            sync(player);
        }
        syncSpeed(player);
    }

    /** Déconnexion : crédite jusqu'à l'instant, puis oublie. Les menottes restent (playerdata), le compte est figé. */
    public static void onLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            loggedOut(player);
        }
        SurrenderRequests.forget(event.getEntity().getUUID());
    }

    static void loggedOut(ServerPlayer player) {
        Restraint.read(player).ifPresent(restraint -> {
            Long last = LAST.get(player.getUUID());
            if (last != null && !CellService.isJailed(player)) {
                long gap = Math.min(Math.max(0L, clock.getAsLong() - last), MAX_GAP_MILLIS);
                Restraint.write(player, restraint.withConnectedMillis(restraint.connectedMillis() + gap));
            }
        });
        LAST.remove(player.getUUID());
        STRUGGLING.remove(player.getUUID());
    }

    /** La mort libère : réapparaître menotté au lit serait une prison sans cellule. */
    public static void onDeath(LivingDeathEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && Restraint.isCuffed(player)) {
            release(player, Reason.DEATH, null);
        }
    }

    public static void onServerStopped(ServerStoppedEvent event) {
        reset();
    }

    // --- Lenteur ---------------------------------------------------------------------------------------------------

    /** Pose ou retire le modificateur de vitesse du menotté selon son état (transitoire : refait à chaque connexion). */
    static void syncSpeed(ServerPlayer player) {
        AttributeInstance speed = player.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed == null) {
            return;
        }
        UUID id = UUID.fromString(SPEED_MODIFIER_ID);
        boolean has = speed.getModifier(id) != null;
        boolean cuffed = Restraint.isCuffed(player);
        if (cuffed && !has) {
            speed.addTransientModifier(new AttributeModifier(id, "oneforallsurvival.cuffed",
                    -RestraintRules.CUFFED_SLOWNESS, AttributeModifier.Operation.MULTIPLY_TOTAL));
        } else if (!cuffed && has) {
            speed.removeModifier(id);
        }
    }
}
