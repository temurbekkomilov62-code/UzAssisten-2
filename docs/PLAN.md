# UzAssistent: reja

## Modullar
- `app`: Application, MainActivity, navigatsiya, Hilt grafi.
- `core`: tema, umumiy Compose komponentlar, satrlar (uz/ru/en), keyin `prompts/SystemPrompts.kt`.
- `domain`: modellar va interfeyslar (`AiProvider`, `SearchProvider`, `VoiceEngine`, `ImageProvider`, `EmbeddingProvider`, `Tool`).
- `data`: DataStore, Room, Retrofit/OkHttp adapterlari, FallbackManager.
- `feature-*`: ekranlar va ViewModel'lar (home, discover, library, spaces, settings; keyin chat, voice, files, agent).

## Bosqichlar
1. Gradle, modullar, tema, navigatsiya, ikonka, CI (**bajarildi**).
2. Chat, streaming, OpenAI-mos provayder, Tavily qidiruv, manbalar, Library (**bajarildi**; Gemini/Anthropic adapterlari va Brave/Exa keyin).
3. Lokal AI (Ollama/llama-server), Termux ustasi, FallbackManager.
4. Fayl va rasm (kirish, tahlil, chiqish, Canvas/Artifacts).
5. Agent asboblari, ruxsat siyosati, Routines.
6. Ovoz (STT-LLM-TTS, keyin speech-to-speech), overlay, assistant roli.
7. Discover, Spaces, vidjet, Memory, lokalizatsiya, testlar, README.

`SystemPrompts.kt` `domain/prompts` ichida (core Android moduli bo'lgani uchun, pipeline domain'da ishlashi kerak).
