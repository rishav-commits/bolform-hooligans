import express from 'express';
import path from 'path';
import { fileURLToPath } from 'url';

const __filename = fileURLToPath(import.meta.url);
const __dirname = path.dirname(__filename);

const app = express();

// SECURITY: Full header suite (updated to allow same-origin embedded iframes)
app.use((req, res, next) => {
  res.setHeader('Cache-Control', 'no-cache, no-store, must-revalidate');
  res.setHeader('Pragma', 'no-cache');
  res.setHeader('Expires', '0');
  res.setHeader('Content-Security-Policy',
    "default-src 'self'; " +
    "script-src 'self' https://cdn.jsdelivr.net; " +
    "style-src 'self' 'unsafe-inline' https://cdn.jsdelivr.net; " +
    "img-src 'self' data:; " +
    "connect-src 'self'; " +
    "frame-src 'self'; " +
    "frame-ancestors 'self'; " +
    "form-action 'self'"
  );
  res.setHeader('X-Content-Type-Options', 'nosniff');
  res.setHeader('X-Frame-Options', 'SAMEORIGIN');
  res.setHeader('X-XSS-Protection', '1; mode=block');
  res.setHeader('Referrer-Policy', 'no-referrer');
  res.setHeader('Permissions-Policy',
    'microphone=(self), camera=(), geolocation=(), payment=()'
  );
  next();
});

app.use(express.static(path.join(__dirname, 'public')));

// SPA fallback
app.get('/app/*', (req, res) => {
  res.sendFile(path.join(__dirname, 'public', 'app', 'index.html'));
});

// SECURITY: Bind localhost by default; in Docker, host port is bound to 127.0.0.1:3000
const HOST = process.env.HOST || '127.0.0.1';
const PORT = 3000;
app.listen(PORT, HOST, () => {
  console.log(`BolForm Web v2 running at http://${HOST}:${PORT}`);
});
