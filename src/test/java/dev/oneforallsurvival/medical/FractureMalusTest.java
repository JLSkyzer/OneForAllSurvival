package dev.oneforallsurvival.medical;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import ichttt.mods.firstaid.api.enums.EnumPlayerPart;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

class FractureMalusTest {

    private static Map<ResourceLocation, JsonElement> fichier(String json) {
        return Map.of(new ResourceLocation("oneforallsurvival", "essai"), JsonParser.parseString(json));
    }

    @Test
    void lesDonneesLivreesNeGenentAucunMembre() throws Exception {
        Map<EnumPlayerPart, FractureMalus.Malus> table = FractureMalus.parse(fichier(Files.readString(
                Path.of("src/main/resources/data/oneforallsurvival/fracture_malus/default.json"),
                StandardCharsets.UTF_8)));
        assertEquals(0, table.size(), "depuis le 19/12 : une fracture ne gêne ni la marche, ni le minage, ni l'attaque");
    }

    @Test
    void unPaquetDeDonneesPeutRendreLaGeneParMembre() {
        Map<EnumPlayerPart, FractureMalus.Malus> table = FractureMalus.parse(fichier(
                "{\"parts\":{\"right_foot\":{\"movement_speed\":-0.3}}}"));
        assertEquals(1, table.size());
        assertEquals(new FractureMalus.Malus(-0.3f, 0f, 0f), table.get(EnumPlayerPart.RIGHT_FOOT));
    }

    @Test
    void laBorneDeLaGeneCumuleeSeLit() throws Exception {
        assertEquals(new FractureMalus.Malus(-0.95f, -0.95f, -0.95f), FractureMalus.parseFloor(fichier(Files.readString(
                Path.of("src/main/resources/data/oneforallsurvival/fracture_malus/default.json"),
                StandardCharsets.UTF_8))), "les données livrées ne bornent rien : il n'y a plus de gêne");
        assertEquals(new FractureMalus.Malus(-0.95f, -0.95f, -0.95f), FractureMalus.parseFloor(
                fichier("{\"parts\":{}}")), "absente : rien ne borne");
        assertThrows(IllegalArgumentException.class, () -> FractureMalus.parseFloor(
                fichier("{\"parts\":{},\"max_total\":{\"vol\":-0.1}}")));
    }

    @Test
    void uneValeurAbsenteVautZero() {
        assertEquals(new FractureMalus.Malus(-0.1f, 0f, 0f), FractureMalus.parse(
                fichier("{\"parts\":{\"left_leg\":{\"movement_speed\":-0.1}}}")).get(EnumPlayerPart.LEFT_LEG));
    }

    @Test
    void lesBornesEtLesNomsSontTenus() {
        for (String json : new String[] {"{\"parts\":{\"head\":{}}}", "{\"parts\":{\"tail\":{}}}",
                "{\"parts\":{\"left_leg\":{\"movement_speed\":-0.96}}}",
                "{\"parts\":{\"left_leg\":{\"movement_speed\":0.1}}}",
                "{\"parts\":{\"left_leg\":{\"speed\":-0.1}}}", "{\"parts\":{},\"autre\":1}",
                "{\"parts\":{\"left_leg\":{\"movement_speed\":\"vite\"}}}"}) {
            assertThrows(IllegalArgumentException.class, () -> FractureMalus.parse(fichier(json)), json);
        }
    }
}
