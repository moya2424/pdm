import { after, before, describe, test } from 'node:test';
import assert from 'node:assert/strict';
import { spawn, ChildProcess } from 'node:child_process';
import fs from 'node:fs';
import os from 'node:os';
import path from 'node:path';

/**
 * Starts the seven services with temporary data files, then checks the security
 * and consistency rules through the public gateway, exactly as the app uses it.
 */

const BASE_PORT = 18080 + Math.floor(Math.random() * 400) * 10;
const ports = {
  gateway: BASE_PORT,
  users: BASE_PORT + 1,
  trails: BASE_PORT + 2,
  posts: BASE_PORT + 3,
  chat: BASE_PORT + 4,
  notifications: BASE_PORT + 5,
  stats: BASE_PORT + 6,
};
const url = (service: keyof typeof ports) => `http://127.0.0.1:${ports[service]}`;
const API = `${url('gateway')}/api`;
const INTERNAL_TOKEN = 'test-internal-token';

const servicesDir = path.join(__dirname, '..', 'services');
const dataDir = fs.mkdtempSync(path.join(os.tmpdir(), 'traillink-e2e-'));
const children: ChildProcess[] = [];

async function waitFor(target: string): Promise<void> {
  for (let attempt = 0; attempt < 150; attempt++) {
    try {
      await fetch(target);
      return;
    } catch {
      await new Promise((resolve) => setTimeout(resolve, 100));
    }
  }
  throw new Error(`${target} did not start`);
}

before(async () => {
  const env = {
    ...process.env,
    TOKEN_SECRET: 'test-token-secret',
    INTERNAL_TOKEN,
    USERS_URL: url('users'),
    TRAILS_URL: url('trails'),
    POSTS_URL: url('posts'),
    CHAT_URL: url('chat'),
    NOTIFICATIONS_URL: url('notifications'),
    STATS_URL: url('stats'),
  };
  for (const service of Object.keys(ports) as Array<keyof typeof ports>) {
    const cwd = path.join(servicesDir, service);
    const child = spawn(process.execPath, ['--import', 'tsx', 'src/index.ts'], {
      cwd,
      env: { ...env, PORT: String(ports[service]), DATA_FILE: path.join(dataDir, `${service}.json`) },
      stdio: ['ignore', 'ignore', 'pipe'],
    });
    child.stderr?.on('data', (chunk: Buffer) => {
      const text = chunk.toString();
      if (!text.includes('[auth]')) process.stderr.write(`[${service}] ${text}`);
    });
    children.push(child);
  }
  await Promise.all((Object.keys(ports) as Array<keyof typeof ports>).map((s) => waitFor(url(s))));
});

after(() => {
  for (const child of children) child.kill();
  fs.rmSync(dataDir, { recursive: true, force: true });
});

interface Res<T = any> {
  status: number;
  body: T;
}

async function call<T = any>(
  method: string,
  pathname: string,
  options: { token?: string; body?: unknown; headers?: Record<string, string> } = {},
): Promise<Res<T>> {
  const headers: Record<string, string> = { ...(options.headers || {}) };
  if (options.token) headers.authorization = `Bearer ${options.token}`;
  if (options.body !== undefined) headers['content-type'] = 'application/json';
  const response = await fetch(`${API}${pathname}`, {
    method,
    headers,
    body: options.body === undefined ? undefined : JSON.stringify(options.body),
  });
  const text = await response.text();
  return { status: response.status, body: text ? JSON.parse(text) : null };
}

async function login(username: string, password: string): Promise<string> {
  const res = await call('POST', '/users/login', { body: { username, password } });
  assert.equal(res.status, 200, `login ${username}`);
  return res.body.token;
}

const route = [
  { index: 0, lat: 38.7, lng: -9.1, label: 'A' },
  { index: 1, lat: 38.71, lng: -9.1, label: 'B' },
];

async function createTrail(token: string, permission: string, extra: Record<string, unknown> = {}) {
  const res = await call('POST', '/trails', {
    token,
    body: { name: `Teste ${permission}`, area: 'Lisboa', category: 'hiking', permission, waypoints: route, ...extra },
  });
  assert.equal(res.status, 201, JSON.stringify(res.body));
  return res.body;
}

let ana = '';
let joao = '';
let club = '';

describe('authentication', () => {
  before(async () => {
    ana = await login('ana_trails', 'ana123');
    joao = await login('joao_outdoor', 'joao123');
    club = await login('estrela_club', 'club123');
  });

  test('tokens are signed: a forged token is rejected', async () => {
    const forged = Buffer.from(JSON.stringify({ id: 'u_ana', username: 'ana_trails' })).toString('base64url');
    assert.equal((await call('GET', '/notifications', { token: forged })).status, 401);
    const tampered = forged + '.' + ana.split('.')[1];
    assert.equal((await call('GET', '/notifications', { token: tampered })).status, 401);
    assert.equal((await call('GET', '/notifications', { token: ana })).status, 200);
  });

  test('wrong password fails, username is case-insensitive, passwords are not returned', async () => {
    assert.equal((await call('POST', '/users/login', { body: { username: 'ana_trails', password: 'x' } })).status, 401);
    const res = await call('POST', '/users/login', { body: { username: 'ANA_TRAILS', password: 'ana123' } });
    assert.equal(res.status, 200);
    assert.equal(res.body.user.password, undefined);
    assert.equal(res.body.user.passwordHash, undefined);
    const stored = fs.readFileSync(path.join(dataDir, 'users.json'), 'utf-8');
    assert.ok(!stored.includes('ana123'), 'plain-text password stored on disk');
  });

  test('register validates input and rejects duplicate usernames in any case', async () => {
    assert.equal((await call('POST', '/users/register', { body: { username: 'a b', email: 'x@y.pt', password: '123456' } })).status, 400);
    assert.equal((await call('POST', '/users/register', { body: { username: 'Ana_Trails', email: 'x@y.pt', password: '123456' } })).status, 409);
    const res = await call('POST', '/users/register', { body: { username: 'nova_conta', email: 'n@y.pt', password: '123456' } });
    assert.equal(res.status, 201);
    assert.equal((await call('GET', '/users/me', { token: res.body.token })).body.username, 'nova_conta');
  });

  test('users can be fetched by id list', async () => {
    const res = await call('GET', '/users?ids=u_ana,u_joao');
    assert.deepEqual(res.body.map((u: any) => u.id).sort(), ['u_ana', 'u_joao']);
  });
});

describe('group conversations', () => {
  test('messages need a signed-in member', async () => {
    assert.equal((await call('GET', '/chat/g_t2/messages')).status, 401);
    assert.equal((await call('GET', '/chat/g_t2/messages', { token: joao })).status, 403);
    assert.equal((await call('GET', '/chat/g_t2/messages', { token: ana })).status, 200);
  });

  test('the group starts with the permission chosen for the trail', async () => {
    const trail = await createTrail(ana, 'broadcast');
    const conv = await call('GET', `/chat/trail/${trail.id}`, { token: ana });
    assert.equal(conv.body.permission, 'broadcast');
    assert.equal(conv.body.creatorId, 'u_ana');

    assert.equal((await call('POST', `/trails/${trail.id}/join`, { token: joao })).status, 200);
    const joined = await call('GET', `/chat/trail/${trail.id}`, { token: joao });
    assert.equal(joined.status, 200);
    assert.equal((await call('POST', `/chat/${conv.body.id}/messages`, { token: joao, body: { body: 'olá' } })).status, 403);
    assert.equal((await call('POST', `/chat/${conv.body.id}/messages`, { token: ana, body: { body: 'Aviso' } })).status, 201);
  });

  test('a removed member cannot come back unless the creator adds them again', async () => {
    const trail = await createTrail(ana, 'open');
    const conv = (await call('GET', `/chat/trail/${trail.id}`, { token: ana })).body;
    await call('POST', `/trails/${trail.id}/join`, { token: joao });
    await call('GET', `/chat/trail/${trail.id}`, { token: joao });

    const removed = await call('DELETE', `/chat/${conv.id}/members/u_joao`, { token: ana });
    assert.deepEqual(removed.body.members.map((m: any) => m.id), ['u_ana']);
    assert.equal((await call('GET', `/chat/trail/${trail.id}`, { token: joao })).status, 403);
    assert.equal((await call('POST', `/trails/${trail.id}/join`, { token: joao })).status, 403);
    assert.equal((await call('POST', `/chat/${conv.id}/join`, { token: joao })).status, 403);
    assert.equal((await call('DELETE', `/chat/${conv.id}/members/u_ana`, { token: ana })).status, 400);

    const added = await call('POST', `/chat/${conv.id}/members`, { token: ana, body: { userId: 'u_joao', tag: '@x' } });
    assert.equal(added.status, 200);
    assert.equal(added.body.members.find((m: any) => m.id === 'u_joao').tag, '@joao_outdoor');
    assert.equal((await call('GET', `/chat/trail/${trail.id}`, { token: joao })).status, 200);
  });

  test('the tag comes from the token, not from the request', async () => {
    const trail = await createTrail(club, 'open');
    const conv = (await call('GET', `/chat/trail/${trail.id}`, { token: club })).body;
    assert.equal((await call('POST', `/chat/${conv.id}/join`, { token: joao, body: { tag: '@ines_nature' } })).status, 403);
    await call('POST', `/trails/${trail.id}/join`, { token: joao });
    const joined = await call('POST', `/chat/${conv.id}/join`, { token: joao, body: { tag: '@ines_nature' } });
    assert.equal(joined.body.members.find((m: any) => m.id === 'u_joao').tag, '@joao_outdoor');
  });

  test('a group of an unknown trail is not created', async () => {
    assert.equal((await call('GET', '/chat/trail/t_naoexiste', { token: joao })).status, 404);
  });

  test('"Amigos": only people the creator follows can join', async () => {
    // In the seed ana follows only estrela_club.
    const trail = await createTrail(ana, 'friends');
    assert.equal((await call('POST', `/trails/${trail.id}/join`, { token: joao })).status, 403);
    assert.equal((await call('POST', `/trails/${trail.id}/join`, { token: club })).status, 200);
  });

  test('changing the group permission updates the trail', async () => {
    const trail = await createTrail(ana, 'open');
    const conv = (await call('GET', `/chat/trail/${trail.id}`, { token: ana })).body;
    assert.equal((await call('PUT', `/chat/${conv.id}/permission`, { token: joao, body: { permission: 'friends' } })).status, 403);
    assert.equal((await call('PUT', `/chat/${conv.id}/permission`, { token: ana, body: { permission: 'friends' } })).status, 200);
    assert.equal((await call('GET', `/trails/${trail.id}`, { token: ana })).body.permission, 'friends');
    assert.equal((await call('POST', `/trails/${trail.id}/join`, { token: joao })).status, 403);
  });
});

describe('internal endpoints', () => {
  const internal = { 'x-traillink-internal': INTERNAL_TOKEN };

  test('cannot be called through the gateway, even with the internal token', async () => {
    const note = { userId: 'u_ana', type: 'share', title: 'Falso' };
    assert.equal((await call('POST', '/notifications', { body: note })).status, 403);
    assert.equal((await call('POST', '/notifications', { body: note, headers: internal })).status, 403);
    assert.equal((await call('POST', '/stats/events', { body: { userId: 'u_ana', type: 'like' }, headers: internal })).status, 403);
    assert.equal((await call('PATCH', '/trails/t_sintra/stats', { body: { likes: 9999 }, headers: internal })).status, 403);
    assert.equal((await call('POST', '/trails/t_sintra/members', { body: { userId: 'u_joao', action: 'add' }, headers: internal })).status, 403);
  });

  test('still work between services', async () => {
    const res = await fetch(`${url('notifications')}/`, {
      method: 'POST',
      headers: { 'content-type': 'application/json', ...internal },
      body: JSON.stringify({ userId: 'u_ana', type: 'share', title: 'Interno' }),
    });
    assert.equal(res.status, 201);
  });
});

describe('posts, trails and validation', () => {
  test('creations are idempotent with Idempotency-Key', async () => {
    const headers = { 'idempotency-key': 'local_post_abc123' };
    const body = { trailId: 't_sintra', type: 'note', caption: 'Uma nota', visibility: 'public' };
    const first = await call('POST', '/posts', { token: joao, body, headers });
    const second = await call('POST', '/posts', { token: joao, body, headers });
    assert.equal(first.status, 201);
    assert.equal(second.status, 200);
    assert.equal(first.body.id, second.body.id);
    const other = await call('POST', '/posts', { token: ana, body, headers });
    assert.notEqual(other.body.id, first.body.id, 'keys are scoped per user');

    const comment = { body: 'Comentário' };
    const c1 = await call('POST', `/posts/${first.body.id}/comments`, { token: ana, body: comment, headers: { 'idempotency-key': 'k1' } });
    const c2 = await call('POST', `/posts/${first.body.id}/comments`, { token: ana, body: comment, headers: { 'idempotency-key': 'k1' } });
    assert.equal(c1.body.id, c2.body.id);
    const comments = await call('GET', `/posts/${first.body.id}/comments`);
    assert.equal(comments.body.length, 1);
  });

  test('invalid trails and posts are rejected', async () => {
    const bad = await call('POST', '/trails', {
      token: ana,
      body: { name: 'X', area: 'Y', category: 'hiking', waypoints: [{ lat: 'a', lng: 1 }, { lat: 200, lng: 1 }] },
    });
    assert.equal(bad.status, 400);
    assert.equal((await call('POST', '/trails', { token: ana, body: { name: 'X', area: 'Y', category: 'voar', waypoints: route } })).status, 400);
    assert.equal((await call('POST', '/posts', { token: ana, body: { trailId: 't_naoexiste', type: 'note', caption: 'x' } })).status, 400);
    assert.equal((await call('POST', '/posts/rate', { token: ana, body: { targetType: 'trail', targetId: 't_naoexiste', stars: 5 } })).status, 404);
  });

  test('a single post respects its visibility', async () => {
    assert.equal((await call('GET', '/posts/p_1')).status, 200);
    assert.equal((await call('GET', '/posts/p_4')).status, 403); // group post, visitor
    assert.equal((await call('GET', '/posts/p_4', { token: joao })).status, 200); // joao joined t_sintra
    assert.equal((await call('GET', '/posts/lists?ownerId=u_ana')).body.length, 2); // /lists is not shadowed
  });

  test('views are counted once per viewer and never for the creator', async () => {
    const trail = await createTrail(ana, 'open');
    await call('GET', `/trails/${trail.id}`, { token: ana });
    await call('GET', `/trails/${trail.id}`, { token: joao });
    const after = await call('GET', `/trails/${trail.id}`, { token: joao });
    assert.equal(after.body.stats.views, 1);
  });
});
