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

/** Autorité centrale de la partie. Toutes les transitions sont protégées par un seul verrou. */
public final class Game {

    public enum SessionState { CONNECTED, LOBBY, IN_GAME, ANSWERED, CLOSED }

    private enum Phase { LOBBY, IN_GAME }

    private static final class Answer {
        private final int choice;
        private final int correctRank;

        private Answer(int choice, int correctRank) {
            this.choice = choice;
            this.correctRank = correctRank;
        }
    }

    private static final class Player {
        private final String id;
        private final String username;
        private int score;

        private Player(String id, String username) {
            this.id = id;
            this.username = username;
        }
    }

    private final Object lock = new Object();
    private final Map<String, SessionState> states = new HashMap<>();
    private final Map<String, Player> players = new LinkedHashMap<>();
    private final Map<String, Answer> answers = new LinkedHashMap<>();
    private final QuestionBank bank;
    private final int questionsPerGame;

    private Phase phase = Phase.LOBBY;
    private List<Question> questions = List.of();
    private int currentQuestionIndex = -1;
    private long questionToken = 0;
    private int nextSessionId = 1;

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

    public static Outcome toCaller(String sessionId, String line) {
        return new Outcome().sendTo(line, sessionId);
    }

    public String newSession() {
        synchronized (lock) {
            String id = "S" + nextSessionId++;
            states.put(id, SessionState.CONNECTED);
            return id;
        }
    }

    public SessionState state(String sessionId) {
        synchronized (lock) {
            return requireState(sessionId);
        }
    }

    public Set<String> identifiedSessionIds() {
        synchronized (lock) {
            return Set.copyOf(players.keySet());
        }
    }

    public boolean isInGame() {
        synchronized (lock) {
            return phase == Phase.IN_GAME;
        }
    }

    /** Le timer doit capturer ce jeton quand il démarre, pour ne pas clore la question suivante. */
    public long currentQuestionToken() {
        synchronized (lock) {
            return questionToken;
        }
    }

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

    /** Déclenche la fin de question depuis le timer. Un jeton périmé ne fait rien. */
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

    private SessionState requireState(String sessionId) {
        SessionState state = states.get(sessionId);
        if (state == null) {
            throw new IllegalArgumentException("Session inconnue : " + sessionId);
        }
        return state;
    }

    private Outcome handleJoin(String sessionId, SessionState state, String username) {
        if (phase == Phase.IN_GAME) {
            return toCaller(sessionId, GAME_IN_PROGRESS.line());
        }
        if (state != SessionState.CONNECTED) {
            return toCaller(sessionId, COMMAND_NOT_ALLOWED.line());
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

    private Outcome handleThemes(String sessionId, SessionState state) {
        if (state != SessionState.LOBBY) {
            return toCaller(sessionId, COMMAND_NOT_ALLOWED.line());
        }
        return toCaller(sessionId, "THEMES " + String.join("|", bank.themes()));
    }

    private Outcome handleStart(String sessionId, SessionState state, String theme) {
        if (phase == Phase.IN_GAME) {
            return toCaller(sessionId, GAME_IN_PROGRESS.line());
        }
        if (state != SessionState.LOBBY) {
            return toCaller(sessionId, COMMAND_NOT_ALLOWED.line());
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

    private void cancelGameLocked() {
        resetToLobbyLocked();
        questionToken++;
    }

    private void resetToLobbyLocked() {
        phase = Phase.LOBBY;
        questions = List.of();
        currentQuestionIndex = -1;
        answers.clear();
        for (String id : players.keySet()) {
            states.put(id, SessionState.LOBBY);
        }
    }

    private Map<String, Integer> scoreByUsername() {
        Map<String, Integer> scores = new HashMap<>();
        for (Player player : players.values()) {
            scores.put(player.username, player.score);
        }
        return scores;
    }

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

    private String topLine(int rank, List<Scoring.PlayerScore> ranking) {
        StringBuilder line = new StringBuilder("TOP ")
                .append(rank).append(' ')
                .append(ranking.size());
        appendPodium(line, ranking);
        return line.toString();
    }

    private String endLine(List<Scoring.PlayerScore> ranking) {
        StringBuilder line = new StringBuilder("END");
        appendPodium(line, ranking);
        return line.toString();
    }

    private void appendPodium(StringBuilder line, List<Scoring.PlayerScore> ranking) {
        ranking.stream().limit(3).forEach(player ->
                line.append(' ').append(player.getUsername()).append(':').append(player.getScore()));
    }

    private List<String> playerIds() {
        return new ArrayList<>(players.keySet());
    }

    private List<String> otherPlayerIds(String excludedId) {
        List<String> ids = playerIds();
        ids.remove(excludedId);
        return ids;
    }
}
