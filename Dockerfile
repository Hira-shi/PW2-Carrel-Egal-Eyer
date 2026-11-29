# ==============================================================================
# Dockerfile pour l'application Quiz TCP (PW2 DAI)
# Etape 1 (builder) : compile le projet et produit le JAR via Maven Wrapper
# Etape 2 (runtime) : image JRE 25 legere contenant /app/app.jar
# ==============================================================================

# --- Etape 1 : Build (JDK 25 aligne sur maven.compiler.release=25) ---
FROM eclipse-temurin:25-jdk-alpine AS builder

WORKDIR /build

# Copie d'abord la config Maven pour reutiliser le cache Docker des dependances
COPY pom.xml mvnw ./
COPY .mvn .mvn

# Rend le wrapper executable et precharge les dependances
RUN chmod +x mvnw && ./mvnw dependency:go-offline -B

# Copie le code source et les ressources (dont src/main/resources/questions.txt)
COPY src src

# Genere target/app.jar (tests deja verifies via ./mvnw test)
RUN ./mvnw clean package -DskipTests -B

# --- Etape 2 : Runtime (JRE 25, sans Maven ni code source) ---
FROM eclipse-temurin:25-jre-alpine

WORKDIR /app

# Recupere uniquement le JAR executable produit a l'etape builder
COPY --from=builder /build/target/app.jar /app/app.jar

# Port TCP par defaut defini dans la specification du protocole
EXPOSE 6655

# Permet de lancer directement : docker run ... <image> server | client [options]
ENTRYPOINT ["java", "-jar", "/app/app.jar"]