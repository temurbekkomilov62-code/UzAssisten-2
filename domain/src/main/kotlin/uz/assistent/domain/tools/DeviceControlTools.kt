package uz.assistent.domain.tools

import uz.assistent.domain.ai.AgentTool
import uz.assistent.domain.ai.DeviceControlGateway
import uz.assistent.domain.ai.DeviceControlResult
import uz.assistent.domain.ai.ToolResult

class DeviceSettingsPanelTool(
    private val gateway: DeviceControlGateway,
) : AgentTool {
    override val name = "device_settings_panel"
    override val description = "Wi-Fi, Bluetooth (Settings.Panel orqali), ovoz balandligi va ekran yorqinligini boshqarish. O'zgartirish oldidan tasdiq ('Yuboraymi, janob?') so'raladi."
    override val parametersHint = "{\"target\": \"wifi|bluetooth|volume|brightness\", \"direction\": \"up|down|mute|set\", \"percent\": \"50\"}"

    override suspend fun execute(args: Map<String, String>): ToolResult {
        val target = (args["target"] ?: args["setting"] ?: args["name"] ?: "").trim().lowercase()
        val direction = (args["direction"] ?: args["action"] ?: "open").trim().lowercase()
        val percent = args["percent"]?.toIntOrNull()?.coerceIn(0, 100)

        val result = when {
            target.contains("wifi") || target.contains("wi-fi") -> gateway.openWifiPanel()
            target.contains("bluetooth") || target.contains("blutuz") -> gateway.openBluetoothSettings()
            target.contains("volume") || target.contains("ovoz") || target.contains("звук") -> gateway.adjustVolume(direction, percent)
            target.contains("bright") || target.contains("yorqin") || target.contains("яркост") -> gateway.adjustBrightness(percent)
            else -> DeviceControlResult.Error("Noma'lum sozlama: '$target'. Mavjudlari: wifi, bluetooth, volume, brightness.")
        }

        return when (result) {
            is DeviceControlResult.Success -> ToolResult(result.message, target.ifBlank { "Sozlama" }, "Bajarildi")
            is DeviceControlResult.PermissionRequired -> ToolResult(result.message, target, "Ruxsat kerak")
            is DeviceControlResult.Error -> ToolResult(result.message, target, "Xato")
        }
    }
}

class MediaControlTool(
    private val gateway: DeviceControlGateway,
) : AgentTool {
    override val name = "media_control"
    override val description = "Musiqa yoki video ijrosini boshqarish (play, pause, next, previous)"
    override val parametersHint = "{\"command\": \"play|pause|next|previous|toggle\"}"

    override suspend fun execute(args: Map<String, String>): ToolResult {
        val raw = (args["command"] ?: args["action"] ?: args.values.firstOrNull().orEmpty()).trim().lowercase()
        val normalized = when {
            raw.contains("next") || raw.contains("keyingi") || raw.contains("след") -> "next"
            raw.contains("prev") || raw.contains("oldingi") || raw.contains("предыд") -> "previous"
            raw.contains("pause") || raw.contains("pauza") || raw.contains("stop") || raw.contains("to'xt") || raw.contains("пауз") -> "pause"
            raw.contains("play") || raw.contains("ijro") || raw.contains("qo'y") || raw.contains("игра") -> "play"
            else -> "toggle"
        }
        return when (val result = gateway.controlMedia(normalized)) {
            is DeviceControlResult.Success -> ToolResult(result.message, normalized, "Bajarildi")
            is DeviceControlResult.PermissionRequired -> ToolResult(result.message, normalized, "Ruxsat kerak")
            is DeviceControlResult.Error -> ToolResult(result.message, normalized, "Xato")
        }
    }
}
