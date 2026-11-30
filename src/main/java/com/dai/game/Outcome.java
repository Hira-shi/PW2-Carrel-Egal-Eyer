package com.dai.game;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Objects;

/**
 * Résultat d'une action sur la {@link Game} : la séquence ordonnée des lignes à envoyer, et
 * si la connexion de l'appelant doit être fermée.
 *
 * <p>L'ordre des envois est celui du protocole et doit être respecté à la livraison. Les
 * méthodes {@code sendTo} et {@link #close()} renvoient {@code this} pour pouvoir être
 * enchaînées.</p>
 */
public final class Outcome {

    /** Une ligne à envoyer à un ensemble de sessions. Immuable. */
    public static final class Delivery {
        /** Identifiants des sessions destinataires. */
        private final List<String> recipients;
        /** Ligne à envoyer, sans le {@code \n}. */
        private final String line;

        /**
         * Crée un envoi.
         *
         * @param recipients identifiants des sessions destinataires, copiés
         * @param line       ligne à envoyer, sans le {@code \n}
         * @throws NullPointerException si un argument est {@code null}
         */
        public Delivery(List<String> recipients, String line) {
            this.recipients = List.copyOf(recipients);
            this.line = Objects.requireNonNull(line, "line");
        }

        /**
         * Retourne les destinataires de la ligne.
         *
         * @return une liste non modifiable d'identifiants de session
         */
        public List<String> getRecipients() {
            return recipients;
        }

        /**
         * Retourne la ligne à envoyer.
         *
         * @return la ligne, sans le {@code \n}
         */
        public String getLine() {
            return line;
        }
    }

    /** Envois à faire, dans l'ordre. */
    private final List<Delivery> deliveries = new ArrayList<>();
    /** {@code true} si la connexion de l'appelant doit être fermée après les envois. */
    private boolean closeCaller;

    /**
     * Crée un résultat vide : rien à envoyer, connexion conservée.
     */
    public Outcome() {
    }

    /**
     * Ajoute une ligne à envoyer à quelques sessions.
     *
     * @param line         ligne à envoyer, sans le {@code \n}
     * @param recipientIds identifiants des sessions destinataires
     * @return ce résultat, pour enchaîner les appels
     */
    public Outcome sendTo(String line, String... recipientIds) {
        return sendTo(line, List.of(recipientIds));
    }

    /**
     * Ajoute une ligne à envoyer à un ensemble de sessions.
     *
     * @param line         ligne à envoyer, sans le {@code \n}
     * @param recipientIds identifiants des sessions destinataires, copiés
     * @return ce résultat, pour enchaîner les appels
     */
    public Outcome sendTo(String line, Collection<String> recipientIds) {
        deliveries.add(new Delivery(List.copyOf(recipientIds), line));
        return this;
    }

    /**
     * Demande la fermeture de la connexion de l'appelant après les envois.
     *
     * @return ce résultat, pour enchaîner les appels
     */
    public Outcome close() {
        closeCaller = true;
        return this;
    }

    /**
     * Retourne les envois à faire.
     *
     * @return une copie non modifiable, dans l'ordre du protocole
     */
    public List<Delivery> deliveries() {
        return List.copyOf(deliveries);
    }

    /**
     * Indique si la connexion de l'appelant doit être fermée.
     *
     * @return {@code true} après {@link #close()}
     */
    public boolean closeCaller() {
        return closeCaller;
    }
}
