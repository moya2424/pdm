import express from 'express';
import cors from 'cors';
import { load, save } from './store';

interface Member {
  id: string;
  tag: string;
  role: 'creator' | 'member';
}

interface Conversation {
  id: string;
  trailId: string;
  creatorId: string;
  permission: 'open' | 'friends' | 'broadcast';
  members: Member[];
  messages: Message[];
}

interface Message {
  id: string;
  authorId: string;
  authorTag: string;
  body: string;
  createdAt: string;
}

const seed: Conversation[] = [
  {
    id: 'g_t1', trailId: 't_sintra', creatorId: 'u_ana', permission: 'broadcast',
    members: [
      { id: 'u_ana', tag: '@ana_trails', role: 'creator' },
      { id: 'u_joao', tag: '@joao_outdoor', role: 'member' },
      { id: 'u_ines', tag: '@ines_nature', role: 'member' },
    ],
    messages: [
      { id: 'm_1', authorId: 'u_ana', authorTag: '@ana_trails', body: 'Bem-vindos! Encontro às 8h no centro de Sintra.', createdAt: '2026-10-13T20:00:00Z' },
      { id: 'm_2', authorId: 'u_joao', authorTag: '@joao_outdoor', body: 'Combinado. Levo café para o início.', createdAt: '2026-10-13T20:05:00Z' },
    ],
  },
  {
    id: 'g_t2', trailId: 't_geres', creatorId: 'u_ana', permission: 'open',
    members: [
      { id: 'u_ana', tag: '@ana_trails', role: 'creator' },
      { id: 'u_club', tag: '@estrela_club', role: 'member' },
    ],
    messages: [
      { id: 'm_3', authorId: 'u_ana', authorTag: '@ana_trails', body: 'Quem vem ao Gerês no próximo fim de semana?', createdAt: '2026-10-15T18:30:00Z' },
    ],
  },
  {
    id: 'g_t3', trailId: 't_suspensos', creatorId: 'u_ines', permission: 'open',
    members: [
      { id: 'u_ines', tag: '@ines_nature', role: 'creator' },
      { id: 'u_ana', tag: '@ana_trails', role: 'member' },
    ],
    messages: [
      { id: 'm_4', authorId: 'u_ines', authorTag: '@ines_nature', body: 'Vou repetir no domingo ao nascer do sol. Alguém se junta?', createdAt: '2026-10-25T09:00:00Z' },
    ],
  },
];

const db = load({ conversations: seed });
const app = express();
app.use(cors());
app.use(express.json());

const USERS_URL = process.env.USERS_URL || 'http://localhost:8081';
const TRAILS_URL = process.env.TRAILS_URL || 'http://localhost:8082';
const NOTIFICATIONS_URL = process.env.NOTIFICATIONS_URL || 'http://localhost:8085';

interface PublicProfile {
  id: string;
  tag: string;
  username: string;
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

async function getJson<T>(url: string): Promise<T | null> {
  try {
    const response = await fetch(url, { signal: AbortSignal.timeout(2000) });
    if (!response.ok) return null;
    return (await response.json()) as T;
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
    // Best-effort.
  }
}

// List the conversations the current user belongs to.
app.get('/', (req, res) => {
  const me = uid(req);
  if (!me) return res.status(401).json({ error: 'authentication required' });
  res.json(db.conversations.filter((c) => c.members.some((m) => m.id === me)));
});

// Get or auto-create the conversation for a trail. Only trail members may open it.
app.get('/trail/:trailId', async (req, res) => {
  const me = uid(req);
  if (!me) return res.status(401).json({ error: 'authentication required' });

  let conv = db.conversations.find((c) => c.trailId === req.params.trailId);
  const trail = await getTrail(req.params.trailId);
  if (trail && !trail.joiners.includes(me)) {
    return res.status(403).json({ error: 'join the trail before opening its group' });
  }

  if (!conv) {
    const creatorId = trail?.creatorId || me;
    const creatorProfile = await getUser(creatorId);
    const meProfile = await getUser(me);
    const members: Member[] = [
      {
        id: creatorId,
        tag: creatorProfile?.tag || '@creator',
        role: 'creator',
      },
    ];
    if (me !== creatorId) {
      members.push({ id: me, tag: meProfile?.tag || '@you', role: 'member' });
    }
    conv = {
      id: newId(),
      trailId: req.params.trailId,
      creatorId,
      permission: 'open',
      members,
      messages: [],
    };
    db.conversations.push(conv);
    save(db);
  } else if (!conv.members.some((m) => m.id === me)) {
    const profile = await getUser(me);
    conv.members.push({ id: me, tag: profile?.tag || '@you', role: 'member' });
    save(db);
  }
  res.json(conv);
});

app.post('/:id/join', async (req, res) => {
  const me = uid(req);
  const tag = (req.body && req.body.tag) || 'you';
  const conv = db.conversations.find((c) => c.id === req.params.id);
  if (!me || !conv) return res.status(404).json({ error: 'not found' });
  if (!conv.members.some((m) => m.id === me)) {
    conv.members.push({ id: me, tag, role: 'member' });
    save(db);
    if (conv.creatorId !== me) {
      const profile = await getUser(me);
      await notify(
        conv.creatorId,
        'join',
        'Nova pessoa no grupo',
        `${profile?.tag || tag} entrou na conversa do trilho`,
      );
    }
  }
  res.json(conv);
});

app.get('/:id/messages', (req, res) => {
  const conv = db.conversations.find((c) => c.id === req.params.id);
  if (!conv) return res.status(404).json({ error: 'not found' });
  res.json(conv.messages);
});

app.post('/:id/messages', async (req, res) => {
  const me = uid(req);
  const conv = db.conversations.find((c) => c.id === req.params.id);
  if (!me || !conv) return res.status(404).json({ error: 'not found' });

  const member = conv.members.find((m) => m.id === me);
  const canPost =
    conv.permission === 'open' ||
    conv.permission === 'friends' ||
    (conv.permission === 'broadcast' && member?.role === 'creator');
  if (!member) return res.status(403).json({ error: 'not a member' });
  if (!canPost) return res.status(403).json({ error: 'broadcast mode: only the creator can post' });

  const { body } = req.body || {};
  if (!body) return res.status(400).json({ error: 'body required' });
  const msg: Message = {
    id: newId(),
    authorId: me,
    authorTag: member.tag,
    body,
    createdAt: new Date().toISOString(),
  };
  conv.messages.push(msg);
  save(db);
  res.status(201).json(msg);

  const trail = await getTrail(conv.trailId);
  await Promise.all(
    conv.members
      .filter((m) => m.id !== me)
      .map((m) =>
        notify(
          m.id,
          'message',
          'Nova mensagem no grupo',
          `${member.tag} em ${trail?.name || 'um trilho'}: ${String(body).slice(0, 80)}`,
        ),
      ),
  );
});

// Add a member by their @tag (creator only).
app.post('/:id/members', (req, res) => {
  const me = uid(req);
  const conv = db.conversations.find((c) => c.id === req.params.id);
  if (!me || !conv) return res.status(404).json({ error: 'not found' });
  if (me !== conv.creatorId) return res.status(403).json({ error: 'only the creator can add members' });
  const { tag, userId } = req.body || {};
  if (!tag) return res.status(400).json({ error: 'tag required' });
  const id = userId || tag.replace(/^@/, '');
  if (!conv.members.some((m) => m.id === id)) {
    conv.members.push({ id, tag, role: 'member' });
  }
  save(db);
  res.json(conv);
});

// Remove a member (creator only).
app.delete('/:id/members/:memberId', (req, res) => {
  const me = uid(req);
  const conv = db.conversations.find((c) => c.id === req.params.id);
  if (!me || !conv) return res.status(404).json({ error: 'not found' });
  if (me !== conv.creatorId) return res.status(403).json({ error: 'only the creator can remove members' });
  conv.members = conv.members.filter((m) => m.id !== req.params.memberId);
  save(db);
  res.json(conv);
});

// Set the conversation permission (creator only).
app.put('/:id/permission', (req, res) => {
  const me = uid(req);
  const conv = db.conversations.find((c) => c.id === req.params.id);
  if (!me || !conv) return res.status(404).json({ error: 'not found' });
  if (me !== conv.creatorId) return res.status(403).json({ error: 'only the creator can change permissions' });
  const { permission } = req.body || {};
  if (permission === 'open' || permission === 'friends' || permission === 'broadcast') {
    conv.permission = permission;
    save(db);
  }
  res.json(conv);
});

const port = Number(process.env.PORT || 8084);
app.listen(port, () => console.log(`chat on :${port}`));
