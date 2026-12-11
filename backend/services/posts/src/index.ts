import express from 'express';
import cors from 'cors';
import { load, save } from './store';

type Visibility = 'public' | 'followers' | 'group';

interface Post {
  id: string;
  trailId: string;
  authorId: string;
  type: string; // story | photo | note
  imageUrl: string;
  caption: string;
  createdAt: string;
  stats: { views: number; likes: number };
  visibility: Visibility;
}

interface Comment {
  id: string;
  postId: string;
  authorId: string;
  body: string;
  createdAt: string;
}

interface Rating {
  id: string;
  targetType: string; // trail | post
  targetId: string;
  userId: string;
  stars: number; // 0..5
  liked: boolean;
  review: string;
  improvement: string;
  createdAt: string;
}

interface FavouriteList {
  id: string;
  ownerId: string;
  name: string;
  trailIds: string[];
}

const seed = {
  posts: [
    {
      id: 'p_1', trailId: 't_sintra', authorId: 'u_ana', type: 'story',
      imageUrl: 'https://picsum.photos/seed/traillink-post-sintra/1000/750',
      caption: 'O palácio apareceu por cima do nevoeiro. Valeu bem a subida às 7h.',
      createdAt: '2026-10-13T07:00:00Z', stats: { views: 90, likes: 12 }, visibility: 'public',
    },
    {
      id: 'p_2', trailId: 't_geres', authorId: 'u_joao', type: 'photo',
      imageUrl: 'https://picsum.photos/seed/traillink-post-geres/1000/750',
      caption: 'Sete lagoas, uma manhã incrível. A água estava gelada.',
      createdAt: '2026-10-06T06:30:00Z', stats: { views: 140, likes: 27 }, visibility: 'public',
    },
    {
      id: 'p_3', trailId: 't_levada', authorId: 'u_joao', type: 'story',
      imageUrl: 'https://picsum.photos/seed/traillink-post-levada/1000/750',
      caption: 'Nevoeiro na floresta laurissilva. Não se ouvia mais nada além da levada.',
      createdAt: '2026-09-30T16:00:00Z', stats: { views: 210, likes: 44 }, visibility: 'public',
    },
    {
      id: 'p_4', trailId: 't_sintra', authorId: 'u_ana', type: 'photo',
      imageUrl: 'https://picsum.photos/seed/traillink-post-sintra-group/1000/750',
      caption: 'Foto só para o grupo de sábado: ponto de encontro confirmado às 8h.',
      createdAt: '2026-10-14T19:00:00Z', stats: { views: 22, likes: 5 }, visibility: 'group',
    },
    {
      id: 'p_5', trailId: 't_suspensos', authorId: 'u_ines', type: 'photo',
      imageUrl: 'https://picsum.photos/seed/traillink-post-algarve/1000/750',
      caption: 'Falésias, Atlântico e nenhuma pressa. Sete Vales é sempre uma boa ideia.',
      createdAt: '2026-10-23T18:15:00Z', stats: { views: 167, likes: 31 }, visibility: 'followers',
    },
  ] as Post[],
  comments: [
    { id: 'c_1', postId: 'p_1', authorId: 'u_joao', body: 'Que foto! Vou repetir este percurso no sábado.', createdAt: '2026-10-13T08:00:00Z' },
    { id: 'c_2', postId: 'p_2', authorId: 'u_ana', body: 'As lagoas parecem irreais. Tenho de voltar.', createdAt: '2026-10-06T09:00:00Z' },
    { id: 'c_3', postId: 'p_4', authorId: 'u_joao', body: 'Confirmado. Levo café para todos.', createdAt: '2026-10-14T19:12:00Z' },
    { id: 'c_4', postId: 'p_5', authorId: 'u_ana', body: 'A luz está perfeita. Guardei para inspiração.', createdAt: '2026-10-23T19:00:00Z' },
  ] as Comment[],
  ratings: [
    {
      id: 'r_1', targetType: 'trail', targetId: 't_sintra', userId: 'u_joao', stars: 5, liked: true,
      review: 'Percurso muito bem pensado: floresta, palácio e castelo no mesmo dia.',
      improvement: 'Falta sinalização num cruzamento antes do Palácio.', createdAt: '2026-10-13T18:00:00Z',
    },
    {
      id: 'r_4', targetType: 'trail', targetId: 't_sintra', userId: 'u_ines', stars: 4, liked: false,
      review: 'Bom para ir em família, com alguns troços exigentes.',
      improvement: 'Mais sombra e um ponto de água no início.', createdAt: '2026-10-14T10:00:00Z',
    },
    {
      id: 'r_2', targetType: 'trail', targetId: 't_geres', userId: 'u_ana', stars: 5, liked: true,
      review: 'Vale cada subida. As lagoas no início da manhã são outro nível.',
      improvement: 'Levar mais água do que se pensa; sinalizar melhor os cruzamentos.', createdAt: '2026-10-06T17:00:00Z',
    },
    {
      id: 'r_5', targetType: 'trail', targetId: 't_estrela', userId: 'u_ana', stars: 5, liked: true,
      review: 'Vista incrível e sensação de estar no topo do mundo.',
      improvement: 'Verificar o vento antes de subir e levar camadas impermeáveis.', createdAt: '2026-10-19T15:00:00Z',
    },
    {
      id: 'r_6', targetType: 'trail', targetId: 't_suspensos', userId: 'u_ana', stars: 4, liked: true,
      review: 'Falésias lindíssimas e percurso acessível.',
      improvement: 'Ir muito cedo; o estacionamento enche rapidamente.', createdAt: '2026-10-24T09:00:00Z',
    },
    {
      id: 'r_3', targetType: 'post', targetId: 'p_1', userId: 'u_joao', stars: 4, liked: true,
      review: '', improvement: '', createdAt: '2026-10-13T09:00:00Z',
    },
  ] as Rating[],
  lists: [
    { id: 'f_1', ownerId: 'u_ana', name: 'Caminhadas de verão', trailIds: ['t_sintra', 't_geres', 't_suspensos'] },
    { id: 'f_2', ownerId: 'u_ana', name: 'Para fazer', trailIds: ['t_levada', 't_estrela'] },
    { id: 'f_3', ownerId: 'u_joao', name: 'Fim de semana', trailIds: ['t_sintra', 't_arrabida'] },
  ] as FavouriteList[],
};

const db = load(seed);
const app = express();
app.use(cors());
app.use(express.json({ limit: '10mb' }));

const USERS_URL = process.env.USERS_URL || 'http://localhost:8081';
const TRAILS_URL = process.env.TRAILS_URL || 'http://localhost:8082';
const NOTIFICATIONS_URL = process.env.NOTIFICATIONS_URL || 'http://localhost:8085';
const STATS_URL = process.env.STATS_URL || 'http://localhost:8086';
const INTERNAL_TOKEN = process.env.INTERNAL_TOKEN || 'traillink-internal';

interface PublicProfile {
  id: string;
  tag: string;
  followers: string[];
}

interface TrailLookup {
  id: string;
  name: string;
  creatorId: string;
  joiners: string[];
}

function uid(req: express.Request): string | null {
  const h = req.headers.authorization || '';
  if (!h.startsWith('Bearer ')) return null;
  try {
    return JSON.parse(Buffer.from(h.slice(7), 'base64url').toString()).id ?? null;
  } catch {
    return null;
  }
}

const newId = () => 'x_' + Math.random().toString(36).slice(2, 8);

const httpCache = new Map<string, { at: number; value: unknown }>();

async function getJson<T>(url: string): Promise<T | null> {
  const hit = httpCache.get(url);
  if (hit && Date.now() - hit.at < 30_000) return hit.value as T;
  try {
    const response = await fetch(url, { signal: AbortSignal.timeout(2000) });
    if (!response.ok) return null;
    const value = (await response.json()) as T;
    httpCache.set(url, { at: Date.now(), value });
    return value;
  } catch {
    return null;
  }
}

const getUser = (id: string) => getJson<PublicProfile>(`${USERS_URL}/${id}`);
const getTrail = (id: string) => getJson<TrailLookup>(`${TRAILS_URL}/lookup/${id}`);

async function notify(userId: string, type: string, title: string, body: string): Promise<void> {
  if (!userId) return;
  try {
    await fetch(NOTIFICATIONS_URL, {
      method: 'POST',
      headers: { 'content-type': 'application/json' },
      body: JSON.stringify({ userId, type, title, body }),
      signal: AbortSignal.timeout(2000),
    });
  } catch {
    // Best-effort side effect.
  }
}

async function ingestEvent(userId: string, type: string, extra: Record<string, unknown> = {}): Promise<void> {
  try {
    await fetch(`${STATS_URL}/events`, {
      method: 'POST',
      headers: { 'content-type': 'application/json' },
      body: JSON.stringify({ userId, type, ...extra }),
      signal: AbortSignal.timeout(2000),
    });
  } catch {
    // Best-effort side effect.
  }
}

async function syncTrailStats(targetId: string, payload: { avgRating: number; ratingCount: number; likes: number }): Promise<void> {
  try {
    await fetch(`${TRAILS_URL}/${targetId}/stats`, {
      method: 'PATCH',
      headers: {
        'content-type': 'application/json',
        'x-traillink-internal': INTERNAL_TOKEN,
      },
      body: JSON.stringify(payload),
      signal: AbortSignal.timeout(2000),
    });
  } catch {
    // The trails service will catch up on its next rating update.
  }
}

async function canView(post: Post, viewerId: string | null): Promise<boolean> {
  if (post.visibility === 'public') return true;
  if (!viewerId) return false;
  if (post.authorId === viewerId) return true;
  if (post.visibility === 'followers') {
    const author = await getUser(post.authorId);
    return Boolean(author?.followers?.includes(viewerId));
  }
  if (post.visibility === 'group') {
    const trail = await getTrail(post.trailId);
    return Boolean(trail?.joiners?.includes(viewerId));
  }
  return false;
}

function aggregate(targetType: string, targetId: string) {
  const all = db.ratings.filter(
    (r) => r.targetType === targetType && r.targetId === targetId && r.stars > 0,
  );
  const avg = all.length ? all.reduce((sum, r) => sum + r.stars, 0) / all.length : 0;
  const likes = db.ratings.filter(
    (r) => r.targetType === targetType && r.targetId === targetId && r.liked,
  ).length;
  return { avg: Math.round(avg * 10) / 10, count: all.length, likes };
}

async function rateTarget(
  targetType: string,
  targetId: string,
  userId: string,
  stars: number,
  liked: boolean,
  review: string,
  improvement: string,
) {
  if (targetType === 'post' && !db.posts.some((p) => p.id === targetId)) {
    return { error: 'post not found', status: 404 as const };
  }

  let rating = db.ratings.find(
    (r) => r.targetType === targetType && r.targetId === targetId && r.userId === userId,
  );
  const previousStars = rating?.stars ?? 0;
  const previousLiked = rating?.liked ?? false;
  if (rating) {
    rating.stars = stars;
    rating.liked = liked;
    rating.review = review;
    rating.improvement = improvement;
  } else {
    rating = {
      id: newId(),
      targetType,
      targetId,
      userId,
      stars,
      liked,
      review,
      improvement,
      createdAt: new Date().toISOString(),
    };
    db.ratings.push(rating);
  }

  const totals = aggregate(targetType, targetId);

  if (targetType === 'post') {
    const post = db.posts.find((p) => p.id === targetId)!;
    post.stats.likes = totals.likes;
  }
  save(db);

  if (targetType === 'trail') {
    void syncTrailStats(targetId, {
      avgRating: totals.avg,
      ratingCount: totals.count,
      likes: totals.likes,
    });
  }

  const ownerId =
    targetType === 'post'
      ? db.posts.find((p) => p.id === targetId)?.authorId
      : (await getTrail(targetId))?.creatorId;
  const trail = targetType === 'trail' ? await getTrail(targetId) : null;

  if (ownerId) {
    const starsChanged = previousStars !== stars;
    const likeChanged = previousLiked !== liked;
    if (starsChanged || likeChanged || ownerId !== userId) {
      void (async () => {
        // previousStars lets stats replace the old histogram bucket instead of
        // adding a second one. Like and unlike adjust totalLikes by one.
        if (starsChanged) await ingestEvent(ownerId, 'rating', { stars, previousStars });
        if (likeChanged) await ingestEvent(ownerId, liked ? 'like' : 'unlike');
        if (ownerId === userId) return;
        const actor = await getUser(userId);
        const who = actor?.tag || 'Alguém';
        const title = targetType === 'trail' ? 'Nova avaliação num trilho' : 'Nova interação no teu momento';
        const name = trail?.name || 'o teu conteúdo';
        const text =
          stars > 0
            ? `${who} avaliou ${name} com ${stars} ${stars === 1 ? 'estrela' : 'estrelas'}`
            : `${who} gostou de ${name}`;
        await notify(ownerId, 'rating', title, text);
      })();
    }
  }

  return { rating, aggregate: totals };
}

app.get('/', async (req, res) => {
  const viewerId = uid(req);
  const trailId = String(req.query.trailId || '');
  const type = String(req.query.type || '');
  const sort = String(req.query.sort || 'date');

  let list = db.posts.slice();
  if (trailId) list = list.filter((p) => p.trailId === trailId);
  if (type) list = list.filter((p) => p.type === type);

  const visibilityResults = await Promise.all(list.map((p) => canView(p, viewerId)));
  list = list.filter((_, index) => visibilityResults[index]);

  if (sort === 'likes') list.sort((a, b) => b.stats.likes - a.stats.likes);
  else if (sort === 'views') list.sort((a, b) => b.stats.views - a.stats.views);
  else list.sort((a, b) => b.createdAt.localeCompare(a.createdAt));
  res.json(list);
});

app.post('/', async (req, res) => {
  const me = uid(req);
  if (!me) return res.status(401).json({ error: 'authentication required' });
  const { trailId, type, imageUrl, caption, visibility } = req.body || {};
  if (!trailId || !type) return res.status(400).json({ error: 'trailId and type required' });
  const mode: Visibility =
    visibility === 'followers' || visibility === 'group' ? visibility : 'public';

  if (mode === 'group') {
    const trail = await getTrail(trailId);
    if (trail && !trail.joiners.includes(me)) {
      return res.status(403).json({ error: 'join the trail group before posting to it' });
    }
  }

  const post: Post = {
    id: newId(),
    trailId,
    authorId: me,
    type,
    imageUrl: imageUrl || '',
    caption: caption || '',
    createdAt: new Date().toISOString(),
    stats: { views: 0, likes: 0 },
    visibility: mode,
  };
  db.posts.push(post);
  save(db);
  res.status(201).json(post);

  void (async () => {
    await ingestEvent(me, 'publish');
    const author = await getUser(me);
    const trail = await getTrail(trailId);
    const who = author?.tag || 'Alguém';
    await Promise.all(
      (author?.followers || [])
        .filter((followerId) => followerId !== me)
        .map((followerId) =>
          notify(
            followerId,
            'new_post',
            `Novo momento de ${who}`,
            trail ? `${trail.name}` : 'Novo conteúdo no TrailLink',
          ),
        ),
    );
  })();
});

app.get('/:id/comments', async (req, res) => {
  const post = db.posts.find((p) => p.id === req.params.id);
  if (!post) return res.status(404).json({ error: 'post not found' });
  if (!(await canView(post, uid(req)))) return res.status(403).json({ error: 'forbidden' });
  res.json(db.comments.filter((c) => c.postId === post.id));
});

app.post('/:id/comments', async (req, res) => {
  const me = uid(req);
  if (!me) return res.status(401).json({ error: 'authentication required' });
  const { body } = req.body || {};
  if (!body) return res.status(400).json({ error: 'body required' });
  const post = db.posts.find((p) => p.id === req.params.id);
  if (!post) return res.status(404).json({ error: 'post not found' });
  if (!(await canView(post, me))) return res.status(403).json({ error: 'forbidden' });

  const comment: Comment = {
    id: newId(),
    postId: post.id,
    authorId: me,
    body,
    createdAt: new Date().toISOString(),
  };
  db.comments.push(comment);
  save(db);
  void ingestEvent(post.authorId, 'comment');
  if (post.authorId !== me) {
    void (async () => {
      const actor = await getUser(me);
      await notify(
        post.authorId,
        'comment',
        'Novo comentário',
        `${actor?.tag || 'Alguém'}: ${String(body).slice(0, 90)}`,
      );
    })();
  }
  res.status(201).json(comment);
});

app.post('/:id/rate', async (req, res) => {
  const me = uid(req);
  if (!me) return res.status(401).json({ error: 'authentication required' });
  const { stars, liked, review, improvement } = req.body || {};
  const payload = await rateTarget(
    'post',
    req.params.id,
    me,
    Math.max(0, Math.min(5, Number(stars) || 0)),
    Boolean(liked),
    String(review || '').slice(0, 1200),
    String(improvement || '').slice(0, 1200),
  );
  if ('error' in payload) return res.status(payload.status ?? 400).json({ error: payload.error });
  res.json(payload);
});

// Generic rating for any content (trail or post).
app.post('/rate', async (req, res) => {
  const me = uid(req);
  if (!me) return res.status(401).json({ error: 'authentication required' });
  const { targetType, targetId, stars, liked, review, improvement } = req.body || {};
  if (!targetType || !targetId) {
    return res.status(400).json({ error: 'targetType and targetId required' });
  }
  if (targetType !== 'trail' && targetType !== 'post') {
    return res.status(400).json({ error: 'targetType must be trail or post' });
  }
  const payload = await rateTarget(
    targetType,
    targetId,
    me,
    Math.max(0, Math.min(5, Number(stars) || 0)),
    Boolean(liked),
    String(review || '').slice(0, 1200),
    String(improvement || '').slice(0, 1200),
  );
  if ('error' in payload) return res.status(payload.status ?? 400).json({ error: payload.error });
  res.json(payload);
});

app.get('/rate/me', (req, res) => {
  const me = uid(req);
  if (!me) return res.status(401).json({ error: 'authentication required' });
  const { targetType, targetId } = req.query;
  if (!targetType || !targetId) {
    return res.status(400).json({ error: 'targetType and targetId required' });
  }
  const rating = db.ratings.find(
    (r) =>
      r.targetType === targetType &&
      r.targetId === targetId &&
      r.userId === me,
  );
  res.json({ rating: rating || null });
});

app.get('/reviews', (req, res) => {
  const { targetType, targetId } = req.query;
  if (!targetType || !targetId) {
    return res.status(400).json({ error: 'targetType and targetId required' });
  }
  const totals = aggregate(String(targetType), String(targetId));
  const reviews = db.ratings
    .filter(
      (r) =>
        r.targetType === targetType &&
        r.targetId === targetId &&
        r.stars > 0,
    )
    .sort((a, b) => b.createdAt.localeCompare(a.createdAt));
  res.json({ ...totals, reviews });
});

app.get('/rate', (req, res) => {
  const { targetType, targetId } = req.query;
  if (!targetType || !targetId) {
    return res.status(400).json({ error: 'targetType and targetId required' });
  }
  res.json(aggregate(String(targetType), String(targetId)));
});

async function shareTarget(
  fromUserId: string,
  targetType: string,
  targetId: string,
  toUserId: string,
) {
  const sender = await getUser(fromUserId);
  const who = sender?.tag || 'Alguém';
  let title = 'Conteúdo partilhado contigo';
  let body = `${who} partilhou conteúdo contigo no TrailLink`;
  if (targetType === 'trail') {
    const trail = await getTrail(targetId);
    title = 'Um trilho partilhado contigo';
    body = `${who} partilhou ${trail?.name || 'um trilho'} contigo`;
  } else if (targetType === 'post') {
    title = 'Um momento partilhado contigo';
    body = `${who} partilhou um momento contigo`;
  }
  await notify(toUserId, 'share', title, body);
  await ingestEvent(fromUserId, 'share');
  return { ok: true, from: fromUserId, to: toUserId, targetType, targetId };
}

app.post('/share', async (req, res) => {
  const me = uid(req);
  if (!me) return res.status(401).json({ error: 'authentication required' });
  const { targetType, targetId, toUserId } = req.body || {};
  if (!targetType || !targetId || !toUserId) {
    return res.status(400).json({ error: 'targetType, targetId and toUserId required' });
  }
  if (targetType === 'post' && !db.posts.some((p) => p.id === targetId)) {
    return res.status(404).json({ error: 'post not found' });
  }
  res.json(await shareTarget(me, targetType, targetId, toUserId));
});

app.post('/:id/share', async (req, res) => {
  const me = uid(req);
  if (!me) return res.status(401).json({ error: 'authentication required' });
  const { toUserId } = req.body || {};
  if (!toUserId) return res.status(400).json({ error: 'toUserId required' });
  if (!db.posts.some((p) => p.id === req.params.id)) {
    return res.status(404).json({ error: 'post not found' });
  }
  res.json(await shareTarget(me, 'post', req.params.id, toUserId));
});

app.get('/lists', (req, res) => {
  const ownerId = String(req.query.ownerId || '');
  res.json(ownerId ? db.lists.filter((l) => l.ownerId === ownerId) : db.lists);
});

app.post('/lists', (req, res) => {
  const me = uid(req);
  if (!me) return res.status(401).json({ error: 'authentication required' });
  const { name, trailIds } = req.body || {};
  if (!name) return res.status(400).json({ error: 'name required' });
  const list: FavouriteList = { id: newId(), ownerId: me, name, trailIds: trailIds || [] };
  db.lists.push(list);
  save(db);
  res.status(201).json(list);
});

app.post('/lists/:id/add', (req, res) => {
  const me = uid(req);
  const list = db.lists.find((l) => l.id === req.params.id);
  if (!list) return res.status(404).json({ error: 'list not found' });
  if (me !== list.ownerId) return res.status(403).json({ error: 'forbidden' });
  const { trailId } = req.body || {};
  if (trailId && !list.trailIds.includes(trailId)) list.trailIds.push(trailId);
  save(db);
  res.json(list);
});

const port = Number(process.env.PORT || 8083);
app.listen(port, () => console.log(`posts on :${port}`));
