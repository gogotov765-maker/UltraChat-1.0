# HTTP API

Базовый адрес: `<server>/api`. Авторизация: заголовок `Authorization: Bearer <token>` (кроме `/health` и `/auth/*`).

Формат ошибок: `{ "error": "<код>", "message": "<человекочитаемо>" }`.

## Аутентификация

| Метод | Путь | Тело | Ответ |
|---|---|---|---|
| POST | `/auth/register` | `{ email, password, displayName }` | `201 { token, user }` |
| POST | `/auth/login` | `{ email, password }` | `200 { token, user }` |

Коды ошибок: `bad_email`, `weak_password`, `bad_name`, `email_taken` (409), `bad_credentials` (401).

## Профиль

| Метод | Путь | Ответ/Тело |
|---|---|---|
| GET | `/me` | `User` |
| PATCH | `/me` | `{ displayName?, bio?, avatarColor? }` → `User` |

`User = { id, email, displayName, bio, avatarColor, lastSeen }`

## Пользователи

| Метод | Путь | Описание |
|---|---|---|
| GET | `/users/search?q=<строка>` | Поиск по e-mail/имени, до 10 результатов |

## Чаты

| Метод | Путь | Описание |
|---|---|---|
| GET | `/chats` | Список чатов с последним сообщением и непрочитанными |
| POST | `/chats` | `{ peerId }` — создать/открыть личный чат → `Chat` |

`Chat = { id, peer: User, lastMessage: Message?, unread, peerReadMessageId, updatedAt }`

## Сообщения

| Метод | Путь | Описание |
|---|---|---|
| GET | `/chats/:id/messages?limit=50&beforeId=<id>` | История (пагинация назад по `beforeId`) |
| POST | `/chats/:id/messages` | `{ text, clientId? }` → `201 Message` |
| POST | `/chats/:id/read` | `{ messageId }` — отметить прочитанным |

`Message = { id, chatId, senderId, text, createdAt, clientId? }`

## WebSocket

Подключение: `ws(s)://<server>/ws?token=<JWT>`.

**Сервер → клиент** (JSON, дискриминатор `type`):

| type | Полезная нагрузка |
|---|---|
| `message.new` | `{ chatId, message }` |
| `message.read` | `{ chatId, userId, messageId }` |
| `chat.new` | `{ chatId }` |
| `presence` | `{ userId, online }` |
| `typing` | `{ chatId, userId }` |

**Клиент → сервер:**

| type | Полезная нагрузка |
|---|---|
| `typing` | `{ chatId }` (троттлинг 1.2 с на стороне сервера) |

Keep-alive: ping/pong каждые 30 секунд. События `presence` рассылаются только контактам (пользователям, с которыми есть общий чат).
