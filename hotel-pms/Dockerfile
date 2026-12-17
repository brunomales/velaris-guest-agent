# ---------- Stage 1: build the application ----------
FROM eclipse-temurin:21-jdk AS build
WORKDIR /app

# Download dependencies first (cached as long as pom.xml does not change)
COPY .mvn .mvn
COPY mvnw pom.xml ./
RUN sed -i 's/\r$//' mvnw && chmod +x mvnw && ./mvnw -q -B dependency:go-offline

# Build the jar (tests run in IntelliJ / CI, not here)
COPY src src
RUN ./mvnw -q -B package -DskipTests

# ---------- Stage 2: small runtime image ----------
FROM eclipse-temurin:21-jre
WORKDIR /app

# Do not run as root
RUN useradd --system --no-create-home appuser
USER appuser

COPY --from=build /app/target/*.jar app.jar
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
