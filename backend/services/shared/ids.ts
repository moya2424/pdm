import crypto from 'crypto';

/** Random, collision-resistant ids (48 random bits) with a readable prefix. */
export function newId(prefix: string): string {
  return `${prefix}_${crypto.randomBytes(6).toString('hex')}`;
}
