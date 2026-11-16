import express from 'express';
import cors from 'cors';
import { load, save } from './store';

interface User {
  id: string;
  username: string;
  tag: string;
  email: string;
  password?: string;
  description: string;
  avatarUrl?: string;
  interests: string[];
  followers: string[];
  following: string[];
  createdAt: string;
}

const seed: User[] = [
  {
    id: 'u_ana', username: 'ana_trails', tag: '@ana_trails', email: 'ana@example.com', password: 'ana123',
    description: 'Caminhante de fim de semana. Sintra, Gerês e tudo o que tenha horizonte.',
    avatarUrl: 'https://picsum.photos/seed/traillink-ana/200/200',
    interests: ['Caminhada', 'Fotografia', 'Natureza'],
    followers: ['u_joao', 'u_ines'], following: ['u_club'], createdAt: '2026-09-01T09:00:00Z',
  },
  {
    id: 'u_joao', username: 'joao_outdoor', tag: '@joao_outdoor', email: 'joao@example.com', password: 'joao123',
    description: 'Trail runner. Sempre à procura do próximo nascer do sol.',
    avatarUrl: 'https://picsum.photos/seed/traillink-joao/200/200',
    interests: ['Trail running', 'Montanhismo'],
    followers: ['u_ines'], following: ['u_ana', 'u_club'], createdAt: '2026-09-05T09:00:00Z',
  },
  {
    id: 'u_club', username: 'estrela_club', tag: '@estrela_club', email: 'club@example.com', password: 'club123',
    description: 'Estrela Hiking Club — caminhadas guiadas na Serra da Estrela.',
    avatarUrl: 'https://picsum.photos/seed/traillink-club/200/200',
    interests: ['Caminhada', 'Montanhismo', 'Família'],
    followers: ['u_ana', 'u_joao'], following: [], createdAt: '2026-08-15T09:00:00Z',
  },
  {
    id: 'u_ines', username: 'ines_nature', tag: '@ines_nature', email: 'ines@example.com', password: 'ines123',
    description: 'Fotógrafa de natureza. Costa alentejana e algarvia, quase sempre a pé.',
    avatarUrl: 'https://picsum.photos/seed/traillink-ines/200/200',
    interests: ['Fotografia', 'Caminhada', 'Ciclismo'],
    followers: ['u_ana'], following: ['u_ana', 'u_joao'], createdAt: '2026-09-18T09:00:00Z',
  },
];

const db = load({ users: seed });
const app = express();
app.use(cors());
app.use(express.json());

const publicUser = (u: User) => {
  const { password: _p, email: _e, ...rest } = u as User & { password?: string };
  return rest;
};

function uid(req: express.Request): string | null {
  const h = req.headers.authorization || '';
  if (!h.startsWith('Bearer ')) return null;
  try {
    const payload = JSON.parse(Buffer.from(h.slice(7), 'base64url').toString());
    return payload.id ?? null;
  } catch {
    return null;
  }
}

const newId = () => 'u_' + Math.random().toString(36).slice(2, 8);

app.post('/register', (req, res) => {
  const { username, email, password, description } = req.body || {};
  if (!username || !email || !password) {
    return res.status(400).json({ error: 'username, email and password required' });
  }
  if (db.users.some((u) => u.username === username)) {
    return res.status(409).json({ error: 'username already taken' });
  }
  const user: User = {
    id: newId(), username, tag: '@' + username, email, password,
    description: description || '', interests: [], followers: [], following: [],
    createdAt: new Date().toISOString(),
  };
  db.users.push(user);
  save(db);
  const token = Buffer.from(JSON.stringify({ id: user.id, username: user.username })).toString('base64url');
  res.status(201).json({ token, user: publicUser(user) });
});

app.post('/login', (req, res) => {
  const { username, password } = req.body || {};
  const user = db.users.find((u) => u.username === username && u.password === password);
  if (!user) return res.status(401).json({ error: 'invalid credentials' });
  const token = Buffer.from(JSON.stringify({ id: user.id, username: user.username })).toString('base64url');
  res.json({ token, user: publicUser(user) });
});

app.get('/', (req, res) => {
  const q = String(req.query.q || '').toLowerCase();
  const users = q
    ? db.users.filter(
        (u) =>
          u.username.toLowerCase().includes(q) ||
          u.tag.toLowerCase().includes(q) ||
          u.description.toLowerCase().includes(q)
      )
    : db.users;
  res.json(users.map(publicUser));
});

app.get('/:id', (req, res) => {
  const user = db.users.find((u) => u.id === req.params.id);
  if (!user) return res.status(404).json({ error: 'user not found' });
  res.json(publicUser(user));
});

app.put('/:id', (req, res) => {
  const me = uid(req);
  const user = db.users.find((u) => u.id === req.params.id);
  if (!user) return res.status(404).json({ error: 'user not found' });
  if (me !== user.id) return res.status(403).json({ error: 'forbidden' });
  if (req.body.description !== undefined) user.description = req.body.description;
  if (req.body.interests !== undefined) user.interests = req.body.interests;
  save(db);
  res.json(publicUser(user));
});

app.post('/:id/follow', (req, res) => {
  const me = uid(req);
  const target = db.users.find((u) => u.id === req.params.id);
  if (!me || !target) return res.status(404).json({ error: 'not found' });
  if (me === target.id) return res.status(400).json({ error: 'cannot follow yourself' });
  const follower = db.users.find((u) => u.id === me);
  if (follower && !follower.following.includes(target.id)) follower.following.push(target.id);
  if (!target.followers.includes(me)) target.followers.push(me);
  save(db);
  res.json({ ok: true });
});

app.post('/:id/unfollow', (req, res) => {
  const me = uid(req);
  const target = db.users.find((u) => u.id === req.params.id);
  if (!me || !target) return res.status(404).json({ error: 'not found' });
  const follower = db.users.find((u) => u.id === me);
  if (follower) follower.following = follower.following.filter((x) => x !== target.id);
  target.followers = target.followers.filter((x) => x !== me);
  save(db);
  res.json({ ok: true });
});

app.get('/:id/followers', (req, res) => {
  const u = db.users.find((x) => x.id === req.params.id);
  res.json(u ? u.followers : []);
});

app.get('/:id/following', (req, res) => {
  const u = db.users.find((x) => x.id === req.params.id);
  res.json(u ? u.following : []);
});

const port = Number(process.env.PORT || 8081);
app.listen(port, () => console.log(`users on :${port}`));
