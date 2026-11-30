# PW2 - Quiz multijoueur en TCP

Ce projet est un jeu de quiz multijoueur fonctionnant en TCP.
Un serveur multi-clients gère les connexions et le déroulement des parties.
Chaque joueur s'y connecte avec un client REPL, directement depuis son terminal.
L'application est écrite en Java et distribuée sous forme de JAR exécutable.

## Spécification du protocole

Le protocole applicatif est décrit dans [docs/PROTOCOL.md](docs/PROTOCOL.md).


## Règles du jeu

Cette section précise les règles du quiz, complémentaires à la [spécification du protocole](docs/PROTOCOL.md).

- **Nombre de questions (`N`) :** Une partie lancée sans thème spécifique comporte `5` questions tirées aléatoirement. Si une partie est lancée avec un filtre de thème et que ce dernier contient moins de `5` questions, la partie se joue sur toutes les questions disponibles pour ce thème.


- **Temps de réponse :** Chaque question dispose d'un délai maximum de `20` secondes. Elle se clôture plus tôt dès que tous les joueurs présents ont répondu.


- **Attribution des points :** Seules les bonnes réponses rapportent des points, en fonction de l'ordre d'arrivée parmi les bonnes réponses :
  - 1er bonne réponse : `1000` points
  - 2e bonne réponse : `800` points
  - 3e bonne réponse : `600` points
  - 4e bonne réponse : `400` points
  - 5e bonne réponse et suivantes : `200` points
  - Mauvaise réponse ou délai dépassé (`TIMEOUT`) : `0` point


- **Classement et départage :** Les joueurs sont classés par score décroissant. En cas d'égalité de score, le départage se fait par ordre alphabétique croissant du pseudo, sans tenir compte de la casse (`Alice` est devant `bob`).


- **Fin de partie :** Après l'affichage du podium (`END`), tous les joueurs reviennent automatiquement dans le lobby et les scores repartent à `0` à la partie suivante.

## Prérequis

- [Java 25](https://openjdk.org/projects/jdk/25/)
- [Docker](https://docs.docker.com/get-docker/)
- [Git](https://git-scm.com/downloads)

Maven n'a pas besoin d'être installé : le projet utilise le Maven Wrapper (`./mvnw`).

## Cloner et compiler

```bash
git clone https://github.com/Hira-shi/PW2-Carrel-Egal-Eyer.git
cd PW2-Carrel-Egal-Eyer
./mvnw clean package
```

Le JAR exécutable est généré dans `target/app.jar`.

## Lancer l'application avec le JAR

Afficher l'aide générale :

```bash
java -jar target/app.jar --help
```

### Serveur

```bash
java -jar target/app.jar server
```

Options disponibles :

- `-p`, `--port <port>` : port TCP d'écoute (défaut : `6655`)
- `-q`, `--questions <n>` : nombre de questions par partie (défaut : `5`)
- `-t`, `--timeout <sec>` : délai de réponse par question en secondes (défaut : `20`)
- `--pool-size <n>` : nombre de threads du pool client (défaut : `10`)

```bash
java -jar target/app.jar server --help
```

### Client

Dans un autre terminal :

```bash
java -jar target/app.jar client
```

Afficher les options du client :

```bash
java -jar target/app.jar client --help
```

Options disponibles :

- `-H`, `--host <hote>` : adresse ou nom d'hôte du serveur (défaut : `localhost`)
- `-p`, `--port <port>` : port TCP du serveur (défaut : `6655`)

## Lancer avec Docker

Aucune installation de Java ou de Maven n'est nécessaire : Docker suffit.

### Récupérer l'image publique

```bash
docker pull ghcr.io/px55avd/pw2-carrel-egal-eyer:latest
```

### Lancer le serveur

```bash
docker run --rm -p 6655:6655 ghcr.io/px55avd/pw2-carrel-egal-eyer:latest server
```

### Lancer un client (dans un autre terminal)

Sur **macOS / Windows (Docker Desktop)** :

```bash
docker run --rm -it ghcr.io/px55avd/pw2-carrel-egal-eyer:latest client --host host.docker.internal
```

Sur **Linux** (ajoute la résolution de `host.docker.internal` vers la machine hôte) :

```bash
docker run --rm -it --add-host=host.docker.internal:host-gateway ghcr.io/px55avd/pw2-carrel-egal-eyer:latest client --host host.docker.internal
```

*(Pour vous connecter à un serveur sur une autre machine du réseau, remplacez `host.docker.internal` par son adresse IP et ajoutez `--port <port>` si le port par défaut `6655` a été modifié.)*

## Construire et publier l'image

```bash
# 1. Cloner le dépôt et compiler le JAR
git clone https://github.com/Hira-shi/PW2-Carrel-Egal-Eyer.git
cd PW2-Carrel-Egal-Eyer
./mvnw clean package

# 2. Se connecter à GitHub Container Registry (Personal Access Token avec write:packages)
echo "$GITHUB_TOKEN" | docker login ghcr.io -u px55avd --password-stdin

# 3. Construire l'image multi-architecture et publier l'image sur GHCR
docker buildx build --platform linux/amd64,linux/arm64 \
  -t ghcr.io/px55avd/pw2-carrel-egal-eyer:latest --push .
```

> **Note (Linux sans builder multi-architecture) :** La commande `docker buildx` ci-dessus fonctionne directement avec Docker Desktop (macOS/Windows). Sur une installation Linux standard, créez d'abord un builder (`docker buildx create --use`) ou utilisez les commandes classiques mono-architecture :
> ```bash
> docker build -t ghcr.io/px55avd/pw2-carrel-egal-eyer:latest .
> docker push ghcr.io/px55avd/pw2-carrel-egal-eyer:latest
> ```

## Lancer les tests

```bash
./mvnw test
```

## Dépendances

| Dépendance | Version | Utilisation |
|---|---|---|
| [picocli](https://picocli.info/) | 4.7.7 | Définition de la ligne de commande, des sous-commandes et de leurs options |
| [JUnit 5](https://junit.org/junit5/) | 5.11.0 | Écriture et exécution des tests |

La partie réseau utilise uniquement les classes Java vues dans le cours, sans
bibliothèque réseau externe.

Le plugin de build [Maven Shade](https://maven.apache.org/plugins/maven-shade-plugin/)
sert à produire un JAR exécutable contenant les dépendances nécessaires.

## Sources et usage de l'IA

### Sources

- [Documentation de picocli](https://picocli.info/)
- [Documentation de Maven Wrapper](https://maven.apache.org/tools/wrapper/)
- [Documentation de Maven Shade Plugin](https://maven.apache.org/plugins/maven-shade-plugin/)
- [Conventional Commits](https://www.conventionalcommits.org/fr/v1.0.0/)
- [Cours DAI, chapitre 08 : TCP et UDP](https://heigvd-dai-26.github.io/chapters/08-tcp-and-udp.html) et ses slides ([partie 1](https://heigvd-dai-26.github.io/slides/08-tcp-udp-part-1.html), [partie 2](https://heigvd-dai-26.github.io/slides/08-tcp-udp-part-2.html)) : `ServerSocket`, boucle `accept()`, flux `BufferedReader`/`BufferedWriter` en UTF-8, délimitation par `\n` et `flush()`, utilisés dans `QuizServer`, `ClientHandler`, `LineReader` et `QuizClient`
- [Cours DAI, chapitre 09 : concurrence réseau](https://heigvd-dai-26.github.io/chapters/09-network-concurrency.html) : `ExecutorService` à taille fixe, `ClientHandler implements Runnable`, threads virtuels, `ConcurrentHashMap`, `AtomicInteger` et `AtomicBoolean`, utilisés dans `QuizServer`, `ClientHandler` et `QuizClient`
- Documentation Java : [`ScheduledExecutorService`](https://docs.oracle.com/en/java/javase/25/docs/api/java.base/java/util/concurrent/ScheduledExecutorService.html) (timer de question), [`BlockingQueue`](https://docs.oracle.com/en/java/javase/25/docs/api/java.base/java/util/concurrent/BlockingQueue.html) (file sortante par client), [`CharsetDecoder`](https://docs.oracle.com/en/java/javase/25/docs/api/java.base/java/nio/charset/CharsetDecoder.html) (rejet de l'UTF-8 invalide), [`AtomicReference`](https://docs.oracle.com/en/java/javase/25/docs/api/java.base/java/util/concurrent/atomic/AtomicReference.html) (socket serveur et pool partagés avec l'arrêt du serveur)

### Usage de l'IA

Claude (Anthropic) a été utilisé pour :

- Générer les README.md et CONTRIBUTING.md
- Javadoc
- Certains tests unitaires

Gemini (Google) a été utilisé pour :

- Structurer et relire la spécification du protocole applicatif (`docs/PROTOCOL.md`) ainsi que pour la syntaxe des diagrammes Mermaid.
- Corriger une erreur sur les paramètres de 'COPY' du `Dockerfile` et aider pour la procédure de publication sur GHCR.
- Aider à la relecture de code.

Les propositions ont été relues, adaptées et testées par l'équipe.

## Auteurs

- Jérémie Carrel
- Omar Egal Ahmed
- Kaeno Eyer
