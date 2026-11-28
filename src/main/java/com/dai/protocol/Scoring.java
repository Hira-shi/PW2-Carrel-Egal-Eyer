package com.dai.protocol;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;

public final class Scoring {

    public static final class PlayerScore {
        private final String username;
        private final int score;
        private final int rank;

        public PlayerScore(String username, int score, int rank) {
            this.username = Objects.requireNonNull(username, "username");
            this.score = score;
            this.rank = rank;
        }

        public String getUsername() {
            return username;
        }

        public int getScore() {
            return score;
        }

        public int getRank() {
            return rank;
        }
    }

    /** Le rang est compté parmi les bonnes réponses, dans leur ordre d'arrivée. */
    public static int pointsForRank(int correctAnswerRank) {
        if (correctAnswerRank < 1) {
            throw new IllegalArgumentException("Le rang d'une bonne réponse commence à 1");
        }
        return switch (correctAnswerRank) {
            case 1 -> 1000;
            case 2 -> 800;
            case 3 -> 600;
            case 4 -> 400;
            default -> 200;
        };
    }

    public static List<PlayerScore> ranking(Map<String, Integer> scores) {
        Objects.requireNonNull(scores, "scores");

        List<PlayerScore> ordered = scores.entrySet().stream()
                .map(entry -> new PlayerScore(entry.getKey(), entry.getValue(), 0))
                .sorted(Comparator.comparingInt(PlayerScore::getScore).reversed()
                        .thenComparing(PlayerScore::getUsername, String.CASE_INSENSITIVE_ORDER))
                .toList();

        List<PlayerScore> ranked = new ArrayList<>();
        for (int i = 0; i < ordered.size(); i++) {
            PlayerScore player = ordered.get(i);
            ranked.add(new PlayerScore(player.getUsername(), player.getScore(), i + 1));
        }
        return List.copyOf(ranked);
    }

    public static List<PlayerScore> top3(Map<String, Integer> scores) {
        return ranking(scores).stream().limit(3).toList();
    }

    public static int rankOf(Map<String, Integer> scores, String username) {
        Objects.requireNonNull(username, "username");
        return ranking(scores).stream()
                .filter(player -> player.getUsername().equalsIgnoreCase(username))
                .map(PlayerScore::getRank)
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Joueur inconnu : " + username));
    }

    private Scoring() {
    }
}
