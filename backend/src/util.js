import crypto from 'node:crypto';

export const now = () => Date.now();
export const uuid = () => crypto.randomUUID();

export const AVATAR_COLORS = [
  0xff5b5bd6, 0xff00a884, 0xffe17076, 0xff7bc862,
  0xffe5ca77, 0xffa695e7, 0xffee8aa9, 0xff6ec9cb,
];

export function publicUser(row) {
  if (!row) return null;
  return {
    id: row.id,
    email: row.email,
    displayName: row.display_name,
    bio: row.bio ?? '',
    avatarColor: row.avatar_color,
    lastSeen: row.last_seen,
  };
}

export function publicMessage(row) {
  if (!row) return null;
  return {
    id: row.id,
    chatId: row.chat_id,
    senderId: row.sender_id,
    text: row.text,
    createdAt: row.created_at,
    clientId: row.client_id ?? null,
  };
}

export const isValidEmail = (s) =>
  typeof s === 'string' && s.length <= 254 && /^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(s);
