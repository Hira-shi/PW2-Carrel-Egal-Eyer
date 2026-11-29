package com.dai.protocol;

import java.util.Objects;

public class Command {

    public enum Type { JOIN, THEMES, START, ANSWER, QUIT }

    private final Type type;
    private final String argument; // username ou thème (peut être null)
    private final Integer choice;  // pour ANSWER (peut être null)

    public Command(Type type, String argument, Integer choice) {
        this.type = Objects.requireNonNull(type, "type");
        this.argument = argument;
        this.choice = choice;
    }

    public static Command join(String username) {
        return new Command(Type.JOIN, username, null);
    }

    public static Command themes() {
        return new Command(Type.THEMES, null, null);
    }

    public static Command start(String theme) {
        return new Command(Type.START, theme, null);
    }

    public static Command answer(int choice) {
        return new Command(Type.ANSWER, null, choice);
    }

    public static Command quit() {
        return new Command(Type.QUIT, null, null);
    }

    public Type getType() {
        return type;
    }

    public String getArgument() {
        return argument;
    }

    public Integer getChoice() {
        return choice;
    }
}
