import express from 'express';
import cors from 'cors';
import { isInternal, uid } from '../../shared/auth';
import { newId } from '../../shared/ids';
import { load, save } from '../../shared/store';

interface Notification {
  id: string;
  userId: string;
  type: string; // new_trail | new_post | join | message | share | rating | comment
  title: string;
  body: string;
  read: boolean;
  createdAt: string;
}

const seed: Notification[] = [
  {
    id: 'n_1', userId: 'u_ana', type: 'message', title: 'Nova mensagem no grupo',
    body: '@joao_outdoor respondeu em Sintra — Pena Loop',
    read: false, createdAt: '2026-10-13T20:05:00Z',
  },
  {
    id: 'n_2', userId: 'u_ana', type: 'rating', title: 'Nova avaliação no teu trilho',
    body: '@ines_nature avaliou Sintra — Pena Loop com 4 estrelas',
    read: false, createdAt: '2026-10-14T10:00:00Z',
  },
  {
    id: 'n_3', userId: 'u_joao', type: 'new_trail', title: 'Novo trilho perto de ti',
    body: '@ines_nature publicou Algarve — Sete Vales Suspensos',
    read: false, createdAt: '2026-10-22T08:30:00Z',
  },
  {
    id: 'n_4', userId: 'u_club', type: 'join', title: 'Nova pessoa no grupo',
    body: '@ana_trails juntou-se a Serra da Estrela — Torre',
    read: false, createdAt: '2026-10-18T09:00:00Z',
  },
  {
    id: 'n_5', userId: 'u_ines', type: 'share', title: 'Um trilho partilhado contigo',
    body: '@ana_trails partilhou Gerês — Sete Lagoas contigo',
    read: true, createdAt: '2026-10-21T12:00:00Z',
  },
];

const db = load({ notifications: seed });
const app = express();
app.use(cors());
app.use(express.json());

// Used by the Docker healthcheck (declared first so no other route shadows it).
app.get('/health', (_req, res) => res.json({ status: 'ok', service: 'notifications' }));

app.get('/', (req, res) => {
  const me = uid(req);
  if (!me) return res.status(401).json({ error: 'authentication required' });
  const mine = db.notifications
    .filter((n) => n.userId === me)
    .sort((a, b) => b.createdAt.localeCompare(a.createdAt));
  res.json(mine);
});

// Called by other services to push a notification to a user (internal only:
// the gateway strips the internal header, so the app cannot create notifications).
app.post('/', (req, res) => {
  if (!isInternal(req)) return res.status(403).json({ error: 'forbidden' });
  const { userId, type, title, body } = req.body || {};
  if (typeof userId !== 'string' || typeof type !== 'string' || typeof title !== 'string' || !userId || !type || !title) {
    return res.status(400).json({ error: 'userId, type and title required' });
  }
  const n: Notification = {
    id: newId('n'), userId, type, title: title.slice(0, 120), body: String(body || '').slice(0, 300), read: false,
    createdAt: new Date().toISOString(),
  };
  db.notifications.push(n);
  save(db);
  res.status(201).json(n);
});

app.post('/:id/read', (req, res) => {
  const me = uid(req);
  if (!me) return res.status(401).json({ error: 'authentication required' });
  const n = db.notifications.find((x) => x.id === req.params.id);
  if (!n) return res.status(404).json({ error: 'not found' });
  if (n.userId !== me) return res.status(403).json({ error: 'forbidden' });
  n.read = true;
  save(db);
  res.json(n);
});

const port = Number(process.env.PORT || 8085);
app.listen(port, () => console.log(`notifications on :${port}`));
