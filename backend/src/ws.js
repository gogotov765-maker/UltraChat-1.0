import { WebSocketServer } from 'ws';
import { config } from './config.js';
import { q, db } from './db.js';
import { verifyToken } from './auth.js';
import { now } from './util.js';

/**
 * Хаб реального времени.
 * События сервер -> клиент (JSON, поле "type"):
 *   message.new   { chatId, message }
 *   message.read  { chatId, userId, messageId }
 *   chat.new      { chatId }
 *   presence      { userId, online }
 *   typing        { chatId, userId }
 * События клиент -> сервер:
 *   typing        { chatId }
 */
const hub = {
  conns: new Map(), // userId -> Set<WebSocket>
  wss: null,
  typingAt: new Map(), // "userId:chatId" -> ts

  attach(server) {
    this.wss = new WebSocketServer({ server, path: '/ws' });
    this.wss.on('connection', (ws, req) => this.onConnection(ws, req));
    this.heartbeat = setInterval(() => {
      for (const ws of this.wss.clients) {
        if (ws.isAlive === false) { ws.terminate(); continue; }
        ws.isAlive = false;
        ws.ping();
      }
    }, 30_000);
  },

  onConnection(ws, req) {
    ws.isAlive = true;
    ws.on('pong', () => { ws.isAlive = true; });

    const url = new URL(req.url, 'http://localhost');
    let userId;
    try {
      userId = verifyToken(url.searchParams.get('token') || '');
    } catch {
      ws.close(4401, 'unauthorized');
      return;
    }

    if (!this.conns.has(userId)) this.conns.set(userId, new Set());
    this.conns.get(userId).add(ws);
    q.touchLastSeen.run(now(), userId);

    for (const uid of this.contacts(userId)) {
      this.notifyUser(uid, { type: 'presence', userId, online: true });
    }

    ws.on('message', (raw) => this.onMessage(userId, ws, raw));

    ws.on('close', () => {
      const set = this.conns.get(userId);
      if (set) {
        set.delete(ws);
        if (set.size === 0) this.conns.delete(userId);
      }
      if (!this.conns.has(userId)) {
        q.touchLastSeen.run(now(), userId);
        for (const uid of this.contacts(userId)) {
          this.notifyUser(uid, { type: 'presence', userId, online: false });
        }
      }
    });
    ws.on('error', () => ws.terminate());
  },

  onMessage(userId, ws, raw) {
    let data;
    try { data = JSON.parse(String(raw)); } catch { return; }
    if (data?.type === 'typing' && typeof data.chatId === 'string') {
      if (!q.isMember.get(data.chatId, userId)) return;
      const key = `${userId}:${data.chatId}`;
      const last = this.typingAt.get(key) || 0;
      if (now() - last < 1200) return; // троттлинг
      this.typingAt.set(key, now());
      for (const uid of q.chatMemberIds.all(data.chatId).map(r => r.user_id)) {
        if (uid !== userId) this.notifyUser(uid, { type: 'typing', chatId: data.chatId, userId });
      }
    }
  },

  contacts(userId) {
    return q.contactIds.all(userId, userId).map(r => r.uid);
  },

  isOnline(userId) {
    return this.conns.has(userId);
  },

  notifyUser(userId, event) {
    const set = this.conns.get(userId);
    if (!set) return;
    const payload = JSON.stringify(event);
    for (const ws of set) {
      if (ws.readyState === 1 /* OPEN */) ws.send(payload);
    }
  },

  notifyChat(chatId, event, { exclude } = {}) {
    for (const row of q.chatMemberIds.all(chatId)) {
      if (row.user_id !== exclude) this.notifyUser(row.user_id, event);
    }
  },
};

export default hub;
