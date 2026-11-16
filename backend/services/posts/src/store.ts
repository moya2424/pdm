import fs from 'fs';
import path from 'path';

const DATA_FILE = process.env.DATA_FILE || path.join(process.cwd(), 'data', 'db.json');

function ensureDir(): void {
  const dir = path.dirname(DATA_FILE);
  if (!fs.existsSync(dir)) fs.mkdirSync(dir, { recursive: true });
}

export function load<T>(seed: T): T {
  ensureDir();
  if (fs.existsSync(DATA_FILE)) {
    try {
      return JSON.parse(fs.readFileSync(DATA_FILE, 'utf-8')) as T;
    } catch {
      /* fall through to reseed */
    }
  }
  save(seed);
  return seed;
}

export function save<T>(data: T): void {
  ensureDir();
  fs.writeFileSync(DATA_FILE, JSON.stringify(data, null, 2));
}
