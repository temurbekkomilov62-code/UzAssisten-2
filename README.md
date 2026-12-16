# UzAssistent

O'zbek tilidagi universal AI-yordamchi (Android): manbali qidiruv, chat, lokal AI (Termux), agent vositalari, ovoz. Dizayn va nom original.

**Holat:** 1-2 bosqichlar tayyor: arxitektura, tema, CI va **chat**: OpenAI-mos streaming, Tavily veb-qidiruv, manbali javoblar `[1][2]`, Quick/Pro/Deep rejimlari, keyingi savollar, Library (qidirish, mahkamlash, nomini o'zgartirish, o'chirish). Keyingi bosqichlar `docs/PLAN.md` da.

## Birinchi ishga tushirish
**Sozlamalar → AI provayder**: Base URL (masalan `https://api.openai.com/v1` yoki `https://api.perplexity.ai`), model va API kalit. Veb-qidiruv uchun Tavily kaliti (ixtiyoriy; bo'lmasa model o'z bilimidan javob beradi). Kalitlar qurilmada shifrlangan saqlanadi.

## Tuzilma
`app` · `core` (tema, umumiy UI, satrlar) · `domain` (sof Kotlin: modellar, interfeyslar) · `data` (DataStore, Hilt) · `feature-home|discover|library|spaces|settings`.

## APK olish (GitHub Actions)
1. Repozitoriyani GitHub'ga yuklang (`main` ga push).
2. **Actions → Build APK** ishlaydi; tayyor APK **Artifacts → UzAssistent-apk** da.
3. `v0.1.0` kabi tag bersangiz, APK **Releases** ga biriktiriladi.

## Release imzolash (ixtiyoriy)
Settings → Secrets → Actions: `KEYSTORE_BASE64` (`base64 -w0 release.jks`), `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`. Secret bo'lmasa, release APK debug kalit bilan imzolanadi.

## Mahalliy qurish
JDK 17 + Android SDK. Birinchi marta: `gradle wrapper --gradle-version 8.9`, so'ng `./gradlew assembleDebug`.
Statik tekshiruv (kompilyatorsiz): `python scripts/static_check.py`.
Ikonka PNG'larini qayta yaratish: `pip install pillow && python scripts/generate_icon.py`.

## Shrift
Inter shriftini `core/src/main/res/font/` ga qo'shib, `Theme.kt` dagi `UzTypography` ni yangilang (hozir tizim shrifti).

## Keyingi bo'limlar (keyin to'ldiriladi)
Lokal AI'ni Termux orqali ulash, ovoz provayderlari, ruxsatlar, muammolarni hal qilish.
