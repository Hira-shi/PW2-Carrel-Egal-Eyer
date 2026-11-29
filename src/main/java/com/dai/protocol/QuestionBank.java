package com.dai.protocol;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Random;

import static com.dai.protocol.ProtocolConstants.QUESTIONS_PER_GAME;

public final class QuestionBank {

    public static final String DEFAULT_RESOURCE = "questions.txt";
    private static final String SEPARATOR = "\\|";

    private final List<Question> questions;
    private final Random random;

    public static QuestionBank load() {
        return load(DEFAULT_RESOURCE);
    }

    public static QuestionBank load(String resourceName) {
        Objects.requireNonNull(resourceName, "resourceName");
        InputStream input = QuestionBank.class.getClassLoader().getResourceAsStream(resourceName);
        if (input == null) {
            throw new IllegalStateException("Ressource introuvable : " + resourceName);
        }
        return load(input);
    }

    public static QuestionBank load(InputStream input) {
        return load(input, new Random());
    }

    public static QuestionBank load(InputStream input, Random random) {
        Objects.requireNonNull(input, "input");
        Objects.requireNonNull(random, "random");
        List<Question> parsed = new ArrayList<>();

        try (BufferedReader reader = new BufferedReader(new InputStreamReader(input, StandardCharsets.UTF_8))) {
            String line;
            int lineNumber = 0;
            while ((line = reader.readLine()) != null) {
                lineNumber++;
                if (line.isBlank()) {
                    continue;
                }

                String[] fields = line.split(SEPARATOR, -1);
                if (fields.length != 7) {
                    throw invalid(lineNumber,
                            "7 champs attendus : theme|texte|c1|c2|c3|c4|bonneReponse");
                }

                String theme = fields[0].toLowerCase(Locale.ROOT);
                int correctChoice;
                try {
                    correctChoice = Integer.parseInt(fields[6]);
                } catch (NumberFormatException e) {
                    throw invalid(lineNumber, "index de bonne réponse invalide", e);
                }

                List<String> choices = List.of(fields[2], fields[3], fields[4], fields[5]);
                try {
                    parsed.add(new Question(theme, fields[1], choices, correctChoice));
                } catch (IllegalArgumentException e) {
                    throw invalid(lineNumber, e.getMessage(), e);
                }
            }
        } catch (IOException e) {
            throw new IllegalStateException("Lecture de la banque de questions impossible", e);
        }

        if (parsed.isEmpty()) {
            throw new IllegalArgumentException("La banque de questions est vide");
        }
        return new QuestionBank(parsed, random);
    }

    QuestionBank(List<Question> questions, Random random) {
        this.questions = List.copyOf(questions);
        this.random = Objects.requireNonNull(random, "random");
    }

    public List<Question> questions() {
        return questions;
    }

    public List<String> themes() {
        return questions.stream()
                .map(Question::getTheme)
                .distinct()
                .sorted()
                .toList();
    }

    public boolean hasTheme(String theme) {
        return theme != null && themes().contains(theme.toLowerCase(Locale.ROOT));
    }

    public List<Question> pickQuestions() {
        return pickQuestions(null);
    }

    /**
     * Tire au hasard le nombre de questions par défaut
     * ({@link ProtocolConstants#QUESTIONS_PER_GAME}).
     *
     * @param theme thème des questions, ou {@code null} pour tirer dans toute la banque
     * @return les questions tirées, au plus {@code QUESTIONS_PER_GAME}
     */
    public List<Question> pickQuestions(String theme) {
        return pickQuestions(theme, QUESTIONS_PER_GAME);
    }

    /**
     * Tire au hasard un nombre donné de questions.
     *
     * @param theme thème des questions, ou {@code null} pour tirer dans toute la banque
     * @param count nombre de questions voulues
     * @return les questions tirées : moins de {@code count} si le thème n'en contient pas assez,
     *         et une liste vide si {@code count <= 0} ou si le thème n'existe pas
     */
    public List<Question> pickQuestions(String theme, int count) {
        return select(theme, count, random);
    }

    public List<Question> select(String theme, int count, Random random) {
        Objects.requireNonNull(random, "random");
        if (count <= 0) {
            return List.of();
        }

        String wantedTheme = theme == null ? null : theme.toLowerCase(Locale.ROOT);
        List<Question> candidates = new ArrayList<>();
        for (Question question : questions) {
            if (wantedTheme == null || question.getTheme().equals(wantedTheme)) {
                candidates.add(question);
            }
        }

        Collections.shuffle(candidates, random);
        return List.copyOf(candidates.subList(0, Math.min(count, candidates.size())));
    }

    private static IllegalArgumentException invalid(int lineNumber, String message) {
        return new IllegalArgumentException("Banque de questions, ligne " + lineNumber + " : " + message);
    }

    private static IllegalArgumentException invalid(int lineNumber, String message, Throwable cause) {
        return new IllegalArgumentException(invalid(lineNumber, message).getMessage(), cause);
    }
}
