# TrailLink — Written Report

**Course:** Mobile Application Design & Development (PDM) — Practical Assignment V1.0
**Submission date:** 15 December 2026
**Author:** (student name)

---

## 1. Introduction

### 1.1 The application

**TrailLink** is a mobile application for **browsing, publishing and sharing hiking trails**.
It lets a community of hikers, outdoor organisations and casual walkers:

- **Discover** trails by searching an area (e.g. "Sintra", "Gerês", "Peneda") or by using the
  device's GPS to find trails nearby.
- **Create** a trail by placing start, end and intermediate waypoints on a map, or by selecting
  from already-available routes. The system computes the mileage and draws the itinerary.
- **Join** a trail and see who else is going.
- **Publish stories/photos** about a trail (a photo "diary" of the hike).
- **Chat** in a per-trail group conversation whose permissions are set by the creator (an
  organisation may be broadcast-only; a friends group may allow everyone to speak).

The same codebase runs in a **web browser** and as an installable **PWA on Android**, and is
backed by a **distributed microservices infrastructure**.

### 1.2 Content type & target audience

- **Content type:** *Trails* (a georeferenced route: name, area, category, difficulty, waypoints,
  mileage, elevation, photos) plus *posts/stories* attached to trails.
- **Target audience:** recreational hikers, hiking clubs/organisations, and outdoor tourism
  operators. Primary personas: the casual hiker (visitor browsing → registered member), the trail
  leader (publishes routes, manages a group), and the organisation (broadcasts events).

### 1.3 Why a mobile-first design

The assignment stresses designing for mobile specificities: **ubiquity, touch, sensors**. TrailLink
is designed around them:

- **Ubiquity** — you discover a trail while outdoors, on a phone.
- **Touch** — large touch targets, a thumb-reachable bottom navigation bar, map gestures.
- **Sensors** — **GPS** (current location, "near me", recording waypoints) and **camera** (posting
  photos/stories on the trail).

---

## 2. Requirements mapping

Every mandatory assignment requirement (R) is mapped to a TrailLink feature (F) and the service
that implements it.

| # | Assignment requirement | TrailLink feature | Service(s) |
|---|------------------------|-------------------|------------|
| 1 | Usable by registered + unregistered users | Visitors browse/search anonymously; full features after login | users, gateway |
| 2 | All users can view & search contents | Home search by area/category; free-text search | trails, search (via trails) |
| 3 | All users can view & search registered users | User directory search, follow | users |
| 4 | Each registered user has a profile | `/profile/:username` | users |
| 5 | Profile: username, description, published contents | Profile card + "Trails" tab | users, trails, posts |
| 6 | Contents categorised (content type) | Trail categories: Hiking, Trail running, Cycling, Mountaineering, Family walk | trails |
| 7 | Contents ordered by rating/views/interactions (visitors) | Sort: top rated, most viewed, most liked | trails, posts |
| 8 | Contents organised by content type | Category filter chips | trails |
| 9 | For registered users, contents by interests/categories/ratings | Personalised feed from followed users + favourite categories | trails, users |
| 10 | Registered users can publish new contents | Create-trail flow with map waypoints | trails |
| 11 | Registered users can comment | Comment thread on trail + post | posts |
| 12 | Registered users can rate (0–5★, likes/dislikes) | Star rating + like on trails/posts | posts |
| 13 | Registered users can create favourite/interest lists | Named favourite lists ("Summer hikes", "Wishlist") | posts |
| 14 | Registered users can share with other users | Share trail/post to a user (in-app) | posts, notifications |
| 15 | Publishing from local or live data | Waypoints from local map picks, or live GPS recording | trails |
| 16 | Contents characterised by type/metrics | Type, difficulty, distance, elevation, rating | trails |
| 17 | Sortable by date, rating, interactions | Sort controls on list views | trails, posts |
| 18 | Records/live content use device hardware | GPS (location, recording), camera (photos) | trails, posts |
| 19 | History of published content + statistics dashboard | Profile "Stats" dashboard: views, comments, rating histogram | stats |
| 20 | Social tools: following, likes/rating, messaging | Follow, like, group chat | users, posts, chat |
| 21 | Notifications | Notification feed for new content / joins / messages | notifications |
| 22 | Offline availability (optional) | PWA service worker + cached content | app (PWA) |
| 23 | Adapt based on connectivity (optional) | Online/offline banner, queue writes | app |
| 24 | Fidelity adapts to device (optional) | Responsive layout, map tiles degrade | app |
| 25 | Graceful degradation (optional) | Each service + UI degrade independently | all services |

### Infrastructure requirements mapping

| # | Requirement | Implementation |
|---|-------------|----------------|
| 26 | Each service: own design, data model, interface | 7 independent services, each with its own schema & REST API |
| 27 | Supported by independent web services | One Express/TypeScript container per service |
| 28 | Data accessible via REST (≥1 API per service) | RESTful `/api/<service>/...` endpoints |
| 29 | Independent Docker containers | One `Dockerfile` per service |
| 30 | Docker-Compose orchestration | `backend/docker-compose.yml` |
| 31 | Graceful degradation | Circuit-breaker style fallbacks, gateway health checks |

---

## 3. System architecture

```
                     ┌──────────────────────────────┐
                     │   Mobile / Web client (PWA)   │
                     │   React + TypeScript (MVVM)   │
                     └──────────────┬───────────────┘
                                    │ HTTPS / REST
                          ┌─────────▼─────────┐
                          │  API Gateway :8080 │   routing, auth, health, rate-limit
                          └─────────┬─────────┘
        ┌──────────┬──────────┬─────┴─────┬──────────┬───────────────┐
        ▼          ▼          ▼           ▼          ▼               ▼
    users      trails      posts        chat    notifications      stats
    :8081      :8082       :8083        :8084       :8085           :8086
  (profile,  (trail CRUD, (posts,     (groups,   (notification    (history &
   follow)    search,      comments,   members,    feed)            dashboard)
              waypoints)   ratings,    messages)
                           favourites)

   Each service owns its data store (independent data model).
   The gateway is the single public entry point; a service can fail
   without taking down the others (graceful degradation).
```

**Design principles**

- **Loose coupling** — services communicate only over REST; no shared database.
- **Single responsibility** — one bounded context per service.
- **Stateless services** — horizontal scaling; auth via a signed token passed in `Authorization`.
- **Graceful degradation** — the client renders what it can when a service is down (e.g. chat
  unavailable → trail page still shows).

---

## 4. Module designs

Each module follows **MVVM** on the client (View = React component, ViewModel = hook/store that
talks to the API, Model = typed DTOs) and a layered service on the server (route → controller →
repository → store).

### 4.1 Users service (`:8081`)

- Register, login (JWT), get/update profile, search users, follow/unfollow, list followers/following.
- **Data model** — see §5.1.

### 4.2 Trails service (`:8082`)

- CRUD trails, attach waypoints, search by area (bounding-box / radius) or text/category, compute
  distance & elevation from waypoints, "near me" query from client-provided coordinates.
- **Data model** — see §5.2.

### 4.3 Posts service (`:8083`)

- CRUD posts/stories (image + caption attached to a trail), comments, star ratings (0–5) and likes,
  favourite lists (named), share-to-user.
- **Data model** — see §5.3.

### 4.4 Chat service (`:8084`)

- One conversation per trail; creator-defined permission level (`open`, `friends`, `broadcast`);
  join/leave, add/remove member by `@tag`, list & post messages.
- **Data model** — see §5.4.

### 4.5 Notifications service (`:8085`)

- Store + list notifications per user (new trail by a followed user, join request, new message,
  content shared with me).

### 4.6 Stats service (`:8086`)

- Aggregate a user's published content into a dashboard: total views, total comments, average
  rating, rating histogram, monthly publishing activity.

### 4.7 API Gateway (`:8080`)

- Reverse-proxies `/api/<service>` to the right container, attaches auth context, returns
  health/status, and degrades gracefully (returns a structured error when a service is down).

---

## 5. Data models

### 5.1 users — `User`

```jsonc
{
  "id": "u_1",
  "username": "ana_trails",
  "tag": "@ana_trails",
  "description": "Weekend hiker. Sintra & Gerês.",
  "email": "ana@example.com",       // not exposed to other users
  "avatarUrl": "https://…",
  "interests": ["hiking", "trail-running"],
  "followers": ["u_2"],
  "following": ["u_3"],
  "createdAt": "2026-10-01T00:00:00Z"
}
```

### 5.2 trails — `Trail`

```jsonc
{
  "id": "t_1",
  "creatorId": "u_1",
  "name": "Sintra — Pena Loop",
  "area": "Sintra",
  "category": "hiking",              // hiking | trail-running | cycling | mountaineering | family
  "difficulty": "moderate",
  "description": "Forest loop to Pena Palace.",
  "waypoints": [
    { "index": 0, "lat": 38.7875, "lng": -9.3905, "label": "Start" },
    { "index": 1, "lat": 38.7975, "lng": -9.3980, "label": "Pena Palace" },
    { "index": 2, "lat": 38.7875, "lng": -9.3905, "label": "End" }
  ],
  "distanceKm": 8.4,                 // computed from waypoints
  "elevationGainM": 360,
  "permission": "open",              // open | friends | broadcast (chat visibility)
  "createdAt": "2026-10-12T10:00:00Z",
  "stats": { "views": 412, "likes": 38, "avgRating": 4.6, "ratingCount": 90 }
}
```

### 5.3 posts — `Post`, `Comment`, `Rating`, `FavouriteList`

```jsonc
// Post
{ "id": "p_1", "trailId": "t_1", "authorId": "u_1",
  "type": "story",                   // story | photo | note
  "imageUrl": "https://…", "caption": "Sunrise at the palace!",
  "createdAt": "2026-10-13T07:00:00Z",
  "stats": { "views": 90, "likes": 12 } }

// Comment
{ "id": "c_1", "postId": "p_1", "authorId": "u_2", "body": "Wow!",
  "createdAt": "2026-10-13T08:00:00Z" }

// Rating (0–5 stars + optional like)
{ "id": "r_1", "targetType": "trail", "targetId": "t_1", "userId": "u_2",
  "stars": 5, "liked": true }

// FavouriteList
{ "id": "f_1", "ownerId": "u_1", "name": "Summer hikes", "trailIds": ["t_1", "t_3"] }
```

### 5.4 chat — `Conversation`, `Message`

```jsonc
// Conversation (one per trail)
{ "id": "g_t1", "trailId": "t_1", "creatorId": "u_1",
  "permission": "broadcast",         // open | friends | broadcast
  "members": ["u_1","u_2"], "bannedTags": [] }

// Message
{ "id": "m_1", "conversationId": "g_t1", "authorId": "u_1",
  "body": "Meet at 8am at the start.", "createdAt": "2026-10-13T20:00:00Z" }
```

### 5.5 notifications — `Notification`

```jsonc
{ "id": "n_1", "userId": "u_2", "type": "new_trail",
  "title": "New trail near you", "body": "ana_trails published 'Sintra — Pena Loop'",
  "read": false, "createdAt": "2026-10-12T10:00:00Z" }
```

---

## 6. REST API contracts

All endpoints are prefixed by the gateway: `http://<host>:8080/api/<service>/...`. Auth uses
`Authorization: Bearer <jwt>`.

### 6.1 Users

| Method | Path | Description |
|--------|------|-------------|
| POST   | `/api/users/register` | Create account |
| POST   | `/api/users/login`    | Authenticate → JWT |
| GET    | `/api/users/:id`      | Profile (username, description, published content refs) |
| PUT    | `/api/users/:id`      | Update profile |
| GET    | `/api/users?q=…`      | Search users by name/tag |
| POST   | `/api/users/:id/follow` / `/unfollow` | Follow/unfollow |
| GET    | `/api/users/:id/followers` / `/following` | Lists |

### 6.2 Trails

| Method | Path | Description |
|--------|------|-------------|
| GET    | `/api/trails`            | List/search. Query: `q`, `category`, `area`, `lat,lng,radius`, `sort` (`date|rating|views|likes`) |
| GET    | `/api/trails/:id`        | Detail incl. waypoints, distance, stats |
| POST   | `/api/trails`            | Create (auth) |
| PUT    | `/api/trails/:id`        | Update (creator only) |
| POST   | `/api/trails/:id/join`   | Join a trail |
| GET    | `/api/trails/area/:name` | Trails in a named area |

### 6.3 Posts

| Method | Path | Description |
|--------|------|-------------|
| GET    | `/api/posts?trailId=…&type=…` | List posts/stories |
| POST   | `/api/posts`              | Publish post/story (auth, multipart image) |
| POST   | `/api/posts/:id/comments` | Comment |
| POST   | `/api/posts/:id/rate`     | Rate (stars 0–5) / like |
| POST   | `/api/posts/:id/share`    | Share to a user |
| GET/POST| `/api/posts/lists`       | Favourite lists (named) |

### 6.4 Chat

| Method | Path | Description |
|--------|------|-------------|
| GET    | `/api/chat/trail/:trailId` | Get/create conversation |
| POST   | `/api/chat/:id/join`       | Join |
| POST   | `/api/chat/:id/messages`   | Post message (permission-checked) |
| GET    | `/api/chat/:id/messages`   | List messages |
| POST   | `/api/chat/:id/members`    | Add member by `@tag` (creator only) |
| DELETE | `/api/chat/:id/members/:uid` | Remove member (creator only) |

### 6.5 Notifications

| Method | Path | Description |
|--------|------|-------------|
| GET    | `/api/notifications`        | Feed for current user |
| POST   | `/api/notifications/:id/read` | Mark read |

### 6.6 Stats

| Method | Path | Description |
|--------|------|-------------|
| GET    | `/api/stats/users/:id` | Dashboard: views, comments, avg rating, rating histogram, activity |

---

## 7. Client design (MVVM)

- **Model** — typed DTOs in `app/src/models.ts` mirroring §5.
- **ViewModel** — hooks in `app/src/services/` (`useTrails`, `useAuth`, …) that call the API layer
  and expose loading/error/data state.
- **View** — React components, one per screen, reachable from a persistent **bottom navigation bar**.

### Screens

1. **Home** — search bar (area/free-text), category filter chips, sort control, "Near me" (GPS),
   trail cards showing rating/views/likes, and a personalised feed when logged in.
2. **Trail detail** — interactive map (Leaflet/OSM) with the route polyline + waypoint markers,
   computed mileage & elevation, description, rating, **Join**, comment thread, and photos/stories.
3. **Create trail** — name, area, category, difficulty, then place Start/End/Middle waypoints on the
   map (tap-to-add), or pick an available route; live mileage preview.
4. **Profile** — username, description, published trails & posts, named favourite lists, and the
   **Stats dashboard** (views, comments, rating histogram, activity).
5. **Chat** — list of my trail conversations; open a conversation to read/post, see members, and (if
   creator) set permission (`open` / `friends` / `broadcast`) and add/remove members by `@tag`.
6. **Notifications** — feed of new-content / join / message events.

### Hardware usage

- **GPS** — `navigator.geolocation` for "Near me" and for live waypoint recording.
- **Camera** — `<input type="file" accept="image/*" capture="environment">` for posting trail photos.

---

## 8. Graceful degradation & offline (optional, designed-in)

- **Per-service failure** — the client wraps every API call; if a service is down it shows a
  non-blocking notice and renders the rest of the screen (e.g. trail page works without chat).
- **Connectivity adaptation** — an online/offline banner; writes while offline are queued in
  `localStorage` and replayed when back online.
- **Fidelity adaptation** — responsive layout; map tiles are progressive; images lazy-load.
- **Offline availability** — PWA service worker caches the app shell and previously-viewed trails.

---

## 9. Infrastructure & orchestration

Each service has its own `Dockerfile` (Node 20 + Express + TypeScript), an independent data store
(JSON-file store mounted as a Docker volume; swappable for MongoDB/Postgres without API changes),
and is wired together in `backend/docker-compose.yml`. The gateway exposes the single entry point
(`:8080`) and reverse-proxies to the others. Health checks and restart policies provide graceful
degradation at the infrastructure level.

---

## 10. Timeline

| Phase | Deliverable | Duration |
|-------|-------------|----------|
| 1 | Specify concept, content type, audience | 1 week |
| 2 | Design each service (data model, REST API, logic) | 2 weeks |
| 3 | Build each module (MVVM) with degradation | 3–4 weeks |
| 4 | Integrate modules into one app | 1–2 weeks |
| 5 | Report, video, repository | final week |

**Milestones:** architecture + data models → microservices skeleton → mobile app modules → integration
→ report & demo video.
