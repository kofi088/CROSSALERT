package com.example.services

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.speech.tts.TextToSpeech
import android.util.Log
import com.example.data.AlertType
import com.example.data.CrossAlertConfig
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

data class AlertCapabilities(
    val voiceEnabled: Boolean = false,
    val voiceAvailable: Boolean = false,
    val vibrationSupported: Boolean = false,
    val voiceStatusMessage: String = "Tap Enable Voice Alert before riding",
)

class AlertFeedbackManager(context: Context) : TextToSpeech.OnInitListener {

    private val appContext = context.applicationContext
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private val vibrator: Vibrator? = resolveVibrator(appContext)
    private val vibrationSupported: Boolean = vibrator?.hasVibrator() == true

    private val cooldownLock = Any()
    private val alertedRequestTimestamps = LinkedHashMap<String, Long>()
    private val alertedPedestrianTimestamps = LinkedHashMap<String, Long>()

    private val _capabilities = MutableStateFlow(
        AlertCapabilities(
            voiceEnabled = false,
            voiceAvailable = false,
            vibrationSupported = vibrationSupported,
            voiceStatusMessage = "Tap Enable Voice Alert to initialize audio",
        ),
    )
    val capabilities: StateFlow<AlertCapabilities> = _capabilities.asStateFlow()

    init {
        try {
            tts = TextToSpeech(appContext, this)
        } catch (e: Exception) {
            Log.w(TAG, "TextToSpeech init failed: ${e.message}")
            _capabilities.value = _capabilities.value.copy(
                voiceAvailable = false,
                voiceStatusMessage = "Voice synthesis unavailable on this device",
            )
        }
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            val langResult = tts?.setLanguage(Locale.ENGLISH)
            val usable = langResult != TextToSpeech.LANG_MISSING_DATA &&
                langResult != TextToSpeech.LANG_NOT_SUPPORTED
            ttsReady = usable
            _capabilities.value = _capabilities.value.copy(
                voiceAvailable = usable,
                voiceStatusMessage = if (usable) {
                    if (_capabilities.value.voiceEnabled) "Voice alert ready" else "Ready — tap Enable Voice Alert"
                } else {
                    "English voice pack unavailable"
                },
            )
        } else {
            ttsReady = false
            _capabilities.value = _capabilities.value.copy(
                voiceAvailable = false,
                voiceStatusMessage = "Speech synthesis unavailable on this device",
            )
        }
    }

    fun enableVoiceAlert(): Boolean {
        return if (ttsReady) {
            _capabilities.value = _capabilities.value.copy(
                voiceEnabled = true,
                voiceStatusMessage = "Voice alert enabled",
            )
            tts?.speak(
                "CrossAlert voice warnings enabled.",
                TextToSpeech.QUEUE_FLUSH,
                null,
                "crossalert_voice_test",
            )
            true
        } else {
            _capabilities.value = _capabilities.value.copy(
                voiceEnabled = false,
                voiceStatusMessage = "Speech synthesis unavailable — visual warning remains active",
            )
            false
        }
    }

    fun disableVoiceAlert() {
        _capabilities.value = _capabilities.value.copy(
            voiceEnabled = false,
            voiceStatusMessage = if (ttsReady) "Voice alert muted" else "Speech synthesis unavailable",
        )
    }

    fun canTriggerForRequest(
        requestId: String,
        pedestrianUid: String? = null,
        nowMillis: Long = System.currentTimeMillis(),
        requestCooldownMs: Long = CrossAlertConfig.ALERT_COOLDOWN_MS,
        pedestrianCooldownMs: Long = CrossAlertConfig.PEDESTRIAN_ALERT_COOLDOWN_MS,
    ): Boolean = synchronized(cooldownLock) {
        pruneExpiredLocked(nowMillis, requestCooldownMs, pedestrianCooldownMs)
        val lastReq = alertedRequestTimestamps[requestId]
        if (lastReq != null && (nowMillis - lastReq) < requestCooldownMs) return false
        if (!pedestrianUid.isNullOrBlank()) {
            val lastPed = alertedPedestrianTimestamps[pedestrianUid]
            if (lastPed != null && (nowMillis - lastPed) < pedestrianCooldownMs) return false
        }
        true
    }

    /**
     * Atomically checks and reserves cooldown slots for a crossing request and pedestrian UID
     * so concurrent GPS/snapshot callbacks cannot fire duplicate alerts or duplicate Firestore logs.
     */
    fun tryClaimAlert(
        requestId: String,
        pedestrianUid: String?,
        nowMillis: Long = System.currentTimeMillis(),
        requestCooldownMs: Long = CrossAlertConfig.ALERT_COOLDOWN_MS,
        pedestrianCooldownMs: Long = CrossAlertConfig.PEDESTRIAN_ALERT_COOLDOWN_MS,
    ): Boolean = synchronized(cooldownLock) {
        pruneExpiredLocked(nowMillis, requestCooldownMs, pedestrianCooldownMs)
        val lastReq = alertedRequestTimestamps[requestId]
        if (lastReq != null && (nowMillis - lastReq) < requestCooldownMs) return false
        if (!pedestrianUid.isNullOrBlank()) {
            val lastPed = alertedPedestrianTimestamps[pedestrianUid]
            if (lastPed != null && (nowMillis - lastPed) < pedestrianCooldownMs) return false
        }
        alertedRequestTimestamps[requestId] = nowMillis
        if (!pedestrianUid.isNullOrBlank()) {
            alertedPedestrianTimestamps[pedestrianUid] = nowMillis
        }
        true
    }

    fun pruneExpiredCooldowns(
        nowMillis: Long = System.currentTimeMillis(),
        requestCooldownMs: Long = CrossAlertConfig.ALERT_COOLDOWN_MS,
        pedestrianCooldownMs: Long = CrossAlertConfig.PEDESTRIAN_ALERT_COOLDOWN_MS,
    ) = synchronized(cooldownLock) {
        pruneExpiredLocked(nowMillis, requestCooldownMs, pedestrianCooldownMs)
    }

    private fun pruneExpiredLocked(
        nowMillis: Long,
        requestCooldownMs: Long,
        pedestrianCooldownMs: Long,
    ) {
        alertedRequestTimestamps.entries.removeIf { (_, ts) -> nowMillis - ts >= requestCooldownMs }
        alertedPedestrianTimestamps.entries.removeIf { (_, ts) -> nowMillis - ts >= pedestrianCooldownMs }
    }

    fun clearCooldowns() = synchronized(cooldownLock) {
        alertedRequestTimestamps.clear()
        alertedPedestrianTimestamps.clear()
    }

    fun triggerAlert(
        requestId: String,
        message: String = CrossAlertConfig.VOICE_ALERT_MESSAGE,
        recordCooldown: Boolean = true,
        pedestrianUid: String? = null,
        nowMillis: Long = System.currentTimeMillis(),
    ): AlertType {
        if (recordCooldown) {
            synchronized(cooldownLock) {
                alertedRequestTimestamps[requestId] = nowMillis
                if (!pedestrianUid.isNullOrBlank()) {
                    alertedPedestrianTimestamps[pedestrianUid] = nowMillis
                }
            }
        }
        val caps = _capabilities.value
        var spoke = false
        var vibrated = false

        if (caps.voiceEnabled && ttsReady) {
            try {
                val res = tts?.speak(
                    message,
                    TextToSpeech.QUEUE_FLUSH,
                    null,
                    "crossalert_$requestId",
                )
                spoke = res == TextToSpeech.SUCCESS
            } catch (e: Exception) {
                Log.w(TAG, "TTS speak failed: ${e.message}")
            }
        }

        if (vibrationSupported) {
            try {
                val pattern = longArrayOf(0, 260, 120, 260, 120, 420)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    vibrator?.vibrate(VibrationEffect.createWaveform(pattern, -1))
                } else {
                    @Suppress("DEPRECATION")
                    vibrator?.vibrate(pattern, -1)
                }
                vibrated = true
            } catch (e: Exception) {
                Log.w(TAG, "Vibration failed: ${e.message}")
            }
        }

        return when {
            spoke && vibrated -> AlertType.FULL
            spoke -> AlertType.VOICE_VISUAL
            vibrated -> AlertType.VIBRATION_VISUAL
            else -> AlertType.VISUAL
        }
    }

    fun shutdown() {
        try {
            tts?.stop()
            tts?.shutdown()
        } catch (_: Exception) {
        }
        tts = null
        ttsReady = false
    }

    private fun resolveVibrator(context: Context): Vibrator? {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                vm?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
        } catch (_: Exception) {
            null
        }
    }

    private companion object {
        const val TAG = "AlertFeedback"
    }
}
