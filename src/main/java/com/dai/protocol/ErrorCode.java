package com.dai.protocol;

/**
 * Erreurs du protocole renvoyées par le serveur sous la forme {@code ERROR <code> <description>}.
 *
 * <p>Plusieurs erreurs peuvent partager le même code numérique (toutes les erreurs de
 * syntaxe utilisent le code {@code 1}) : seule la description les distingue.</p>
 *
 * <p>Source : les codes et descriptions sont ceux de {@code docs/PROTOCOL.md}.</p>
 */
public enum ErrorCode {

    /** Le premier mot de la ligne n'est pas une commande connue. */
    UNKNOWN_COMMAND(1, "Unknown command"),
    /** Mauvais nombre d'arguments ou espaces en trop. */
    MALFORMED_SYNTAX(1, "Malformed syntax"),
    /** La ligne reçue est vide. */
    EMPTY_LINE(1, "Empty line"),
    /** La ligne dépasse {@link ProtocolConstants#MAX_LINE_BYTES} octets. */
    LINE_TOO_LONG(1, "Line too long"),
    /** La ligne contient des octets UTF-8 invalides. */
    INVALID_UTF8(1, "Invalid UTF-8"),
    /** La commande n'est pas autorisée dans l'état actuel de la session. */
    COMMAND_NOT_ALLOWED(2, "Command not allowed in current state"),
    /** Le pseudo est déjà utilisé par un autre joueur (sans tenir compte de la casse). */
    USERNAME_TAKEN(3, "Username already taken"),
    /** Le pseudo ne respecte pas {@link ProtocolConstants#USERNAME_PATTERN}. */
    INVALID_USERNAME(4, "Invalid username format"),
    /** Il faut au moins deux joueurs dans le lobby pour lancer une partie. */
    NOT_ENOUGH_PLAYERS(5, "Not enough players to start"),
    /** Le choix de réponse n'est pas un entier entre 1 et 4. */
    INVALID_ANSWER(6, "Invalid answer choice"),
    /** Le joueur a déjà répondu à la question en cours. */
    ALREADY_ANSWERED(7, "Already answered this question"),
    /** Une partie est déjà en cours. */
    GAME_IN_PROGRESS(8, "Game already in progress"),
    /** Le thème demandé n'existe pas dans la banque de questions. */
    UNKNOWN_THEME(9, "Unknown theme");

    /** Code numérique envoyé au client. */
    private final int code;
    /** Description en anglais envoyée au client. */
    private final String description;

    /**
     * Associe un code et une description à une erreur.
     *
     * @param code        code numérique du protocole
     * @param description description envoyée après le code
     */
    ErrorCode(int code, String description) {
        this.code = code;
        this.description = description;
    }

    /**
     * Retourne le code numérique de l'erreur.
     *
     * @return le code, entre 1 et 9
     */
    public int code() {
        return code;
    }

    /**
     * Retourne la description de l'erreur.
     *
     * @return la description, en anglais
     */
    public String description() {
        return description;
    }

    /**
     * Construit la ligne du protocole à envoyer au client.
     *
     * @return la ligne {@code ERROR <code> <description>}, sans le {@code \n}
     */
    public String line() {
        return "ERROR " + code + " " + description;
    }
}
