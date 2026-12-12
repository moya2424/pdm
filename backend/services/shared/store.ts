import fs from 'fs';
import path from 'path';

/**
 * JSON-file persistence shared by every service.
 *
 * - writes are atomic (temporary file + rename), so a crash in the middle of a
 *   write can no longer leave a truncated db.json behind;
 * - a file that cannot be parsed is moved aside (db.json.corrupt-<time>) instead of
 *   being silently overwritten by the seed, so the data can still be recovered.
 */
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
    } catch (error) {
      const backup = `${DATA_FILE}.corrupt-${Date.now()}`;
      fs.renameSync(DATA_FILE, backup);
      console.error(`[store] ${DATA_FILE} could not be parsed (${String(error)}); kept as ${backup} and reseeded.`);
    }
  }
  const fresh = JSON.parse(JSON.stringify(seed)) as T;
  save(fresh);
  return fresh;
}

export function save<T>(data: T): void {
  ensureDir();
  const temporary = `${DATA_FILE}.${process.pid}.tmp`;
  fs.writeFileSync(temporary, JSON.stringify(data, null, 2));
  fs.renameSync(temporary, DATA_FILE);
}
