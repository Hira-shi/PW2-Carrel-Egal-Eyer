package com.dai;

import com.dai.client.ClientCommand;
import com.dai.server.ServerCommand;
import picocli.CommandLine;

import java.util.concurrent.Callable;

/**
 * Point d'entrée de l'application de quiz client-serveur.
 *
 * <p>La commande principale {@code app} ne fait rien par elle-même : elle regroupe les
 * sous-commandes {@link ServerCommand} ({@code server}) et {@link ClientCommand}
 * ({@code client}). Lancée sans sous-commande, elle affiche l'aide.</p>
 *
 * <p>Exemples :</p>
 * <ul>
 *     <li>{@code java -jar target/app.jar server --port 6655}</li>
 *     <li>{@code java -jar target/app.jar client --host localhost --port 6655}</li>
 * </ul>
 *
 * @see <a href="https://picocli.info/">Documentation de picocli</a>
 */
@CommandLine.Command(
        name = "app",
        mixinStandardHelpOptions = true,
        version = "1.0",
        description = "Quiz architecture client-serveur.",
        subcommands = {
                ServerCommand.class,
                ClientCommand.class
        }
)
public class App implements Callable<Integer> {

    /** Spécification de la commande, injectée par picocli pour afficher l'aide. */
    @CommandLine.Spec
    private CommandLine.Model.CommandSpec spec;

    /**
     * Crée la commande principale. Utilisé par picocli et par {@link #main(String[])}.
     */
    public App() {
    }

    /**
     * Exécutée quand aucune sous-commande n'est donnée : affiche l'aide sur la sortie d'erreur.
     *
     * @return {@link CommandLine.ExitCode#USAGE}, car une sous-commande est attendue
     */
    @Override
    public Integer call() {
        spec.commandLine().usage(System.err);
        return CommandLine.ExitCode.USAGE;
    }

    /**
     * Analyse les arguments de la ligne de commande, exécute la sous-commande demandée
     * puis termine la JVM avec son code de sortie.
     *
     * @param args arguments de la ligne de commande
     */
    public static void main(String[] args) {
        int exitCode = new CommandLine(new App()).execute(args);
        System.exit(exitCode);
    }
}
