package uz.assistent.domain.ai

sealed interface DeviceControlResult {
    data class Success(val message: String) : DeviceControlResult
    data class PermissionRequired(val message: String) : DeviceControlResult
    data class Error(val message: String) : DeviceControlResult
}

interface DeviceControlGateway {
    fun openWifiPanel(): DeviceControlResult
    fun openBluetoothSettings(): DeviceControlResult
    fun adjustVolume(direction: String, percent: Int? = null): DeviceControlResult
    fun adjustBrightness(percent: Int? = null): DeviceControlResult
    fun controlMedia(command: String): DeviceControlResult
    fun toggleFlashlight(on: Boolean? = null): DeviceControlResult
    fun openAirplaneModeSettings(): DeviceControlResult
    fun openHotspotSettings(): DeviceControlResult
}
