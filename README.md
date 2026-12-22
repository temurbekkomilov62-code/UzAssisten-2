# UzAssistent — Multi-AI Agent Platformasi (React Web App)

UzAssistent is a multilingual (O'zbekcha, Русский, English) Multi-AI Agent web application rewritten into **React + TypeScript + Tailwind CSS (Vite)** from the Android project.

## Features

- **Multi-Provider AI Chat & Streaming**: Supports Google Gemini (`generateContent` / `streamGenerateContent`), OpenAI-compatible APIs (OpenAI, OpenRouter, Groq, Perplexity, Together, Fireworks, local Ollama), automatic fallback model profiles, and provider capability inspection (`/models`).
- **Search Modes & Focus**: `QUICK`, `PRO`, and `DEEP` research modes with `ALL`, `ACADEMIC`, `NEWS`, `VIDEO`, `SOCIAL`, and `FINANCE` focus filters. Powered by Tavily Web Search with CORS-safe Wikipedia/DuckDuckGo fallback and clickable `[1]` source citations.
- **Autonomous Agent Tools**: Built-in math evaluator, CORS-safe URL reader (`r.jina.ai` fallback), persistent AI long-term memory, downloadable file creation (`.md`, `.csv`, `.txt`, `.html`, `.json`, code), AI image generation, browser reminders, GitHub inspector, clipboard/geolocation tools, and security policies (`BlockedAppsPolicy` & `DangerousActionPolicy` confirmation prompts).
- **Live Voice & Vision**: Interactive `JarvisOrb` voice assistant with Web Speech API / Cloud Whisper STT, browser or Cloud TTS (OpenAI/ElevenLabs), microphone level visualizer, and live webcam vision snapshot support.
- **Studio, Spaces & Library**: Ready-to-run workflow templates, 5 built-in + custom AI specialist Spaces, Canvas artifact previewer (Markdown/Code/HTML sandbox), and local conversation search, pinning, renaming, Markdown download, and PDF print export.
- **Local Privacy**: All API keys, conversations, memory facts, and encrypted local account credentials persist in `localStorage`.

## Development

```bash
npm install
npm run dev
```

Runs on `http://localhost:3000`.
