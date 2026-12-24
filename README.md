# UzAssistent (Web / React)

**UzAssistent** — o'zbek, rus va ingliz tillarida ishlaydigan AI-assistent va agent platformasining **React + TypeScript + Vite** veb-ilovasi.

## Asosiy imkoniyatlar

- **Multi-Provider AI Streaming**: OpenAI-mos API (OpenRouter, OpenAI, Groq, Perplexity, Ollama) hamda Google Gemini REST API bilan SSE oqimli javoblar va zaxira (fallback) modellar zanjiri.
- **Veb-qidiruv va Manbalar (Citations)**: Tavily Search API yoki bepul Wikipedia qidiruvi orqali `[1][2]` manba havolalari hamda keyingi tavsiya savollar.
- **Agent Asboblari (Tools)**:
  - `calculate`: Matematik ifodalar (trigonometriya, ildiz, logarifm).
  - `create_file`: Brauzerda yuklab olinadigan `.pdf`, `.csv`, `.md`, `.txt`, `.html`, `.json` fayllar yaratish.
  - `generate_image`: API orqali AI rasm yaratish va yuklab olish.
  - `schedule_reminder` / `schedule_routine`: Brauzer eslatmalari va vazifalar jadvali.
  - `remember_fact`: Uzoq muddatli AI xotirasi.
  - `github_repos` / `github_read_file`: GitHub repozitoriyalar bilan ishlash.
  - `open_app` / `run_app_action`: Veb-ilovalarni (Telegram, YouTube, Gmail, Maps, GitHub) xavfsiz ochish.
- **Xavfsizlik siyosati**:
  - `BlockedAppsPolicy`: O'zbekiston bank va to'lov ilovalarini (Click, Payme, Uzum Bank, Kapitalbank va b.) avtomatik bloklash.
  - `DangerousActionPolicy`: Xabar, email va qo'ng'iroqlardan oldin 60 soniyalik *"Yuboraymi, janob?"* tasdiqlash kartasi.
- **Jonli Ovozli Muloqot (Voice Call)**: Web Speech API ovoz aniqlash, ElevenLabs / OpenAI TTS / brauzer sintezatori va ixtiyoriy kamera (Live Vision) tahlili.
- **Bo'limlar (Spaces), Kutubxona (Library) va Discover**: 5 ta tayyor AI mutaxassisi, shaxsiy Space yaratish, suhbatlarni qidirish/pinlash/eksport qilish (`.md`).
- **Trilingual UI & Obsidian Dizayn**: `UZ`, `RU`, `EN` tillari, Obsidian Dark / Light / Teal mavzulari, Token Control va `localStorage` saqlash tizimi.

## Ishga tushirish

```bash
npm install
npm run dev
```

Ilova `http://0.0.0.0:3000` portida ishga tushadi.

## Tuzilish

- `src/domain/` — `AskPipeline`, `SystemPrompts`, `ApiConfigPolicy`, `BlockedAppsPolicy`, `DangerousActionPolicy`, `MathEvaluator`, `DocumentRag`.
- `src/services/` — `aiClient`, `searchClient`, `agentTools`, `speechService`, `phoneAppsCatalog`, `storage` (`localStorage`).
- `src/screens/` — `HomeScreen`, `ChatScreen`, `VoiceCallScreen`, `DiscoverScreen`, `LibraryScreen`, `SpacesScreen`, `AgentsScreen`, `ConnectedAppsScreen`, `SettingsScreen`.
- `src/i18n/` — `UZ`, `RU`, `EN` tarjima lug'atlari.
