package com.dai.server;

import com.dai.game.Game;
import com.dai.game.Outcome;
import com.dai.game.Session;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStreamReader;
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
 *     <li>le thread du pool lit les lignes envoyées par le client en UTF-8 et les transmet
 *     à sa {@link Session} via {@link QuizServer#dispatch} ;</li>
 *     <li>un thread d'écriture vide la file des messages sortants et les écrit sur le socket.</li>
 * </ul>
 *
 * <p>Toutes les lignes destinées au client (réponses, diffusions et envois personnalisés)
 * passent par une seule file, vidée par un seul thread : elles ne peuvent donc pas
 * s'entrelacer, et un client lent ne bloque pas les autres.</p>
 */
public class ClientHandler implements Runnable {

    /**
     * Marqueur placé dans la file pour arrêter le thread d'écriture. Aucun message du
     * protocole n'est vide, il ne peut donc pas être confondu avec une vraie ligne.
     */
    private static final String STOP = "";

    private final Socket socket;
    private final QuizServer server;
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
     * Sert le client jusqu'à ce qu'il envoie {@code QUIT}, ferme sa connexion ou provoque
     * une erreur réseau.
     *
     * <p>Dans tous les cas, le thread d'écriture est arrêté et attendu, le socket et les flux
     * sont fermés, et le joueur est retiré de la partie. S'il part sans {@code QUIT}
     * (Ctrl+C, coupure réseau), les autres joueurs reçoivent quand même {@code PLAYER_LEFT}.</p>
     */
    @Override
    public void run() {
        SocketAddress address = socket.getRemoteSocketAddress();
        Session session = new Session(server.getGame());
        String id = session.id();

        System.out.println("[Server] new client connected from " + address + " (session " + id + ", "
                + server.connectedClients() + " client(s) connecté(s))");

        try (socket;
             BufferedReader in = new BufferedReader(
                     new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
             BufferedWriter out = new BufferedWriter(
                     new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8))) {

            Thread writer = Thread.ofVirtual().name("writer-" + id).start(() -> writeLoop(out));
            server.register(id, this);

            try {
                String line;
                while ((line = in.readLine()) != null) {
                    String received = line;
                    Outcome outcome = server.dispatch(() -> session.handle(received));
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
            System.out.println("[Server] error with client " + address + " : " + e.getMessage());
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
            System.out.println("[Server] cannot write to client " + socket.getRemoteSocketAddress()
                    + " : " + e.getMessage());
            try {
                socket.close();
            } catch (IOException ignored) {
                // Le socket est déjà inutilisable : rien de plus à faire.
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
