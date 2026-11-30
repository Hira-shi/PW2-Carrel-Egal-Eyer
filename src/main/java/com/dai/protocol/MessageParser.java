package com.dai.protocol;

import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Objects;

import static com.dai.protocol.ErrorCode.EMPTY_LINE;
import static com.dai.protocol.ErrorCode.INVALID_ANSWER;
import static com.dai.protocol.ErrorCode.INVALID_USERNAME;
import static com.dai.protocol.ErrorCode.LINE_TOO_LONG;
import static com.dai.protocol.ErrorCode.MALFORMED_SYNTAX;
import static com.dai.protocol.ErrorCode.UNKNOWN_COMMAND;
import static com.dai.protocol.ErrorCode.UNKNOWN_THEME;
import static com.dai.protocol.ParseResult.failure;
import static com.dai.protocol.ParseResult.success;
import static com.dai.protocol.ProtocolConstants.MAX_CHOICE;
import static com.dai.protocol.ProtocolConstants.MAX_LINE_BYTES;
import static com.dai.protocol.ProtocolConstants.MIN_CHOICE;
import static com.dai.protocol.ProtocolConstants.THEME_PATTERN;
import static com.dai.protocol.ProtocolConstants.USERNAME_PATTERN;

/**
 * Analyse une ligne envoyée par un client et la transforme en {@link Command}.
 *
 * <p>L'analyse est purement syntaxique : elle vérifie le nom de la commande, le nombre
 * d'arguments et leur format, mais pas si la commande est permise dans l'état courant de la
 * partie (c'est le rôle de {@link com.dai.game.Game}). Les noms de commandes sont sensibles à la
 * casse et les arguments sont séparés par exactement un espace.</p>
 *
 * <p>Cette classe est sans état : une même instance peut être partagée entre threads.</p>
 */
public final class MessageParser {

    /**
     * Crée un analyseur de messages.
     */
    public MessageParser() {
    }

    /**
     * Analyse une ligne reçue d'un client.
     *
     * <p>Un éventuel {@code \r} final est retiré avant l'analyse.</p>
     *
     * @param line ligne reçue, sans le {@code \n}
     * @return la commande reconnue, ou l'erreur du protocole à renvoyer au client
     * @throws NullPointerException si {@code line} est {@code null}
     */
    public ParseResult parse(String line) {
        Objects.requireNonNull(line, "line");

        String cleaned = line.endsWith("\r") ? line.substring(0, line.length() - 1) : line;
        if (cleaned.isEmpty()) {
            return failure(EMPTY_LINE);
        }
        if (cleaned.getBytes(StandardCharsets.UTF_8).length > MAX_LINE_BYTES) {
            return failure(LINE_TOO_LONG);
        }

        String[] parts = cleaned.split(" ", -1);
        for (String part : parts) {
            if (part.isEmpty()) {
                return failure(MALFORMED_SYNTAX);
            }
        }

        return switch (parts[0]) {
            case "JOIN" -> parseJoin(parts);
            case "THEMES" -> parts.length == 1 ? success(Command.themes()) : failure(MALFORMED_SYNTAX);
            case "START" -> parseStart(parts);
            case "ANSWER" -> parseAnswer(parts);
            case "QUIT" -> parts.length == 1 ? success(Command.quit()) : failure(MALFORMED_SYNTAX);
            default -> failure(UNKNOWN_COMMAND);
        };
    }

    /**
     * Analyse une commande {@code JOIN <pseudo>}.
     *
     * @param parts mots de la ligne, le premier étant {@code JOIN}
     * @return la commande, ou {@link ErrorCode#MALFORMED_SYNTAX} / {@link ErrorCode#INVALID_USERNAME}
     */
    private ParseResult parseJoin(String[] parts) {
        if (parts.length != 2) {
            return failure(MALFORMED_SYNTAX);
        }
        if (!USERNAME_PATTERN.matcher(parts[1]).matches()) {
            return failure(INVALID_USERNAME);
        }
        return success(Command.join(parts[1]));
    }

    /**
     * Analyse une commande {@code START [theme]}. Le thème est mis en minuscules.
     *
     * @param parts mots de la ligne, le premier étant {@code START}
     * @return la commande, ou {@link ErrorCode#MALFORMED_SYNTAX} / {@link ErrorCode#UNKNOWN_THEME}
     */
    private ParseResult parseStart(String[] parts) {
        if (parts.length > 2) {
            return failure(MALFORMED_SYNTAX);
        }
        if (parts.length == 1) {
            return success(Command.start(null));
        }

        String theme = parts[1].toLowerCase(Locale.ROOT);
        if (!THEME_PATTERN.matcher(theme).matches()) {
            return failure(UNKNOWN_THEME);
        }
        return success(Command.start(theme));
    }

    /**
     * Analyse une commande {@code ANSWER <choix>}.
     *
     * @param parts mots de la ligne, le premier étant {@code ANSWER}
     * @return la commande, ou {@link ErrorCode#MALFORMED_SYNTAX} / {@link ErrorCode#INVALID_ANSWER}
     */
    private ParseResult parseAnswer(String[] parts) {
        if (parts.length != 2) {
            return failure(MALFORMED_SYNTAX);
        }
        if (!parts[1].matches("[0-9]+")) {
            return failure(INVALID_ANSWER);
        }

        int choice;
        try {
            choice = Integer.parseInt(parts[1]);
        } catch (NumberFormatException e) {
            return failure(INVALID_ANSWER);
        }
        if (choice < MIN_CHOICE || choice > MAX_CHOICE) {
            return failure(INVALID_ANSWER);
        }
        return success(Command.answer(choice));
    }
}
