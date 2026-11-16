import express from 'express';
import cors from 'cors';
import { load, save } from './store';

interface Waypoint {
  index: number;
  lat: number;
  lng: number;
  label: string;
}

interface Trail {
  id: string;
  creatorId: string;
  name: string;
  area: string;
  category: string; // hiking | trail-running | cycling | mountaineering | family
  difficulty: string; // easy | moderate | hard
  description: string;
  waypoints: Waypoint[];
  distanceKm: number;
  elevationGainM: number;
  permission: string; // open | friends | broadcast
  createdAt: string;
  stats: { views: number; likes: number; avgRating: number; ratingCount: number };
  joiners: string[];
  coverUrl: string;
}

const seed: Trail[] = [
  {
    id: 't_sintra', creatorId: 'u_ana', name: 'Sintra — Pena Loop', area: 'Sintra',
    category: 'hiking', difficulty: 'moderate',
    description: 'Circuito pela mata da Pena, subida ao Palácio da Pena e passagem pelo Castelo dos Mouros. Um clássico com nevoeiro, floresta e vistas sobre a vila.',
    waypoints: [
      { index: 0, lat: 38.7875, lng: -9.3905, label: 'Início — centro de Sintra' },
      { index: 1, lat: 38.7875, lng: -9.398, label: 'Palácio da Pena' },
      { index: 2, lat: 38.792, lng: -9.389, label: 'Castelo dos Mouros' },
      { index: 3, lat: 38.7875, lng: -9.3905, label: 'Fim — de volta ao centro' },
    ],
    distanceKm: 8.4, elevationGainM: 360, permission: 'broadcast',
    createdAt: '2026-10-12T10:00:00Z',
    stats: { views: 412, likes: 38, avgRating: 4.5, ratingCount: 2 },
    joiners: ['u_ana', 'u_joao', 'u_ines'],
    coverUrl: 'https://picsum.photos/seed/traillink-sintra/1200/800',
  },
  {
    id: 't_geres', creatorId: 'u_ana', name: 'Gerês — Sete Lagoas', area: 'Gerês',
    category: 'hiking', difficulty: 'hard',
    description: 'O clássico que liga as lagoas glaciares do Gerês. Cascatas, granito e subidas que pedem tempo e água a sério.',
    waypoints: [
      { index: 0, lat: 41.726, lng: -8.164, label: 'Início — Campo do Gerês' },
      { index: 1, lat: 41.73, lng: -8.16, label: 'Lagoa 1' },
      { index: 2, lat: 41.735, lng: -8.155, label: 'Lagoa 7' },
      { index: 3, lat: 41.726, lng: -8.164, label: 'Fim' },
    ],
    distanceKm: 15.2, elevationGainM: 780, permission: 'open',
    createdAt: '2026-10-05T09:00:00Z',
    stats: { views: 690, likes: 71, avgRating: 4.9, ratingCount: 1 },
    joiners: ['u_ana', 'u_club'],
    coverUrl: 'https://picsum.photos/seed/traillink-geres/1200/800',
  },
  {
    id: 't_arrabida', creatorId: 'u_club', name: 'Arrábida — Portinho', area: 'Arrábida',
    category: 'family', difficulty: 'easy',
    description: 'Caminhada suave sobre o Portinho da Arrábida, entre vegetação mediterrânica e o azul do Atlântico. Boa para ir em família.',
    waypoints: [
      { index: 0, lat: 38.477, lng: -9.0, label: 'Início — praia do Portinho' },
      { index: 1, lat: 38.48, lng: -8.995, label: 'Miradouro' },
      { index: 2, lat: 38.477, lng: -9.0, label: 'Fim' },
    ],
    distanceKm: 3.1, elevationGainM: 90, permission: 'open',
    createdAt: '2026-09-20T08:00:00Z',
    stats: { views: 230, likes: 24, avgRating: 4.2, ratingCount: 0 },
    joiners: ['u_club'],
    coverUrl: 'https://picsum.photos/seed/traillink-arrabida/1200/800',
  },
  {
    id: 't_levada', creatorId: 'u_joao', name: 'Madeira — Caldeirão Verde', area: 'Madeira',
    category: 'hiking', difficulty: 'easy',
    description: 'Levada famosa pela floresta laurissilva até à cascata do Caldeirão Verde. Túneis, musgo e água por todo o lado.',
    waypoints: [
      { index: 0, lat: 32.733, lng: -16.937, label: 'Início — Queimadas' },
      { index: 1, lat: 32.735, lng: -16.93, label: 'Caldeirão Verde' },
      { index: 2, lat: 32.733, lng: -16.937, label: 'Fim' },
    ],
    distanceKm: 13.0, elevationGainM: 100, permission: 'open',
    createdAt: '2026-09-30T07:00:00Z',
    stats: { views: 540, likes: 60, avgRating: 4.8, ratingCount: 0 },
    joiners: ['u_joao'],
    coverUrl: 'https://picsum.photos/seed/traillink-levada/1200/800',
  },
  {
    id: 't_estrela', creatorId: 'u_club', name: 'Serra da Estrela — Torre', area: 'Serra da Estrela',
    category: 'mountaineering', difficulty: 'hard',
    description: 'Subida ao ponto mais alto de Portugal continental, a 1993 m. Verificar sempre a meteorologia e levar camadas extra.',
    waypoints: [
      { index: 0, lat: 40.32, lng: -7.61, label: 'Início — Penhas da Saúde' },
      { index: 1, lat: 40.321, lng: -7.612, label: 'Torre (1993 m)' },
      { index: 2, lat: 40.32, lng: -7.61, label: 'Fim' },
    ],
    distanceKm: 9.6, elevationGainM: 620, permission: 'friends',
    createdAt: '2026-10-18T06:00:00Z',
    stats: { views: 180, likes: 19, avgRating: 5.0, ratingCount: 1 },
    joiners: ['u_club', 'u_ana'],
    coverUrl: 'https://picsum.photos/seed/traillink-estrela/1200/800',
  },
  {
    id: 't_suspensos', creatorId: 'u_ines', name: 'Algarve — Sete Vales Suspensos', area: 'Lagoa',
    category: 'hiking', difficulty: 'easy',
    description: 'Passadiços e falésias douradas entre Praia da Marinha e Vale Centeanes. Fazer cedo para evitar o calor e as multidões.',
    waypoints: [
      { index: 0, lat: 37.0896, lng: -8.4128, label: 'Início — Praia da Marinha' },
      { index: 1, lat: 37.0935, lng: -8.4065, label: 'Miradouro do Arco' },
      { index: 2, lat: 37.101, lng: -8.396, label: 'Vale Centeanes' },
    ],
    distanceKm: 5.8, elevationGainM: 210, permission: 'open',
    createdAt: '2026-10-22T08:30:00Z',
    stats: { views: 318, likes: 46, avgRating: 4.0, ratingCount: 1 },
    joiners: ['u_ines', 'u_ana'],
    coverUrl: 'https://picsum.photos/seed/traillink-suspensos/1200/800',
  },
];

const db = load({ trails: seed });
const app = express();
app.use(cors());
app.use(express.json({ limit: '10mb' }));

const USERS_URL = process.env.USERS_URL || 'http://localhost:8081';
const NOTIFICATIONS_URL = process.env.NOTIFICATIONS_URL || 'http://localhost:8085';
const STATS_URL = process.env.STATS_URL || 'http://localhost:8086';
const INTERNAL_TOKEN = process.env.INTERNAL_TOKEN || 'traillink-internal';

function uid(req: express.Request): string | null {
  const h = req.headers.authorization || '';
  if (!h.startsWith('Bearer ')) return null;
  try {
    return JSON.parse(Buffer.from(h.slice(7), 'base64url').toString()).id ?? null;
  } catch {
    return null;
  }
}

function haversine(a: { lat: number; lng: number }, b: { lat: number; lng: number }): number {
  const R = 6371;
  const dLat = ((b.lat - a.lat) * Math.PI) / 180;
  const dLng = ((b.lng - a.lng) * Math.PI) / 180;
  const s =
    Math.sin(dLat / 2) ** 2 +
    Math.cos((a.lat * Math.PI) / 180) * Math.cos((b.lat * Math.PI) / 180) * Math.sin(dLng / 2) ** 2;
  return R * 2 * Math.asin(Math.sqrt(s));
}

function pathDistance(waypoints: Waypoint[]): number {
  let d = 0;
  for (let i = 1; i < waypoints.length; i++) d += haversine(waypoints[i - 1], waypoints[i]);
  return Math.round(d * 10) / 10;
}

const newId = () => 't_' + Math.random().toString(36).slice(2, 8);

async function getJson<T>(url: string): Promise<T | null> {
  try {
    const response = await fetch(url, { signal: AbortSignal.timeout(2000) });
    if (!response.ok) return null;
    return (await response.json()) as T;
  } catch {
    return null;
  }
}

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
    // Notifications are best-effort: a trail must still be created if that
    // microservice is temporarily down (graceful degradation).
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
    // Statistics are eventually consistent and must not block writes.
  }
}

async function notifyFollowers(authorId: string, trail: Trail): Promise<void> {
  const profile = await getJson<{ tag?: string; followers?: string[] }>(`${USERS_URL}/${authorId}`);
  if (!profile?.followers?.length) return;
  const who = profile.tag || 'Alguém';
  await Promise.all(
    profile.followers
      .filter((followerId) => followerId !== authorId)
      .map((followerId) =>
        notify(
          followerId,
          'new_trail',
          `Novo trilho de ${who}`,
          `${trail.name} — ${trail.area}`,
        ),
      ),
  );
}

app.get('/', (req, res) => {
  const q = String(req.query.q || '').toLowerCase();
  const category = String(req.query.category || '');
  const area = String(req.query.area || '').toLowerCase();
  const sort = String(req.query.sort || 'date');
  const lat = parseFloat(String(req.query.lat || ''));
  const lng = parseFloat(String(req.query.lng || ''));
  const radius = parseFloat(String(req.query.radius || '25'));

  let list = db.trails.slice();

  if (q) {
    list = list.filter(
      (t) =>
        t.name.toLowerCase().includes(q) ||
        t.area.toLowerCase().includes(q) ||
        t.description.toLowerCase().includes(q)
    );
  }
  if (category) list = list.filter((t) => t.category === category);
  if (area) list = list.filter((t) => t.area.toLowerCase().includes(area));

  // "Near me": filter by distance from the client's coordinates to the first waypoint.
  if (!Number.isNaN(lat) && !Number.isNaN(lng)) {
    list = list.filter((t) => {
      const start = t.waypoints[0];
      return start && haversine({ lat, lng }, start) <= radius;
    });
  }

  switch (sort) {
    case 'rating':
      list.sort((a, b) => b.stats.avgRating - a.stats.avgRating);
      break;
    case 'views':
      list.sort((a, b) => b.stats.views - a.stats.views);
      break;
    case 'likes':
      list.sort((a, b) => b.stats.likes - a.stats.likes);
      break;
    default:
      list.sort((a, b) => b.createdAt.localeCompare(a.createdAt));
  }

  res.json(list);
});

app.get('/area/:name', (req, res) => {
  const name = req.params.name.toLowerCase();
  res.json(db.trails.filter((t) => t.area.toLowerCase().includes(name)));
});

// Lightweight, side-effect-free lookup used by posts and chat for permission checks.
app.get('/lookup/:id', (req, res) => {
  const trail = db.trails.find((t) => t.id === req.params.id);
  if (!trail) return res.status(404).json({ error: 'trail not found' });
  res.json({
    id: trail.id,
    name: trail.name,
    creatorId: trail.creatorId,
    permission: trail.permission,
    joiners: trail.joiners,
  });
});

app.get('/:id', (req, res) => {
  const trail = db.trails.find((t) => t.id === req.params.id);
  if (!trail) return res.status(404).json({ error: 'trail not found' });
  trail.stats.views += 1;
  save(db);
  void ingestEvent(trail.creatorId, 'view');
  res.json(trail);
});

app.post('/', (req, res) => {
  const me = uid(req);
  if (!me) return res.status(401).json({ error: 'authentication required' });
  const { name, area, category, difficulty, description, waypoints, permission, coverUrl } = req.body || {};
  if (!name || !area || !category || !waypoints || waypoints.length < 2) {
    return res.status(400).json({ error: 'name, area, category and at least 2 waypoints required' });
  }
  const trail: Trail = {
    id: newId(), creatorId: me, name, area, category, difficulty: difficulty || 'moderate',
    description: description || '', waypoints, distanceKm: pathDistance(waypoints),
    elevationGainM: Number(req.body.elevationGainM || 0), permission: permission || 'open',
    createdAt: new Date().toISOString(),
    stats: { views: 0, likes: 0, avgRating: 0, ratingCount: 0 },
    joiners: [me],
    coverUrl: coverUrl || '',
  };
  db.trails.push(trail);
  save(db);
  void ingestEvent(me, 'publish');
  void notifyFollowers(me, trail);
  res.status(201).json(trail);
});

app.put('/:id', (req, res) => {
  const me = uid(req);
  const trail = db.trails.find((t) => t.id === req.params.id);
  if (!trail) return res.status(404).json({ error: 'trail not found' });
  if (me !== trail.creatorId) return res.status(403).json({ error: 'forbidden' });
  if (req.body.name !== undefined) trail.name = req.body.name;
  if (req.body.description !== undefined) trail.description = req.body.description;
  if (req.body.waypoints !== undefined) {
    trail.waypoints = req.body.waypoints;
    trail.distanceKm = pathDistance(req.body.waypoints);
  }
  if (req.body.permission !== undefined) trail.permission = req.body.permission;
  if (req.body.coverUrl !== undefined) trail.coverUrl = req.body.coverUrl;
  save(db);
  res.json(trail);
});

// Internal callback from the posts service after a trail rating changes.
app.patch('/:id/stats', (req, res) => {
  if (req.headers['x-traillink-internal'] !== INTERNAL_TOKEN) {
    return res.status(403).json({ error: 'forbidden' });
  }
  const trail = db.trails.find((t) => t.id === req.params.id);
  if (!trail) return res.status(404).json({ error: 'trail not found' });
  const { avgRating, ratingCount, likes } = req.body || {};
  if (avgRating !== undefined) trail.stats.avgRating = Number(avgRating);
  if (ratingCount !== undefined) trail.stats.ratingCount = Number(ratingCount);
  if (likes !== undefined) trail.stats.likes = Number(likes);
  save(db);
  res.json(trail);
});

app.post('/:id/join', (req, res) => {
  const me = uid(req);
  const trail = db.trails.find((t) => t.id === req.params.id);
  if (!me || !trail) return res.status(404).json({ error: 'not found' });
  if (!trail.joiners.includes(me)) {
    trail.joiners.push(me);
    save(db);
    if (trail.creatorId !== me) {
      void (async () => {
        const profile = await getJson<{ tag?: string }>(`${USERS_URL}/${me}`);
        await notify(
          trail.creatorId,
          'join',
          'Nova pessoa no grupo',
          `${profile?.tag || 'Alguém'} juntou-se a ${trail.name}`,
        );
      })();
    }
  }
  res.json(trail);
});

const port = Number(process.env.PORT || 8082);
app.listen(port, () => console.log(`trails on :${port}`));
