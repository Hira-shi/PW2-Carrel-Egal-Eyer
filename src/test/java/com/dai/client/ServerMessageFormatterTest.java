package com.dai.client;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Tests de {@link ServerMessageFormatter} : affichage lisible des messages du serveur. */
class ServerMessageFormatterTest {

    /**
     * Formate une ligne du serveur.
     *
     * @param line ligne reçue
     * @return le texte affiché
     */
    private static String format(String line) {
        return ServerMessageFormatter.format(line);
    }

    /** Chaque message serveur de la spécification a un affichage dédié. */
    @Test
    void formatsEveryServerMessageOfTheSpec() {
        String[] lines = {
                "JOINED 2",
                "THEMES culture|geo",
                "PLAYER_JOINED Bob 2",
                "PLAYER_LEFT Chloe 2",
                "QUESTION 1 5 Capitale de la Suisse ?|Zurich|Berne|Genève|Lausanne",
                "ANSWER_OK",
                "RESULT CORRECT 2 1000 1000",
                "RESULT WRONG 2 0 800",
                "RESULT TIMEOUT 2 0 400",
                "TOP 2 3 Bob:1000 Alice:800 Chloe:0",
                "END Alice:1800 Bob:1000 Chloe:0",
                "BYE",
                "ERROR 1 Line too long",
                "ERROR 9 Unknown theme"
        };
        for (String line : lines) {
            assertFalse(format(line).startsWith("[serveur]"), line);
        }
    }

    /** Une question affiche ses quatre choix numérotés. */
    @Test
    void questionShowsNumberedChoices() {
        String text = format("QUESTION 1 5 Capitale de la Suisse ?|Zurich|Berne|Genève|Lausanne");
        assertTrue(text.contains("Question 1/5"));
        assertTrue(text.contains("2) Berne"));
        assertTrue(text.contains("4) Lausanne"));
    }

    /** {@code TOP} affiche la place du joueur et le podium. */
    @Test
    void topShowsRankAndPodium() {
        String text = format("TOP 1 3 Bob:1000 Alice:800 Chloe:0");
        assertTrue(text.contains("1er sur 3"));
        assertTrue(text.contains("2. Alice (800 points)"));
    }

    /** Les erreurs sont traduites en messages d'aide en français. */
    @Test
    void errorsAreTranslated() {
        assertEquals("ERROR 3 Username already taken", format("ERROR 3 Username already taken"));
        assertEquals("ERROR 5 Not enough players to start", format("ERROR 5 Not enough players to start"));
    }

    /** Une ligne inattendue ou mal formée est affichée telle quelle, sans exception. */
    @Test
    void unexpectedLinesAreShownRawWithoutCrashing() {
        assertEquals("[serveur] HELLO", format("HELLO"));
        assertEquals("[serveur] QUESTION abc", format("QUESTION abc"));
        assertEquals("[serveur] TOP x y", format("TOP x y"));
    }
}
