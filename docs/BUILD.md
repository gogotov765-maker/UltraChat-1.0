# Сборка и деплой

## Требования

- **Android Studio** Ladybug (2024.2) или новее
- **JDK 17** (идёт в комплекте со студией)
- Android SDK: API 35 (студия предложит установить сама)
- Node.js 18+ для сервера

## Сборка приложения

1. Откройте Android Studio → **Open** → выберите папку `UltraChat/android`.
2. Дождитесь первого Gradle-синка (скачивает зависимости, 5–10 минут при первом запуске).
3. Нажмите **Run ▶** — приложение соберётся и запустится на эмуляторе/устройстве.

Сборка APK вручную:

```bash
cd android
./gradlew assembleDebug          # APK: app/build/outputs/apk/debug/app-debug.apk
./gradlew assembleRelease        # минифицированный R8-билд
```

### Типичные проблемы

| Проблема | Решение |
|---|---|
| `SDK location not found` | Создайте `android/local.properties`: `sdk.dir=/путь/к/Android/Sdk` |
| `Failed to install JDK` | File → Settings → Build → Gradle → Gradle JDK: выбрать 17 |
| Первый синк завис | Проверьте доступ к `dl.google.com` и `repo.maven.apache.org` |
| Ошибка `unbounded_medium` | Убедитесь, что файл лежит в `app/src/main/res/font/` (он в комплекте) |

## Сборка через GitHub Actions (без Android Studio)

В проекте есть готовый workflow: [.github/workflows/build-apk.yml](../.github/workflows/build-apk.yml). Он поднимает JDK 17, кеширует Gradle, гоняет юнит-тесты и собирает оба APK.

1. Залейте репозиторий на GitHub:

   ```bash
   cd UltraChat
   git init && git add -A && git commit -m "UltraChat 1.0"
   git branch -M main
   git remote add origin https://github.com/<ваш-логин>/ultrachat.git
   git push -u origin main
   ```

2. Откройте **Actions** в репозитории. Сборка запустится сама при изменениях в `android/`, либо кнопкой **Run workflow** (вкладка Actions → Build UltraChat APK → Run).
3. По завершении (первая сборка ~10–15 минут, дальше с кешем ~5–8) в деталях запуска появится артефакт **UltraChat-APK**:
   - `app-debug.apk` — подписан debug-ключом, **ставится на телефон сразу** (разрешите установку из неизвестных источников);
   - `app-release-unsigned.apk` — оптимизированный R8-билд, перед установкой нужно подписать своим ключом:

   ```bash
   keytool -genkeypair -v -keystore ultrachat.jks -alias ultrachat -keyalg RSA -keysize 2048 -validity 10000
   # и в android/app/build.gradle.kts добавьте signingConfigs с storeFile/… (см. документацию AGP)
   ```

Требования к раннеру уже учтены: ubuntu-latest содержит Android SDK с принятыми лицензиями, Gradle сам докачает недостающие платформы. Собирать backend в CI не нужно — приложение не зависит от него на этапе компиляции.

## Адрес сервера

| Где запускаете приложение | Адрес для настроек |
|---|---|
| Эмулятор Android Studio | `http://10.0.2.2:8080` (по умолчанию) |
| Телефон + компьютер в одной Wi-Fi | `http://<локальный-IP-компьютера>:8080` |
| Телефон + сервер в интернете | `https://ваш-домен` |

## Запуск сервера

```bash
cd backend
cp .env.example .env       # отредактируйте JWT_SECRET
npm install
npm start
```

Сервер хранит данные в `backend/data/ultrachat.db` (SQLite). Путь переопределяется `DB_PATH`.

## Деплой в интернет (VPS)

### Caddy + systemd (рекомендуется)

1. Загрузите папку `backend` на сервер, установите Node.js 20+.
2. `npm install --omit=dev`, создайте `.env` с сильным `JWT_SECRET` (например `openssl rand -hex 32`).
3. Файл `/etc/systemd/system/ultrachat.service`:

```ini
[Unit]
Description=UltraChat
After=network.target

[Service]
WorkingDirectory=/opt/ultrachat/backend
ExecStart=/usr/bin/node src/index.js
Restart=always
Environment=PORT=8080

[Install]
WantedBy=multi-user.target
```

4. `sudo systemctl enable --now ultrachat`
5. В `/etc/caddy/Caddyfile`:

```
ваш-домен {
    reverse_proxy 127.0.0.1:8080
}
```

Caddy сам получит TLS-сертификат. WebSocket (`/ws`) проксируется автоматически.

### Docker (альтернатива)

```bash
cd backend
docker build -t ultrachat-server .
docker run -d -p 8080:8080 -v ultrachat-data:/app/data ultrachat-server
```

После деплоя укажите в настройках приложения `https://ваш-домен` и уберите `android:usesCleartextTraffic` из манифеста, если хотите запретить http-подключения.
