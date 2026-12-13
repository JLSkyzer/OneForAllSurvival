package dev.oneforallsurvival.hospital.pharmacy;

import dev.oneforallsurvival.hospital.station.StationData;
import dev.oneforallsurvival.hospital.station.StationKind;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.registries.ForgeRegistries;

/**
 * Ce que chaque machine de la pharmacie prend dans ses cases et ce qu'elle y rend. Les premières cases sont les entrées
 * ({@link #inputs}), les suivantes les sorties. Rien n'est consommé au départ : le lot est calculé, puis appliqué à la
 * fin du traitement si les cases le permettent encore.
 */
public final class PharmacyStations {

    /** L'état d'une machine, en un mot (l'écran le dit en toutes lettres). */
    public enum Status {
        EMPTY, DONE, READY, RUNNING, PAUSED, WRONG, MISSING, CHOOSE, NEED_PILLS, NEED_FLASK, OUTPUT_FULL
    }

    /** Un lot possible : ce qu'il retire de chaque case d'entrée, et ce qu'il pose dans chaque case de sortie. */
    public record Batch(int[] consume, ItemStack[] produce) {}

    /** Le lot que ces cases permettent, ou ce qui l'empêche. */
    public record Evaluation(Status status, Batch batch) {
        static Evaluation no(Status status) {
            return new Evaluation(status, null);
        }
    }

    private PharmacyStations() {}

    /** Nombre de cases d'entrée de ce genre. */
    public static int inputs(StationKind kind) {
        return switch (kind) {
            case BALANCE -> 3;
            case BOTTLE_MACHINE -> 2;
            default -> 1;
        };
    }

    /** La durée d'un lot, en ticks. */
    public static int duration(StationKind kind, PharmacyData.Amounts amounts) {
        int seconds = switch (kind) {
            case BALANCE -> amounts.weighSeconds();
            case ISOLATOR -> amounts.isolateSeconds();
            case CAPSULE_MACHINE -> amounts.capsuleSeconds();
            default -> amounts.fillSeconds();
        };
        return seconds * 20;
    }

    /** Ce qu'une case d'entrée de ce genre accepte qu'on y pose. */
    public static boolean accepts(StationKind kind, int slot, ItemStack stack) {
        return switch (kind) {
            case BALANCE -> true;
            case ISOLATOR -> stack.is(PharmacyRegistry.PREPARATION.get());
            case CAPSULE_MACHINE -> stack.is(PharmacyRegistry.SUBSTANCE.get());
            case BOTTLE_MACHINE -> slot == 0
                    ? PharmacyData.table().pills().contains(ForgeRegistries.ITEMS.getKey(stack.getItem()))
                    : stack.is(PharmacyRegistry.EMPTY_FLASK.get());
            default -> false;
        };
    }

    /** Les pilules que la machine à gélules offre pour cette famille : celles des données qui existent dans le jeu. */
    public static List<ResourceLocation> pillsOf(String family) {
        List<ResourceLocation> out = new ArrayList<>();
        for (ResourceLocation pill : PharmacyData.table().pills()) {
            if (ForgeRegistries.ITEMS.containsKey(pill) && PharmacyData.familyOf(pill).equals(family)) {
                out.add(pill);
            }
        }
        return out;
    }

    private static List<PharmacyRules.Content> contents(StationData data, int inputs) {
        List<PharmacyRules.Content> out = new ArrayList<>(inputs);
        for (int i = 0; i < inputs; i++) {
            ItemStack stack = data.get(i);
            out.add(new PharmacyRules.Content(ForgeRegistries.ITEMS.getKey(stack.getItem()),
                    stack.getTags().map(t -> t.location()).collect(Collectors.toSet()),
                    stack.isEmpty() ? 0 : stack.getCount()));
        }
        return out;
    }

    /** La préparation que la balance pèserait dans ces cases pour cette famille. */
    public static Optional<ItemStack> weigh(StationData data, PharmacyData.Family family) {
        return PharmacyRules.matches(family, contents(data, inputs(StationKind.BALANCE))) == PharmacyRules.Match.OK
                ? Optional.of(FamilyItem.of(PharmacyRegistry.PREPARATION.get(), family.id(), 1))
                : Optional.empty();
    }

    private static boolean emptyRange(StationData data, int from, int to) {
        for (int i = from; i < to; i++) {
            if (!data.get(i).isEmpty()) {
                return false;
            }
        }
        return true;
    }

    /** Le lot que ces cases permettent (ou ce qui manque), la marche et le courant mis à part. */
    public static Evaluation evaluate(StationKind kind, StationData data) {
        int inputs = inputs(kind);
        if (emptyRange(data, 0, inputs)) {
            return Evaluation.no(emptyRange(data, inputs, data.slots()) ? Status.EMPTY : Status.DONE);
        }
        PharmacyData.Table table = PharmacyData.table();
        int[] consume = new int[inputs];
        ItemStack[] produce = new ItemStack[data.slots() - inputs];
        Arrays.fill(produce, ItemStack.EMPTY);
        switch (kind) {
            case BALANCE -> {
                List<PharmacyRules.Content> contents = contents(data, inputs);
                Optional<PharmacyData.Family> family = PharmacyRules.find(table.families(), contents);
                if (family.isEmpty()) {
                    boolean close = table.families().stream()
                            .anyMatch(f -> PharmacyRules.matches(f, contents) == PharmacyRules.Match.MISSING);
                    return Evaluation.no(close ? Status.MISSING : Status.WRONG);
                }
                consume = PharmacyRules.take(family.get(), contents);
                produce[0] = FamilyItem.of(PharmacyRegistry.PREPARATION.get(), family.get().id(), 1);
                // Le miel rend sa bouteille : elle va à la seconde case de sortie.
                for (int i = 0; i < inputs; i++) {
                    ItemStack remainder = consume[i] > 0 ? data.get(i).getCraftingRemainingItem() : ItemStack.EMPTY;
                    if (remainder.isEmpty()) {
                        continue;
                    }
                    if (produce[1].isEmpty()) {
                        produce[1] = remainder.copyWithCount(consume[i]);
                    } else if (ItemStack.isSameItemSameTags(produce[1], remainder)) {
                        produce[1].grow(consume[i]);
                    } else {
                        return Evaluation.no(Status.OUTPUT_FULL);
                    }
                }
            }
            case ISOLATOR, CAPSULE_MACHINE -> {
                boolean isolating = kind == StationKind.ISOLATOR;
                ItemStack in = data.get(0);
                String family = FamilyItem.familyOf(in);
                if (!in.is(isolating ? PharmacyRegistry.PREPARATION.get() : PharmacyRegistry.SUBSTANCE.get())
                        || family.isEmpty()) {
                    return Evaluation.no(Status.WRONG);
                }
                consume[0] = 1;
                if (isolating) {
                    produce[0] = FamilyItem.of(PharmacyRegistry.SUBSTANCE.get(), family,
                            table.amounts().substancePerPreparation());
                } else {
                    ResourceLocation choice = ResourceLocation.tryParse(data.choice());
                    if (choice == null || !pillsOf(family).contains(choice)) {
                        return Evaluation.no(Status.CHOOSE);
                    }
                    Item pill = ForgeRegistries.ITEMS.getValue(choice);
                    produce[0] = new ItemStack(pill, table.amounts().pillsPerSubstance());
                }
            }
            case BOTTLE_MACHINE -> {
                ItemStack pills = data.get(0);
                ResourceLocation id = ForgeRegistries.ITEMS.getKey(pills.getItem());
                if (pills.isEmpty() || !table.pills().contains(id)
                        || pills.getCount() < table.amounts().flaskPills()) {
                    return Evaluation.no(Status.NEED_PILLS);
                }
                if (!data.get(1).is(PharmacyRegistry.EMPTY_FLASK.get())) {
                    return Evaluation.no(Status.NEED_FLASK);
                }
                consume[0] = table.amounts().flaskPills();
                consume[1] = 1;
                produce[0] = PillFlaskItem.of(id, table.amounts().flaskPills());
            }
            default -> {
                return Evaluation.no(Status.WRONG);
            }
        }
        for (int i = 0; i < produce.length; i++) {
            if (!fitsIn(data.get(inputs + i), produce[i])) {
                return Evaluation.no(Status.OUTPUT_FULL);
            }
        }
        return new Evaluation(Status.READY, new Batch(consume, produce));
    }

    private static boolean fitsIn(ItemStack present, ItemStack added) {
        if (added.isEmpty()) {
            return true;
        }
        if (present.isEmpty()) {
            return added.getCount() <= added.getMaxStackSize();
        }
        return ItemStack.isSameItemSameTags(present, added)
                && present.getCount() + added.getCount() <= present.getMaxStackSize();
    }

    /** Retire les entrées du lot et pose ses sorties. */
    public static void apply(Batch batch, StationData data) {
        for (int i = 0; i < batch.consume().length; i++) {
            if (batch.consume()[i] > 0) {
                ItemStack stack = data.get(i).copy();
                stack.shrink(batch.consume()[i]);
                data.set(i, stack.isEmpty() ? ItemStack.EMPTY : stack);
            }
        }
        int inputs = batch.consume().length;
        for (int i = 0; i < batch.produce().length; i++) {
            ItemStack added = batch.produce()[i];
            if (added.isEmpty()) {
                continue;
            }
            ItemStack present = data.get(inputs + i);
            data.set(inputs + i, present.isEmpty() ? added.copy()
                    : present.copyWithCount(present.getCount() + added.getCount()));
        }
    }
}
