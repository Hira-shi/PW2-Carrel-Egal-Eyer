package com.dai.server;

import com.dai.protocol.ProtocolConstants;
import picocli.CommandLine;

import java.io.IOException;
import java.net.BindException;
import java.util.concurrent.Callable;

/**
 * Sous-commande picocli {@code server} : lit les options de la ligne de commande,
 * les valide puis démarre un {@link QuizServer}.
 *
 * <p>Exemple : {@code java -jar target/app.jar server --port 6655 --questions 5 --timeout 20 --pool-size 10}</p>
 * <p>Pour les CommandLine, on s'est fait aidé par l'IA (chatgpt)</p>
 *
 * @see <a href="https://picocli.info/">Documentation de picocli</a>
 */
@CommandLine.Command(
        name = "server",
        mixinStandardHelpOptions = true,
        description = "Démarre le serveur de quiz."
)
public class ServerCommand implements Callable<Integer> {

    /** Spécification de la commande, injectée par picocli pour signaler les options invalides. */
    @CommandLine.Spec
    private CommandLine.Model.CommandSpec spec;

    /**
     * Crée la sous-commande avec les valeurs par défaut. Utilisé par picocli.
     */
    public ServerCommand() {
    }

    /** Port TCP d'écoute du serveur. */
    @CommandLine.Option(
            names = {"-p", "--port"},
            description = "Port TCP d'écoute (défaut : ${DEFAULT-VALUE}).")
    private int port = ProtocolConstants.DEFAULT_PORT;

    /** Nombre de questions tirées pour chaque partie. */
    @CommandLine.Option(
            names = {"-q", "--questions"},
            description = "Nombre de questions par partie (défaut : ${DEFAULT-VALUE}).")
    private int questions = ProtocolConstants.QUESTIONS_PER_GAME;

    /** Délai de réponse accordé pour chaque question, en secondes. */
    @CommandLine.Option(
            names = {"-t", "--timeout"},
            description = "Délai de réponse par question, en secondes (défaut : ${DEFAULT-VALUE}).")
    private int timeout = ProtocolConstants.QUESTION_TIMEOUT_SECONDS;

    /**
     * Nombre de threads du pool qui sert les clients, passé à
     * {@code Executors.newFixedThreadPool(...)} dans {@link QuizServer}.
     *
     * <p>Source : le pool de threads de taille fixe vient du cours DAI (chapitre 09 :
     * concurrence réseau).</p>
     *
     * @see <a href="https://heigvd-dai-26.github.io/chapters/09-network-concurrency.html">Cours DAI, chapitre 09 : concurrence réseau</a>
     */
    @CommandLine.Option(
            names = {"--pool-size"},
            description = "Nombre de threads pour servir les clients (défaut : ${DEFAULT-VALUE}).")
    private int poolSize = 10;

    /**
     * Valide les options puis démarre le serveur. Cette méthode bloque tant que le serveur tourne.
     *
     * @return {@code 0} si le serveur s'est arrêté normalement, {@code 1} si la banque de questions
     *         est illisible, si le port est déjà utilisé ou en cas d'erreur réseau
     * @throws CommandLine.ParameterException si une option a une valeur invalide
     */
    @Override
    public Integer call() {
        if (port < 1 || port > 65535) {
            throw new CommandLine.ParameterException(spec.commandLine(),
                    "--port doit être compris entre 1 et 65535 (reçu : " + port + ")");
        }
        if (questions < 1) {
            throw new CommandLine.ParameterException(spec.commandLine(),
                    "--questions doit être >= 1 (reçu : " + questions + ")");
        }
        if (timeout < 1) {
            throw new CommandLine.ParameterException(spec.commandLine(),
                    "--timeout doit être >= 1 (reçu : " + timeout + ")");
        }
        if (poolSize < 1) {
            throw new CommandLine.ParameterException(spec.commandLine(),
                    "--pool-size doit être >= 1 (reçu : " + poolSize + ")");
        }

        QuizServer server;
        try {
            server = new QuizServer(port, questions, timeout, poolSize);
        } catch (IllegalArgumentException | IllegalStateException e) {
            System.err.println("[Server] banque de questions illisible : " + e.getMessage());
            return 1;
        }

        // Ctrl+C sur le serveur : fermeture des sockets et des pools avant de quitter.
        Runtime.getRuntime().addShutdownHook(new Thread(server::stop, "shutdown"));

        try {
            server.start();
        } catch (BindException e) {
            // BindException : c'est l'exception que lance Java quand le serveur n'arrive pas à réserver son port.
            System.err.println("[Server] le port " + port + " est déjà utilisé."
                    + " Arrêtez l'autre programme ou choisissez un autre port avec --port.");
            return 1;
        } catch (IOException e) {
            System.err.println("[Server] erreur réseau : " + e.getMessage());
            return 1;
        }
        return CommandLine.ExitCode.OK;
    }
}
