package com.dai.protocol;

import java.util.regex.Pattern;

/**
 * Constantes du protocole partagées par le client et le serveur.
 *
 * <p>Source : les valeurs sont celles de {@code docs/PROTOCOL.md}.</p>
 */
public final class ProtocolConstants {

    /** Port TCP par défaut du serveur. */
    public static final int DEFAULT_PORT = 6655;
    /** Délai de réponse par défaut pour chaque question, en secondes. */
    public static final int QUESTION_TIMEOUT_SECONDS = 20;
    /** Nombre de questions par défaut dans une partie. */
    public static final int QUESTIONS_PER_GAME = 5;
    /** Taille maximale d'une ligne du protocole, {@code \n} compris, en octets UTF-8. */
    public static final int MAX_LINE_BYTES = 1024;
    /** Plus petit numéro de réponse valide. */
    public static final int MIN_CHOICE = 1;
    /** Plus grand numéro de réponse valide. */
    public static final int MAX_CHOICE = 4;

    /** Format d'un pseudo : 3 à 12 lettres non accentuées ou chiffres. */
    public static final Pattern USERNAME_PATTERN = Pattern.compile("[A-Za-z0-9]{3,12}");
    /** Format d'un thème : 2 à 20 caractères parmi minuscules, chiffres, {@code _} et {@code -}. */
    public static final Pattern THEME_PATTERN = Pattern.compile("[a-z0-9_-]{2,20}");

    /** Classe utilitaire : pas d'instance. */
    private ProtocolConstants() {
    }
}
