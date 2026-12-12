import express from 'express';
import cors from 'cors';
import { authUser, hashPassword, signToken, uid, verifyPassword } from '../../shared/auth';
import { newId } from '../../shared/ids';
import { load, save } from '../../shared/store';

interface User {
  id: string;
  username: string;
  tag: string;
  email: string;
  /** Plain demo password from the seed; replaced by passwordHash when the store is loaded. */
  password?: string;
  passwordHash?: string;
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

// Seed passwords (and stores written by older versions) are hashed on load, so no
// plain-text password stays on disk.
let migrated = false;
for (const user of db.users) {
  if (user.password !== undefined) {
    if (!user.passwordHash) user.passwordHash = hashPassword(user.password);
    delete user.password;
    migrated = true;
  }
}
if (migrated) save(db);

const app = express();
app.use(cors());
app.use(express.json());

// Used by the Docker healthcheck (declared first so no other route shadows it).
app.get('/health', (_req, res) => res.json({ status: 'ok', service: 'users' }));

const USERNAME = /^[A-Za-z0-9_.]{3,30}$/;
const EMAIL = /^[^\s@]+@[^\s@]+\.[^\s@]+$/;

const publicUser = (u: User) => {
  const { password: _p, passwordHash: _h, email: _e, ...rest } = u;
  return rest;
};

const findByUsername = (username: string) =>
  db.users.find((u) => u.username.toLowerCase() === username.toLowerCase());

app.post('/register', (req, res) => {
  const { username, email, password, description } = req.body || {};
  if (typeof username !== 'string' || typeof email !== 'string' || typeof password !== 'string') {
    return res.status(400).json({ error: 'username, email and password required' });
  }
  if (!USERNAME.test(username)) {
    return res.status(400).json({ error: 'username must have 3-30 letters, digits, "_" or "."' });
  }
  if (!EMAIL.test(email) || email.length > 200) return res.status(400).json({ error: 'invalid email' });
  if (password.length < 6 || password.length > 200) {
    return res.status(400).json({ error: 'password must have at least 6 characters' });
  }
  if (description !== undefined && (typeof description !== 'string' || description.length > 500)) {
    return res.status(400).json({ error: 'description too long' });
  }
  if (findByUsername(username)) return res.status(409).json({ error: 'username already taken' });

  const user: User = {
    id: newId('u'), username, tag: '@' + username, email, passwordHash: hashPassword(password),
    description: description || '', interests: [], followers: [], following: [],
    createdAt: new Date().toISOString(),
  };
  db.users.push(user);
  save(db);
  res.status(201).json({ token: signToken(user), user: publicUser(user) });
});

app.post('/login', (req, res) => {
  const { username, password } = req.body || {};
  if (typeof username !== 'string' || typeof password !== 'string') {
    return res.status(401).json({ error: 'invalid credentials' });
  }
  const user = findByUsername(username.trim());
  if (!user || !verifyPassword(password, user.passwordHash)) {
    return res.status(401).json({ error: 'invalid credentials' });
  }
  res.json({ token: signToken(user), user: publicUser(user) });
});

/** Who the token belongs to (used by the app to check that a stored session is still valid). */
app.get('/me', (req, res) => {
  const claims = authUser(req);
  const user = claims && db.users.find((u) => u.id === claims.id);
  if (!user) return res.status(401).json({ error: 'authentication required' });
  res.json(publicUser(user));
});

app.get('/', (req, res) => {
  const ids = String(req.query.ids || '')
    .split(',')
    .map((id) => id.trim())
    .filter(Boolean);
  if (ids.length) {
    const wanted = new Set(ids.slice(0, 200));
    return res.json(db.users.filter((u) => wanted.has(u.id)).map(publicUser));
  }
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
  if (!me) return res.status(401).json({ error: 'authentication required' });
  const user = db.users.find((u) => u.id === req.params.id);
  if (!user) return res.status(404).json({ error: 'user not found' });
  if (me !== user.id) return res.status(403).json({ error: 'forbidden' });
  const { description, interests } = req.body || {};
  if (description !== undefined) {
    if (typeof description !== 'string' || description.length > 500) {
      return res.status(400).json({ error: 'description must be a text up to 500 characters' });
    }
    user.description = description;
  }
  if (interests !== undefined) {
    if (
      !Array.isArray(interests) ||
      interests.length > 20 ||
      interests.some((i) => typeof i !== 'string' || i.length > 40)
    ) {
      return res.status(400).json({ error: 'interests must be up to 20 short texts' });
    }
    user.interests = interests.map((i: string) => i.trim()).filter(Boolean);
  }
  save(db);
  res.json(publicUser(user));
});

app.post('/:id/follow', (req, res) => {
  const me = uid(req);
  if (!me) return res.status(401).json({ error: 'authentication required' });
  const follower = db.users.find((u) => u.id === me);
  const target = db.users.find((u) => u.id === req.params.id);
  if (!follower) return res.status(401).json({ error: 'authentication required' });
  if (!target) return res.status(404).json({ error: 'user not found' });
  if (me === target.id) return res.status(400).json({ error: 'cannot follow yourself' });
  if (!follower.following.includes(target.id)) follower.following.push(target.id);
  if (!target.followers.includes(me)) target.followers.push(me);
  save(db);
  res.json({ ok: true });
});

app.post('/:id/unfollow', (req, res) => {
  const me = uid(req);
  if (!me) return res.status(401).json({ error: 'authentication required' });
  const follower = db.users.find((u) => u.id === me);
  const target = db.users.find((u) => u.id === req.params.id);
  if (!follower) return res.status(401).json({ error: 'authentication required' });
  if (!target) return res.status(404).json({ error: 'user not found' });
  follower.following = follower.following.filter((x) => x !== target.id);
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
