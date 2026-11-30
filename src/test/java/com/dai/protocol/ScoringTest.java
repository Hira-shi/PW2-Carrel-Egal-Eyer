package com.dai.protocol;

import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static com.dai.protocol.Scoring.PlayerScore;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** Tests de {@link Scoring} : points selon le rang et classement des joueurs. */
class ScoringTest {

    /** Les points diminuent avec le rang de la bonne réponse, et un rang inférieur à 1 est refusé. */
    @Test
    void awardsPointsByCorrectAnswerRank() {
        assertEquals(1000, Scoring.pointsForRank(1));
        assertEquals(800, Scoring.pointsForRank(2));
        assertEquals(600, Scoring.pointsForRank(3));
        assertEquals(400, Scoring.pointsForRank(4));
        assertEquals(200, Scoring.pointsForRank(5));
        assertEquals(200, Scoring.pointsForRank(12));
        assertThrows(IllegalArgumentException.class, () -> Scoring.pointsForRank(0));
    }

    /** Le classement trie par score décroissant, puis par pseudo sans tenir compte de la casse. */
    @Test
    void sortsByScoreThenByCaseInsensitiveUsername() {
        Map<String, Integer> scores = new HashMap<>();
        scores.put("bob", 1000);
        scores.put("Alice", 1000);
        scores.put("Chloe", 0);

        List<PlayerScore> ranking = Scoring.ranking(scores);

        assertEquals(List.of("Alice", "bob", "Chloe"),
                ranking.stream().map(PlayerScore::getUsername).toList());
        assertEquals(List.of(1, 2, 3),
                ranking.stream().map(PlayerScore::getRank).toList());
    }

    /** Le podium contient les trois meilleurs joueurs, du premier au troisième. */
    @Test
    void limitsTop3ToThreePlayers() {
        Map<String, Integer> scores = new HashMap<>();
        scores.put("A", 1);
        scores.put("B", 2);
        scores.put("C", 3);
        scores.put("D", 4);

        List<PlayerScore> top3 = Scoring.top3(scores);

        assertEquals(List.of("D", "C", "B"),
                top3.stream().map(PlayerScore::getUsername).toList());
    }

    /** La place d'un joueur est trouvée sans tenir compte de la casse de son pseudo. */
    @Test
    void findsRankIgnoringUsernameCase() {
        Map<String, Integer> scores = Map.of("Bob", 1000, "Alice", 800);
        assertEquals(1, Scoring.rankOf(scores, "bob"));
        assertEquals(2, Scoring.rankOf(scores, "ALICE"));
        assertThrows(IllegalArgumentException.class, () -> Scoring.rankOf(scores, "Chloe"));
    }
}
