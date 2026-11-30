package com.dai.client;

import java.util.Locale;

import static com.dai.protocol.ProtocolConstants.MAX_CHOICE;
import static com.dai.protocol.ProtocolConstants.MIN_CHOICE;
import static com.dai.protocol.ProtocolConstants.THEME_PATTERN;
import static com.dai.protocol.ProtocolConstants.USERNAME_PATTERN;

/**
 * Traduit une commande tapée dans le REPL en ligne du protocole.
 *
 * <p>Les commandes inconnues ou mal formées sont détectées ici et produisent un message
 * d'aide local : elles ne sont jamais envoyées au serveur.</p>
 */
final class InputTranslator {

    /** Texte affiché par la commande {@code help}. */
    static final String HELP = String.join("\n",
            "Commandes disponibles :",
            "  join <pseudo>   rejoindre le lobby (3 à 12 lettres ou chiffres)",
            "  themes          afficher les thèmes disponibles",
            "  start [theme]   lancer la partie (2 joueurs minimum)",
            "  answer <1-4>    répondre à la question (ou tapez simplement 1, 2, 3 ou 4)",
            "  help            afficher cette aide",
            "  quit            quitter le jeu");

    /** Classe utilitaire : pas d'instance. */
    private InputTranslator() {
    }

    /**
     * Traduit une saisie de l'utilisateur.
     *
     * @param input      ligne tapée par l'utilisateur
     * @param inQuestion {@code true} si une question est en cours, ce qui autorise le raccourci
     *                   {@code 1} à {@code 4}
     * @return la ligne à envoyer et/ou le message à afficher
     */
    static Translation translate(String input, boolean inQuestion) {
        String trimmed = input.strip();
        if (trimmed.isEmpty()) {
            return new Translation(null, null, false);
        }
        String[] parts = trimmed.split("\\s+");
        String command = parts[0].toLowerCase(Locale.ROOT);

        return switch (command) {
            case "help", "?" -> Translation.local(HELP);
            case "join" -> join(parts);
            case "themes" -> parts.length == 1
                    ? Translation.send("THEMES")
                    : Translation.local("Usage : themes");
            case "start" -> start(parts);
            case "answer" -> parts.length == 2
                    ? answer(parts[1])
                    : Translation.local("Usage : answer <1-4>");
            case "quit", "exit" -> new Translation("QUIT", null, true);
            default -> {
                if (parts.length == 1 && isChoice(command)) {
                    yield inQuestion
                            ? Translation.send("ANSWER " + command)
                            : Translation.local("Aucune question en cours : attendez la prochaine question.");
                }
                yield Translation.local("Commande inconnue : '" + parts[0] + "'. Tapez 'help' pour la liste des commandes.");
            }
        };
    }

    /**
     * Traduit {@code join <pseudo>} en {@code JOIN <pseudo>}, après avoir vérifié le pseudo.
     *
     * @param parts mots de la saisie, le premier étant {@code join}
     * @return la ligne à envoyer, ou un message d'erreur local
     */
    private static Translation join(String[] parts) {
        if (parts.length != 2) {
            return Translation.local("Usage : join <pseudo>");
        }
        if (!USERNAME_PATTERN.matcher(parts[1]).matches()) {
            return Translation.local("Pseudo invalide : 3 à 12 lettres non accentuées ou chiffres, sans espace.");
        }
        return Translation.send("JOIN " + parts[1]);
    }

    /**
     * Traduit {@code start [theme]} en {@code START [theme]}, avec le thème en minuscules.
     *
     * @param parts mots de la saisie, le premier étant {@code start}
     * @return la ligne à envoyer, ou un message d'erreur local
     */
    private static Translation start(String[] parts) {
        if (parts.length == 1) {
            return Translation.send("START");
        }
        if (parts.length > 2) {
            return Translation.local("Usage : start [theme]");
        }
        String ret = parts[1].toLowerCase(Locale.ROOT);
        if (!THEME_PATTERN.matcher(ret).matches()) {
            return Translation.local("Thème invalide. Tapez 'themes' pour voir la liste.");
        }
        return Translation.send("START " + ret);
    }

    /**
     * Traduit {@code answer <choix>} en {@code ANSWER <choix>}.
     *
     * @param choice choix tapé par l'utilisateur
     * @return la ligne à envoyer, ou un message d'erreur local
     */
    private static Translation answer(String choice) {
        if (!isChoice(choice)) {
            return Translation.local("Réponse invalide : tapez un nombre entre " + MIN_CHOICE + " et " + MAX_CHOICE + ".");
        }
        return Translation.send("ANSWER " + choice);
    }

    /**
     * Indique si une saisie est un numéro de réponse valide.
     *
     * @param value texte à vérifier
     * @return {@code true} pour un seul chiffre entre {@code MIN_CHOICE} et {@code MAX_CHOICE}
     */
    private static boolean isChoice(String value) {
        if (!value.matches("[0-9]")) {
            return false;
        }
        int choice = Integer.parseInt(value);
        return choice >= MIN_CHOICE && choice <= MAX_CHOICE;
    }

    /**
     * Résultat de la traduction d'une saisie : la ligne à envoyer au serveur et/ou le message
     * à afficher localement, et si l'utilisateur veut quitter.
     */
    static final class Translation {

        /** Ligne du protocole à envoyer au serveur, ou {@code null}. */
        private final String toSend;
        /** Message à afficher localement, ou {@code null}. */
        private final String message;
        /** {@code true} si l'utilisateur veut quitter le jeu. */
        private final boolean quit;

        /**
         * Crée le résultat d'une traduction.
         *
         * @param toSend  ligne du protocole à envoyer au serveur, ou {@code null}
         * @param message message à afficher localement à l'utilisateur, ou {@code null}
         * @param quit    {@code true} si l'utilisateur veut quitter le jeu
         */
        Translation(String toSend, String message, boolean quit) {
            this.toSend = toSend;
            this.message = message;
            this.quit = quit;
        }

        /**
         * Crée une traduction qui envoie une ligne au serveur, sans message local.
         *
         * @param line ligne du protocole à envoyer
         * @return la traduction
         */
        static Translation send(String line) {
            return new Translation(line, null, false);
        }

        /**
         * Crée une traduction qui affiche seulement un message local, sans rien envoyer.
         *
         * @param message message à afficher
         * @return la traduction
         */
        static Translation local(String message) {
            return new Translation(null, message, false);
        }

        /**
         * Retourne la ligne à envoyer au serveur.
         *
         * @return la ligne du protocole, ou {@code null} s'il n'y a rien à envoyer
         */
        String getToSend() {
            return toSend;
        }

        /**
         * Retourne le message à afficher localement.
         *
         * @return le message, ou {@code null} s'il n'y a rien à afficher
         */
        String getMessage() {
            return message;
        }

        /**
         * Indique si l'utilisateur veut quitter le jeu.
         *
         * @return {@code true} pour {@code quit} ou {@code exit}
         */
        boolean isQuit() {
            return quit;
        }
    }
}
