package com.dai.server;

import com.dai.protocol.ProtocolConstants;
import picocli.CommandLine;

import java.io.IOException;
import java.util.concurrent.Callable;

@CommandLine.Command(
        name = "server",
        mixinStandardHelpOptions = true,
        description = "Démarre le serveur de quiz."
)

/**
 * Sous-commande picocli {@code server} : lit les options de la ligne de commande,
 * les valide puis démarre un {@link QuizServer}.
 *
 * <p>Exemple : {@code java -jar target/app.jar server --port 6655 --questions 5 --timeout 20 --pool-size 10}</p>
 */
public class ServerCommand implements Callable<Integer> {

    /** Spécification de la commande, injectée par picocli pour signaler les options invalides. */
    @CommandLine.Spec
    private CommandLine.Model.CommandSpec spec;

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

    /** Nombre de threads du pool qui sert les clients. */
    @CommandLine.Option(
            names = {"--pool-size"},
            description = "Nombre de threads pour servir les clients (défaut : ${DEFAULT-VALUE}).")
    private int poolSize = 10;

    /**
     * Valide les options puis démarre le serveur. Cette méthode bloque tant que le serveur tourne.
     *
     * @return {@code 0} si le serveur s'est arrêté normalement, {@code 1} en cas d'erreur réseau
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

        try {
            new QuizServer(port, questions, timeout, poolSize).start();
        } catch (IOException e) {
            System.err.println("[Server] erreur : " + e.getMessage());
            return 1;
        }
        return CommandLine.ExitCode.OK;
    }
}
