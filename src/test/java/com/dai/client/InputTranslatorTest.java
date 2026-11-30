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
        assertEquals("JOIN Alice", sent("join Alice"));
        assertEquals("THEMES", sent("themes"));
        assertEquals("START", sent("start"));
        assertEquals("START geo", sent("START Geo"));
        assertEquals("ANSWER 3", sent("answer 3"));
        assertEquals("QUIT", sent("quit"));
    }

    /** Les espaces en trop dans la saisie sont tolérés. */
    @Test
    void toleratesExtraSpaces() {
        assertEquals("JOIN Alice", sent("   join    Alice  "));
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
        for (String input : new String[]{"hello", "join", "join a!", "join Alice Bob", "answer 9",
                "answer", "start a b", "themes x"}) {
            InputTranslator.Translation translation = InputTranslator.translate(input, true);
            assertNull(translation.getToSend(), input);
            assertNotNull(translation.getMessage(), input);
        }
    }

    /** {@code quit} et {@code exit} demandent à quitter. */
    @Test
    void quitFlagIsSet() {
        assertTrue(InputTranslator.translate("quit", false).isQuit());
        assertTrue(InputTranslator.translate("exit", false).isQuit());
    }

    /** Une saisie vide n'envoie et n'affiche rien. */
    @Test
    void emptyInputDoesNothing() {
        InputTranslator.Translation translation = InputTranslator.translate("   ", false);
        assertNull(translation.getToSend());
        assertNull(translation.getMessage());
    }
}
