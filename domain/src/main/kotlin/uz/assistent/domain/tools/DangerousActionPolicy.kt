package uz.assistent.domain.tools

import uz.assistent.domain.model.PhoneAppActionKind
import uz.assistent.domain.model.ToolStep

/**
 * Xavfli amallar siyosati: SMS, qo'ng'iroq, xabar/email/ulashish yuborish,
 * ma'lumot o'chirish, to'lov va tizim sozlamalarini o'zgartirish oldidan
 * foydalanuvchi tasdig'i ("Yuboraymi, janob?") majburiy.
 */
object DangerousActionPolicy {

    const val CONFIRM_PROMPT_UZ = "Yuboraymi, janob?"
    const val CONFIRM_CALL_PROMPT_UZ = "Qo'ng'iroq qilaymi, janob?"
    const val CONFIRM_TIMEOUT_MS = 60_000L

    /**
     * Xavfli toollarning yagona ro'yxati.
     * Yangi xavfli tool qo'shish uchun shu ro'yxatga nomini qo'shish kifoya.
     */
    val dangerousToolNames: Set<String> = setOf(
        "send_sms",
        "make_call",
        "compose_email",
        "share_to_app",
        "send_message",
        "delete_file",
        "delete_memory",
        "clear_memory",
        "make_payment",
        "change_settings",
    )

    val dangerousActionTypes: Set<String> = setOf(
        "SMS",
        "CALL",
        "COMPOSE_EMAIL",
        "SETTINGS",
        "SHARE_TEXT",
        "DELETE",
        "PAYMENT",
    )

    val dangerousAppActions: Set<PhoneAppActionKind> = setOf(
        PhoneAppActionKind.SMS,
        PhoneAppActionKind.CALL,
        PhoneAppActionKind.MESSAGE,
        PhoneAppActionKind.EMAIL,
        PhoneAppActionKind.SETTINGS,
        PhoneAppActionKind.SHARE,
    )

    private val actionFieldRegex = Regex(""""action"\s*:\s*"([^"]+)"""")
    private val jsonPhoneFieldRegex = Regex(""""(number|phone|target)"\s*:\s*"([^"]+)"""")
    private val jsonTextFieldRegex = Regex(""""(text|message|body)"\s*:\s*"((?:\\.|[^"\\])*)"""")
    private val phoneNumberRegex = Regex("""\+?\d[\d\s\-()]{5,}\d""")

    private val dangerousKeywords = listOf(
        "send", "yubor", "jo'nat", "jonat", "отправ",
        "delete", "remove", "o'chir", "ochir", "удал", "clear", "tozala", "очист",
        "pay", "payment", "to'la", "tola", "оплат", "transfer", "o'tkaz", "перевод",
        "call", "qo'ng'iroq", "qongiroq", "позвон",
        "sms",
        "settings", "sozlama", "настройк",
        "uninstall", "reset", "qayta o'rnat", "сброс",
    )

    private val affirmativeWords = setOf(
        "ha", "yes", "да", "albatta", "mayli", "yubor", "bajar", "tasdiqla",
        "tasdiqlayman", "ok", "xo'p", "xop", "roziman", "send", "confirm", "go ahead",
    )

    private val negativeWords = setOf(
        "yo'q", "yoq", "no", "нет", "bekor", "to'xta", "toxta", "stop", "cancel",
        "kerak emas", "yuborma", "bajarma", "rad",
    )

    fun isDangerous(step: ToolStep): Boolean =
        isDangerous(
            actionType = step.actionType,
            actionPayload = step.actionPayload,
            toolName = step.toolName,
            inputSummary = step.inputSummary,
        )

    fun isDangerous(
        actionType: String,
        actionPayload: String,
        toolName: String = "",
        inputSummary: String = "",
    ): Boolean {
        val type = actionType.trim().uppercase()
        if (type in dangerousActionTypes) return true

        val tool = toolName.trim().lowercase()
        if (tool in dangerousToolNames) return true

        if (type == "APP_ACTION") {
            val extracted = extractAppAction(actionPayload)
            if (extracted != null) {
                val lowerAction = extracted.lowercase()
                if (lowerAction.contains("delete") || lowerAction.contains("pay") || lowerAction.contains("reset")) {
                    return true
                }
                val kind = PhoneAppActionKind.fromWire(extracted)
                if (kind in dangerousAppActions) return true
            }
            val lowerPayload = actionPayload.lowercase()
            if (containsAnyKeyword(lowerPayload, listOf("delete", "o'chir", "payment", "to'la", "to'lov"))) {
                return true
            }
        }

        if (type == "OPEN_APP") {
            val lowerSummary = inputSummary.lowercase()
            val lowerPayload = actionPayload.lowercase()
            if (lowerPayload == "com.android.settings" || lowerPayload.endsWith(".settings")) {
                return true
            }
            if (containsAnyKeyword(lowerSummary, listOf("delete", "o'chir", "settings", "sozlama", "sozlamalar"))) {
                return true
            }
        }

        return false
    }

    fun isDangerousAppAction(kind: PhoneAppActionKind): Boolean = kind in dangerousAppActions

    fun isCallAction(step: ToolStep): Boolean =
        isCallAction(step.actionType, step.actionPayload, step.toolName)

    fun isCallAction(actionType: String, actionPayload: String, toolName: String = ""): Boolean {
        val type = actionType.trim().uppercase()
        if (type == "CALL") return true
        if (toolName.trim().lowercase() == "make_call") return true
        if (type == "APP_ACTION") {
            val extracted = extractAppAction(actionPayload)
            if (extracted != null && PhoneAppActionKind.fromWire(extracted) == PhoneAppActionKind.CALL) {
                return true
            }
        }
        return false
    }

    fun confirmPromptFor(step: ToolStep): String =
        if (isCallAction(step)) CONFIRM_CALL_PROMPT_UZ else CONFIRM_PROMPT_UZ

    /**
     * Qisqa va aniq tasdiq matni. Masalan: "Ali'ga SMS yuborilsinmi?"
     */
    fun formatConfirmationPrompt(step: ToolStep): String {
        val payload = step.actionPayload
        val type = step.actionType.trim().uppercase()
        val tool = step.toolName.trim().lowercase()

        if (isCallAction(step)) {
            val name = jsonStringField(payload, "name")
                .ifBlank { jsonStringField(payload, "target") }
                .ifBlank { step.inputSummary.substringBefore("(").trim() }
            return if (name.isNotBlank()) "${name}'ga qo'ng'iroq qilinsinmi?" else "Qo'ng'iroq qilinsinmi?"
        }

        if (type == "SMS" || tool == "send_sms") {
            val name = jsonStringField(payload, "name")
                .ifBlank { jsonStringField(payload, "target") }
                .ifBlank { step.inputSummary.substringBefore("(").trim() }
                .ifBlank { redactPhoneNumber(jsonStringField(payload, "number")) }
            return if (name.isNotBlank()) "${name}'ga SMS yuborilsinmi?" else "SMS yuborilsinmi?"
        }

        if (type == "APP_ACTION" && payload.isNotBlank()) {
            val action = extractAppAction(payload)?.lowercase().orEmpty()
            val appLabel = jsonStringField(payload, "appLabel").ifBlank { step.inputSummary.substringBefore("•").trim() }
            val target = jsonStringField(payload, "target")
            if (action in setOf("message", "msg", "chat", "send") && target.isNotBlank()) {
                return if (appLabel.isNotBlank()) "${appLabel}'da ${target}'ga xabar yuborilsinmi?" else "${target}'ga xabar yuborilsinmi?"
            }
            if (action == "sms" && target.isNotBlank()) {
                return "${target}'ga SMS yuborilsinmi?"
            }
            if (action == "email") {
                return if (target.isNotBlank()) "${target}'ga email yuborilsinmi?" else "Email yuborilsinmi?"
            }
            if (action == "share") return "Ulashilsinmi?"
            if (action.contains("delete")) return "O'chirilsinmi?"
            if (action.contains("pay")) return "To'lov bajarilsinmi?"
            if (action == "settings") return "Sozlama o'zgartirilsinmi?"
        }

        if (type == "COMPOSE_EMAIL" || tool == "compose_email") {
            val to = jsonStringField(payload, "to").ifBlank { step.inputSummary.substringBefore("•").trim() }
            return if (to.isNotBlank()) "${to}'ga email yuborilsinmi?" else "Email yuborilsinmi?"
        }
        if (type == "SHARE_TEXT" || tool == "share_to_app") return "Ulashilsinmi?"
        if (type == "DELETE" || tool.startsWith("delete") || tool.startsWith("clear")) return "O'chirilsinmi?"
        if (type == "PAYMENT" || tool.contains("payment")) return "To'lov bajarilsinmi?"
        if (type == "SETTINGS" || tool == "change_settings") return "Sozlama o'zgartirilsinmi?"

        val details = step.inputSummary.ifBlank { step.toolName }.ifBlank { "Amal" }
        return "$details — bajarilsinmi?"
    }

    private fun jsonStringField(payload: String, key: String): String =
        Regex(""""$key"\s*:\s*"((?:\\.|[^"\\])*)"""")
            .find(payload)
            ?.groupValues
            ?.getOrNull(1)
            ?.replace("\\\"", "\"")
            ?.replace("\\n", " ")
            ?.trim()
            .orEmpty()

    fun redactPhoneNumber(raw: String): String {
        val trimmed = raw.trim()
        val digits = trimmed.filter { it.isDigit() }
        if (digits.length < 7) return trimmed
        val prefix = if (trimmed.startsWith("+") && digits.length >= 9) {
            "+${digits.take(3)}"
        } else {
            ""
        }
        val suffix = digits.takeLast(4)
        return "$prefix***$suffix"
    }

    fun redactTextPreview(raw: String, maxLen: Int = 12): String {
        val clean = raw.trim()
        if (clean.isEmpty()) return ""
        val head = clean.take(maxLen)
        return if (clean.length > maxLen) "$head… (${clean.length} belgi)" else "$head (${clean.length} belgi)"
    }

    fun redactPayloadForLog(payload: String): String {
        if (payload.isBlank()) return payload
        var result = jsonPhoneFieldRegex.replace(payload) { m ->
            val key = m.groupValues[1]
            val value = m.groupValues[2]
            val redacted = if (value.count { it.isDigit() } >= 7) redactPhoneNumber(value) else value
            """"$key":"$redacted""""
        }
        result = jsonTextFieldRegex.replace(result) { m ->
            val key = m.groupValues[1]
            val value = m.groupValues[2]
            """"$key":"${redactTextPreview(value)}""""
        }
        result = phoneNumberRegex.replace(result) { m -> redactPhoneNumber(m.value) }
        return if (result.length > 180) "${result.take(180)}…" else result
    }

    fun redactSummaryForLog(summary: String): String {
        if (summary.isBlank()) return summary
        val masked = phoneNumberRegex.replace(summary) { m -> redactPhoneNumber(m.value) }
        return if (masked.length > 80) "${masked.take(80)}…" else masked
    }

    fun isDangerousScreenTap(target: String): Boolean {
        val lower = target.trim().lowercase()
        if (lower.isEmpty()) return false
        return containsAnyKeyword(lower, dangerousKeywords)
    }

    fun isDangerousScreenType(field: String, submit: Boolean): Boolean {
        if (!submit) return false
        val lower = field.trim().lowercase()
        // Oddiy qidiruv maydonini submit qilish xavfli emas; xabar/sms/email/nomalum submit xavfli.
        val isSearchField = lower.contains("search") || lower.contains("qidir") || lower.contains("поиск") || lower.contains("find")
        return !isSearchField
    }

    /**
     * Ovozli tasdiqlash natijasini aniqlaydi:
     * Faqat aniq "ha" bo'lsa true qaytaradi; "yo'q", sukut yoki noaniq javobda false.
     */
    fun isExplicitApproval(utterance: String): Boolean {
        val normalized = utterance.trim().lowercase()
            .replace(Regex("['`’]"), "")
            .replace(Regex("[.,!?;:\"]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
        if (normalized.isEmpty()) return false
        val tokens = normalized.split(" ")
        val normalizedNegative = negativeWords.map { it.replace("'", "") }.toSet()
        val normalizedAffirmative = affirmativeWords.map { it.replace("'", "") }.toSet()
        if (tokens.any { it in normalizedNegative } || normalized.contains("kerak emas")) {
            return false
        }
        return tokens.any { it in normalizedAffirmative } || normalized in normalizedAffirmative
    }

    private fun extractAppAction(payload: String): String? =
        actionFieldRegex.find(payload)?.groupValues?.getOrNull(1)?.trim()

    private fun containsAnyKeyword(text: String, keywords: List<String>): Boolean =
        keywords.any { text.contains(it) }
}
