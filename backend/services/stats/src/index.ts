import express from 'express';
import cors from 'cors';
import { isInternal } from '../../shared/auth';
import { load, save } from '../../shared/store';

// Per-user aggregate of published-content history, fed by events from other services.
interface UserStats {
  userId: string;
  publishedCount: number;
  totalViews: number;
  totalComments: number;
  totalLikes: number;
  avgRating: number;
  ratingHistogram: Record<string, number>; // stars -> count
  activityByMonth: Record<string, number>; // YYYY-MM -> count
}

// Aggregates of the demo trails, posts, comments and ratings (trails + posts seeds).
// publishedCount = trails + moments. totalViews and totalLikes sum those contents'
// counters. totalComments counts comments on the author's moments. The histogram
// counts every 1–5 star rating on that content, including the author's own.
// activityByMonth counts publications by their createdAt month.
const seed: UserStats[] = [
  {
    userId: 'u_ana', publishedCount: 4, totalViews: 1214, totalComments: 2, totalLikes: 126,
    avgRating: 4.5, ratingHistogram: { '1': 0, '2': 0, '3': 0, '4': 2, '5': 2 },
    activityByMonth: { '2026-10': 4 },
  },
  {
    userId: 'u_joao', publishedCount: 3, totalViews: 890, totalComments: 1, totalLikes: 131,
    avgRating: 0, ratingHistogram: { '1': 0, '2': 0, '3': 0, '4': 0, '5': 0 },
    activityByMonth: { '2026-09': 2, '2026-10': 1 },
  },
  {
    userId: 'u_club', publishedCount: 2, totalViews: 410, totalComments: 0, totalLikes: 43,
    avgRating: 5, ratingHistogram: { '1': 0, '2': 0, '3': 0, '4': 0, '5': 1 },
    activityByMonth: { '2026-09': 1, '2026-10': 1 },
  },
  {
    userId: 'u_ines', publishedCount: 2, totalViews: 485, totalComments: 1, totalLikes: 77,
    avgRating: 4, ratingHistogram: { '1': 0, '2': 0, '3': 0, '4': 1, '5': 0 },
    activityByMonth: { '2026-10': 2 },
  },
];

const db = load({ stats: seed });
const app = express();
app.use(cors());
app.use(express.json());

// Used by the Docker healthcheck (declared first so no other route shadows it).
app.get('/health', (_req, res) => res.json({ status: 'ok', service: 'stats' }));

function emptyStats(userId: string): UserStats {
  return {
    userId, publishedCount: 0, totalViews: 0, totalComments: 0, totalLikes: 0,
    avgRating: 0, ratingHistogram: { '1': 0, '2': 0, '3': 0, '4': 0, '5': 0 },
    activityByMonth: {},
  };
}

function recomputeAverage(stats: UserStats): void {
  let total = 0;
  let count = 0;
  for (const [stars, amount] of Object.entries(stats.ratingHistogram)) {
    const value = Number(stars);
    if (value >= 1 && value <= 5 && amount > 0) {
      total += value * amount;
      count += amount;
    }
  }
  stats.avgRating = count ? Math.round((total / count) * 10) / 10 : 0;
}

function shiftHistogram(histogram: Record<string, number>, stars: number, delta: number): void {
  if (!(stars >= 1 && stars <= 5) || delta === 0) return;
  const key = String(stars);
  histogram[key] = Math.max(0, (histogram[key] || 0) + delta);
}

/**
 * Applies a rating event. When `previousStars` is present, the old bucket is
 * removed before the new one is added, so a second rating replaces the first.
 * Callers that omit `previousStars` keep the original behaviour and only add.
 */
function applyRating(stats: UserStats, stars: unknown, body: Record<string, unknown>): void {
  const value = Number(stars);
  const hasPrevious = Object.prototype.hasOwnProperty.call(body, 'previousStars');
  const previous = hasPrevious ? Number(body.previousStars) : null;
  if (previous !== null && previous !== value) shiftHistogram(stats.ratingHistogram, previous, -1);
  if (value !== previous) shiftHistogram(stats.ratingHistogram, value, 1);
  if (hasPrevious || (value >= 1 && value <= 5)) recomputeAverage(stats);
}

app.get('/users/:id', (req, res) => {
  let stats = db.stats.find((s) => s.userId === req.params.id);
  if (!stats) {
    stats = emptyStats(req.params.id);
  }
  res.json(stats);
});

// Ingest an event (e.g. "view", "comment", "publish", "like", "unlike", "rating").
// Internal only: events come from the trails and posts services.
const EVENT_TYPES = ['publish', 'view', 'comment', 'like', 'unlike', 'share', 'rating'];

app.post('/events', (req, res) => {
  if (!isInternal(req)) return res.status(403).json({ error: 'forbidden' });
  const body = (req.body || {}) as Record<string, unknown>;
  const userId = body.userId;
  const type = body.type;
  if (!userId || !type || typeof userId !== 'string' || typeof type !== 'string') {
    return res.status(400).json({ error: 'userId and type required' });
  }
  if (!EVENT_TYPES.includes(type)) return res.status(400).json({ error: 'unknown event type' });
  let stats = db.stats.find((s) => s.userId === userId);
  if (!stats) {
    stats = emptyStats(userId);
    db.stats.push(stats);
  }
  const month = new Date().toISOString().slice(0, 7);
  // Removing a like corrects a counter; it is not a new month of activity.
  let countsAsActivity = true;
  if (type === 'publish') stats.publishedCount += 1;
  if (type === 'view') stats.totalViews += 1;
  if (type === 'comment') stats.totalComments += 1;
  if (type === 'like') stats.totalLikes += 1;
  if (type === 'unlike') {
    stats.totalLikes = Math.max(0, stats.totalLikes - 1);
    countsAsActivity = false;
  }
  // 'share' only counts as activity.
  if (type === 'rating') applyRating(stats, body.stars, body);
  if (countsAsActivity) {
    stats.activityByMonth[month] = (stats.activityByMonth[month] || 0) + 1;
  }
  save(db);
  res.json(stats);
});

const port = Number(process.env.PORT || 8086);
app.listen(port, () => console.log(`stats on :${port}`));
