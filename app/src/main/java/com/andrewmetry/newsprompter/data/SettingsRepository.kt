package com.andrewmetry.newsprompter.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Same ranges and defaults as the web teleprompter. */
object PrompterLimits {
    const val SPEED_MIN = 5
    const val SPEED_MAX = 220
    const val SPEED_DEFAULT = 38
    const val FONT_MIN = 26
    const val FONT_MAX = 80
    const val FONT_DEFAULT = 44
    /** Reading guide position, as a fraction of the script area's height. */
    const val GUIDE_FRACTION = 0.38f
}

data class PrompterSettings(
    val speed: Int = PrompterLimits.SPEED_DEFAULT,
    val fontSize: Int = PrompterLimits.FONT_DEFAULT,
    val mirror: Boolean = false,
    /** Script area at the TOP of the screen (camera preview below it) or at the BOTTOM. */
    val scriptOnTop: Boolean = true,
    val cameraEnabled: Boolean = true,
    val frontCamera: Boolean = true,
    val fullscreen: Boolean = false,
    val controlsHidden: Boolean = false,
    val moreOptionsOpen: Boolean = false,
) {
    /** The camera preview sits ABOVE the script exactly when the script is at the bottom. */
    val cameraAbove: Boolean get() = !scriptOnTop

    fun sanitized() = copy(
        speed = speed.coerceIn(PrompterLimits.SPEED_MIN, PrompterLimits.SPEED_MAX),
        fontSize = fontSize.coerceIn(PrompterLimits.FONT_MIN, PrompterLimits.FONT_MAX),
    )
}

class SettingsRepository(context: Context) {
    private val prefs = context.getSharedPreferences("news_prompter_settings", Context.MODE_PRIVATE)

    private val _state = MutableStateFlow(read())
    val state: StateFlow<PrompterSettings> = _state.asStateFlow()

    fun update(transform: (PrompterSettings) -> PrompterSettings) {
        val next = transform(_state.value).sanitized()
        _state.value = next
        prefs.edit()
            .putInt(K_SPEED, next.speed)
            .putInt(K_FONT, next.fontSize)
            .putBoolean(K_MIRROR, next.mirror)
            .putBoolean(K_SCRIPT_TOP, next.scriptOnTop)
            .putBoolean(K_CAMERA, next.cameraEnabled)
            .putBoolean(K_FRONT, next.frontCamera)
            .putBoolean(K_FULLSCREEN, next.fullscreen)
            .putBoolean(K_HIDDEN, next.controlsHidden)
            .putBoolean(K_MORE, next.moreOptionsOpen)
            .apply()
    }

    var onboardingDone: Boolean
        get() = prefs.getBoolean(K_ONBOARDING, false)
        set(value) = prefs.edit().putBoolean(K_ONBOARDING, value).apply()

    var samplesSeeded: Boolean
        get() = prefs.getBoolean(K_SEEDED, false)
        set(value) = prefs.edit().putBoolean(K_SEEDED, value).apply()

    var notificationPermissionAsked: Boolean
        get() = prefs.getBoolean(K_NOTIF_ASKED, false)
        set(value) = prefs.edit().putBoolean(K_NOTIF_ASKED, value).apply()

    private fun read() = PrompterSettings(
        speed = prefs.getInt(K_SPEED, PrompterLimits.SPEED_DEFAULT),
        fontSize = prefs.getInt(K_FONT, PrompterLimits.FONT_DEFAULT),
        mirror = prefs.getBoolean(K_MIRROR, false),
        scriptOnTop = prefs.getBoolean(K_SCRIPT_TOP, true),
        cameraEnabled = prefs.getBoolean(K_CAMERA, true),
        frontCamera = prefs.getBoolean(K_FRONT, true),
        fullscreen = prefs.getBoolean(K_FULLSCREEN, false),
        controlsHidden = prefs.getBoolean(K_HIDDEN, false),
        moreOptionsOpen = prefs.getBoolean(K_MORE, false),
    ).sanitized()

    private companion object {
        const val K_SPEED = "speed"
        const val K_FONT = "font_size"
        const val K_MIRROR = "mirror"
        const val K_SCRIPT_TOP = "script_on_top"
        const val K_CAMERA = "camera_enabled"
        const val K_FRONT = "front_camera"
        const val K_FULLSCREEN = "fullscreen"
        const val K_HIDDEN = "controls_hidden"
        const val K_MORE = "more_options_open"
        const val K_ONBOARDING = "onboarding_done"
        const val K_SEEDED = "samples_seeded"
        const val K_NOTIF_ASKED = "notification_permission_asked"
    }
}
