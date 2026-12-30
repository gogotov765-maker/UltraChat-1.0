/**
 * Дымовой тест UltraChat: два пользователя, чат, сообщения, WS-события.
 * Запуск: npm test (сервер должен быть запущен на http://127.0.0.1:8080)
 */
import WebSocket from 'ws';

const BASE = process.env.BASE_URL || 'http://127.0.0.1:8080';
let passed = 0;

function ok(name, cond) {
  if (!cond) {
    console.error(`✗ ${name}`);
    process.exit(1);
  }
  passed++;
  console.log(`✓ ${name}`);
}

const sleep = (ms) => new Promise(r => setTimeout(r, ms));

async function api(path, { method = 'GET', token, body } = {}) {
  const res = await fetch(BASE + path, {
    method,
    headers: {
      'content-type': 'application/json',
      ...(token ? { authorization: `Bearer ${token}` } : {}),
    },
    body: body ? JSON.stringify(body) : undefined,
  });
  const json = await res.json().catch(() => ({}));
  if (!res.ok) throw new Error(`${method} ${path} -> ${res.status}: ${JSON.stringify(json)}`);
  return json;
}

function wsConnect(token) {
  return new Promise((resolve, reject) => {
    const ws = new WebSocket(BASE.replace(/^http/, 'ws') + '/ws?token=' + token);
    const events = [];
    ws.on('message', raw => events.push(JSON.parse(String(raw))));
    ws.on('open', () => resolve({ ws, events }));
    ws.on('error', reject);
  });
}

async function waitFor(events, type, timeoutMs = 5000) {
  const start = Date.now();
  while (Date.now() - start < timeoutMs) {
    const found = events.find(e => e.type === type);
    if (found) return found;
    await sleep(50);
  }
  throw new Error(`Событие ${type} не получено за ${timeoutMs} мс`);
}

// Ждём готовности сервера
for (let i = 0; i < 50; i++) {
  try { await api('/api/health'); break; } catch { await sleep(200); }
}

const suffix = Date.now();
const alice = await api('/api/auth/register', {
  method: 'POST',
  body: { email: `alice${suffix}@test.io`, password: 'secret1', displayName: 'Алиса' },
});
ok('регистрация Алисы', alice.token && alice.user.id);

const bob = await api('/api/auth/register', {
  method: 'POST',
  body: { email: `bob${suffix}@test.io`, password: 'secret2', displayName: 'Боб' },
});
ok('регистрация Боба', bob.token && bob.user.id);

try {
  await api('/api/auth/register', { method: 'POST', body: { email: alice.user.email, password: 'xxxxxx', displayName: 'Дубль' } });
  ok('повторная регистрация отклонена', false);
} catch (e) { ok('повторная регистрация отклонена (409)', String(e).includes('409')); }

const login = await api('/api/auth/login', { method: 'POST', body: { email: alice.user.email, password: 'secret1' } });
ok('вход по почте', login.user.displayName === 'Алиса');

try {
  await api('/api/auth/login', { method: 'POST', body: { email: alice.user.email, password: 'wrong!' } });
  ok('неверный пароль отклонён', false);
} catch (e) { ok('неверный пароль отклонён (401)', String(e).includes('401')); }

const found = await api(`/api/users/search?q=${bob.user.email}`, { token: alice.token });
ok('поиск пользователя', found.length === 1 && found[0].id === bob.user.id);

const chat = await api('/api/chats', { method: 'POST', token: alice.token, body: { peerId: bob.user.id } });
ok('создание чата', chat.id && chat.peer.id === bob.user.id);

const aliceWs = await wsConnect(alice.token);
const bobWs = await wsConnect(bob.token);
await sleep(300);

await api(`/api/chats/${chat.id}/messages`, { method: 'POST', token: bob.token, body: { text: 'Привет, Алиса!', clientId: 'c1' } });
const msgEvent = await waitFor(aliceWs.events, 'message.new');
ok('WS: сообщение доставлено в реальном времени', msgEvent.message.text === 'Привет, Алиса!');

await aliceWs.ws.send(JSON.stringify({ type: 'typing', chatId: chat.id }));
const typing = await waitFor(bobWs.events, 'typing');
ok('WS: индикатор набора текста', typing.userId === alice.user.id);

await api(`/api/chats/${chat.id}/read`, { method: 'POST', token: alice.token, body: { messageId: msgEvent.message.id } });
const readEvent = await waitFor(bobWs.events, 'message.read');
ok('WS: отметка о прочтении', readEvent.messageId === msgEvent.message.id);

const history = await api(`/api/chats/${chat.id}/messages`, { token: alice.token });
ok('история сообщений', history.length === 1);

await api(`/api/chats/${chat.id}/messages`, { method: 'POST', token: alice.token, body: { text: 'Как дела?' } });
const chatsBob = await api('/api/chats', { token: bob.token });
const bobChat = chatsBob.find(c => c.id === chat.id);
ok('счётчик непрочитанных у Боба = 1', bobChat.unread === 1 && bobChat.lastMessage.text === 'Как дела?');

aliceWs.ws.close();
bobWs.ws.close();

console.log(`\nВсе проверки пройдены: ${passed}`);
process.exit(0);
