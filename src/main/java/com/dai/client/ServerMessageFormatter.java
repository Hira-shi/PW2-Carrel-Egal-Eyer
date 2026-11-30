package com.dai.client;

/**
 * Transforme une ligne brute du protocole, reçue du serveur, en texte lisible pour le joueur.
 *
 * <p>Tous les messages serveur de la spécification sont traités. Une ligne inattendue ou
 * mal formée est affichée telle quelle, précédée de {@code [serveur]}, au lieu de faire
 * planter le client.</p>
 */
final class ServerMessageFormatter {

    /** Classe utilitaire : pas d'instance. */
    private ServerMessageFormatter() {
    }

    /**
     * Formate une ligne reçue du serveur.
     *
     * @param line ligne reçue, sans le {@code \n}
     * @return le texte à afficher (éventuellement sur plusieurs lignes)
     */
    static String format(String line) {
        try {
            String[] parts = line.split(" ", 2);
            String args = parts.length > 1 ? parts[1] : "";
            return switch (parts[0]) {
                case "JOINED" -> joined(args);
                case "PLAYER_JOINED" -> playerJoined(args);
                case "PLAYER_LEFT" -> playerLeft(args);
                case "THEMES" -> "Thèmes disponibles : " + String.join(", ", args.split("\\|"));
                case "QUESTION" -> question(args);
                case "ANSWER_OK" -> "Réponse enregistrée, en attente des autres joueurs...";
                case "RESULT" -> result(args);
                case "TOP" -> top(args);
                case "END" -> end(args);
                case "BYE" -> "Au revoir !";
                case "ERROR" -> error(args);
                default -> raw(line);
            };
        } catch (RuntimeException e) {
            return raw(line);
        }
    }

    /**
     * Formate {@code JOINED <nbJoueurs>}.
     *
     * @param args arguments de la ligne
     * @return le message de bienvenue dans le lobby
     */
    private static String joined(String args) {
        int count = Integer.parseInt(args);
        return "Bienvenue dans le lobby ! " + players(count) + " connecté(s). "
                + "Tapez 'start' pour lancer la partie (2 joueurs minimum).";
    }

    /**
     * Formate {@code PLAYER_JOINED <pseudo> <nbJoueurs>}.
     *
     * @param args arguments de la ligne
     * @return le message annonçant l'arrivée d'un joueur
     */
    private static String playerJoined(String args) {
        String[] fields = args.split(" ");
        return fields[0] + " a rejoint le lobby (" + players(Integer.parseInt(fields[1])) + ").";
    }

    /**
     * Formate {@code PLAYER_LEFT <pseudo> <nbJoueurs>}.
     *
     * @param args arguments de la ligne
     * @return le message annonçant le départ d'un joueur
     */
    private static String playerLeft(String args) {
        String[] fields = args.split(" ");
        return fields[0] + " a quitté la partie (" + players(Integer.parseInt(fields[1])) + " restant(s)).";
    }

    /**
     * Formate {@code QUESTION <n> <total> <texte>|<c1>|<c2>|<c3>|<c4>}.
     *
     * @param args arguments de la ligne
     * @return la question et ses quatre choix numérotés, sur plusieurs lignes
     * @throws IllegalArgumentException si la question n'a pas exactement quatre choix
     */
    private static String question(String args) {
        String[] header = args.split(" ", 3);
        String[] fields = header[2].split("\\|");
        if (fields.length != 5) {
            throw new IllegalArgumentException("QUESTION mal formée");
        }
        StringBuilder text = new StringBuilder()
                .append("\n=== Question ").append(Integer.parseInt(header[0]))
                .append("/").append(Integer.parseInt(header[1])).append(" ===\n")
                .append(fields[0]);
        for (int i = 1; i <= 4; i++) {
            text.append("\n  ").append(i).append(") ").append(fields[i]);
        }
        return text.append("\nVotre réponse (1-4) :").toString();
    }

    /**
     * Formate {@code RESULT <statut> <bonneReponse> <pointsGagnés> <total>}.
     *
     * @param args arguments de la ligne
     * @return le résultat du joueur pour la question
     * @throws IllegalArgumentException si le statut est inconnu
     */
    private static String result(String args) {
        String[] fields = args.split(" ");
        String correct = fields[1];
        int gained = Integer.parseInt(fields[2]);
        int total = Integer.parseInt(fields[3]);
        return switch (fields[0]) {
            case "CORRECT" -> "Bonne réponse ! +" + gained + " points (total : " + total + ").";
            case "WRONG" -> "Mauvaise réponse. La bonne réponse était la n°" + correct + " (total : " + total + ").";
            case "TIMEOUT" -> "Temps écoulé ! La bonne réponse était la n°" + correct + " (total : " + total + ").";
            default -> throw new IllegalArgumentException("statut inconnu");
        };
    }

    /**
     * Formate {@code TOP <rang> <nbJoueurs> <pseudo:score>...}.
     *
     * @param args arguments de la ligne
     * @return la place du joueur suivie du podium
     */
    private static String top(String args) {
        String[] fields = args.split(" ");
        int rank = Integer.parseInt(fields[0]);
        int count = Integer.parseInt(fields[1]);
        StringBuilder ret = new StringBuilder("Classement : vous êtes ")
                .append(rank).append(rank == 1 ? "er" : "e").append(" sur ").append(count).append(".");
        appendPodium(ret, fields, 2);
        return ret.toString();
    }

    /**
     * Formate {@code END <pseudo:score>...}.
     *
     * @param args arguments de la ligne
     * @return le podium final et l'invitation à rejouer
     */
    private static String end(String args) {
        StringBuilder ret = new StringBuilder("\n=== Partie terminée ! Podium final ===");
        appendPodium(ret, args.split(" "), 0);
        return ret.append("\nRetour au lobby : tapez 'start' pour rejouer.").toString();
    }

    /**
     * Ajoute le podium au texte, une ligne par joueur.
     *
     * @param text   texte en cours de construction
     * @param fields champs de la ligne, dont les entrées {@code pseudo:score}
     * @param from   index du premier champ {@code pseudo:score}
     */
    private static void appendPodium(StringBuilder text, String[] fields, int from) {
        for (int i = from; i < fields.length; i++) {
            int separator = fields[i].lastIndexOf(':');
            String username = fields[i].substring(0, separator);
            int score = Integer.parseInt(fields[i].substring(separator + 1));
            text.append("\n  ").append(i - from + 1).append(". ").append(username)
                    .append(" (").append(score).append(" points)");
        }
    }

    /**
     * Formate {@code ERROR <code> <description>} en message d'aide en français.
     *
     * @param args arguments de la ligne
     * @return l'explication de l'erreur et ce que le joueur peut faire
     */
    private static String error(String args) {
        String[] fields = args.split(" ", 2);
        int code = Integer.parseInt(fields[0]);
        String description = fields.length > 1 ? fields[1] : "";
        return "Erreur : " + switch (code) {
            case 1 -> description.equals("Line too long")
                    ? "message trop long (1024 octets maximum)."
                    : "commande mal formée (" + description + "). Tapez 'help' pour la syntaxe.";
            case 2 -> "cette commande n'est pas possible maintenant (rejoignez d'abord le lobby avec 'join',"
                    + " ou attendez la question).";
            case 3 -> "ce pseudo est déjà pris, choisissez-en un autre avec 'join <pseudo>'.";
            case 4 -> "pseudo invalide : 3 à 12 lettres non accentuées ou chiffres.";
            case 5 -> "il faut au moins 2 joueurs dans le lobby pour lancer la partie.";
            case 6 -> "réponse invalide : tapez un nombre entre 1 et 4.";
            case 7 -> "vous avez déjà répondu à cette question, attendez le résultat.";
            case 8 -> "une partie est déjà en cours, attendez qu'elle se termine.";
            case 9 -> "thème inconnu : tapez 'themes' pour voir la liste.";
            default -> description;
        };
    }

    /**
     * Accorde « joueur » avec un nombre.
     *
     * @param count nombre de joueurs
     * @return par exemple {@code "1 joueur"} ou {@code "3 joueurs"}
     */
    private static String players(int count) {
        return count + " joueur" + (count > 1 ? "s" : "");
    }

    /**
     * Affiche une ligne inattendue telle quelle.
     *
     * @param line ligne reçue
     * @return la ligne précédée de {@code [serveur]}
     */
    private static String raw(String line) {
        return "[serveur] " + line;
    }
}
