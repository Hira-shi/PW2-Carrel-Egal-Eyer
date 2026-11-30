package com.dai.server;

import com.dai.protocol.ErrorCode;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;

/**
 * Lit les lignes envoyées par un client en appliquant les règles de délimitation du protocole.
 *
 * <p>Contrairement à {@link java.io.BufferedReader#readLine()}, ce lecteur :</p>
 * <ul>
 *     <li>ne reconnaît que {@code \n} comme fin de ligne (le {@code \r} final éventuel est retiré
 *     plus tard par {@link com.dai.protocol.MessageParser}) ;</li>
 *     <li>signale une ligne qui dépasse la taille maximale, puis ignore ses octets jusqu'au
 *     prochain {@code \n}, sans jamais garder plus que cette taille en mémoire ;</li>
 *     <li>signale une ligne qui contient des octets UTF-8 invalides, au lieu de les remplacer
 *     silencieusement ;</li>
 *     <li>ignore une ligne incomplète si la connexion se ferme avant son {@code \n}.</li>
 * </ul>
 *
 * <p>Sources : les règles appliquées sont celles de {@code docs/PROTOCOL.md} (sections 3 et 4).
 * La délimitation des messages par {@code \n} sur un flux TCP vient du cours DAI (chapitre 08).
 * Le décodage strict utilise {@link java.nio.charset.CharsetDecoder} avec
 * {@link CodingErrorAction#REPORT} (documentation Java).</p>
 *
 * @see <a href="https://heigvd-dai-26.github.io/chapters/08-tcp-and-udp.html">Cours DAI, chapitre 08 : TCP et UDP</a>
 * @see <a href="https://docs.oracle.com/en/java/javase/25/docs/api/java.base/java/nio/charset/CharsetDecoder.html">Javadoc de CharsetDecoder</a>
 */
final class LineReader {

    /** Flux d'entrée du client. */
    private final InputStream in;
    /** Taille maximale d'une ligne, {@code \n} compris. */
    private final int maxBytes;
    /** {@code true} pendant qu'on ignore la fin d'une ligne trop longue déjà signalée. */
    private boolean skipping;

    /**
     * Crée un lecteur de lignes.
     *
     * @param in       flux d'entrée du client, de préférence bufferisé
     * @param maxBytes taille maximale d'une ligne, {@code \n} compris
     */
    LineReader(InputStream in, int maxBytes) {
        this.in = in;
        this.maxBytes = maxBytes;
    }

    /**
     * Lit la prochaine ligne du flux.
     *
     * @return la ligne lue (texte ou erreur), ou {@code null} si la connexion est fermée
     * @throws IOException si la lecture sur le socket échoue
     */
    Line readLine() throws IOException {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        while (true) {
            int b = in.read();
            if (b == -1) {
                return null; // Les octets d'une ligne incomplète sont ignorés.
            }
            if (b == '\n') {
                if (skipping) {
                    // Fin de la ligne trop longue déjà signalée : on repart sur une nouvelle ligne.
                    skipping = false;
                    buffer.reset();
                    continue;
                }
                return decode(buffer.toByteArray());
            }
            if (skipping) {
                continue;
            }
            buffer.write(b);
            if (buffer.size() >= maxBytes) {
                // Avec son \n, la ligne dépasserait la taille maximale.
                skipping = true;
                return new Line(null, ErrorCode.LINE_TOO_LONG);
            }
        }
    }

    /**
     * Décode une ligne en UTF-8 strict.
     *
     * @param bytes octets de la ligne, sans le {@code \n}
     * @return la ligne décodée, ou une erreur {@link ErrorCode#INVALID_UTF8}
     */
    private static Line decode(byte[] bytes) {
        try {
            String text = StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(bytes))
                    .toString();
            return new Line(text, null);
        } catch (CharacterCodingException e) {
            return new Line(null, ErrorCode.INVALID_UTF8);
        }
    }

    /**
     * Une ligne lue : soit son texte, soit l'erreur de protocole à renvoyer au client.
     */
    static final class Line {

        /** Texte de la ligne, sans le {@code \n}, ou {@code null} en cas d'erreur. */
        private final String text;
        /** Erreur à renvoyer au client, ou {@code null} si la ligne est valide. */
        private final ErrorCode error;

        /**
         * Crée une ligne lue.
         *
         * @param text  texte de la ligne, sans le {@code \n}, ou {@code null} en cas d'erreur
         * @param error erreur à renvoyer au client, ou {@code null} si la ligne est valide
         */
        Line(String text, ErrorCode error) {
            this.text = text;
            this.error = error;
        }

        /**
         * Retourne le texte de la ligne.
         *
         * @return le texte, sans le {@code \n}, ou {@code null} en cas d'erreur
         */
        String getText() {
            return text;
        }

        /**
         * Retourne l'erreur de protocole à renvoyer au client.
         *
         * @return l'erreur, ou {@code null} si la ligne est valide
         */
        ErrorCode getError() {
            return error;
        }
    }
}
