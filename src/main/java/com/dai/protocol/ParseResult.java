package com.dai.protocol;

import java.util.Objects;

public class ParseResult {

    private final Command command;
    private final ErrorCode error;

    private ParseResult(Command command, ErrorCode error) {
        this.command = command;
        this.error = error;
    }

    public static ParseResult success(Command command) {
        return new ParseResult(Objects.requireNonNull(command, "command"), null);
    }

    public static ParseResult failure(ErrorCode error) {
        return new ParseResult(null, Objects.requireNonNull(error, "error"));
    }

    public boolean isSuccess() {
        return error == null;
    }

    public Command getCommand() {
        if (!isSuccess()) {
            throw new IllegalStateException("Résultat en erreur : aucune commande");
        }
        return command;
    }

    public ErrorCode getError() {
        if (isSuccess()) {
            throw new IllegalStateException("Résultat valide : aucune erreur");
        }
        return error;
    }
}
