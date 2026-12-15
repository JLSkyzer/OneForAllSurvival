package dev.oneforallsurvival.farm.care;

import dev.oneforallsurvival.OneForAllSurvival;
import dev.oneforallsurvival.farm.care.AnimalCareRules.Hunger;
import dev.oneforallsurvival.role.RoleGate;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.animal.Chicken;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.entity.animal.goat.Goat;
import net.minecraft.world.entity.animal.Sheep;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.event.entity.living.BabyEntitySpawnEvent;
import net.minecraftforge.event.entity.living.LivingDropsEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Les branchements de l'élevage (feature 28) : le tick de l'animal, le repas à la main, ce que la faim retire (naissance,
 * ponte, laine, traite) et ce que le rassasiement donne (ponte, laine, viande). Aucun événement ne tue ni ne retire un animal.
 */
@Mod.EventBusSubscriber(modid = OneForAllSurvival.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class AnimalCareEvents {

    /** Le tick d'un animal : la faim n'avance que toutes les 20 ticks, par l'animal chargé lui-même. */
    public static final int STEP = 20;

    private AnimalCareEvents() {}

    @SubscribeEvent
    public static void onTick(LivingEvent.LivingTickEvent event) {
        if (!(event.getEntity() instanceof Animal animal) || !(animal.level() instanceof ServerLevel level)) {
            return;
        }
        // La laine tenue ne se rend pas d'un tick à l'autre : une brebis affamée tondue le reste.
        if (animal instanceof Sheep sheep && !sheep.isSheared() && AnimalCare.isLivestock(sheep)
                && AnimalCare.holdsWool(sheep)) {
            sheep.setSheared(true);
        }
        if ((animal.tickCount + animal.getId()) % STEP != 0 || !AnimalCare.isLivestock(animal)) {
            return;
        }
        AnimalCare.tick(level, animal, STEP);
        Hunger hunger = AnimalCare.hunger(animal);
        if (animal instanceof Chicken chicken) {
            if (hunger == Hunger.HUNGRY && chicken.eggTime < 2 * STEP) {
                chicken.eggTime = 2 * STEP;
            } else if (hunger == Hunger.SATED && chicken.eggTime > STEP) {
                chicken.eggTime -= (int) (STEP * AnimalCareRules.LAYING_SPEEDUP);
            }
        } else if (animal instanceof Sheep sheep) {
            AnimalCare.setHoldsWool(sheep, hunger == Hunger.HUNGRY && sheep.isSheared());
            if (hunger == Hunger.SATED && sheep.isSheared()
                    && level.random.nextDouble() < AnimalCareRules.WOOL_REGROW_PER_SECOND) {
                sheep.setSheared(false);
            }
        }
        if (hunger == Hunger.HUNGRY && level.random.nextInt(10) == 0) {
            level.sendParticles(ParticleTypes.SMOKE, animal.getX(), animal.getY() + animal.getBbHeight() + 0.1,
                    animal.getZ(), 2, 0.15, 0.05, 0.15, 0.005);
        }
    }

    /** Hors vanilla : un animal affamé ne se reproduit pas (les parents gardent leur attente, personne ne perd rien). */
    @SubscribeEvent
    public static void onBaby(BabyEntitySpawnEvent event) {
        for (net.minecraft.world.entity.LivingEntity parent : new net.minecraft.world.entity.LivingEntity[] {
                event.getParentA(), event.getParentB()}) {
            if (parent != null && AnimalCare.isLivestock(parent) && !AnimalCareRules.canBreed(AnimalCare.hunger(parent))) {
                event.setCanceled(true);
                return;
            }
        }
    }

    /**
     * Les gestes sur un animal d'élevage : la nourriture à la main est un repas (quand le jeu la consomme), la traite
     * d'un animal affamé est refusée, et la lecture exacte (accroupi, main vide) est réservée à l'agriculteur.
     */
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onInteract(PlayerInteractEvent.EntityInteract event) {
        if (event.getLevel().isClientSide() || event.getHand() != InteractionHand.MAIN_HAND
                || !(event.getTarget() instanceof Animal animal) || !AnimalCare.isLivestock(animal)
                || !(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        ItemStack held = player.getItemInHand(event.getHand());
        if (held.isEmpty() && player.isShiftKeyDown()) {
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.SUCCESS);
            if (RoleGate.requireFarmer(player)) {
                player.displayClientMessage(AnimalCareReport.describe(animal), true);
            }
            return;
        }
        if (held.is(Items.BUCKET) && (animal instanceof Cow || animal instanceof Goat) && !animal.isBaby()
                && !AnimalCareRules.canProduce(AnimalCare.hunger(animal))) {
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.SUCCESS);
            player.displayClientMessage(Component.translatable("message.oneforallsurvival.livestock.too_hungry"), true);
            return;
        }
        // La nourriture que le jeu consomme (un petit à faire grandir, ou un adulte prêt à s'accoupler) est un repas.
        if (animal.isFood(held) && (animal.isBaby() || (animal.getAge() == 0 && animal.canFallInLove()))) {
            AnimalCare.feed(animal);
        }
    }

    /** Un animal rassasié, avec eau et espace, donne parfois une part de viande en plus à l'abattage par un joueur. */
    @SubscribeEvent
    public static void onDrops(LivingDropsEvent event) {
        if (!(event.getEntity() instanceof Animal animal) || !AnimalCare.isLivestock(animal)
                || !(event.getSource().getEntity() instanceof Player)
                || AnimalCare.hunger(animal) != Hunger.SATED
                || animal.level().random.nextDouble() >= AnimalCareRules.EXTRA_MEAT_CHANCE) {
            return;
        }
        for (ItemEntity drop : event.getDrops()) {
            ItemStack stack = drop.getItem();
            if (stack.getItem().isEdible() && stack.getItem().getFoodProperties(stack, animal) != null
                    && stack.getItem().getFoodProperties(stack, animal).isMeat()) {
                ItemStack extra = stack.copy();
                extra.setCount(1);
                event.getDrops().add(new ItemEntity(animal.level(), drop.getX(), drop.getY(), drop.getZ(), extra));
                return;
            }
        }
    }
}
