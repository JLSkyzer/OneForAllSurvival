package dev.oneforallsurvival.medical;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraftforge.common.util.FakePlayer;

/**
 * D'où vient un dégât : la seule fonction qui regarde l'auteur d'un coup ({@link #classify}), lue par
 * {@link WoundEvents} (le monde laisse blessé) et {@link DownedService} (un joueur met à terre). Q2 du lot M2 : un
 * « joueur » est un vrai joueur (hors {@link FakePlayer}, hors la victime elle-même) qui frappe de sa main, par un
 * projectile (son tireur) ou par une TNT qu'il a allumée ; le feu, la lave, la clôture, un déployeur, un piège sont le
 * monde. Depuis le 19/12/2026, un {@link Mob} (auteur direct, tireur, créature d'une explosion) est {@link #MOB} dans
 * l'Overworld et le Nether quand le réglage {@code mobKnockout} est actif, et le monde ailleurs. Les types du tag
 * {@link WoundEvents#ALWAYS_LETHAL} (le vide, {@code /kill}) tuent toujours.
 */
public enum DamageOrigin {
    /** Le monde : laisse blessé au plancher. */
    WORLD,
    /** Un vrai joueur : met à terre. */
    PLAYER,
    /**
     * Un mob ({@code Mob} auteur direct, tireur d'un projectile, créature d'une explosion) dans l'Overworld ou le Nether,
     * réglage {@code mobKnockout} actif : un dégât qui viderait le joueur jusqu'au plancher le met à terre
     * ({@link DownedService}). Ailleurs (End, dimensions du mod) ou réglage coupé, un mob est le {@link #WORLD}.
     */
    MOB,
    /** Le vide, {@code /kill} : tuent toujours. */
    ALWAYS_LETHAL;

    /** Les seules dimensions où un mob met à terre (Overworld et Nether). */
    private static final java.util.Set<String> MOB_KNOCKOUT_DIMENSIONS =
            java.util.Set.of("minecraft:overworld", "minecraft:the_nether");

    /** Qui a causé le dégât. {@code OTHER} : une entité qui n'est ni un joueur ni un mob (support d'armure, etc.). */
    public enum Author { NONE, MOB, OTHER, FAKE_PLAYER, REAL_PLAYER, VICTIM }

    /** Comment le coup est arrivé jusqu'à la victime. */
    public enum Delivery { DIRECT, PROJECTILE, PRIMED_TNT, OTHER }

    /** Un mob met-il à terre dans cette dimension (identifiant {@code espace:nom}) ? Faux pour toute autre. */
    public static boolean mobKnockoutDimension(String dimensionId) {
        return dimensionId != null && MOB_KNOCKOUT_DIMENSIONS.contains(dimensionId);
    }

    /** La décision sans le KO par les mobs : un mob est le monde (testée en JUnit). */
    public static DamageOrigin decide(boolean alwaysLethal, Author author, Delivery delivery) {
        return decide(alwaysLethal, author, delivery, false);
    }

    /**
     * La décision, sur des faits déjà lus (testée en JUnit). {@code mobKnockout} dit si un mob met à terre ici : réglage
     * actif et dimension éligible.
     */
    public static DamageOrigin decide(boolean alwaysLethal, Author author, Delivery delivery, boolean mobKnockout) {
        if (alwaysLethal) {
            return ALWAYS_LETHAL;
        }
        if (author == Author.MOB) {
            return mobKnockout ? MOB : WORLD;
        }
        if (author != Author.REAL_PLAYER) {
            return WORLD;
        }
        return delivery == Delivery.OTHER ? WORLD : PLAYER;
    }

    /** L'origine de ce dégât sur cette victime. */
    public static DamageOrigin classify(DamageSource source, LivingEntity victim) {
        var cause = source.getEntity();
        Author author;
        if (cause == null) {
            author = Author.NONE;
        } else if (cause instanceof ServerPlayer player) {
            author = player instanceof FakePlayer ? Author.FAKE_PLAYER : cause == victim ? Author.VICTIM
                    : Author.REAL_PLAYER;
        } else if (cause instanceof Mob) {
            author = Author.MOB;
        } else {
            author = Author.OTHER;
        }
        var direct = source.getDirectEntity();
        Delivery delivery;
        if (direct != null && direct == cause) {
            delivery = Delivery.DIRECT;
        } else if (direct instanceof Projectile) {
            delivery = Delivery.PROJECTILE;
        } else if (direct instanceof PrimedTnt) {
            delivery = Delivery.PRIMED_TNT;
        } else {
            delivery = Delivery.OTHER;
        }
        boolean mobKnockout = author == Author.MOB && MedicalConfig.mobKnockout()
                && mobKnockoutDimension(victim.level().dimension().location().toString());
        return decide(source.is(WoundEvents.ALWAYS_LETHAL), author, delivery, mobKnockout);
    }
}
