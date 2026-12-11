# Relatório do Trabalho Prático — TrailLink

**Unidade curricular:** Programação de Dispositivos Móveis (PDM) — FCUP, 2026/2027
**Autor:** Gonçalo Mota
**Repositório:** <https://github.com/moya2424/pdm>
**Data:** dezembro de 2026

Este relatório descreve a aplicação TrailLink e, como pede o enunciado, o **desenho de cada
módulo, o modelo de dados, as APIs e a interface**. Tudo o que aqui se descreve corresponde ao
código do repositório: a aplicação Android em `app/` e os serviços em `backend/`.

---

## 1. Introdução e descrição da aplicação

### 1.1 Conceito

O TrailLink é uma rede social de caminhadas para Android. O conteúdo principal são **trilhos**
(percursos georreferenciados com início, fim e pontos intermédios) e **momentos** (fotos, stories
e notas publicados num trilho). Cada trilho tem um **grupo de conversa** próprio, onde quem se
junta ao trilho pode combinar a caminhada.

**Público-alvo:** caminhantes, praticantes de trail running, ciclistas, montanhistas e famílias
que querem descobrir percursos perto de si, registar os seus e partilhá-los com amigos ou com a
comunidade.

### 1.2 Funcionalidades principais

- **Explorar:** pesquisa de trilhos por texto, categoria e zona; ordenação por data, avaliação,
  visualizações e gostos; “Perto de mim” por GPS com raio; secção “Para ti”; separador
  **Pessoas** para pesquisar e seguir utilizadores.
- **Criar trilho:** desenho do percurso no mapa (OpenStreetMap) ou **gravação em direto por GPS**
  num serviço em primeiro plano; capa por câmara ou galeria; distância calculada a partir dos
  pontos.
- **Momentos:** publicação de foto, story ou nota associada a um trilho, com visibilidade
  pública, só para seguidores ou só para o grupo do trilho; feed “Para ti”, “Seguindo” e
  “Tudo”.
- **Interação:** avaliação de 0 a 5 estrelas, gosto, comentário escrito (review) e campo
  “o que pode melhorar”; comentários nos momentos; partilha de trilhos e momentos com outros
  utilizadores.
- **Grupos:** uma conversa por trilho, com permissões *Aberto*, *Amigos* e *Anúncios* (só o
  criador publica), adição de membros por `@tag` e remoção pelo criador.
- **Perfil e painel:** username, `@tag`, descrição, interesses, seguidores, trilhos e momentos
  publicados, listas de favoritos e painel de estatísticas (publicações, visualizações, gostos,
  comentários, média e histograma de avaliações, atividade mensal).
- **Notificações:** lista na aplicação com lidas/não lidas e notificações Android em segundo
  plano.
- **Funcionamento offline:** base de dados local Room, fila de alterações feitas sem rede e
  envio automático quando a ligação volta.

### 1.3 Cumprimento dos requisitos do enunciado

| Requisito do enunciado | Como é cumprido no TrailLink |
|---|---|
| Utilizadores registados e visitantes | Login/registo (`users`) ou “Continuar como visitante”. O visitante explora e pesquisa; criar, avaliar, comentar, seguir, favoritos e grupos pedem sessão. |
| Ver e pesquisar conteúdos | `GET /api/trails?q=&category=&area=&sort=` e `GET /api/posts`; no modo offline a mesma pesquisa é feita localmente (`TrailQueryEngine`). |
| Ver e pesquisar utilizadores | Separador Pessoas no Explorar (`GET /api/users?q=`) e ecrã de perfil de outra pessoa. |
| Perfil com username, descrição e conteúdos | `ProfileScreen`: username, `@tag`, descrição, interesses, trilhos, momentos e listas. |
| Conteúdos categorizados | Trilhos: 5 categorias (Caminhada, Trail running, Ciclismo, Montanhismo, Família) e 3 dificuldades. Momentos: tipo `story`, `photo` ou `note`. |
| Apresentação por métricas (visitantes) | Ordenação por recentes, melhor avaliados, mais vistos e mais gostados. |
| Organização por tipo de conteúdo | Filtro por categoria no Explorar e por tipo de publicação no feed. |
| Conteúdos por interesses (registados) | “Para ti” no Explorar (interesses, criadores seguidos, avaliação) e no feed (seguidos, trilhos em que participa, interesses, gostos). |
| Publicar conteúdos | Criar trilho e publicar momento. |
| Comentar | Comentários nos momentos (`POST /api/posts/{id}/comments`). |
| Avaliar | Estrelas 0–5, gosto, review e “o que pode melhorar” (`POST /api/posts/rate`, para trilhos e momentos). |
| Listas de favoritos com nome | `POST /api/posts/lists` e `POST /api/posts/lists/{id}/add`; ecrã de favoritos. |
| Partilhar com outros utilizadores | Folha de partilha in-app (`POST /api/posts/share`), que gera uma notificação ao destinatário. |
| Dados locais ou ao vivo | Percurso desenhado no mapa ou gravado ao vivo por GPS; imagem da galeria ou tirada na câmara. |
| Conteúdos caracterizados por tipo/métricas | Categoria, dificuldade, distância, ganho de elevação, visualizações, gostos, média e número de avaliações. |
| Ordenação por data, avaliação, interações | `sort=date|rating|views|likes` nos trilhos e `sort=date|likes|views` nos momentos. |
| Hardware do dispositivo | GPS (`LocationManager`, serviço em primeiro plano) e câmara (`TakePicture`). |
| Histórico e painel de estatísticas | Serviço `stats` e painel no perfil, com histograma de avaliações e atividade por mês. |
| Ferramentas sociais | Seguir/deixar de seguir, gostos, avaliações, chat de grupo, partilha. |
| Notificações | Serviço `notifications`, ecrã de notificações e `NotificationSyncWorker`. |
| *(Opcional)* Conteúdo offline | Room como cópia local; `seed.json` para a primeira execução sem servidor. |
| *(Opcional)* Adaptação à conectividade | `NetworkMonitor`; escritas offline vão para a fila `pending_operations` e são enviadas ao voltar a rede. |
| *(Opcional)* Fidelidade conforme o dispositivo | Parcial: imagens reduzidas a no máximo ~1600 px e JPEG 82 antes do envio; tema claro/escuro conforme o sistema. |
| *(Opcional)* Degradação graciosa | Gateway devolve `503` estruturado; serviços tratam as dependências como opcionais (timeout de 2 s); a app mostra dados locais com aviso. |
| Microserviços independentes | 6 serviços de domínio + gateway, cada um com modelo de dados, ficheiro de dados e API próprios. |
| APIs REST | Pelo menos uma API REST por serviço (secção 3). |
| Contentores Docker e Compose | Um `Dockerfile` por serviço e `backend/docker-compose.yml` com os 7 contentores. |
| MVVM por módulo | 15 ViewModels, um por funcionalidade (secção 4). |

---

## 2. Arquitetura global do sistema

### 2.1 Visão geral

O sistema é cliente–servidor distribuído. A aplicação Android fala apenas com o **gateway**; o
gateway encaminha cada prefixo `/api/<serviço>` para o contentor do respetivo microserviço. Os
serviços comunicam entre si por REST interno, sempre de forma opcional (ver 2.3).

<!-- svg:arquitetura -->
```
Android (Compose + MVVM + Room + WorkManager)
        │  HTTP/JSON  http://10.0.2.2:8080/
        ▼
   gateway :8080 ── /api/users ─────────► users :8081
                 ── /api/trails ────────► trails :8082
                 ── /api/posts ─────────► posts :8083
                 ── /api/chat ──────────► chat :8084
                 ── /api/notifications ─► notifications :8085
                 ── /api/stats ─────────► stats :8086
```

### 2.2 Comunicação emulador–gateway

- O endereço por omissão está em `app/build.gradle.kts`:
  `buildConfigField("String", "DEFAULT_API_BASE", "\"http://10.0.2.2:8080/\"")`. No emulador,
  `10.0.2.2` é o computador anfitrião, onde o Docker publica a porta 8080 do gateway.
- O endereço pode ser alterado em **Perfil → Definições → Servidor** (guardado em DataStore),
  por exemplo para o IP local do computador quando se usa um telemóvel real.
- O cliente usa Retrofit 3 + OkHttp 5 com kotlinx.serialization (timeouts de 12 s na ligação e
  25 s na leitura/escrita) e envia o token de sessão no cabeçalho `Authorization: Bearer`.
- O manifesto ativa `usesCleartextTraffic`, porque o backend local corre em HTTP.

### 2.3 Degradação graciosa e offline-first

A degradação graciosa existe nas duas pontas:

**No servidor**

- O gateway usa `http-proxy-middleware`; se um serviço não responder, devolve
  `503 {"error":"service_unavailable","service":"<nome>"}` em vez de falhar por completo. O
  gateway não interpreta o corpo dos pedidos (sem `express.json()`), para não bloquear POST/PUT.
- As chamadas entre serviços (`getJson`, `notify`, `ingestEvent`) têm timeout de 2 s e apanham
  todas as exceções. Criar um trilho, publicar um momento ou enviar uma mensagem funciona mesmo
  com `notifications` ou `stats` em baixo; as notificações e estatísticas são “best effort”.

**No cliente**

- Leituras (`loadFromCacheOrRemote`): sem rede, o repositório devolve logo os dados da base
  local; com rede tenta o servidor e, se falhar, volta aos dados locais. O resultado traz
  `fromCache = true` e os ecrãs mostram um aviso de conteúdo guardado no dispositivo
  (`OfflineNotice`).
- Escritas (`offlineCapable`): se não houver rede ou o erro for temporário (falha de I/O, HTTP
  5xx, 408 ou 429), a alteração é aplicada localmente, guardada na fila `pending_operations` e
  enviada mais tarde. Erros definitivos (400, 403, …) aparecem ao utilizador com mensagens em
  português (`ApiErrors`).
- Na primeira execução, `seed.json` (4 utilizadores, 6 trilhos, 5 momentos, 3 conversas, entre
  outros) preenche a base local, para a aplicação ter conteúdo mesmo sem servidor. O login
  funciona offline com as contas de demonstração guardadas localmente.

---

## 3. Infraestrutura e desenho dos microserviços

### 3.1 Docker Compose

- `backend/docker-compose.yml` define 7 serviços: `gateway`, `users`, `trails`, `posts`,
  `chat`, `notifications` e `stats`, cada um construído a partir de `services/<nome>/Dockerfile`
  (`node:20-alpine`, `npm install`, `npm start` com `tsx`).
- Cada serviço publica a sua porta (8080–8086) e tem `restart: unless-stopped`. O gateway
  depende (`depends_on`) dos seis serviços e recebe os seus URLs por variáveis de ambiente
  (`USERS_URL`, `TRAILS_URL`, …). `trails`, `posts` e `chat` recebem os URLs dos serviços de que
  dependem; `trails` e `posts` partilham o `INTERNAL_TOKEN` usado na chamada interna de
  estatísticas.
- Todos os serviços são Node.js 20 + TypeScript + Express 4, mas são **independentes**: cada um
  tem `package.json`, código, modelo de dados e ficheiro de dados próprios. Nenhum serviço lê os
  dados de outro; quando precisa de informação, chama a API REST desse serviço.
- **Persistência:** cada serviço guarda o seu estado num documento JSON, através de `store.ts`
  (`load(seed)` / `save(data)`). No Compose, os seis serviços com dados têm
  `DATA_FILE=/data/db.json` e um volume montado em `/data`. Se o ficheiro ainda não existir no
  volume, o serviço cria-o com a sementeira. Fora do Docker, o mesmo código usa `data/db.json`
  na pasta do serviço. Os dados sobrevivem a parar, arrancar e recriar os contentores.
- **Autenticação:** o serviço `users` emite um token com `{id, username}` em base64url. Os
  restantes serviços leem o id do utilizador do cabeçalho `Authorization` (função `uid`).

| Serviço | Porta | Responsabilidade | Depende de |
|---|---|---|---|
| gateway | 8080 | Ponto de entrada único, encaminhamento e `/health` | todos |
| users | 8081 | Contas, perfis, seguidores/seguindo | — |
| trails | 8082 | Trilhos, percursos, pesquisa, participação | users, notifications, stats |
| posts | 8083 | Momentos, comentários, avaliações, partilhas, favoritos | users, trails, notifications, stats |
| chat | 8084 | Conversas de grupo, membros, mensagens, permissões | users, trails, notifications |
| notifications | 8085 | Notificações por utilizador e estado de leitura | — |
| stats | 8086 | Estatísticas agregadas por utilizador | — |

### 3.2 Gateway (8080)

**Desenho:** proxy sem estado. Cada prefixo é reescrito (`/api/trails/x` → `/x`) e enviado ao
serviço correspondente; em caso de erro responde `503` com o nome do serviço.

| Método | Caminho | Descrição |
|---|---|---|
| GET | `/health` | `{"status":"ok","services":[...]}` com a lista de prefixos |
| GET | `/` | Identificação do gateway |
| * | `/api/users/*` … `/api/stats/*` | Encaminhamento para o serviço respetivo |

### 3.3 Serviço `users` (8081)

**Modelo:** `User { id, username, tag, email, password, description, avatarUrl, interests[],
followers[], following[], createdAt }`. As respostas públicas nunca incluem `email` nem
`password`. As relações de seguir ficam guardadas nos dois lados (`followers` do alvo e
`following` de quem segue).

| Método | Caminho | Descrição | Respostas |
|---|---|---|---|
| POST | `/register` | Cria conta (`username`, `email`, `password`, `description`) e devolve `{token, user}` | 201, 400, 409 |
| POST | `/login` | Autentica e devolve `{token, user}` | 200, 401 |
| GET | `/?q=` | Lista/pesquisa por username, tag ou descrição | 200 |
| GET | `/:id` | Perfil público | 200, 404 |
| PUT | `/:id` | Atualiza descrição e interesses (só o próprio) | 200, 403, 404 |
| POST | `/:id/follow` | Seguir | `{ok:true}`, 400, 404 |
| POST | `/:id/unfollow` | Deixar de seguir | `{ok:true}`, 404 |
| GET | `/:id/followers` | Ids dos seguidores | 200 |
| GET | `/:id/following` | Ids de quem segue | 200 |

### 3.4 Serviço `trails` (8082)

**Modelo:** `Trail { id, creatorId, name, area, category, difficulty, description,
waypoints[], distanceKm, elevationGainM, permission, createdAt, stats{views, likes, avgRating,
ratingCount}, joiners[], coverUrl }` e `Waypoint { index, lat, lng, label }`.
`category ∈ {hiking, trail-running, cycling, mountaineering, family}`,
`difficulty ∈ {easy, moderate, hard}`, `permission ∈ {open, friends, broadcast}`.

**Lógica:** a distância é calculada no servidor pela fórmula de Haversine sobre os pontos. A
pesquisa “perto de mim” filtra pela distância do primeiro ponto às coordenadas recebidas (raio
por omissão de 25 km). Abrir um trilho incrementa as visualizações e envia um evento `view` ao
`stats`. Criar um trilho envia um evento `publish` e notifica os seguidores do autor
(`new_trail`); entrar num trilho notifica o criador (`join`). Na sementeira, a média e o número
de avaliações de cada trilho coincidem com as avaliações guardadas em `posts`: Gerês fica a 5.0
(uma avaliação de 5 estrelas) e Arrábida e a levada da Madeira ficam a 0 porque não têm
avaliações.

| Método | Caminho | Descrição | Respostas |
|---|---|---|---|
| GET | `/?q&category&area&sort&lat&lng&radius` | Pesquisa, filtros e ordenação (`date`, `rating`, `views`, `likes`) | 200 |
| GET | `/area/:name` | Trilhos de uma zona | 200 |
| GET | `/lookup/:id` | Resumo sem efeitos laterais (`creatorId`, `permission`, `joiners`), usado por `posts` e `chat` | 200, 404 |
| GET | `/:id` | Detalhe (conta uma visualização) | 200, 404 |
| POST | `/` | Cria trilho (nome, zona, categoria e ≥ 2 pontos obrigatórios) | 201, 400, 401 |
| PUT | `/:id` | Edita nome, descrição, pontos, permissão e capa (só o criador) | 200, 403, 404 |
| PATCH | `/:id/stats` | Interno: atualiza média, nº de avaliações e gostos; exige `x-traillink-internal` | 200, 403, 404 |
| POST | `/:id/join` | Junta o utilizador ao trilho | 200, 404 |

### 3.5 Serviço `posts` (8083)

**Modelo:**

- `Post { id, trailId, authorId, type (story|photo|note), imageUrl, caption, createdAt,
  stats{views, likes}, visibility (public|followers|group) }`
- `Comment { id, postId, authorId, body, createdAt }`
- `Rating { id, targetType (trail|post), targetId, userId, stars (0–5), liked, review,
  improvement, createdAt }` — uma avaliação por utilizador e conteúdo; voltar a avaliar
  atualiza a anterior.
- `FavouriteList { id, ownerId, name, trailIds[] }`

**Lógica:** a visibilidade é validada no servidor (`canView`): público para todos; `followers`
exige que o leitor siga o autor (consulta a `users`); `group` exige que o leitor tenha entrado
no trilho (consulta a `trails/lookup`). Publicar com visibilidade `group` exige ser membro do
trilho. As avaliações de trilhos são agregadas e enviadas a `trails` por `PATCH /:id/stats`.
Comentários, avaliações, publicações e partilhas geram notificações e eventos de estatística.
Quando as estrelas mudam, `posts` envia `rating` com `stars` e `previousStars`, para o
histograma substituir o balde anterior. Quando o gosto muda, envia `like` ou `unlike`. O autor
que avalia o próprio conteúdo atualiza as estatísticas, mas não recebe notificação. Os textos
de review e “o que pode melhorar” são limitados a 1200 caracteres.

| Método | Caminho | Descrição | Respostas |
|---|---|---|---|
| GET | `/?trailId&type&sort` | Momentos visíveis para quem pede; `sort` = `date`, `likes`, `views` | 200 |
| POST | `/` | Publica momento (`trailId`, `type`, `imageUrl`, `caption`, `visibility`) | 201, 400, 401, 403 |
| GET | `/:id/comments` | Comentários de um momento | 200, 403, 404 |
| POST | `/:id/comments` | Comenta | 201, 400, 401, 403, 404 |
| POST | `/rate` | Avalia trilho ou momento (`stars`, `liked`, `review`, `improvement`) | 200, 400, 401, 404 |
| POST | `/:id/rate` | Avalia um momento (atalho) | 200, 401, 404 |
| GET | `/rate?targetType&targetId` | Agregado `{avg, count, likes}` | 200, 400 |
| GET | `/rate/me?targetType&targetId` | Avaliação do próprio utilizador | 200, 400, 401 |
| GET | `/reviews?targetType&targetId` | Agregado e lista de reviews | 200, 400 |
| POST | `/share` | Partilha trilho ou momento com `toUserId` | 200, 400, 401, 404 |
| POST | `/:id/share` | Partilha um momento (atalho) | 200, 400, 401, 404 |
| GET | `/lists?ownerId` | Listas de favoritos | 200 |
| POST | `/lists` | Cria lista com nome | 201, 400, 401 |
| POST | `/lists/:id/add` | Adiciona trilho à lista (só o dono) | 200, 403, 404 |

### 3.6 Serviço `chat` (8084)

**Modelo:** `Conversation { id, trailId, creatorId, permission (open|friends|broadcast),
members[], messages[] }`, `Member { id, tag, role (creator|member) }` e
`Message { id, authorId, authorTag, body, createdAt }`.

**Lógica:** existe uma conversa por trilho, criada na primeira abertura. Só quem entrou no
trilho a pode abrir (consulta a `trails/lookup`). Só membros enviam mensagens; em `broadcast` só
o criador publica. Adicionar/remover membros e mudar a permissão são ações exclusivas do
criador. Cada mensagem notifica os outros membros.

| Método | Caminho | Descrição | Respostas |
|---|---|---|---|
| GET | `/` | Conversas de que o utilizador é membro | 200, 401 |
| GET | `/trail/:trailId` | Obtém ou cria a conversa do trilho | 200, 401, 403 |
| POST | `/:id/join` | Entra na conversa | 200, 404 |
| GET | `/:id/messages` | Mensagens | 200, 404 |
| POST | `/:id/messages` | Envia mensagem | 201, 400, 403, 404 |
| POST | `/:id/members` | Adiciona membro por `@tag` (criador) | 200, 400, 403, 404 |
| DELETE | `/:id/members/:memberId` | Remove membro (criador) | 200, 403, 404 |
| PUT | `/:id/permission` | Altera a permissão (criador) | 200, 403, 404 |

### 3.7 Serviço `notifications` (8085)

**Modelo:** `Notification { id, userId, type, title, body, read, createdAt }`, com
`type ∈ {new_trail, new_post, join, message, share, rating, comment}`.

| Método | Caminho | Descrição | Respostas |
|---|---|---|---|
| GET | `/` | Notificações do utilizador, mais recentes primeiro | 200, 401 |
| POST | `/` | Cria notificação (usado pelos outros serviços) | 201, 400 |
| POST | `/:id/read` | Marca como lida (só o destinatário) | 200, 401, 403, 404 |

### 3.8 Serviço `stats` (8086)

**Modelo:** `UserStats { userId, publishedCount, totalViews, totalComments, totalLikes,
avgRating, ratingHistogram{"1".."5"}, activityByMonth{"AAAA-MM"} }`.

**Lógica:** recebe eventos dos outros serviços e mantém o histórico agregado de cada autor. A
média é recalculada a partir do histograma. Um utilizador sem eventos recebe estatísticas a
zero. A sementeira das quatro contas de demonstração é o agregado dos trilhos, momentos,
comentários e avaliações de demonstração:

| Conta | Publicações | Visualizações | Comentários | Gostos | Média | Histograma | Atividade |
|---|---|---|---|---|---|---|---|
| Ana | 4 (2 trilhos + 2 momentos) | 1214 | 2 | 126 | 4.5 | 4★×2, 5★×2 | 2026-10: 4 |
| João | 3 (1 trilho + 2 momentos) | 890 | 1 | 131 | 0 | sem avaliações | 2026-09: 2, 2026-10: 1 |
| Clube | 2 trilhos | 410 | 0 | 43 | 5.0 | 5★×1 | 2026-09: 1, 2026-10: 1 |
| Inês | 2 (1 trilho + 1 momento) | 485 | 1 | 77 | 4.0 | 4★×1 | 2026-10: 2 |

`publishedCount` soma trilhos e momentos do autor. `totalViews` e `totalLikes` somam os
contadores desses conteúdos. `totalComments` conta os comentários nos momentos do autor. O
histograma conta as avaliações de 1 a 5 estrelas nesses conteúdos, incluindo as do próprio
autor (a da Ana no Gerês). `activityByMonth` na sementeira conta publicações pelo mês de
`createdAt`.

Um evento `rating` com `previousStars` retira uma unidade a esse balde quando as estrelas mudam
e soma o balde novo se `stars` estiver entre 1 e 5. Sem `previousStars`, o pedido antigo só
soma o balde novo. `like` soma um gosto; `unlike` subtrai um, com mínimo de zero, e não conta
como atividade do mês. Os restantes eventos continuam a incrementar o mês corrente.

| Método | Caminho | Descrição | Respostas |
|---|---|---|---|
| GET | `/users/:id` | Estatísticas do utilizador | 200 |
| POST | `/events` | Regista `publish`, `view`, `comment`, `like`, `unlike`, `share` ou `rating` (`stars` e, na reavaliação, `previousStars`) | 200, 400 |

---

## 4. Arquitetura e desenho dos módulos da aplicação móvel

### 4.1 Tecnologias

Kotlin 2.5.0, Jetpack Compose (BOM 2026.12.00) com Material 3, Navigation Compose, Lifecycle
ViewModel/StateFlow, Room 2.8.5 (KSP 2.3.15), DataStore Preferences, WorkManager 2.12.0,
Retrofit 3.0.0, OkHttp 5.5.1, kotlinx.serialization 1.13.0, Coil e osmdroid 6.1.20. AGP 9.4.1 (Gradle 9.9.4),
`compileSdk` 37.2, `targetSdk` 37, `minSdk` 26, Java 11. As versões estão centralizadas em
`gradle/libs.versions.toml`.

### 4.2 Camadas e MVVM

<!-- svg:camadas -->
```
UI (Compose)  →  ViewModel (StateFlow<UiState>)  →  TrailLinkRepository
                                                     ├── Retrofit (gateway)
                                                     ├── Room (CacheStore + outbox)
                                                     ├── DataStore (AppPreferences)
                                                     └── hardware (LocationTracker, ImageStore)
```

- **View:** os ecrãs Compose apenas desenham o estado e enviam eventos ao ViewModel.
- **ViewModel:** cada funcionalidade tem o seu ViewModel, que expõe um `UiState` imutável por
  `StateFlow` (por exemplo `ExploreUiState`, `FeedUiState`, `ProfileUiState`). Regras de
  apresentação, como o ranking “Para ti”, estão no próprio `UiState` e têm testes.
- **Model/Repository:** `TrailLinkRepository` é o único ponto de acesso a dados. Devolve
  `LoadResult` (`Success(data, fromCache)` / `Error`) nas leituras e `ActionResult`
  (`Ok` / `Error`) nas escritas, para todos os ecrãs tratarem falhas da mesma forma.
- **Domínio (`domain/`):** código Kotlin puro e testável — `Models.kt` (modelos partilhados
  com a API), `GeoUtils` (Haversine), `TrailQueryEngine` (pesquisa e ordenação local),
  `Visibility` (regras de visibilidade) e `RouteFilter` (filtro dos pontos GPS).
- **Injeção de dependências manual:** `AppContainer` é criado uma vez em
  `TrailLinkApplication` e constrói base de dados, preferências, `ApiClient`,
  `NetworkMonitor`, repositório, `OutboxProcessor`, `LocationTracker`, `ImageStore`,
  `RouteRecordingController` e `TrailNotifier`.

### 4.3 Módulos funcionais

| Módulo (`ui/…`) | ViewModel | Responsabilidade | Serviços usados |
|---|---|---|---|
| `auth` | `AuthViewModel` | Login, registo, modo visitante, contas de demonstração | users |
| `explore` | `ExploreViewModel` | Pesquisa, filtros, ordenação, perto de mim, “Para ti”, pessoas | trails, users |
| `traildetail` | `TrailDetailViewModel` | Mapa e dados do trilho, entrar, avaliar, reviews, momentos do trilho | trails, posts, users |
| `createtrail` | `CreateTrailViewModel` | Formulário, percurso no mapa, gravação GPS, capa | trails, chat |
| `feed` | `FeedViewModel` | Feed de momentos (Para ti / Seguindo / Tudo), filtro por tipo, gostos | posts, trails, users |
| `createpost` | `CreatePostViewModel` | Publicar momento com câmara/galeria e visibilidade | posts, trails |
| `postdetail` | `PostDetailViewModel` | Detalhe, comentários e avaliação de um momento | posts, users |
| `groups` | `GroupsViewModel` | Lista de conversas dos trilhos | chat, trails |
| `chat` | `ChatViewModel` | Mensagens, membros e permissões do grupo | chat, trails, users |
| `profile` | `ProfileViewModel` | Perfil, seguir, edição, painel de estatísticas | users, trails, posts, stats |
| `favourites` | `FavouritesViewModel` | Conteúdo de uma lista de favoritos | posts, trails |
| `components` | `SaveToListViewModel`, `ShareViewModel` | Guardar em lista e partilhar com utilizadores | posts, users |
| `notifications` | `NotificationsViewModel` | Lista de notificações e marcar como lida | notifications |
| `settings` | `SettingsViewModel` | Servidor, notificações, cache, sincronização, sessão | — |

São 15 ViewModels no total; cada módulo segue o mesmo padrão MVVM e só comunica com os
restantes através do repositório e da navegação.

### 4.4 Fluxo de dados

1. O ecrã chama, por exemplo, `viewModel.load()`.
2. O ViewModel lança uma corrotina em `viewModelScope` e chama o repositório.
3. O repositório verifica `NetworkMonitor.isOnline`: com rede chama o gateway e grava a resposta
   em Room; sem rede, ou em caso de erro, lê de Room e marca `fromCache = true`.
4. O ViewModel atualiza o `UiState`; o Compose redesenha o ecrã.

### 4.5 Sincronização em segundo plano e rede

- **`NetworkMonitor`:** usa `ConnectivityManager.registerDefaultNetworkCallback` e expõe
  `isOnline` (`StateFlow<Boolean>`) e `reconnections`, que emite quando a rede volta.
- **`OutboxSyncWorker`:** trabalho único `traillink_outbox_sync` (WorkManager), com restrição de
  rede ligada, política `KEEP` e backoff exponencial de 30 s. É agendado sempre que uma operação
  entra na fila, a cada reconexão e no arranque se a fila não estiver vazia. Funciona mesmo que
  a aplicação tenha sido fechada.
- **`NotificationSyncWorker`:** trabalho periódico de 15 min (`traillink_notification_sync`),
  com rede. Primeiro envia a fila pendente, depois procura notificações não vistas e mostra até 5
  como notificações Android (canal `traillink_activity`). Na aplicação, o contador de não lidas
  é atualizado ao navegar e a cada 60 s.

---

## 5. Modelo de dados

### 5.1 Dados no servidor

Cada serviço é dono das suas entidades (secção 3). As ligações entre serviços são feitas por
identificadores, nunca por acesso direto aos dados de outro serviço.

<!-- svg:dados -->
```
users.User ─1───N─ trails.Trail (creatorId)      trails.Trail ─1───N─ posts.Post (trailId)
users.User ─N───N─ users.User (followers/following)
trails.Trail ─N───N─ users.User (joiners)        posts.Post ─1───N─ posts.Comment
posts.Rating → Trail | Post (targetType/targetId)  posts.FavouriteList → Trail (trailIds)
trails.Trail ─1───1─ chat.Conversation (trailId) chat.Conversation ─1───N─ Message / Member
users.User ─1───N─ notifications.Notification     users.User ─1───1─ stats.UserStats
```

### 5.2 Persistência local (Room)

A base de dados `traillink_cache.db` (`TrailLinkDatabase`, versão 2, esquema exportado para
`app/schemas/`) é a cópia local que os ecrãs usam. Cada tabela guarda as colunas usadas em
consultas e índices e o objeto de domínio serializado em `payload` (JSON), para que um campo
novo da API não obrigue a migração.

| Tabela | Chave | Colunas principais | Uso |
|---|---|---|---|
| `users` | `id` | `username`, `payload`, `updatedAt` | Perfis e login offline |
| `trails` | `id` | `creatorId` (índice), `createdAt`, `payload`, `pending` | Trilhos |
| `posts` | `id` | `trailId`, `authorId` (índices), `createdAt`, `payload`, `pending` | Momentos |
| `comments` | `id` | `postId` (índice), `createdAt`, `payload`, `pending` | Comentários |
| `conversations` | `id` | `trailId` (índice), `payload`, `updatedAt` | Grupos |
| `messages` | `id` | `conversationId` (índice), `createdAt`, `payload`, `pending` | Mensagens |
| `notifications` | `id` | `userId` (índice), `createdAt`, `read`, `payload` | Notificações |
| `cache_entries` | `key` | `type`, `payload`, `updatedAt` | Agregados: reviews, avaliação própria, favoritos, estatísticas |
| `pending_operations` | `id` (auto) | `type`, `payload`, `localId`, `createdAt`, `attempts`, `lastError` | Fila de escritas (outbox) |
| `id_mappings` | `localId` | `serverId` | Id local → id do servidor |

O acesso é feito por 8 DAOs (`CacheDao`, `UserDao`, `TrailDao`, `PostDao`, `CommentDao`,
`ConversationDao`, `NotificationDao`, `OutboxDao`), encapsulados pelo `CacheStore`. Uma
atualização vinda do servidor só substitui linhas sincronizadas: as linhas `pending` ou com id
local nunca se perdem num refresh.

As preferências (token, utilizador da sessão, endereço do servidor, notificações ativas e
notificações já vistas) ficam em DataStore (`traillink_prefs`).

### 5.3 Fila de operações (outbox) e remapeamento de ids

<!-- svg:outbox -->
```
Ação no ecrã → Repository.offlineCapable ─(online)→ API ─ok→ Room
                        │(offline / erro temporário)
                        ▼
          aplica em Room (pending) + pending_operations (FIFO)
                        │  rede volta: OutboxSyncWorker / NetworkMonitor / arranque
                        ▼
          OutboxProcessor.flush → API → id_mappings + IdRemapper → Room atualizado
```

- `OutboxOperation` é uma hierarquia selada serializável com 10 operações: `create_trail`,
  `join_trail`, `create_post`, `add_comment`, `send_message`, `rate`, `follow`,
  `mark_notification_read`, `create_list` e `add_to_list`.
- Objetos criados offline recebem um id temporário (`local_trail_…`, `local_post_…`, …). Quando
  o servidor confirma a criação, o `OutboxProcessor` guarda o par em `id_mappings`, reescreve as
  linhas locais e as operações seguintes da fila com o `IdRemapper`, que substitui apenas
  valores JSON completos (`"local_trail_1"`). Assim é possível criar um trilho e publicar um
  momento nesse trilho sem rede, e ambos chegam ao servidor pela ordem certa.
- O envio pára no primeiro erro temporário (a ordem é mantida). Uma operação rejeitada de forma
  definitiva (4xx) é removida e a alteração otimista é descartada.
- Um trilho criado offline ganha logo um grupo local com o criador como membro; ao sincronizar,
  esse grupo é substituído pelo do servidor. Entrar num trilho offline acrescenta o utilizador à
  conversa guardada. Listas de favoritos, follows e notificações lidas que ainda estão na fila
  voltam a ser aplicadas depois de um refresh, para o refresh não desfazer o que ainda não foi
  enviado.
- Em **Definições** aparece o número de alterações pendentes e o botão “Sincronizar agora”.
  Limpar a cache mantém as alterações ainda não enviadas.

---

## 6. Interface de utilizador, sensores e permissões

### 6.1 Navegação

`TrailLinkApp` define um `NavHost` com uma barra inferior de 5 separadores — **Explorar**,
**Momentos**, **Criar**, **Grupos** e **Perfil** — e ecrãs de detalhe que escondem a barra:

| Rota | Ecrã |
|---|---|
| `explore`, `feed`, `create`, `groups`, `profile` | Separadores principais |
| `auth` | Login, registo e “Continuar como visitante” |
| `create-trail` | Criação de trilho com mapa e gravação GPS |
| `create-post?trailId={trailId}` | Publicação de momento |
| `trail/{trailId}` | Detalhe do trilho |
| `post/{postId}` | Detalhe do momento e comentários |
| `chat/{trailId}` | Conversa do grupo |
| `person/{userId}` | Perfil de outra pessoa |
| `favourites/{ownerId}/{listId}` | Lista de favoritos |
| `notifications`, `settings` | Notificações e definições |

Tocar numa notificação Android abre o ecrã de notificações; tocar na notificação de gravação
volta ao ecrã de criação de trilho.

### 6.2 Visitante e utilizador registado

- **Visitante:** vê e pesquisa trilhos, momentos públicos e perfis; ordena por métricas. Ao
  tentar criar, avaliar, comentar, seguir ou abrir grupos, a aplicação pede para iniciar sessão
  (o separador Criar mostra “Estás em modo visitante…”).
- **Registado:** tem ainda “Para ti”, feed personalizado, publicação, avaliações, favoritos,
  partilha, grupos, notificações e painel de estatísticas.
- Contas de demonstração: `ana_trails` / `ana123` e `joao_outdoor` / `joao123`.

### 6.3 GPS e gravação de percurso

- `LocationTracker` usa `LocationManager`: só o fornecedor GPS quando está ligado e a rede como
  alternativa; atualizações a cada 3 s / 6 m.
- `RouteFilter` (domínio, com testes) descarta pontos com precisão pior do que 120 m, saltos
  acima de 1 km e pontos a menos de 12 m do anterior.
- `RouteRecordingService` é um serviço em primeiro plano com
  `foregroundServiceType="location"`. Mostra a notificação persistente “A gravar percurso” com
  o número de pontos, a distância e a ação **Parar**. O estado partilhado `RouteRecorder`
  (`StateFlow`) é observado pelo `CreateTrailViewModel`, por isso a gravação continua com o ecrã
  desligado e o percurso aparece no mapa ao regressar.
- Os mapas usam osmdroid (OpenStreetMap), sem chave de API: polyline, marcadores de início e fim
  e toques no mapa como pontos do percurso.

### 6.4 Câmara e galeria

- Câmara: `ActivityResultContracts.TakePicture` com `FileProvider`.
- Galeria: Photo Picker (`PickVisualMedia.ImageOnly`), que não precisa de permissão de
  armazenamento.
- `ImageStore` reduz a imagem (lado maior até cerca de 1600 px), corrige a orientação e
  comprime em JPEG com qualidade 82 antes de a converter em data URL base64.

### 6.5 Permissões pedidas no momento certo

| Permissão | Quando é pedida | Porquê |
|---|---|---|
| `ACCESS_FINE_LOCATION` / `ACCESS_COARSE_LOCATION` | Ao tocar em “Perto de mim” (Explorar) ou em “Onde estou”/gravar (Criar trilho) | Pesquisa por proximidade e percurso GPS |
| `CAMERA` | Ao escolher “Câmara” na capa do trilho ou num momento | Tirar a fotografia |
| `POST_NOTIFICATIONS` (Android 13+) | Ao ativar as notificações em Definições | Mostrar notificações Android |
| `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_LOCATION` | Declaradas no manifesto (não pedem diálogo) | Gravação em primeiro plano |
| `INTERNET`, `ACCESS_NETWORK_STATE` | Declaradas no manifesto | Acesso ao gateway e deteção da rede |

O GPS e a câmara estão declarados como `uses-feature` com `required="false"`, para a aplicação
instalar em dispositivos sem estes sensores. Não é pedida `ACCESS_BACKGROUND_LOCATION`, porque a
gravação começa sempre com a aplicação visível e o serviço em primeiro plano mantém o acesso.

### 6.6 Estado offline e sincronização na interface

- Os ecrãs Explorar, Momentos, Grupos, Perfil, Detalhe do trilho e Detalhe do momento mostram
  `OfflineNotice` quando os dados vêm da base local.
- As mensagens de erro de rede e de permissões são mostradas em português (snackbar).
- Em Definições aparecem o estado da ligação, o número de alterações pendentes e
  “Sincronizar agora”.

---

## 7. Testes, verificação e execução

### 7.1 Testes unitários

Existem **55 testes** em 12 ficheiros (`app/src/test`), em JVM e Robolectric:

| Ficheiro | Testes | O que verifica |
|---|---|---|
| `GeoUtilsTest` | 6 | Haversine, distância do percurso, arredondamento, casos vazios |
| `VisibilityTest` | 5 | Visibilidade pública, seguidores, grupo, autor e visitante |
| `TrailQueryEngineTest` | 6 | Pesquisa, categoria, zona, raio, ordenação |
| `ExploreUiStateTest` | 4 | Ranking “Para ti” e limites |
| `ProfileUiStateTest` | 4 | Estatísticas do painel e valores de recurso |
| `ApiResponseTest` | 3 | Contratos JSON de follow/share e `/health` |
| `CacheStoreRoomTest` | 5 | Room em memória: seed, refresh que mantém linhas pendentes, remapeamento de ids, fila |
| `OutboxProcessorTest` | 4 | Ordem de envio, paragem em falha de rede, 5xx e 4xx, operações novas durante o envio |
| `IdRemapperTest` | 3 | Substituição de ids locais em JSON |
| `RouteFilterTest` | 4 | Primeiro ponto, saltos, passo mínimo, precisão |
| `RouteRecorderTest` | 2 | Percurso com ruído e paragem da gravação |
| `OfflinePersistenceRepositoryTest` | 9 | Criação online visível offline, fila com remapeamento, listas e follows que sobrevivem a refresh, grupo local de trilho criado ou juntado offline |

Comando: `./gradlew testDebugUnitTest lintDebug` (o lint termina sem erros nem avisos: 0 problemas).
O AGP fica na 9.4.1 de propósito, por ser a versão mais recente suportada pelo Android Studio
Quail 4 (2026.1.4); por isso o aviso de "AGP mais recente" está desativado em `app/build.gradle.kts`.

### 7.2 Validação manual

No emulador foram percorridos: login, logout e modo visitante; exploração, ordenação e
pesquisa de pessoas; criação de trilho com pontos no mapa e GPS; detalhe com mapa; avaliação,
review, “o que pode melhorar” e gostos; comentários e partilha; momento com câmara e
visibilidade restrita; favoritos e notificações; grupo com membro adicionado por `@tag`,
mensagens e modo Anúncios; seguir/deixar de seguir; aviso offline e definições.

### 7.3 Como executar

**Backend (Docker):**
```bash
cd backend
docker compose up --build
# verificar: http://localhost:8080/health
```

**Aplicação Android:** abrir a pasta do projeto no Android Studio, esperar pela sincronização
do Gradle e correr a configuração `app` num emulador (o gateway fica acessível em
`http://10.0.2.2:8080/`). Em linha de comandos:
```bash
./gradlew :app:installDebug
```
Num telemóvel real, alterar o servidor em **Perfil → Definições → Servidor** para o IP do
computador onde corre o Docker.

### 7.4 Limitações conhecidas

1. **Autenticação simplificada:** o token é `{id, username}` em base64url, sem assinatura, e as
   passwords são guardadas em texto simples. Em produção seriam necessários JWT assinado e
   hashing de passwords.
2. **Persistência em ficheiros JSON:** cada serviço grava um único `db.json`. No Compose o
   ficheiro é `/data/db.json`, num volume, por isso os dados sobrevivem a parar, arrancar e
   recriar os contentores. A escrita não é transacional: uma gravação interrompida pode
   corromper o documento e levar o serviço a repor a sementeira.
3. **Imagens em base64** dentro do JSON; um serviço de ficheiros seria mais adequado.
4. **Notificações por polling** (WorkManager, mínimo 15 min), sem push (FCM).
5. **Mapas:** os mosaicos do OpenStreetMap precisam de rede; não há mapas offline.
6. **Sem contador de “não gosto”**: existem estrelas 0–5, gosto, review e sugestão de
   melhoria.
7. **Permissão `friends` do chat:** no servidor comporta-se como `open`; a diferença é só
   indicativa na interface.
8. **Fila offline parcial:** registo, edição de perfil, partilha, gestão de membros e alteração
   de permissões do grupo exigem ligação.
9. **Conflitos:** não há fusão de edições concorrentes; num refresh prevalece o servidor, exceto
   nas linhas pendentes.
10. **Migração da base local:** da versão 1 para a 2 é destrutiva (os dados são recriados a
    partir do servidor e do `seed.json`).
11. **Sem testes instrumentados** de Compose nem testes automáticos de contrato entre serviços;
    não há `healthcheck` por serviço no Compose (o `depends_on` só garante a ordem de arranque).

---

## 8. Conclusão

O TrailLink cumpre os requisitos obrigatórios do enunciado e a maioria dos opcionais. A
aplicação Android está organizada em módulos MVVM sobre um repositório único, usa GPS e câmara
na criação de conteúdo, e tem uma base local Room com fila de alterações que a mantém útil sem
rede. A infraestrutura é formada por seis microserviços REST independentes e um gateway, em
contentores Docker orquestrados com Docker Compose, desenhados para que a falha de um serviço
não impeça o funcionamento dos restantes. As limitações listadas em 7.4 são os pontos a
melhorar numa versão para produção, sobretudo a autenticação, o formato JSON dos serviços e as
notificações push.
