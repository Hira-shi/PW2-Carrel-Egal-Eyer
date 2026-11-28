package com.dai.game;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Objects;

/** Séquence ordonnée d'envois : l'ordre des lignes est celui du protocole. */
public final class Outcome {

    public static final class Delivery {
        private final List<String> recipients;
        private final String line;

        public Delivery(List<String> recipients, String line) {
            this.recipients = List.copyOf(recipients);
            this.line = Objects.requireNonNull(line, "line");
        }

        public List<String> getRecipients() {
            return recipients;
        }

        public String getLine() {
            return line;
        }
    }

    private final List<Delivery> deliveries = new ArrayList<>();
    private boolean closeCaller;

    public Outcome sendTo(String line, String... recipientIds) {
        return sendTo(line, List.of(recipientIds));
    }

    public Outcome sendTo(String line, Collection<String> recipientIds) {
        deliveries.add(new Delivery(List.copyOf(recipientIds), line));
        return this;
    }

    public Outcome close() {
        closeCaller = true;
        return this;
    }

    public List<Delivery> deliveries() {
        return List.copyOf(deliveries);
    }

    public boolean closeCaller() {
        return closeCaller;
    }
}
