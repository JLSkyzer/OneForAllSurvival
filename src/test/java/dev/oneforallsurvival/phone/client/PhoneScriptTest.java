package dev.oneforallsurvival.phone.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.MatchResult;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

/**
 * Le script du téléphone dans son ensemble : deux fonctions du même nom s'écrasent sans erreur (la dernière gagne). La
 * feuille « Partager mon numéro » est restée vide ainsi depuis le lot T4 (deux {@code paintShare}).
 */
class PhoneScriptTest {

    private static String script() throws IOException {
        String racine = System.getProperty("oneforallsurvival.mainResources");
        assertNotNull(racine, "propriété oneforallsurvival.mainResources absente");
        Path chemin = Paths.get(racine).resolve("assets/oneforallsurvival/html/phone/phone.js");
        return Files.readString(chemin, StandardCharsets.UTF_8).replace("\r\n", "\n");
    }

    @Test
    void aucunNomDeFonctionNEstDeclareDeuxFois() throws IOException {
        List<String> noms = Pattern.compile("(?m)^ *function +([A-Za-z0-9_$]+)").matcher(script()).results()
                .map((MatchResult r) -> r.group(1)).toList();
        assertTrue(noms.size() > 300, "presque aucune fonction lue : " + noms.size());
        Set<String> vus = new LinkedHashSet<>();
        Set<String> doubles = new LinkedHashSet<>();
        noms.forEach(n -> {
            if (!vus.add(n)) {
                doubles.add(n);
            }
        });
        assertEquals(Set.of(), doubles, "fonctions déclarées deux fois");
    }

    @Test
    void aucuneVariableDeLaPageNePorteLeNomDUneFonction() throws IOException {
        // Au niveau de la page (deux espaces) : « var x » et « function x » partagent la même case.
        String js = script();
        Set<String> fonctions = new LinkedHashSet<>(Pattern.compile("(?m)^  function +([A-Za-z0-9_$]+)").matcher(js)
                .results().map((MatchResult r) -> r.group(1)).toList());
        List<String> variables = Pattern.compile("(?m)^  var +([A-Za-z0-9_$]+)").matcher(js).results()
                .map((MatchResult r) -> r.group(1)).toList();
        Set<String> vues = new LinkedHashSet<>();
        List<String> fautes = variables.stream().filter(n -> !vues.add(n) || fonctions.contains(n)).toList();
        assertEquals(List.of(), fautes, "variables déclarées deux fois ou sous le nom d'une fonction");
    }
}
