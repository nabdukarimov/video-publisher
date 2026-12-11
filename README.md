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
