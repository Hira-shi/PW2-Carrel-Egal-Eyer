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

/**
 * Banque de questions du quiz, chargée depuis un fichier texte.
 *
 * <p>Le fichier contient une question par ligne, au format
 * {@code theme|texte|choix1|choix2|choix3|choix4|bonneReponse}. Les lignes vides sont ignorées
 * et les thèmes sont mis en minuscules. Une ligne invalide fait échouer tout le chargement,
 * avec un message qui donne son numéro.</p>
 *
 * <p>Une banque est immuable après son chargement ; seul le tirage aléatoire utilise un
 * {@link Random} interne.</p>
 */
public final class QuestionBank {

    /** Nom de la ressource du classpath chargée par défaut. */
    public static final String DEFAULT_RESOURCE = "questions.txt";
    /** Séparateur des champs d'une ligne, sous forme d'expression régulière. */
    private static final String SEPARATOR = "\\|";

    /** Toutes les questions de la banque, dans l'ordre du fichier. */
    private final List<Question> questions;
    /** Générateur utilisé par {@link #pickQuestions(String, int)}. */
    private final Random random;

    /**
     * Charge la banque par défaut ({@value #DEFAULT_RESOURCE}) depuis le classpath.
     *
     * @return la banque chargée
     * @throws IllegalStateException    si la ressource est introuvable ou illisible
     * @throws IllegalArgumentException si le fichier est vide ou contient une ligne invalide
     */
    public static QuestionBank load() {
        return load(DEFAULT_RESOURCE);
    }

    /**
     * Charge une banque depuis une ressource du classpath.
     *
     * @param resourceName nom de la ressource, par exemple {@code "questions.txt"}
     * @return la banque chargée
     * @throws NullPointerException     si {@code resourceName} est {@code null}
     * @throws IllegalStateException    si la ressource est introuvable ou illisible
     * @throws IllegalArgumentException si le fichier est vide ou contient une ligne invalide
     */
    public static QuestionBank load(String resourceName) {
        Objects.requireNonNull(resourceName, "resourceName");
        InputStream input = QuestionBank.class.getClassLoader().getResourceAsStream(resourceName);
        if (input == null) {
            throw new IllegalStateException("Ressource introuvable : " + resourceName);
        }
        return load(input);
    }

    /**
     * Charge une banque depuis un flux UTF-8, avec un tirage aléatoire non reproductible.
     *
     * @param input flux à lire, fermé à la fin du chargement
     * @return la banque chargée
     * @throws IllegalStateException    si le flux est illisible
     * @throws IllegalArgumentException si le contenu est vide ou contient une ligne invalide
     */
    public static QuestionBank load(InputStream input) {
        return load(input, new Random());
    }

    /**
     * Charge une banque depuis un flux UTF-8, avec un générateur aléatoire donné
     * (utile pour des tests reproductibles).
     *
     * @param input  flux à lire, fermé à la fin du chargement
     * @param random générateur utilisé pour tirer les questions
     * @return la banque chargée
     * @throws NullPointerException     si {@code input} ou {@code random} est {@code null}
     * @throws IllegalStateException    si le flux est illisible
     * @throws IllegalArgumentException si le contenu est vide ou contient une ligne invalide
     */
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

    /**
     * Crée une banque à partir de questions déjà validées.
     *
     * @param questions questions de la banque, copiées
     * @param random    générateur utilisé pour tirer les questions
     * @throws NullPointerException si un argument est {@code null}
     */
    QuestionBank(List<Question> questions, Random random) {
        this.questions = List.copyOf(questions);
        this.random = Objects.requireNonNull(random, "random");
    }

    /**
     * Retourne toutes les questions de la banque.
     *
     * @return une liste non modifiable, dans l'ordre du fichier
     */
    public List<Question> questions() {
        return questions;
    }

    /**
     * Retourne les thèmes présents dans la banque.
     *
     * @return les thèmes distincts, triés par ordre alphabétique
     */
    public List<String> themes() {
        return questions.stream()
                .map(Question::getTheme)
                .distinct()
                .sorted()
                .toList();
    }

    /**
     * Indique si la banque contient au moins une question du thème donné, sans tenir compte
     * de la casse.
     *
     * @param theme thème recherché, éventuellement {@code null}
     * @return {@code true} si le thème existe
     */
    public boolean hasTheme(String theme) {
        return theme != null && themes().contains(theme.toLowerCase(Locale.ROOT));
    }

    /**
     * Tire au hasard {@link ProtocolConstants#QUESTIONS_PER_GAME} questions dans toute la banque.
     *
     * @return les questions tirées, au plus {@code QUESTIONS_PER_GAME}
     */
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

    /**
     * Tire au hasard des questions avec un générateur donné.
     *
     * @param theme  thème des questions (sans tenir compte de la casse), ou {@code null} pour
     *               tirer dans toute la banque
     * @param count  nombre de questions voulues
     * @param random générateur utilisé pour mélanger les questions
     * @return une liste non modifiable d'au plus {@code count} questions distinctes, vide si
     *         {@code count <= 0} ou si le thème n'existe pas
     * @throws NullPointerException si {@code random} est {@code null}
     */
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

    /**
     * Crée l'exception signalant une ligne invalide du fichier.
     *
     * @param lineNumber numéro de la ligne, à partir de 1
     * @param message    description du problème
     * @return l'exception à lancer
     */
    private static IllegalArgumentException invalid(int lineNumber, String message) {
        return new IllegalArgumentException("Banque de questions, ligne " + lineNumber + " : " + message);
    }

    /**
     * Crée l'exception signalant une ligne invalide du fichier, avec sa cause.
     *
     * @param lineNumber numéro de la ligne, à partir de 1
     * @param message    description du problème
     * @param cause      exception d'origine
     * @return l'exception à lancer
     */
    private static IllegalArgumentException invalid(int lineNumber, String message, Throwable cause) {
        return new IllegalArgumentException(invalid(lineNumber, message).getMessage(), cause);
    }
}
