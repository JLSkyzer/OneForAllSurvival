package dev.oneforallsurvival.lore;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * La forme physique de chaque document posé : famille, hauteur (1 à 4 px) et emprise au sol, écrites avec les modèles
 * par {@code tools/gen_models_lore.py} dans {@code assets/oneforallsurvival/lore/models.json}. L'emprise est donnée
 * pour l'orientation « nord » ; {@link Info#shape(Direction)} la tourne comme le blockstate.
 */
public final class LoreModels {

    static final String FICHIER = "/assets/oneforallsurvival/lore/models.json";

    /** Pour un identifiant absent du fichier : une plaque de 2 px de haut, 10 x 12. */
    public static final Info PAR_DEFAUT = new Info("feuille", 2, 3.0, 2.0, 13.0, 14.0);

    private static Map<String, Info> instance;

    private LoreModels() {}

    /** {@code box} = x0, z0, x1, z1 en pixels de bloc (0 à 16), orientation nord. */
    public record Info(String family, int height, double x0, double z0, double x1, double z1) {

        /**
         * L'emprise (x0, z0, x1, z1) après {@code quarterTurns} quarts de tour dans le sens des aiguilles d'une montre
         * (0 nord, 1 est, 2 sud, 3 ouest), comme {@code "y": 90 * n} du blockstate.
         */
        public double[] box(int quarterTurns) {
            return switch (Math.floorMod(quarterTurns, 4)) {
                case 1 -> new double[] {16 - z1, x0, 16 - z0, x1};
                case 2 -> new double[] {16 - x1, 16 - z1, 16 - x0, 16 - z0};
                case 3 -> new double[] {z0, 16 - x1, z1, 16 - x0};
                default -> new double[] {x0, z0, x1, z1};
            };
        }

        /** La boîte d'un bloc tourné vers {@code facing} (le modèle regarde vers le nord par défaut). */
        public VoxelShape shape(Direction facing) {
            int tours = switch (facing) {
                case EAST -> 1;
                case SOUTH -> 2;
                case WEST -> 3;
                default -> 0;
            };
            double[] b = box(tours);
            return Block.box(b[0], 0, b[1], b[2], height, b[3]);
        }
    }

    public static Info of(String documentId) {
        return get().getOrDefault(documentId, PAR_DEFAUT);
    }

    public static synchronized Map<String, Info> get() {
        if (instance == null) {
            try (InputStream in = LoreModels.class.getResourceAsStream(FICHIER)) {
                if (in == null) {
                    throw new IllegalStateException("modèles de lore absents : " + FICHIER);
                }
                instance = load(in);
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }
        return instance;
    }

    static Map<String, Info> load(InputStream json) throws IOException {
        try (InputStreamReader reader = new InputStreamReader(json, StandardCharsets.UTF_8)) {
            JsonObject racine = JsonParser.parseReader(reader).getAsJsonObject();
            Map<String, Info> lus = new HashMap<>();
            for (Map.Entry<String, com.google.gson.JsonElement> e : racine.entrySet()) {
                JsonObject o = e.getValue().getAsJsonObject();
                var box = o.getAsJsonArray("box");
                int hauteur = o.get("height").getAsInt();
                if (hauteur < 1 || hauteur > 4) {
                    throw new IllegalArgumentException("hauteur hors de 1 à 4 px pour " + e.getKey() + " : " + hauteur);
                }
                lus.put(e.getKey(), new Info(o.get("family").getAsString(), hauteur, box.get(0).getAsDouble(),
                        box.get(1).getAsDouble(), box.get(2).getAsDouble(), box.get(3).getAsDouble()));
            }
            return Map.copyOf(lus);
        }
    }
}
