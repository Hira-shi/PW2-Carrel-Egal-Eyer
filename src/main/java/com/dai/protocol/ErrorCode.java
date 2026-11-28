package com.dai.protocol;

public enum ErrorCode {

    UNKNOWN_COMMAND(1, "Unknown command"),
    MALFORMED_SYNTAX(1, "Malformed syntax"),
    EMPTY_LINE(1, "Empty line"),
    LINE_TOO_LONG(1, "Line too long"),
    INVALID_UTF8(1, "Invalid UTF-8"),
    COMMAND_NOT_ALLOWED(2, "Command not allowed in current state"),
    USERNAME_TAKEN(3, "Username already taken"),
    INVALID_USERNAME(4, "Invalid username format"),
    NOT_ENOUGH_PLAYERS(5, "Not enough players to start"),
    INVALID_ANSWER(6, "Invalid answer choice"),
    ALREADY_ANSWERED(7, "Already answered this question"),
    GAME_IN_PROGRESS(8, "Game already in progress"),
    UNKNOWN_THEME(9, "Unknown theme");

    private final int code;
    private final String description;

    ErrorCode(int code, String description) {
        this.code = code;
        this.description = description;
    }

    public int code() {
        return code;
    }

    public String description() {
        return description;
    }

    public String line() {
        return "ERROR " + code + " " + description;
    }
}
