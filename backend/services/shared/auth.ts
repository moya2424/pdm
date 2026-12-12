import crypto from 'crypto';

/**
 * Authentication shared by every service.
 *
 * Tokens are `base64url(payload).base64url(HMAC-SHA256(payload))`. Every service
 * verifies the signature with the same TOKEN_SECRET, so a client can no longer
 * forge a token by base64-encoding `{"id": "..."}`. Tokens expire (30 days by
 * default) and passwords are stored as salted scrypt hashes.
 */

const DEV_TOKEN_SECRET = 'traillink-dev-token-secret';
const DEV_INTERNAL_TOKEN = 'traillink-dev-internal-token';

const TOKEN_SECRET = process.env.TOKEN_SECRET || DEV_TOKEN_SECRET;
export const INTERNAL_TOKEN = process.env.INTERNAL_TOKEN || DEV_INTERNAL_TOKEN;
export const INTERNAL_HEADER = 'x-traillink-internal';
const TOKEN_TTL_SECONDS = Number(process.env.TOKEN_TTL_SECONDS || 30 * 24 * 3600);

if (!process.env.TOKEN_SECRET || !process.env.INTERNAL_TOKEN) {
  console.warn('[auth] TOKEN_SECRET/INTERNAL_TOKEN not set: using development secrets. Set them in production.');
}

export interface TokenClaims {
  id: string;
  username: string;
  iat: number;
  exp: number;
}

type HeaderValue = string | string[] | undefined;
export interface HasHeaders {
  headers: Record<string, HeaderValue>;
}

function headerValue(value: HeaderValue): string {
  return (Array.isArray(value) ? value[0] : value) || '';
}

function hmac(data: string): string {
  return crypto.createHmac('sha256', TOKEN_SECRET).update(data).digest('base64url');
}

function safeEqual(a: string, b: string): boolean {
  const left = Buffer.from(a);
  const right = Buffer.from(b);
  return left.length === right.length && crypto.timingSafeEqual(left, right);
}

export function signToken(user: { id: string; username: string }, now = Date.now()): string {
  const iat = Math.floor(now / 1000);
  const claims: TokenClaims = { id: user.id, username: user.username, iat, exp: iat + TOKEN_TTL_SECONDS };
  const payload = Buffer.from(JSON.stringify(claims)).toString('base64url');
  return `${payload}.${hmac(payload)}`;
}

export function verifyToken(token: string, now = Date.now()): TokenClaims | null {
  const parts = token.split('.');
  if (parts.length !== 2) return null;
  const [payload, signature] = parts;
  if (!payload || !signature || !safeEqual(signature, hmac(payload))) return null;
  try {
    const claims = JSON.parse(Buffer.from(payload, 'base64url').toString()) as TokenClaims;
    if (typeof claims.id !== 'string' || typeof claims.username !== 'string') return null;
    if (typeof claims.exp !== 'number' || claims.exp * 1000 < now) return null;
    return claims;
  } catch {
    return null;
  }
}

/** The authenticated user of a request, or null for visitors and invalid/expired tokens. */
export function authUser(req: HasHeaders): TokenClaims | null {
  const header = headerValue(req.headers.authorization);
  if (!header.startsWith('Bearer ')) return null;
  return verifyToken(header.slice(7).trim());
}

export function uid(req: HasHeaders): string | null {
  return authUser(req)?.id ?? null;
}

/** True only for service-to-service calls (the gateway strips this header from public requests). */
export function isInternal(req: HasHeaders): boolean {
  const value = headerValue(req.headers[INTERNAL_HEADER]);
  return value.length > 0 && safeEqual(value, INTERNAL_TOKEN);
}

export function hashPassword(password: string): string {
  const salt = crypto.randomBytes(16).toString('base64url');
  const hash = crypto.scryptSync(password, salt, 32).toString('base64url');
  return `scrypt$${salt}$${hash}`;
}

export function verifyPassword(password: string, stored: string | undefined): boolean {
  if (!stored) return false;
  const [scheme, salt, hash] = stored.split('$');
  if (scheme !== 'scrypt' || !salt || !hash) return false;
  const candidate = crypto.scryptSync(password, salt, 32).toString('base64url');
  return safeEqual(candidate, hash);
}
