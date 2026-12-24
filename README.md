# UzAssistent 2

**UzAssistent** — o‘zbek, rus va ingliz tillarida ishlaydigan AI-assistent, ovozli yordamchi va ulagichlar (Connectors) platformasi. Loyiha ham **veb-ilova**, ham **GitHub Actions orqali avtomatik Android APK** yig‘ish uchun moslashtirilgan.

## Asosiy imkoniyatlar

- **Multi-Provider AI Streaming**: OpenAI-mos API (OpenRouter, OpenAI, Groq, Perplexity, Ollama) hamda Google Gemini REST API bilan oqimli javoblar va zaxira modellar zanjiri.
- **Ulagichlar (Connectors) markazi**:
  - **Google Workspace va Bulutli Zaxira**: Google Drive, Gmail, Google Calendar, Google Docs, Google Sheets hamda suhbatlar/bo‘shliqlar/xotirani Drive’ga zaxiralash va tiklash.
  - **Git va Tashqi Servislar**: GitHub, Notion, Slack, Spotify (OAuth 2.0 yoki shaxsiy token orqali) hamda maxsus Webhook / REST API ulagichlari.
- **Veb-qidiruv va Manbalar (Citations)**: Tavily Search API yoki Wikipedia qidiruvi orqali manbali javoblar.
- **Agent Asboblari**: Matematika (`calculate`), fayl yaratish (`create_file`), AI rasm generatsiyasi (`generate_image`), eslatmalar, xotira va ilova/fayl boshqaruvi.
- **Jonli Ovozli Muloqot (Voice Call)**: Ovozni aniqlash, TTS va kamera (Live Vision).
- **Xavfsizlik**: To‘lov ilovalarini bloklash (`BlockedAppsPolicy`) va xat/tadbir/webhook kabi xavfli amallardan oldin tasdiqlash oynasi.

## Ishga tushirish (Lokal / Server)

```bash
npm install
npm run dev
```

Ilova `0.0.0.0:3000` portida ishga tushadi (`server.ts` — Express + Vite).

## GitHub orqali Android APK yaratish

Repozitoriyga `main` yoki `master` branch’iga **push** qilganingizda `.github/workflows/build-apk.yml` ishga tushadi:

1. React/Vite ilovani yig‘adi (`npm run build`).
2. Capacitor orqali Android Gradle loyihasini tayyorlaydi (`uz.assistent.app`).
3. **Actions → Build Android APK** bo‘limida **`UzAssistent-debug`** (`.apk`) faylini yuklab olish uchun tayyorlaydi.

> **Eslatma (Screen Agent haqida):** Capacitor APK ichida kamera, mikrofon, fayllar, AI chat va barcha Ulagichlar to‘liq ishlaydi. Telefondagi *boshqa ilovalar* ustidan avtomatik tugma bosish (`AccessibilityService`) esa faqat native Kotlin `UzScreenAgentService` moduli ulanganda ishlaydi.
