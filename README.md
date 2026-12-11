# DevOps kontent agenti

Admin Telegram botga mavzu yozadi → agent Telegram post, Instagram caption va vertikal video (Reels)
tayyorlaydi → admin preview'ni tasdiqlasa, material Telegram kanal va Instagram'ga chiqadi.

## Stek
Java 17, Spring Boot 3.x, Maven, `RestClient`, Java2D (slaydlar), tizimdagi `ffmpeg`/`ffprobe`.

## Ishga tushirish

```bash
cp .env.example .env   # qiymatlarni to'ldiring
mvn -q package
set -a && . ./.env && set +a && java -jar target/devops-content-agent-*.jar
```

Bot'siz lokal test (kalitlarsiz, jim ovoz bilan) — sample JSON'dan video:

```bash
AGENT_SAMPLE_FILE=samples/docker-basics.json TTS_PROVIDER=none java -jar target/devops-content-agent-*.jar
# natija: work/sample-<vaqt>/final.mp4
```

Docker:

```bash
docker build -t devops-agent .
docker run --env-file .env -v "$PWD/work:/app/work" devops-agent
```

## Bot
- Admin (`TELEGRAM_ADMIN_CHAT_ID`) botga mavzu yozadi → "⏳ tayyorlanmoqda" → preview: video, Telegram post,
  Instagram caption va [✅ Chiqarish] [🔄 Qayta] [❌ Bekor] tugmalari.
- Boshqa chat'lardan kelgan xabarlar e'tiborsiz qoldiriladi.
- Bot kanalga **admin** qilingan bo'lishi kerak. Oddiy Bot API orqali video ≤50 MB.
- [✅ Chiqarish] → avval Telegram kanal (video + post), keyin Instagram Reels. Admin'ga natija:
  `✅ Telegram: havola`, `❌ Instagram: sabab` va faqat yiqilgan platforma uchun [🔁 qayta urinish] tugmasi.
- Instagram `INSTAGRAM_ENABLED=true` bo'lsagina ulanadi (resumable upload — public URL kerak emas).
  Kerak: Professional akkaunt + Facebook Page, `instagram_basic` va `instagram_content_publish` ruxsatli
  long-lived token, IG user id.
- `/plan` — mavzularni oldindan rejalashtirish (vaqt `AGENT_TIMEZONE`, odatda Asia/Tashkent):

  ```
  /plan
  2026-12-15 09:00 Docker nima?
  2026-12-16 18:30 Docker volume
  ```

  Vaqti kelganda (har daqiqada tekshiriladi) kontent tayyorlanib admin'ga review'ga yuboriladi;
  chiqarish baribir admin tasdig'i bilan. Bo'sh `/plan` joriy rejani ko'rsatadi.

## Saqlash
- `DB_URL` berilsa — PostgreSQL (`drafts` jadvali, sxemani Flyway yaratadi), draftlar va reja restart'dan omon qoladi.
  Restart paytida tayyorlanayotgan/chiqarilayotgan draftlar `FAILED` qilinadi (🔄 Qayta bilan davom ettirish mumkin).
- `DB_URL` bo'sh bo'lsa — xotirada (lokal test, sample rejimi uchun).
- Haqiqiy PostgreSQL bilan testlar: `TEST_PG_URL=jdbc:postgresql://localhost:5432/agent_test TEST_PG_USER=... mvn test`

## Sozlamalar
Barcha sozlamalar `application.yml` dagi `agent.*` bo'limida, qiymatlar env o'zgaruvchilaridan olinadi
(ro'yxat: `.env.example`). Sirlarni kodga yozmang.

## Paketlar
- `config` — `AgentProperties`, `MediaConfig`
- `content` — kontent modeli, Claude generator, validator
- `media` — slayd render, TTS, ffmpeg
- `draft` — draftlar
- `publish` — Telegram/Instagram publisher'lari
- `bot` — Telegram bot (long polling)
- `pipeline` — `ContentPipeline`, `SampleRunner`
