package dev.oneforallsurvival.hospital.pharmacy;

import dev.oneforallsurvival.hospital.station.StationKind;
import java.util.ArrayList;
import java.util.List;
import java.util.function.ToIntFunction;

/** Les places des cases et de la barre des machines, en pixels du menu : partagées par le menu et les écrans. */
public final class PharmacyLayout {

    public static final int WIDTH = 176;
    public static final int HEIGHT = 200;
    public static final int INVENTORY_Y = 118;
    public static final int HOTBAR_Y = 176;
    public static final int SLOT_Y = 30;

    /** Le coin d'une case (la place de l'objet, 16 sur 16). */
    public record Spot(int x, int y) {}

    /** Un rectangle : la barre de progression, un bouton. */
    public record Rect(int x, int y, int w, int h) {}

    private PharmacyLayout() {}

    /**
     * Des ingrédients mis en lignes en retrait, séparés par des virgules : une ligne ne se coupe qu'entre deux
     * ingrédients, jamais entre un nom et sa quantité.
     */
    public static List<String> pack(List<String> parts, ToIntFunction<String> width, int max) {
        List<String> lines = new ArrayList<>();
        String line = null;
        for (String part : parts) {
            if (line == null) {
                line = "  " + part;
            } else if (width.applyAsInt(line + ", " + part + ",") <= max) {
                line = line + ", " + part;
            } else {
                lines.add(line + ",");
                line = "  " + part;
            }
        }
        if (line != null) {
            lines.add(line);
        }
        return lines;
    }

    /** Les cases de la machine, entrées d'abord. */
    public static List<Spot> slots(StationKind kind) {
        return switch (kind) {
            case BALANCE -> List.of(new Spot(8, SLOT_Y), new Spot(26, SLOT_Y), new Spot(44, SLOT_Y),
                    new Spot(132, SLOT_Y), new Spot(152, SLOT_Y));
            case BOTTLE_MACHINE -> List.of(new Spot(16, SLOT_Y), new Spot(36, SLOT_Y), new Spot(144, SLOT_Y));
            default -> List.of(new Spot(26, SLOT_Y), new Spot(134, SLOT_Y));
        };
    }

    public static Rect bar(StationKind kind) {
        return switch (kind) {
            case BALANCE -> new Rect(68, SLOT_Y + 2, 56, 11);
            case BOTTLE_MACHINE -> new Rect(62, SLOT_Y + 2, 74, 11);
            default -> new Rect(52, SLOT_Y + 2, 72, 11);
        };
    }
}
