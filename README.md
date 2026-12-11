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
- **Documentation:** [docs/report.md](docs/report.md) maps every assignment requirement to the
  implementation.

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
│       └── stats/             8086 — publishing dashboard aggregates
└── docs/
    ├── RELATORIO.md           relatório de implementação (pt)
    ├── report.md              report and requirements mapping
    └── report-original.md     earlier draft kept for reference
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
docker compose up --build
```

This starts the gateway on <http://localhost:8080> and the six services on ports 8081–8086.
Each service has its own container and JSON-file volume. Check the gateway:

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
needed for local development.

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
  errors and dropping rejected (4xx) operations.
- `RouteFilterTest` / `RouteRecorderTest` — the GPS route filter (120 m accuracy, 1 km jumps, 12 m
  minimum step) and the recording state.

## Offline behaviour

The local Room database (typed tables for users, trails, posts, comments, conversations, messages
and notifications, plus a key/value table for reviews, lists and statistics) is the local source
of truth. On launch, stored content is shown immediately and refreshed from the network. When the
backend is unreachable the UI shows a “Modo offline” notice.

Creating trails, joining a trail, posting moments, commenting, sending messages, rating,
following, marking notifications as read and managing favourite lists also work offline: the
change is applied locally and stored in a pending-operations table (outbox). The outbox is replayed
in order by a WorkManager worker when the connection returns (also triggered by `NetworkMonitor`
and at app start); ids created offline are remapped to the server ids. **Definições** shows the
number of pending changes and a “Sincronizar agora” button. Other actions (register, profile edit,
share, group membership and permissions) still need a connection.

A bundled `seed.json` populates a first-run demo even with no connection. Clearing the cache is
available in **Definições** and keeps pending changes. The Room schema is exported to
`app/schemas/`.

## Background route recording

**Gravar** in **Criar → Novo trilho** starts a foreground service (`foregroundServiceType=location`)
that keeps recording with the screen off. A notification shows the points and distance and has a
**Parar** action; tapping it reopens the trail form. The same GPS filter is applied (GPS only while
it is on, accuracy ≤ 120 m, no jumps over 1 km, 12 m minimum step).

## Known limitations

- Authentication tokens are signed-in payloads encoded as base64url JSON, not cryptographically
  signed JWTs. This is adequate for the assignment demo but must not be used in production.
- JSON-file persistence per service is intentionally simple; the REST contracts can be backed by
  MongoDB/PostgreSQL without changing the client.
- Images are stored as data URLs inside the JSON stores, which limits payload size.
- Notifications are refreshed by periodic WorkManager polling; there is no FCM push integration.
- OpenStreetMap tiles require network access; cached map tiles are not implemented.
- The backend services have no automated test suite.
- Upgrading an existing install from the old JSON cache (database version 1) recreates the local
  database; content is reloaded from `seed.json` and the server.
- The Room outbox and the background recording service are covered by build, lint and unit tests,
  but have not yet been exercised on an emulator or device.

## Documentation

- [`docs/RELATORIO.md`](docs/RELATORIO.md) — relatório de implementação em português: decisões, trabalho
  realizado, problemas corrigidos e estado de validação.
- [`docs/report.md`](docs/report.md) — architecture, data models, REST contracts and the complete
  requirements mapping for the PDM assignment.
- [`docs/report-original.md`](docs/report-original.md) — original draft of the report, kept for
  comparison with the ported implementation.
