package dev.oneforallsurvival.medical;

import ichttt.mods.firstaid.api.enums.EnumPlayerPart;
import java.util.List;

/**
 * Ce qu'un citoyen <b>voit</b> sur un blessé (lot M4, tâche 8) : par partie, le sang qui coule, le garrot, une fracture
 * connue, l'attelle ou le plâtre. Jamais une fracture cachée, jamais une infection : elles ne sont pas dans ces signes,
 * quoi que fasse l'écran. Pur, rangé en un entier ({@value #BITS} bits par partie) qui voyage avec l'ouverture du soin.
 */
public final class WoundSigns {

    public static final int BLEEDING = 1;
    public static final int TOURNIQUET = 2;
    public static final int FRACTURE = 4;
    public static final int SPLINT = 8;
    public static final int CAST = 16;

    private static final int BITS = 5;
    private static final int MASK = (1 << BITS) - 1;
    /** Tous les bits possibles ; un entier qui en a d'autres est refusé à la lecture. */
    public static final long ALL = (1L << (BITS * EnumPlayerPart.VALUES.length)) - 1;

    private WoundSigns() {}

    public static long pack(List<Wound> wounds) {
        long out = 0;
        for (Wound w : wounds) {
            out |= (long) of(w) << (BITS * w.part().ordinal());
        }
        return out;
    }

    private static int of(Wound w) {
        return switch (w.kind()) {
            case BLEED_LIGHT, BLEED_SEVERE, BLEED_INTERNAL ->
                    (w.b() & BleedingRules.TOURNIQUET) != 0 ? TOURNIQUET : BLEEDING;
            case FRACTURE -> {
                if ((w.a() & FractureRules.HIDDEN) != 0) {
                    yield 0;
                }
                int sign = FRACTURE;
                if ((w.a() & FractureRules.CAST) != 0) {
                    sign |= CAST;
                } else if ((w.a() & FractureRules.SPLINTED) != 0) {
                    sign |= SPLINT;
                }
                yield sign;
            }
            case INFECTION -> 0;
        };
    }

    /** Les signes d'une partie. */
    public static int at(long signs, EnumPlayerPart part) {
        return (int) (signs >>> (BITS * part.ordinal())) & MASK;
    }

    /** Du sang coule quelque part. */
    public static boolean bleeding(long signs) {
        for (EnumPlayerPart p : EnumPlayerPart.VALUES) {
            if ((at(signs, p) & BLEEDING) != 0) {
                return true;
            }
        }
        return false;
    }

    /** Il boite : une fracture connue à une jambe ou à un pied. */
    public static boolean limping(long signs) {
        for (EnumPlayerPart p : List.of(EnumPlayerPart.LEFT_LEG, EnumPlayerPart.RIGHT_LEG, EnumPlayerPart.LEFT_FOOT,
                EnumPlayerPart.RIGHT_FOOT)) {
            if ((at(signs, p) & FRACTURE) != 0) {
                return true;
            }
        }
        return false;
    }
}
