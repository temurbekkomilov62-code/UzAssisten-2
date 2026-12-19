# Kotlinx Serialization
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.**
-keepclassmembers class kotlinx.serialization.json.** { *** Companion; }
-keepclasseswithmembers class **$$serializer { *; }
-keep,includedescriptorclasses class uz.assistent.**$$serializer { *; }
-keepclassmembers class uz.assistent.** { *** Companion; }

# Retrofit / OkHttp / Room / Hilt / ML Kit / WebSocket qoidalari tegishli bosqichda
# kutubxonalar qo'shilganda shu yerga kengaytiriladi (2-7 bosqichlar).
-dontwarn org.slf4j.**

# OkHttp / Okio / Tink (security-crypto)
-dontwarn okhttp3.internal.platform.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
-dontwarn com.google.errorprone.annotations.**
-dontwarn javax.annotation.**

# Picovoice Porcupine wake word SDK (JNI)
-keep class ai.picovoice.porcupine.** { *; }
-keepclasseswithmembernames class * {
    native <methods>;
}
