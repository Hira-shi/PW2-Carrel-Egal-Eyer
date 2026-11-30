package com.dai.protocol;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Règles de score et de classement du quiz.
 *
 * <p>Une bonne réponse rapporte d'autant plus de points qu'elle arrive tôt parmi les bonnes
 * réponses (1000, 800, 600, 400, puis 200). Une mauvaise réponse ou une absence de réponse ne
 * rapporte rien. Le classement trie les joueurs par score décroissant, puis par pseudo sans
 * tenir compte de la casse en cas d'égalité.</p>
 */
public final class Scoring {

    /** Score d'un joueur et sa place dans le classement. Immuable. */
    public static final class PlayerScore {
        /** Pseudo du joueur. */
        private final String username;
        /** Score total du joueur. */
        private final int score;
        /** Place dans le classement, à partir de 1. */
        private final int rank;

        /**
         * Crée une entrée du classement.
         *
         * @param username pseudo du joueur
         * @param score    score total du joueur
         * @param rank     place dans le classement, à partir de 1
         * @throws NullPointerException si {@code username} est {@code null}
         */
        public PlayerScore(String username, int score, int rank) {
            this.username = Objects.requireNonNull(username, "username");
            this.score = score;
            this.rank = rank;
        }

        /**
         * Retourne le pseudo du joueur.
         *
         * @return le pseudo
         */
        public String getUsername() {
            return username;
        }

        /**
         * Retourne le score total du joueur.
         *
         * @return le score
         */
        public int getScore() {
            return score;
        }

        /**
         * Retourne la place du joueur dans le classement.
         *
         * @return la place, à partir de 1
         */
        public int getRank() {
            return rank;
        }
    }

    /**
     * Calcule les points d'une bonne réponse selon son rang d'arrivée.
     *
     * <p>Le rang est compté parmi les bonnes réponses seulement, dans leur ordre d'arrivée.</p>
     *
     * @param correctAnswerRank rang de la bonne réponse, à partir de 1
     * @return 1000, 800, 600, 400, puis 200 points à partir du 5e rang
     * @throws IllegalArgumentException si {@code correctAnswerRank} est inférieur à 1
     */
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

    /**
     * Calcule le classement complet des joueurs.
     *
     * <p>Les joueurs sont triés par score décroissant, puis par pseudo (sans tenir compte de la
     * casse). Chaque joueur a une place distincte, même en cas d'égalité de score.</p>
     *
     * @param scores score total de chaque joueur, indexé par pseudo
     * @return une liste non modifiable, du premier au dernier
     * @throws NullPointerException si {@code scores} est {@code null}
     */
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

    /**
     * Retourne le podium : les trois premiers du classement.
     *
     * @param scores score total de chaque joueur, indexé par pseudo
     * @return au plus trois joueurs, du premier au troisième
     */
    public static List<PlayerScore> top3(Map<String, Integer> scores) {
        return ranking(scores).stream().limit(3).toList();
    }

    /**
     * Retourne la place d'un joueur dans le classement.
     *
     * @param scores   score total de chaque joueur, indexé par pseudo
     * @param username pseudo du joueur (sans tenir compte de la casse)
     * @return la place du joueur, à partir de 1
     * @throws NullPointerException     si {@code scores} ou {@code username} est {@code null}
     * @throws IllegalArgumentException si le joueur n'est pas dans {@code scores}
     */
    public static int rankOf(Map<String, Integer> scores, String username) {
        Objects.requireNonNull(username, "username");
        return ranking(scores).stream()
                .filter(player -> player.getUsername().equalsIgnoreCase(username))
                .map(PlayerScore::getRank)
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Joueur inconnu : " + username));
    }

    /** Classe utilitaire : pas d'instance. */
    private Scoring() {
    }
}
