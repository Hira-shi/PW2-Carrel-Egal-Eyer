package com.dai.client;

import com.dai.protocol.ProtocolConstants;
import picocli.CommandLine;

import java.util.concurrent.Callable;

/**
 * Sous-commande picocli {@code client} : lit les options de la ligne de commande,
 * les valide puis lance un {@link QuizClient}.
 *
 * <p>Exemple : {@code java -jar target/app.jar client --host localhost --port 6655}</p>
 * <p>Note IA : L'IA nous a aidé pour les commandeLine (chatgpt)</p>
 *
 * @see <a href="https://picocli.info/">Documentation de picocli</a>
 */
@CommandLine.Command(
        name = "client",
        mixinStandardHelpOptions = true,
        description = "Démarre le client de quiz."
)
public class ClientCommand implements Callable<Integer> {

    /** Spécification de la commande, utilisée pour signaler une option invalide. */
    @CommandLine.Spec
    private CommandLine.Model.CommandSpec spec;

    /**
     * Crée la sous-commande avec les valeurs par défaut. Utilisé par picocli.
     */
    public ClientCommand() {
    }

    /** Adresse ou nom d'hôte du serveur. */
    @CommandLine.Option(
            names = {"-H", "--host"},
            description = "Adresse ou nom d'hôte du serveur (défaut : ${DEFAULT-VALUE}).",
            defaultValue = "localhost")
    private String host;

    /** Port TCP du serveur. */
    @CommandLine.Option(
            names = {"-p", "--port"},
            description = "Port TCP du serveur (défaut : ${DEFAULT-VALUE}).",
            defaultValue = "" + ProtocolConstants.DEFAULT_PORT)
    private int port;

    /**
     * Valide les options puis lance le client. Cette méthode bloque tant que le joueur joue.
     *
     * @return {@code 0} si le joueur a quitté normalement, {@code 1} en cas d'erreur réseau
     * @throws CommandLine.ParameterException si une option a une valeur invalide
     */
    @Override
    public Integer call() {
        if (port < 1 || port > 65535) {
            throw new CommandLine.ParameterException(spec.commandLine(),
                    "--port doit être compris entre 1 et 65535 (reçu : " + port + ")");
        }
        return new QuizClient(host, port).run();
    }
}
