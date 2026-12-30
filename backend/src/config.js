import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

// Мини-загрузчик .env без внешних зависимостей.
const envFile = path.join(path.dirname(fileURLToPath(import.meta.url)), '../.env');
if (fs.existsSync(envFile)) {
  for (const line of fs.readFileSync(envFile, 'utf8').split('\n')) {
    const m = line.match(/^\s*([A-Za-z_][A-Za-z0-9_]*)\s*=\s*(.*)\s*$/);
    if (m && process.env[m[1]] === undefined) {
      process.env[m[1]] = m[2].replace(/^["']|["']$/g, '');
    }
  }
}

const root = path.join(path.dirname(fileURLToPath(import.meta.url)), '..');

export const config = {
  port: Number(process.env.PORT || 8080),
  jwtSecret: process.env.JWT_SECRET || 'dev-secret-change-me',
  tokenTtl: process.env.TOKEN_TTL || '30d',
  dbPath: process.env.DB_PATH || path.join(root, 'data/ultrachat.db'),
};

if (config.jwtSecret === 'dev-secret-change-me') {
  console.warn('[ultrachat] ВНИМАНИЕ: используется JWT_SECRET по умолчанию. Задайте свой в .env');
}
