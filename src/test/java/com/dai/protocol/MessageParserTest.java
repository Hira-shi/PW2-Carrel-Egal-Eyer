package com.dai.protocol;

import org.junit.jupiter.api.Test;

import static com.dai.protocol.Command.Type.ANSWER;
import static com.dai.protocol.Command.Type.JOIN;
import static com.dai.protocol.Command.Type.QUIT;
import static com.dai.protocol.Command.Type.START;
import static com.dai.protocol.Command.Type.THEMES;
import static com.dai.protocol.ErrorCode.EMPTY_LINE;
import static com.dai.protocol.ErrorCode.INVALID_ANSWER;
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

    /**
     * Le format du pseudo n'est pas vérifié par l'analyseur : c'est la partie qui le fait, après
     * avoir vérifié l'état de la session (section 7.2).
     */
    @Test
    void leavesUsernameValidationToGame() {
        assertEquals("a!", command("JOIN a!").getArgument());
        assertEquals("ab", command("JOIN ab").getArgument());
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
        // L'existence du thème est vérifiée par la partie, après l'état de la session.
        assertEquals("!x", command("START !x").getArgument());
    }

    /**
     * {@code ANSWER} exige un seul argument ; un choix qui n'est pas un seul chiffre (zéro en
     * tête compris) donne une commande sans choix, que la partie rejette avec {@code ERROR 6}.
     */
    @Test
    void parsesAnswerChoice() {
        Command answer = command("ANSWER 2");
        assertEquals(ANSWER, answer.getType());
        assertEquals(2, answer.getChoice().intValue());

        assertEquals(9, command("ANSWER 9").getChoice().intValue());
        assertNull(command("ANSWER x").getChoice());
        assertNull(command("ANSWER 01").getChoice());
        assertNull(command("ANSWER 12").getChoice());
        assertEquals(MALFORMED_SYNTAX, error("ANSWER"));
        assertEquals(MALFORMED_SYNTAX, error("ANSWER 1 2"));
    }

    /** La limite de 1024 octets compte le {@code \n} final et un éventuel {@code \r}. */
    @Test
    void rejectsLineLongerThanLimit() {
        String longest = "JOIN " + "a".repeat(MAX_LINE_BYTES - 1 - "JOIN ".length());
        assertEquals(JOIN, command(longest).getType());
        assertEquals(LINE_TOO_LONG, error(longest + "a"));
        assertEquals(LINE_TOO_LONG, error(longest + "\r"));
        // é occupe 2 octets en UTF-8 : la limite porte sur les octets, pas sur les caractères.
        assertEquals(LINE_TOO_LONG, error("JOIN " + "é".repeat(MAX_LINE_BYTES / 2)));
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
