package com.dai.server;

import com.dai.game.Game;
import com.dai.game.Outcome;
import com.dai.game.Session;
import com.dai.protocol.ProtocolConstants;

import java.io.BufferedInputStream;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStreamWriter;
import java.net.Socket;
import java.net.SocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;

/**
 * Gère la connexion d'un client au serveur de quiz.
 *
 * <p>Chaque connexion acceptée par {@link QuizServer} est confiée à un {@code ClientHandler}
 * exécuté dans le pool de threads. Le handler utilise deux threads :</p>
 * <ul>
 *     <li>le thread du pool lit les lignes envoyées par le client (voir {@link LineReader}) et
 *     les transmet à sa {@link Session} via {@link QuizServer#dispatch} ;</li>
 *     <li>un thread d'écriture vide la file des messages sortants et les écrit sur le socket.</li>
 * </ul>
 *
 * <p>Toutes les lignes destinées au client (réponses, diffusions et envois personnalisés)
 * passent par une seule file, vidée par un seul thread : elles ne peuvent donc pas
 * s'entrelacer, et un client lent ne bloque pas les autres.</p>
 *
 * <p>Sources : la structure {@code ClientHandler implements Runnable} qui reçoit le socket dans
 * son constructeur, et le thread virtuel ({@code Thread.ofVirtual()}) recommandé pour un serveur
 * réseau, viennent du cours DAI (chapitre 09). L'écriture en UTF-8 avec
 * {@code write(ligne + "\n")} suivi de {@code flush()}, et la fermeture du socket et des flux
 * en try-with-resources, viennent du chapitre 08. La file {@link BlockingQueue} suit la
 * documentation Java.</p>
 *
 * @see <a href="https://heigvd-dai-26.github.io/chapters/08-tcp-and-udp.html">Cours DAI, chapitre 08 : TCP et UDP</a>
 * @see <a href="https://heigvd-dai-26.github.io/chapters/09-network-concurrency.html">Cours DAI, chapitre 09 : concurrence réseau</a>
 * @see <a href="https://docs.oracle.com/en/java/javase/25/docs/api/java.base/java/util/concurrent/BlockingQueue.html">Javadoc de BlockingQueue</a>
 */
public class ClientHandler implements Runnable {

    /**
     * Marqueur placé dans la file pour arrêter le thread d'écriture. Aucun message du
     * protocole n'est vide, il ne peut donc pas être confondu avec une vraie ligne.
     */
    private static final String STOP = "";

    /** Socket de la connexion avec le client. */
    private final Socket socket;
    /** Serveur qui a accepté la connexion et qui livre les messages. */
    private final QuizServer server;
    /** File des lignes à envoyer au client, vidée par le thread d'écriture. */
    private final BlockingQueue<String> outgoing = new LinkedBlockingQueue<>();

    /**
     * Crée un handler pour une connexion client.
     *
     * @param socket socket du client, fermé par le handler à la fin de la session
     * @param server serveur qui a accepté la connexion
     */
    public ClientHandler(Socket socket, QuizServer server) {
        this.socket = socket;
        this.server = server;
    }

    /**
     * Met une ligne dans la file des messages sortants du client. Cette méthode ne bloque pas.
     *
     * @param line ligne à envoyer, sans le {@code \n} final
     */
    void send(String line) {
        outgoing.offer(line);
    }

    /**
     * Ferme le socket du client, ce qui interrompt sa lecture et termine le handler.
     * Utilisée lors de l'arrêt du serveur.
     */
    void close() {
        try {
            socket.close();
        } catch (IOException ignored) {
            // Le socket est déjà fermé : rien de plus à faire.
        }
    }

    /**
     * Sert le client jusqu'à ce qu'il envoie {@code QUIT}, ferme sa connexion ou provoque
     * une erreur réseau.
     *
     * <p>Une ligne trop longue ou contenant des octets UTF-8 invalides reçoit {@code ERROR 1}
     * sans interrompre la session. Dans tous les cas, le thread d'écriture est arrêté et
     * attendu, le socket et les flux sont fermés, et le joueur est retiré de la partie.
     * S'il part sans {@code QUIT} (Ctrl+C, coupure réseau), les autres joueurs reçoivent
     * quand même {@code PLAYER_LEFT}.</p>
     */
    @Override
    public void run() {
        SocketAddress address = socket.getRemoteSocketAddress();
        Session session = new Session(server.getGame());
        String id = session.id();

        System.out.println("[Server] new client connected from " + address + " (session " + id + ", "
                + server.connectedClients() + " client(s) connecté(s))");

        try (socket;
             InputStream input = new BufferedInputStream(socket.getInputStream());
             BufferedWriter out = new BufferedWriter(
                     new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8))) {

            // Détecte, après un long silence, un client dont la machine ou le réseau a disparu.
            socket.setKeepAlive(true);
            LineReader in = new LineReader(input, ProtocolConstants.MAX_LINE_BYTES);

            Thread writer = Thread.ofVirtual().name("writer-" + id).start(() -> writeLoop(out));
            server.register(id, this);

            try {
                LineReader.Line line;
                while ((line = in.readLine()) != null) {
                    LineReader.Line received = line;
                    Outcome outcome = received.getError() == null
                            ? server.dispatch(() -> session.handle(received.getText()))
                            : server.dispatch(() -> Game.toCaller(id, received.getError().line()));
                    if (outcome.closeCaller()) {
                        break;
                    }
                }
            } finally {
                // Laisse le thread d'écriture envoyer ce qui reste (BYE, par exemple), puis l'attend
                // avant que le try-with-resources ne ferme le socket.
                send(STOP);
                writer.join();
            }
        } catch (IOException e) {
            if (!server.isStopping()) {
                System.out.println("[Server] error with client " + address + " : " + e.getMessage());
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } finally {
            server.unregister(id);
            boolean quit = session.state() == Game.SessionState.CLOSED;
            if (!quit) {
                // Déconnexion sans QUIT : on retire le joueur et on prévient les autres (PLAYER_LEFT).
                server.dispatch(() -> session.handle("QUIT"));
            }
            int remaining = server.clientDisconnected();
            System.out.println("[Server] client " + address + " disconnected"
                    + (quit ? " (QUIT)" : " (connexion perdue)")
                    + " (session " + id + ", " + remaining + " client(s) connecté(s))");
        }
    }

    /**
     * Boucle du thread d'écriture : écrit chaque ligne de la file sur le socket, jusqu'au
     * marqueur {@link #STOP}.
     *
     * <p>Si l'écriture échoue (client parti), le socket est fermé pour que la lecture
     * s'arrête elle aussi et que le handler se termine.</p>
     *
     * @param out flux d'écriture vers le client
     */
    private void writeLoop(BufferedWriter out) {
        try {
            while (true) {
                String line = outgoing.take();
                if (line.equals(STOP)) {
                    break;
                }
                out.write(line + "\n");
                out.flush();
            }
        } catch (IOException e) {
            if (!server.isStopping()) {
                System.out.println("[Server] cannot write to client " + socket.getRemoteSocketAddress()
                        + " : " + e.getMessage());
            }
            close();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
