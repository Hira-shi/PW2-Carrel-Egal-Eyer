package com.dai.client;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Tests de {@link InputTranslator} : traduction des saisies du REPL en lignes du protocole. */
class InputTranslatorTest {

    /**
     * Traduit une saisie hors question et retourne la ligne envoyée.
     *
     * @param input saisie de l'utilisateur
     * @return la ligne à envoyer, ou {@code null}
     */
    private static String sent(String input) {
        return InputTranslator.translate(input, false).getToSend();
    }

    /** Chaque commande du REPL est traduite en sa ligne du protocole. */
    @Test
    void translatesReplCommandsToProtocol() {
        assertEquals("JOIN Alice", sent("JOIN Alice"));
        assertEquals("THEMES", sent("THEMES"));
        assertEquals("START", sent("START"));
        assertEquals("START geo", sent("START Geo"));
        assertEquals("ANSWER 3", sent("ANSWER 3"));
        assertEquals("QUIT", sent("QUIT"));
    }

    /** Les espaces en trop dans la saisie sont tolérés. */
    @Test
    void toleratesExtraSpaces() {
        assertEquals("JOIN Alice", sent("   JOIN    Alice  "));
    }

    /** Le raccourci {@code 1} à {@code 4} n'envoie une réponse que pendant une question. */
    @Test
    void shortcutOnlyDuringQuestion() {
        assertEquals("ANSWER 2", InputTranslator.translate("2", true).getToSend());
        InputTranslator.Translation outside = InputTranslator.translate("2", false);
        assertNull(outside.getToSend());
        assertNotNull(outside.getMessage());
    }

    /** Une saisie invalide affiche une aide locale et n'est pas envoyée. */
    @Test
    void invalidInputIsNotSent() {
        for (String input : new String[]{"hello", "JOIN", "JOIN a!", "JOIN Alice Bob", "ANSWER 9",
                "ANSWER", "START a b", "THEMES x"}) {
            InputTranslator.Translation translation = InputTranslator.translate(input, true);
            assertNull(translation.getToSend(), input);
            assertNotNull(translation.getMessage(), input);
        }
    }

    /** {@code QUIT} demande à quitter. */
    @Test
    void quitFlagIsSet() {
        assertTrue(InputTranslator.translate("QUIT", false).isQuit());
    }

    /** Une saisie vide n'envoie et n'affiche rien. */
    @Test
    void emptyInputDoesNothing() {
        InputTranslator.Translation translation = InputTranslator.translate("   ", false);
        assertNull(translation.getToSend());
        assertNull(translation.getMessage());
    }
}
