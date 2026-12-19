package uz.assistent.core.ui

import android.Manifest
import android.app.Activity
import android.app.SearchManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.net.Uri
import android.os.Build
import android.provider.AlarmClock
import android.provider.CalendarContract
import android.provider.Settings
import android.telephony.SmsManager
import android.util.Log
import android.widget.Toast
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import uz.assistent.core.R
import uz.assistent.domain.model.PhoneAppActionKind
import uz.assistent.domain.model.PhoneAppActionPayload
import uz.assistent.domain.model.ToolStep

object PhoneAppActionExecutor {

    private val json = Json { ignoreUnknownKeys = true }

    fun parsePayload(raw: String): PhoneAppActionPayload? =
        runCatching { json.decodeFromString(PhoneAppActionPayload.serializer(), raw) }.getOrNull()

    fun executeStep(
        context: Context,
        step: ToolStep,
        showFailureToast: Boolean = true,
    ): Boolean {
        return when (step.actionType) {
            "APP_ACTION" -> {
                val payload = parsePayload(step.actionPayload) ?: return false
                execute(context, payload, showFailureToast)
            }
            "OPEN_APP" -> execute(
                context,
                PhoneAppActionPayload(
                    packageName = step.actionPayload,
                    appLabel = step.inputSummary,
                    action = PhoneAppActionKind.OPEN.wireName,
                ),
                showFailureToast,
            )
            "SET_ALARM" -> {
                val (hm, label) = step.actionPayload.split("|", limit = 2).let {
                    it.getOrElse(0) { "7:0" } to it.getOrElse(1) { "UzAssistent" }
                }
                val parts = hm.split(":")
                val intent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
                    putExtra(AlarmClock.EXTRA_HOUR, parts.getOrNull(0)?.toIntOrNull() ?: 7)
                    putExtra(AlarmClock.EXTRA_MINUTES, parts.getOrNull(1)?.toIntOrNull() ?: 0)
                    putExtra(AlarmClock.EXTRA_MESSAGE, label)
                }
                startSafely(context, intent, showFailureToast)
            }
            "SET_TIMER" -> {
                val parts = step.actionPayload.split("|", limit = 2)
                val seconds = parts.getOrNull(0)?.toIntOrNull() ?: 60
                val label = parts.getOrNull(1) ?: "UzAssistent"
                val intent = Intent(AlarmClock.ACTION_SET_TIMER).apply {
                    putExtra(AlarmClock.EXTRA_LENGTH, seconds)
                    putExtra(AlarmClock.EXTRA_MESSAGE, label)
                }
                startSafely(context, intent, showFailureToast)
            }
            "OPEN_URL" -> startSafely(
                context,
                Intent(Intent.ACTION_VIEW, Uri.parse(step.actionPayload)),
                showFailureToast,
            )
            "COMPOSE_EMAIL" -> {
                val parts = step.actionPayload.split("|", limit = 3)
                execute(
                    context,
                    PhoneAppActionPayload(
                        action = PhoneAppActionKind.EMAIL.wireName,
                        target = parts.getOrNull(0).orEmpty(),
                        title = parts.getOrNull(1).orEmpty(),
                        text = parts.getOrNull(2).orEmpty(),
                    ),
                    showFailureToast,
                )
            }
            "SHARE_TEXT" -> {
                shareText(context, "UzAssistent", step.actionPayload)
                true
            }
            "SMS" -> sendDirectSms(context, step.actionPayload, showFailureToast)
            "CALL" -> placeCall(context, step.actionPayload, showFailureToast)
            else -> false
        }
    }

    private fun sendDirectSms(
        context: Context,
        rawPayload: String,
        showFailureToast: Boolean,
    ): Boolean {
        val obj = runCatching { json.parseToJsonElement(rawPayload).jsonObject }.getOrNull()
        val number = obj?.get("number")?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
        val text = obj?.get("text")?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
        if (number.isBlank() || text.isBlank()) {
            if (showFailureToast) {
                Toast.makeText(context, context.getString(R.string.sms_failed_toast), Toast.LENGTH_SHORT).show()
            }
            return false
        }
        val granted = context.checkSelfPermission(Manifest.permission.SEND_SMS) ==
            PackageManager.PERMISSION_GRANTED
        if (!granted) {
            if (showFailureToast) {
                Toast.makeText(context, context.getString(R.string.phone_perm_sms_denied_toast), Toast.LENGTH_LONG).show()
            }
            return false
        }
        return runCatching {
            val smsManager = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                context.getSystemService(SmsManager::class.java)
            } else {
                @Suppress("DEPRECATION")
                SmsManager.getDefault()
            } ?: error("SmsManager unavailable")
            val parts = smsManager.divideMessage(text)
            if (parts.size > 1) {
                smsManager.sendMultipartTextMessage(number, null, parts, null, null)
            } else {
                smsManager.sendTextMessage(number, null, text, null, null)
            }
            Toast.makeText(context, context.getString(R.string.sms_sent_toast), Toast.LENGTH_SHORT).show()
            true
        }.getOrElse {
            if (showFailureToast) {
                Toast.makeText(context, context.getString(R.string.sms_failed_toast), Toast.LENGTH_SHORT).show()
            }
            false
        }
    }

    private fun placeCall(
        context: Context,
        rawPayload: String,
        showFailureToast: Boolean,
    ): Boolean {
        val obj = runCatching { json.parseToJsonElement(rawPayload).jsonObject }.getOrNull()
        val number = obj?.get("number")?.jsonPrimitive?.contentOrNull?.trim()
            ?: rawPayload.trim()
        if (number.isBlank()) {
            if (showFailureToast) {
                Toast.makeText(context, context.getString(R.string.app_action_failed), Toast.LENGTH_SHORT).show()
            }
            return false
        }
        val telUri = Uri.parse("tel:${Uri.encode(number)}")
        val granted = context.checkSelfPermission(Manifest.permission.CALL_PHONE) ==
            PackageManager.PERMISSION_GRANTED
        return if (granted) {
            tryStart(context, Intent(Intent.ACTION_CALL, telUri)).also { ok ->
                if (!ok && showFailureToast) {
                    Toast.makeText(context, context.getString(R.string.app_action_failed), Toast.LENGTH_SHORT).show()
                }
            }
        } else {
            if (showFailureToast) {
                Toast.makeText(context, context.getString(R.string.phone_perm_call_denied_toast), Toast.LENGTH_LONG).show()
            }
            tryStart(context, Intent(Intent.ACTION_DIAL, telUri))
        }
    }

    fun execute(
        context: Context,
        payload: PhoneAppActionPayload,
        showFailureToast: Boolean = true,
    ): Boolean {
        val kind = PhoneAppActionKind.fromWire(payload.action)
        val pkg = payload.packageName.trim()
        val pkgLower = pkg.lowercase()
        val target = payload.target.trim()
        val text = payload.text.trim()
        val title = payload.title.trim()

        val succeeded = when (kind) {
            PhoneAppActionKind.OPEN -> launchPackage(context, pkg)

            PhoneAppActionKind.MESSAGE -> {
                when {
                    pkgLower.contains("telegram") || pkgLower.contains("nekogram") || pkgLower.contains("plusmessenger") -> {
                        val username = target.removePrefix("@").trim()
                        val directOk = when {
                            username.isNotBlank() && !username.contains(' ') -> {
                                val tgUri = Uri.parse(
                                    "tg://resolve?domain=${Uri.encode(username)}" +
                                        if (text.isNotBlank()) "&text=${Uri.encode(text)}" else "",
                                )
                                val tgIntent = Intent(Intent.ACTION_VIEW, tgUri).apply {
                                    if (pkg.isNotBlank()) setPackage(pkg)
                                }
                                tryStart(context, tgIntent) || tryStart(
                                    context,
                                    Intent(
                                        Intent.ACTION_VIEW,
                                        Uri.parse("https://t.me/${Uri.encode(username)}"),
                                    ),
                                )
                            }
                            text.isNotBlank() -> {
                                val msgUri = Uri.parse("tg://msg?text=${Uri.encode(text)}")
                                val msgIntent = Intent(Intent.ACTION_VIEW, msgUri).apply {
                                    if (pkg.isNotBlank()) setPackage(pkg)
                                }
                                tryStart(context, msgIntent)
                            }
                            else -> launchPackage(context, pkg)
                        }
                        directOk || sendTextToPackageOrChooser(context, pkg, title, text.ifBlank { target })
                    }
                    pkgLower.contains("whatsapp") -> {
                        val digits = target.filter { it.isDigit() }
                        val waOk = if (digits.length >= 6) {
                            val url = "https://wa.me/$digits" +
                                if (text.isNotBlank()) "?text=${Uri.encode(text)}" else ""
                            tryStart(
                                context,
                                Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                                    if (pkg.isNotBlank()) setPackage(pkg)
                                },
                            ) || tryStart(context, Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                        } else {
                            false
                        }
                        waOk || sendTextToPackageOrChooser(context, pkg, title, text.ifBlank { target })
                    }
                    else -> sendTextToPackageOrChooser(context, pkg, title, text.ifBlank { target })
                }
            }

            PhoneAppActionKind.SEARCH -> {
                val query = text.ifBlank { target }.ifBlank { title }
                when {
                    query.isBlank() -> launchPackage(context, pkg)
                    pkgLower.contains("youtube") -> {
                        val url = "https://www.youtube.com/results?search_query=${Uri.encode(query)}"
                        val pkgIntent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                            if (pkg.isNotBlank()) setPackage(pkg)
                        }
                        tryStart(context, pkgIntent) || tryStart(context, Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                    }
                    pkgLower.contains("maps") || pkgLower.contains("yandex") || pkgLower.contains("waze") ||
                        pkgLower.contains("osmand") || pkgLower.contains("2gis") -> {
                        val geo = Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=${Uri.encode(query)}")).apply {
                            if (pkg.isNotBlank()) setPackage(pkg)
                        }
                        tryStart(context, geo) ||
                            tryStart(context, Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=${Uri.encode(query)}")))
                    }
                    else -> {
                        val webSearch = Intent(Intent.ACTION_WEB_SEARCH).apply {
                            putExtra(SearchManager.QUERY, query)
                            if (pkg.isNotBlank()) setPackage(pkg)
                        }
                        tryStart(context, webSearch) || tryStart(
                            context,
                            Intent(
                                Intent.ACTION_VIEW,
                                Uri.parse("https://www.google.com/search?q=${Uri.encode(query)}"),
                            ).apply { if (pkg.isNotBlank()) setPackage(pkg) },
                        ) || tryStart(
                            context,
                            Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/search?q=${Uri.encode(query)}")),
                        )
                    }
                }
            }

            PhoneAppActionKind.NAVIGATE -> {
                val dest = target.ifBlank { text }.ifBlank { title }
                if (dest.isBlank()) {
                    launchPackage(context, pkg)
                } else {
                    val navUri = if (pkgLower.contains("google.android.apps.maps") || pkgLower.isBlank()) {
                        Uri.parse("google.navigation:q=${Uri.encode(dest)}")
                    } else {
                        Uri.parse("geo:0,0?q=${Uri.encode(dest)}")
                    }
                    val specific = Intent(Intent.ACTION_VIEW, navUri).apply {
                        if (pkg.isNotBlank()) setPackage(pkg)
                    }
                    tryStart(context, specific) ||
                        tryStart(context, Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=${Uri.encode(dest)}"))) ||
                        tryStart(context, Intent(Intent.ACTION_VIEW, Uri.parse("https://maps.google.com/?q=${Uri.encode(dest)}")))
                }
            }

            PhoneAppActionKind.CALL -> {
                val number = target.ifBlank { text }
                val uri = if (number.isNotBlank()) Uri.parse("tel:${Uri.encode(number)}") else Uri.parse("tel:")
                val dialIntent = Intent(Intent.ACTION_DIAL, uri).apply {
                    if (pkg.isNotBlank()) setPackage(pkg)
                }
                tryStart(context, dialIntent) || tryStart(context, Intent(Intent.ACTION_DIAL, uri))
            }

            PhoneAppActionKind.SMS -> {
                val number = target.ifBlank { "" }
                val smsUri = Uri.parse("smsto:${Uri.encode(number)}")
                val smsIntent = Intent(Intent.ACTION_SENDTO, smsUri).apply {
                    if (text.isNotBlank()) putExtra("sms_body", text)
                    if (pkg.isNotBlank()) setPackage(pkg)
                }
                tryStart(context, smsIntent) || tryStart(
                    context,
                    Intent(Intent.ACTION_SENDTO, smsUri).apply {
                        if (text.isNotBlank()) putExtra("sms_body", text)
                    },
                )
            }

            PhoneAppActionKind.EMAIL -> {
                val mailIntent = Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:")).apply {
                    if (target.isNotBlank()) putExtra(Intent.EXTRA_EMAIL, arrayOf(target))
                    if (title.isNotBlank()) putExtra(Intent.EXTRA_SUBJECT, title)
                    if (text.isNotBlank()) putExtra(Intent.EXTRA_TEXT, text)
                    if (pkg.isNotBlank()) setPackage(pkg)
                }
                tryStart(context, mailIntent) || tryStart(
                    context,
                    Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:")).apply {
                        if (target.isNotBlank()) putExtra(Intent.EXTRA_EMAIL, arrayOf(target))
                        if (title.isNotBlank()) putExtra(Intent.EXTRA_SUBJECT, title)
                        if (text.isNotBlank()) putExtra(Intent.EXTRA_TEXT, text)
                    },
                )
            }

            PhoneAppActionKind.CALENDAR -> {
                val calIntent = Intent(Intent.ACTION_INSERT).apply {
                    data = CalendarContract.Events.CONTENT_URI
                    putExtra(CalendarContract.Events.TITLE, title.ifBlank { text }.ifBlank { "UzAssistent" })
                    if (text.isNotBlank()) putExtra(CalendarContract.Events.DESCRIPTION, text)
                    if (target.isNotBlank()) putExtra(CalendarContract.Events.EVENT_LOCATION, target)
                    if (pkg.isNotBlank()) setPackage(pkg)
                }
                tryStart(context, calIntent) || tryStart(
                    context,
                    Intent(Intent.ACTION_INSERT).apply {
                        data = CalendarContract.Events.CONTENT_URI
                        putExtra(CalendarContract.Events.TITLE, title.ifBlank { text }.ifBlank { "UzAssistent" })
                        if (text.isNotBlank()) putExtra(CalendarContract.Events.DESCRIPTION, text)
                        if (target.isNotBlank()) putExtra(CalendarContract.Events.EVENT_LOCATION, target)
                    },
                )
            }

            PhoneAppActionKind.SHARE -> {
                val shareBody = text.ifBlank { target }.ifBlank { title }
                sendTextToPackageOrChooser(context, pkg, title, shareBody)
            }

            PhoneAppActionKind.SETTINGS -> {
                val hint = (target + " " + text + " " + title).lowercase()
                val settingsAction = when {
                    hint.contains("wifi") || hint.contains("wi-fi") -> Settings.ACTION_WIFI_SETTINGS
                    hint.contains("bluetooth") -> Settings.ACTION_BLUETOOTH_SETTINGS
                    hint.contains("display") || hint.contains("ekran") || hint.contains("screen") -> Settings.ACTION_DISPLAY_SETTINGS
                    hint.contains("sound") || hint.contains("ovoz") || hint.contains("звук") -> Settings.ACTION_SOUND_SETTINGS
                    hint.contains("battery") || hint.contains("batareya") -> Settings.ACTION_BATTERY_SAVER_SETTINGS
                    hint.contains("location") || hint.contains("joylashuv") -> Settings.ACTION_LOCATION_SOURCE_SETTINGS
                    else -> Settings.ACTION_SETTINGS
                }
                tryStart(context, Intent(settingsAction)) || tryStart(context, Intent(Settings.ACTION_SETTINGS))
            }
        }

        if (!succeeded && showFailureToast) {
            Toast.makeText(context, context.getString(R.string.app_action_failed), Toast.LENGTH_SHORT).show()
        }
        return succeeded
    }

    fun loadAppIcon(context: Context, packageName: String): Bitmap? = runCatching {
        val drawable = context.packageManager.getApplicationIcon(packageName)
        if (drawable is BitmapDrawable && drawable.bitmap != null) {
            return@runCatching drawable.bitmap
        }
        val size = 96
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        drawable.setBounds(0, 0, canvas.width, canvas.height)
        drawable.draw(canvas)
        bmp
    }.getOrNull()

    private fun launchPackage(context: Context, packageName: String): Boolean {
        if (packageName.isBlank()) {
            Log.w("UzPhoneAction", "launchPackage failed: empty package name")
            return false
        }
        val pm = context.packageManager
        val direct = pm.getLaunchIntentForPackage(packageName)
        if (direct != null) {
            if (tryStart(context, direct)) return true
            Log.w("UzPhoneAction", "launchPackage failed: startActivity threw for $packageName")
        } else {
            Log.w("UzPhoneAction", "launchPackage failed: getLaunchIntentForPackage returned null for $packageName")
        }

        val mainIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val resolved = runCatching { pm.queryIntentActivities(mainIntent, 0) }.getOrDefault(emptyList())
        val cleanQuery = packageName.lowercase()
        for (info in resolved) {
            val pkg = info.activityInfo?.packageName ?: continue
            val label = runCatching { info.loadLabel(pm).toString().lowercase() }.getOrDefault("")
            if (pkg.lowercase().contains(cleanQuery) || label.contains(cleanQuery)) {
                val intent = pm.getLaunchIntentForPackage(pkg)
                if (intent != null && tryStart(context, intent)) return true
            }
        }
        return false
    }

    private fun sendTextToPackageOrChooser(
        context: Context,
        packageName: String,
        subject: String,
        body: String,
    ): Boolean {
        if (body.isBlank()) return launchPackage(context, packageName)
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            if (subject.isNotBlank()) putExtra(Intent.EXTRA_SUBJECT, subject)
            putExtra(Intent.EXTRA_TEXT, body)
            if (packageName.isNotBlank()) setPackage(packageName)
        }
        if (packageName.isNotBlank() && tryStart(context, sendIntent)) {
            return true
        }
        val fallback = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            if (subject.isNotBlank()) putExtra(Intent.EXTRA_SUBJECT, subject)
            putExtra(Intent.EXTRA_TEXT, body)
        }
        return tryStart(context, Intent.createChooser(fallback, subject.ifBlank { "UzAssistent" }))
    }

    private fun startSafely(
        context: Context,
        intent: Intent,
        showFailureToast: Boolean,
    ): Boolean {
        val ok = tryStart(context, intent)
        if (!ok && showFailureToast) {
            Toast.makeText(context, context.getString(R.string.app_action_failed), Toast.LENGTH_SHORT).show()
        }
        return ok
    }

    private fun tryStart(context: Context, intent: Intent): Boolean = runCatching {
        if (context !is Activity) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
        true
    }.getOrDefault(false)
}
