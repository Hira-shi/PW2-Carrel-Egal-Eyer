package com.dai.protocol;

import java.util.Objects;

/**
 * Résultat de l'analyse d'une ligne par {@link MessageParser} : soit une {@link Command},
 * soit une {@link ErrorCode}, jamais les deux.
 */
public class ParseResult {

    /** Commande reconnue, ou {@code null} en cas d'erreur. */
    private final Command command;
    /** Erreur détectée, ou {@code null} en cas de succès. */
    private final ErrorCode error;

    /**
     * Crée un résultat. Utiliser {@link #success(Command)} ou {@link #failure(ErrorCode)}.
     *
     * @param command commande reconnue, ou {@code null}
     * @param error   erreur détectée, ou {@code null}
     */
    private ParseResult(Command command, ErrorCode error) {
        this.command = command;
        this.error = error;
    }

    /**
     * Crée un résultat valide.
     *
     * @param command commande reconnue
     * @return le résultat
     * @throws NullPointerException si {@code command} est {@code null}
     */
    public static ParseResult success(Command command) {
        return new ParseResult(Objects.requireNonNull(command, "command"), null);
    }

    /**
     * Crée un résultat en erreur.
     *
     * @param error erreur à renvoyer au client
     * @return le résultat
     * @throws NullPointerException si {@code error} est {@code null}
     */
    public static ParseResult failure(ErrorCode error) {
        return new ParseResult(null, Objects.requireNonNull(error, "error"));
    }

    /**
     * Indique si l'analyse a réussi.
     *
     * @return {@code true} si une commande a été reconnue
     */
    public boolean isSuccess() {
        return error == null;
    }

    /**
     * Retourne la commande reconnue.
     *
     * @return la commande
     * @throws IllegalStateException si le résultat est une erreur
     */
    public Command getCommand() {
        if (!isSuccess()) {
            throw new IllegalStateException("Résultat en erreur : aucune commande");
        }
        return command;
    }

    /**
     * Retourne l'erreur détectée.
     *
     * @return l'erreur
     * @throws IllegalStateException si le résultat est valide
     */
    public ErrorCode getError() {
        if (isSuccess()) {
            throw new IllegalStateException("Résultat valide : aucune erreur");
        }
        return error;
    }
}
