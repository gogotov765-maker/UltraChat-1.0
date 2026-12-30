import fs from 'node:fs';
import path from 'node:path';
import Database from 'better-sqlite3';
import { config } from './config.js';

fs.mkdirSync(path.dirname(config.dbPath), { recursive: true });

export const db = new Database(config.dbPath);
db.pragma('journal_mode = WAL');
db.pragma('foreign_keys = ON');

db.exec(`
CREATE TABLE IF NOT EXISTS users (
  id            TEXT PRIMARY KEY,
  email         TEXT NOT NULL UNIQUE,
  password_hash TEXT NOT NULL,
  display_name  TEXT NOT NULL,
  bio           TEXT NOT NULL DEFAULT '',
  avatar_color  INTEGER NOT NULL DEFAULT 0,
  created_at    INTEGER NOT NULL,
  last_seen     INTEGER NOT NULL
);

CREATE TABLE IF NOT EXISTS chats (
  id         TEXT PRIMARY KEY,
  created_at INTEGER NOT NULL
);

CREATE TABLE IF NOT EXISTS chat_members (
  chat_id              TEXT NOT NULL REFERENCES chats(id) ON DELETE CASCADE,
  user_id              TEXT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  last_read_message_id TEXT,
  PRIMARY KEY (chat_id, user_id)
);

CREATE TABLE IF NOT EXISTS messages (
  id         TEXT PRIMARY KEY,
  chat_id    TEXT NOT NULL REFERENCES chats(id) ON DELETE CASCADE,
  sender_id  TEXT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  text       TEXT NOT NULL,
  created_at INTEGER NOT NULL,
  client_id  TEXT
);

CREATE INDEX IF NOT EXISTS idx_messages_chat_time ON messages(chat_id, created_at);
CREATE INDEX IF NOT EXISTS idx_members_user ON chat_members(user_id);
`);

export const q = {
  insertUser: db.prepare(
    `INSERT INTO users (id, email, password_hash, display_name, bio, avatar_color, created_at, last_seen)
     VALUES (@id, @email, @password_hash, @display_name, @bio, @avatar_color, @created_at, @last_seen)`),
  userByEmail: db.prepare('SELECT * FROM users WHERE email = ?'),
  userById: db.prepare('SELECT * FROM users WHERE id = ?'),
  updateUser: db.prepare('UPDATE users SET display_name = ?, bio = ?, avatar_color = ? WHERE id = ?'),
  touchLastSeen: db.prepare('UPDATE users SET last_seen = ? WHERE id = ?'),
  searchUsers: db.prepare(
    `SELECT * FROM users
     WHERE id != ? AND (email LIKE ? OR display_name LIKE ?)
     ORDER BY display_name LIMIT 10`),

  insertChat: db.prepare('INSERT INTO chats (id, created_at) VALUES (?, ?)'),
  insertMember: db.prepare('INSERT INTO chat_members (chat_id, user_id) VALUES (?, ?)'),
  findDirectChat: db.prepare(
    `SELECT c.id FROM chats c
     JOIN chat_members m ON m.chat_id = c.id
     WHERE c.id IN (SELECT chat_id FROM chat_members GROUP BY chat_id HAVING COUNT(*) = 2)
       AND m.user_id IN (?, ?)
     GROUP BY c.id HAVING COUNT(DISTINCT m.user_id) = 2`),
  chatMemberIds: db.prepare('SELECT user_id FROM chat_members WHERE chat_id = ?'),
  isMember: db.prepare('SELECT 1 FROM chat_members WHERE chat_id = ? AND user_id = ?'),
  memberRow: db.prepare('SELECT * FROM chat_members WHERE chat_id = ? AND user_id = ?'),
  userChatIds: db.prepare('SELECT chat_id FROM chat_members WHERE user_id = ?'),
  setLastRead: db.prepare('UPDATE chat_members SET last_read_message_id = ? WHERE chat_id = ? AND user_id = ?'),

  insertMessage: db.prepare(
    `INSERT INTO messages (id, chat_id, sender_id, text, created_at, client_id)
     VALUES (@id, @chat_id, @sender_id, @text, @created_at, @client_id)`),
  messageById: db.prepare('SELECT * FROM messages WHERE id = ?'),
  lastMessage: db.prepare('SELECT * FROM messages WHERE chat_id = ? ORDER BY created_at DESC, id DESC LIMIT 1'),
  listMessagesAll: db.prepare('SELECT * FROM messages WHERE chat_id = ? ORDER BY created_at DESC, id DESC LIMIT ?'),
  listMessagesBefore: db.prepare(
    `SELECT * FROM messages WHERE chat_id = ? AND (created_at < ? OR (created_at = ? AND id < ?))
     ORDER BY created_at DESC, id DESC LIMIT ?`),
  unreadCount: db.prepare(
    `SELECT COUNT(*) AS n FROM messages
     WHERE chat_id = ? AND id > COALESCE(?, '') AND sender_id != ?`),
  contactIds: db.prepare(
    `SELECT DISTINCT m2.user_id AS uid
     FROM chat_members m1 JOIN chat_members m2 ON m1.chat_id = m2.chat_id
     WHERE m1.user_id = ? AND m2.user_id != ?`),
};

export function listMessages(chatId, beforeId, limit) {
  if (beforeId) {
    const pivot = q.messageById.get(beforeId);
    if (pivot) {
      return q.listMessagesBefore.all(chatId, pivot.created_at, pivot.created_at, pivot.id, limit).reverse();
    }
  }
  return q.listMessagesAll.all(chatId, limit).reverse();
}
