package dev.oneforallsurvival.police;

import dev.oneforallsurvival.OneForAllSurvival;
import dev.oneforallsurvival.machine.ItemBattery;
import dev.oneforallsurvival.medical.DownedService;
import dev.oneforallsurvival.role.RoleGate;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.capabilities.ICapabilityProvider;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.entity.living.LivingKnockBackEvent;
import net.minecraftforge.fml.ModList;
import org.joml.Vector3f;

/**
 * Le taser bricolé : une batterie, un tir au regard à courte portée qui étourdit et fait à peine mal. Réservé à la
 * police (et à l'équipe). Tout tir qui part consomme sa charge et lance le délai du tireur, touché ou manqué ; un refus
 * (pas la police, à terre, cible à terre, recharge, batterie vide) ne coûte rien. Le tir s'arrête au premier bloc qui a
 * une forme de collision : jamais au travers d'un mur ni de barreaux. Le dégât va au torse sous First Aid
 * ({@code firstaid/damage_distributions/police_taser.json}) et ne descend jamais sous le plancher de la matraque : le
 * taser ne met personne à terre. Accroupi, un clic droit sur une source le recharge.
 */
public final class TaserItem extends Item {

    /** Ce qu'un tir a donné. */
    public enum Shot {
        /** Parti et arrivé sur quelqu'un ou sur une créature. */
        HIT,
        /** Parti dans le vide ou dans un bloc : payé quand même. */
        MISS,
        /** Batterie insuffisante : rien. */
        EMPTY,
        /** Trop tôt après le tir précédent : rien. */
        COOLING,
        /** Pas la police, tireur à terre ou cible à terre : rien. */
        NOT_ALLOWED
    }

    /** Le type de dégâts du tir ({@code data/oneforallsurvival/damage_type/police_taser.json}). */
    public static final ResourceKey<DamageType> DAMAGE_TYPE = ResourceKey.create(Registries.DAMAGE_TYPE,
            new ResourceLocation(OneForAllSurvival.MODID, "police_taser"));

    /** Lenteur d'une créature touchée : niveau 4, comme sous la matraque. */
    private static final int MOB_SLOWNESS_AMPLIFIER = 3;
    private static final int BAR_COLOR = 0xF2C318;
    private static final double SPARK_STEP = 0.4;
    private static final String MESSAGE_PREFIX = "message.oneforallsurvival.taser";

    /** La cible du tir en cours : une décharge n'a pas d'élan, elle ne repousse personne. */
    private static LivingEntity shocked;

    public TaserItem(Properties properties) {
        super(properties);
    }

    private static int stored(ItemStack stack) {
        return ItemBattery.stored(stack, PoliceConfig.taserCapacity());
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!(player instanceof ServerPlayer shooter)) {
            return InteractionResultHolder.consume(stack);
        }
        Shot shot = fire(shooter, stack);
        return shot == Shot.HIT || shot == Shot.MISS ? InteractionResultHolder.consume(stack)
                : InteractionResultHolder.fail(stack);
    }

    /** Un tir de ce taser par ce joueur, au regard. Tout se décide ici, côté serveur. */
    public static Shot fire(ServerPlayer shooter, ItemStack stack) {
        if (shooter instanceof FakePlayer || !RoleGate.requirePolice(shooter) || DownedService.isDowned(shooter)) {
            return Shot.NOT_ALLOWED;
        }
        Item taser = stack.getItem();
        if (shooter.getCooldowns().isOnCooldown(taser)) {
            return Shot.COOLING;
        }
        int cost = PoliceConfig.taserShotCost();
        if (!TaserRules.canFire(stored(stack), cost)) {
            shooter.displayClientMessage(Component.translatable(MESSAGE_PREFIX + ".empty"), true);
            return Shot.EMPTY;
        }
        ServerLevel level = shooter.serverLevel();
        Vec3 eye = shooter.getEyePosition();
        Vec3 end = eye.add(shooter.getViewVector(1.0F).scale(PoliceConfig.taserRange()));
        BlockHitResult wall = level.clip(new ClipContext(eye, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE,
                shooter));
        if (wall.getType() != HitResult.Type.MISS) {
            end = wall.getLocation();
        }
        EntityHitResult found = ProjectileUtil.getEntityHitResult(shooter, eye, end,
                new AABB(eye, end).inflate(1.0), e -> e instanceof LivingEntity && e.isAlive() && !e.isSpectator()
                        && e.isPickable(), eye.distanceToSqr(end));
        LivingEntity target = found == null ? null : (LivingEntity) found.getEntity();
        if (target instanceof ServerPlayer victim && !PoliceRestraints.mayAct(shooter, victim)) {
            return Shot.NOT_ALLOWED;
        }
        ItemBattery.spend(stack, cost, PoliceConfig.taserCapacity());
        shooter.getCooldowns().addCooldown(taser, PoliceConfig.taserCooldownSeconds() * 20);
        trail(level, eye, found == null ? end : found.getLocation());
        // Combat entre joueurs coupé (serveur ou même équipe sans tir ami) : le tir part et ne fait rien.
        if (target == null || target instanceof ServerPlayer victim && !shooter.canHarmPlayer(victim)
                || !shock(shooter, target)) {
            PoliceLog.gesture(shooter, null, PoliceAction.TASE, "taser, manqué");
            return Shot.MISS;
        }
        if (target instanceof ServerPlayer victim) {
            StunEffect.apply(victim, PoliceConfig.taserStunSeconds() * 20);
            PoliceLog.gesture(shooter, victim, PoliceAction.TASE, "taser");
            shooter.displayClientMessage(Component.translatable(MESSAGE_PREFIX + ".hit",
                    PoliceLog.visibleName(victim)), true);
            victim.displayClientMessage(Component.translatable(MESSAGE_PREFIX + ".tased"), true);
        } else {
            target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, PoliceConfig.taserStunSeconds() * 20,
                    MOB_SLOWNESS_AMPLIFIER));
            PoliceLog.gesture(shooter, null, PoliceAction.TASE,
                    "taser sur " + net.minecraftforge.registries.ForgeRegistries.ENTITY_TYPES.getKey(target.getType()));
        }
        return Shot.HIT;
    }

    /** La décharge : le dégât, borné au plancher. Faux sur une cible intouchable ou dont le coup est refusé. */
    private static boolean shock(ServerPlayer shooter, LivingEntity target) {
        DamageSource source = new DamageSource(shooter.serverLevel().registryAccess()
                .registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(DAMAGE_TYPE), shooter);
        if (target.isInvulnerableTo(source) || target instanceof Player player && player.getAbilities().invulnerable) {
            return false;
        }
        float amount = PoliceConfig.taserDamage();
        float safe = PoliceConfig.batonSafeHealth();
        float damage = BatonRules.damageFor(target.getHealth(), amount, safe);
        if (target instanceof Player player && ModList.get().isLoaded("firstaid")) {
            damage = BatonRules.damageForLimbs(target.getHealth(), BatonFirstAid.weakestCriticalLimb(player), amount,
                    safe, BatonFirstAid.LIMB_MARGIN);
        }
        // Au plancher, la décharge ne retire rien mais étourdit : le plancher protège la vie, pas l'arrestation. Un
        // refus dans la demi-seconde qui suit un autre coup n'est pas une protection.
        if (damage <= 0) {
            return true;
        }
        // Sans recul : la cible resterait hors de portée des menottes, ou sortirait d'une cellule.
        shocked = target;
        try {
            return target.hurt(source, damage) || target.invulnerableTime > 10;
        } finally {
            shocked = null;
        }
    }

    public static void onKnockBack(LivingKnockBackEvent event) {
        if (event.getEntity() == shocked) {
            event.setCanceled(true);
        }
    }

    private static final DustParticleOptions WIRE = new DustParticleOptions(new Vector3f(0.86F, 0.52F, 0.24F), 0.45F);
    private static final double WIRE_STEP = 0.2;
    /** Écart de chaque fil au regard, en blocs : les deux électrodes. */
    private static final double WIRE_GAP = 0.07;

    /** Les deux fils de cuivre qui partent vers la cible, les étincelles qui les parcourent et le claquement. */
    private static void trail(ServerLevel level, Vec3 from, Vec3 to) {
        Vec3 path = to.subtract(from);
        double length = path.length();
        Vec3 step = length < 1e-6 ? Vec3.ZERO : path.scale(1.0 / length);
        Vec3 side = step.cross(new Vec3(0, 1, 0));
        side = side.lengthSqr() < 1e-6 ? new Vec3(WIRE_GAP, 0, 0) : side.normalize().scale(WIRE_GAP);
        for (double at = 0.8; at < length; at += WIRE_STEP) {
            // Un fil mou : il pend un peu au milieu.
            Vec3 point = from.add(step.scale(at)).add(0, -0.2 - 0.12 * Math.sin(Math.PI * at / length), 0);
            for (Vec3 wire : new Vec3[] {point.add(side), point.subtract(side)}) {
                level.sendParticles(WIRE, wire.x, wire.y, wire.z, 1, 0.0, 0.0, 0.0, 0.0);
            }
        }
        for (double at = 0.8; at < length; at += SPARK_STEP) {
            Vec3 point = from.add(step.scale(at));
            level.sendParticles(ParticleTypes.ELECTRIC_SPARK, point.x, point.y - 0.15, point.z, 1, 0.02, 0.02, 0.02,
                    0.0);
        }
        level.sendParticles(ParticleTypes.ELECTRIC_SPARK, to.x, to.y, to.z, 12, 0.15, 0.15, 0.15, 0.2);
        level.playSound(null, from.x, from.y, from.z, SoundEvents.REDSTONE_TORCH_BURNOUT, SoundSource.PLAYERS, 1.0f,
                1.8f);
        level.playSound(null, to.x, to.y, to.z, SoundEvents.FLINTANDSTEEL_USE, SoundSource.PLAYERS, 1.0f, 1.6f);
    }

    // --- La batterie --------------------------------------------------------------------------------------------

    @Override
    public InteractionResult onItemUseFirst(ItemStack stack, UseOnContext context) {
        return ItemBattery.useOnSource(stack, context, PoliceConfig.taserCapacity(), MESSAGE_PREFIX);
    }

    @Override
    public ICapabilityProvider initCapabilities(ItemStack stack, @Nullable CompoundTag nbt) {
        return new ItemBattery.Provider(stack, PoliceConfig::taserCapacity);
    }

    @Override
    public boolean shouldCauseReequipAnimation(ItemStack oldStack, ItemStack newStack, boolean slotChanged) {
        return ItemBattery.reequip(oldStack, newStack, slotChanged);
    }

    @Override
    public boolean isBarVisible(ItemStack stack) {
        return true;
    }

    @Override
    public int getBarWidth(ItemStack stack) {
        return ItemBattery.barWidth(stack, PoliceConfig.taserCapacity());
    }

    @Override
    public int getBarColor(ItemStack stack) {
        return BAR_COLOR;
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.oneforallsurvival.taser.energy", stored(stack),
                PoliceConfig.taserCapacity(), stored(stack) / PoliceConfig.taserShotCost()));
        tooltip.add(Component.translatable("tooltip.oneforallsurvival.taser.usage"));
    }
}
