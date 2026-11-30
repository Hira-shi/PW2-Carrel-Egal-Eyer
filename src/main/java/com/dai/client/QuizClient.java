package com.dai.client;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.net.ConnectException;
import java.net.Socket;
import java.net.UnknownHostException;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Client du quiz : se connecte au serveur et propose un REPL au joueur.
 *
 * <p>Le client utilise trois threads :</p>
 * <ul>
 *     <li>le thread principal traduit les saisies en commandes du protocole et les envoie ;</li>
 *     <li>un thread d'écoute affiche les messages poussés par le serveur dès qu'ils arrivent ;</li>
 *     <li>un thread clavier lit le terminal et met chaque ligne tapée dans une file.</li>
 * </ul>
 *
 * <p>Grâce à la file, le thread principal peut aussi être réveillé par le thread d'écoute
 * quand la connexion est perdue : le REPL se termine alors proprement, sans attendre que
 * l'utilisateur tape quelque chose.</p>
 *
 * <p>Sources : l'ouverture du {@link Socket} et des flux UTF-8 en try-with-resources, la lecture
 * avec {@code readLine()} et l'écriture avec {@code write(ligne + "\n")} suivi de
 * {@code flush()} reprennent le client TCP du cours DAI (chapitre 08). Les erreurs
 * {@code ConnectException} (serveur injoignable) et la création des threads
 * ({@code Thread.ofPlatform()}) suivent les chapitres 08 et 09. Les drapeaux partagés entre
 * threads sont des {@link AtomicBoolean}, comme le recommande le chapitre 09.</p>
 *
 * @see <a href="https://heigvd-dai-26.github.io/chapters/08-tcp-and-udp.html">Cours DAI, chapitre 08 : TCP et UDP</a>
 * @see <a href="https://heigvd-dai-26.github.io/chapters/09-network-concurrency.html">Cours DAI, chapitre 09 : concurrence réseau</a>
 */
public class QuizClient {

    /** Délai d'attente du {@code BYE} du serveur après un {@code QUIT}, en millisecondes. */
    private static final int QUIT_TIMEOUT_MS = 2000;
    /** Invite de saisie affichée au joueur. */
    private static final String PROMPT = "> ";

    /** Adresse ou nom d'hôte du serveur. */
    private final String host;
    /** Port TCP du serveur. */
    private final int port;
    /**
     * Saisies en attente de traitement par le REPL. Alimentée par le thread clavier, et par le
     * thread d'écoute pour réveiller le REPL quand la connexion est perdue.
     */
    private final BlockingQueue<String> inputs = new LinkedBlockingQueue<>();

    /** {@code true} entre {@code QUESTION} et {@code RESULT}, pour autoriser le raccourci 1 à 4. */
    private final AtomicBoolean inQuestion = new AtomicBoolean(false);
    /** {@code true} quand le joueur a demandé à quitter. */
    private final AtomicBoolean quitting = new AtomicBoolean(false);
    /** {@code true} quand la connexion a été perdue sans que le joueur ait quitté. */
    private final AtomicBoolean connectionLost = new AtomicBoolean(false);

    /**
     * Crée un client de quiz.
     *
     * @param host adresse ou nom d'hôte du serveur
     * @param port port TCP du serveur
     */
    public QuizClient(String host, int port) {
        this.host = host;
        this.port = port;
    }

    /**
     * Se connecte au serveur et lance le REPL jusqu'à ce que le joueur quitte ou que la
     * connexion soit perdue. Les erreurs réseau sont affichées sous forme de messages
     * compréhensibles, jamais de stack trace.
     *
     * @return {@code 0} si le joueur a quitté normalement, {@code 1} en cas d'erreur réseau
     */
    public int run() {
        try (Socket socket = new Socket(host, port);
             BufferedReader in = new BufferedReader(
                     new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
             BufferedWriter out = new BufferedWriter(
                     new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8))) {

            print("Connecté au serveur " + host + ":" + port + ". Tapez 'HELP' pour la liste des commandes.");

            Thread listener = Thread.ofPlatform().name("listener").start(() -> listen(in));
            Thread.ofPlatform().daemon().name("keyboard").start(this::readKeyboard);

            repl(out);

            if (quitting.get()) {
                listener.join(QUIT_TIMEOUT_MS);
            }
            return connectionLost.get() ? 1 : 0;
        } catch (UnknownHostException e) {
            System.err.println("Hôte inconnu : '" + host + "'. Vérifiez l'adresse donnée avec --host.");
        } catch (ConnectException e) {
            System.err.println("Impossible de joindre le serveur " + host + ":" + port + ".");
            System.err.println("Vérifiez que le serveur est lancé, et l'hôte (--host) et le port (--port).");
        } catch (IOException e) {
            System.err.println();
            System.err.println("Connexion au serveur perdue (" + e.getMessage() + "). Le client se ferme.");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        return 1;
    }

    /**
     * Boucle du REPL : traduit chaque saisie et l'envoie au serveur, jusqu'à {@code quit}
     * ou la perte de la connexion.
     *
     * @param out flux d'écriture vers le serveur
     * @throws IOException          si l'envoi au serveur échoue
     * @throws InterruptedException si le thread est interrompu pendant l'attente d'une saisie
     */
    private void repl(BufferedWriter out) throws IOException, InterruptedException {
        while (true) {
            String input = inputs.take();
            if (connectionLost.get()) {
                return;
            }
            InputTranslator.Translation translation = InputTranslator.translate(input, inQuestion.get());
            if (translation.getMessage() != null) {
                print(translation.getMessage());
            } else if (translation.getToSend() == null) {
                prompt();
            }
            if (translation.getToSend() != null) {
                if (translation.isQuit()) {
                    quitting.set(true);
                }
                out.write(translation.getToSend() + "\n");
                out.flush();
            }
            if (translation.isQuit()) {
                return;
            }
        }
    }

    /**
     * Boucle du thread d'écoute : affiche chaque message du serveur dès qu'il arrive.
     * Si la connexion se ferme sans que le joueur ait quitté, prévient le joueur et réveille
     * le REPL pour qu'il se termine.
     *
     * @param in flux de lecture depuis le serveur
     */
    private void listen(BufferedReader in) {
        try {
            String line;
            while ((line = in.readLine()) != null) {
                if (line.startsWith("QUESTION ")) {
                    inQuestion.set(true);
                } else if (line.startsWith("RESULT ") || line.startsWith("END")) {
                    inQuestion.set(false);
                }
                print(ServerMessageFormatter.format(line));
                if (line.equals("BYE")) {
                    return;
                }
            }
        } catch (IOException e) {
            // Socket fermé : traité ci-dessous comme une perte de connexion.
        }
        if (!quitting.get()) {
            connectionLost.set(true);
            print("Connexion au serveur perdue. Le client se ferme.");
            inputs.offer(""); // Réveille le REPL.
        }
    }

    /**
     * Boucle du thread clavier : met chaque ligne tapée dans la file des saisies.
     * La fin de l'entrée standard (Ctrl+D) est traitée comme {@code quit}.
     */
    private void readKeyboard() {
        BufferedReader keyboard = new BufferedReader(new InputStreamReader(System.in, StandardCharsets.UTF_8));
        try {
            String line;
            while ((line = keyboard.readLine()) != null) {
                inputs.offer(line);
            }
        } catch (IOException e) {
            // Entrée standard illisible : on quitte comme sur Ctrl+D.
        }
        inputs.offer("quit");
    }

    /**
     * Affiche un message au début d'une nouvelle ligne, puis réaffiche l'invite de saisie.
     * Synchronisée pour que les messages du serveur et du REPL ne se mélangent pas à l'écran.
     *
     * @param text texte à afficher, éventuellement sur plusieurs lignes
     */
    private synchronized void print(String text) {
        System.out.print("\r" + text + "\n" + PROMPT);
        System.out.flush();
    }

    /** Réaffiche seulement l'invite de saisie. */
    private synchronized void prompt() {
        System.out.print(PROMPT);
        System.out.flush();
    }
}
