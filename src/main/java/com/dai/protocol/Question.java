package com.dai.protocol;

import java.util.List;
import java.util.Objects;

import static com.dai.protocol.ProtocolConstants.MAX_CHOICE;
import static com.dai.protocol.ProtocolConstants.MIN_CHOICE;
import static com.dai.protocol.ProtocolConstants.THEME_PATTERN;

/**
 * Question à choix multiple de la banque de questions.
 *
 * <p>Une question est immuable et toujours valide : son thème respecte
 * {@link ProtocolConstants#THEME_PATTERN}, elle a exactement quatre choix, et ni l'énoncé ni
 * les choix ne contiennent de caractère qui casserait la ligne {@code QUESTION} du protocole
 * ({@code |}, caractères de contrôle, espaces en début ou fin).</p>
 */
public final class Question {

    /** Thème de la question, en minuscules. */
    private final String theme;
    /** Énoncé de la question. */
    private final String text;
    /** Les quatre choix de réponse, dans l'ordre d'affichage. */
    private final List<String> choices;
    /** Numéro de la bonne réponse, entre {@link ProtocolConstants#MIN_CHOICE} et {@link ProtocolConstants#MAX_CHOICE}. */
    private final int correctChoice;

    /**
     * Crée une question en validant tous ses champs.
     *
     * @param theme         thème de la question, au format {@link ProtocolConstants#THEME_PATTERN}
     * @param text          énoncé de la question
     * @param choices       exactement quatre choix de réponse
     * @param correctChoice numéro de la bonne réponse, de 1 à 4
     * @throws NullPointerException     si {@code theme}, {@code text} ou {@code choices} est {@code null}
     * @throws IllegalArgumentException si un champ ne respecte pas le format attendu
     */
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

    /**
     * Retourne le thème de la question.
     *
     * @return le thème, en minuscules
     */
    public String getTheme() {
        return theme;
    }

    /**
     * Retourne l'énoncé de la question.
     *
     * @return l'énoncé
     */
    public String getText() {
        return text;
    }

    /**
     * Retourne les choix de réponse.
     *
     * @return une liste non modifiable de quatre choix
     */
    public List<String> getChoices() {
        return choices;
    }

    /**
     * Retourne le numéro de la bonne réponse.
     *
     * @return le numéro, de 1 à 4
     */
    public int getCorrectChoice() {
        return correctChoice;
    }

    /**
     * Vérifie qu'un énoncé ou un choix peut être envoyé dans une ligne {@code QUESTION}.
     *
     * @param label nom du champ, utilisé dans le message d'erreur
     * @param value texte à vérifier
     * @throws IllegalArgumentException si le texte est vide, bordé d'espaces, ou contient
     *                                  {@code |} ou un caractère de contrôle
     */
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
