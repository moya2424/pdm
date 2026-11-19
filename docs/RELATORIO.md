# TrailLink — Relatório de Implementação

**Projeto:** TrailLink — aplicação social de caminhadas
**Unidade curricular:** Mobile Application Design & Development (PDM)
**Data:** 11 de novembro de 2026
**Pasta do projeto:** `/Users/goncalomota/Desktop/trabalho PDM`

Este documento descreve **o que foi implementado e porquê**, as decisões técnicas tomadas, os
problemas encontrados e o estado de validação. O mapeamento detalhado de cada requisito do
enunciado está em [`report.md`](report.md).

---

## 1. Objetivo e ponto de partida

O ponto de partida era um protótipo TrailLink já existente, escrito em React/TypeScript como PWA,
com um backend Express e vários serviços web. O pedido era:

- passar o projeto para **Kotlin/Java, com predominância de Kotlin**;
- manter a ideia de uma **rede social de caminhadas**;
- ter login e contas;
- permitir criar caminhadas com ponto inicial, final e percurso;
- mostrar caminhadas próximas e permitir juntar-se;
- ter um grupo de conversa por caminhada, público ou privado conforme a configuração;
- ter uma zona social com fotos e publicações, com visibilidade pública ou restrita;
- permitir avaliações e sugestões de melhoria dentro do grupo;
- aproveitar o que já existia e melhorar o que fosse necessário;
- seguir os requisitos do enunciado PDM, incluindo serviços web independentes em Docker.

O resultado é uma **aplicação Android nativa em Kotlin + Jetpack Compose**, apoiada por sete
serviços REST independentes (gateway, users, trails, posts, chat, notifications e stats) que
continuam em TypeScript/Express e são orquestrados por Docker Compose.

---

## 2. Decisões de arquitetura e justificação

### 2.1 Cliente Android nativo em Kotlin

**Decisão:** reescrever a interface e a lógica de cliente em Kotlin, com Jetpack Compose.

**Porquê:**

- O pedido era explicitamente passar o projeto para Kotlin/Java.
- Compose permite construir a UI em Kotlin idiomático, com menos código de layout e melhor
  integração com ViewModels e StateFlow.
- O acesso a GPS, câmara, notificações, armazenamento local e ciclo de vida Android é feito
  diretamente com APIs nativas, sem depender de uma web view ou de um service worker.
- A aplicação fica preparada para o modelo de distribuição Android (APK/AAB), permissões e
  comportamento em background.

O cliente está organizado em camadas:

```
UI Compose → ViewModel → TrailLinkRepository → API REST / Room / DataStore / hardware
```

- **UI:** ecrãs Compose, Material 3, navegação por bottom bar.
- **ViewModel:** expõe `UiState` imutável através de `StateFlow`; os ecrãs reagem ao estado.
- **Repository:** ponto único de acesso aos dados; combina rede, cache e preferências.
- **Data sources:** Retrofit/OkHttp para o gateway, Room para cache, DataStore para sessão e
  configurações, `LocationManager` para GPS, `ImageStore` para câmara/galeria.

**Alternativas consideradas:**

- *Continuar a PWA:* não cumpria o pedido de Kotlin e não dava acesso nativo tão direto a
  hardware e notificações.
- *Kotlin Multiplatform/Compose Multiplatform:* mais complexo e sem vantagem para um cliente
  Android-only neste âmbito.
- *Java + XML:* possível, mas mais verboso e menos alinhado com o ecossistema Android atual.

### 2.2 Manter os serviços web em TypeScript

**Decisão:** o cliente é Kotlin; o backend distribuído foi preservado em TypeScript/Express.

**Porquê:**

- O enunciado PDM exige **serviços web independentes**, com pelo menos uma API REST por serviço,
  contentores Docker independentes e orquestração com Docker Compose.
- Os serviços já implementavam os domínios de utilizadores, trilhos, publicações, chat,
  notificações e estatísticas. Reescrevê-los em Kotlin não tornaria a aplicação Android mais
  nativa; apenas duplicaria lógica já testada e aumentaria o risco.
- A fronteira entre cliente e backend é REST/JSON. Do ponto de vista do cliente Kotlin, o
  backend é um conjunto de APIs; a linguagem em que estão implementadas não afeta a experiência
  Android.
- Esta separação mantém os bounded contexts independentes e permite substituir um serviço sem
  alterar os restantes.

O relatório de requisitos explica esta opção e a arquitetura completa em
[`report.md`](report.md), secções 2 e 3.

### 2.3 MVVM, repositório e injeção manual

**Decisão:** usar MVVM com um repositório central e um `AppContainer` de injeção manual.

**Porquê:**

- Separa a UI da lógica de negócio e das chamadas de rede.
- O repositório aplica uma política uniforme de **cache-first** e de erros tipados
  (`LoadResult.Success/Error`, `ActionResult.Ok/Error`), evitando que cada ecrã invente a sua
  forma de tratar falhas.
- A injeção manual é suficiente para o tamanho do projeto e evita a complexidade de um framework
  de DI; o `AppContainer` é criado uma vez na `Application`.
- Facilita testes das regras puras sem depender de Android.

### 2.4 Persistência local e offline

**Decisão:** Room para cache de payloads JSON, DataStore para sessão/preferências e um
`seed.json` incluído nos assets.

**Porquê:**

- A aplicação tem de continuar utilizável sem rede, mesmo que parcialmente.
- O cache permite arranque imediato com conteúdo já visto e fallback quando o gateway falha.
- O DataStore guarda token, utilizador, URL do servidor e preferências de notificações de forma
  persistente e observável.
- O `seed.json` garante uma demonstração inicial mesmo sem backend.
- As leituras usam a base de dados local quando a rede falha. As escritas mais comuns ficam
  numa fila local (outbox) e são enviadas quando a ligação volta — ver a secção 2.8. As
  restantes escritas continuam a devolver um erro claro em vez de ficarem penduradas.

### 2.5 Mapas com OSMDroid

**Decisão:** usar OSMDroid/OpenStreetMap em vez de Google Maps.

**Porquê:**

- Não exige chave de API nem configuração de faturação, o que facilita a correção e a execução
  do projeto noutra máquina.
- Permite desenhar a polyline, marcadores de início/fim e pontos intermédios e converter toques
  no mapa em waypoints.
- É suficiente para o requisito de percurso georreferenciado e para o modo offline parcial da
  restante aplicação.

### 2.6 Visibilidade e privacidade

**Decisão:** implementar três níveis de visibilidade para momentos (`public`, `followers`,
`group`) e três permissões de grupo (`open`, `friends`, `broadcast`).

**Porquê:**

- É o modelo que traduz a ideia original: publicar para todos, só para seguidores ou só para
  quem participa naquele trilho.
- O serviço de posts não possui o grafo social nem a lista de membros do chat; por isso o
  cliente compõe a visibilidade com o contexto do utilizador (seguidores e trilhos em que
  entrou). O servidor também valida o acesso direto a publicações não públicas.
- O chat valida as permissões de escrita no servidor, incluindo o modo `broadcast` em que só o
  criador publica.

### 2.7 Build fora da pasta sincronizada pelo iCloud

**Decisão:** configurar o Gradle para colocar os artefactos em
`~/Library/Caches/TrailLinkBuild`, em vez de `app/build` dentro do projeto.

**Porquê:**

- A pasta do projeto está no Desktop e é sincronizada pelo iCloud Drive.
- Durante os builds, o daemon de sincronização criava cópias de conflito com nomes como
  `ic_launcher_foreground 2.xml`, `classes 2.dex` e `R 2.jar`.
- O Android Gradle Plugin rejeitava esses ficheiros por nomes inválidos ou o dexer encontrava
  classes duplicadas, fazendo o build falhar.
- Colocar apenas os artefactos gerados numa pasta local não sincronizada resolve o problema sem
  alterar o código-fonte nem o funcionamento da app.
- O caminho pode ser alterado com `-Ptraillink.buildDir=...` e está documentado no README.

### 2.8 Offline-first com Room e fila de operações (outbox)

**Decisão:** substituir o cache genérico de JSON por tabelas Room tipadas como fonte de verdade
local e acrescentar uma fila de operações pendentes, reenviada automaticamente quando a rede
volta.

**Como ficou:**

- `TrailLinkDatabase` (versão 2) tem tabelas para utilizadores, trilhos, momentos, comentários,
  conversas, mensagens e notificações (`LocalEntities.kt`, `LocalDaos.kt`). Cada tabela guarda as
  colunas usadas em consultas e índices (ids, chaves estrangeiras, datas, estado de leitura,
  marca `pending`) e o objeto de domínio serializado numa coluna `payload`, o que evita duplicar
  todos os campos dos modelos.
- Ficou uma tabela chave/valor (`cache_entries`) apenas para dados agregados que não justificam
  tabela própria: resumo de avaliações, avaliação do próprio utilizador, listas de favoritos e
  estatísticas.
- O `CacheStore` passou a expor uma API tipada sobre os DAOs e continua a ser a única classe que
  o `TrailLinkRepository` usa para ler/escrever localmente. O `seed.json` continua a ser carregado
  na primeira execução (marca `meta:seeded`), por isso o modo demonstração sem backend mantém-se.
- Uma atualização vinda do servidor (`replaceAll`) só apaga linhas já sincronizadas; linhas
  `pending` ou com id local nunca se perdem num refresh. Nas listas de favoritos (documento
  chave/valor, sem coluna `pending`) um `getLists` junta as listas ainda locais e os trilhos
  acrescentados offline antes de gravar a resposta do servidor. Depois de um `getUsers` ou
  `getNotifications`, o repositório volta a aplicar follows e notificações lidas que ainda
  estejam na fila, para um refresh não desfazer trabalho por enviar.
- O esquema é exportado para `app/schemas/` (`room.schemaLocation`), para se poder acompanhar a
  evolução da base de dados e escrever migrações.

**Fila de operações:**

- `OutboxOperation` é uma hierarquia selada e serializável com as escritas que funcionam offline:
  criar trilho, entrar num trilho, publicar momento, comentar, enviar mensagem, avaliar,
  seguir/deixar de seguir, marcar notificação como lida, criar lista e adicionar a uma lista.
  Cada operação fica guardada na tabela `pending_operations`.
- O repositório tenta primeiro o servidor. Se não houver rede ou o erro for temporário
  (falha de I/O, HTTP 5xx, 408 ou 429), aplica a alteração localmente de forma otimista, guarda
  a operação e devolve sucesso ao ecrã. Erros definitivos (por exemplo 400 ou 403) continuam a
  aparecer ao utilizador como antes.
- Objetos criados offline recebem um id local (`local_trail_…`, `local_post_…`). Quando o
  servidor confirma a criação, o `OutboxProcessor` guarda o par id local → id do servidor em
  `id_mappings`, reescreve as linhas locais (incluindo referências noutras tabelas, por exemplo o
  `trailId` de um momento) e reescreve as operações seguintes da fila (`IdRemapper`). Assim é
  possível criar um trilho e publicar um momento nele sem rede, e ambos são enviados pela ordem
  certa. Um trilho criado offline ganha logo um grupo local com o criador como membro; ao
  sincronizar, esse grupo é trocado pelo do servidor e o id é remapeado. Entrar num trilho
  sem rede também acrescenta o utilizador à conversa já em cache.
- O reenvio pára no primeiro erro temporário (a ordem é preservada); uma operação rejeitada
  definitivamente é removida e a alteração otimista correspondente é descartada.
- O reenvio é disparado de três formas: `OutboxSyncWorker` (WorkManager, trabalho único com
  restrição de rede e backoff exponencial) agendado sempre que uma operação entra na fila; o
  `NetworkMonitor`, que emite `reconnections` quando a ligação volta; e o arranque da aplicação,
  se a fila não estiver vazia. O `NotificationSyncWorker` também esvazia a fila antes de procurar
  notificações.
- Em **Perfil → Definições** aparece o número de alterações pendentes e um botão
  “Sincronizar agora”. Limpar a cache mantém as alterações ainda não enviadas.

**Porquê:**

- O enunciado valoriza disponibilidade offline e adaptação à conectividade; com a fila, publicar
  num trilho sem rede deixa de falhar.
- Tabelas tipadas permitem consultas por trilho, autor ou conversa sem desserializar listas
  inteiras e tornam explícito o que está por sincronizar.
- A resolução de conflitos é simples (“o servidor ganha” nos refreshes, com exceção das linhas
  pendentes), o que é adequado ao tipo de dados da aplicação (sobretudo criação de conteúdo,
  pouca edição concorrente).

### 2.9 Gravação de percurso em segundo plano

**Decisão:** a gravação GPS do percurso passou a correr num foreground service
(`RouteRecordingService`) com `foregroundServiceType="location"`.

**Como ficou:**

- O manifesto declara `FOREGROUND_SERVICE` e `FOREGROUND_SERVICE_LOCATION` e o serviço com tipo
  `location`. O serviço é iniciado a partir do ecrã de criação de trilho, enquanto a aplicação
  está visível, como exige o Android para serviços de localização.
- Enquanto grava, mostra uma notificação persistente “A gravar percurso” com o número de pontos,
  a distância e uma ação **Parar**; tocar na notificação reabre o ecrã de criação de trilho.
- O serviço recolhe os fixes do `LocationTracker` e entrega-os ao `RouteRecorder`, um estado
  partilhado (`StateFlow`) que o `CreateTrailViewModel` observa. Assim a gravação continua com o
  ecrã desligado ou com a aplicação em segundo plano, e o percurso aparece no mapa ao regressar.
  Sair do ecrã não pára a gravação; só o botão do ecrã ou a ação da notificação o fazem.
- A correção da secção 5.2 foi mantida e isolada em `RouteFilter` (domínio, sem Android): só GPS
  enquanto estiver ligado, descartar precisão acima de 120 m, ignorar saltos acima de 1 km e
  exigir pelo menos 12 m entre pontos. O `LocationTracker` e o `RouteRecorder` usam as mesmas
  constantes, e o filtro tem testes unitários.

**Porquê:** um percurso real demora dezenas de minutos e o telemóvel fica normalmente no bolso
com o ecrã desligado. Sem foreground service o sistema deixa de entregar localizações à
aplicação em segundo plano e a gravação ficava interrompida.

### 2.10 Configuração Gradle ao estilo dos laboratórios

**Decisão:** centralizar versões no catálogo `gradle/libs.versions.toml` e compilar para Java 11.

- Plugins e dependências são referenciados por alias (`alias(libs.plugins.ksp)`,
  `implementation(libs.androidx.room.ktx)`), como nos projetos das aulas.
- `compileOptions` e `kotlin { jvmTarget }` passaram de 17 para 11.
- Mantiveram-se as versões do AGP (9.4.1), Gradle (9.6.0) e Kotlin (2.2.10), `compileSdk` e
  `targetSdk` 37 e `minSdk` 26. O KSP ficou em 2.3.12, a versão compatível com o Room nesta
  combinação de AGP com Kotlin integrado.
- Foram adicionadas apenas as dependências necessárias às novas funcionalidades:
  `lifecycle-service` e, para testes, Robolectric, `androidx.test:core-ktx` e `room-testing`.

---

## 3. Funcionalidades implementadas

### 3.1 Autenticação e contas

- Registo e login com utilizadores guardados no serviço de users.
- Sessão persistente em DataStore; logout e mudança de conta.
- Modo visitante: exploração de conteúdo público, pesquisa e visualização de perfis; as ações de
  escrita pedem login.
- Contas de demonstração: `ana_trails/ana123` e `joao_outdoor/joao123`.

### 3.2 Explorar

- Pesquisa de trilhos por nome, zona e descrição.
- Filtro por categoria: Caminhada, Trail running, Ciclismo, Montanhismo e Família.
- Ordenação por recentes, melhor avaliados, mais vistos e mais gostados.
- “Perto de mim” com GPS e raio de pesquisa.
- Separador **Pessoas** para pesquisar utilizadores e seguir/deixar de seguir.
- Secção **Para ti** que ordena trilhos por interesses, criadores seguidos e avaliação.
- Pull-to-refresh e indicação de conteúdo vindo da cache.

### 3.3 Criação de trilhos

- Nome, zona, categoria, dificuldade, descrição, ganho de elevação e capa.
- Percurso desenhado com toques no mapa: primeiro ponto é o início, último é o fim.
- Ponto atual obtido por GPS.
- Gravação de percurso em direto com GPS, num foreground service com notificação e ação
  “Parar”, que continua com o ecrã desligado.
- Cálculo automático da distância a partir dos waypoints.
- Criação do grupo associado ao trilho no serviço de chat quando o grupo é aberto.

### 3.4 Detalhe do trilho

- Mapa com percurso e marcadores, ajustado automaticamente à área do trajeto.
- Distância, elevação, categoria, dificuldade, views, likes e média de avaliações.
- Estado de participação e entrada no grupo.
- Avaliação com estrelas, like, review e sugestão de melhoria.
- Comentários e partilha.
- Acesso ao perfil do criador.

### 3.5 Momentos sociais

- Publicação de fotos, stories e notas associadas a um trilho.
- Escolha de visibilidade: pública, seguidores ou só o grupo.
- Imagem obtida por câmara ou galeria.
- Feed com modos Para ti, Seguindo e Tudo.
- Filtro por tipo de publicação.
- Likes, comentários, partilha in-app e abertura do detalhe.

### 3.6 Grupos e chat

- Uma conversa por trilho, criada on-demand.
- Lista de conversas dos trilhos em que o utilizador participa.
- Envio e leitura de mensagens.
- Adição de membros por `@tag`.
- Remoção de membros pelo criador.
- Alteração da permissão de publicação: Aberto, Amigos ou Anúncios.
- Validação de permissões no servidor.
- Mensagens de erro claras quando o utilizador não pertence ao grupo ou não pode publicar.

### 3.7 Favoritos, notificações e perfil

- Listas de favoritos com nome, por exemplo “Para fazer”.
- Adição de trilhos a uma lista a partir do detalhe.
- Notificações in-app com estado lido/não lido e ação “marcar todas”.
- Notificações locais Android através de WorkManager, quando ativadas.
- Perfil com avatar por iniciais, descrição, interesses, seguidores e seguindo.
- Separação entre trilhos publicados, momentos publicados e listas.
- Dashboard com publicações, views, likes, média, histograma de avaliações e atividade mensal.

### 3.8 Definições e resiliência

- Alteração do endereço do servidor em runtime (emulador, dispositivo físico ou Docker).
- Ativação/desativação de notificações.
- Limpeza da cache offline.
- Informação da aplicação.
- Aviso de modo offline e fallback para a base de dados local.
- Fila de alterações feitas offline, enviada automaticamente quando a rede volta, com contador
  de pendentes e botão “Sincronizar agora”.
- Erros tipados para falhas de rede, permissões e validação.

---

## 4. Backend e microserviços

### 4.1 Serviços

| Serviço | Porta | Responsabilidade |
|---------|-------|------------------|
| gateway | 8080 | Ponto de entrada único, proxy REST e health check |
| users | 8081 | Contas, perfis, seguidores/seguindo |
| trails | 8082 | Trilhos, waypoints, distância, joins, pesquisa |
| posts | 8083 | Momentos, comentários, avaliações, listas, partilhas |
| chat | 8084 | Conversas, membros, mensagens, permissões |
| notifications | 8085 | Feed e estado de leitura |
| stats | 8086 | Agregação de estatísticas de publicação |

Cada serviço tem o seu próprio modelo de dados, API REST e store JSON. O gateway encaminha
`/api/<serviço>` e devolve `503` estruturado quando um serviço está indisponível. O cliente
reage a esse erro com cache e uma mensagem de modo offline.

### 4.2 Docker

- Um `Dockerfile` por serviço, baseado em `node:20-alpine`.
- `backend/docker-compose.yml` com portas, dependências, restart policy e volumes.
- Validação do ficheiro com `docker compose config`.
- Durante a validação final, o daemon Docker não estava ativo na máquina; o percurso funcional
  foi executado com os mesmos serviços em processos Node locais. O Compose está pronto para
  arranque com `docker compose up --build`.

---

## 5. Problemas encontrados e correções

### 5.1 ANR ao abrir o detalhe de um trilho

**Sintoma:** o ecrã ficava em “A abrir o trilho…” e o Android mostrava “TrailLink isn't
responding”.

**Causa:** o OSMDroid chamava `zoomToBoundingBox` antes de a `MapView` ter largura/altura. O
`Projection.getCloserPixel` usa o tamanho do mapa como passo de um ciclo e, com tamanho zero,
entrava em ciclo infinito na thread principal.

**Correção:** `fitBoundingBoxSafely` só faz o zoom quando a vista já foi medida; até lá define um
centro e zoom razoáveis e usa `doOnLayout` para repetir o ajuste depois do primeiro layout.

### 5.2 Localização GPS a criar percursos de milhares de quilómetros

**Sintoma:** um percurso de teste apareceu com “4 pontos · 9112 km”.

**Causa:** estavam ativos o provider GPS e o provider de rede. O emulador devolvia uma posição
antiga do provider de rede (Googleplex), a milhares de quilómetros de Sintra, e essa posição era
aceite como waypoint.

**Correção:**

- usar apenas GPS enquanto este estiver disponível; rede apenas como fallback quando o GPS está
  desligado;
- descartar fixes com precisão superior a 120 m;
- ignorar saltos superiores a 1 km entre fixes consecutivos;
- manter apenas pontos com pelo menos 12 m de distância para não encher o percurso com ruído.

O mesmo fluxo foi retestado e passou a produzir “5 pontos · 0,1 km”.

Estas regras estão agora em `domain/RouteFilter.kt` e são usadas tanto pelo `LocationTracker`
como pela gravação em segundo plano (secção 2.9).

### 5.3 “Onde estou” não pedia permissão

**Sintoma:** o botão não fazia nada e não aparecia o diálogo de permissão.

**Causa:** o botão chamava diretamente `viewModel.locateMe`, ignorando o pedido de permissão que
o resto do ecrã fazia.

**Correção:** o botão passou a chamar `withLocation(LocationAction.LOCATE)`, que pede a permissão
necessária antes de aceder ao GPS.

### 5.4 Falha de build por cópias de conflito do iCloud

**Sintoma:** erros como `drawable/ic_launcher_foreground 2.xml` com nome inválido e classes
duplicadas no dexer.

**Causa:** o iCloud criava cópias “ 2”, “ 3” dos artefactos gerados durante o build.

**Correção:** diretório de build fora da pasta sincronizada, explicado em 2.7. O projeto-fonte
ficou intacto e os builds passaram a ser reproduzíveis.

### 5.5 Seguir/deixar de seguir e partilhar falhavam com erro de JSON

**Sintoma:** ao clicar em Seguir aparecia:

```
Unexpected JSON token at offset 6: Expected quotation mark '"', but had 't' instead at path: $['ok']
JSON input: {"ok":true}
```

O pedido chegava ao servidor e o follow era efetuado, mas a resposta não era interpretada pelo
cliente.

**Causa:** a interface Retrofit declarava `Map<String, String>`, mas o backend devolve
`{"ok": true}` com um valor booleano. O kotlinx.serialization tentava ler o booleano como string.

**Correção:** criar o modelo `OkResponse(val ok: Boolean)` e usá-lo nas operações de
follow/unfollow e share. O share também foi verificado; todas as operações passaram a mostrar a
confirmação correta. Foram adicionados testes de contrato para evitar regressões.

### 5.6 Outras afinações

- Filtro de precisão e saltos no GPS, descrito em 5.2.
- Correção da apresentação de distâncias e pontos do percurso.
- Tratamento de respostas de erro do gateway com mensagens em português.
- Normalização de categorias recebidas em snake-case/kebab-case.
- Ajuste do build para AGP 9 + KSP + Kotlin integrado.

---

## 6. Testes e validação

### 6.1 Testes automáticos

Existem **55 testes unitários JVM**, todos a passar:

| Ficheiro | Testes | Cobertura |
|----------|--------|-----------|
| GeoUtilsTest | 6 | Haversine, distância de percurso, arredondamento, casos vazios |
| VisibilityTest | 5 | Visibilidade pública, seguidores, grupo, autor e visitante |
| TrailQueryEngineTest | 6 | Pesquisa, categoria, área, raio, ordenação e query vazia |
| ExploreUiStateTest | 4 | Ranking “Para ti”, guardas e limite de resultados |
| ProfileUiStateTest | 4 | Fallback e prioridade das estatísticas, estado vazio |
| ApiResponseTest | 3 | Contratos de follow/share e health do gateway |
| CacheStoreRoomTest | 5 | Room (Robolectric, base em memória): seed único, refresh que mantém trilhos e mensagens criados offline, remapeamento de ids locais, reenvio da fila através do Room |
| OutboxProcessorTest | 4 | Envio por ordem com remapeamento de ids, paragem em falha de rede, 5xx repetido e 4xx descartado, operações adicionadas durante o envio |
| IdRemapperTest | 3 | Substituição de ids locais em JSON e deteção de ids locais |
| RouteFilterTest | 4 | Primeiro ponto, saltos acima de 1 km, passo mínimo de 12 m, precisão máxima de 120 m |
| RouteRecorderTest | 2 | Percurso com ruído filtrado como no emulador; pontos já existentes mantidos e fixes ignorados depois de parar |
| OfflinePersistenceRepositoryTest | 9 | Repositório e Room: criação online visível depois offline; momento na fila com remap de id; listas de favoritos e follows que sobrevivem a um refresh antes do envio; grupo local ao criar ou entrar num trilho sem rede |

Comando usado na validação (todas as tarefas terminaram com sucesso):

```bash
./gradlew clean assembleDebug testDebugUnitTest lintDebug
```

O lint terminou com 0 erros (ficam avisos de versões mais recentes de dependências e de estilo).
Para isso foram corrigidos dois tipos de erro que já existiam antes destas alterações: o
`MissingPermission` no `LocationTracker` (a permissão já era verificada e a `SecurityException`
apanhada; ficou anotado) e `windowLightNavigationBar` nos temas, marcado com
`tools:targetApi="27"` porque só existe a partir da API 27. Os testes Robolectric descarregam o
`android-all` da API 35 na primeira execução, por isso precisam de rede nessa altura.

### 6.2 Validação manual no emulador

Foi validado:

- login, logout, sessão e modo visitante;
- exploração, ordenação, pesquisa de pessoas e separadores;
- criação de trilho com pontos no mapa e com GPS;
- abertura do detalhe, mapa e percurso;
- avaliação 0–5, review, sugestão de melhoria e likes;
- comentários e partilha in-app;
- publicação de momento com câmara e visibilidade restrita;
- lista de favoritos e notificações;
- criação de grupo, adição de membro por `@tag` e envio de mensagens;
- alteração da permissão do grupo para Anúncios e regresso a Aberto;
- follow/unfollow, confirmado também no backend;
- modo offline com cache e aviso de indisponibilidade;
- ecrã de definições.

**Ainda não validado manualmente de forma exaustiva:** criação de uma nova lista de favoritos,
alternância do interruptor de notificações e edição dos interesses do perfil. Estão implementados
e compilam, mas não foram percorridos até ao fim no emulador.

**Ainda não validado no emulador nem em dispositivo:** as três alterações descritas nas secções
2.8, 2.9 e 2.10 (base de dados Room tipada com fila de operações, gravação de percurso em
foreground service e catálogo Gradle com Java 11). Foram validadas apenas com build completo,
lint e testes automáticos (secção 6.1). Falta percorrer no emulador, por exemplo: criar um
trilho e um momento em modo avião e confirmar o envio ao religar a rede; gravar um percurso com
o ecrã desligado e parar pela notificação; e confirmar a atualização da base de dados numa
instalação já existente.

---

## 7. Correspondência com o enunciado

O mapa completo está em [`report.md`](report.md). Resumo:

- **Visitantes e registados:** conteúdo público para visitantes; escrita, grupos, favoritos e
  avaliações exigem sessão.
- **Pesquisa e categorias:** trilhos e pessoas pesquisáveis; cinco categorias e filtros por tipo.
- **Ordenação:** data, avaliação, views e likes.
- **Conteúdo personalizado:** “Para ti” no Explore e no feed de Momentos.
- **Publicação:** trilhos e momentos com hardware (GPS e câmara).
- **Interação:** comentários, estrelas, likes, reviews, sugestões de melhoria, partilha.
- **Favoritos:** listas nomeadas.
- **Histórico e estatísticas:** perfil e dashboard.
- **Social:** seguir, mensagens, notificações.
- **Offline e degradação:** base de dados Room tipada, fila de alterações offline, seed local,
  aviso de offline e erros tipados.
- **Infraestrutura:** sete serviços independentes, REST, Dockerfiles e Docker Compose.

---

## 8. Limitações e próximos passos

1. **Autenticação:** os tokens são payloads JSON em base64url, sem assinatura criptográfica. Para
   produção seria necessário JWT assinado, verificação em todos os serviços e hashing de
   passwords.
2. **Persistência:** os stores JSON são simples e adequados à demonstração, mas não são
   transacionais. A camada REST permite substituir por PostgreSQL/MongoDB.
3. **Imagens:** são guardadas como data URLs no JSON. Object storage seria mais adequado.
4. **Notificações:** WorkManager faz polling; não há FCM.
5. **Mapas:** os tiles do OSM precisam de rede; não há pacotes de mapas offline.
6. **Dislikes:** existe avaliação 0–5, like, review e melhoria, mas não um contador explícito de
   dislikes.
7. **Testes de interface:** não há testes instrumentados de Compose nem testes de contrato
   automáticos entre os sete serviços.
8. **Atualização da base de dados local:** a passagem da versão 1 (cache JSON) para a versão 2
   (tabelas tipadas) usa migração destrutiva: numa instalação antiga a cache é recriada a partir
   do `seed.json` e do servidor. Não se perde nada que não esteja no servidor, porque a versão 1
   não guardava escritas pendentes. Versões futuras devem usar migrações com base nos esquemas
   em `app/schemas/`.
9. **Fila offline:** só as escritas listadas na secção 2.8 funcionam sem rede. Registo, edição
   de perfil, partilha, entrar num grupo, gerir membros e alterar a permissão do grupo continuam
   a exigir ligação. O grupo de um trilho criado offline fica disponível de imediato, com o
   criador como membro, e é associado ao grupo do servidor quando o trilho sincroniza. Uma
   avaliação feita offline mostra uma média calculada localmente até o servidor responder.
10. **Conflitos:** não há fusão de edições concorrentes; numa atualização o servidor prevalece,
    exceto nas linhas ainda pendentes.
11. **Gravação em segundo plano:** não foi pedida a permissão `ACCESS_BACKGROUND_LOCATION`,
    porque a gravação é sempre iniciada com a aplicação visível; o foreground service é o que
    mantém o acesso à localização com o ecrã desligado.

---

## 9. Como executar

### Backend local

```bash
cd backend
for service in users trails posts chat notifications stats gateway; do
  (cd "services/$service" && npm install)
done
for service in users trails posts chat notifications stats gateway; do
  (cd "services/$service" && npm start) &
done
```

Gateway: `http://localhost:8080` · health: `http://localhost:8080/health`.

### Docker Compose

```bash
cd backend
docker compose up --build
```

### Aplicação Android

```bash
export JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home"
./gradlew :app:installDebug
adb shell am start -n pt.traillink.app.debug/pt.traillink.app.MainActivity
```

Para dispositivo físico, alterar o servidor em **Perfil → Definições → Servidor** para o IP da
máquina que corre o backend.

---

## 10. Estrutura relevante

```
trabalho PDM/
├── app/
│   └── src/main/java/pt/traillink/app/
│       ├── data/          API, Room e fila offline (local/, sync/), preferências,
│       │                  GPS e gravação em segundo plano, câmara, notificações
│       ├── di/            AppContainer
│       ├── domain/        modelos, GeoUtils, visibilidade, TrailQueryEngine, RouteFilter
│       └── ui/            ecrãs Compose e ViewModels
├── app/schemas/           esquema exportado da base de dados Room
├── app/src/test/          55 testes unitários (JVM e Robolectric)
├── gradle/libs.versions.toml  catálogo de versões
├── backend/
│   ├── docker-compose.yml
│   └── services/          gateway, users, trails, posts, chat, notifications, stats
├── docs/
│   ├── RELATORIO.md       este documento
│   ├── report.md          relatório de requisitos e arquitetura
│   └── report-original.md rascunho original do relatório
├── .gitignore
└── README.md              instruções de execução
```

---

## Conclusão

O TrailLink ficou implementado como aplicação Android nativa em Kotlin/Compose, com as quatro
áreas pedidas — explorar/criar trilhos, grupos de conversa, zona social de momentos e perfil com
avaliações e estatísticas — e com um backend distribuído de sete serviços REST independentes.
As decisões principais procuraram cumprir o enunciado sem duplicar lógica já funcional: o cliente
foi portado para Kotlin, os serviços web independentes foram mantidos, e a resiliência foi
tratada com uma base de dados local tipada, uma fila de alterações offline, erros tipados e
permissões validadas no servidor.
