package com.dai.protocol;

import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Objects;

import java.util.regex.Pattern;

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
 * <p>L'analyse est purement syntaxique (étapes 1 et 2 de la section 7.2 de
 * {@code docs/PROTOCOL.md}) : elle vérifie la taille de la ligne, le nom de la commande,
 * les espaces et le nombre d'arguments. Elle ne vérifie ni l'état de la session (étape 3) ni
 * la validité métier des paramètres (étape 4 : format du pseudo, choix {@code 1..4},
 * existence du thème) : ces contrôles sont faits par {@link com.dai.game.Game}, dans cet
 * ordre, pour que par exemple {@code JOIN a!} envoyé depuis le lobby reçoive {@code ERROR 2}
 * et non {@code ERROR 4}. Les noms de commandes sont sensibles à la casse et les arguments
 * sont séparés par exactement un espace.</p>
 *
 * <p>Cette classe est sans état : une même instance peut être partagée entre threads.</p>
 */
public final class MessageParser {

    /** Format d'un choix de réponse valide : un seul chiffre, sans zéro en tête. */
    private static final Pattern CHOICE_PATTERN = Pattern.compile("[0-9]");

    /**
     * Crée un analyseur de messages.
     */
    public MessageParser() {
    }

    /**
     * Analyse une ligne reçue d'un client.
     *
     * <p>La taille est vérifiée sur la ligne telle que reçue, en comptant le {@code \n} qui
     * la termine (section 4). Un éventuel {@code \r} final est ensuite retiré avant l'analyse.</p>
     *
     * @param line ligne reçue, sans le {@code \n}
     * @return la commande reconnue, ou l'erreur du protocole à renvoyer au client
     * @throws NullPointerException si {@code line} est {@code null}
     */
    public ParseResult parse(String line) {
        Objects.requireNonNull(line, "line");

        if (line.getBytes(StandardCharsets.UTF_8).length + 1 > MAX_LINE_BYTES) {
            return failure(LINE_TOO_LONG);
        }
        String cleaned = line.endsWith("\r") ? line.substring(0, line.length() - 1) : line;
        if (cleaned.isEmpty()) {
            return failure(EMPTY_LINE);
        }

        String[] parts = cleaned.split(" ", -1);
        for (String part : parts) {
            if (part.isEmpty()) {
                return failure(MALFORMED_SYNTAX);
            }
        }

        return switch (parts[0]) {
            case "JOIN" -> parts.length == 2 ? success(Command.join(parts[1])) : failure(MALFORMED_SYNTAX);
            case "THEMES" -> parts.length == 1 ? success(Command.themes()) : failure(MALFORMED_SYNTAX);
            case "START" -> parseStart(parts);
            case "ANSWER" -> parseAnswer(parts);
            case "QUIT" -> parts.length == 1 ? success(Command.quit()) : failure(MALFORMED_SYNTAX);
            default -> failure(UNKNOWN_COMMAND);
        };
    }

    /**
     * Analyse une commande {@code START [theme]}. Le thème est mis en minuscules ; son
     * existence est vérifiée plus tard par la partie.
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
     * Analyse une commande {@code ANSWER <choix>}.
     *
     * <p>Un choix qui n'est pas un seul chiffre (par exemple {@code x} ou {@code 01}) donne une
     * commande sans choix ({@link Command#getChoice()} vaut {@code null}) : la partie répond
     * alors {@code ERROR 6}, mais seulement après avoir vérifié l'état de la session.</p>
     *
     * @param parts mots de la ligne, le premier étant {@code ANSWER}
     * @return la commande, ou {@link ErrorCode#MALFORMED_SYNTAX}
     */
    private ParseResult parseAnswer(String[] parts) {
        if (parts.length != 2) {
            return failure(MALFORMED_SYNTAX);
        }
        if (!CHOICE_PATTERN.matcher(parts[1]).matches()) {
            return success(Command.invalidAnswer());
        }
        return success(Command.answer(Integer.parseInt(parts[1])));
    }
}
