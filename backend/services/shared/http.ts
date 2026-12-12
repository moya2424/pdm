import { INTERNAL_HEADER, INTERNAL_TOKEN } from './auth';

/** Service-to-service HTTP helpers. Side effects are best-effort and never block a write. */

const NOTIFICATIONS_URL = process.env.NOTIFICATIONS_URL || 'http://localhost:8085';
const STATS_URL = process.env.STATS_URL || 'http://localhost:8086';
const TIMEOUT_MS = 2000;

export const internalHeaders = {
  'content-type': 'application/json',
  [INTERNAL_HEADER]: INTERNAL_TOKEN,
};

export interface FetchResult<T> {
  /** HTTP status, or 0 when the service could not be reached. */
  status: number;
  data: T | null;
}

export async function fetchJson<T>(url: string, init: RequestInit = {}): Promise<FetchResult<T>> {
  try {
    const response = await fetch(url, { ...init, signal: AbortSignal.timeout(TIMEOUT_MS) });
    const data = response.ok ? ((await response.json()) as T) : null;
    return { status: response.status, data };
  } catch {
    return { status: 0, data: null };
  }
}

export async function getJson<T>(url: string): Promise<T | null> {
  return (await fetchJson<T>(url)).data;
}

export async function callInternal<T>(url: string, method: string, body: unknown): Promise<FetchResult<T>> {
  return fetchJson<T>(url, { method, headers: internalHeaders, body: JSON.stringify(body) });
}

export async function notify(userId: string, type: string, title: string, body: string): Promise<void> {
  if (!userId) return;
  await callInternal(NOTIFICATIONS_URL, 'POST', { userId, type, title, body });
}

export async function ingestEvent(userId: string, type: string, extra: Record<string, unknown> = {}): Promise<void> {
  if (!userId) return;
  await callInternal(`${STATS_URL}/events`, 'POST', { userId, type, ...extra });
}
