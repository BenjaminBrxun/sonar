# --- Stage 1: Build ---
FROM maven:3.9.9-eclipse-temurin-21-alpine AS builder
WORKDIR /build

# Abhängigkeiten in separatem Layer cachen
COPY pom.xml .
RUN mvn dependency:go-offline -B

# Erst jetzt Quellcode kopieren und bauen
COPY src ./src
RUN mvn clean package -DskipTests -B

# --- Stage 2: Gehärtete Laufzeitumgebung ---
FROM eclipse-temurin:21-jre-alpine AS runtime
WORKDIR /app

# Alpine-Systempakete patchen (schließt OS-CVEs in OpenSSL, BusyBox und SQLite)
ARG OS_PATCH_REV=local
RUN echo "os-patch-rev=${OS_PATCH_REV}" > /dev/null && apk update && apk upgrade --no-cache

# Dedizierten Non-Root-Benutzer anlegen
RUN addgroup -g 10001 -S appgroup && \
    adduser -u 10001 -S appuser -G appgroup

# Nur das ausführbare Artefakt mit korrekten Rechten übernehmen
COPY --from=builder --chown=10001:10001 /build/target/sonar-0.0.1-SNAPSHOT.jar /app/app.jar

USER 10001:10001
EXPOSE 8081

ENTRYPOINT ["java", "-XX:+UseContainerSupport", "-XX:MaxRAMPercentage=75.0", "-Djava.security.egd=file:/dev/./urandom", "-jar", "/app/app.jar"]