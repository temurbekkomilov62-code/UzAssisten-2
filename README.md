# UzAssistent

O'zbek tilidagi universal AI-yordamchi (Android). Manbali qidiruv, chat, ovozli suhbat, agent vositalari, ekran agenti va vidjet.

## Holat (v0.1.0, preview)

- **Chat:** OpenAI-mos streaming (OpenAI, Gemini, Groq, Perplexity, Ollama va boshqalar), Quick/Pro/Deep rejimlari, manbali javoblar `[1][2]`, Tavily veb-qidiruv, fayl va rasm biriktirish, xotira.
- **Ovoz:** jonli ovozli suhbat (STT → LLM → TTS), tashqi TTS/STT provayderlari, "Jarvis" uyg'otish so'zi (Vosk/Porcupine), ovozli kamera ko'rish.
- **Agent:** telefon amallari (ilova ochish, budilnik, eslatma), ekran agenti (Maxsus imkoniyatlar ruxsati bilan), ulangan ilovalar.
- **Ilova:** mahalliy xavfsiz akkaunt, 3 til (uz/ru/en), to'q/yorug' mavzu, token nazorati, bosh ekran vidjeti, eksport.
- **Dizayn:** to'q obsidian fon, amber → binafsha → firuza urg'u ranglari, bitta brend logotipi (ikonka, adaptive ikonka, store ikonkasi).

## Birinchi ishga tushirish

1. Ilovani ochib, akkaunt yarating (ma'lumotlar qurilmada saqlanadi).
2. **Sozlamalar → AI va Model sozlamalari → API kalit**: provayder kalitini kiriting (Base URL, model va kalit avtomatik aniqlanadi yoki qo'lda kiritiladi).
3. Veb-qidiruv uchun Tavily kaliti ixtiyoriy. Ovoz va uyg'otish so'zi xuddi shu bo'limda sozlanadi.

Kalitlar qurilmada shifrlangan saqlanadi.

## Tuzilma

- `app` — Application, MainActivity, navigatsiya, yon menyu, pastki tablar, vidjet, xizmatlar.
- `core` — tema (`UzTheme`: yorug'/to'q/tizim, Teal/Mono/Dynamic), umumiy komponentlar, matnlar (`values`, `values-ru`, `values-en`).
- `domain` — sof Kotlin: modellar, interfeyslar, siyosatlar, promptlar.
- `data` — DataStore, Room, AI provayderlar, auth (`RoomAuthRepository`).
- `feature-home|chat|discover|library|spaces|settings` — ekranlar va ViewModel'lar.

## APK va CI

`main` branchga push qilinganda **Actions → Build and Release APK** ishlaydi:

1. Unit testlar (`domain`, `data`, `feature-home`, `feature-chat`, `feature-settings`).
2. Debug APK yig'iladi.
3. APK **Artifacts → UzAssistent-APK** ga yuklanadi va `v0.1.0-preview` release'ga qo'shiladi.

## Mahalliy qurish

JDK 17 + Android SDK (platform 35, build-tools 35.0.0):

```bash
./gradlew :app:assembleDebug
```

Kam xotirali muhitda (4 GB RAM) sekin rejim:

```bash
./gradlew :app:assembleDebug --no-daemon --no-parallel --max-workers=1 \
  -Dorg.gradle.jvmargs="-Xmx1800m -XX:MaxMetaspaceSize=512m -Dfile.encoding=UTF-8" \
  -Pkotlin.compiler.execution.strategy=in-process
```

Foydali skriptlar:

- Statik tekshiruv (tarjima kalitlari, sinxronlik): `python3 scripts/static_check.py`
- Ikonkalarni qayta yasash: `pip install pillow && python3 scripts/generate_icon.py`

## Testlar

Hozir ViewModel va mantiq uchun JVM unit testlar bor. Ekranlar (UI) testlari keyingi bosqichda qo'shiladi.

## Yo'l xaritasi

- UI testlari (kirish, chat yuborish, sozlamalarni saqlash).
- Katta ekranlarni bo'limlarga ajratish (sozlamalar, ovozli suhbat).
- "Agentlar xonasi" (ko'p agentli hamkorlik) va API/Token ekrani.
