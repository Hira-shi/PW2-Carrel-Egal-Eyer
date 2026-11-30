package com.dai.server;

import com.dai.game.Game;
import com.dai.game.Outcome;
import com.dai.protocol.QuestionBank;

import java.io.IOException;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketException;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;

/**
 * Serveur TCP du quiz.
 *
 * <p>Le serveur écoute sur un port donné, accepte les connexions entrantes et confie chacune
 * d'elles à un {@link ClientHandler} exécuté dans un pool de threads de taille fixe. Une seule
 * {@link Game} est partagée par tous les clients connectés.</p>
 *
 * <p>Le serveur tient aussi le registre des clients connectés, indexés par identifiant de
 * session, pour pouvoir livrer chaque ligne d'un {@link Outcome} à ses destinataires, et il
 * gère le timer qui clôt une question quand son délai de réponse est écoulé.</p>
 *
 * <p>Si plus de clients sont connectés que le pool n'a de threads, les clients en trop
 * attendent qu'un thread se libère avant d'être servis.</p>
 *
 * <p>Sources : la boucle {@code accept()} sur un {@link ServerSocket} ouvert en
 * try-with-resources reprend le serveur TCP du cours DAI (chapitre 08). Le pool
 * {@code Executors.newFixedThreadPool(...)} qui reçoit un {@link ClientHandler} par connexion,
 * le registre en {@link ConcurrentHashMap}, le compteur en {@link AtomicInteger} et le drapeau
 * d'arrêt en {@link AtomicBoolean} suivent le chapitre 09 (concurrence réseau).
 * {@link AtomicReference} est la variante de la même famille pour un objet (documentation Java). Le timer utilise {@link ScheduledExecutorService}
 * (documentation Java).</p>
 *
 * @see <a href="https://heigvd-dai-26.github.io/chapters/08-tcp-and-udp.html">Cours DAI, chapitre 08 : TCP et UDP</a>
 * @see <a href="https://heigvd-dai-26.github.io/chapters/09-network-concurrency.html">Cours DAI, chapitre 09 : concurrence réseau</a>
 * @see <a href="https://docs.oracle.com/en/java/javase/25/docs/api/java.base/java/util/concurrent/ScheduledExecutorService.html">Javadoc de ScheduledExecutorService</a>
 */
public class QuizServer {

    /** Délai laissé aux handlers pour se terminer lors de l'arrêt du serveur, en secondes. */
    private static final int SHUTDOWN_GRACE_SECONDS = 3;

    /** Port TCP d'écoute. */
    private final int port;
    /** Délai de réponse accordé pour chaque question, en secondes. */
    private final int timeoutSeconds;
    /** Nombre de threads du pool qui sert les clients. */
    private final int poolSize;
    /** Partie partagée par tous les clients. */
    private final Game game;
    /** Registre des clients connectés, indexés par identifiant de session. */
    private final Map<String, ClientHandler> clients = new ConcurrentHashMap<>();
    /** Nombre de clients connectés, y compris ceux qui attendent un thread du pool. */
    private final AtomicInteger connectedClients = new AtomicInteger(0);
    /**
     * Timer des questions : un seul thread qui exécute une tâche après un délai, ici la clôture
     * d'une question quand son temps de réponse est écoulé ({@code timer.schedule(...)}).
     * Il est arrêté ({@code shutdownNow()}) à l'arrêt du serveur.
     *
     * <p>Source : documentation Java de {@link ScheduledExecutorService} et de
     * {@link Executors#newSingleThreadScheduledExecutor()}.</p>
     *
     * @see <a href="https://docs.oracle.com/en/java/javase/25/docs/api/java.base/java/util/concurrent/ScheduledExecutorService.html">Javadoc de ScheduledExecutorService</a>
     * @see <a href="https://docs.oracle.com/en/java/javase/25/docs/api/java.base/java/util/concurrent/Executors.html#newSingleThreadScheduledExecutor()">Javadoc de Executors.newSingleThreadScheduledExecutor()</a>
     */
    private final ScheduledExecutorService timer = Executors.newSingleThreadScheduledExecutor();

    /**
     * Clôture programmée de la question en cours, renvoyée par {@code timer.schedule(...)}.
     * Elle permet d'annuler le timer ({@code cancel(false)}) quand la question se termine
     * avant la fin du délai. Protégé par le verrou de {@code this}.
     *
     * <p>Source : documentation Java de {@link ScheduledFuture}.</p>
     *
     * @see <a href="https://docs.oracle.com/en/java/javase/25/docs/api/java.base/java/util/concurrent/ScheduledFuture.html">Javadoc de ScheduledFuture</a>
     */
    private ScheduledFuture<?> pendingTimeout;
    /** Jeton de la question pour laquelle le timer est armé, ou -1. Protégé par le verrou de {@code this}. */
    private long armedToken = -1;

    /** Socket serveur ouvert par {@link #start()}, que {@link #stop()} ferme depuis un autre thread. */
    private final AtomicReference<ServerSocket> serverSocket = new AtomicReference<>();
    /** Pool créé par {@link #start()}, que {@link #stop()} arrête depuis un autre thread. */
    private final AtomicReference<ExecutorService> executor = new AtomicReference<>();
    /** Passe à {@code true} au premier appel de {@link #stop()}. */
    private final AtomicBoolean stopping = new AtomicBoolean(false);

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
     * Démarre le serveur et accepte les clients jusqu'à l'appel de {@link #stop()}.
     *
     * <p>Cette méthode est bloquante : chaque connexion acceptée est soumise au pool
     * sous la forme d'un {@link ClientHandler}.</p>
     *
     * @throws java.net.BindException si le port est déjà utilisé
     * @throws IOException            si le socket serveur ne peut pas être ouvert ou si une erreur
     *                                survient pendant l'acceptation d'un client
     */
    public void start() throws IOException {
        try (ServerSocket serverSocket = new ServerSocket(port);
             ExecutorService executor = Executors.newFixedThreadPool(poolSize)) {
            this.serverSocket.set(serverSocket);
            this.executor.set(executor);

            System.out.println("[Server] listening on port " + port
                    + " (pool de " + poolSize + " threads, timeout de " + timeoutSeconds + " s)");

            while (!serverSocket.isClosed()) {
                Socket clientSocket;
                try {
                    clientSocket = serverSocket.accept();
                } catch (SocketException e) {
                    if (stopping.get()) {
                        break; // stop() a fermé le socket serveur : arrêt normal.
                    }
                    throw e;
                }
                int count = connectedClients.incrementAndGet();
                if (count > poolSize) {
                    System.out.println("[Server] pool plein (" + poolSize + " threads) : "
                            + clientSocket.getRemoteSocketAddress() + " attend qu'un thread se libère");
                }
                executor.submit(new ClientHandler(clientSocket, this));
            }
        } finally {
            timer.shutdownNow();
        }
    }

    /**
     * Arrête proprement le serveur : ferme le socket serveur et les sockets des clients,
     * arrête le timer, puis laisse quelques secondes aux handlers pour se terminer.
     *
     * <p>Prévue pour être appelée par un shutdown hook (Ctrl+C sur le serveur).</p>
     */
    public void stop() {
        if (!stopping.compareAndSet(false, true)) {
            return; // stop() a déjà été appelée.
        }
        timer.shutdownNow();

        ServerSocket socket = serverSocket.get();
        if (socket == null) {
            return; // Le serveur n'a jamais démarré (port déjà utilisé, par exemple).
        }
        System.out.println("[Server] arrêt du serveur...");
        try {
            socket.close();
        } catch (IOException ignored) {
            // Le socket serveur est déjà fermé : rien de plus à faire.
        }
        for (ClientHandler client : clients.values()) {
            client.close();
        }

        ExecutorService pool = executor.get();
        if (pool != null) {
            pool.shutdown();
            try {
                if (!pool.awaitTermination(SHUTDOWN_GRACE_SECONDS, TimeUnit.SECONDS)) {
                    pool.shutdownNow();
                }
            } catch (InterruptedException e) {
                pool.shutdownNow();
                Thread.currentThread().interrupt();
            }
        }
        System.out.println("[Server] serveur arrêté");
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
     * <p>Après chaque résultat, le timer de question est réarmé si une nouvelle question
     * a commencé, ou annulé si la partie est terminée.</p>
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
        rearmTimer();
        return outcome;
    }

    /**
     * Arme le timer pour la question en cours si ce n'est pas déjà fait, ou l'annule s'il n'y a
     * plus de partie. Doit être appelée sous le verrou de {@code this}.
     *
     * <p>Chaque question a un jeton unique ({@link Game#currentQuestionToken()}) : un timer
     * qui se déclenche pour une question déjà close (réponse tardive contre timeout) porte un
     * jeton périmé, et {@link Game#closeCurrentQuestion(long)} l'ignore. La décision du serveur
     * reste donc unique et cohérente.</p>
     */
    private void rearmTimer() {
        if (!game.isInGame()) {
            cancelTimeout();
            return;
        }
        long token = game.currentQuestionToken();
        if (token == armedToken) {
            return;
        }
        cancelTimeout();
        if (stopping.get()) {
            return;
        }
        armedToken = token;
        pendingTimeout = timer.schedule(() -> closeQuestionOnTimeout(token), timeoutSeconds, TimeUnit.SECONDS);
    }

    /**
     * Annule la clôture programmée de la question, s'il y en a une. Doit être appelée sous le
     * verrou de {@code this}.
     */
    private void cancelTimeout() {
        if (pendingTimeout != null) {
            pendingTimeout.cancel(false);
            pendingTimeout = null;
        }
        armedToken = -1;
    }

    /**
     * Exécutée par le timer : clôt la question identifiée par {@code token} si elle est encore
     * en cours, et diffuse {@code RESULT}, {@code TOP} puis la question suivante ou {@code END}.
     *
     * @param token jeton de la question au moment où le timer a été armé
     */
    private void closeQuestionOnTimeout(long token) {
        Outcome outcome = dispatch(() -> game.closeCurrentQuestion(token));
        if (!outcome.deliveries().isEmpty()) {
            System.out.println("[Server] temps écoulé (" + timeoutSeconds + " s) : question clôturée");
        }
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

    /**
     * Indique si le serveur est en train de s'arrêter.
     *
     * @return {@code true} après l'appel de {@link #stop()}
     */
    boolean isStopping() {
        return stopping.get();
    }
}
