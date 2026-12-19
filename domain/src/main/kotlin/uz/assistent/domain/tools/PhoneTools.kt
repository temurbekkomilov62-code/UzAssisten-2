package uz.assistent.domain.tools

import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import uz.assistent.domain.ai.AgentTool
import uz.assistent.domain.ai.ContactMatch
import uz.assistent.domain.ai.ContactSearchResult
import uz.assistent.domain.ai.ContactsGateway
import uz.assistent.domain.ai.ToolResult

private fun looksLikePhoneNumber(value: String): Boolean {
    val clean = value.trim()
    if (clean.isEmpty()) return false
    val digits = clean.count { it.isDigit() }
    val allowedOnly = clean.all { it.isDigit() || it in "+-() " }
    return allowedOnly && digits >= 3
}

private fun formatMultipleMatchesPrompt(query: String, matches: List<ContactMatch>, actionLabel: String): String {
    val lines = matches.take(8).mapIndexed { idx, c ->
        "${idx + 1}. ${c.name} — ${DangerousActionPolicy.redactPhoneNumber(c.phoneNumber)}"
    }.joinToString("\n")
    return "'$query' bo'yicha bir nechta kontakt topildi:\n$lines\nFoydalanuvchidan qaysi biri uchun $actionLabel kerakligini so'ra."
}

class SearchContactsTool(
    private val contactsGateway: ContactsGateway,
) : AgentTool {
    override val name = "search_contacts"
    override val description = "Telefondagi kontaktlarni ism bo'yicha qidirish (READ_CONTACTS ruxsati kerak)"
    override val parametersHint = "{\"name\": \"Ali\"}"

    override suspend fun execute(args: Map<String, String>): ToolResult {
        val query = (args["name"] ?: args["query"] ?: args["contact"] ?: args.values.firstOrNull().orEmpty()).trim()
        if (query.isBlank()) {
            return ToolResult("Qidirish uchun ism kiriting.", "", "Xato")
        }
        if (!contactsGateway.hasReadPermission()) {
            val msg = "Kontaktlarni o'qish ruxsati berilmagan. Sozlamalardan kontakt ruxsatini yoqing."
            return ToolResult(output = msg, displayInput = query, displayOutput = "Ruxsat yo'q")
        }
        return when (val result = contactsGateway.searchByName(query)) {
            ContactSearchResult.PermissionDenied -> {
                val msg = "Kontaktlarni o'qish ruxsati berilmagan. Sozlamalardan kontakt ruxsatini yoqing."
                ToolResult(output = msg, displayInput = query, displayOutput = "Ruxsat yo'q")
            }
            is ContactSearchResult.Error -> {
                ToolResult(
                    output = "Kontakt qidirishda xatolik: ${result.message}",
                    displayInput = query,
                    displayOutput = "Xato",
                )
            }
            is ContactSearchResult.Found -> {
                val matches = result.matches
                when {
                    matches.isEmpty() -> ToolResult(
                        output = "'$query' bo'yicha kontakt topilmadi.",
                        displayInput = query,
                        displayOutput = "Topilmadi",
                    )
                    matches.size == 1 -> {
                        val match = matches.first()
                        val masked = DangerousActionPolicy.redactPhoneNumber(match.phoneNumber)
                        ToolResult(
                            output = "Kontakt topildi: ${match.name} — ${match.phoneNumber}",
                            displayInput = query,
                            displayOutput = "${match.name} ($masked)",
                        )
                    }
                    else -> ToolResult(
                        output = formatMultipleMatchesPrompt(query, matches, "davom etish"),
                        displayInput = query,
                        displayOutput = "${matches.size} ta mos kontakt — aniqlashtiring",
                    )
                }
            }
        }
    }
}

class SendSmsTool(
    private val contactsGateway: ContactsGateway,
) : AgentTool {
    override val name = "send_sms"
    override val description = "Kontakt nomi yoki telefon raqamiga SMS taslagini tayyorlash. Yuborishdan oldin majburiy tasdiq ('Yuboraymi, janob?') so'raladi."
    override val parametersHint = "{\"to\": \"Ali yoki +998901234567\", \"text\": \"Salom!\"}"

    override suspend fun execute(args: Map<String, String>): ToolResult {
        val rawTarget = (args["to"] ?: args["phone"] ?: args["number"] ?: args["target"] ?: args["name"] ?: "").trim()
        val text = (args["text"] ?: args["message"] ?: args["body"] ?: "").trim()
        if (rawTarget.isBlank()) {
            return ToolResult("SMS yuborish uchun ism yoki telefon raqam kerak.", "", "Xato")
        }
        if (text.isBlank()) {
            return ToolResult("SMS matni bo'sh. Iltimos, yuboriladigan matnni kiriting.", rawTarget, "Matn yo'q")
        }

        val resolved = resolvePhoneTarget(contactsGateway, rawTarget, "SMS yuborish")
            ?: return ToolResult("Kontakt topilmadi.", rawTarget, "Topilmadi")
        resolved.errorResult?.let { return it }

        val match = resolved.match!!
        val maskedNumber = DangerousActionPolicy.redactPhoneNumber(match.phoneNumber)
        val preview = DangerousActionPolicy.redactTextPreview(text, maxLen = 20)
        val displayWho = if (match.name.isNotBlank()) "${match.name} ($maskedNumber)" else maskedNumber
        val payloadJson = buildJsonObject {
            put("number", match.phoneNumber)
            put("name", match.name)
            put("text", text)
        }.toString()

        return ToolResult(
            output = "SMS taslagi tayyorlandi: $displayWho. Matn: \"$text\". " +
                "MUHIM: Foydalanuvchidan '${DangerousActionPolicy.CONFIRM_PROMPT_UZ}' deb so'ra va tasdiqsiz yuborma.",
            displayInput = displayWho,
            displayOutput = preview,
            actionType = "SMS",
            actionPayload = payloadJson,
        )
    }
}

class MakeCallTool(
    private val contactsGateway: ContactsGateway,
) : AgentTool {
    override val name = "make_call"
    override val description = "Kontakt nomi yoki telefon raqamiga qo'ng'iroq qilish. Bajarishdan oldin majburiy tasdiq ('Qo'ng'iroq qilaymi, janob?') so'raladi."
    override val parametersHint = "{\"to\": \"Ali yoki +998901234567\"}"

    override suspend fun execute(args: Map<String, String>): ToolResult {
        val rawTarget = (args["to"] ?: args["phone"] ?: args["number"] ?: args["target"] ?: args["name"] ?: "").trim()
        if (rawTarget.isBlank()) {
            return ToolResult("Qo'ng'iroq qilish uchun ism yoki telefon raqam kerak.", "", "Xato")
        }

        val resolved = resolvePhoneTarget(contactsGateway, rawTarget, "qo'ng'iroq qilish")
            ?: return ToolResult("Kontakt topilmadi.", rawTarget, "Topilmadi")
        resolved.errorResult?.let { return it }

        val match = resolved.match!!
        val maskedNumber = DangerousActionPolicy.redactPhoneNumber(match.phoneNumber)
        val displayWho = if (match.name.isNotBlank()) "${match.name} ($maskedNumber)" else maskedNumber
        val payloadJson = buildJsonObject {
            put("number", match.phoneNumber)
            put("name", match.name)
        }.toString()

        return ToolResult(
            output = "Qo'ng'iroq tayyorlandi: $displayWho. " +
                "MUHIM: Foydalanuvchidan '${DangerousActionPolicy.CONFIRM_CALL_PROMPT_UZ}' deb so'ra va tasdiqsiz qo'ng'iroq qilma.",
            displayInput = displayWho,
            displayOutput = "Qo'ng'iroq",
            actionType = "CALL",
            actionPayload = payloadJson,
        )
    }
}

private data class ResolvedTarget(
    val match: ContactMatch? = null,
    val errorResult: ToolResult? = null,
)

private suspend fun resolvePhoneTarget(
    gateway: ContactsGateway,
    rawTarget: String,
    actionLabel: String,
): ResolvedTarget? {
    if (looksLikePhoneNumber(rawTarget)) {
        return ResolvedTarget(match = ContactMatch(name = "", phoneNumber = rawTarget.trim()))
    }
    if (!gateway.hasReadPermission()) {
        return ResolvedTarget(
            errorResult = ToolResult(
                output = "Kontaktlarni o'qish ruxsati berilmagan. Sozlamalardan kontakt ruxsatini yoqing yoki to'g'ridan-to'g'ri raqam kiriting.",
                displayInput = rawTarget,
                displayOutput = "Ruxsat yo'q",
            ),
        )
    }
    return when (val result = gateway.searchByName(rawTarget)) {
        ContactSearchResult.PermissionDenied -> ResolvedTarget(
            errorResult = ToolResult(
                output = "Kontaktlarni o'qish ruxsati berilmagan. Sozlamalardan kontakt ruxsatini yoqing.",
                displayInput = rawTarget,
                displayOutput = "Ruxsat yo'q",
            ),
        )
        is ContactSearchResult.Error -> ResolvedTarget(
            errorResult = ToolResult(
                output = "Kontakt qidirishda xatolik: ${result.message}",
                displayInput = rawTarget,
                displayOutput = "Xato",
            ),
        )
        is ContactSearchResult.Found -> {
            val matches = result.matches
            when {
                matches.isEmpty() -> ResolvedTarget(
                    errorResult = ToolResult(
                        output = "'$rawTarget' bo'yicha kontakt topilmadi.",
                        displayInput = rawTarget,
                        displayOutput = "Topilmadi",
                    ),
                )
                matches.size == 1 -> ResolvedTarget(match = matches.first())
                else -> ResolvedTarget(
                    errorResult = ToolResult(
                        output = formatMultipleMatchesPrompt(rawTarget, matches, actionLabel),
                        displayInput = rawTarget,
                        displayOutput = "${matches.size} ta mos kontakt — qaysi biri?",
                    ),
                )
            }
        }
    }
}
