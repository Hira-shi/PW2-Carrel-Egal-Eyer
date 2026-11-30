package com.dai.protocol;

import org.junit.jupiter.api.Test;

import static com.dai.protocol.Command.Type.ANSWER;
import static com.dai.protocol.Command.Type.JOIN;
import static com.dai.protocol.Command.Type.QUIT;
import static com.dai.protocol.Command.Type.START;
import static com.dai.protocol.Command.Type.THEMES;
import static com.dai.protocol.ErrorCode.EMPTY_LINE;
import static com.dai.protocol.ErrorCode.INVALID_ANSWER;
import static com.dai.protocol.ErrorCode.INVALID_USERNAME;
import static com.dai.protocol.ErrorCode.LINE_TOO_LONG;
import static com.dai.protocol.ErrorCode.MALFORMED_SYNTAX;
import static com.dai.protocol.ErrorCode.UNKNOWN_COMMAND;
import static com.dai.protocol.ErrorCode.UNKNOWN_THEME;
import static com.dai.protocol.ProtocolConstants.MAX_LINE_BYTES;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Tests de {@link MessageParser} : syntaxe des commandes client et erreurs du protocole. */
class MessageParserTest {

    /** Analyseur testé. */
    private final MessageParser parser = new MessageParser();

    /** {@code JOIN} avec un pseudo valide est reconnu. */
    @Test
    void parsesJoin() {
        Command command = command("JOIN Alice");

        assertEquals(JOIN, command.getType());
        assertEquals("Alice", command.getArgument());
        assertNull(command.getChoice());
    }

    /** Un pseudo au mauvais format produit {@code INVALID_USERNAME}. */
    @Test
    void rejectsInvalidUsername() {
        assertEquals(INVALID_USERNAME, error("JOIN a!"));
        assertEquals(INVALID_USERNAME, error("JOIN ab"));
        assertEquals(INVALID_USERNAME, error("JOIN CestUnPseudoTropLong"));
    }

    /** Une commande inconnue ou une ligne vide produit l'erreur correspondante. */
    @Test
    void rejectsUnknownCommandAndEmptyLine() {
        assertEquals(UNKNOWN_COMMAND, error("HELLO"));
        assertEquals(UNKNOWN_COMMAND, error("join Alice"));
        assertEquals(EMPTY_LINE, error(""));
        assertEquals(EMPTY_LINE, error("\r"));
    }

    /** Des espaces en trop ou manquants produisent {@code MALFORMED_SYNTAX}. */
    @Test
    void rejectsBadSpacing() {
        assertEquals(MALFORMED_SYNTAX, error("JOIN  Alice"));
        assertEquals(MALFORMED_SYNTAX, error("JOIN Alice "));
        assertEquals(MALFORMED_SYNTAX, error(" JOIN Alice"));
        assertEquals(MALFORMED_SYNTAX, error("JOIN Alice Bob"));
    }

    /** {@code THEMES} et {@code QUIT} sont reconnus seulement sans argument. */
    @Test
    void parsesThemesAndQuitWithoutArguments() {
        assertEquals(THEMES, command("THEMES").getType());
        assertEquals(QUIT, command("QUIT").getType());
        assertEquals(MALFORMED_SYNTAX, error("THEMES geo"));
        assertEquals(MALFORMED_SYNTAX, error("QUIT now"));
    }

    /** {@code START} accepte au plus un thème, mis en minuscules. */
    @Test
    void parsesStartWithOptionalThemeOnly() {
        Command all = command("START");
        assertEquals(START, all.getType());
        assertNull(all.getArgument());

        Command geo = command("START Geo");
        assertEquals(START, geo.getType());
        assertEquals("geo", geo.getArgument());

        assertEquals(MALFORMED_SYNTAX, error("START geo europe"));
        assertEquals(UNKNOWN_THEME, error("START café"));
    }

    /** {@code ANSWER} n'accepte qu'un nombre entre 1 et 4. */
    @Test
    void parsesAnswerRange() {
        Command answer = command("ANSWER 2");
        assertEquals(ANSWER, answer.getType());
        assertEquals(2, answer.getChoice().intValue());

        assertEquals(INVALID_ANSWER, error("ANSWER 9"));
        assertEquals(INVALID_ANSWER, error("ANSWER 0"));
        assertEquals(INVALID_ANSWER, error("ANSWER x"));
        assertEquals(MALFORMED_SYNTAX, error("ANSWER 1 2"));
    }

    /** Une ligne plus longue que la limite produit {@code LINE_TOO_LONG}. */
    @Test
    void rejectsLineLongerThanLimit() {
        assertEquals(LINE_TOO_LONG, error("JOIN " + "a".repeat(MAX_LINE_BYTES)));
    }

    /** La ligne {@code ERROR} reprend le code et la description de la spécification. */
    @Test
    void errorLineUsesSpecDescription() {
        assertEquals("ERROR 1 Malformed syntax", MALFORMED_SYNTAX.line());
        assertEquals("ERROR 6 Invalid answer choice", INVALID_ANSWER.line());
        assertEquals("ERROR 9 Unknown theme", UNKNOWN_THEME.line());
    }

    /**
     * Analyse une ligne qui doit être valide.
     *
     * @param line ligne à analyser
     * @return la commande reconnue
     */
    private Command command(String line) {
        ParseResult result = parser.parse(line);
        assertTrue(result.isSuccess(), () -> "Commande attendue pour : " + line);
        return result.getCommand();
    }

    /**
     * Analyse une ligne qui doit être en erreur.
     *
     * @param line ligne à analyser
     * @return l'erreur détectée
     */
    private ErrorCode error(String line) {
        ParseResult result = parser.parse(line);
        assertFalse(result.isSuccess(), () -> "Erreur attendue pour : " + line);
        return result.getError();
    }
}
