package com.dai.game;

import com.dai.protocol.QuestionBank;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Random;

import static com.dai.game.Game.SessionState.CONNECTED;
import static com.dai.game.Game.SessionState.LOBBY;
import static org.junit.jupiter.api.Assertions.assertEquals;

/** Tests de {@link Session} : analyse des lignes et délégation à la {@link Game}. */
class SessionTest {

    /** Une erreur de syntaxe est renvoyée à l'appelant seul, sans changer son état. */
    @Test
    void sendsParseErrorsOnlyToCaller() {
        Session alice = new Session(game());

        Outcome outcome = alice.handle("HELLO");

        assertEquals(List.of("ERROR 1 Unknown command"), linesTo(outcome, alice.id()));
        assertEquals(CONNECTED, alice.state());
    }

    /** Une commande valide est transmise à la partie et l'état de la session suit. */
    @Test
    void delegatesCommandsToGameAndTracksState() {
        Session alice = new Session(game());

        assertEquals(List.of("JOINED 1"), linesTo(alice.handle("JOIN Alice"), alice.id()));
        assertEquals(LOBBY, alice.state());
        assertEquals("THEMES geo", linesTo(alice.handle("THEMES"), alice.id()).get(0));
    }

    /**
     * Crée une partie sur une banque d'une seule question.
     *
     * @return la partie
     */
    private static Game game() {
        String content = "geo|Q1 ?|A|B|C|D|1";
        QuestionBank bank = QuestionBank.load(
                new ByteArrayInputStream(content.getBytes(StandardCharsets.UTF_8)), new Random(0));
        return new Game(bank);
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
                .map(Outcome.Delivery::getLine)
                .toList();
    }
}
