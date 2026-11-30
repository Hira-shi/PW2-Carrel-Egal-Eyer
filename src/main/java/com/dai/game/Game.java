package com.dai.game;

import com.dai.protocol.Command;
import com.dai.protocol.ErrorCode;
import com.dai.protocol.Question;
import com.dai.protocol.QuestionBank;
import com.dai.protocol.Scoring;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import static com.dai.protocol.ErrorCode.COMMAND_NOT_ALLOWED;
import static com.dai.protocol.ErrorCode.GAME_IN_PROGRESS;
import static com.dai.protocol.ErrorCode.INVALID_ANSWER;
import static com.dai.protocol.ErrorCode.INVALID_USERNAME;
import static com.dai.protocol.ErrorCode.NOT_ENOUGH_PLAYERS;
import static com.dai.protocol.ErrorCode.UNKNOWN_THEME;
import static com.dai.protocol.ErrorCode.USERNAME_TAKEN;
import static com.dai.protocol.ProtocolConstants.MAX_CHOICE;
import static com.dai.protocol.ProtocolConstants.MIN_CHOICE;
import static com.dai.protocol.ProtocolConstants.QUESTIONS_PER_GAME;
import static com.dai.protocol.ProtocolConstants.USERNAME_PATTERN;

/**
 * Autorité centrale de la partie de quiz, indépendante du réseau.
 *
 * <p>{@code Game} connaît toutes les sessions (connexions) et tous les joueurs, applique la
 * machine à états du protocole et décide de chaque message à envoyer. Elle ne fait aucune
 * entrée/sortie : chaque appel renvoie un {@link Outcome} qui décrit quelles lignes envoyer à
 * quelles sessions, et c'est l'appelant (le serveur) qui les livre.</p>
 *
 * <p>Toutes les transitions sont protégées par un seul verrou interne : la classe peut être
 * utilisée depuis plusieurs threads (un par client, plus le timer des questions).</p>
 *
 * <p>Chaque question en cours a un jeton ({@link #currentQuestionToken()}) incrémenté à chaque
 * changement de question, pour qu'un timer en retard ne clôture pas la question suivante.</p>
 */
public final class Game {

    /** État d'une session dans la machine à états du protocole. */
    public enum SessionState {
        /** Connecté, mais pas encore identifié par {@code JOIN}. */
        CONNECTED,
        /** Identifié et en attente dans le lobby. */
        LOBBY,
        /** En partie, sans avoir encore répondu à la question en cours. */
        IN_GAME,
        /** En partie, et a déjà répondu à la question en cours. */
        ANSWERED,
        /** A quitté le jeu ; plus aucune commande n'est acceptée. */
        CLOSED
    }

    /** Phase globale de la partie. */
    private enum Phase {
        /** Aucune partie en cours : les joueurs attendent dans le lobby. */
        LOBBY,
        /** Une partie est en cours. */
        IN_GAME
    }

    /** Réponse d'un joueur à la question en cours. */
    private static final class Answer {
        /** Numéro de la réponse choisie. */
        private final int choice;
        /** Rang parmi les bonnes réponses (à partir de 1), ou 0 si la réponse est fausse. */
        private final int correctRank;

        /**
         * Enregistre une réponse.
         *
         * @param choice      numéro de la réponse choisie
         * @param correctRank rang parmi les bonnes réponses, ou 0 si la réponse est fausse
         */
        private Answer(int choice, int correctRank) {
            this.choice = choice;
            this.correctRank = correctRank;
        }
    }

    /** Joueur identifié (après {@code JOIN}). */
    private static final class Player {
        /** Identifiant de la session du joueur. */
        private final String id;
        /** Pseudo du joueur. */
        private final String username;
        /** Score cumulé dans la partie en cours. */
        private int score;

        /**
         * Crée un joueur avec un score nul.
         *
         * @param id       identifiant de la session du joueur
         * @param username pseudo du joueur
         */
        private Player(String id, String username) {
            this.id = id;
            this.username = username;
        }
    }

    /** Verrou qui protège tout l'état de la partie. */
    private final Object lock = new Object();
    /** État de chaque session, indexé par identifiant de session. */
    private final Map<String, SessionState> states = new HashMap<>();
    /** Joueurs identifiés, indexés par identifiant de session, dans l'ordre d'arrivée. */
    private final Map<String, Player> players = new LinkedHashMap<>();
    /** Réponses à la question en cours, indexées par identifiant de session, dans l'ordre d'arrivée. */
    private final Map<String, Answer> answers = new LinkedHashMap<>();
    /** Banque dans laquelle les questions de chaque partie sont tirées. */
    private final QuestionBank bank;
    /** Nombre maximal de questions par partie. */
    private final int questionsPerGame;

    /** Phase globale de la partie. */
    private Phase phase = Phase.LOBBY;
    /** Questions de la partie en cours, vide hors partie. */
    private List<Question> questions = List.of();
    /** Index de la question en cours dans {@link #questions}, ou -1 hors partie. */
    private int currentQuestionIndex = -1;
    /** Jeton de la question en cours, incrémenté à chaque changement de question. */
    private long questionToken = 0;
    /** Numéro attribué à la prochaine session ({@code S1}, {@code S2}...). */
    private int nextSessionId = 1;

    /**
     * Crée une partie avec la banque de questions par défaut
     * ({@link QuestionBank#load()}) et le nombre de questions par défaut.
     *
     * @throws IllegalStateException    si la banque est introuvable ou illisible
     * @throws IllegalArgumentException si la banque est invalide
     */
    public Game() {
        this(QuestionBank.load());
    }

    /**
     * Crée une partie avec le nombre de questions par défaut
     * ({@link com.dai.protocol.ProtocolConstants#QUESTIONS_PER_GAME}).
     *
     * @param bank banque de questions dans laquelle les questions sont tirées
     * @throws NullPointerException si {@code bank} est {@code null}
     */
    public Game(QuestionBank bank) {
        this(bank, QUESTIONS_PER_GAME);
    }

    /**
     * Crée une partie avec un nombre de questions choisi.
     *
     * <p>Si le thème demandé contient moins de questions que {@code questionsPerGame},
     * la partie se joue sur toutes les questions disponibles pour ce thème.</p>
     *
     * @param bank             banque de questions dans laquelle les questions sont tirées
     * @param questionsPerGame nombre maximal de questions par partie, au moins 1
     * @throws NullPointerException     si {@code bank} est {@code null}
     * @throws IllegalArgumentException si {@code questionsPerGame} est inférieur à 1
     */
    public Game(QuestionBank bank, int questionsPerGame) {
        if (questionsPerGame < 1) {
            throw new IllegalArgumentException("Le nombre de questions doit être >= 1");
        }
        this.bank = Objects.requireNonNull(bank, "bank");
        this.questionsPerGame = questionsPerGame;
    }

    /**
     * Crée un résultat qui envoie une seule ligne à une seule session.
     *
     * @param sessionId session destinataire
     * @param line      ligne à envoyer, sans le {@code \n}
     * @return le résultat
     */
    public static Outcome toCaller(String sessionId, String line) {
        return new Outcome().sendTo(line, sessionId);
    }

    /**
     * Enregistre une nouvelle connexion, dans l'état {@link SessionState#CONNECTED}.
     *
     * @return l'identifiant unique de la session ({@code S1}, {@code S2}...)
     */
    public String newSession() {
        synchronized (lock) {
            String id = "S" + nextSessionId++;
            states.put(id, SessionState.CONNECTED);
            return id;
        }
    }

    /**
     * Retourne l'état d'une session.
     *
     * @param sessionId identifiant de la session
     * @return l'état courant de la session
     * @throws IllegalArgumentException si la session est inconnue
     */
    public SessionState state(String sessionId) {
        synchronized (lock) {
            return requireState(sessionId);
        }
    }

    /**
     * Retourne les sessions des joueurs identifiés (après {@code JOIN}, avant {@code QUIT}).
     *
     * @return une copie non modifiable des identifiants de session
     */
    public Set<String> identifiedSessionIds() {
        synchronized (lock) {
            return Set.copyOf(players.keySet());
        }
    }

    /**
     * Indique si une partie est en cours.
     *
     * @return {@code true} entre {@code START} et {@code END} (ou l'abandon de tous les joueurs)
     */
    public boolean isInGame() {
        synchronized (lock) {
            return phase == Phase.IN_GAME;
        }
    }

    /**
     * Retourne le jeton de la question en cours.
     *
     * <p>Le timer doit capturer ce jeton quand il démarre et le passer à
     * {@link #closeCurrentQuestion(long)}, pour ne pas clore la question suivante.</p>
     *
     * @return le jeton courant
     */
    public long currentQuestionToken() {
        synchronized (lock) {
            return questionToken;
        }
    }

    /**
     * Applique une commande envoyée par une session.
     *
     * <p>Une commande non permise dans l'état courant produit l'erreur correspondante, envoyée
     * à la seule session appelante, sans modifier la partie.</p>
     *
     * @param sessionId identifiant de la session qui envoie la commande
     * @param command   commande analysée
     * @return les lignes à envoyer, et si la connexion de l'appelant doit être fermée
     * @throws NullPointerException     si un argument est {@code null}
     * @throws IllegalArgumentException si la session est inconnue
     */
    public Outcome handle(String sessionId, Command command) {
        Objects.requireNonNull(sessionId, "sessionId");
        Objects.requireNonNull(command, "command");

        synchronized (lock) {
            SessionState state = requireState(sessionId);
            if (state == SessionState.CLOSED) {
                return toCaller(sessionId, COMMAND_NOT_ALLOWED.line());
            }
            return switch (command.getType()) {
                case JOIN -> handleJoin(sessionId, state, command.getArgument());
                case THEMES -> handleThemes(sessionId, state);
                case START -> handleStart(sessionId, state, command.getArgument());
                case ANSWER -> handleAnswer(sessionId, state, command.getChoice());
                case QUIT -> handleQuit(sessionId);
            };
        }
    }

    /**
     * Clôt la question en cours quand son délai est écoulé (appelée par le timer).
     *
     * <p>Les joueurs qui n'ont pas répondu reçoivent {@code RESULT TIMEOUT}. Un jeton périmé
     * (question déjà close entre-temps) ou une partie terminée ne fait rien.</p>
     *
     * @param token jeton capturé par le timer avec {@link #currentQuestionToken()}
     * @return les lignes à envoyer, vide si le jeton est périmé
     */
    public Outcome closeCurrentQuestion(long token) {
        synchronized (lock) {
            if (phase != Phase.IN_GAME || token != questionToken) {
                return new Outcome();
            }
            Outcome outcome = new Outcome();
            closeQuestionLocked(outcome);
            return outcome;
        }
    }

    /**
     * Retourne l'état d'une session connue. Doit être appelée sous le verrou.
     *
     * @param sessionId identifiant de la session
     * @return l'état de la session
     * @throws IllegalArgumentException si la session est inconnue
     */
    private SessionState requireState(String sessionId) {
        SessionState state = states.get(sessionId);
        if (state == null) {
            throw new IllegalArgumentException("Session inconnue : " + sessionId);
        }
        return state;
    }

    /**
     * Traite {@code JOIN} : inscrit le joueur dans le lobby et prévient les autres.
     *
     * @param sessionId session appelante
     * @param state     état courant de la session
     * @param username  pseudo demandé
     * @return {@code JOINED} pour l'appelant et {@code PLAYER_JOINED} pour les autres, ou une erreur
     */
    private Outcome handleJoin(String sessionId, SessionState state, String username) {
        // Ordre de la section 7.2 : état de la session, état de la partie, puis paramètres.
        if (state != SessionState.CONNECTED) {
            return toCaller(sessionId, COMMAND_NOT_ALLOWED.line());
        }
        if (phase == Phase.IN_GAME) {
            return toCaller(sessionId, GAME_IN_PROGRESS.line());
        }
        if (username == null || !USERNAME_PATTERN.matcher(username).matches()) {
            return toCaller(sessionId, INVALID_USERNAME.line());
        }
        for (Player player : players.values()) {
            if (player.username.equalsIgnoreCase(username)) {
                return toCaller(sessionId, USERNAME_TAKEN.line());
            }
        }

        players.put(sessionId, new Player(sessionId, username));
        states.put(sessionId, SessionState.LOBBY);
        int count = players.size();
        return new Outcome()
                .sendTo("JOINED " + count, sessionId)
                .sendTo("PLAYER_JOINED " + username + " " + count, otherPlayerIds(sessionId));
    }

    /**
     * Traite {@code THEMES} : renvoie la liste des thèmes de la banque.
     *
     * @param sessionId session appelante
     * @param state     état courant de la session
     * @return la ligne {@code THEMES t1|t2|...}, ou une erreur
     */
    private Outcome handleThemes(String sessionId, SessionState state) {
        if (state != SessionState.LOBBY) {
            return toCaller(sessionId, COMMAND_NOT_ALLOWED.line());
        }
        return toCaller(sessionId, "THEMES " + String.join("|", bank.themes()));
    }

    /**
     * Traite {@code START} : tire les questions, remet les scores à zéro et envoie la
     * première question à tous les joueurs.
     *
     * @param sessionId session appelante
     * @param state     état courant de la session
     * @param theme     thème demandé, ou {@code null} pour toute la banque
     * @return la première {@code QUESTION} pour tous les joueurs, ou une erreur
     */
    private Outcome handleStart(String sessionId, SessionState state, String theme) {
        // Ordre de la section 7.2 : état de la session, état de la partie, puis paramètres.
        if (state == SessionState.CONNECTED) {
            return toCaller(sessionId, COMMAND_NOT_ALLOWED.line());
        }
        if (phase == Phase.IN_GAME || state != SessionState.LOBBY) {
            return toCaller(sessionId, GAME_IN_PROGRESS.line());
        }
        if (players.size() < 2) {
            return toCaller(sessionId, NOT_ENOUGH_PLAYERS.line());
        }

        if (theme != null && !bank.hasTheme(theme)) {
            return toCaller(sessionId, UNKNOWN_THEME.line());
        }
        List<Question> selected = bank.pickQuestions(theme, questionsPerGame);
        if (selected.isEmpty()) {
            return toCaller(sessionId, UNKNOWN_THEME.line());
        }

        questions = selected;
        currentQuestionIndex = 0;
        answers.clear();
        for (Player player : players.values()) {
            player.score = 0;
            states.put(player.id, SessionState.IN_GAME);
        }
        phase = Phase.IN_GAME;
        questionToken++;

        return new Outcome().sendTo(questionLine(), playerIds());
    }

    /**
     * Traite {@code ANSWER} : enregistre la réponse et clôt la question si tous les joueurs
     * ont répondu.
     *
     * @param sessionId session appelante
     * @param state     état courant de la session
     * @param choice    numéro de la réponse choisie
     * @return {@code ANSWER_OK}, suivi des résultats si la question est close, ou une erreur
     */
    private Outcome handleAnswer(String sessionId, SessionState state, Integer choice) {
        if (phase != Phase.IN_GAME || !players.containsKey(sessionId)) {
            return toCaller(sessionId, COMMAND_NOT_ALLOWED.line());
        }
        if (state == SessionState.ANSWERED) {
            return toCaller(sessionId, ErrorCode.ALREADY_ANSWERED.line());
        }
        if (state != SessionState.IN_GAME) {
            return toCaller(sessionId, COMMAND_NOT_ALLOWED.line());
        }
        if (choice == null || choice < MIN_CHOICE || choice > MAX_CHOICE) {
            return toCaller(sessionId, INVALID_ANSWER.line());
        }

        Question question = questions.get(currentQuestionIndex);
        boolean correct = choice == question.getCorrectChoice();
        int rank = correct
                ? (int) answers.values().stream().filter(previous -> previous.correctRank > 0).count() + 1
                : 0;
        answers.put(sessionId, new Answer(choice, rank));
        states.put(sessionId, SessionState.ANSWERED);

        Outcome outcome = new Outcome().sendTo("ANSWER_OK", sessionId);
        if (answers.size() == players.size()) {
            closeQuestionLocked(outcome);
        }
        return outcome;
    }

    /**
     * Traite {@code QUIT} (ou une déconnexion) : retire le joueur, prévient les autres et
     * clôt la question ou annule la partie si nécessaire.
     *
     * @param sessionId session appelante
     * @return {@code BYE} pour l'appelant avec demande de fermeture, et {@code PLAYER_LEFT}
     *         pour les autres
     */
    private Outcome handleQuit(String sessionId) {
        Outcome outcome = new Outcome().sendTo("BYE", sessionId).close();
        Player leaving = players.remove(sessionId);
        states.put(sessionId, SessionState.CLOSED);

        if (leaving == null) {
            return outcome;
        }

        answers.remove(sessionId);
        List<String> remaining = playerIds();
        if (!remaining.isEmpty()) {
            outcome.sendTo("PLAYER_LEFT " + leaving.username + " " + players.size(), remaining);
        }

        if (phase == Phase.IN_GAME) {
            if (players.isEmpty()) {
                cancelGameLocked();
            } else if (answers.size() == players.size()) {
                closeQuestionLocked(outcome);
            }
        }
        return outcome;
    }

    /**
     * Clôt la question en cours : calcule les points, envoie {@code RESULT} et {@code TOP} à
     * chaque joueur, puis la question suivante ou {@code END}. Doit être appelée sous le verrou.
     *
     * @param outcome résultat auquel ajouter les lignes à envoyer
     */
    private void closeQuestionLocked(Outcome outcome) {
        Question question = questions.get(currentQuestionIndex);
        Map<String, String> statuses = new HashMap<>();
        Map<String, Integer> gained = new HashMap<>();

        for (Player player : players.values()) {
            Answer answer = answers.get(player.id);
            int points = 0;
            String status;
            if (answer == null) {
                status = "TIMEOUT";
            } else if (answer.correctRank > 0) {
                status = "CORRECT";
                points = Scoring.pointsForRank(answer.correctRank);
            } else {
                status = "WRONG";
            }
            player.score += points;
            statuses.put(player.id, status);
            gained.put(player.id, points);
        }

        Map<String, Integer> scoreByUsername = scoreByUsername();
        List<Scoring.PlayerScore> ranking = Scoring.ranking(scoreByUsername);
        for (Player player : players.values()) {
            int rank = Scoring.rankOf(scoreByUsername, player.username);
            outcome.sendTo("RESULT " + statuses.get(player.id) + " " + question.getCorrectChoice()
                    + " " + gained.get(player.id) + " " + player.score, player.id);
            outcome.sendTo(topLine(rank, ranking), player.id);
        }

        answers.clear();
        if (currentQuestionIndex == questions.size() - 1) {
            outcome.sendTo(endLine(ranking), playerIds());
            resetToLobbyLocked();
        } else {
            currentQuestionIndex++;
            for (String id : players.keySet()) {
                states.put(id, SessionState.IN_GAME);
            }
            outcome.sendTo(questionLine(), playerIds());
        }
        questionToken++;
    }

    /**
     * Annule la partie en cours (plus aucun joueur). Doit être appelée sous le verrou.
     */
    private void cancelGameLocked() {
        resetToLobbyLocked();
        questionToken++;
    }

    /**
     * Termine la partie et remet tous les joueurs dans le lobby. Doit être appelée sous le verrou.
     */
    private void resetToLobbyLocked() {
        phase = Phase.LOBBY;
        questions = List.of();
        currentQuestionIndex = -1;
        answers.clear();
        for (String id : players.keySet()) {
            states.put(id, SessionState.LOBBY);
        }
    }

    /**
     * Construit la table des scores utilisée par {@link Scoring}.
     *
     * @return le score de chaque joueur, indexé par pseudo
     */
    private Map<String, Integer> scoreByUsername() {
        Map<String, Integer> scores = new HashMap<>();
        for (Player player : players.values()) {
            scores.put(player.username, player.score);
        }
        return scores;
    }

    /**
     * Construit la ligne {@code QUESTION <n> <total> <texte>|<c1>|<c2>|<c3>|<c4>} de la
     * question en cours.
     *
     * @return la ligne du protocole
     */
    private String questionLine() {
        Question question = questions.get(currentQuestionIndex);
        StringBuilder line = new StringBuilder("QUESTION ")
                .append(currentQuestionIndex + 1).append(' ')
                .append(questions.size()).append(' ')
                .append(question.getText());
        for (String choice : question.getChoices()) {
            line.append('|').append(choice);
        }
        return line.toString();
    }

    /**
     * Construit la ligne {@code TOP <rang> <nbJoueurs> <pseudo:score>...} envoyée à un joueur.
     *
     * @param rank    place du joueur destinataire
     * @param ranking classement complet
     * @return la ligne du protocole
     */
    private String topLine(int rank, List<Scoring.PlayerScore> ranking) {
        StringBuilder line = new StringBuilder("TOP ")
                .append(rank).append(' ')
                .append(ranking.size());
        appendPodium(line, ranking);
        return line.toString();
    }

    /**
     * Construit la ligne {@code END <pseudo:score>...} de fin de partie.
     *
     * @param ranking classement complet
     * @return la ligne du protocole
     */
    private String endLine(List<Scoring.PlayerScore> ranking) {
        StringBuilder line = new StringBuilder("END");
        appendPodium(line, ranking);
        return line.toString();
    }

    /**
     * Ajoute à une ligne les trois premiers du classement, au format {@code pseudo:score}.
     *
     * @param line    ligne en cours de construction
     * @param ranking classement complet
     */
    private void appendPodium(StringBuilder line, List<Scoring.PlayerScore> ranking) {
        ranking.stream().limit(3).forEach(player ->
                line.append(' ').append(player.getUsername()).append(':').append(player.getScore()));
    }

    /**
     * Retourne les sessions de tous les joueurs identifiés.
     *
     * @return une nouvelle liste modifiable, dans l'ordre d'arrivée
     */
    private List<String> playerIds() {
        return new ArrayList<>(players.keySet());
    }

    /**
     * Retourne les sessions de tous les joueurs sauf un.
     *
     * @param excludedId session à exclure
     * @return une nouvelle liste, dans l'ordre d'arrivée
     */
    private List<String> otherPlayerIds(String excludedId) {
        List<String> ids = playerIds();
        ids.remove(excludedId);
        return ids;
    }
}
