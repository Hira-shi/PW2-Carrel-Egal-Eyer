package com.dai.game;

import com.dai.protocol.MessageParser;
import com.dai.protocol.ParseResult;

import java.util.Objects;

/** Adaptateur sans socket : traduit une ligne reçue en commande pour {@link Game}. */
public final class Session {

    private static final MessageParser PARSER = new MessageParser();

    private final Game game;
    private final String id;

    public Session(Game game) {
        this.game = Objects.requireNonNull(game, "game");
        this.id = game.newSession();
    }

    public Outcome handle(String line) {
        ParseResult parsed = PARSER.parse(line);
        if (parsed.isSuccess()) {
            return game.handle(id, parsed.getCommand());
        }
        return Game.toCaller(id, parsed.getError().line());
    }

    public Game.SessionState state() {
        return game.state(id);
    }

    public String id() {
        return id;
    }
}
