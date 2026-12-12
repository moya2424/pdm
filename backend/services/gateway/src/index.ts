import express from 'express';
import cors from 'cors';
import { createProxyMiddleware } from 'http-proxy-middleware';
// Must match INTERNAL_HEADER in services/shared/auth.ts.
const INTERNAL_HEADER = 'x-traillink-internal';

const app = express();
app.use(cors());
// NOTE: no express.json() here — the gateway must forward request bodies to the
// services untouched. Parsing the body first would consume the stream and make
// the proxy hang on POST/PUT.

// Service-to-service calls never go through the gateway: a public request must not
// be able to present itself as internal, whatever header it sends.
app.use((req, _res, next) => {
  delete req.headers[INTERNAL_HEADER];
  next();
});

// Single public entry point: routes /api/<service> to the matching container.
const routes: Array<[string, string]> = [
  ['/api/users', process.env.USERS_URL || 'http://localhost:8081'],
  ['/api/trails', process.env.TRAILS_URL || 'http://localhost:8082'],
  ['/api/posts', process.env.POSTS_URL || 'http://localhost:8083'],
  ['/api/chat', process.env.CHAT_URL || 'http://localhost:8084'],
  ['/api/notifications', process.env.NOTIFICATIONS_URL || 'http://localhost:8085'],
  ['/api/stats', process.env.STATS_URL || 'http://localhost:8086'],
];

for (const [prefix, target] of routes) {
  app.use(
    prefix,
    createProxyMiddleware({
      target,
      changeOrigin: true,
      pathRewrite: { [`^${prefix}`]: '' },
      onProxyReq: (proxyReq) => {
        proxyReq.removeHeader(INTERNAL_HEADER);
      },
      onError: (_err, _req, res) => {
        // Graceful degradation: a failing service returns a structured error
        // instead of taking the whole gateway down.
        const response = res as express.Response;
        if (response.headersSent) return;
        response.status(503).json({
          error: 'service_unavailable',
          service: prefix.replace('/api/', ''),
        });
      },
    })
  );
}

app.get('/health', (_req, res) => {
  res.json({ status: 'ok', services: routes.map((r) => r[0]) });
});

app.get('/', (_req, res) => {
  res.json({ name: 'TrailLink Gateway', docs: 'see docs/report.md section 6' });
});

const port = Number(process.env.PORT || 8080);
app.listen(port, () => console.log(`gateway on :${port}`));
