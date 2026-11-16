# TrailLink — Written Report

**Course:** Mobile Application Design & Development (PDM) — Practical Assignment V1.0
**Submission date:** 15 December 2026
**Author:** (student name)

---

## 1. Introduction

### 1.1 The application

**TrailLink** is a native Android social app for the hiking community. It lets people:

- **Discover** trails by text, area, category, rating or proximity to the device.
- **Create** a trail by drawing the start, end and intermediate waypoints on a map, or by
  **recording a live GPS track** while walking. Distance is computed from the waypoints.
- **Join** a trail and see who else is going.
- **Talk** in a per-trail group whose creator sets the permission level (`open`, `friends`,
  `broadcast`).
- **Publish** photos, stories and notes about a walk, choosing whether a moment is public,
  visible to followers or visible only to the trail group.
- **Rate** a trail with 0–5 stars, a review and an “o que podia melhorar” suggestion, and
  comment/like/share moments.
- **Keep** favourite lists (for example “Para fazer” or “Fim de semana”) and follow other hikers.
- **Review progress** in a personal dashboard with published content, views, likes, average rating,
  rating histogram and monthly activity.

The Android client is written in **Kotlin + Jetpack Compose**. It is backed by seven independent
**TypeScript/Express REST services**, each in its own Docker container, behind an API gateway.
The app is entirely in Portuguese, matching its target audience.

### 1.2 Content type and target audience

- **Content type:** *trails* (georeferenced routes with category, difficulty, waypoints, distance,
  elevation and statistics) plus *moments* (photo / story / note posts attached to a trail).
- **Target audience:** recreational hikers, hiking clubs and outdoor tourism operators.
  Personas:
  - **Casual hiker** — browses as a visitor, then registers to join and publish.
  - **Trail leader** — creates routes, manages the group and posts group-only notes.
  - **Club/organisation** — broadcasts announcements; followers receive the content.
- **Why mobile-first:** trails are used outdoors. The design is built around **ubiquity** (the phone
  is with the hiker on the trail), **touch** (bottom navigation, large cards, map gestures) and
  **sensors** (GPS for proximity/recording, camera for moments).

### 1.3 What changed from the original prototype

The original TrailLink prototype was a React/TypeScript PWA with an Express backend. For this
assignment the **client was ported to Kotlin/Java (primarily Kotlin)**:

| Original | Ported implementation |
|----------|-----------------------|
| React components and hooks | Jetpack Compose screens and Kotlin ViewModels |
| `localStorage` / service worker | Room JSON cache + DataStore preferences + bundled seed data |
| Leaflet map | OSMDroid map with polyline, markers and tap-to-add waypoints |
| Browser geolocation | Android `LocationManager` (one-shot location and live tracking) |
| `<input type="file" capture>` | Camera intent + FileProvider, gallery picker, Coil rendering |
| PWA push/refresh | WorkManager polling + local Android notifications |
| React Router | Navigation Compose with a persistent bottom bar |

The **web services were intentionally preserved and extended**. The assignment requires
“serviços web independentes” backed by REST and deployed as independent Docker containers. Those
services already encapsulate the domain and have no UI concern, so rewriting them in Java/Kotlin
would not make the mobile app more native; it would only duplicate proven business logic. Keeping
them gives the Kotlin client a realistic distributed backend and keeps each bounded context
independently deployable. The client is 100% Kotlin/Compose; the only Java/Kotlin decision left in
the backend is the HTTP boundary, which is language-neutral.

---

## 2. Requirements mapping

### 2.1 Functional requirements

| # | Assignment requirement | TrailLink implementation | Module(s) |
|---|------------------------|--------------------------|-----------|
| 1 | Usable by registered and unregistered users | Visitors browse public trails, search, view public moments, read profiles and open lists; login is required for writes, joining, chatting and following. A visitor gate explains the limitation. | app shell, users, gateway |
| 2 | All users can view and search contents | **Explorar** search by trail name/area; category chips; GPS “perto de mim”; **Momentos** search/filter by type. | trails, posts |
| 3 | All users can view and search registered users | **Explorar → Pessoas**: search by username, tag or description; open a person profile. | users |
| 4 | Each registered user has a profile | `/perfil/:id` with avatar initials, username, tag, description, interests, follower/following counts. | users |
| 5 | Profile shows username, description and published contents | Profile header plus tabs **Trilhos** and **Momentos**; favourite lists are visible to the owner. | users, trails, posts |
| 6 | Contents categorised by content type | Five trail categories: Caminhada, Trail running, Ciclismo, Montanhismo, Família. Posts have type story/photo/note. | trails, posts |
| 7 | Contents ordered by rating/views/interactions for visitors | Sort control: **Recentes**, **Melhor avaliados**, **Mais vistos**, **Mais gostados**. | trails |
| 8 | Contents organised by content type | Category filter chips on Explorar; type filter on Momentos. | trails, posts |
| 9 | Personalised contents for registered users | **Para ti** on Explorar ranks by interests, followed creators and rating; **Momentos → Para ti** scores followed authors, joined trails, interest categories and likes. | users, trails, posts |
| 10 | Registered users can publish new contents | Create trail (map/GPS, metadata, cover) and create moment (photo/note, visibility, linked trail). | trails, posts |
| 11 | Registered users can comment | Comment thread on posts; trail reviews also include a written review and an improvement suggestion. | posts |
| 12 | Registered users can rate (0–5 stars, likes) | Star rating 0–5 + like on trails; like on moments. A review and an improvement field are stored with the rating. | posts |
| 13 | Registered users can create favourite/interest lists | Named lists (“Para fazer”, “Fim de semana”), add a trail from its detail screen; profile lists tab. | posts |
| 14 | Registered users can share with other users | In-app share of a trail or moment to a chosen user; the notifications service delivers it. | posts, notifications |
| 15 | Publishing from local or live data | Waypoints can be tapped on the local map or captured live from GPS. | trails, app hardware |
| 16 | Contents characterised by type and metrics | Category, difficulty, distance, elevation, views, likes, average rating and rating count. | trails |
| 17 | Sortable by date, rating and interactions | Same sort options as #7, plus Recentes/Seguindo/Para ti on the social feed. | trails, posts |
| 18 | Records/live content use device hardware | GPS (current location, near-me, live recording) and camera/gallery (moment image, trail cover). | app hardware |
| 19 | History of published content and statistics dashboard | Profile tabs list published trails/moments; dashboard shows published count, views, likes, average rating, rating histogram and monthly activity. | stats, trails, posts |
| 20 | Social tools: following, likes/rating, messaging | Follow/unfollow, like, comment, rate, per-trail group chat with permission rules. | users, posts, chat |
| 21 | Notifications | Notification feed with unread badge, mark-as-read, mark-all; optional local notifications via WorkManager. | notifications, app |
| 22 | Offline availability (optional) | Typed Room tables as local source of truth, bundled `seed.json`, instant local launch, offline banner, stored stats and chats. | app |
| 23 | Adapt to connectivity (optional) | Online/offline notice; reads fall back to Room; common writes are queued in an outbox and replayed by WorkManager on reconnect; the rest fail with clear messages instead of silently hanging. | app, repository |
| 24 | Fidelity adapts to device (optional) | Compose layouts use adaptive width/wrap-content; map tiles scale to DPI; image decoding is bounded. No separate tablet layout. | app |
| 25 | Graceful degradation (optional) | Every service failure is isolated: the gateway returns 503 for that service, the repository falls back to its cache and the screen keeps rendering the rest. | gateway, app |

### 2.2 Infrastructure requirements

| # | Requirement | Implementation |
|---|-------------|----------------|
| 26 | Each service has its own design, data model and interface | Seven services: gateway, users, trails, posts, chat, notifications, stats. Each owns a separate JSON store and REST module. |
| 27 | Supported by independent web services | Every service is a standalone Express/TypeScript process listening on its own port (8080–8086). |
| 28 | Data accessible via REST (at least one API per service) | REST contracts in §6; the gateway exposes `/api/<service>`. |
| 29 | Independent Docker containers | One `Dockerfile` per service (`node:20-alpine`). |
| 30 | Docker Compose orchestration | `backend/docker-compose.yml` starts the seven services, exposes ports and mounts one volume per data store. |
| 31 | Graceful degradation at infrastructure level | Gateway proxy `onError` returns a structured 503; Compose restart policy; client cache fallback. |

---

## 3. System architecture

```
                    ┌──────────────────────────────────┐
                    │      Android app (Kotlin)        │
                    │  Compose · MVVM · Repository     │
                    │  Room cache · DataStore · GPS    │
                    │  Camera · WorkManager            │
                    └───────────────┬──────────────────┘
                                    │ HTTP/REST (Retrofit/OkHttp)
                          ┌─────────▼─────────┐
                          │  API Gateway :8080 │
                          │  routing · health  │
                          └─────────┬─────────┘
        ┌──────────┬──────────┬─────┴─────┬──────────┬───────────────┐
        ▼          ▼          ▼           ▼          ▼               ▼
     users      trails      posts        chat    notifications     stats
     :8081      :8082       :8083        :8084       :8085          :8086
  accounts,   routes,     moments,     groups,    feed, marks    dashboard
  profiles,   waypoints,  comments,    members,   read state     aggregates
  follow      joins,      ratings,     messages,
  graph       search      lists,       permissions
                          shares

  Each service owns a JSON-file store. The gateway is the only public
  entry point; one failing service does not stop the others.
```

**Design principles**

- **Bounded contexts** — one service per responsibility; no shared database.
- **Loose coupling** — services talk only over REST; the client talks only to the gateway.
- **Client-side composition** — the app joins users, trails and posts by ID to build screens,
  keeping the services independent.
- **Graceful degradation** — the gateway converts downstream failures into `503`; the client
  serves its Room cache and shows a non-blocking notice.

---

## 4. Android client design

### 4.1 Layers

```
UI (Compose screens)
    ↓ events / state
ViewModel (StateFlow<UiState>)
    ↓ suspend calls
TrailLinkRepository
    ├── Retrofit API (gateway)
    ├── Room / JSON cache
    ├── DataStore preferences (session, API URL, settings)
    ├── LocationTracker (GPS)
    ├── ImageStore (camera/gallery → data URL)
    └── NotificationSyncWorker (WorkManager)
```

- **MVVM** — each screen has a `ViewModel` exposing an immutable `UiState` through `StateFlow`.
  Screens collect with `collectAsStateWithLifecycle`; events call ViewModel methods.
- **Manual DI** — `AppContainer` builds the API client, repository, hardware helpers and
  WorkManager scheduler once in `TrailLinkApplication`.
- **Repository** — the single data boundary. It tries the network, writes successes back to the
  cache, and on failure returns `LoadResult.Error` with cached data when available.
- **Typed errors** — `LoadResult.Success/Error` and `ActionResult.Ok/Error` replace exceptions in
  the UI, so every screen can render “offline”, “permission missing” or “service unavailable”.
- **Session** — the token and user are stored in DataStore. A `Mudar de conta` flow clears the
  session; visitors have `currentUser == null`.

### 4.2 Navigation and screens

A bottom navigation bar with five destinations:

1. **Explorar** — trail search, category chips, sort, GPS near-me, “Para ti”, people tab.
2. **Momentos** — social feed with Para ti / Seguindo / Tudo and type filter.
3. **Criar** — hub with **Novo trilho**, **Novo momento** and recording tips.
4. **Grupos** — conversations for joined trails.
5. **Perfil** — own or public profile, statistics dashboard, lists, settings and notifications.

Secondary routes: trail detail, post detail, person profile, chat, favourites, create trail,
create moment, settings, notifications, login/register.

### 4.3 Offline cache and outbox

Room (`TrailLinkDatabase`, version 2, schema exported to `app/schemas/`) has typed tables for
users, trails, posts, comments, conversations, messages and notifications. Each row keeps indexed
columns (ids, foreign keys, dates, read flag, `pending` flag) and the serialized domain object. A
key/value table keeps review summaries, the user's own rating, favourite lists and stats. Reads
are local-first for a fast launch, then refreshed in the background; a refresh only replaces
synced rows, so rows created offline survive. `seed.json` is bundled in assets and is used to
populate the demo on first run. Clearing the cache is exposed in **Definições** and keeps pending
changes.

Offline-capable writes (create trail, join, create post, comment, message, rate, follow, mark
notification read, create list, add to list) are applied optimistically and stored as
`OutboxOperation`s in `pending_operations`. `OutboxProcessor` replays them in order, stops on
network/5xx/408/429 errors, drops operations the server rejects, and remaps local ids
(`local_trail_…`) to server ids in the stored rows and in later queued operations.
`OutboxSyncWorker` (unique WorkManager work with a network constraint) is enqueued on every queued
write, on `NetworkMonitor.reconnections` and at start-up when the queue is not empty.

### 4.4 Hardware

- **GPS** — `LocationTracker` wraps `LocationManager`.
  - `currentLocation()` uses the best last-known fix, then a single update.
  - `locationUpdates()` records a live track. Only GPS is used while it is enabled; network
    fallback is used only when GPS is off. Fixes with accuracy > 120 m are discarded, and jumps
    greater than 1 km between consecutive fixes are ignored, so a stale network fix cannot create
    a 9,000 km “walk”. These rules live in `domain/RouteFilter`.
  - Live recording runs in `RouteRecordingService`, a foreground service of type `location` with a
    notification and a **Parar** action, so it continues with the screen off. The shared
    `RouteRecorder` state is observed by the trail form.
- **Camera/gallery** — a `TakePicture` activity result writes to a FileProvider URI; the gallery
  uses `PickVisualMedia`. `ImageStore` downscales/encodes the image to a bounded data URL before
  upload.
- **Notifications** — WorkManager periodically fetches the notification feed and posts local
  notifications when enabled; Android 13+ requests `POST_NOTIFICATIONS`.

### 4.5 Privacy

Post visibility is evaluated in the client with the viewer’s social context:

```kotlin
if (viewer == null) return visibility == PUBLIC
if (author == viewer) return true
return when (visibility) {
    PUBLIC -> true
    FOLLOWERS -> author in followedAuthorIds
    GROUP -> trailId in joinedTrailIds
}
```

This client-side rule is necessary because the posts service does not own the follow graph or
chat membership. The posts service protects direct access to non-public content and the chat
service enforces its permissions server-side; the app filter is the feed-level composition.
Visitors therefore never see group-only or follower-only moments in the feed, and a trail that is
not joined does not reveal its group content.

### 4.6 UX decisions

- Portuguese labels and hiking-specific vocabulary.
- Thumb-reachable bottom navigation, large touch targets and cards with cover images.
- Empty states explain the next action (“Ainda não há trilhos aqui”, “Os grupos são para membros”).
- Private actions are explicit: visibility chips and permission hints state who can see or post.
- The API server can be changed at runtime for emulator, LAN device or Docker host.

---

## 5. Service designs

### 5.1 Gateway (`:8080`)

- Single public entry point; proxies `/api/<service>` and strips the prefix.
- Does **not** parse request bodies — parsing would consume the stream before the proxy.
- `onError` returns `503 { error: "service_unavailable", service }`.
- `/health` lists the registered service prefixes.

### 5.2 Users (`:8081`)

- Register, login, list/search users, get/update profile, follow/unfollow, followers/following.
- Stores accounts and the follow graph.
- Demo accounts are seeded on first start.

### 5.3 Trails (`:8082`)

- CRUD trails, waypoints, distance calculation, join, text/area/category/radius search and sort.
- Aggregates statistics updates (`PATCH /:id/stats`) called by posts/stats services.
- Notifies the notifications service when a trail is published or joined.

### 5.4 Posts (`:8083`)

- Moments (photo/story/note), comments, likes, star ratings with review/improvement, named
  favourite lists and in-app shares.
- `GET /reviews` returns reviews for a target; `GET /rate/me` returns the viewer’s rating.
- Sends notification events for comments, shares and ratings.

### 5.5 Chat (`:8084`)

- One conversation per trail; created on demand.
- Permission modes:
  - `open` — any member may post;
  - `friends` — intended for a friends circle;
  - `broadcast` — only the creator may post.
- Join by `@tag`, add/remove members by creator, change permission.
- Checks permission on every message write and sends a notification to members.

### 5.6 Notifications (`:8085`)

- Stores a per-user feed: new content, joins, messages, shares and ratings.
- List for the current user, mark one read, mark all read.

### 5.7 Stats (`:8086`)

- Aggregates published content for a user: published count, total views/comments/likes, average
  rating, rating histogram and activity by month.
- Accepts internal events (`POST /events`) from the other services.

---

## 6. Data models

### 6.1 User

```jsonc
{
  "id": "u_ana",
  "username": "ana_trails",
  "tag": "@ana_trails",
  "email": "ana@example.com",       // not exposed to other users
  "description": "Caminhante de fim de semana.",
  "avatarUrl": null,
  "interests": ["Caminhada", "Fotografia", "Natureza"],
  "followers": ["u_joao"],
  "following": ["u_joao"],
  "createdAt": "2026-10-01T00:00:00Z"
}
```

### 6.2 Trail

```jsonc
{
  "id": "t_geres",
  "creatorId": "u_ana",
  "name": "Gerês — Cascata do Arado",
  "area": "Gerês",
  "category": "hiking",              // hiking | trail-running | cycling | mountaineering | family
  "difficulty": "moderate",          // easy | moderate | hard
  "description": "Trilho junto à água.",
  "waypoints": [
    { "index": 0, "lat": 41.7312, "lng": -8.1530, "label": "Início" },
    { "index": 1, "lat": 41.7340, "lng": -8.1480, "label": "Cascata" },
    { "index": 2, "lat": 41.7312, "lng": -8.1530, "label": "Fim" }
  ],
  "distanceKm": 6.4,
  "elevationGainM": 250,
  "permission": "open",              // open | friends | broadcast
  "coverUrl": "data:image/jpeg;base64,...",
  "createdAt": "2026-10-12T10:00:00Z",
  "stats": { "views": 412, "likes": 38, "avgRating": 4.6, "ratingCount": 90 },
  "joiners": ["u_ana", "u_joao"]
}
```

### 6.3 Post, Comment, Rating, FavouriteList

```jsonc
// Moment
{ "id": "p_1", "trailId": "t_geres", "authorId": "u_ana",
  "type": "photo",                   // story | photo | note
  "imageUrl": "data:image/jpeg;base64,...",
  "caption": "Sunrise no Gerês!",
  "visibility": "public",            // public | followers | group
  "createdAt": "2026-10-13T07:00:00Z",
  "stats": { "views": 90, "likes": 12 } }

// Comment
{ "id": "c_1", "postId": "p_1", "authorId": "u_joao", "body": "Que vista!",
  "createdAt": "2026-10-13T08:00:00Z" }

// Rating (0–5 stars + like + review + improvement)
{ "id": "r_1", "targetType": "trail", "targetId": "t_geres", "userId": "u_joao",
  "stars": 5, "liked": true,
  "review": "Trilho bem marcado.",
  "improvement": "Faltava sombra no último troço." }

// Favourite list
{ "id": "f_1", "ownerId": "u_ana", "name": "Para fazer",
  "trailIds": ["t_geres", "t_sintra"] }
```

### 6.4 Conversation and Message

```jsonc
{ "id": "g_t_geres", "trailId": "t_geres", "creatorId": "u_ana",
  "permission": "open",              // open | friends | broadcast
  "members": [
    { "id": "u_ana", "tag": "@ana_trails", "role": "creator" },
    { "id": "u_joao", "tag": "@joao_outdoor", "role": "member" }
  ],
  "messages": [
    { "id": "m_1", "authorId": "u_ana", "authorTag": "@ana_trails",
      "body": "Encontro sábado às 9h no parque.", "createdAt": "2026-10-13T20:00:00Z" }
  ] }
```

### 6.5 Notification and Statistics

```jsonc
{ "id": "n_1", "userId": "u_joao", "type": "new_trail",
  "title": "Novo trilho", "body": "ana_trails publicou 'Gerês — Cascata do Arado'",
  "read": false, "createdAt": "2026-10-12T10:00:00Z" }

{ "userId": "u_ana", "publishedCount": 5, "totalViews": 1200,
  "totalComments": 34, "totalLikes": 180, "avgRating": 4.6,
  "ratingHistogram": { "1": 0, "2": 1, "3": 3, "4": 6, "5": 20 },
  "activityByMonth": { "2026-09": 2, "2026-10": 3 } }
```

---

## 7. REST API contracts

All calls go through the gateway: `http://<host>:8080/api/<service>/...`.
Authentication uses `Authorization: Bearer <token>`.

### 7.1 Users

| Method | Path | Description |
|--------|------|-------------|
| POST | `/api/users/register` | Create account |
| POST | `/api/users/login` | Authenticate → token + user |
| GET | `/api/users?q=…` | List/search users |
| GET | `/api/users/:id` | Profile |
| PUT | `/api/users/:id` | Update description/interests |
| POST | `/api/users/:id/follow` / `/unfollow` | Follow/unfollow |
| GET | `/api/users/:id/followers` / `/following` | Lists |

### 7.2 Trails

| Method | Path | Description |
|--------|------|-------------|
| GET | `/api/trails` | List/search; `q`, `category`, `area`, `lat`, `lng`, `radius`, `sort` (`date`/`rating`/`views`/`likes`) |
| GET | `/api/trails/:id` | Detail with waypoints, distance and stats |
| POST | `/api/trails` | Create (auth) |
| PUT | `/api/trails/:id` | Update creator’s trail |
| POST | `/api/trails/:id/join` | Join |
| PATCH | `/api/trails/:id/stats` | Internal aggregate update |
| GET | `/api/trails/area/:name` | Trails in an area |
| GET | `/api/trails/lookup/:id` | Minimal trail for other services |

### 7.3 Posts

| Method | Path | Description |
|--------|------|-------------|
| GET | `/api/posts?trailId=…` | List moments |
| POST | `/api/posts` | Publish a moment |
| GET/POST | `/api/posts/:id/comments` | Read/add comments |
| POST | `/api/posts/:id/rate` / `/api/posts/rate` | Rate a post/trail |
| GET | `/api/posts/reviews` | Reviews for a target |
| GET | `/api/posts/rate/me` | Current user’s rating |
| POST | `/api/posts/share` or `/:id/share` | Share in-app |
| GET/POST | `/api/posts/lists` | Favourite lists |
| POST | `/api/posts/lists/:id/add` | Add trail to a list |

### 7.4 Chat

| Method | Path | Description |
|--------|------|-------------|
| GET | `/api/chat/trail/:trailId` | Get/create the trail conversation |
| POST | `/api/chat/:id/join` | Join by `@tag` |
| GET/POST | `/api/chat/:id/messages` | Read/post messages (permission-checked) |
| POST | `/api/chat/:id/members` | Add member (creator) |
| DELETE | `/api/chat/:id/members/:memberId` | Remove member (creator) |
| PUT | `/api/chat/:id/permission` | Change permission (creator) |

### 7.5 Notifications and stats

| Method | Path | Description |
|--------|------|-------------|
| GET | `/api/notifications` | Current user’s feed |
| POST | `/api/notifications/:id/read` | Mark one read |
| POST | `/api/notifications` | Internal create event |
| GET | `/api/stats/users/:id` | Dashboard aggregates |
| POST | `/api/stats/events` | Internal content event |

The gateway exposes `GET /health` with the route list. Downstream failures are reported as
`503 { "error": "service_unavailable", "service": "<name>" }`.

---

## 8. Key flows

### 8.1 Creating and recording a trail

1. **Criar → Novo trilho** opens the map centred on the device or a default region.
2. The user taps **Início**, intermediate points and **Fim**, or presses **Gravar** to collect GPS
   fixes. Points closer than 12 m are discarded; implausible jumps are ignored.
3. The screen computes distance with `GeoUtils.pathDistanceKm` and shows a live preview.
4. On submit, the repository POSTs the trail; the trail service stores it, computes distance and
   notifies followers. The detail screen can open the group, and the chat service creates the
   conversation on demand for members of that trail.

### 8.2 Group chat and permissions

1. Joining a trail adds the user to `joiners`. Opening that trail’s group asks the chat service
   for the conversation; it is created on demand and the signed-in trail member is added.
2. The creator opens **Grupos**, chooses a conversation, opens the members sheet and:
   - adds a member by `@tag`;
   - changes the permission to `open`, `friends` or `broadcast`;
   - removes a member.
3. The chat service validates the creator on these mutations and validates every message against
   the permission. The client mirrors the permission in disabled inputs and explanatory text.

### 8.3 Social moment and visibility

1. **Criar → Novo momento** picks a trail, type, image (camera/gallery) and caption.
2. The user chooses public, followers or group visibility.
3. The posts service stores the moment; the feed composes it with the follow graph and joined
   trails. Visitors see only `public`; followers see `followers` from followed authors; group
   members see `group` moments for trails they joined.

### 8.4 Rating and improvement

1. On trail detail the user selects 0–5 stars, a like and optionally writes a review and an
   improvement suggestion.
2. The posts service upserts the rating, recalculates the aggregate (average, count, likes) and
   notifies the trail creator.
3. The detail screen refreshes the aggregate and review list; the stats dashboard includes the
   new rating in its histogram.

### 8.5 Offline and failure

1. On launch the repository reads cached users/trails/posts and renders immediately.
2. It requests fresh data through the gateway. If a service is down, `503` is converted to a
   user-facing “Modo offline” notice; cached data stays visible.
3. Offline-capable writes are queued in the outbox and sent automatically when connectivity
   returns; other write actions return a typed error (`Sem ligação ao servidor…`) instead of
   hanging.
4. The gateway isolates failures, so a broken chat service does not prevent trail browsing.

---

## 9. Testing and validation

### 9.1 Unit tests

`app/src/test/java/pt/traillink/app` contains 28 local JVM tests:

- **GeoUtilsTest (6)** — known Lisbon–Porto distance, zero-distance edge case, multi-segment
  rounding, fewer-than-two waypoints, distance to start and null for empty routes.
- **VisibilityTest (5)** — visitor/public, author access, follower-only, group-only and public
  access for signed-in users.
- **TrailQueryEngineTest (6)** — text search across name/area/description, combined category and
  area filters, radius filtering (including routes without waypoints), all four sort orders and
  the empty-query case.
- **ExploreUiStateTest (4)** — visitor guard, hidden while searching/filtering, interest/follow/
  rating ranking and five-item cap.
- **ProfileUiStateTest (4)** — dashboard fallback calculations, aggregate preference, empty state
  and self/following flags.
- **ApiResponseTest (3)** — boolean follow acknowledgement, share acknowledgement with extra
  fields and the gateway health service list. These guard the Retrofit contract against a response
  shape that once crashed follow/unfollow with a serialization error.

Run with:

```bash
./gradlew :app:testDebugUnitTest
```

### 9.2 Manual validation on the emulator

The following flows were exercised on an Android emulator:

- visitor browsing, logout/login, session persistence;
- trail creation with map points, GPS point and live recording (verified 5 points / 0.1 km after
  filtering the emulator’s stale network fix);
- trail detail map rendering with the route fitted to the screen;
- follow/unfollow from the people search, with the backend graph verified;
- likes, comments, star rating + review + improvement, in-app sharing;
- moment creation from camera and visibility filtering for visitors;
- adding a trail to a favourite list, notification read state and the settings screen;
- group conversation creation, add member by `@tag`, message sending and changing the publishing
  permission to Anúncios and back to Aberto;
- offline mode: cached feed remains, refresh shows the offline notice, network return refreshes.

---

## 10. Build, orchestration and demonstration

### 10.1 Backend

```bash
cd backend
docker compose up --build
```

or, without Docker:

```bash
cd backend
for service in users trails posts chat notifications stats gateway; do
  (cd "services/$service" && npm install)
done
for service in users trails posts chat notifications stats gateway; do
  (cd "services/$service" && npm start) &
done
```

Gateway: <http://localhost:8080> · health: `/health`.

The Compose file was validated with `docker compose config`. The development machine did not have
the Docker daemon running during the final validation, so the runtime walkthrough used the
equivalent local Node.js processes; both paths start the same seven services and port mappings.

### 10.2 Android

```bash
export JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home"
./gradlew :app:assembleDebug
./gradlew :app:installDebug
adb shell am start -n pt.traillink.app.debug/pt.traillink.app.MainActivity
```

The debug build uses `http://10.0.2.2:8080/` (host as seen from the emulator). On a physical
device, set the computer’s LAN address in **Perfil → Definições → Servidor**. The app allows
cleartext HTTP for the assignment demo.

Build outputs go to a local cache outside the iCloud-synced project folder because iCloud’s
conflict copies (`file 2.ext`) corrupt generated resources/dex during a build. The location can be
overridden with `-Ptraillink.buildDir=...`.

### 10.3 Demo accounts

| User | Password |
|------|----------|
| `ana_trails` | `ana123` |
| `joao_outdoor` | `joao123` |

The seed includes six trails and five moments around Sintra, Gerês, Madeira and Serra da Estrela,
plus conversations, reviews, lists and notifications.

---

## 11. Limitations and future work

1. **Authentication** — tokens are base64url JSON payloads, not cryptographically signed JWTs.
   A production version should issue signed JWTs, verify signatures in every service and hash
   passwords (bcrypt/argon2).
2. **Persistence** — JSON files per service are easy to run and demonstrate, but not
   transactional. The REST layer is storage-agnostic; replacing the store with PostgreSQL/MongoDB
   is the next step.
3. **Images** — data URLs inside JSON are convenient for offline/demo use but large. Object
   storage + URLs would be more appropriate at scale.
4. **Notifications** — WorkManager polling is not push. FCM would deliver real-time events and
   remove the polling delay/battery cost.
5. **Maps** — OSMDroid uses online OSM tiles. Offline tile packs and a proper attribution/usage
   policy would be needed for field use without connectivity.
6. **Social graph** — feed visibility is composed client-side because services are independent.
   A dedicated social-graph service or server-side viewer context would move the rule to the
   backend while preserving bounded contexts.
7. **Testing** — local JVM tests cover domain rules, but there are no instrumentation tests for
   Compose screens and no automated contract tests for the seven services.
8. **Dislikes** — ratings expose 0–5 stars plus a positive like; an explicit dislike counter is
   not implemented (it can be added to the existing rating record without a schema redesign).

---

## 12. Conclusion

TrailLink delivers the four areas requested for a social hiking app — accounts, trail creation
with map/GPS, nearby discovery and joining, private/public trail groups, and a social moments
feed with group-level rating and improvement feedback — on a native Kotlin/Compose client. The
independent REST services satisfy the distributed-infrastructure requirements and allow each
domain to evolve separately. Offline caching, typed failure states and client-side visibility
composition make the app usable on a real trail, where connectivity is not guaranteed. The next
iterations should harden authentication, move from JSON files to a transactional store and add
instrumentation/contract tests.
