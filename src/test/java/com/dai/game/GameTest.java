package com.dai.game;

import com.dai.protocol.QuestionBank;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.stream.Stream;

import static com.dai.game.Game.SessionState.ANSWERED;
import static com.dai.game.Game.SessionState.CLOSED;
import static com.dai.game.Game.SessionState.CONNECTED;
import static com.dai.game.Game.SessionState.IN_GAME;
import static com.dai.game.Game.SessionState.LOBBY;
import static com.dai.game.Outcome.Delivery;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Tests de {@link Game} : machine à états, déroulement d'une partie, timeout et concurrence. */
class GameTest {

    /** Erreur d'état renvoyée par le serveur. */
    private static final String ERROR_2 = "ERROR 2 Command not allowed in current state";
    /** Erreur renvoyée quand une partie est déjà en cours. */
    private static final String ERROR_8 = "ERROR 8 Game already in progress";

    /** {@code JOIN} inscrit le joueur et prévient les autres ; {@code THEMES} liste les thèmes triés. */
    @Test
    void joinAndThemes() {
        Game game = game("geo|Q1 ?|A|B|C|D|2", "culture|Q2 ?|A|B|C|D|1");
        Session alice = new Session(game);

        assertEquals(CONNECTED, alice.state());
        assertEquals(List.of("JOINED 1"), linesTo(alice.handle("JOIN Alice"), alice.id()));
        assertEquals(LOBBY, alice.state());

        Session bob = new Session(game);
        Outcome bobJoin = bob.handle("JOIN Bob");
        assertEquals(List.of("JOINED 2"), linesTo(bobJoin, bob.id()));
        assertEquals(List.of("PLAYER_JOINED Bob 2"), linesTo(bobJoin, alice.id()));

        assertEquals("THEMES culture|geo", single(linesTo(alice.handle("THEMES"), alice.id())));
    }

    /** Les erreurs d'état, de pseudo pris et de pseudo invalide sont renvoyées à l'appelant seul. */
    @Test
    void rejectsJoinErrorsInOrder() {
        Game game = game("geo|Q1 ?|A|B|C|D|1");
        Session alice = new Session(game);

        assertEquals("ERROR 2 Command not allowed in current state",
                single(linesTo(alice.handle("THEMES"), alice.id())));
        alice.handle("JOIN Alice");
        assertEquals("ERROR 2 Command not allowed in current state",
                single(linesTo(alice.handle("JOIN Alice"), alice.id())));

        Session duplicate = new Session(game);
        assertEquals("ERROR 3 Username already taken",
                single(linesTo(duplicate.handle("JOIN alice"), duplicate.id())));

        Session shorty = new Session(game);
        assertEquals("ERROR 4 Invalid username format",
                single(linesTo(shorty.handle("JOIN ab"), shorty.id())));
    }

    /** {@code START} exige deux joueurs, diffuse la première question et bloque les nouveaux {@code JOIN}. */
    @Test
    void startRequiresTwoPlayersAndBroadcastsFirstQuestion() {
        Game game = game("geo|Q1 ?|A|B|C|D|1");
        Session alice = new Session(game);
        alice.handle("JOIN Alice");

        assertEquals("ERROR 5 Not enough players to start",
                single(linesTo(alice.handle("START"), alice.id())));

        Session bob = new Session(game);
        bob.handle("JOIN Bob");
        Outcome start = alice.handle("START");

        assertEquals("QUESTION 1 1 Q1 ?|A|B|C|D", single(linesTo(start, alice.id())));
        assertEquals("QUESTION 1 1 Q1 ?|A|B|C|D", single(linesTo(start, bob.id())));
        assertEquals(IN_GAME, alice.state());
        assertTrue(game.isInGame());

        assertEquals("ERROR 8 Game already in progress",
                single(linesTo(alice.handle("START"), alice.id())));

        Session late = new Session(game);
        assertEquals("ERROR 8 Game already in progress",
                single(linesTo(late.handle("JOIN Charlie"), late.id())));
    }

    /**
     * L'état de la session est vérifié avant la validité des paramètres (section 7.2) : un
     * paramètre invalide envoyé dans le mauvais état reçoit l'erreur d'état, pas l'erreur de format.
     */
    @Test
    void checksSessionStateBeforeParameters() {
        Game game = game("geo|Q1 ?|A|B|C|D|1", "geo|Q2 ?|A|B|C|D|1");
        Session alice = new Session(game);

        assertEquals(ERROR_2, single(linesTo(alice.handle("START !x"), alice.id())));
        assertEquals(ERROR_2, single(linesTo(alice.handle("ANSWER 9"), alice.id())));

        alice.handle("JOIN Alice");
        assertEquals(ERROR_2, single(linesTo(alice.handle("JOIN a!"), alice.id())));
        assertEquals(ERROR_2, single(linesTo(alice.handle("ANSWER 9"), alice.id())));
        assertEquals("ERROR 5 Not enough players to start",
                single(linesTo(alice.handle("START !x"), alice.id())));

        Session bob = new Session(game);
        bob.handle("JOIN Bob");
        assertEquals("ERROR 9 Unknown theme", single(linesTo(alice.handle("START !x"), alice.id())));
        alice.handle("START");

        assertEquals(ERROR_8, single(linesTo(alice.handle("START !x"), alice.id())));
        assertEquals(ERROR_2, single(linesTo(alice.handle("JOIN Bobby"), alice.id())));
        assertEquals("ERROR 6 Invalid answer choice", single(linesTo(alice.handle("ANSWER 9"), alice.id())));
        assertEquals("ERROR 6 Invalid answer choice", single(linesTo(alice.handle("ANSWER 01"), alice.id())));
        assertEquals("ERROR 6 Invalid answer choice", single(linesTo(alice.handle("ANSWER x"), alice.id())));
        assertEquals("ANSWER_OK", single(linesTo(alice.handle("ANSWER 1"), alice.id())));
        assertEquals("ERROR 7 Already answered this question",
                single(linesTo(alice.handle("ANSWER 9"), alice.id())));

        Session late = new Session(game);
        assertEquals(ERROR_2, single(linesTo(late.handle("START"), late.id())));
        assertEquals(ERROR_8, single(linesTo(late.handle("JOIN a!"), late.id())));
    }

    /** Une réponse est enregistrée une seule fois et la question se clôt quand tous ont répondu. */
    @Test
    void answerRegistersRankAndClosesQuestionWhenAllAnswered() {
        Game game = game("geo|Q1 ?|A|B|C|D|2", "geo|Q2 ?|A|B|C|D|1");
        Session alice = new Session(game);
        Session bob = new Session(game);
        alice.handle("JOIN Alice");
        bob.handle("JOIN Bob");
        Outcome start = alice.handle("START");

        int correct = correctChoiceOf(single(linesTo(start, alice.id())));
        int wrong = correct == 1 ? 2 : 1;

        Outcome firstAnswer = alice.handle("ANSWER " + correct);
        assertEquals(List.of("ANSWER_OK"), linesTo(firstAnswer, alice.id()));
        assertEquals(ANSWERED, alice.state());
        assertEquals("ERROR 7 Already answered this question",
                single(linesTo(alice.handle("ANSWER " + correct), alice.id())));

        Outcome closingAnswer = bob.handle("ANSWER " + wrong);
        List<String> bobLines = linesTo(closingAnswer, bob.id());
        assertEquals("ANSWER_OK", bobLines.get(0));
        assertTrue(hasStarting(bobLines, "RESULT WRONG " + correct + " 0 0"));
        assertTrue(hasStarting(bobLines, "TOP "));
        assertTrue(hasStarting(bobLines, "QUESTION 2 2 "));

        List<String> aliceLines = linesTo(closingAnswer, alice.id());
        assertTrue(hasStarting(aliceLines, "RESULT CORRECT " + correct + " 1000 1000"));
        assertEquals(IN_GAME, alice.state());
    }

    /** Le timeout ignore un jeton périmé, envoie {@code RESULT TIMEOUT} et passe à la question suivante. */
    @Test
    void timeoutUsesTokenAndAdvancesToNextQuestion() {
        Game game = game("geo|Q1 ?|A|B|C|D|2", "geo|Q2 ?|A|B|C|D|1");
        Session alice = new Session(game);
        Session bob = new Session(game);
        alice.handle("JOIN Alice");
        bob.handle("JOIN Bob");
        Outcome start = alice.handle("START");

        int correct = correctChoiceOf(single(linesTo(start, alice.id())));
        alice.handle("ANSWER " + correct);
        long token = game.currentQuestionToken();

        assertTrue(game.closeCurrentQuestion(token - 1).deliveries().isEmpty());
        Outcome timedOut = game.closeCurrentQuestion(token);

        assertTrue(hasStarting(linesTo(timedOut, alice.id()), "RESULT CORRECT " + correct + " 1000 1000"));
        assertTrue(hasStarting(linesTo(timedOut, bob.id()), "RESULT TIMEOUT " + correct + " 0 0"));
        assertTrue(hasStarting(linesTo(timedOut, bob.id()), "QUESTION 2 2 "));
        assertTrue(game.closeCurrentQuestion(token).deliveries().isEmpty());
    }

    /** {@code QUIT} retire le joueur et clôt la question s'il était le dernier attendu. */
    @Test
    void quitRemovesPlayerAndClosesQuestionWhenLastAnswerWasExpected() {
        Game game = game("geo|Q1 ?|A|B|C|D|2", "geo|Q2 ?|A|B|C|D|1");
        Session alice = new Session(game);
        Session bob = new Session(game);
        alice.handle("JOIN Alice");
        bob.handle("JOIN Bob");
        Outcome start = alice.handle("START");

        int correct = correctChoiceOf(single(linesTo(start, alice.id())));
        alice.handle("ANSWER " + correct);

        Outcome quit = bob.handle("QUIT");
        assertTrue(quit.closeCaller());
        assertEquals(List.of("BYE"), linesTo(quit, bob.id()));

        List<String> aliceLines = linesTo(quit, alice.id());
        assertEquals("PLAYER_LEFT Bob 1", aliceLines.get(0));
        assertTrue(hasStarting(aliceLines, "RESULT CORRECT " + correct + " 1000 1000"));
        assertTrue(hasStarting(aliceLines, "QUESTION 2 2 "));
        assertEquals(CLOSED, bob.state());
        assertEquals(Set.of(alice.id()), game.identifiedSessionIds());
    }

    /** {@code END} ramène les joueurs au lobby, et une nouvelle partie repart de scores nuls. */
    @Test
    void endReturnsToLobbyAndScoresRestart() {
        Game game = game("geo|Q1 ?|A|B|C|D|1");
        Session alice = new Session(game);
        Session bob = new Session(game);
        alice.handle("JOIN Alice");
        bob.handle("JOIN Bob");
        alice.handle("START");

        alice.handle("ANSWER 1");
        Outcome end = bob.handle("ANSWER 2");
        assertTrue(hasStarting(linesTo(end, alice.id()), "END Alice:1000 Bob:0"));
        assertEquals(LOBBY, alice.state());
        assertFalse(game.isInGame());

        Outcome secondGame = alice.handle("START");
        assertEquals("QUESTION 1 1 Q1 ?|A|B|C|D", single(linesTo(secondGame, alice.id())));
        alice.handle("ANSWER 2");
        Outcome secondEnd = bob.handle("ANSWER 2");
        assertTrue(hasStarting(linesTo(secondEnd, alice.id()), "RESULT WRONG 1 0 0"));
    }

    /** Deux bonnes réponses simultanées obtiennent des rangs distincts (1000 et 800 points). */
    @Test
    void concurrentAnswersGetDistinctRanks() throws Exception {
        Game game = game("geo|Q1 ?|A|B|C|D|1");
        Session alice = new Session(game);
        Session bob = new Session(game);
        alice.handle("JOIN Alice");
        bob.handle("JOIN Bob");
        alice.handle("START");

        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch latch = new CountDownLatch(1);
        try {
            Future<Outcome> first = pool.submit(() -> {
                latch.await();
                return alice.handle("ANSWER 1");
            });
            Future<Outcome> second = pool.submit(() -> {
                latch.await();
                return bob.handle("ANSWER 1");
            });
            latch.countDown();

            List<String> results = Stream.of(first.get(), second.get())
                    .flatMap(outcome -> outcome.deliveries().stream())
                    .map(Delivery::getLine)
                    .filter(line -> line.startsWith("RESULT CORRECT"))
                    .toList();

            assertEquals(2, results.size());
            assertTrue(results.stream().anyMatch(line -> line.contains(" 1000 ")));
            assertTrue(results.stream().anyMatch(line -> line.contains(" 800 ")));
        } finally {
            pool.shutdownNow();
        }
    }

    /**
     * Crée une partie sur une banque construite à partir de lignes, avec un tirage reproductible.
     *
     * @param lines lignes du fichier de questions
     * @return la partie
     */
    private static Game game(String... lines) {
        String content = String.join("\n", lines);
        QuestionBank bank = QuestionBank.load(
                new ByteArrayInputStream(content.getBytes(StandardCharsets.UTF_8)), new Random(0));
        return new Game(bank);
    }

    /**
     * Retourne la bonne réponse d'une question de test d'après son énoncé.
     *
     * @param questionLine ligne {@code QUESTION} reçue
     * @return le numéro de la bonne réponse
     */
    private static int correctChoiceOf(String questionLine) {
        if (questionLine.contains("Q1 ?")) {
            return 2;
        }
        if (questionLine.contains("Q2 ?")) {
            return 1;
        }
        throw new IllegalArgumentException("Question inattendue : " + questionLine);
    }

    /**
     * Retourne les lignes d'un résultat destinées à une session.
     *
     * @param outcome   résultat à inspecter
     * @param sessionId session destinataire
     * @return les lignes, dans l'ordre
     */
    private static List<String> linesTo(Outcome outcome, String sessionId) {
        return outcome.deliveries().stream()
                .filter(delivery -> delivery.getRecipients().contains(sessionId))
                .map(Delivery::getLine)
                .toList();
    }

    /**
     * Indique si une des lignes commence par un préfixe.
     *
     * @param lines  lignes à inspecter
     * @param prefix préfixe recherché
     * @return {@code true} si une ligne commence par {@code prefix}
     */
    private static boolean hasStarting(List<String> lines, String prefix) {
        return lines.stream().anyMatch(line -> line.startsWith(prefix));
    }

    /**
     * Vérifie qu'il y a exactement une ligne et la retourne.
     *
     * @param lines lignes à inspecter
     * @return l'unique ligne
     */
    private static String single(List<String> lines) {
        assertEquals(1, lines.size(), () -> "Lignes inattendues : " + lines);
        return lines.get(0);
    }
}
