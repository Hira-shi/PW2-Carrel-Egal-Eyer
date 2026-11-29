package com.dai.client;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class InputTranslatorTest {

    private static String sent(String input) {
        return InputTranslator.translate(input, false).getToSend();
    }

    @Test
    void translatesReplCommandsToProtocol() {
        assertEquals("JOIN Alice", sent("join Alice"));
        assertEquals("THEMES", sent("themes"));
        assertEquals("START", sent("start"));
        assertEquals("START geo", sent("START Geo"));
        assertEquals("ANSWER 3", sent("answer 3"));
        assertEquals("QUIT", sent("quit"));
    }

    @Test
    void toleratesExtraSpaces() {
        assertEquals("JOIN Alice", sent("   join    Alice  "));
    }

    @Test
    void shortcutOnlyDuringQuestion() {
        assertEquals("ANSWER 2", InputTranslator.translate("2", true).getToSend());
        InputTranslator.Translation outside = InputTranslator.translate("2", false);
        assertNull(outside.getToSend());
        assertNotNull(outside.getMessage());
    }

    @Test
    void invalidInputIsNotSent() {
        for (String input : new String[]{"hello", "join", "join a!", "join Alice Bob", "answer 9",
                "answer", "start a b", "themes x"}) {
            InputTranslator.Translation translation = InputTranslator.translate(input, true);
            assertNull(translation.getToSend(), input);
            assertNotNull(translation.getMessage(), input);
        }
    }

    @Test
    void quitFlagIsSet() {
        assertTrue(InputTranslator.translate("quit", false).isQuit());
        assertTrue(InputTranslator.translate("exit", false).isQuit());
    }

    @Test
    void emptyInputDoesNothing() {
        InputTranslator.Translation translation = InputTranslator.translate("   ", false);
        assertNull(translation.getToSend());
        assertNull(translation.getMessage());
    }
}
