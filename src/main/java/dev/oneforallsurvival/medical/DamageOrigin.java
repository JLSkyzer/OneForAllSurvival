package dev.oneforallsurvival.medical;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraftforge.common.util.FakePlayer;

/**
 * D'où vient un dégât : la seule fonction qui regarde l'auteur d'un coup ({@link #classify}), lue par
 * {@link WoundEvents} (le monde laisse blessé) et {@link DownedService} (un joueur met à terre). Q2 du lot M2 : un
 * « joueur » est un vrai joueur (hors {@link FakePlayer}, hors la victime elle-même) qui frappe de sa main, par un
 * projectile (son tireur) ou par une TNT qu'il a allumée ; le feu, la lave, la clôture, un loup, un déployeur, un piège
 * sont le monde. Les types du tag {@link WoundEvents#ALWAYS_LETHAL} (le vide, {@code /kill}) tuent toujours.
 */
public enum DamageOrigin {
    WORLD, PLAYER, ALWAYS_LETHAL;

    /** Qui a causé le dégât. */
    public enum Author { NONE, MOB, FAKE_PLAYER, REAL_PLAYER, VICTIM }

    /** Comment le coup est arrivé jusqu'à la victime. */
    public enum Delivery { DIRECT, PROJECTILE, PRIMED_TNT, OTHER }

    /** La décision, sur des faits déjà lus (testée en JUnit). */
    public static DamageOrigin decide(boolean alwaysLethal, Author author, Delivery delivery) {
        if (alwaysLethal) {
            return ALWAYS_LETHAL;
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
        } else {
            author = Author.MOB;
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
        return decide(source.is(WoundEvents.ALWAYS_LETHAL), author, delivery);
    }
}
