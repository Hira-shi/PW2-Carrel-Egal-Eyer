package com.dai.protocol;

import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Tests de {@link QuestionBank} : chargement du fichier, validation et tirage des questions. */
class QuestionBankTest {

    /** La banque par défaut se charge depuis le classpath et contient des thèmes. */
    @Test
    void loadsDefaultBankWithThemes() {
        QuestionBank bank = QuestionBank.load();

        assertTrue(bank.questions().size() >= 15);
        assertEquals(List.of("culture", "geo", "histoire", "sciences"), bank.themes());
        assertTrue(bank.hasTheme("GEO"));
        assertFalse(bank.hasTheme("cuisine"));
    }

    /** Une ligne {@code theme|texte|c1|c2|c3|c4|bonneReponse} est lue champ par champ. */
    @Test
    void parsesConfiguredFormat() {
        QuestionBank bank = bank(
                "geo|Capitale ?|A|B|C|D|2",
                "culture|Question ?|W|X|Y|Z|4");

        Question question = bank.questions().get(0);

        assertEquals(2, bank.questions().size());
        assertEquals("geo", question.getTheme());
        assertEquals("Capitale ?", question.getText());
        assertEquals(List.of("A", "B", "C", "D"), question.getChoices());
        assertEquals(2, question.getCorrectChoice());
    }

    /** Les thèmes sont mis en minuscules et la recherche ignore la casse. */
    @Test
    void normalizesBankThemesToLowerCase() {
        QuestionBank bank = bank("GEO|Question ?|A|B|C|D|1");
        assertEquals("geo", bank.questions().get(0).getTheme());
        assertTrue(bank.hasTheme("Geo"));
    }

    /** Une ligne mal formée ou un fichier vide fait échouer le chargement. */
    @Test
    void rejectsInvalidLines() {
        assertThrows(IllegalArgumentException.class, () -> bank("geo|Question ?|A|B|C|1"));
        assertThrows(IllegalArgumentException.class, () -> bank("geo|Question ?|A|B|C|D|9"));
        assertThrows(IllegalArgumentException.class, () -> bank("g!|Question ?|A|B|C|D|1"));
        assertThrows(IllegalArgumentException.class, () -> bank("geo| Question ?|A|B|C|D|1"));
        assertThrows(IllegalArgumentException.class, () -> bank(""));
    }

    /** Le tirage filtre par thème et renvoie moins de questions si le thème n'en a pas assez. */
    @Test
    void selectsQuestionsByThemeWithFallback() {
        QuestionBank bank = bank(
                "geo|Q1 ?|A|B|C|D|1",
                "geo|Q2 ?|A|B|C|D|1",
                "geo|Q3 ?|A|B|C|D|1",
                "geo|Q4 ?|A|B|C|D|1",
                "culture|Q5 ?|A|B|C|D|1");

        List<Question> picked = bank.select("GEO", 2, new Random(0));
        assertEquals(2, picked.size());
        assertTrue(picked.stream().allMatch(question -> question.getTheme().equals("geo")));

        assertEquals(1, bank.select("culture", 5, new Random(0)).size());
        assertTrue(bank.select("cuisine", 5, new Random(0)).isEmpty());
    }

    /**
     * Charge une banque depuis des lignes de texte.
     *
     * @param lines lignes du fichier de questions
     * @return la banque chargée
     */
    private QuestionBank bank(String... lines) {
        String content = String.join("\n", lines);
        return QuestionBank.load(new ByteArrayInputStream(content.getBytes(StandardCharsets.UTF_8)));
    }
}
