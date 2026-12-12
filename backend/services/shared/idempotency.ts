import type { HasHeaders } from './auth';

/**
 * Idempotency for creations. The Android client sends `Idempotency-Key` (the
 * temporary local id of the object). If a request reached the server but the
 * response was lost, the replay returns the object created the first time instead
 * of creating a duplicate.
 */
export interface IdempotencyRecord {
  resourceId: string;
  at: number;
}

export type IdempotencyStore = Record<string, IdempotencyRecord>;

const MAX_AGE_MS = 14 * 24 * 3600 * 1000;

export function idempotencyKey(req: HasHeaders): string | null {
  const raw = req.headers['idempotency-key'];
  const value = (Array.isArray(raw) ? raw[0] : raw)?.trim();
  return value && value.length <= 120 ? value : null;
}

export function findIdempotent(store: IdempotencyStore, userId: string, key: string | null): string | null {
  if (!key) return null;
  return store[`${userId}:${key}`]?.resourceId ?? null;
}

export function rememberIdempotent(
  store: IdempotencyStore,
  userId: string,
  key: string | null,
  resourceId: string,
  now = Date.now(),
): void {
  if (!key) return;
  for (const [entry, record] of Object.entries(store)) {
    if (now - record.at > MAX_AGE_MS) delete store[entry];
  }
  store[`${userId}:${key}`] = { resourceId, at: now };
}
