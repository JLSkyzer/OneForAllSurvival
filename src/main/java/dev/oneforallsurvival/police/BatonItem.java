package dev.oneforallsurvival.police;

import dev.oneforallsurvival.OneForAllSurvival;
import dev.oneforallsurvival.role.RoleGate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.IntSupplier;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraftforge.event.entity.player.AttackEntityEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.fml.ModList;

/**
 * La matraque : dans les mains d'un policier (ou de l'équipe), un coup retire {@code batonDamage} points sans jamais
 * descendre sous {@code batonSafeHealth} (sous First Aid : tête et torse gardent un point, et le coup ne touche que la
 * tête et les bras, voir {@code firstaid/damage_distributions/police_baton.json}), et peut étourdir : 25 % au premier
 * coup, plus 25 % par coup reçu de la même matraque dans les 10 s, au plus 90 %. Sur un mob : de la lenteur seule. Dans
 * d'autres mains, un simple bâton (le coup vanilla à 1 point, sans étourdir). Jamais d'effet sur un joueur à terre
 * ({@link PoliceRestraints#mayAct}).
 *
 * <p>Le coup passe par {@link AttackEntityEvent} : annulé, le coup vanilla n'a pas lieu et la barre d'attaque n'est pas
 * rechargée (fait F2 du lot P1), la matraque la recharge elle-même. Le tirage est injectable pour les essais.
 */
public final class BatonItem extends Item {

    /** Le type de dégâts du coup ({@code data/oneforallsurvival/damage_type/police_baton.json}). */
    public static final ResourceKey<DamageType> DAMAGE_TYPE = ResourceKey.create(Registries.DAMAGE_TYPE,
            new ResourceLocation(OneForAllSurvival.MODID, "police_baton"));

    /** Lenteur d'un mob frappé : niveau 4, pendant la durée de l'étourdissement. */
    private static final int MOB_SLOWNESS_AMPLIFIER = 3;
    private static final int COMBO_PRUNE_SIZE = 64;

    private static final RandomSource RANDOM = RandomSource.create();
    private static IntSupplier roll = () -> RANDOM.nextInt(100);
    /** Coups reçus (en tics du monde) par couple {tireur, cible} : la fenêtre du combo. */
    private static final Map<String, List<Long>> HITS = new HashMap<>();

    public BatonItem(Properties properties) {
        super(properties);
    }

    /** Pour les essais : le tirage de 0 à 99 ; {@code null} rend le hasard. */
    public static void useRoll(IntSupplier source) {
        roll = source == null ? () -> RANDOM.nextInt(100) : source;
    }

    /** Pour les essais : oublie les coups récents. */
    public static void forgetHits() {
        HITS.clear();
    }

    public static void onAttackEntity(AttackEntityEvent event) {
        if (event.getEntity() instanceof ServerPlayer attacker && event.getTarget() instanceof LivingEntity target
                && attacker.getMainHandItem().is(PoliceRegistry.POLICE_BATON.get())
                && RoleGate.canDoPoliceWork(attacker) && hit(attacker, target)) {
            event.setCanceled(true);
        }
    }

    public static void onLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        String prefix = event.getEntity().getUUID() + ">";
        HITS.keySet().removeIf(key -> key.startsWith(prefix) || key.endsWith(">" + event.getEntity().getUUID()));
    }

    /**
     * Le coup d'un policier. Vrai si la matraque l'a pris en charge (le coup vanilla est alors annulé), faux si le coup
     * vanilla doit se jouer (une cible que le serveur ne laisse pas frapper : combat entre joueurs refusé).
     */
    public static boolean hit(ServerPlayer attacker, LivingEntity target) {
        if (!target.isAlive() || !target.isAttackable()) {
            return false;
        }
        if (target instanceof ServerPlayer victim) {
            if (!attacker.canHarmPlayer(victim)) {
                return false;
            }
            if (!PoliceRestraints.mayAct(attacker, victim)) {
                return true;
            }
        }
        attacker.resetAttackStrengthTicker();
        float amount = PoliceConfig.batonDamage();
        float safe = PoliceConfig.batonSafeHealth();
        float damage = BatonRules.damageFor(target.getHealth(), amount, safe);
        if (target instanceof Player player && ModList.get().isLoaded("firstaid")) {
            // First Aid tue à tête ou torse nul, quelle que soit la vie totale : ces membres gardent un point.
            damage = BatonRules.damageForLimbs(target.getHealth(), BatonFirstAid.weakestCriticalLimb(player), amount,
                    safe, BatonFirstAid.LIMB_MARGIN);
        }
        DamageSource source = new DamageSource(attacker.serverLevel().registryAccess()
                .registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(DAMAGE_TYPE), attacker);
        boolean hurt = damage > 0 ? target.hurt(source, damage) : lands(target, source);
        attacker.serverLevel().playSound(null, target.getX(), target.getY(), target.getZ(),
                SoundEvents.PLAYER_ATTACK_STRONG, SoundSource.PLAYERS, 1.0f, 1.0f);
        if (!hurt || !target.isAlive()) {
            return true; // protégé (intouchable) ou déjà frappé à l'instant : rien d'autre
        }
        int percent = BatonRules.stunPercent(recentHits(attacker, target));
        if (!BatonRules.stuns(roll.getAsInt(), percent)) {
            return true;
        }
        int ticks = PoliceConfig.stunSeconds() * 20;
        if (target instanceof ServerPlayer victim) {
            StunEffect.apply(victim, ticks);
            PoliceJournal.record(attacker, victim, PoliceAction.STUN, "matraque, chance " + percent + " %");
        } else {
            target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, ticks, MOB_SLOWNESS_AMPLIFIER));
        }
        return true;
    }

    /**
     * Au plancher, le coup ne retire plus rien mais porte : il peut étourdir (le plancher protège la vie, pas
     * l'arrestation). Faux sur une cible intouchable ou frappée depuis moins d'une demi-seconde, comme un coup qui blesse.
     */
    private static boolean lands(LivingEntity target, DamageSource source) {
        if (target.isInvulnerableTo(source) || target.invulnerableTime > 10
                || target instanceof Player player && player.getAbilities().invulnerable) {
            return false;
        }
        target.invulnerableTime = 20;
        return true;
    }

    /** Les coups déjà reçus de cette matraque dans la fenêtre, avant celui-ci ; note ce coup. */
    private static int recentHits(ServerPlayer attacker, LivingEntity target) {
        long now = attacker.serverLevel().getGameTime();
        long window = PoliceConfig.batonComboSeconds() * 20L;
        if (HITS.size() > COMBO_PRUNE_SIZE) {
            HITS.values().removeIf(times -> BatonRules.recentHits(toArray(times), now, window) == 0);
        }
        List<Long> times = HITS.computeIfAbsent(attacker.getUUID() + ">" + target.getUUID(), k -> new ArrayList<>());
        times.removeIf(time -> now - time > window || time > now);
        int before = BatonRules.recentHits(toArray(times), now, window);
        times.add(now);
        return before;
    }

    private static long[] toArray(List<Long> times) {
        long[] out = new long[times.size()];
        for (int i = 0; i < out.length; i++) {
            out[i] = times.get(i);
        }
        return out;
    }
}
