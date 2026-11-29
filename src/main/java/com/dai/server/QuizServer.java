package com.dai.server;

import com.dai.game.Game;
import com.dai.game.Outcome;
import com.dai.protocol.QuestionBank;

import java.io.IOException;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;

/**
 * Serveur TCP du quiz.
 *
 * <p>Le serveur écoute sur un port donné, accepte les connexions entrantes et confie chacune
 * d'elles à un {@link ClientHandler} exécuté dans un pool de threads de taille fixe. Une seule
 * {@link Game} est partagée par tous les clients connectés.</p>
 *
 * <p>Le serveur tient aussi le registre des clients connectés, indexés par identifiant de
 * session, pour pouvoir livrer chaque ligne d'un {@link Outcome} à ses destinataires.</p>
 *
 * <p>Si plus de clients sont connectés que le pool n'a de threads, les clients en trop
 * attendent qu'un thread se libère avant d'être servis.</p>
 */
public class QuizServer {

    private final int port;
    private final int timeoutSeconds;
    private final int poolSize;
    private final Game game;
    private final Map<String, ClientHandler> clients = new ConcurrentHashMap<>();
    private final AtomicInteger connectedClients = new AtomicInteger(0);

    /**
     * Crée un serveur de quiz et charge la banque de questions par défaut.
     *
     * @param port           port TCP sur lequel le serveur écoute
     * @param questions      nombre de questions par partie
     * @param timeoutSeconds délai de réponse accordé pour chaque question, en secondes
     * @param poolSize       nombre de threads disponibles pour servir les clients
     * @throws IllegalArgumentException si {@code questions} est inférieur à 1
     *                                  ou si la banque de questions est invalide
     * @throws IllegalStateException    si la banque de questions est introuvable ou illisible
     */
    public QuizServer(int port, int questions, int timeoutSeconds, int poolSize) {
        this.port = port;
        this.timeoutSeconds = timeoutSeconds;
        this.poolSize = poolSize;
        this.game = new Game(QuestionBank.load(), questions);
    }

    /**
     * Démarre le serveur et accepte les clients jusqu'à la fermeture du socket serveur.
     *
     * <p>Cette méthode est bloquante : chaque connexion acceptée est soumise au pool
     * sous la forme d'un {@link ClientHandler}.</p>
     *
     * @throws IOException si le socket serveur ne peut pas être ouvert (port déjà utilisé, par
     *                     exemple) ou si une erreur survient pendant l'acceptation d'un client
     */
    public void start() throws IOException {
        try (ServerSocket serverSocket = new ServerSocket(port);
             ExecutorService executor = Executors.newFixedThreadPool(poolSize)) {

            System.out.println("[Server] listening on port " + port
                    + " (pool de " + poolSize + " threads, timeout de " + timeoutSeconds + " s)");

            while (!serverSocket.isClosed()) {
                Socket clientSocket = serverSocket.accept();
                int count = connectedClients.incrementAndGet();
                if (count > poolSize) {
                    System.out.println("[Server] pool plein (" + poolSize + " threads) : "
                            + clientSocket.getRemoteSocketAddress() + " attend qu'un thread se libère");
                }
                executor.submit(new ClientHandler(clientSocket, this));
            }
        }
    }

    /**
     * Calcule un {@link Outcome} puis le livre à ses destinataires, en une seule étape atomique.
     *
     * <p>Le calcul et la mise en file des lignes se font sous le même verrou. Ainsi, deux
     * résultats produits par des threads différents (deux clients, ou un client et le timer
     * de question) arrivent chez chaque joueur dans l'ordre où {@link Game} les a produits.
     * La mise en file ne bloque jamais : l'écriture réseau est faite plus tard par le thread
     * d'écriture de chaque client.</p>
     *
     * @param action calcul du résultat, par exemple {@code () -> session.handle(line)}
     * @return le résultat calculé, pour que l'appelant sache s'il doit fermer la connexion
     */
    synchronized Outcome dispatch(Supplier<Outcome> action) {
        Outcome outcome = action.get();
        for (Outcome.Delivery delivery : outcome.deliveries()) {
            for (String recipient : delivery.getRecipients()) {
                ClientHandler client = clients.get(recipient);
                if (client != null) {
                    client.send(delivery.getLine());
                }
            }
        }
        return outcome;
    }

    /**
     * Inscrit un client dans le registre pour qu'il reçoive les lignes qui lui sont destinées.
     *
     * @param sessionId identifiant de la session du client
     * @param client    handler de la connexion du client
     */
    void register(String sessionId, ClientHandler client) {
        clients.put(sessionId, client);
    }

    /**
     * Retire un client du registre. Les lignes qui lui sont encore destinées sont ignorées.
     *
     * @param sessionId identifiant de la session du client
     */
    void unregister(String sessionId) {
        clients.remove(sessionId);
    }

    /**
     * Retourne la partie partagée par tous les clients du serveur.
     *
     * @return la partie en cours sur ce serveur
     */
    Game getGame() {
        return game;
    }

    /**
     * Retourne le délai de réponse par question, utilisé par le timer de question (issue #24).
     *
     * @return le délai de réponse, en secondes
     */
    int getTimeoutSeconds() {
        return timeoutSeconds;
    }

    /**
     * Signale la déconnexion d'un client et met à jour le compteur de connexions.
     *
     * @return le nombre de clients encore connectés après cette déconnexion
     */
    int clientDisconnected() {
        return connectedClients.decrementAndGet();
    }

    /**
     * Retourne le nombre de clients actuellement connectés, y compris ceux qui attendent
     * qu'un thread du pool se libère.
     *
     * @return le nombre de clients connectés
     */
    int connectedClients() {
        return connectedClients.get();
    }
}
