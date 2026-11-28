package com.dai.protocol;

import java.util.List;
import java.util.Objects;

import static com.dai.protocol.ProtocolConstants.MAX_CHOICE;
import static com.dai.protocol.ProtocolConstants.MIN_CHOICE;
import static com.dai.protocol.ProtocolConstants.THEME_PATTERN;

public final class Question {

    private final String theme;
    private final String text;
    private final List<String> choices;
    private final int correctChoice;

    public Question(String theme, String text, List<String> choices, int correctChoice) {
        Objects.requireNonNull(theme, "theme");
        Objects.requireNonNull(text, "text");
        Objects.requireNonNull(choices, "choices");

        if (!THEME_PATTERN.matcher(theme).matches()) {
            throw new IllegalArgumentException("Thème invalide : " + theme);
        }
        validateText("énoncé", text);
        if (choices.size() != 4) {
            throw new IllegalArgumentException("Une question doit avoir exactement 4 choix");
        }
        for (String choice : choices) {
            validateText("choix", choice);
        }
        if (correctChoice < MIN_CHOICE || correctChoice > MAX_CHOICE) {
            throw new IllegalArgumentException("Index de bonne réponse invalide : " + correctChoice);
        }

        this.theme = theme;
        this.text = text;
        this.choices = List.copyOf(choices);
        this.correctChoice = correctChoice;
    }

    public String getTheme() {
        return theme;
    }

    public String getText() {
        return text;
    }

    public List<String> getChoices() {
        return choices;
    }

    public int getCorrectChoice() {
        return correctChoice;
    }

    private static void validateText(String label, String value) {
        if (value.isEmpty() || value.charAt(0) == ' ' || value.charAt(value.length() - 1) == ' ') {
            throw new IllegalArgumentException(label + " vide ou bordé d'espaces : " + value);
        }
        for (int i = 0; i < value.length(); i++) {
            char character = value.charAt(i);
            if (character == '|' || character <= 0x1F || character == 0x7F) {
                throw new IllegalArgumentException(label + " contient un caractère interdit : " + value);
            }
        }
    }
}
