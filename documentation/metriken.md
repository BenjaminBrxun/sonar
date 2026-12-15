# Empirische Messwerte & Refactoring-Log (SONAR)

- **Datum der Baseline & 4.1-Messung:** 15.12.2026
- **Messumgebung (lokal):** Windows / Docker Desktop (`docker:desktop-linux`)
- **Arbeitsbranch:** `refactor/devsecops-hardening`

---

## 1. Vorher-Nachher-Vergleich: Container-Images (Abschnitt 4.1 / 5.4.1)

### Produktive Eigen-Images

| Service | Kennzahl | Vorher (Ist-Zustand) | Nachher (Refactored) | Veränderung |
| :--- | :--- | :---: | :---: | :---: |
| **`sonar-backend`** | Basis-Image (`FROM`) | `maven:3.9.9-eclipse-temurin-21-alpine` (Single-Stage) | Multi-Stage: `maven:3.9.9-...` → `eclipse-temurin:21-jre-alpine` | JDK/Maven entfernt |
| | Image-Größe | 981 MB | **438 MB** | **-55,4 %** |
| | Cold-Build (`--no-cache`) | 45,0 s | 49,9 s *(davon `mvn go-offline`: 37,7 s; `mvn package`: 7,4 s)* | Layer-Caching aktiv |
| | Cached-Rebuild (Code-Änderung) | *(nicht isoliert messbar, kein Cache-Split)* | *(noch messen)* | – |
| | Image-Export-Zeit | 6,1 s | **2,2 s** | **-63,9 %** |
| | Laufzeit-User (`Config.User`) | `root` (leer) | **`10001:10001`** (`appuser`) | Non-Root gehärtet |
| | Anzahl Layer | 14 | **8** | **-42,9 %** |
| **`sonar-frontend`** | Basis-Image (`FROM`) | `node:18-alpine` (EOL, `npm run dev`) | Multi-Stage: `node:22-alpine` → `nginx/nginx-unprivileged:1.30-alpine` | Node/Dev-Server entfernt |
| | Image-Größe | 1,19 GB (~1.190 MB) | **92,9 MB** | **-92,2 %** |
| | Cold-Build (`--no-cache`) | 67,4 s | **45,7 s** | **-32,2 %** |
| | Cached-Rebuild (Code-Änderung) | *(k. A.)* | **7,5 s** *(`npm ci`: 0,0 s CACHED; `npm run build`: 4,9 s)* | **-83,6 %** ggü. Cold-Build |
| | Image-Export-Zeit | 30,5 s | **0,4 s** | **-98,7 %** |
| | Laufzeit-User (`Config.User`) | `root` (leer) | **`101:101`** (`nginx`) | Non-Root gehärtet |
| | Anzahl Layer | 8 | 11 | – |
| **Gesamt (Produktiv)** | **Summe Image-Größe** | **~2,17 GB (2.171 MB)** | **530,9 MB** | **-75,5 %** |
| | **Summe Cold-Build-Zeit** | **112,4 s** | **95,6 s** | **-14,9 %** |

---

## 2. Ist-Analyse & Scope-Bereinigung (Abschnitt 4.1 & 4.2)

- **Entfernter Test-Service (`herne-backend`):**
  - Ist-Werte vor Entfernung: Basis-Image `maven:3.9.9-eclipse-temurin-21-alpine`, Größe **803 MB**, Cold-Build **28,6 s**, User `root`, 14 Layer, exponierter Host-Port `9091:8080`.
  - Begründung: Reiner Test-Simulator zur lokalen Event-Triggerung. Im Produktivbetrieb nach dem *Principle of Least Functionality* und zur Ressourcenschonung auf `ba-sonar` (8 GiB RAM) entfernt.
- **Interner `mqtt-broker` (`eclipse-mosquitto`):**
  - Verbleibt im Produktiv-Stack, da `sonar-backend` über `spring-integration-mqtt` fünf Event-Lifecycle-Services (`EventRegistration`, `EventCancellation`, `EventDecline`, `EventDeletion`, `EventProcession`) anbindet.
  - Härtung: Wechsel von `:latest` auf festes Versionstag (`eclipse-mosquitto:2.1.4-alpine`), Entfernung der Host-Ports (`1883`, `9001`) und WebSocket-Listener, `persistence false` + `log_dest stdout` (Rootless- & `read_only`-kompatibel), Isolierung im `internal: true`-Netzwerk.
- **Datenbank (`sonar-db`):**
  - Ist-Zustand: `postgres:13.1-alpine` (End-of-Life), Port `5432:5432` direkt auf Host exponiert, gemeinsames Netz mit Frontend.
  - Ziel-Zustand: Upgrade auf `postgres:17-alpine`, kein Host-Port, Isolierung im `internal: true`-Netzwerk (`backend-net`).

---

## 3. Funktions- & Härtungsnachweise (Abschnitt 4.1)

### Frontend-Härtung (`refactored-sonar-frontend`)
- **Testbefehl:** `docker run --rm -d --name test-fe -p 8080:8080 --read-only --tmpfs /tmp refactored-sonar-frontend` + `curl.exe -i http://localhost:8080/healthz`
- **Ergebnis:** Bestanden (`HTTP/1.1 200 OK`, Body `ok`)
- **Verifizierte Response-Header:**
  - `Server: nginx` (Versionsnummer via `server_tokens off` ausgeblendet)
  - `X-Content-Type-Options: nosniff`
  - `X-Frame-Options: SAMEORIGIN`
  - `Referrer-Policy: strict-origin-when-cross-origin`

### Architektur-Entkopplung Frontend → Backend
- **Befund:** 12 hartkodierte Aufrufe auf `http://localhost:8081` (`/api/...` und `/images/...`) in 7 Dateien unter `sonar-frontend/src/` (`EventCardModule.jsx`, `DetailComponent.jsx`, `FilterComponent.jsx`, `ListComponent.jsx`, `LoginComponent.jsx`, `interactivemap/+Page.jsx`, `list/+Page.jsx`).
- **Maßnahme:** Umstellung aller 12 Aufrufe auf relative Pfade (`/api/...`, `/images/...`) und Einrichtung eines Nginx-Reverse-Proxys (`location /api/` und `location /images/` → `http://sonar-backend:8081`) in `sonar-frontend/nginx/default.conf`.
- **Effekt:** Kein direkt exponierter Backend-Port (`8081`) auf dem Host mehr nötig; keine CORS-Konflikte; echtes *Build once, deploy anywhere* unabhängig von der Ziel-IP (`172.22.184.10`).

---

## 4. Laufzeit- & Härtungsverifikation: Compose-Stack (Abschnitt 4.2 / 5.4.1)

- **Messzeitpunkt:** 15.12.2026 (`docker compose -f compose.prod.yaml up -d`, Leerlauf nach Healthcheck-Stabilisierung)
- **Exponierte Host-Ports:** Ausschließlich `8080/tcp` (`sonar-frontend`); Backend (`8081`), Datenbank (`5432`) und Broker (`1883`) sind von außen nicht erreichbar.

### Ressourcenverbrauch & Härtungsmatrix pro Container

| Service | Image | Status (Startup) | RAM-Verbrauch / Limit | RAM % | CPU % | User | `read_only` | `cap_drop` / `security_opt` | Docker-Netzwerke |
| :--- | :--- | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :--- |
| **`sonar-backend`** | `ghcr.io/benjaminbrxun/sonar-backend:local-test` | `healthy` (16,7 s) | **264,9 MiB** / 1,5 GiB | 17,25 % | 0,17 % | `10001:10001` | `true` (`/tmp` tmpfs) | `ALL` / `no-new-privileges` | `frontend-net`, `backend-net` |
| **`sonar-db`** | `postgres:17-alpine` | `healthy` (6,1 s) | **60,07 MiB** / 1,0 GiB | 5,87 % | 0,01 % | `postgres` (Entrypoint-Drop) | `false` (Volume) | `ALL` (+5 Init-Caps) / `no-new-privileges` | `backend-net` (`internal: true`) |
| **`sonar-frontend`** | `ghcr.io/benjaminbrxun/sonar-frontend:local-test` | `healthy` | **12,72 MiB** / 128 MiB | 9,94 % | 0,00 % | `101:101` | `true` (`/tmp`, `/var/cache/nginx` tmpfs) | `ALL` / `no-new-privileges` | `frontend-net` |
| **`mqtt-broker`** | `eclipse-mosquitto:2.1.4-alpine` | `healthy` (1,1 s) | **3,58 MiB** / 64 MiB | 5,60 % | 0,03 % | `1883:1883` | `true` | `ALL` / `no-new-privileges` | `backend-net` (`internal: true`) |
| **Gesamt (Stack)** | **4 Services** | **4 / 4 `healthy`** | **341,27 MiB** / 2.816 MiB | **12,1 %** | **0,21 %** | – | – | – | – |

- **Bewertung gegen Zielhardware `ba-sonar` (NFA-03):** Der gesamte Produktiv-Stack benötigt im Leerlauf rund **341,3 MiB RAM** (~**4,2 %** der 8 GiB Gesamtkapazität der VM) und bleibt selbst unter den harten `mem_limit`-Obergrenzen (2,75 GiB) deutlich unterhalb der Systemgrenze.

Ergänze in Abschnitt 4 deiner metriken.md die gemessenen Werte aus docker stats:

    sonar-backend: 264,9 MiB / 1,5 GiB (17,25 %)

    sonar-db: 60,07 MiB / 1 GiB (5,87 %)

    sonar-frontend: 12,72 MiB / 128 MiB (9,94 %)

    mqtt-broker: 3,58 MiB / 64 MiB (5,60 %)

    Gesamter RAM-Bedarf (Leerlauf): ~341,3 MiB (4,2 % der 8 GiB VM-Kapazität auf ba-sonar)

    