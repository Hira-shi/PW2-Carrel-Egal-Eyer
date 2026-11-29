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

class SessionTest {

    @Test
    void sendsParseErrorsOnlyToCaller() {
        Session alice = new Session(game());

        Outcome outcome = alice.handle("HELLO");

        assertEquals(List.of("ERROR 1 Unknown command"), linesTo(outcome, alice.id()));
        assertEquals(CONNECTED, alice.state());
    }

    @Test
    void delegatesCommandsToGameAndTracksState() {
        Session alice = new Session(game());

        assertEquals(List.of("JOINED 1"), linesTo(alice.handle("JOIN Alice"), alice.id()));
        assertEquals(LOBBY, alice.state());
        assertEquals("THEMES geo", linesTo(alice.handle("THEMES"), alice.id()).get(0));
    }

    private static Game game() {
        String content = "geo|Q1 ?|A|B|C|D|1";
        QuestionBank bank = QuestionBank.load(
                new ByteArrayInputStream(content.getBytes(StandardCharsets.UTF_8)), new Random(0));
        return new Game(bank);
    }

    private static List<String> linesTo(Outcome outcome, String sessionId) {
        return outcome.deliveries().stream()
                .filter(delivery -> delivery.getRecipients().contains(sessionId))
                .map(Outcome.Delivery::getLine)
                .toList();
    }
}
