package com.dai.protocol;

import java.util.Objects;

/**
 * Commande du protocole envoyée par un client, une fois analysée par {@link MessageParser}.
 *
 * <p>Une commande est immuable. Selon son {@link Type}, elle porte un argument textuel
 * (pseudo ou thème) et/ou un choix de réponse ; les champs qui ne s'appliquent pas valent
 * {@code null}.</p>
 */
public class Command {

    /** Types de commandes que le client peut envoyer au serveur. */
    public enum Type {
        /** {@code JOIN <pseudo>} : rejoindre le lobby. */
        JOIN,
        /** {@code THEMES} : demander la liste des thèmes disponibles. */
        THEMES,
        /** {@code START [theme]} : lancer une partie, éventuellement sur un thème. */
        START,
        /** {@code ANSWER <1-4>} : répondre à la question en cours. */
        ANSWER,
        /** {@code QUIT} : quitter le jeu et fermer la connexion. */
        QUIT
    }

    /** Type de la commande. */
    private final Type type;
    /** Pseudo pour {@code JOIN}, thème pour {@code START}, sinon {@code null}. */
    private final String argument;
    /** Choix de réponse pour {@code ANSWER}, sinon {@code null}. */
    private final Integer choice;

    /**
     * Crée une commande. Les fabriques statiques ({@link #join(String)}, {@link #start(String)}...)
     * sont plus pratiques à utiliser.
     *
     * @param type     type de la commande
     * @param argument pseudo ou thème, ou {@code null}
     * @param choice   choix de réponse, ou {@code null}
     * @throws NullPointerException si {@code type} est {@code null}
     */
    public Command(Type type, String argument, Integer choice) {
        this.type = Objects.requireNonNull(type, "type");
        this.argument = argument;
        this.choice = choice;
    }

    /**
     * Crée une commande {@code JOIN}.
     *
     * @param username pseudo demandé par le joueur
     * @return la commande
     */
    public static Command join(String username) {
        return new Command(Type.JOIN, username, null);
    }

    /**
     * Crée une commande {@code THEMES}.
     *
     * @return la commande
     */
    public static Command themes() {
        return new Command(Type.THEMES, null, null);
    }

    /**
     * Crée une commande {@code START}.
     *
     * @param theme thème de la partie, ou {@code null} pour tirer dans toute la banque
     * @return la commande
     */
    public static Command start(String theme) {
        return new Command(Type.START, theme, null);
    }

    /**
     * Crée une commande {@code ANSWER}.
     *
     * @param choice numéro de la réponse choisie
     * @return la commande
     */
    public static Command answer(int choice) {
        return new Command(Type.ANSWER, null, choice);
    }

    /**
     * Crée une commande {@code ANSWER} dont le choix n'est pas un nombre valide
     * (par exemple {@code ANSWER x}). La partie y répondra {@code ERROR 6}, après avoir
     * vérifié l'état de la session.
     *
     * @return la commande, sans choix
     */
    public static Command invalidAnswer() {
        return new Command(Type.ANSWER, null, null);
    }

    /**
     * Crée une commande {@code QUIT}.
     *
     * @return la commande
     */
    public static Command quit() {
        return new Command(Type.QUIT, null, null);
    }

    /**
     * Retourne le type de la commande.
     *
     * @return le type
     */
    public Type getType() {
        return type;
    }

    /**
     * Retourne l'argument textuel de la commande.
     *
     * @return le pseudo ({@code JOIN}), le thème ({@code START}), ou {@code null}
     */
    public String getArgument() {
        return argument;
    }

    /**
     * Retourne le choix de réponse de la commande.
     *
     * @return le numéro de réponse ({@code ANSWER}), ou {@code null} (y compris pour un
     *         {@code ANSWER} dont le choix n'est pas un nombre)
     */
    public Integer getChoice() {
        return choice;
    }
}
