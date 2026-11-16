import express from 'express';
import cors from 'cors';
import { load, save } from './store';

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

const seed: UserStats[] = [
  {
    userId: 'u_ana', publishedCount: 2, totalViews: 1102, totalComments: 2, totalLikes: 109,
    avgRating: 4.7, ratingHistogram: { '1': 0, '2': 0, '3': 4, '4': 30, '5': 210 },
    activityByMonth: { '2026-09': 1, '2026-10': 2 },
  },
  {
    userId: 'u_joao', publishedCount: 2, totalViews: 350, totalComments: 1, totalLikes: 71,
    avgRating: 4.8, ratingHistogram: { '1': 0, '2': 0, '3': 2, '4': 12, '5': 120 },
    activityByMonth: { '2026-10': 1 },
  },
  {
    userId: 'u_club', publishedCount: 2, totalViews: 410, totalComments: 0, totalLikes: 43,
    avgRating: 4.3, ratingHistogram: { '1': 1, '2': 2, '3': 7, '4': 35, '5': 40 },
    activityByMonth: { '2026-09': 1, '2026-10': 1 },
  },
  {
    userId: 'u_ines', publishedCount: 1, totalViews: 318, totalComments: 1, totalLikes: 46,
    avgRating: 4.0, ratingHistogram: { '1': 0, '2': 0, '3': 1, '4': 8, '5': 4 },
    activityByMonth: { '2026-10': 1 },
  },
];

const db = load({ stats: seed });
const app = express();
app.use(cors());
app.use(express.json());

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

app.get('/users/:id', (req, res) => {
  let stats = db.stats.find((s) => s.userId === req.params.id);
  if (!stats) {
    stats = emptyStats(req.params.id);
  }
  res.json(stats);
});

// Ingest an event (e.g. "view", "comment", "publish", "rating") — keeps history up to date.
app.post('/events', (req, res) => {
  const { userId, type, stars } = req.body || {};
  if (!userId || !type) return res.status(400).json({ error: 'userId and type required' });
  let stats = db.stats.find((s) => s.userId === userId);
  if (!stats) {
    stats = emptyStats(userId);
    db.stats.push(stats);
  }
  const month = new Date().toISOString().slice(0, 7);
  if (type === 'publish') stats.publishedCount += 1;
  if (type === 'view') stats.totalViews += 1;
  if (type === 'comment') stats.totalComments += 1;
  if (type === 'like') stats.totalLikes += 1;
  if (type === 'share') stats.totalViews += 0;
  if (type === 'rating') {
    const value = Number(stars);
    if (value >= 1 && value <= 5) {
      const key = String(value);
      stats.ratingHistogram[key] = (stats.ratingHistogram[key] || 0) + 1;
      recomputeAverage(stats);
    }
  }
  stats.activityByMonth[month] = (stats.activityByMonth[month] || 0) + 1;
  save(db);
  res.json(stats);
});

const port = Number(process.env.PORT || 8086);
app.listen(port, () => console.log(`stats on :${port}`));
