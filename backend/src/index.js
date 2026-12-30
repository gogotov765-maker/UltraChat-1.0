import express from 'express';
import cors from 'cors';
import http from 'node:http';
import { config } from './config.js';
import { router } from './routes.js';
import hub from './ws.js';

const app = express();
app.disable('x-powered-by');
app.use(cors());
app.use(express.json({ limit: '1mb' }));

app.use('/api', router);

app.use((_req, res) => res.status(404).json({ error: 'not_found' }));

// eslint-disable-next-line no-unused-vars
app.use((err, _req, res, _next) => {
  console.error('[ultrachat]', err);
  res.status(500).json({ error: 'internal', message: 'Внутренняя ошибка сервера' });
});

const server = http.createServer(app);
hub.attach(server);

server.listen(config.port, () => {
  console.log(`[ultrachat] API:      http://localhost:${config.port}/api/health`);
  console.log(`[ultrachat] WebSocket: ws://localhost:${config.port}/ws`);
});
