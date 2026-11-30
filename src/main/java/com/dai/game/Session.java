package com.dai.game;

import com.dai.protocol.MessageParser;
import com.dai.protocol.ParseResult;

import java.util.Objects;

/**
 * Session d'un client, sans socket : traduit chaque ligne reçue en commande pour la {@link Game}.
 *
 * <p>Une session est créée par connexion. Elle analyse la ligne avec {@link MessageParser},
 * renvoie directement l'erreur de syntaxe s'il y en a une, et sinon transmet la commande à
 * la partie sous son identifiant.</p>
 */
public final class Session {

    /** Analyseur partagé par toutes les sessions (il est sans état). */
    private static final MessageParser PARSER = new MessageParser();

    /** Partie à laquelle la session transmet ses commandes. */
    private final Game game;
    /** Identifiant de la session, attribué par la partie. */
    private final String id;

    /**
     * Crée une session et l'enregistre dans la partie.
     *
     * @param game partie partagée par toutes les sessions
     * @throws NullPointerException si {@code game} est {@code null}
     */
    public Session(Game game) {
        this.game = Objects.requireNonNull(game, "game");
        this.id = game.newSession();
    }

    /**
     * Traite une ligne reçue du client.
     *
     * @param line ligne reçue, sans le {@code \n}
     * @return les lignes à envoyer, et si la connexion doit être fermée
     */
    public Outcome handle(String line) {
        ParseResult parsed = PARSER.parse(line);
        if (parsed.isSuccess()) {
            return game.handle(id, parsed.getCommand());
        }
        return Game.toCaller(id, parsed.getError().line());
    }

    /**
     * Retourne l'état de la session dans la partie.
     *
     * @return l'état courant
     */
    public Game.SessionState state() {
        return game.state(id);
    }

    /**
     * Retourne l'identifiant de la session.
     *
     * @return l'identifiant, par exemple {@code S1}
     */
    public String id() {
        return id;
    }
}
