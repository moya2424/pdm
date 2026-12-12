# TrailLink

TrailLink is a native Android social app for hikers. People can discover trails, record or draw
their own routes with GPS, join a walk and talk to the group, and share photos or notes with a
chosen audience.

The client is written in **Kotlin + Jetpack Compose**. It talks to seven independent
**TypeScript/Express** REST services (kept from the original TrailLink project) behind an API
gateway, orchestrated with **Docker Compose**. The project is the practical assignment for
*Mobile Application Design & Development (PDM)*.

- **Application:** hikers, trail leaders and outdoor clubs.
- **Content:** georeferenced trails and social posts (photos / notes / stories) attached to trails.
- **Documentation:** [docs/RELATORIO.md](docs/RELATORIO.md) (PDF:
  [docs/Relatorio-TrailLink-PDM.pdf](docs/Relatorio-TrailLink-PDM.pdf)) maps every assignment
  requirement to the implementation.

## Main features

| Area | What it does |
|------|--------------|
| **Explorar** | Search by name or place, filter by category, sort by date/rating/views/likes, “perto de mim” with GPS, people search and follow/unfollow. A “Para ti” section ranks trails by interests, followed creators and rating. |
| **Momentos** | Social feed of photos, stories and notes. Public, followers-only or group-only visibility. Like, comment and share in-app. |
| **Criar** | Create a trail by tapping start/end/waypoints on an OpenStreetMap map, or record a live GPS track. Add name, area, category, difficulty, elevation and an optional cover photo. Create social moments with camera or gallery images. |
| **Trilhos** | Trail detail with route polyline, distance, elevation, rating (stars + review + improvement suggestion), group chat entry, comments and join action. |
| **Grupos** | One conversation per trail. Creator chooses `Aberto`, `Amigos` or `Anúncios`; members can be added by `@tag`; messages are permission-checked by the chat service. |
| **Perfil** | Profile, interests, published trails and moments, named favourite lists, followers/following and a statistics dashboard (published count, views, likes, average rating, histogram and monthly activity). |
| **Notificações** | In-app notification feed plus optional local Android notifications refreshed by WorkManager. |
| **Definições** | Change the server URL, toggle notifications, clear the offline cache, see app information. |

Visitors can use the app without an account: they see public trails and posts and can search.
Joining, publishing, rating, following, chatting and saving favourites require login.

## Demo accounts

The seeded data contains these accounts (also bundled in `app/src/main/assets/seed.json`):

| User | Password |
|------|----------|
| `ana_trails` | `ana123` |
| `joao_outdoor` | `joao123` |
| `estrela_club` | `club123` |
| `ines_nature` | `ines123` |

The passwords live only in the users service (hashed with scrypt when it starts); the app no
longer ships them. Signing in without network works for accounts that already signed in online
on that device.

## Repository layout

```
.
├── app/                       Android app (Kotlin, Jetpack Compose)
│   └── src/main/java/pt/traillink/app
│       ├── data/              REST client, Room database and offline outbox, preferences,
│       │                      GPS and background route recording, camera, images
│       ├── di/                manual dependency container
│       ├── domain/            models, GeoUtils, visibility rules
│       └── ui/                screens + ViewModels (MVVM), navigation shell
├── gradle/
│   ├── libs.versions.toml     version catalog
│   └── wrapper/               Gradle wrapper
├── build.gradle.kts
├── settings.gradle.kts
├── gradle.properties
├── gradlew / gradlew.bat
├── .gitignore
├── README.md
├── backend/
│   ├── docker-compose.yml     all seven services
│   └── services/
│       ├── gateway/           8080 — single public entry point
│       ├── users/             8081 — accounts, profiles, follow graph
│       ├── trails/            8082 — trails, waypoints, joins, search
│       ├── posts/             8083 — posts, comments, ratings, favourites, shares
│       ├── chat/              8084 — conversations, members, messages, permissions
│       ├── notifications/     8085 — notification feed
│       ├── stats/             8086 — publishing dashboard aggregates
│       └── shared/            auth (signed tokens, password hashing), atomic JSON store,
│                              ids, service-to-service calls, idempotency, validation
│   ├── tests/                 end-to-end tests of the seven services through the gateway
│   └── .env.example           TOKEN_SECRET / INTERNAL_TOKEN template
└── docs/
    ├── RELATORIO.md           relatório final do trabalho prático (pt)
    ├── Relatorio-TrailLink-PDM.pdf  versão PDF do relatório
    └── img/                   diagramas SVG usados no relatório
```

## Prerequisites

- Android Studio 2026.1 or newer (the project was built with AGP 9.4.1 / Gradle 9.9.4 / Kotlin 2.5.0).
- Android SDK **37** and an emulator or device with **API 26+**.
- The JDK bundled with Android Studio (`/Applications/Android Studio.app/Contents/jbr/Contents/Home`)
  or any JDK 17+. The app is compiled for Java 11 (`sourceCompatibility`/`jvmTarget` 11).
- Library and plugin versions are declared in the version catalog `gradle/libs.versions.toml`.
- Node.js **20+** and npm for running the services without Docker.
- Docker Desktop (optional, recommended for the full microservice setup).

## 1. Start the backend

### Option A — Docker Compose (recommended)

```bash
cd backend
cp .env.example .env   # then set TOKEN_SECRET and INTERNAL_TOKEN to long random values
docker compose up --build
```

This starts the gateway on <http://localhost:8080>. The six services run on ports 8081–8086
**inside** the compose network only: the gateway is the single public entry point, so the
internal endpoints cannot be reached from outside. Each service has its own container and
JSON-file volume. Without a `.env` file, development secrets are used (and each service prints a
warning). Check the gateway:

```bash
curl http://localhost:8080/health
```

To stop the stack press `Ctrl+C`, or run `docker compose down`. Add `-v` only if you also want to
delete all persisted data (`docker compose down -v`).

### Option B — local Node.js processes

Install dependencies once:

```bash
cd backend
for service in users trails posts chat notifications stats gateway; do
  (cd "services/$service" && npm install)
done
```

Start all services (each writes its log to `/tmp/traillink-<service>.log`):

```bash
cd backend
for service in users trails posts chat notifications stats gateway; do
  (cd "services/$service" && npm start > "/tmp/traillink-$service.log" 2>&1) &
done
wait
```

The gateway’s defaults point at `localhost:8081`–`localhost:8086`, so no environment variables are
needed for local development. The services then use the development `TOKEN_SECRET` /
`INTERNAL_TOKEN` and keep their data in `services/<service>/data/db.json` (ignored by git and
created from the seed on first start).

## 2. Build and run the Android app

The emulator reaches the host machine through `10.0.2.2`; the debug build defaults to
`http://10.0.2.2:8080/`. For a physical device, use the computer’s LAN IP (for example
`http://192.168.1.20:8080/`) in **Perfil → Definições → Servidor**.

```bash
export JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home"

# Build
./gradlew :app:assembleDebug

# Install on a running emulator/device and launch
./gradlew :app:installDebug
adb shell am start -n pt.traillink.app.debug/pt.traillink.app.MainActivity
```

Or open the project in Android Studio and press **Run**. The debug application ID is
`pt.traillink.app.debug`; the release ID is `pt.traillink.app`.

### Where is the APK?

Build outputs are kept **outside** the project folder, in a local Gradle cache, because this
project lives in an iCloud-synced Desktop folder. iCloud’s sync daemon creates `file 2.ext`
conflict copies of generated resources and dex files while Gradle is running, which makes AGP fail
with duplicate resources/classes. The cache path is stable per checkout:

```bash
find "$HOME/Library/Caches/TrailLinkBuild" -name app-debug.apk -print
```

You can override the location:

```bash
./gradlew :app:assembleDebug -Ptraillink.buildDir=/some/local/path
```

On Linux the default is `~/.cache/trailink-build`. The sources, the app and the backend are all
inside this folder; only generated build artifacts are external.

## Tests

```bash
./gradlew :app:testDebugUnitTest
# full check used for validation
./gradlew clean assembleDebug testDebugUnitTest lintDebug
```

The Robolectric tests download the API 35 `android-all` runtime the first time they run, so that
first run needs network access.

Backend end-to-end tests (they start the seven services on free ports with temporary data):

```bash
cd backend
npm install
npm run install:services
npm test
```

They check signed tokens, password hashing, group permissions (Aberto/Amigos/Anúncios), member
removal, internal endpoints blocked at the gateway, idempotent creations, validation, single-post
visibility and view counting.

The app can also be tested against a running backend (opt-in, skipped otherwise):

```bash
TRAILLINK_BACKEND_URL=http://localhost:8080/ ./gradlew :app:testDebugUnitTest --tests '*BackendContractTest*'
```

The unit tests cover:

- `GeoUtilsTest` — haversine distance, route distance rounding, edge cases.
- `VisibilityTest` — public/followers/group post visibility for visitors, authors, followers and
  group members.
- `TrailQueryEngineTest` — text/category/area/radius filtering and every sort order.
- `ExploreUiStateTest` — personalised “Para ti” ranking and its guard conditions.
- `ProfileUiStateTest` — dashboard fallbacks and aggregated statistics.
- `ApiResponseTest` — follow/share acknowledgements and the gateway health payload.
- `CacheStoreRoomTest` (Robolectric, in-memory Room) — seeding, refreshes that keep rows created
  offline, local-id → server-id remapping and an outbox replay through Room.
- `OutboxProcessorTest` / `IdRemapperTest` — replay order, id rewriting, retry on network/5xx
  errors, dropping rejected (4xx) operations, keeping the queue on 401 and not re-sending
  creations that already reached the server.
- `OfflinePersistenceRepositoryTest` also checks that queued changes belong to the user who
  made them, the idempotency keys, a comment on a post that only exists on the device and the
  offline login.
- `RouteFilterTest` / `RouteRecorderTest` — the GPS route filter (120 m accuracy, jumps that are
  impossible for the elapsed time, re-anchoring after a long signal loss, 12 m minimum step) and
  the recording state.
- `BackendContractTest` — the real repository, Retrofit API and outbox against a running backend
  (opt-in, see above).

## Offline behaviour

The local Room database (typed tables for users, trails, posts, comments, conversations, messages
and notifications, plus a key/value table for reviews, lists and statistics) is the local source
of truth. On launch, stored content is shown immediately and refreshed from the network. When the
backend is unreachable the UI shows a “Modo offline” notice.

Creating trails, joining a trail, posting moments, commenting, sending messages, rating,
following, marking notifications as read and managing favourite lists also work offline: the
change is applied locally and stored in a pending-operations table (outbox). The outbox is replayed
in order by a WorkManager worker when the connection returns (also triggered by `NetworkMonitor`
and at app start); ids created offline are remapped to the server ids. Each queued change belongs
to the user who made it and is only sent with that user's session. Creations carry their local id
as `Idempotency-Key`, so a request whose response was lost is not created twice. If the session
expires (HTTP 401) the queue waits for the next login instead of being dropped. Screens reload
automatically after a sync. **Definições** shows the
number of pending changes and a “Sincronizar agora” button. Other actions (register, profile edit,
share, group membership and permissions) still need a connection.

A bundled `seed.json` populates a first-run demo even with no connection. Clearing the cache is
available in **Definições** and keeps pending changes. The Room schema is exported to
`app/schemas/`.

## Background route recording

**Gravar** in **Criar → Novo trilho** starts a foreground service (`foregroundServiceType=location`)
that keeps recording with the screen off. A notification shows the points and distance and has a
**Parar** action; tapping it reopens the trail form. The same GPS filter is applied (GPS only while
it is on, accuracy ≤ 120 m, no jumps that are impossible for the elapsed time — more than 1 km or
faster than 80 km/h —, 12 m minimum step). After three far fixes in a row (a tunnel, a long signal
loss) the route continues from the new position instead of getting stuck.

## Known limitations

- Tokens are HMAC-SHA256 signed and expire after 30 days, passwords are hashed with scrypt and the
  app stores the token encrypted with the Android Keystore. There is no refresh token or
  revocation list; `TOKEN_SECRET` and `INTERNAL_TOKEN` must be set to real secrets outside a demo.
- JSON-file persistence per service is intentionally simple; the REST contracts can be backed by
  MongoDB/PostgreSQL without changing the client.
- Images are stored as data URLs inside the JSON stores, which limits payload size.
- Notifications are refreshed by periodic WorkManager polling; there is no FCM push integration.
- OpenStreetMap tiles require network access; cached map tiles are not implemented.
- Upgrading an existing install from the old JSON cache (database version 1) recreates the local
  database; content is reloaded from `seed.json` and the server. Version 2 → 3 is migrated and
  keeps pending changes. Sessions from older app versions (unsigned tokens) are discarded: sign in
  again.
- The Room outbox and the background recording service are covered by build, lint and unit tests,
  but have not yet been exercised on an emulator or device.

## Documentation

- [`docs/RELATORIO.md`](docs/RELATORIO.md) — relatório final em português: requisitos, arquitetura,
  microserviços e endpoints REST, módulos MVVM, modelo de dados, offline, interface, hardware,
  permissões, testes e limitações.
- [`docs/Relatorio-TrailLink-PDM.pdf`](docs/Relatorio-TrailLink-PDM.pdf) — o mesmo relatório em PDF.
