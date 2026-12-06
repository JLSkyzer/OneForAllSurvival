package dev.oneforallsurvival.phone.client;

import dev.oneforallsurvival.phone.PhoneNetView;
import dev.oneforallsurvival.phone.net.PhoneBillingRules;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.LongFunction;
import javax.annotation.Nullable;
import net.minecraft.network.chat.Component;

/**
 * Les lignes de l'abonnement au repli (lot T6, tâche 6) : les mêmes que sous « Abonnement » dans la page des Réglages
 * ({@code paintPlan} de phone.js). Montants écrits par le jeu ; le régime se lit dans {@code regime}.
 */
public final class PhonePlanText {

    /** Une ligne ; {@code warn} pour un avertissement (impayé, carte suspendue). */
    public record Line(Component text, boolean warn) {}

    private static final String KEY = "screen.oneforallsurvival.phone.plan.";

    /** {@code plan} nul (aucune ligne à facturer) : une seule ligne, « Abonnement : — ». */
    public static List<Line> lines(@Nullable PhoneNetView.Plan plan, LongFunction<Component> coins) {
        if (plan == null) {
            return List.of(value(Component.literal("\u2014")));
        }
        List<Line> out = new ArrayList<>();
        boolean billed = plan.regime() == PhoneBillingRules.Regime.BILLED;
        out.add(value(switch (plan.regime()) {
            case PREPAID -> Component.translatable(KEY + "prepaid");
            case FOUNDER -> Component.translatable(KEY + "founder");
            case BILLED -> Component.translatable(KEY + "daily", coins.apply(plan.tariff()));
        }));
        Long next = plan.nextTariff();
        if (billed && next != null && next != plan.tariff()) {
            out.add(new Line(Component.translatable(KEY + "next", coins.apply(next)), false));
        }
        if (plan.unpaid() > 0L) {
            out.add(new Line(Component.translatable(KEY + "unpaid", coins.apply(plan.unpaid())), true));
        }
        if (plan.suspended()) {
            out.add(new Line(Component.translatable(KEY + "suspended"), true));
        }
        return Collections.unmodifiableList(out);
    }

    private static Line value(Component value) {
        return new Line(Component.translatable(KEY + "line", value), false);
    }

    private PhonePlanText() {}
}
