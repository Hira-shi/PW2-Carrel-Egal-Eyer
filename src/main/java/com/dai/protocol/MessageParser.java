package com.dai.protocol;

import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Objects;

import static com.dai.protocol.ErrorCode.EMPTY_LINE;
import static com.dai.protocol.ErrorCode.LINE_TOO_LONG;
import static com.dai.protocol.ErrorCode.MALFORMED_SYNTAX;
import static com.dai.protocol.ErrorCode.UNKNOWN_COMMAND;
import static com.dai.protocol.ParseResult.failure;
import static com.dai.protocol.ParseResult.success;
import static com.dai.protocol.ProtocolConstants.MAX_LINE_BYTES;

/**
 * Analyse une ligne envoyée par un client et la transforme en {@link Command}.
 *
 * <p>L'analyse est purement syntaxique : elle vérifie le nom de la commande, les espaces et le
 * nombre d'arguments ({@code ERROR 1}). La validité des paramètres (format du pseudo, choix
 * {@code 1..4}, existence du thème) est contrôlée ensuite par {@link com.dai.game.Game}, après
 * l'état de la session, comme l'impose l'ordre de vérification du protocole (section 7.2). Les
 * noms de commandes sont sensibles à la casse et les arguments sont séparés par exactement un
 * espace.</p>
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
     * Analyse une commande {@code JOIN <pseudo>}. Le format du pseudo est vérifié par
     * {@link com.dai.game.Game}, après l'état de la session.
     *
     * @param parts mots de la ligne, le premier étant {@code JOIN}
     * @return la commande, ou {@link ErrorCode#MALFORMED_SYNTAX}
     */
    private ParseResult parseJoin(String[] parts) {
        if (parts.length != 2) {
            return failure(MALFORMED_SYNTAX);
        }
        return success(Command.join(parts[1]));
    }

    /**
     * Analyse une commande {@code START [theme]}. Le thème est mis en minuscules ; son existence
     * est vérifiée par {@link com.dai.game.Game}, après l'état de la session.
     *
     * @param parts mots de la ligne, le premier étant {@code START}
     * @return la commande, ou {@link ErrorCode#MALFORMED_SYNTAX}
     */
    private ParseResult parseStart(String[] parts) {
        if (parts.length > 2) {
            return failure(MALFORMED_SYNTAX);
        }
        if (parts.length == 1) {
            return success(Command.start(null));
        }

        return success(Command.start(parts[1].toLowerCase(Locale.ROOT)));
    }

    /**
     * Analyse une commande {@code ANSWER <choix>}. Un choix qui n'est pas un entier donne une
     * commande sans choix ({@code null}) : {@link com.dai.game.Game} renvoie alors
     * {@code ERROR 6} après avoir vérifié l'état de la session, comme pour un entier hors de
     * {@code 1..4}.
     *
     * @param parts mots de la ligne, le premier étant {@code ANSWER}
     * @return la commande, ou {@link ErrorCode#MALFORMED_SYNTAX}
     */
    private ParseResult parseAnswer(String[] parts) {
        if (parts.length != 2) {
            return failure(MALFORMED_SYNTAX);
        }
        Integer choice = null;
        if (parts[1].matches("[0-9]+")) {
            try {
                choice = Integer.parseInt(parts[1]);
            } catch (NumberFormatException e) {
                choice = null;
            }
        }
        return success(Command.answer(choice));
    }
}
