package dev.oneforallsurvival.farm.greenhouse;

/** L'eau de la serre : une terre sans eau voisine est remise à l'humidité maximale, un millibucket par point. */
public final class GreenhouseWater {

    /** Humidité maximale d'une terre labourée. */
    public static final int MAX_MOISTURE = 7;

    private GreenhouseWater() {}

    /** Points d'humidité rendus à une terre qui en a {@code moisture}, avec {@code available} mB : coût égal aux points. */
    public static int points(int moisture, int available) {
        return Math.max(0, Math.min(MAX_MOISTURE - Math.max(0, moisture), Math.max(0, available)));
    }
}
