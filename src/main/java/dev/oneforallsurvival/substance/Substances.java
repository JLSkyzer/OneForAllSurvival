package dev.oneforallsurvival.substance;

import dev.oneforallsurvival.economy.EconomyClock;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.player.Player;

/**
 * Les drogues au serveur (features 134 et 135) et la trace que lit le dépistage (137). Ce qui doit survivre à une
 * reconnexion est dans les données persistantes du joueur : la descente à venir, le gâteau pas encore monté, et l'heure
 * de la dernière prise. Rien n'est gardé au-delà d'une heure.
 */
public final class Substances {

    private static final String ROOT = "oneforallsurvival_substances";
    private static final String NEXT_CRASH = "nextCrash";
    private static final String CRASH_LENGTH = "crashLength";
    private static final String CAKE_DELAY = "cakeDelay";
    private static final String CAKE_TICKS = "cakeTicks";
    public static final String DREAM = "dream";
    public static final String DUST = "dust";
    /** Fenêtre du test salivaire. */
    public static final long HOUR_MILLIS = 3_600_000L;

    public static final int ROLL_TICKS = 3600;
    public static final int DREAM_MAX_TICKS = 12_000;
    private static final int CAKE_DELAY_TICKS = 1200;

    private static boolean legitimate;

    private Substances() {}

    static CompoundTag data(Player player) {
        CompoundTag persisted = player.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG);
        player.getPersistentData().put(Player.PERSISTED_NBT_TAG, persisted);
        CompoundTag tag = persisted.getCompound(ROOT);
        persisted.put(ROOT, tag);
        return tag;
    }

    /** Note la prise : le seul souvenir que garde le serveur. */
    public static void note(ServerPlayer player, String substance) {
        data(player).putLong(substance, EconomyClock.now());
    }

    public static boolean tookWithinHour(ServerPlayer player, String substance) {
        CompoundTag tag = data(player);
        if (!tag.contains(substance)) {
            return false;
        }
        long age = EconomyClock.now() - tag.getLong(substance);
        if (age > HOUR_MILLIS) {
            tag.remove(substance);
            return false;
        }
        return true;
    }

    // --- Herbe-songe ---------------------------------------------------------------------------------------------

    /** Ajoute de l'effet, jusqu'à dix minutes au plus. */
    public static void dream(ServerPlayer player, int ticks) {
        MobEffectInstance current = player.getEffect(SubstanceRegistry.DREAM.get());
        int total = Math.min(DREAM_MAX_TICKS, (current == null ? 0 : current.getDuration()) + ticks);
        player.addEffect(new MobEffectInstance(SubstanceRegistry.DREAM.get(), total, 0, false, false, true));
        note(player, DREAM);
    }

    /** Le gâteau : l'effet arrive après une minute et dure deux fois plus longtemps. */
    public static void eatCake(ServerPlayer player) {
        CompoundTag tag = data(player);
        if (tag.getInt(CAKE_DELAY) <= 0) {
            tag.putInt(CAKE_DELAY, CAKE_DELAY_TICKS);
        }
        tag.putInt(CAKE_TICKS, tag.getInt(CAKE_TICKS) + 2 * ROLL_TICKS);
        note(player, DREAM);
    }

    // --- Poussière d'épave ---------------------------------------------------------------------------------------

    public static boolean rushing(ServerPlayer player) {
        return player.hasEffect(SubstanceRegistry.DUST_RUSH.get());
    }

    public static boolean crashing(ServerPlayer player) {
        return player.hasEffect(SubstanceRegistry.DUST_CRASH.get());
    }

    public static void sniff(ServerPlayer player) {
        CompoundTag tag = data(player);
        note(player, DUST);
        DustRules.Dose dose = DustRules.dose(rushing(player), crashing(player), tag.getInt(CRASH_LENGTH));
        if (!dose.starts()) {
            return;
        }
        remove(player, SubstanceRegistry.DUST_CRASH.get());
        tag.putInt(NEXT_CRASH, dose.nextCrash());
        player.addEffect(new MobEffectInstance(SubstanceRegistry.DUST_RUSH.get(), DustRules.RUSH_TICKS, 0, false,
                false, true));
    }

    /** Charbon actif (138) : dégrise, coupe la montée et la descente, arrête l'herbe-songe. Vrai s'il a agi. */
    public static boolean detox(ServerPlayer player) {
        CompoundTag tag = data(player);
        boolean acted = Intoxication.level(player) > 0 || crashing(player) || rushing(player)
                || player.hasEffect(SubstanceRegistry.DREAM.get()) || tag.getInt(CAKE_TICKS) > 0;
        Intoxication.set(player, 0);
        tag.remove(NEXT_CRASH);
        tag.remove(CRASH_LENGTH);
        tag.remove(CAKE_DELAY);
        tag.remove(CAKE_TICKS);
        remove(player, SubstanceRegistry.DUST_RUSH.get());
        remove(player, SubstanceRegistry.DUST_CRASH.get());
        remove(player, SubstanceRegistry.DREAM.get());
        return acted;
    }

    static void tick(ServerPlayer player) {
        CompoundTag tag = data(player);
        int delay = tag.getInt(CAKE_DELAY);
        if (delay > 0) {
            tag.putInt(CAKE_DELAY, delay - 1);
            if (delay == 1) {
                dream(player, tag.getInt(CAKE_TICKS));
                tag.remove(CAKE_TICKS);
            }
        }
        int next = tag.getInt(NEXT_CRASH);
        if (next > 0 && !rushing(player)) {
            tag.remove(NEXT_CRASH);
            tag.putInt(CRASH_LENGTH, next);
            player.addEffect(new MobEffectInstance(SubstanceRegistry.DUST_CRASH.get(), next, 0, false, false, true));
        }
        // La montée : la faim ne descend pas.
        if (rushing(player)) {
            player.getFoodData().setExhaustion(0.0F);
        }
    }

    /** La mort efface tout ce qui court (les effets partent avec le corps), pas la trace du dépistage. */
    static void forgetCourse(Player player) {
        CompoundTag tag = data(player);
        tag.remove(NEXT_CRASH);
        tag.remove(CRASH_LENGTH);
        tag.remove(CAKE_DELAY);
        tag.remove(CAKE_TICKS);
    }

    // --- Garde : ni /effect clear ni un autre mod ne retirent la montée ou la descente ---------------------------

    static boolean remove(ServerPlayer player, MobEffect effect) {
        boolean before = legitimate;
        legitimate = true;
        try {
            return player.removeEffect(effect);
        } finally {
            legitimate = before;
        }
    }

    static boolean guarded(MobEffect effect) {
        return !legitimate && (effect == SubstanceRegistry.DUST_RUSH.get()
                || effect == SubstanceRegistry.DUST_CRASH.get());
    }
}
