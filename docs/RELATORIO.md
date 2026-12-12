<!-- capa -->
# TrailLink — Relatório do Trabalho Prático

| | |
|---|---|
| **Unidade curricular** | Programação de Dispositivos Móveis (PDM) |
| **Instituição** | Faculdade de Ciências da Universidade do Porto (FCUP) |
| **Ano letivo** | 2026/2027 |
| **Autores** | 202403407 — Matilde Pinho Alves |
| | 202206935 — Gonçalo José de Matos Mota |
| | ____________ — ________________________________ |
| **Repositório** | <https://github.com/moya2424/pdm> |
| **Data** | 11 de dezembro de 2026 |
<!-- /capa -->

<!-- toc -->
## Índice

1. [Resumo e introdução](#1-resumo-e-introdução)
2. [Arquitetura global do sistema](#2-arquitetura-global-do-sistema)
3. [Infraestrutura e microserviços](#3-infraestrutura-e-microserviços)
4. [Arquitetura da aplicação Android](#4-arquitetura-da-aplicação-android)
5. [Modelo de dados do cliente e sincronização offline](#5-modelo-de-dados-do-cliente-e-sincronização-offline)
6. [Interface, hardware móvel e permissões](#6-interface-hardware-móvel-e-permissões)
7. [Testes, verificação e execução](#7-testes-verificação-e-execução)
8. [Limitações conhecidas e trabalho futuro](#8-limitações-conhecidas-e-trabalho-futuro)
9. [Revisão de segurança e robustez](#9-revisão-de-segurança-e-robustez)
<!-- /toc -->

## 1. Resumo e introdução

### 1.1 Resumo

O TrailLink é uma aplicação Android nativa para quem caminha, corre ou pedala ao ar livre. Os
conteúdos centrais são **trilhos** — percursos georreferenciados com pontos de passagem, distância,
desnível, categoria e dificuldade — e **momentos** — fotografias, stories e notas associados a um
trilho. À volta destes conteúdos existe uma camada social: perfis, seguidores, avaliações, gostos,
comentários, listas de favoritos, partilha entre utilizadores, um grupo de conversa por trilho e
notificações.

O cliente está escrito em **Kotlin com Jetpack Compose** e segue o padrão **MVVM**. Comunica por
REST com **seis microserviços TypeScript/Express** colocados atrás de um **API gateway**, cada um
no seu contentor Docker e orquestrados com **Docker Compose**. A aplicação é *offline-first*: lê
sempre de uma base de dados **Room** local, usa a rede para a atualizar e guarda numa fila
(*outbox*) as escritas feitas sem ligação, reenviando-as quando a rede volta.

Este relatório descreve, como pede o enunciado, o desenho de cada módulo, o modelo de dados, as
APIs e a interface. Tudo o que é descrito corresponde ao código atual do repositório (`app/` e
`backend/`).

### 1.2 Contexto, público-alvo e objetivos

**Público-alvo:** caminhantes de fim de semana, praticantes de trail running, ciclistas de
montanha, montanhistas, famílias e clubes de atividades ao ar livre que querem descobrir percursos,
registar os seus e combinar caminhadas em grupo.

**Tipo de conteúdos:**

- *Conteúdo georreferenciado* — trilhos com lista ordenada de pontos (latitude, longitude,
  etiqueta), desenhados no mapa OpenStreetMap ou gravados em direto com o GPS.
- *Conteúdo social* — momentos (`story`, `photo`, `note`) com visibilidade pública, só para
  seguidores ou só para o grupo do trilho; avaliações de 0 a 5 estrelas com gosto, opinião e
  sugestão de melhoria; comentários; mensagens de grupo.

**Objetivos do projeto:**

1. Cumprir todos os requisitos funcionais do enunciado numa aplicação utilizável por visitantes e
   por utilizadores registados.
2. Separar o backend em serviços web independentes, cada um com modelo de dados e interface REST
   próprios, em contentores Docker integrados por Docker Compose.
3. Desenhar cliente e servidor para degradarem graciosamente: falhas de um serviço, do gateway ou
   da rede não devem impedir o uso da aplicação.
4. Explorar o hardware do dispositivo: GPS (incluindo gravação com o ecrã desligado), câmara,
   galeria e notificações do sistema.

### 1.3 Funcionalidades principais

| Área | Funcionalidades |
|---|---|
| **Explorar** | Pesquisa de trilhos por texto (nome, zona, descrição); filtro por categoria; ordenação por recentes, melhor avaliados, mais vistos e mais gostados; “Perto de mim” com GPS (raio de 80 km); secção “Para ti” para utilizadores com sessão; modo **Pessoas** para pesquisar e seguir utilizadores. |
| **Momentos** | Feed com os modos “Para ti”, “Seguindo” e “Tudo” e filtro por tipo; gosto, comentário e partilha. |
| **Criar** | Novo trilho (pontos tocados no mapa, ponto da localização atual ou gravação GPS em serviço de primeiro plano; nome, zona, categoria, dificuldade, desnível, descrição, permissão do grupo e capa) e novo momento (trilho, tipo, visibilidade, legenda, foto da câmara ou da galeria). |
| **Detalhe do trilho** | Mapa com o percurso, início e fim, distância, desnível, estatísticas, avaliação com estrelas/gosto/opinião/melhoria, lista de opiniões, juntar-se ao trilho, abrir o grupo, momentos do trilho, partilhar e guardar numa lista. |
| **Grupos** | Uma conversa por trilho; permissões *Aberto*, *Amigos* e *Anúncios*; o criador adiciona membros por `@tag`, remove membros e muda a permissão. |
| **Perfil** | Username, `@tag`, descrição, interesses, seguidores/seguidos, separadores Trilhos, Momentos e Listas, painel de estatísticas (publicações, visualizações, gostos, comentários, média e histograma de avaliações, atividade por mês) e edição do perfil. |
| **Notificações** | Lista na aplicação com estado lido/não lido e “marcar todas”; contador no sino; notificações Android geradas em segundo plano por WorkManager. |
| **Definições** | Conta, endereço do servidor, notificações, número de alterações por enviar, “Sincronizar agora”, “Restaurar cache offline” e informação da versão. |

### 1.4 Matriz de requisitos da aplicação

| # | Requisito do enunciado | Estado | Implementação no TrailLink |
|---|---|---|---|
| 1 | Utilizadores registados e não registados | Cumprido | A aplicação arranca em Explorar sem sessão. `AuthScreen` permite entrar, registar ou “continuar como visitante”. Ações de escrita chamam `onRequireAuth()`. Serviço `users` (`/register`, `/login`). |
| 2 | Ver e pesquisar conteúdos | Cumprido | `GET /api/trails?q=&category=&area=&sort=&lat=&lng=&radius=`; `GET /api/posts`. Offline, a mesma pesquisa é feita por `TrailQueryEngine` sobre o Room. Feed de momentos com filtro por tipo. |
| 3 | Ver e pesquisar utilizadores registados | Cumprido | Modo **Pessoas** em Explorar (`ExploreUiState.visiblePeople`, sobre `GET /api/users`); ecrã `person/{id}`; `GET /api/users?q=` usado para adicionar membros por `@tag`. |
| 4 | Perfil próprio | Cumprido | `ProfileScreen` + `ProfileViewModel`; edição de descrição e interesses (`PUT /api/users/:id`). |
| 5 | Perfil com username, descrição e conteúdos | Cumprido | Cabeçalho com username, `@tag`, descrição, interesses, data de adesão e seguidores; separadores Trilhos, Momentos e Listas. |
| 6 | Conteúdos categorizados | Cumprido | `Category` (Caminhada, Trail running, Ciclismo, Montanhismo, Família), `Difficulty` (Fácil, Moderado, Difícil) e `PostType` (Story, Foto, Nota). |
| 7 | Apresentação para visitantes por classificações, visualizações, interações | Cumprido | `SortOption`: Recentes, Melhor avaliados (`avgRating`), Mais vistos (`views`), Mais gostados (`likes`), no servidor e no `TrailQueryEngine`. |
| 8 | Organização por tipo/categoria | Cumprido | Chips de categoria em Explorar; filtro por tipo de momento no feed. |
| 9 | Apresentação para registados por interesses/métricas (“Para ti”) | Cumprido | `ExploreUiState.forYou` (interesses, criadores seguidos, avaliação; 5 trilhos) e modo “Para ti” do feed (`FeedUiState.visiblePosts`). |
| 10 | Publicar novos conteúdos | Cumprido | `CreateTrailScreen`/`CreateTrailViewModel` (`POST /api/trails`) e `CreatePostScreen`/`CreatePostViewModel` (`POST /api/posts`). |
| 11 | Comentar conteúdos | Cumprido | Comentários nos momentos (`POST /api/posts/:id/comments`) e opinião escrita nas avaliações de trilhos. |
| 12 | Avaliar conteúdos | Cumprido | 0–5 estrelas, gosto, opinião e melhoria (`POST /api/posts/rate`, alvo `trail` ou `post`); gostos em momentos. |
| 13 | Listas de interesses com nome personalizado | Cumprido | `SaveToListDialog` cria listas e adiciona trilhos (`POST /api/posts/lists`, `/lists/:id/add`); `FavouritesScreen`; separador Listas do perfil. |
| 14 | Partilhar conteúdos com outros utilizadores | Cumprido | `ShareSheet` (trilhos e momentos) → `POST /api/posts/share` → notificação `share` para o destinatário. |
| 15 | Publicação com dados guardados ou ao vivo | Cumprido | Pontos tocados no mapa e fotos da galeria (dados existentes); gravação GPS em direto e fotos da câmara (dados ao vivo). |
| 16 | Conteúdos caracterizados por tipo e métricas | Cumprido | `distanceKm` (Haversine sobre os pontos), `elevationGainM`, `difficulty`, `category`, `views`, `likes`, `avgRating`, `ratingCount`. |
| 17 | Ordenação por data, classificação, interações | Cumprido | Trilhos: `date`, `rating`, `views`, `likes`. Momentos no servidor: `date`, `likes`, `views`; no feed, data ou pontuação “Para ti”. |
| 18 | Uso de hardware específico | Cumprido | GPS (`LocationTracker`, `RouteRecordingService` com `foregroundServiceType="location"`), câmara (`TakePicture` + `FileProvider`), galeria (Photo Picker), EXIF, notificações. |
| 19 | Histórico e painel de estatísticas | Cumprido | Separadores Trilhos/Momentos do perfil e painel com publicações, visualizações, gostos, comentários, média, histograma de avaliações e atividade mensal (serviço `stats`). |
| 20 | Ferramentas sociais | Cumprido | Seguir/deixar de seguir, gostos, avaliações, comentários, chat de grupo por trilho com permissões e gestão de membros. |
| 21 | Notificações | Cumprido | Serviço `notifications` (tipos `new_trail`, `new_post`, `join`, `message`, `share`, `rating`, `comment`), ecrã de notificações e `NotificationSyncWorker`. |
| 22 | *(Opcional)* Conteúdos offline | Cumprido | Room como fonte de verdade, `seed.json` no primeiro arranque, outbox com reenvio. |
| 23 | *(Opcional)* Funcionalidades adaptadas à conectividade | Cumprido | `NetworkMonitor`; aviso “Modo offline”; escritas em fila; ações que exigem rede avisam; `WorkManager` com restrição `CONNECTED`; Definições mostram o estado e as alterações pendentes. |
| 24 | *(Opcional)* Fidelidade adaptada ao dispositivo/conectividade | Parcial | Adaptação ao dispositivo: imagens reduzidas (lado maior ≤ 1600 px, JPEG 82 %) e com rotação EXIF antes do envio; GPS com recurso ao fornecedor de rede quando o GPS está desligado; mosaicos do mapa escalados ao DPI; tema claro/escuro. Não há variação de qualidade em função do tipo de ligação. |
| 25 | *(Opcional)* Degradação graciosa | Cumprido | Gateway devolve `503` estruturado; efeitos laterais entre serviços com *timeout* de 2 s e falhas ignoradas; cliente recorre ao Room e enfileira escritas (secção 2.4). |

### 1.5 Requisitos de infraestrutura

| # | Requisito | Estado | Implementação |
|---|---|---|---|
| 1 | Cada serviço com desenho, modelo de dados e interface próprios | Cumprido | `users`, `trails`, `posts`, `chat`, `notifications` e `stats` têm interfaces TypeScript, dados semente e ficheiro JSON próprios (secção 3). |
| 2 | Serviços web independentes | Cumprido | Cada serviço é uma aplicação Express separada (`package.json`, `tsconfig.json`, `Dockerfile` e porta próprios); comunicam apenas por HTTP. |
| 3 | Dados acessíveis por REST | Cumprido | Todos os dados são expostos por endpoints REST/JSON (mais de 40 rotas), acessíveis através do gateway em `/api/<serviço>`. |
| 4 | Cada serviço num contentor Docker | Cumprido | Sete `Dockerfile` (`node:20-alpine`), um por serviço incluindo o gateway. |
| 5 | Integração com Docker Compose | Cumprido | `backend/docker-compose.yml` define os 7 serviços, portas, variáveis de ambiente e volumes. |
| 6 | Desenho para degradação graciosa | Cumprido | Proxy com resposta `503`; chamadas internas *best-effort*; leituras de permissão com cache de 30 s no `posts` (secção 2.4). |

### 1.6 Requisitos de arquitetura móvel

| Requisito | Implementação |
|---|---|
| Desenho modular MVVM por módulo | Cada módulo de `ui/` tem um ecrã Compose e um `ViewModel` com `StateFlow<XxxUiState>` imutável (15 ViewModels, secção 4.6). Os ViewModels dependem apenas do `TrailLinkRepository`, que esconde Room, Retrofit e outbox. |
| Degradação graciosa no cliente | `loadFromCacheOrRemote` (leitura com recurso ao Room), `offlineCapable` (escrita local + outbox), `NetworkMonitor`, aviso “Modo offline”, mensagens de erro por tipo de falha (`ApiErrors`) e reenvio automático por WorkManager. |

## 2. Arquitetura global do sistema

### 2.1 Visão cliente-servidor

![Arquitetura global do TrailLink](img/arquitetura.svg)

*Figura 1 — Arquitetura global: aplicação Android, gateway e seis microserviços em Docker Compose.*

O sistema tem três níveis:

1. **Cliente Android** — interface Compose, ViewModels, repositório, base de dados Room, cliente
   Retrofit, *workers* do WorkManager e acesso ao hardware.
2. **API gateway** (`gateway`, porta 8080) — único ponto de entrada público. Encaminha
   `/api/users`, `/api/trails`, `/api/posts`, `/api/chat`, `/api/notifications` e `/api/stats`
   para o serviço respetivo, removendo o prefixo (`pathRewrite`).
3. **Microserviços** (portas 8081–8086) — cada um com o seu modelo de dados e o seu ficheiro JSON.

### 2.2 Comunicação

O cliente usa Retrofit 3 sobre OkHttp 5 com conversão `kotlinx.serialization`. Dois interceptores
completam cada pedido:

- `AuthInterceptor` acrescenta `Authorization: Bearer <token>` quando há sessão.
- `BaseUrlInterceptor` reescreve esquema, anfitrião e porta com o endereço guardado nas
  Definições, para mudar entre emulador (`http://10.0.2.2:8080/`), IP da rede local ou outro
  servidor sem reconstruir a aplicação.

Os tempos limite são de 12 s para ligar e 25 s para leitura e escrita. O gateway não faz *parse*
do corpo (`express.json()` não é usado) para que o proxy reencaminhe os pedidos POST/PUT intactos.

Os serviços também comunicam entre si, sempre por HTTP e com `AbortSignal.timeout(2000)`:

| Origem | Destino | Chamada | Para quê |
|---|---|---|---|
| `trails` | `users` | `GET /:id` | Seguidores e `@tag` do autor (notificar novo trilho; nome de quem se junta). |
| `trails` | `notifications` | `POST /` | `new_trail` para seguidores; `join` para o criador. |
| `trails` | `stats` | `POST /events` | Eventos `publish` e `view`. |
| `posts` | `users` | `GET /:id` | Seguidores do autor (visibilidade `followers`) e `@tag`. |
| `posts` | `trails` | `GET /lookup/:id`, `PATCH /:id/stats` | Membros do trilho (visibilidade `group`); atualizar média, contagem e gostos do trilho. |
| `posts` | `notifications` | `POST /` | `new_post`, `comment`, `rating`, `share`. |
| `posts` | `stats` | `POST /events` | `publish`, `comment`, `rating`, `like`, `unlike`, `share`. |
| `chat` | `users` | `GET /:id` | `@tag` dos membros. |
| `chat` | `trails` | `GET /lookup/:id` | Verificar se quem abre o grupo se juntou ao trilho. |
| `chat` | `notifications` | `POST /` | `message` para os outros membros; `join` para o criador. |

### 2.3 Persistência

**Servidor.** Cada serviço guarda o seu estado num único ficheiro JSON através de `store.ts`
(idêntico nos seis serviços). O caminho vem da variável `DATA_FILE`; se não estiver definida, é
`data/db.json` dentro da pasta de trabalho do processo. No arranque, `load(seed)` lê o ficheiro ou,
se não existir ou estiver corrompido, grava e usa os dados semente definidos no próprio serviço.
Cada alteração chama `save()`, que reescreve o ficheiro completo. No `docker-compose.yml`, os seis
serviços com dados definem `DATA_FILE=/data/db.json` e montam um volume nomeado em `/data`, pelo
que os dados sobrevivem a reinícios e à recriação dos contentores.

**Cliente.** A base de dados Room `traillink_cache.db` (versão 3, 10 tabelas) é a fonte de verdade
local. As preferências (token, utilizador da sessão, endereço da API, notificações ativas e ids de
notificações já mostradas) ficam no DataStore `traillink_prefs`.

### 2.4 Degradação graciosa

| Camada | Situação | Comportamento |
|---|---|---|
| Gateway | Serviço de destino em baixo | `onError` do proxy responde `503 {"error":"service_unavailable","service":"<nome>"}`; o gateway e os restantes serviços continuam a funcionar. |
| Serviços | `notifications` ou `stats` indisponíveis | Notificações e eventos são *best-effort*: o `fetch` falha ao fim de 2 s, o erro é ignorado e a escrita principal (trilho, momento, comentário…) é concluída. |
| `posts` | `trails` não sincronizou estatísticas | `syncTrailStats` falha em silêncio; o trilho é corrigido na avaliação seguinte. |
| `posts` | `users`/`trails` indisponíveis ao filtrar | `canView` devolve `false` para momentos não públicos (falha fechada); pedidos `GET` a outros serviços ficam em cache 30 s. |
| Cliente — leitura | Sem rede, *timeout* ou erro | `loadFromCacheOrRemote` devolve o conteúdo do Room com `fromCache = true`; o ecrã mostra “Modo offline”. |
| Cliente — escrita | Sem rede, `IOException`, `5xx`, `408`, `429` | `offlineCapable` aplica a alteração no Room e coloca-a na outbox; é reenviada mais tarde. |
| Cliente — erro do servidor | `4xx` | A mensagem é traduzida por `ApiErrors.userMessage` (por exemplo “Não tens permissão para esta ação.”). |
| Cliente — sem dados | Primeiro arranque sem rede | `seed.json` popula o Room com 4 utilizadores, 6 trilhos, 5 momentos, grupos e notificações. |

Medido na verificação do backend (secção 7.2): com `notifications` e `stats` parados, `POST
/api/trails` respondeu `201` em 31 ms e `GET /api/stats/users/u_ana` respondeu `503` estruturado.

## 3. Infraestrutura e microserviços

### 3.1 Orquestração com Docker Compose

| Serviço | Build (contexto / Dockerfile) | Porta no host | Variáveis de ambiente | Volume | Depende de |
|---|---|---|---|---|---|
| `gateway` | `./services/gateway` | 8080:8080 | `USERS_URL`, `TRAILS_URL`, `POSTS_URL`, `CHAT_URL`, `NOTIFICATIONS_URL`, `STATS_URL` | — | os seis serviços (`service_healthy`) |
| `users` | `./services` / `users/Dockerfile` | — (8081 interna) | segredos, `PORT` | `users_data:/data` | — |
| `trails` | `./services` / `trails/Dockerfile` | — (8082 interna) | segredos, `PORT`, `USERS_URL`, `NOTIFICATIONS_URL`, `STATS_URL` | `trails_data:/data` | — |
| `posts` | `./services` / `posts/Dockerfile` | — (8083 interna) | segredos, `PORT`, `USERS_URL`, `TRAILS_URL`, `NOTIFICATIONS_URL`, `STATS_URL` | `posts_data:/data` | — |
| `chat` | `./services` / `chat/Dockerfile` | — (8084 interna) | segredos, `PORT`, `USERS_URL`, `TRAILS_URL`, `NOTIFICATIONS_URL` | `chat_data:/data` | — |
| `notifications` | `./services` / `notifications/Dockerfile` | — (8085 interna) | segredos, `PORT` | `notifications_data:/data` | — |
| `stats` | `./services` / `stats/Dockerfile` | — (8086 interna) | segredos, `PORT` | `stats_data:/data` | — |

“Segredos” são `TOKEN_SECRET` (assina os tokens) e `INTERNAL_TOKEN` (autentica as chamadas entre
serviços), lidos de `backend/.env` (modelo em `.env.example`), com valores de desenvolvimento por
omissão. Só o gateway é publicado no host; os restantes serviços só são alcançáveis dentro da
rede do Compose, onde se resolvem pelo nome (`http://users:8081`, …). Todos os contentores usam
`restart: unless-stopped`. Os seis serviços são construídos a partir de `./services` para incluir
o módulo partilhado `services/shared`; cada `Dockerfile` parte de `node:20-alpine`, faz `npm ci`
(e falha se o `tsx` não ficar instalado), copia `tsconfig.json`, `src/` e `shared/` e arranca com
`npm start` (`tsx src/index.ts`). Fora do Docker, os endereços predefinidos apontam para
`localhost:8081`–`8086`.

**Verificação de saúde.** Cada serviço responde a `GET /health`; o Compose declara um
`healthcheck` para os seis e o gateway só arranca quando todos estão saudáveis. O gateway expõe
também `GET /health` (`{"status":"ok","services":[…]}`), com o contrato correspondente na
aplicação (`HealthResponse`).

### 3.2 Convenções comuns aos serviços

- Express 4 com `cors()` e `express.json()` (limite de 10 MB em `trails` e `posts`, por causa das
  imagens em *data URL*).
- **Autenticação:** o token é `base64url(payload).base64url(HMAC-SHA256(payload))`, com
  `{ id, username, iat, exp }` no *payload* (`services/shared/auth.ts`). `uid(req)` lê o cabeçalho
  `Authorization: Bearer …`, verifica assinatura e validade e devolve o `id` ou `null`.
- **Erros:** corpo `{"error": "<mensagem>"}` com o código HTTP adequado.
- **Identificadores:** prefixo por tipo seguido de 12 carateres hexadecimais aleatórios (48 bits,
  `crypto.randomBytes`) — `u_`, `t_`, `p_` (momentos), `c_` (comentários), `r_` (avaliações),
  `f_` (listas), `g_` (conversas), `m_` (mensagens), `n_` (notificações).
- **Chamadas internas:** `fetch` com *timeout* de 2 s, com o cabeçalho `x-traillink-internal`
  quando o destino é um endpoint interno; os efeitos secundários (notificações, estatísticas)
  são *best effort* e não bloqueiam as escritas.
- **Idempotência:** as criações (trilhos, momentos, comentários, mensagens, listas) aceitam
  `Idempotency-Key`; repetir o pedido com a mesma chave devolve o objeto criado da primeira vez.
- **Persistência:** `services/shared/store.ts` (escrita atómica; ficheiro corrompido guardado à
  parte).

### 3.3 `gateway` (porta 8080)

**Responsabilidade.** Ponto de entrada único; isola o cliente da topologia interna.

**Desenho.** Uma tabela `routes` associa cada prefixo à URL do serviço e cria um
`createProxyMiddleware` (`http-proxy-middleware` 2) com `changeOrigin` e `pathRewrite`. Não tem
modelo de dados.

| Método | Caminho | Resposta |
|---|---|---|
| `*` | `/api/<serviço>/…` | Resposta do serviço; `503 {"error":"service_unavailable","service":"<serviço>"}` se este falhar. |
| `GET` | `/health` | `200 {"status":"ok","services":["/api/users", …]}` |
| `GET` | `/` | `200 {"name":"TrailLink Gateway","docs":…}` |

### 3.4 `users` (porta 8081)

**Responsabilidade.** Contas, autenticação, perfis e grafo de seguidores.

**Modelo de dados** (`{ users: User[] }`; 4 utilizadores semente):

```ts
interface User {
  id: string; username: string; tag: string;          // "@" + username
  email: string; password?: string; description: string;
  avatarUrl?: string; interests: string[];
  followers: string[]; following: string[];           // ids de utilizadores
  createdAt: string;                                  // ISO 8601
}
```

As respostas usam `publicUser`, que remove `password` e `email`.

| Método | Caminho | Entrada | Resposta | Erros |
|---|---|---|---|---|
| `POST` | `/register` | `{username, email, password, description?}` | `201 {token, user}` | `400` campos em falta; `409` username já existe |
| `POST` | `/login` | `{username, password}` | `200 {token, user}` | `401` credenciais inválidas |
| `GET` | `/` | `?q=` (username, tag ou descrição) | `200 User[]` | — |
| `GET` | `/:id` | — | `200 User` | `404` |
| `PUT` | `/:id` | token; `{description?, interests?}` | `200 User` | `404`; `403` se não for o próprio |
| `POST` | `/:id/follow` | token | `200 {ok: true}` | `404` sem token ou alvo inexistente; `400` seguir-se a si próprio |
| `POST` | `/:id/unfollow` | token | `200 {ok: true}` | `404` |
| `GET` | `/:id/followers` | — | `200 string[]` (vazio se não existir) | — |
| `GET` | `/:id/following` | — | `200 string[]` | — |

**Falhas.** Não depende de outros serviços. Se estiver em baixo, o gateway devolve `503`; a
aplicação mostra a lista de utilizadores guardada e, sem rede, permite o login local das contas
de demonstração (secção 5.3).

### 3.5 `trails` (porta 8082)

**Responsabilidade.** Trilhos, pesquisa, “perto de mim”, adesão a trilhos e contagem de
visualizações.

**Modelo de dados** (`{ trails: Trail[] }`; 6 trilhos semente):

```ts
interface Waypoint { index: number; lat: number; lng: number; label: string }
interface Trail {
  id: string; creatorId: string; name: string; area: string;
  category: string;    // hiking | trail-running | cycling | mountaineering | family
  difficulty: string;  // easy | moderate | hard
  description: string; waypoints: Waypoint[];
  distanceKm: number;  // calculada no servidor (Haversine, 1 casa decimal)
  elevationGainM: number;
  permission: string;  // open | friends | broadcast (grupo do trilho)
  createdAt: string;
  stats: { views: number; likes: number; avgRating: number; ratingCount: number };
  joiners: string[];   // ids de quem se juntou (inclui o criador)
  coverUrl: string;    // URL ou data URL JPEG
}
```

| Método | Caminho | Entrada | Resposta | Erros |
|---|---|---|---|---|
| `GET` | `/` | `?q=&category=&area=&sort=date\|rating\|views\|likes&lat=&lng=&radius=` (raio predefinido 25 km, medido ao primeiro ponto) | `200 Trail[]` | — |
| `GET` | `/area/:name` | — | `200 Trail[]` | — |
| `GET` | `/lookup/:id` | — (uso interno) | `200 {id, name, creatorId, permission, joiners}` | `404` |
| `GET` | `/:id` | — | `200 Trail`; incrementa `views` e envia evento `view` | `404` |
| `POST` | `/` | token; `{name, area, category, waypoints (≥ 2), difficulty?, description?, permission?, elevationGainM?, coverUrl?}` | `201 Trail` | `401`; `400` campos em falta ou menos de 2 pontos |
| `PUT` | `/:id` | token do criador; `{name?, description?, waypoints?, permission?, coverUrl?}` | `200 Trail` (recalcula a distância) | `404`; `403` |
| `PATCH` | `/:id/stats` | cabeçalho `x-traillink-internal`; `{avgRating?, ratingCount?, likes?}` | `200 Trail` | `403` sem token interno; `404` |
| `POST` | `/:id/join` | token | `200 Trail` (acrescenta a `joiners`) | `404` sem token ou trilho inexistente |

**Valores predefinidos na criação:** `difficulty = moderate`, `permission = open`,
`joiners = [criador]`, estatísticas a zero.

**Falhas.** A criação envia `publish` ao `stats` e `new_trail` aos seguidores, e a adesão envia
`join` ao criador, sempre depois de gravar e sem bloquear a resposta (`void …`).

### 3.6 `posts` (porta 8083)

**Responsabilidade.** Momentos, comentários, avaliações de trilhos e momentos, opiniões, listas
de favoritos e partilha. Concentra as interações porque todas partilham o mesmo modelo de
avaliação e notificação.

**Modelo de dados** (`{ posts, comments, ratings, lists }`; 5 momentos, 4 comentários,
6 avaliações e 3 listas semente):

```ts
type Visibility = 'public' | 'followers' | 'group';
interface Post {
  id: string; trailId: string; authorId: string;
  type: string;            // story | photo | note
  imageUrl: string; caption: string; createdAt: string;
  stats: { views: number; likes: number }; visibility: Visibility;
}
interface Comment { id: string; postId: string; authorId: string; body: string; createdAt: string }
interface Rating {
  id: string; targetType: string;   // trail | post
  targetId: string; userId: string;
  stars: number;                    // 0..5 (0 = só gosto)
  liked: boolean; review: string; improvement: string; createdAt: string;
}
interface FavouriteList { id: string; ownerId: string; name: string; trailIds: string[] }
```

Existe no máximo uma avaliação por utilizador e alvo; uma nova avaliação substitui a anterior. O
agregado é `{avg, count, likes}`: média com 1 casa decimal das avaliações com estrelas > 0, número
dessas avaliações e número de gostos.

| Método | Caminho | Entrada | Resposta | Erros |
|---|---|---|---|---|
| `GET` | `/` | token opcional; `?trailId=&type=&sort=date\|likes\|views` | `200 Post[]` filtrados por `canView` | — |
| `POST` | `/` | token; `{trailId, type, imageUrl?, caption?, visibility?}` | `201 Post` | `401`; `400`; `403` visibilidade `group` sem ter aderido |
| `GET` | `/:id/comments` | token opcional | `200 Comment[]` | `404`; `403` se não puder ver o momento |
| `POST` | `/:id/comments` | token; `{body}` | `201 Comment` | `401`; `400`; `404`; `403` |
| `POST` | `/rate` | token; `{targetType, targetId, stars, liked, review?, improvement?}` | `200 {rating, aggregate}` | `401`; `400` alvo inválido; `404` momento inexistente |
| `POST` | `/:id/rate` | token; `{stars, liked, review, improvement}` | `200 {rating, aggregate}` | `401`; `404` |
| `GET` | `/rate/me` | token; `?targetType=&targetId=` | `200 {rating \| null}` | `401`; `400` |
| `GET` | `/reviews` | `?targetType=&targetId=` | `200 {avg, count, likes, reviews[]}` (mais recentes primeiro) | `400` |
| `GET` | `/rate` | `?targetType=&targetId=` | `200 {avg, count, likes}` | `400` |
| `POST` | `/share` | token; `{targetType, targetId, toUserId}` | `200 {ok, from, to, targetType, targetId}` | `401`; `400`; `404` momento inexistente |
| `POST` | `/:id/share` | token; `{toUserId}` | igual a `/share` | `401`; `400`; `404` |
| `GET` | `/lists` | `?ownerId=` | `200 FavouriteList[]` | — |
| `POST` | `/lists` | token; `{name, trailIds?}` | `201 FavouriteList` | `401`; `400` |
| `POST` | `/lists/:id/add` | token do dono; `{trailId}` | `200 FavouriteList` | `404`; `403` |

As estrelas são limitadas a 0–5 e os textos a 1200 carateres. Ao avaliar um trilho, o serviço
chama `PATCH /trails/:id/stats`; ao avaliar um momento, atualiza `post.stats.likes`. Para as
estatísticas do dono do conteúdo, quando as estrelas mudam é enviado o evento `rating` com
`stars` e `previousStars` (a reavaliação substitui o balde anterior do histograma), e quando o
gosto muda é enviado `like` ou `unlike`. O dono recebe a notificação `rating`, exceto quando
avalia o próprio conteúdo.

**Falhas.** `canView` consulta `users` e `trails` com cache de 30 s; se não responderem, momentos
`followers` e `group` ficam ocultos. A verificação de grupo na criação só rejeita quando consegue
confirmar que o autor não aderiu ao trilho.

### 3.7 `chat` (porta 8084)

**Responsabilidade.** Uma conversa por trilho, membros, mensagens e permissões.

**Modelo de dados** (`{ conversations: Conversation[] }`; 3 conversas semente):

```ts
interface Member { id: string; tag: string; role: 'creator' | 'member' }
interface Message { id: string; authorId: string; authorTag: string; body: string; createdAt: string }
interface Conversation {
  id: string; trailId: string; creatorId: string;
  permission: 'open' | 'friends' | 'broadcast';
  members: Member[]; messages: Message[];
}
```

| Método | Caminho | Entrada | Resposta | Erros |
|---|---|---|---|---|
| `GET` | `/` | token | `200 Conversation[]` de que é membro | `401` |
| `GET` | `/trail/:trailId` | token | `200 Conversation`; cria-a (permissão `open`) se não existir e acrescenta o utilizador como membro | `401`; `403` se não aderiu ao trilho |
| `POST` | `/:id/join` | token; `{tag}` | `200 Conversation` | `404` sem token ou conversa inexistente |
| `GET` | `/:id/messages` | — | `200 Message[]` | `404` |
| `POST` | `/:id/messages` | token de membro; `{body}` | `201 Message` | `404`; `403` não é membro; `403` modo anúncios; `400` |
| `POST` | `/:id/members` | token do criador; `{tag, userId?}` | `200 Conversation` | `404`; `403`; `400` |
| `DELETE` | `/:id/members/:memberId` | token do criador | `200 Conversation` | `404`; `403` |
| `PUT` | `/:id/permission` | token do criador; `{permission}` | `200 Conversation` (valores inválidos são ignorados) | `404`; `403` |

Cada mensagem gera a notificação `message` para os restantes membros, com o nome do trilho e os
primeiros 80 carateres.

**Falhas.** Se `trails` não responder, `GET /trail/:trailId` não consegue confirmar a adesão e
abre a conversa; se a conversa ainda não existir, o utilizador fica como criador.

### 3.8 `notifications` (porta 8085)

**Responsabilidade.** Feed de notificações por utilizador, alimentado pelos outros serviços.

```ts
interface Notification {
  id: string; userId: string;
  type: string;  // new_trail | new_post | join | message | share | rating | comment
  title: string; body: string; read: boolean; createdAt: string;
}
```

| Método | Caminho | Entrada | Resposta | Erros |
|---|---|---|---|---|
| `GET` | `/` | token | `200 Notification[]` do utilizador, mais recentes primeiro | `401` |
| `POST` | `/` | `{userId, type, title, body?}` (chamado pelos serviços) | `201 Notification` | `400` |
| `POST` | `/:id/read` | token do destinatário | `200 Notification` | `401`; `404`; `403` |

**Falhas.** Serviço folha: não chama outros serviços. Os emissores toleram a sua ausência.

### 3.9 `stats` (porta 8086)

**Responsabilidade.** Agregados por utilizador para o painel do perfil, alimentados por eventos.

```ts
interface UserStats {
  userId: string; publishedCount: number; totalViews: number;
  totalComments: number; totalLikes: number; avgRating: number;
  ratingHistogram: Record<string, number>;  // "1".."5" -> contagem
  activityByMonth: Record<string, number>;  // "AAAA-MM" -> contagem
}
```

| Método | Caminho | Entrada | Resposta | Erros |
|---|---|---|---|---|
| `GET` | `/users/:id` | — | `200 UserStats` (vazio se não existir) | — |
| `POST` | `/events` | `{userId, type, stars?}` | `200 UserStats` | `400` |

Efeito de cada evento: `publish` → `publishedCount + 1`; `view` → `totalViews + 1`; `comment` →
`totalComments + 1`; `like` → `totalLikes + 1`; `unlike` → `totalLikes − 1` (mínimo 0); `rating`
→ com `previousStars`, retira uma unidade ao balde anterior, soma o novo balde (1–5 estrelas) e
recalcula a média. Todos os eventos, exceto `unlike`, incrementam `activityByMonth` do mês
corrente. Os agregados semente das quatro contas de demonstração correspondem aos trilhos,
momentos, comentários e avaliações semente (por exemplo, `u_ana`: 4 publicações, 1214
visualizações, 126 gostos, média 4,5).

### 3.10 Autenticação, visibilidade e permissões

**Sessão.** O login e o registo devolvem `{token, user}`. O token tem a forma
`base64url(payload).base64url(HMAC-SHA256(payload))`, é assinado com `TOKEN_SECRET` (partilhado
pelos serviços, módulo `services/shared/auth.ts`) e expira ao fim de 30 dias. As palavras-passe
são guardadas com scrypt e sal. A aplicação guarda o token cifrado com uma chave do Android
Keystore (`SecureStrings`) e envia-o em todos os pedidos; uma resposta 401 fecha a sessão.

**Visibilidade dos momentos** — aplicada no servidor (`canView`) e repetida no cliente
(`Post.isVisibleTo`, em `domain/Visibility.kt`):

| Visibilidade | Visitante | Autor | Outros utilizadores |
|---|---|---|---|
| `public` (Pública) | vê | vê | veem |
| `followers` (Seguidores) | não vê | vê | só quem segue o autor |
| `group` (Só o grupo) | não vê | vê | só quem aderiu ao trilho; criar exige ter aderido |

**Permissões do grupo de conversa:**

| Permissão | Etiqueta na app | Quem publica mensagens | Gestão |
|---|---|---|---|
| `open` | Aberto | qualquer membro; qualquer pessoa pode aderir | só o criador adiciona/remove membros e muda a permissão |
| `friends` | Amigos | qualquer membro; só pode aderir quem o criador segue | idem |
| `broadcast` | Anúncios | só o membro com `role = creator` | idem |

O trilho (serviço `trails`) é a fonte de verdade da pertença: a conversa nasce com a permissão
escolhida ao criar o trilho e, quando o criador a muda no grupo, o `chat` atualiza o trilho.
Abrir o grupo ou ler mensagens exige ter aderido ao trilho; um trilho inexistente dá 404 e um
serviço em baixo dá 503 (nunca se cria um grupo “órfão”). Um membro removido fica bloqueado no
trilho e não volta a entrar sozinho, só se o criador o adicionar de novo. A `@tag` de cada membro
vem sempre do token assinado, nunca do corpo do pedido. Aderir ao trilho na aplicação também
junta o utilizador à conversa (`joinTrailRemote`). No cliente, `ChatUiState.canPost` aplica a
mesma regra para esconder a caixa de escrita.

**Outras regras de dono:** só o próprio edita o perfil; só o criador edita um trilho; só o dono
acrescenta trilhos a uma lista; só o destinatário marca uma notificação como lida.

**Endpoints internos.** Criar notificações (`POST /notifications`), registar eventos de
estatísticas (`POST /stats/events`) e os `PATCH`/`POST` internos de `trails` (estatísticas,
permissão, membros) exigem o cabeçalho `x-traillink-internal` com `INTERNAL_TOKEN`. O gateway
remove esse cabeçalho de todos os pedidos públicos e o Docker Compose só publica a porta do
gateway, por isso estes endpoints só são alcançáveis entre serviços.

## 4. Arquitetura da aplicação Android

### 4.1 Stack tecnológica

Versões lidas de `gradle/libs.versions.toml`, `app/build.gradle.kts` e
`gradle/wrapper/gradle-wrapper.properties`:

| Componente | Versão / valor |
|---|---|
| Gradle / Android Gradle Plugin | 9.9.4 / 9.4.1 |
| Kotlin / KSP | 2.5.0 / 2.3.15 |
| `compileSdk` / `targetSdk` / `minSdk` | 37 (minor 2) / 37 / 26 |
| Compatibilidade Java | 11 (`sourceCompatibility`, `jvmTarget`) |
| Jetpack Compose BOM | 2026.12.00 (UI, Foundation, Material 3, ícones estendidos) |
| Activity Compose / Lifecycle / Navigation Compose | 1.13.0 / 2.11.1 / 2.10.2 |
| Room / DataStore Preferences / WorkManager | 2.8.5 / 1.3.0 / 2.12.0 |
| kotlinx.serialization JSON / Coroutines | 1.13.0 / 1.11.0 |
| Retrofit / OkHttp (+ logging) | 3.0.0 / 5.5.1 |
| Coil Compose / osmdroid / ExifInterface / Core KTX | 2.7.0 / 6.1.20 / 1.4.2 / 1.19.1 |
| Testes | JUnit 4.13.2, Robolectric 4.18.1, AndroidX Test Core 1.7.0, Room Testing, Coroutines Test |

Identificadores: `pt.traillink.app` (release) e `pt.traillink.app.debug` (debug), versão
`2.0.0`. O `BuildConfig.DEFAULT_API_BASE` é `http://10.0.2.2:8080/`. O esquema Room é exportado
para `app/schemas/`. As saídas de compilação ficam fora da pasta do projeto
(`~/Library/Caches/TrailLinkBuild` no macOS, `~/.cache/traillink-build` em Linux, ou
`-Ptraillink.buildDir=…`) para evitar cópias de conflito criadas pelo iCloud.

### 4.2 Estrutura de pacotes

```
pt.traillink.app
├── MainActivity, TrailLinkApplication
├── data/
│   ├── hardware/       ImageStore, LocationTracker, RouteRecorder, RouteRecordingService
│   ├── local/          TrailLinkDatabase, LocalEntities, LocalDaos, CacheEntry, CacheStore,
│   │                   AppPreferences, SeedProvider
│   ├── notifications/  NotificationSyncWorker, TrailNotifier
│   ├── remote/         TrailLinkApi, ApiClient, ApiErrors, NetworkMonitor
│   ├── repository/     TrailLinkRepository, RepoResults (LoadResult, ActionResult)
│   └── sync/           OutboxOperation, OutboxProcessor, OutboxSyncWorker, RoomOutboxStore, IdRemapper
├── di/                 AppContainer
├── domain/             model/Models.kt, GeoUtils, RouteFilter, TrailQueryEngine, Visibility
├── ui/                 auth, chat, components, createpost, createtrail, explore, favourites, feed,
│                       groups, notifications, postdetail, profile, settings, shell, theme, traildetail
└── util/               Formatters
```

- **`domain`** — Kotlin puro, sem dependências Android: modelos `@Serializable` partilhados pela
  rede, pelo Room e pela UI, e regras testáveis (distâncias, filtro de GPS, pesquisa, visibilidade).
- **`data`** — fontes de dados e hardware. Só o repositório é visível para os ViewModels (os
  componentes de hardware são passados diretamente aos ecrãs que os usam).
- **`ui`** — um pacote por módulo funcional, cada um com ecrã(s) e ViewModel.

### 4.3 Contentor de dependências

O `AppContainer` (criado em `TrailLinkApplication.onCreate`) constrói uma única vez:
`Json` configurado (`ignoreUnknownKeys`, `coerceInputValues`, …), a base de dados Room (migração 2 → 3; a versão 1 é recriada), `SeedProvider`, `CacheStore`, `OutboxProcessor` com
`RoomOutboxStore`, `AppPreferences`, `NetworkMonitor`, `ApiClient`, `TrailLinkRepository`,
`ImageStore`, `LocationTracker`, `RouteRecordingController` e `TrailNotifier`, além de um
`CoroutineScope` da aplicação (`SupervisorJob + Dispatchers.IO`).

No arranque, o contentor subscreve `NetworkMonitor.reconnections` para agendar o reenvio da
outbox e agenda-o também se a fila não estiver vazia. A aplicação cria o canal de notificações,
agenda o `NotificationSyncWorker` e chama `ensureSeeded()` para que o primeiro ecrã tenha dados.
A injeção é manual: para um projeto desta dimensão é mais legível do que um *framework* e mantém
a construção num único sítio. Cada ViewModel é criado por uma *factory* (`viewModelFactory {
initializer { … } }`) que recebe as dependências.

### 4.4 Fluxo de estado MVVM

![Fluxo MVVM](img/mvvm.svg)

*Figura 2 — Fluxo MVVM: o ecrã emite eventos, o ViewModel expõe um `StateFlow` imutável e o repositório decide entre Room, rede e outbox.*

1. O ecrã obtém o ViewModel com `viewModel(factory = …)` e observa `state` com
   `collectAsStateWithLifecycle()`.
2. Cada interação chama um método do ViewModel (`setQuery`, `toggleFollow`, `rate`, …).
3. O ViewModel lança uma corrotina em `viewModelScope`, chama funções `suspend` do repositório e
   atualiza o estado com `_state.update { it.copy(…) }`.
4. O repositório devolve `LoadResult.Success(data, fromCache)` / `LoadResult.Error(message)` para
   leituras e `ActionResult.Ok` / `ActionResult.Error` para escritas.
5. Mensagens pontuais (`message`) são mostradas num *snackbar* global (`LocalNotify`) e
   consumidas com `consumeMessage()`.

Regras de apresentação que merecem teste vivem como propriedades calculadas do `UiState`
(`ExploreUiState.forYou`, `FeedUiState.visiblePosts`, `ProfileUiState.totalViews`,
`ChatUiState.canPost`, …), o que permite testá-las sem Android.

### 4.5 Repositório

O `TrailLinkRepository` concentra três estratégias:

| Estratégia | Usada em | Comportamento |
|---|---|---|
| `loadFromCacheOrRemote` | todas as leituras | Sem rede: devolve o Room (`fromCache = true`) ou erro se não houver dados. Com rede: pede ao servidor, guarda no Room e devolve; se falhar, recorre ao Room. Objetos com id local (`local_*`) são lidos só do Room. |
| `offlineCapable` | criar trilho, aderir a trilho, criar momento, comentar, enviar mensagem, avaliar/gostar, seguir/deixar de seguir, marcar notificação, criar lista, adicionar à lista | Online: executa no servidor. Sem rede ou com falha retentável: aplica a alteração no Room e enfileira a operação. Erros `4xx` são mostrados ao utilizador. |
| `action` | registo, editar perfil, partilhar, entrar numa conversa, adicionar/remover membro, mudar permissão | Exige rede; sem rede devolve “Estás sem ligação. Podes preparar o conteúdo, mas publicar precisa de rede.” |

O login tenta o servidor e, sem rede ou com `IOException`, faz login local com as contas da
semente (`localLogin`), gerando um token com a mesma forma do servidor.

### 4.6 Módulos funcionais

| Módulo | Ecrãs (rota) | ViewModel | Chamadas ao repositório |
|---|---|---|---|
| Explorar | `ExploreScreen` (`explore`) | `ExploreViewModel` | `getTrails(TrailQuery)`, `getUsers()`, `follow()` |
| Momentos | `FeedScreen` (`feed`) | `FeedViewModel` | `getVisiblePosts()`, `getUsers()`, `getAllTrails()`, `rate()` |
| Criar | `CreateHubScreen` (`create`), `CreateTrailScreen` (`create-trail`), `CreatePostScreen` (`create-post?trailId=`) | — / `CreateTrailViewModel` / `CreatePostViewModel` | `createTrail()`, `getAllTrails()`, `createPost()` |
| Detalhe do trilho | `TrailDetailScreen` (`trail/{trailId}`) | `TrailDetailViewModel` | `getTrail()`, `getUsers()`, `getReviews()`, `getMyRating()`, `getPosts(trailId)`, `getUser()`, `joinTrail()`, `rate()` |
| Detalhe do momento | `PostDetailScreen` (`post/{postId}`) | `PostDetailViewModel` | `getPost()`, `getComments()`, `getUsers()`, `getAllTrails()`, `getMyRating()`, `rate()`, `addComment()` |
| Grupos / Chat | `GroupsScreen` (`groups`), `ChatScreen` (`chat/{trailId}`) | `GroupsViewModel`, `ChatViewModel` | `getConversations()`, `getConversation()`, `sendMessage()`, `joinConversation()`, `addMember()`, `removeMember()`, `setConversationPermission()` |
| Perfil / Estatísticas | `ProfileScreen` (`profile`, `person/{userId}`), `FavouritesScreen` (`favourites/{ownerId}/{listId}`) | `ProfileViewModel`, `FavouritesViewModel` | `getUser()`, `getStats()`, `getAllTrails()`, `getUserPosts()`, `getLists()`, `follow()`, `updateProfile()` |
| Partilha e listas | `ShareSheet`, `SaveToListDialog` (componentes) | `ShareViewModel`, `SaveToListViewModel` | `getUsers()`, `share()`, `getLists()`, `addToList()`, `createList()` |
| Notificações | `NotificationsScreen` (`notifications`) | `NotificationsViewModel` | `getNotifications()`, `markNotificationRead()` |
| Definições | `SettingsScreen` (`settings`) | `SettingsViewModel` | `updateApiBase()`, `setNotificationsEnabled()`, `clearOfflineCacheAndReseed()`, `syncPendingOperations()`, `logout()` |
| Autenticação | `AuthScreen` (`auth`) | `AuthViewModel` | `login()`, `register()` |

**Explorar.** O estado guarda consulta, categoria, ordenação, “perto de mim”, localização e modo
(Trilhos/Pessoas). A pesquisa por texto espera 320 ms antes de pedir (`delay` com cancelamento do
pedido anterior). “Perto de mim” pede a permissão de localização, obtém a posição com
`LocationTracker.currentLocation()` e filtra os trilhos cujo primeiro ponto está a menos de 80 km.
A secção **“Para ti”** (`forYou`) só aparece com sessão iniciada e sem pesquisa, filtro ou “perto
de mim”: cada trilho recebe `0,4 × avgRating/5`, mais `0,8` se a categoria corresponder a um
interesse do utilizador e `0,65` se o criador for seguido; mostram-se os 5 primeiros. O modo
Pessoas filtra os utilizadores por username, `@tag` e descrição e permite seguir.

**Momentos.** Três modos: *Tudo* (todos os momentos visíveis, por data), *Seguindo* (autores
seguidos e o próprio) e *Para ti*, em que cada momento soma `2,0` (autor seguido), `1,7` (próprio),
`1,2` (trilho a que aderiu), `0,8` (categoria de interesse) e `likes/1000`, com desempate por
data; para visitantes o modo *Para ti* mostra os públicos por data. O gosto é uma avaliação com
0 estrelas e `liked = true`.

**Criar.** O hub mostra os dois tipos de publicação e dicas. `CreateTrailViewModel` valida nome,
zona e pelo menos 2 pontos; os pontos tocados no mapa são rejeitados se estiverem a menos de 10 m
do anterior e o percurso tem no máximo 250 pontos; cada ponto é renomeado (“Início”, “Ponto n”,
“Fim”). A gravação GPS é delegada no `RouteRecordingController` (secção 6.3) e o ViewModel observa
o seu estado; sair do ecrã não pára a gravação. `CreatePostViewModel` pré-seleciona um trilho a que
o utilizador aderiu, exige foto para *Story*/*Foto* e texto para *Nota* (máx. 700 carateres) e só
permite a visibilidade *Só o grupo* a membros do trilho.

**Detalhe do trilho.** Carrega em paralelo utilizadores, opiniões, a avaliação do próprio,
momentos do trilho e criador. A avaliação é feita numa folha com estrelas, “Gostei deste trilho”,
“A tua opinião” e “O que podia ser melhor?”. Aderir ao trilho junta o utilizador à conversa. Todas
as ações de escrita pedem sessão a visitantes.

**Grupos e Chat.** `GroupsViewModel` ordena as conversas pela mensagem mais recente. O
`ChatScreen` atualiza a conversa a cada 7 s, mostra um botão para entrar quando o utilizador não é
membro e, para o criador, um painel com a permissão, a adição por `@tag` (validada com
`GET /api/users?q=`) e a remoção de membros.

**Perfil.** Carrega o perfil e, em paralelo, estatísticas, trilhos, momentos visíveis e listas. O
painel usa os agregados do serviço `stats`; quando estes estão a zero, recorre à soma dos
conteúdos publicados (`ProfileUiState.publishedCount`, `totalViews`, `totalLikes`,
`ratingAverage`). Mostra quatro indicadores, a classificação média, um histograma de 1 a 5
estrelas e um gráfico de atividade por mês. O próprio utilizador edita a descrição e os
interesses (separados por vírgula, ponto e vírgula ou mudança de linha).

**Notificações.** Lista as notificações do utilizador, marca como lida ao tocar e tem “marcar
todas”. O contador do sino é atualizado ao mudar de ecrã e a cada 60 s.

**Definições.** Valida e guarda o endereço da API (com botão “Predefinição”), ativa as
notificações (pedindo `POST_NOTIFICATIONS` no Android 13+), mostra o número de alterações por
enviar com “Sincronizar agora”, “Restaurar cache offline” (que mantém a sessão, o servidor e a
outbox) e “Terminar sessão”.

**Autenticação.** Alterna entre entrar e criar conta, mostra/esconde a palavra-passe, tem botões
que preenchem as contas `ana_trails` e `joao_outdoor` e a opção de continuar como visitante.

## 5. Modelo de dados do cliente e sincronização offline

### 5.1 Modelos de domínio

Os modelos de `domain/model/Models.kt` são `@Serializable` e são usados sem conversão pela API
(Retrofit), pelo Room (coluna `payload`) e pela UI.

| Modelo | Campos principais |
|---|---|
| `User` | `id`, `username`, `tag`, `email?`, `password?`, `description`, `avatarUrl?`, `interests`, `followers`, `following`, `createdAt` |
| `Trail` | `id`, `creatorId`, `name`, `area`, `category`, `difficulty`, `description`, `waypoints`, `distanceKm`, `elevationGainM`, `permission`, `createdAt`, `stats: TrailStats`, `joiners`, `coverUrl` |
| `Waypoint` / `TrailStats` | `index`, `lat`, `lng`, `label` / `views`, `likes`, `avgRating`, `ratingCount` |
| `Post` / `PostStats` | `id`, `trailId`, `authorId`, `type`, `imageUrl`, `caption`, `createdAt`, `stats`, `visibility` / `views`, `likes` |
| `Comment` | `id`, `postId`, `authorId`, `body`, `createdAt` |
| `Rating`, `Aggregate`, `RateResponse`, `ReviewSummary` | avaliação, agregado `{avg, count, likes}` e resumo com a lista de opiniões |
| `FavouriteList` | `id`, `ownerId`, `name`, `trailIds` |
| `Conversation`, `Member`, `Message` | conversa do trilho, membros com `role`, mensagens |
| `AppNotification` / `UserStats` | notificação / agregados do painel |
| `SeedBundle` | conteúdo de `seed.json` |
| `TrailQuery` (não serializado) | `q`, `category`, `area`, `sort`, `lat`, `lng`, `radiusKm` |

| Enumeração | Valores (etiqueta → valor JSON) |
|---|---|
| `Category` | Caminhada `hiking`, Trail running `trail-running`, Ciclismo `cycling`, Montanhismo `mountaineering`, Família `family` |
| `Difficulty` | Fácil `easy`, Moderado `moderate`, Difícil `hard` |
| `Permission` | Aberto `open`, Amigos `friends`, Anúncios `broadcast` |
| `PostType` | Story `story`, Foto `photo`, Nota `note` |
| `Visibility` | Pública `public`, Seguidores `followers`, Só o grupo `group` |
| `SortOption` | Recentes `date`, Melhor avaliados `rating`, Mais vistos `views`, Mais gostados `likes` |
| `TargetType` | `trail`, `post` |

### 5.2 Base de dados Room

![Modelo de dados local](img/modelo-room.svg)

*Figura 3 — Tabelas da base de dados `traillink_cache.db` (versão 3; `pending_operations` ganhou a coluna `userId`).*

Cada tabela de conteúdo guarda as colunas que são consultadas, filtradas ou remapeadas (ids,
chaves de relação, datas, `read`, `pending`) e o objeto completo em JSON na coluna `payload`.
Assim, o modelo de domínio continua a ser a única definição dos dados e um campo novo vindo de um
serviço não obriga a migrar o esquema. As relações são lógicas, através de colunas indexadas, sem
chaves estrangeiras declaradas.

| Tabela | Chave | Índices | Notas |
|---|---|---|---|
| `users` | `id` | — | `username`, `payload`, `updatedAt` |
| `trails` | `id` | `creatorId` | `pending` marca trilhos criados offline |
| `posts` | `id` | `trailId`, `authorId` | `pending` |
| `comments` | `id` | `postId` | `pending` |
| `conversations` | `id` | `trailId` | `payload` sem as mensagens |
| `messages` | `id` | `conversationId` | `pending` |
| `notifications` | `id` | `userId` | `read` |
| `cache_entries` | `key` | — | documentos lidos inteiros: `reviews:*`, `myrating:*`, `lists:*`, `stats:*`, `meta:seeded` |
| `pending_operations` | `id` (autoincremento) | — | outbox: `type`, `payload`, `localId`, `createdAt`, `attempts`, `lastError`, `userId` (utilizador que fez a alteração; só as operações dele são reenviadas) |
| `id_mappings` | `localId` | — | id local → id do servidor |

Os DAO (`UserDao`, `TrailDao`, `PostDao`, `CommentDao`, `ConversationDao`, `NotificationDao`,
`OutboxDao`, `CacheDao`) seguem duas regras: uma atualização vinda do servidor apaga apenas linhas
sincronizadas (`DELETE … WHERE pending = 0 AND id NOT IN (:keep)`) e nunca as criadas offline; e
existem consultas de remapeamento (`remapTrail`, `remapPost`, `reassignMessages`, `remapId`) que
trocam o id local pelo do servidor dentro das colunas e do JSON.

**Semente.** `app/src/main/assets/seed.json` contém 4 utilizadores, 6 trilhos, 5 momentos,
4 comentários, 6 avaliações, 3 listas, 3 conversas, 5 notificações e 4 registos de estatísticas
(os mesmos dados semente do backend). `CacheStore.seedIfNeeded()` insere-a numa transação na
primeira execução, calcula os resumos de opiniões e grava `meta:seeded`. “Restaurar cache offline”
apaga o conteúdo sincronizado e volta a semear, preservando a outbox e as linhas pendentes.

### 5.3 Arquitetura offline-first

![Escrita offline e reenvio](img/sincronizacao.svg)

*Figura 4 — Escrita offline (`offlineCapable`) e reenvio da outbox (`OutboxProcessor.flush`).*

**Operações em fila.** `OutboxOperation` é uma classe selada serializada com `kotlinx`:

| Operação (`type`) | Dados | Cria id local |
|---|---|---|
| `create_trail` | `localId`, `CreateTrailRequest` | sim (`local_trail_…`) e um grupo local `local_conversation_…` |
| `join_trail` | `trailId`, `tag` | não |
| `create_post` | `localId`, `CreatePostRequest` | sim (`local_post_…`) |
| `add_comment` | `localId`, `postId`, `body` | sim (`local_comment_…`) |
| `send_message` | `localId`, `conversationId`, `body` | sim (`local_message_…`) |
| `rate` | `RateRequest` | não |
| `follow` | `targetId`, `unfollow` | não |
| `mark_notification_read` | `notificationId` | não |
| `create_list` | `localId`, `CreateListRequest` | sim (`local_list_…`) |
| `add_to_list` | `listId`, `trailId` | não |

**Ids locais e `IdRemapper`.** Os objetos criados offline recebem `local_<tipo>_<12 hex>`.
Operações posteriores podem referi-los (um comentário a um momento ainda local, um momento num
trilho ainda local). Antes de enviar cada operação, `IdRemapper.rewrite` substitui no JSON apenas
valores de *string* completos (`"local_trail_…"`) pelos ids reais guardados em `id_mappings`, para
não tocar em ids que sejam prefixo de outros nem em texto livre. `CacheStore.resolveId` permite que
ecrãs que ainda tenham o id local abram o objeto já sincronizado.

**Processamento.** `OutboxProcessor.flush` corre sob um `Mutex` e lê sempre a cabeça da fila, pelo
que também envia operações acrescentadas durante o reenvio:

- **sucesso** — se a operação criou um objeto, `onCreated` grava o mapeamento e chama
  `CacheStore.remapId`, que apaga a linha temporária e atualiza referências (momentos do trilho,
  conversa, comentários, documentos chave/valor);
- **falha retentável** (`IOException`, HTTP 5xx, 408, 429) — regista a tentativa, pára e devolve
  `interrupted = true`; o `OutboxSyncWorker` devolve `Result.retry()`;
- **rejeição** (outros erros HTTP, normalmente 4xx) — `onRejected` remove a linha otimista
  (`discardLocal`) e a operação sai da fila para não bloquear as seguintes.

**`NetworkMonitor`.** Regista um `NetworkCallback` por omissão e expõe `isOnline: StateFlow` (rede
com capacidade `INTERNET`) e `reconnections`, que emite a cada transição de offline para online.

**Reenvio.** `OutboxSyncWorker.enqueue` cria um `OneTimeWorkRequest` único (`KEEP`) com restrição
`NetworkType.CONNECTED` e *backoff* exponencial de 30 s. É agendado depois de cada operação
enfileirada, a cada reconexão e no arranque se a fila não estiver vazia; o
`NotificationSyncWorker` e o botão “Sincronizar agora” chamam `syncPendingOperations()`
diretamente.

**Proteção contra atualizações.** Se uma lista de utilizadores ou de notificações chegar do
servidor antes de a fila ser enviada, `reapplyQueuedLocalEffects()` volta a aplicar os *follows* e
as marcações de lida pendentes. `mergeRemoteLists` mantém listas criadas offline e trilhos
acrescentados offline a listas existentes.

**Ações offline vs. online:**

| Disponível offline (aplicada localmente e enviada depois) | Requer ligação |
|---|---|
| Ver trilhos, momentos, perfis, grupos, notificações, opiniões, listas e estatísticas guardados | Registar conta |
| Pesquisar e ordenar trilhos (`TrailQueryEngine`) e pesquisar pessoas | Editar perfil |
| Criar trilho (com grupo local) e aderir a trilho guardado | Partilhar conteúdo |
| Publicar momento, comentar, avaliar e gostar | Entrar numa conversa pelo botão do chat |
| Enviar mensagem numa conversa guardada | Adicionar/remover membros e mudar permissões |
| Seguir/deixar de seguir; marcar notificações como lidas | Login de contas que não estão na semente |
| Criar listas e adicionar trilhos | — |
| Login das contas de demonstração (secção 7.5) | — |

## 6. Interface, hardware móvel e permissões

### 6.1 Navegação e ecrãs

![Navegação](img/navegacao.svg)

*Figura 5 — Grafo de navegação: separadores, ecrãs empilhados e regras para visitantes.*

`TrailLinkApp` define um `NavHost` com início em `explore` e uma `NavigationBar` com cinco
separadores (Explorar, Momentos, Criar, Grupos, Perfil) que guardam e restauram o estado
(`saveState`/`restoreState`). Os ecrãs de detalhe escondem a barra. A `MainActivity` (modo
`singleTop`, *edge-to-edge*) lê o *extra* `destination` em `onCreate` e `onNewIntent` para abrir
as notificações ou o formulário de trilho quando o utilizador toca numa notificação do sistema.

**Visitante vs. utilizador autenticado.** O visitante explora e pesquisa trilhos e pessoas, vê
perfis, opiniões e momentos públicos. Aderir, avaliar, gostar, comentar, partilhar, guardar,
publicar, seguir e abrir grupos chamam `onRequireAuth()`, que abre `auth`; depois de entrar, o
ecrã anterior é retomado. Grupos, Criar e Perfil mostram um convite para entrar.

**Desenho.** Material 3 com paleta própria clara e escura (`values-night`, `isSystemInDarkTheme`),
componentes partilhados em `ui/components` (`TrailCard`, `PostCard`, `TrailMap`, `Avatar`,
`TrailImage`, `OfflineNotice`, `ShareSheet`, `SaveToListDialog`) e uma barra superior com o sino
de notificações e o acesso às Definições. As imagens remotas são carregadas com Coil; as *data
URLs* são descodificadas em `Dispatchers.IO`.

### 6.2 Mapa OpenStreetMap

`TrailMap` integra um `MapView` da osmdroid num `AndroidView`, com mosaicos `MAPNIK` escalados ao
DPI e ligação ao ciclo de vida (`onResume`/`onPause`/`onDetach`). Desenha uma `Polyline` verde com
os pontos ordenados, um marcador por ponto (Início, Ponto n, Fim) e, opcionalmente, a posição do
utilizador; ajusta o enquadramento aos pontos só depois do primeiro *layout* (evita um ciclo
infinito da osmdroid com a vista a 0×0). Em modo edição, um `MapEventsOverlay` converte toques em
pontos. O centro inicial é Portugal continental (39,69; −8,13).

### 6.3 GPS e gravação em segundo plano

![Gravação GPS](img/gps.svg)

*Figura 6 — Cadeia de gravação de percurso por GPS.*

- **`LocationTracker.currentLocation()`** — usa a última posição conhecida (GPS ou rede, a mais
  recente); se não existir, pede uma posição única (`getCurrentLocation` no Android 11+ ou
  `requestSingleUpdate`).
- **`locationUpdates()`** — `callbackFlow` com pedidos a cada 3 s / 6 m, só do fornecedor GPS
  quando ativo (rede apenas se o GPS estiver desligado), descartando posições com precisão pior do
  que 120 m.
- **`RouteFilter`** — regras partilhadas pelo ecrã e pelo serviço: precisão ≤ 120 m; salto
  superior a 1 km entre posições consecutivas é rejeitado; passo inferior a 12 m só move o
  marcador; caso contrário, acrescenta um ponto.
- **`RouteRecorder.shared`** — estado do processo (`active`, `points`, `currentLocation`, `error`,
  `startedAt`) num `StateFlow`; sobrevive à recriação do ecrã.
- **`RouteRecordingService`** — serviço em primeiro plano declarado com
  `foregroundServiceType="location"`, iniciado com `ServiceCompat.startForeground(…,
  FOREGROUND_SERVICE_TYPE_LOCATION)`. Mostra a notificação silenciosa “A gravar percurso — N pontos
  · X km” (canal `traillink_route_recording`, importância baixa) com a ação **Parar**; tocar nela
  reabre `create-trail`. Se não conseguir arrancar ou se o fluxo terminar por falta de permissão,
  regista o erro em `RouteRecorder` e o ecrã mostra-o.

### 6.4 Câmara, galeria e processamento de imagem

- **Câmara:** `ActivityResultContracts.TakePicture` grava num ficheiro em
  `cacheDir/trail_images/` exposto por `FileProvider` (`${applicationId}.fileprovider`). A
  permissão `CAMERA` é pedida só quando necessária.
- **Galeria:** Photo Picker (`PickVisualMedia.ImageOnly`), que não precisa de permissão; o ficheiro
  é copiado para a mesma pasta.
- **Processamento (`ImageStore.fileToDataUrl`):** lê as dimensões sem descodificar, reduz por
  potências de 2 até o lado maior ficar ≤ 1600 px, roda segundo a orientação EXIF (90°, 180°, 270°),
  comprime em JPEG a 82 % e devolve `data:image/jpeg;base64,…`. O ficheiro temporário é apagado
  logo a seguir.

### 6.5 Notificações locais

- **No ecrã:** `NotificationsScreen` e o contador do sino (atualizado a cada 60 s com sessão).
- **Em segundo plano:** `NotificationSyncWorker` é um trabalho periódico de 15 min com restrição de
  rede. Com sessão, envia primeiro a outbox; se as notificações estiverem ativas e o sistema o
  permitir (`TrailNotifier.canNotify()`), obtém as notificações, escolhe as não lidas ainda não
  mostradas, apresenta no máximo as 5 mais recentes e guarda os ids de todas no DataStore para não
  as repetir.
- **`TrailNotifier`:** canal `traillink_activity` (importância por omissão), estilo `BigText`,
  categoria social; tocar abre a aplicação no ecrã de notificações.

### 6.6 Permissões, sensores e privacidade

O manifesto declara oito permissões. Nenhuma permissão perigosa é pedida no arranque: cada uma é
pedida no momento em que a função é usada e, se já tiver sido concedida, a função corre de
imediato.

| Permissão | Tipo | Onde é pedida | Se for negada |
|---|---|---|---|
| `INTERNET`, `ACCESS_NETWORK_STATE` | normal | instalação | — (sem rede, a aplicação usa o Room e a outbox) |
| `ACCESS_FINE_LOCATION` / `ACCESS_COARSE_LOCATION` | runtime (pedidas em conjunto) | «Perto de mim» (Explorar); «Ponto GPS», «Onde estou» e «Gravar» (Criar trilho) | Explorar mostra “Sem permissão de localização não consigo mostrar trilhos perto de ti.” e não ativa o filtro; em Criar trilho o percurso pode ser marcado tocando no mapa. Basta a localização aproximada para as funções ficarem disponíveis. |
| `CAMERA` | runtime | ao tocar em «Câmara» em Criar trilho (capa) ou Criar momento | “Sem permissão de câmara. Podes usar a galeria.” — a galeria continua disponível pelo Photo Picker. |
| `POST_NOTIFICATIONS` (Android 13+) | runtime | ao ligar o interruptor de notificações nas Definições | O interruptor fica desligado e surge “Sem permissão de notificações. Podes ativá-la nas definições do sistema.”; as notificações continuam visíveis no ecrã de notificações da aplicação. |
| `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_LOCATION` | normal | instalação; usadas ao tocar em «Gravar» | Sem permissão de localização o serviço não arranca e o ecrã mostra o erro. |

**Hardware utilizado.** A localização vem do `LocationManager` do sistema (fornecedores GPS e
rede), sem o *Fused Location Provider* dos serviços Google Play; a câmara é usada através do
contrato `TakePicture`; o estado da ligação vem do `ConnectivityManager`. O código não usa
`SensorManager`: não há leitura de acelerómetro, giroscópio, bússola, barómetro ou contador de
passos, e o desnível de um trilho é introduzido pelo utilizador. `android.hardware.location.gps`
e `android.hardware.camera` são declarados com `required="false"`, pelo que a aplicação instala em
dispositivos sem estes componentes.

**Privacidade desde a conceção.**

- *Sem localização em segundo plano:* não é declarada `ACCESS_BACKGROUND_LOCATION`. A única recolha
  contínua é a do serviço em primeiro plano, iniciado pelo utilizador com «Gravar» e interrompido
  com «Parar» (na notificação ou no ecrã).
- *Sem permissões de armazenamento:* não são declaradas `READ_EXTERNAL_STORAGE`,
  `WRITE_EXTERNAL_STORAGE` nem `READ_MEDIA_IMAGES`; o Photo Picker devolve só a imagem escolhida,
  que é copiada para a cache da aplicação.
- *Degradação por função:* recusar uma permissão afeta apenas a função correspondente — sem câmara
  usa-se a galeria, sem localização o trilho é desenhado no mapa e a exploração continua sem o
  filtro de proximidade, sem notificações do sistema a atividade continua no ecrã da aplicação.

### 6.7 Fluxos principais

1. **Criar e gravar um trilho.** Em *Criar → Novo trilho* o utilizador toca no mapa para marcar o
   início, pontos intermédios e o fim, acrescenta a posição atual com «Ponto GPS» ou carrega em
   «Gravar». A distância é calculada em tempo real (`GeoUtils.pathDistanceKm`). Ao publicar, o
   serviço `trails` grava o trilho, recalcula a distância e notifica os seguidores; o ecrã abre o
   detalhe do novo trilho.
2. **Grupo e permissões.** Aderir a um trilho junta o utilizador a `joiners` e à conversa do
   trilho. O criador, no chat, adiciona membros por `@tag`, remove membros e muda a permissão
   (Aberto, Amigos, Anúncios); o serviço `chat` valida o criador nestas operações e cada mensagem
   contra a permissão, e a aplicação desativa a caixa de escrita quando o utilizador não pode
   publicar.
3. **Momento com visibilidade.** Em *Criar → Novo momento* escolhem-se o trilho, o tipo, a imagem
   (câmara ou galeria), a legenda e a visibilidade. O `posts` guarda o momento e só o devolve a quem
   o pode ver; o feed aplica a mesma regra com os seguidos e os trilhos a que o utilizador aderiu.
4. **Avaliação e sugestão de melhoria.** No detalhe do trilho o utilizador escolhe 0–5 estrelas,
   gosto, opinião e “o que podia ser melhor”. O `posts` substitui a avaliação anterior do mesmo
   utilizador, recalcula o agregado, atualiza o trilho e as estatísticas do criador e notifica-o.
5. **Sem rede ou com um serviço em baixo.** O ecrã mostra de imediato o conteúdo do Room e tenta
   atualizá-lo pelo gateway; se falhar, mantém o conteúdo guardado com o aviso “Modo offline”. As
   escritas suportadas ficam na outbox e são enviadas quando a ligação volta; as restantes mostram
   uma mensagem em vez de ficarem à espera.

## 7. Testes, verificação e execução

### 7.1 Testes unitários da aplicação

Existem **67 testes em 13 classes** em `app/src/test/java/pt/traillink/app/`: **66 testes unitários
em 12 classes**, que correm sempre, e **1 teste de contrato** (`BackendContractTest`), opcional,
que só corre quando a variável de ambiente `TRAILLINK_BACKEND_URL` aponta para um *gateway* em
execução. Os testes de Room correm com Robolectric (`@Config(sdk = [35])`) e uma base de dados em
memória; os restantes são JUnit puro com `kotlinx-coroutines-test`.

| Classe | Testes | O que valida |
|---|---|---|
| `domain/GeoUtilsTest` | 6 | Haversine Lisboa–Porto, distância nula, soma de segmentos com arredondamento, menos de 2 pontos, distância ao início, sem pontos. |
| `domain/VisibilityTest` | 5 | Visitante só vê públicos; autor vê sempre; seguidores; grupo; público para qualquer sessão. |
| `domain/TrailQueryEngineTest` | 6 | Texto em nome/zona/descrição sem distinção de maiúsculas; categoria + zona; raio; ordenação por data, avaliação, visualizações e gostos; consulta vazia. |
| `domain/RouteFilterTest` | 6 | Primeiro ponto; salto > 1 km rejeitado; passo < 12 m só move o marcador; salto longo aceite quando houve tempo para o percorrer; reancoragem após várias posições distantes seguidas; limite de precisão de 120 m. |
| `data/hardware/RouteRecorderTest` | 4 | Percurso ruidoso filtrado; gravação que não bloqueia após uma longa perda de sinal; pontos desenhados à mão, longe, não bloqueiam o GPS; pontos iniciais mantidos e posições ignoradas depois de parar. |
| `ui/explore/ExploreUiStateTest` | 4 | “Para ti” vazio para visitantes e durante pesquisa/filtros; ordem interesses > seguidos > avaliação; máximo de 5. |
| `ui/profile/ProfileUiStateTest` | 4 | Painel recorre aos conteúdos quando `stats` está vazio; prefere agregados; zeros; `isSelf`/`isFollowing`. |
| `data/remote/ApiResponseTest` | 3 | Contratos JSON de `follow`, `share` (campos extra ignorados) e `/health`. |
| `data/sync/IdRemapperTest` | 3 | Substitui só valores JSON completos; vários mapeamentos; deteção de ids locais. |
| `data/sync/OutboxProcessorTest` | 6 | Ordem e reescrita de ids; paragem em erro de rede; 5xx mantidas e 4xx descartadas; sessão expirada mantém a fila; operação cujo objeto já foi criado não é reenviada; operações acrescentadas durante o reenvio. |
| `data/local/CacheStoreRoomTest` | 5 | Semente uma só vez; atualização que mantém linhas offline; mensagens pendentes; remapeamento; reenvio pelo Room com momento dependente de trilho local. |
| `data/repository/OfflinePersistenceRepositoryTest` | 14 | Trilho criado online legível offline; momento offline enfileirado e remapeado; listas criadas/alteradas offline mantidas e reescritas; lista rejeitada removida; *follow* e marcação de lida não desfeitos por atualizações; grupo local de trilho criado offline; adesão offline atualiza o grupo; alterações em fila pertencem ao utilizador que as fez; criações enviadas com o id local como `Idempotency-Key`; sessão expirada mantém a fila; comentário sobre momento só local aguarda o momento; login offline só para contas que já entraram no dispositivo. |
| `data/remote/BackendContractTest` | 1 (opcional) | Fluxo ponta a ponta da aplicação contra um *gateway* real (só corre com `TRAILLINK_BACKEND_URL`). |

Os testes correm com:

```bash
./gradlew :app:testDebugUnitTest
./gradlew testDebugUnitTest lintDebug      # testes + lint
./gradlew testDebugUnitTest lintDebug assembleDebug   # testes + lint + APK
TRAILLINK_BACKEND_URL=http://localhost:8080/ ./gradlew :app:testDebugUnitTest   # inclui o teste de contrato
```

Requerem o Android SDK 37 e o JDK do Android Studio; a primeira execução dos testes Robolectric
transfere o `android-all` da API 35. O *lint* desativa apenas a verificação
`AndroidGradlePluginVersion`, porque o AGP é mantido em 9.4.1 para sincronizar no Android Studio
utilizado.

**Resultado.** O conjunto foi verificado a 12 de dezembro de 2026 sobre a versão atual de `main`
com `./gradlew testDebugUnitTest lintDebug assembleDebug`, que terminou com `BUILD SUCCESSFUL`: os
testes unitários, o *lint* e a compilação do APK de *debug* passaram sem erros.

### 7.2 Verificação do backend

**Verificação automática.** O backend tem uma suite de testes de ponta a ponta em
`backend/tests/e2e.test.ts`. Cada execução arranca os sete serviços em portas livres, com
ficheiros de dados temporários, e exercita-os através do *gateway*. A 12 de dezembro de 2026, a
partir da pasta `backend/`, foram executados:

```bash
npm run typecheck     # tsc --noEmit nos 7 serviços: sem erros
npm test              # tsx --test tests/*.test.ts: 17 testes, 17 aprovados, 0 falhas
```

| Suite | Testes | O que valida |
|---|---|---|
| Autenticação | 4 | Token assinado (um token forjado é rejeitado); palavra-passe errada e utilizador sem distinção de maiúsculas, sem devolver a palavra-passe; validação do registo e nomes duplicados; pesquisa de utilizadores por lista de ids. |
| Grupos de conversa | 7 | Mensagens só para membros com sessão; permissão escolhida ao criar o trilho; membro removido não volta a entrar; `@tag` vem do token; grupo de trilho inexistente não é criado; “Amigos” só aceita quem o criador segue; alterar a permissão do grupo atualiza o trilho. |
| Endpoints internos | 2 | Inacessíveis através do *gateway*, mesmo com o cabeçalho interno; continuam a funcionar entre serviços. |
| Momentos, trilhos e validação | 4 | Criações idempotentes com `Idempotency-Key`; trilhos e momentos inválidos rejeitados; visibilidade de um momento; visualizações contadas uma vez por pessoa e nunca para o criador. |

**Verificação manual.** Os sete serviços foram executados localmente com Node.js (`tsx src/index.ts`, `DATA_FILE` numa
pasta temporária) e exercitados através do gateway com `curl`, a 11 de dezembro de 2026, sobre a
versão atual de `main`:

| Pedido | Resultado |
|---|---|
| `GET /health` | `200` com os 6 prefixos |
| `POST /api/users/login` com palavra-passe errada | `401` |
| `GET /api/users?q=trail` | `200` `ana_trails`, `joao_outdoor`; sem `email` nem `password` |
| `GET /api/trails?sort=rating` | `200` `t_geres` (5,0), `t_estrela` (5,0), `t_sintra` (4,5), `t_suspensos` (4,0), `t_arrabida` e `t_levada` (0) |
| `GET /api/trails?lat=38.78&lng=-9.39&radius=40` | `200` apenas `t_sintra` |
| `GET /api/posts` como visitante / como `ana_trails` | `200` 3 momentos públicos / 5 (inclui `followers` e `group`) |
| `POST /api/trails` sem token / com 1 ponto / válido | `401` / `400` / `201` com `distanceKm` calculada |
| `GET /api/chat/trail/:id` antes / depois de aderir | `403` / `200` (criador + membro, `open`) |
| `POST /api/chat/g_t1/messages` (Anúncios) por membro / pela criadora | `403` / `201` |
| `PUT /api/chat/g_t1/permission` por não criador | `403` |
| `POST /api/posts` com `group` sem aderir | `403` |
| `GET /api/posts/p_4/comments` como visitante (momento de grupo) | `403` |
| `POST /api/posts/rate` (trilho, 5 estrelas) | `200` agregado `{avg 5, count 1, likes 1}`; `GET /trails/:id` reflete `avgRating 5` |
| `POST /api/posts/rate` com `targetType` inválido | `400` |
| `POST /api/posts/share` | `200 {ok: true, …}` e notificação `share` |
| `POST /api/posts/lists/:id/add` por outro utilizador | `403` |
| `POST /api/users/u_ana/follow` pela própria | `400` |
| `GET /api/notifications` com / sem token | `200` (`rating`, `join`, …) / `401` |
| `PATCH /api/trails/:id/stats` sem cabeçalho interno | `403` |
| Avaliar `t_geres` com 3★ + gosto e depois reavaliar com 4★ sem gosto | `stats` de `u_ana`: gostos +1 e depois −1; balde 3★ +1 e depois transferido para 4★ (média 4,3 → 4,5) |
| `notifications` e `stats` parados: `GET /api/stats/…` e `POST /api/trails` | `503 {"error":"service_unavailable","service":"stats"}` e `201` em 31 ms |

### 7.3 Arranque do backend

**Opção A — Docker Compose (recomendada):**

```bash
cd backend
docker compose up --build          # gateway em http://localhost:8080
curl http://localhost:8080/health
docker compose down                # parar (acrescentar -v para apagar os volumes)
```

**Opção B — Node.js local (Node 20+):**

```bash
cd backend
for s in users trails posts chat notifications stats gateway; do
  (cd "services/$s" && npm install)
done
for s in users trails posts chat notifications stats gateway; do
  (cd "services/$s" && npm start > "/tmp/traillink-$s.log" 2>&1) &
done
wait
```

Sem variáveis de ambiente, o gateway usa `localhost:8081`–`8086` e cada serviço grava em
`services/<serviço>/data/db.json`.

### 7.4 Compilar e executar a aplicação

```bash
export JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home"
./gradlew :app:assembleDebug
./gradlew :app:installDebug
adb shell am start -n pt.traillink.app.debug/pt.traillink.app.MainActivity
```

Em alternativa, abrir o projeto no Android Studio e usar **Run**. O APK fica na pasta de
compilação externa (secção 4.1), por exemplo
`find "$HOME/Library/Caches/TrailLinkBuild" -name app-debug.apk`.

- **Emulador:** usa o endereço predefinido `http://10.0.2.2:8080/` (o anfitrião visto pelo
  emulador).
- **Dispositivo físico:** ligar à mesma rede do computador e, em **Perfil → Definições →
  Servidor**, indicar o IP local do computador (por exemplo `http://192.168.1.20:8080/`). O
  *manifest* permite tráfego HTTP (`usesCleartextTraffic="true"`).

### 7.5 Contas de demonstração

| Utilizador | Palavra-passe | Perfil |
|---|---|---|
| `ana_trails` | `ana123` | Caminhante; criadora de Sintra e Gerês; tem listas e notificações |
| `joao_outdoor` | `joao123` | Trail runner; segue `ana_trails` e `estrela_club` |

A semente inclui ainda `estrela_club` e `ines_nature`, usados nos trilhos, grupos e momentos de
exemplo.

## 8. Limitações conhecidas e trabalho futuro

### 8.1 Limitações

1. **Autenticação.** Os tokens são assinados (HMAC-SHA256) e expiram ao fim de 30 dias, mas não
   há *refresh token* nem lista de revogação. `TOKEN_SECRET` e `INTERNAL_TOKEN` têm valores de
   desenvolvimento por omissão (ver `backend/.env.example`) e têm de ser definidos fora da demo.
2. **Persistência em ficheiro JSON.** As escritas são atómicas (ficheiro temporário + `rename`),
   mas cada escrita reescreve o ficheiro inteiro de forma síncrona e não há suporte a várias
   instâncias; as imagens são guardadas como *data URL* dentro do JSON (pedidos limitados a 10 MB
   em `trails` e `posts`).
3. **Visualizações de momentos.** Não são incrementadas (não há endpoint que o faça). As de
   trilhos contam uma vez por pessoa e trilho a cada 30 minutos e nunca as do criador.
4. **Edição e remoção.** A aplicação não edita nem apaga trilhos (o `PUT /trails/:id` existe mas não
   é usado), nem apaga momentos, comentários, listas ou trilhos de uma lista.
5. **Notificações por *polling*.** WorkManager a cada 15 min, contador a cada 60 s e chat a cada 7 s;
   não há push (FCM). No Android 13+ a permissão `POST_NOTIFICATIONS` só é pedida nas Definições,
   por isso as notificações do sistema só aparecem depois de o utilizador as ativar aí.
6. **Limites do modo offline.** Registo, edição de perfil, partilha e gestão de grupos exigem rede.
   O login offline só funciona para contas que já entraram com rede nesse dispositivo e enquanto o
   token guardado não expirar.
7. **Visibilidade com atraso.** O `posts` guarda em cache durante 30 s as respostas de `users` e
   `trails`; depois de seguir alguém ou aderir a um trilho, momentos restritos podem demorar até
   30 s a aparecer.
8. **Mapas offline.** Não há descarga prévia de mapas; sem rede, o mapa depende dos mosaicos que a
   osmdroid já tenha em cache.
9. **Migrações.** A versão 2 → 3 da base Room é migrada (mantém a outbox); a versão 1 continua a
   ser recriada. Futuras mudanças de esquema precisam da sua própria migração.
10. **Segurança de transporte.** Tráfego HTTP sem TLS (`usesCleartextTraffic`) e CORS aberto em
    todos os serviços.
11. **Testes.** Não há testes instrumentados de Compose; o teste de contrato da aplicação com o
    backend (`BackendContractTest`) é opcional e só corre com `TRAILLINK_BACKEND_URL` definido.

### 8.2 Trabalho futuro

- *Refresh tokens* e revogação de sessões.
- Substituir os ficheiros JSON por uma base de dados (PostgreSQL ou MongoDB) e guardar imagens num
  armazenamento de objetos, mantendo os contratos REST.
- Contar visualizações de momentos.
- Edição e remoção de trilhos, momentos, comentários e listas.
- Notificações push com FCM e pedido de `POST_NOTIFICATIONS` no primeiro login.
- Descarga de zonas de mapa para uso offline e adaptação da qualidade das imagens ao tipo de
  ligação.
- HTTPS no gateway e CORS restrito.
- Testes instrumentados de UI.

## 9. Revisão de segurança e robustez

Depois de uma revisão do código foram corrigidos os seguintes problemas. Todos têm testes: os
testes de ponta a ponta do backend (`backend/tests/e2e.test.ts`, `npm test`) e os testes
unitários da aplicação.

**Backend**

| Problema | Correção |
|---|---|
| Token sem assinatura: qualquer pessoa se fazia passar por outra | Tokens HMAC-SHA256 com expiração (`shared/auth.ts`) |
| Palavras-passe em texto simples | scrypt com sal; o seed é convertido ao arrancar |
| Mensagens dos grupos legíveis sem sessão | `GET /chat/:id/messages` exige sessão e ser membro |
| Remover um membro não tinha efeito (voltava a entrar) | Membro removido fica bloqueado no trilho |
| Permissão escolhida ao criar o trilho perdia-se; “Amigos” = “Aberto” | A conversa herda a permissão; “Amigos” só aceita quem o criador segue |
| `@tag` falsificável ao entrar no grupo | A tag vem do token |
| Grupo de trilho inexistente (ou com `trails` em baixo) criado com quem pedia como criador | 404 / 503 |
| Notificações e estatísticas falsas através do gateway; portas internas expostas | Cabeçalho interno exigido e removido no gateway; só a porta 8080 é publicada |
| Ficheiro JSON corrompido era substituído pelo seed; escrita não atómica | Escrita com ficheiro temporário + `rename`; o ficheiro corrompido é guardado à parte |
| Falta de validação, ids com colisões possíveis | Validação de waypoints, categorias, textos e alvos; ids com 48 bits aleatórios |
| Visualizações contadas em cada abertura, incluindo as do autor | Uma por pessoa e trilho a cada 30 minutos, nunca do criador |
| Código repetido em seis serviços | Módulo `services/shared` |
| Sem *healthchecks* no Compose | `GET /health` em cada serviço; o gateway espera por todos (`service_healthy`) |
| Backend sem testes | 17 testes de ponta a ponta (`backend/tests`) |

**Aplicação Android**

| Problema | Correção |
|---|---|
| Operações pendentes de um utilizador enviadas com a sessão de outro | A fila guarda o `userId` (Room v3, migração 2 → 3) |
| Duplicados quando a resposta de uma criação se perdia | `Idempotency-Key` = id local, aceite pelos serviços |
| Sessão expirada (401) apagava a fila | A fila espera pelo próximo login |
| Login offline com passwords dentro do APK | Hash PBKDF2 guardado após um login online; reutiliza o token assinado |
| Gravação GPS bloqueava após um salto de mais de 1 km | Limite de velocidade pelo tempo decorrido e reancoragem após 3 posições seguidas |
| Ecrãs não se atualizavam depois de sincronizar | `syncEvents` no repositório; os ViewModels recarregam |
| Escritas sobre objetos ainda só locais iam para o servidor com o id temporário | Ficam na fila, a seguir à criação |
| `getPost` descarregava todos os posts; detalhes descarregavam todos os utilizadores | `GET /posts/:id` e `GET /users?ids=` |
| Token em texto simples no DataStore | Cifrado com o Android Keystore |
| `!!` na interface e interceptor de URL redundante | Removidos |

