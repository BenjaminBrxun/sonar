# --- Stage 1: Build ---
FROM node:22-alpine AS builder
WORKDIR /build

# Abhängigkeiten in separatem Cache-Layer installieren
COPY package.json package-lock.json ./
RUN npm ci

# Quellcode kopieren und Produktions-Bundle erstellen
COPY . .
RUN npm run build

# --- Stage 2: Gehärtete Laufzeitumgebung (Non-Root Nginx) ---
FROM nginx/nginx-unprivileged:1.30-alpine AS runtime

USER root
ARG OS_PATCH_REV=local
RUN echo "os-patch-rev=${OS_PATCH_REV}" > /dev/null && apk update && apk upgrade --no-cache

# Mitgelieferte Nginx-Standarddateien entfernen (kein "Welcome to nginx!"-Fallback)
RUN rm -rf /usr/share/nginx/html/*

# Eigene Server-Konfiguration und ausschließlich statisches Client-Build übernehmen
COPY --chown=101:101 nginx/default.conf /etc/nginx/conf.d/default.conf
COPY --from=builder --chown=101:101 /build/dist/client /usr/share/nginx/html
RUN test -f /usr/share/nginx/html/list/index.html || test -f /usr/share/nginx/html/list.html

# Sicherheitshalber explizit Non-Root-Benutzer (nginx = UID 101) setzen
USER 101:101
EXPOSE 8080

CMD ["nginx", "-g", "daemon off;"]