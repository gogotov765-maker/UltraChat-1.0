import { Router } from 'express';
import { db, q, listMessages } from './db.js';
import { hashPassword, verifyPassword, signToken, requireAuth } from './auth.js';
import hub from './ws.js';
import { now, uuid, AVATAR_COLORS, publicUser, publicMessage, isValidEmail } from './util.js';

export const router = Router();

function chatDto(chatId, meId) {
  const members = db.prepare(
    `SELECT u.*, cm.last_read_message_id FROM chat_members cm JOIN users u ON u.id = cm.user_id
     WHERE cm.chat_id = ?`).all(chatId);
  const me = members.find(m => m.id === meId);
  const peer = members.find(m => m.id !== meId);
  const last = q.lastMessage.get(chatId);
  const chatRow = db.prepare('SELECT * FROM chats WHERE id = ?').get(chatId);
  const unread = q.unreadCount.get(chatId, me?.last_read_message_id ?? null, meId).n;
  return {
    id: chatId,
    peer: publicUser(peer) ?? null,
    lastMessage: publicMessage(last),
    unread,
    peerReadMessageId: peer?.last_read_message_id ?? null,
    updatedAt: last?.created_at ?? chatRow.created_at,
  };
}

// ---------- Публичные маршруты ----------

router.get('/health', (_req, res) => {
  res.json({ ok: true, name: 'UltraChat', users: db.prepare('SELECT COUNT(*) AS n FROM users').get().n });
});

router.post('/auth/register', (req, res) => {
  const email = String(req.body?.email ?? '').trim().toLowerCase();
  const password = String(req.body?.password ?? '');
  const displayName = String(req.body?.displayName ?? '').trim();

  if (!isValidEmail(email)) return res.status(400).json({ error: 'bad_email', message: 'Некорректный e-mail' });
  if (password.length < 6) return res.status(400).json({ error: 'weak_password', message: 'Пароль: минимум 6 символов' });
  if (displayName.length < 2 || displayName.length > 40) {
    return res.status(400).json({ error: 'bad_name', message: 'Имя: от 2 до 40 символов' });
  }
  if (q.userByEmail.get(email)) return res.status(409).json({ error: 'email_taken', message: 'Этот e-mail уже зарегистрирован' });

  const user = {
    id: uuid(),
    email,
    password_hash: hashPassword(password),
    display_name: displayName,
    bio: '',
    avatar_color: AVATAR_COLORS[Math.floor(Math.random() * AVATAR_COLORS.length)],
    created_at: now(),
    last_seen: now(),
  };
  q.insertUser.run(user);
  res.status(201).json({ token: signToken(user.id), user: publicUser(user) });
});

router.post('/auth/login', (req, res) => {
  const email = String(req.body?.email ?? '').trim().toLowerCase();
  const password = String(req.body?.password ?? '');
  const row = q.userByEmail.get(email);
  if (!row || !verifyPassword(password, row.password_hash)) {
    return res.status(401).json({ error: 'bad_credentials', message: 'Неверный e-mail или пароль' });
  }
  q.touchLastSeen.run(now(), row.id);
  res.json({ token: signToken(row.id), user: publicUser(row) });
});

// ---------- Защищённые маршруты ----------

router.use(requireAuth);

router.get('/me', (req, res) => {
  res.json(publicUser(q.userById.get(req.userId)));
});

router.patch('/me', (req, res) => {
  const row = q.userById.get(req.userId);
  const name = req.body?.displayName !== undefined ? String(req.body.displayName).trim() : row.display_name;
  const bio = req.body?.bio !== undefined ? String(req.body.bio).slice(0, 200) : row.bio;
  const color = req.body?.avatarColor !== undefined ? Number(req.body.avatarColor) : row.avatar_color;
  if (name.length < 2 || name.length > 40) return res.status(400).json({ error: 'bad_name', message: 'Имя: от 2 до 40 символов' });
  if (!Number.isInteger(color) || color < 0 || color >= AVATAR_COLORS.length) {
    return res.status(400).json({ error: 'bad_color', message: 'Недопустимый цвет' });
  }
  q.updateUser.run(name, bio, color, req.userId);
  res.json(publicUser(q.userById.get(req.userId)));
});

router.get('/users/search', (req, res) => {
  const query = String(req.query.q ?? '').trim();
  if (query.length < 2) return res.json([]);
  const like = `%${query.replace(/[%_]/g, '\\$&')}%`;
  const rows = q.searchUsers.all(req.userId, like, like);
  res.json(rows.map(publicUser));
});

router.get('/chats', (req, res) => {
  const ids = q.userChatIds.all(req.userId).map(r => r.chat_id);
  res.json(ids.map(id => chatDto(id, req.userId)));
});

router.post('/chats', (req, res) => {
  const peerId = String(req.body?.peerId ?? '');
  const peer = q.userById.get(peerId);
  if (!peer) return res.status(404).json({ error: 'user_not_found', message: 'Пользователь не найден' });
  if (peerId === req.userId) return res.status(400).json({ error: 'self_chat', message: 'Нельзя открыть чат с самим собой' });

  let chatId = q.findDirectChat.get(req.userId, peerId)?.id;
  if (!chatId) {
    chatId = uuid();
    const tx = db.transaction(() => {
      q.insertChat.run(chatId, now());
      q.insertMember.run(chatId, req.userId);
      q.insertMember.run(chatId, peerId);
    });
    tx();
    hub.notifyUser(peerId, { type: 'chat.new', chatId });
  }
  res.json(chatDto(chatId, req.userId));
});

router.get('/chats/:id/messages', (req, res) => {
  const chatId = req.params.id;
  if (!q.isMember.get(chatId, req.userId)) return res.status(403).json({ error: 'forbidden' });
  const limit = Math.min(Number(req.query.limit ?? 50) || 50, 100);
  res.json(listMessages(chatId, req.query.beforeId, limit).map(publicMessage));
});

router.post('/chats/:id/messages', (req, res) => {
  const chatId = req.params.id;
  if (!q.isMember.get(chatId, req.userId)) return res.status(403).json({ error: 'forbidden' });
  const text = String(req.body?.text ?? '').trim();
  if (!text || text.length > 4000) return res.status(400).json({ error: 'bad_text', message: 'Сообщение: 1–4000 символов' });

  const msg = {
    id: uuid(),
    chat_id: chatId,
    sender_id: req.userId,
    text,
    created_at: now(),
    client_id: req.body?.clientId ?? null,
  };
  q.insertMessage.run(msg);
  hub.notifyChat(chatId, { type: 'message.new', chatId, message: publicMessage(msg) });
  res.status(201).json(publicMessage(msg));
});

router.post('/chats/:id/read', (req, res) => {
  const chatId = req.params.id;
  const messageId = String(req.body?.messageId ?? '');
  if (!q.isMember.get(chatId, req.userId)) return res.status(403).json({ error: 'forbidden' });
  if (!q.messageById.get(messageId)) return res.status(404).json({ error: 'message_not_found' });
  q.setLastRead.run(messageId, chatId, req.userId);
  hub.notifyChat(chatId, { type: 'message.read', chatId, userId: req.userId, messageId }, { exclude: req.userId });
  res.json({ ok: true });
});
