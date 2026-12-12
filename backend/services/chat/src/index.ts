import express from 'express';
import cors from 'cors';
import { authUser, uid } from '../../shared/auth';
import { callInternal, fetchJson, getJson, notify } from '../../shared/http';
import { findIdempotent, idempotencyKey, IdempotencyStore, rememberIdempotent } from '../../shared/idempotency';
import { newId } from '../../shared/ids';
import { load, save } from '../../shared/store';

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

const db = load<{ conversations: Conversation[]; idempotency?: IdempotencyStore }>({ conversations: seed });
db.idempotency ??= {};
const idempotency = db.idempotency;

const app = express();
app.use(cors());
app.use(express.json());

// Used by the Docker healthcheck (declared first so no other route shadows it).
app.get('/health', (_req, res) => res.json({ status: 'ok', service: 'chat' }));

const USERS_URL = process.env.USERS_URL || 'http://localhost:8081';
const TRAILS_URL = process.env.TRAILS_URL || 'http://localhost:8082';

const PERMISSIONS = ['open', 'friends', 'broadcast'] as const;
type Permission = (typeof PERMISSIONS)[number];

interface PublicProfile {
  id: string;
  tag: string;
  username: string;
}

interface TrailLookup {
  id: string;
  name: string;
  creatorId: string;
  permission: string;
  joiners: string[];
  blocked: string[];
}

const getTrailName = async (trailId: string) =>
  (await getJson<TrailLookup>(`${TRAILS_URL}/lookup/${trailId}`))?.name;

const unavailable = (res: express.Response, service: string) =>
  res.status(503).json({ error: 'service_unavailable', service });

const asPermission = (value: string): Permission =>
  (PERMISSIONS as readonly string[]).includes(value) ? (value as Permission) : 'open';

/**
 * Membership rules (the trail, in the trails service, is the source of truth):
 *  - only people who joined the trail can open its group;
 *  - "Amigos" restricts who can join the trail (people the creator follows);
 *  - "Anúncios" lets only the creator post;
 *  - a member removed by the creator is blocked on the trail and cannot come back
 *    unless the creator adds them again.
 */

// List the conversations the current user belongs to.
app.get('/', (req, res) => {
  const me = uid(req);
  if (!me) return res.status(401).json({ error: 'authentication required' });
  res.json(db.conversations.filter((c) => c.members.some((m) => m.id === me)));
});

// Get (or create, the first time) the conversation of a trail. Only trail members may open it.
app.get('/trail/:trailId', async (req, res) => {
  const claims = authUser(req);
  if (!claims) return res.status(401).json({ error: 'authentication required' });
  const me = claims.id;

  const lookup = await fetchJson<TrailLookup>(`${TRAILS_URL}/lookup/${encodeURIComponent(req.params.trailId)}`);
  if (lookup.status === 404) return res.status(404).json({ error: 'trail not found' });
  if (!lookup.data) return unavailable(res, 'trails');
  const trail = lookup.data;
  if (!trail.joiners.includes(me)) {
    return res.status(403).json({ error: 'join the trail before opening its group' });
  }

  let conv = db.conversations.find((c) => c.trailId === trail.id);
  if (!conv) {
    const creatorProfile = await getJson<PublicProfile>(`${USERS_URL}/${trail.creatorId}`);
    const members: Member[] = [
      { id: trail.creatorId, tag: creatorProfile?.tag || '@criador', role: 'creator' },
    ];
    conv = {
      id: newId('g'),
      trailId: trail.id,
      creatorId: trail.creatorId,
      // The group starts with the permission chosen when the trail was created.
      permission: asPermission(trail.permission),
      members,
      messages: [],
    };
    db.conversations.push(conv);
  }
  if (!conv.members.some((m) => m.id === me)) {
    conv.members.push({ id: me, tag: '@' + claims.username, role: 'member' });
  }
  save(db);
  res.json(conv);
});

app.post('/:id/join', async (req, res) => {
  const claims = authUser(req);
  if (!claims) return res.status(401).json({ error: 'authentication required' });
  const me = claims.id;
  const conv = db.conversations.find((c) => c.id === req.params.id);
  if (!conv) return res.status(404).json({ error: 'conversation not found' });
  if (conv.members.some((m) => m.id === me)) return res.json(conv);

  const lookup = await fetchJson<TrailLookup>(`${TRAILS_URL}/lookup/${conv.trailId}`);
  if (!lookup.data) return lookup.status === 404 ? res.status(404).json({ error: 'trail not found' }) : unavailable(res, 'trails');
  if (lookup.data.blocked.includes(me)) {
    return res.status(403).json({ error: 'the creator removed you from this group' });
  }
  if (!lookup.data.joiners.includes(me)) {
    return res.status(403).json({ error: 'join the trail before joining its group' });
  }
  // The tag always comes from the signed token, never from the request body.
  const tag = '@' + claims.username;
  conv.members.push({ id: me, tag, role: 'member' });
  save(db);
  if (conv.creatorId !== me) {
    void notify(conv.creatorId, 'join', 'Nova pessoa no grupo', `${tag} entrou na conversa do trilho`);
  }
  res.json(conv);
});

app.get('/:id/messages', (req, res) => {
  const me = uid(req);
  if (!me) return res.status(401).json({ error: 'authentication required' });
  const conv = db.conversations.find((c) => c.id === req.params.id);
  if (!conv) return res.status(404).json({ error: 'conversation not found' });
  if (!conv.members.some((m) => m.id === me)) return res.status(403).json({ error: 'not a member' });
  res.json(conv.messages);
});

app.post('/:id/messages', async (req, res) => {
  const me = uid(req);
  if (!me) return res.status(401).json({ error: 'authentication required' });
  const conv = db.conversations.find((c) => c.id === req.params.id);
  if (!conv) return res.status(404).json({ error: 'conversation not found' });

  const member = conv.members.find((m) => m.id === me);
  if (!member) return res.status(403).json({ error: 'not a member' });
  if (conv.permission === 'broadcast' && member.role !== 'creator') {
    return res.status(403).json({ error: 'broadcast mode: only the creator can post' });
  }

  const key = idempotencyKey(req);
  const previousId = findIdempotent(idempotency, me, key);
  const previous = previousId && conv.messages.find((m) => m.id === previousId);
  if (previous) return res.status(200).json(previous);

  const { body } = req.body || {};
  if (typeof body !== 'string' || !body.trim()) return res.status(400).json({ error: 'body required' });
  if (body.length > 2000) return res.status(400).json({ error: 'message too long' });
  const msg: Message = {
    id: newId('m'),
    authorId: me,
    authorTag: member.tag,
    body: body.trim(),
    createdAt: new Date().toISOString(),
  };
  conv.messages.push(msg);
  rememberIdempotent(idempotency, me, key, msg.id);
  save(db);
  res.status(201).json(msg);

  const trailName = await getTrailName(conv.trailId);
  await Promise.all(
    conv.members
      .filter((m) => m.id !== me)
      .map((m) =>
        notify(m.id, 'message', 'Nova mensagem no grupo', `${member.tag} em ${trailName || 'um trilho'}: ${msg.body.slice(0, 80)}`),
      ),
  );
});

// Add a member (creator only). The user is looked up in the users service.
app.post('/:id/members', async (req, res) => {
  const me = uid(req);
  if (!me) return res.status(401).json({ error: 'authentication required' });
  const conv = db.conversations.find((c) => c.id === req.params.id);
  if (!conv) return res.status(404).json({ error: 'conversation not found' });
  if (me !== conv.creatorId) return res.status(403).json({ error: 'only the creator can add members' });
  const { userId } = req.body || {};
  if (typeof userId !== 'string' || !userId) return res.status(400).json({ error: 'userId required' });

  const profile = await fetchJson<PublicProfile>(`${USERS_URL}/${encodeURIComponent(userId)}`);
  if (profile.status === 404) return res.status(404).json({ error: 'user not found' });
  if (!profile.data) return unavailable(res, 'users');

  const synced = await callInternal(`${TRAILS_URL}/${conv.trailId}/members`, 'POST', { userId, action: 'add' });
  if (!synced.data) return unavailable(res, 'trails');

  if (!conv.members.some((m) => m.id === userId)) {
    conv.members.push({ id: userId, tag: profile.data.tag, role: 'member' });
  }
  save(db);
  const trailName = await getTrailName(conv.trailId);
  void notify(userId, 'join', 'Foste adicionado a um grupo', `Agora fazes parte do grupo de ${trailName || 'um trilho'}`);
  res.json(conv);
});

// Remove a member (creator only). The member is also blocked on the trail.
app.delete('/:id/members/:memberId', async (req, res) => {
  const me = uid(req);
  if (!me) return res.status(401).json({ error: 'authentication required' });
  const conv = db.conversations.find((c) => c.id === req.params.id);
  if (!conv) return res.status(404).json({ error: 'conversation not found' });
  if (me !== conv.creatorId) return res.status(403).json({ error: 'only the creator can remove members' });
  const memberId = req.params.memberId;
  if (memberId === conv.creatorId) return res.status(400).json({ error: 'the creator cannot be removed' });

  const synced = await callInternal(`${TRAILS_URL}/${conv.trailId}/members`, 'POST', { userId: memberId, action: 'remove' });
  if (!synced.data && synced.status !== 404) return unavailable(res, 'trails');

  conv.members = conv.members.filter((m) => m.id !== memberId);
  save(db);
  res.json(conv);
});

// Set the conversation permission (creator only). The trail follows the group.
app.put('/:id/permission', async (req, res) => {
  const me = uid(req);
  if (!me) return res.status(401).json({ error: 'authentication required' });
  const conv = db.conversations.find((c) => c.id === req.params.id);
  if (!conv) return res.status(404).json({ error: 'conversation not found' });
  if (me !== conv.creatorId) return res.status(403).json({ error: 'only the creator can change permissions' });
  const { permission } = req.body || {};
  if (!(PERMISSIONS as readonly string[]).includes(permission)) {
    return res.status(400).json({ error: 'permission must be open, friends or broadcast' });
  }
  const synced = await callInternal(`${TRAILS_URL}/${conv.trailId}/permission`, 'PATCH', { permission });
  if (!synced.data && synced.status !== 404) return unavailable(res, 'trails');
  conv.permission = permission;
  save(db);
  res.json(conv);
});

const port = Number(process.env.PORT || 8084);
app.listen(port, () => console.log(`chat on :${port}`));
