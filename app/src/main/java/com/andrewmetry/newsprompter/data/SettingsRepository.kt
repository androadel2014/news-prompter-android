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
    /** Reading guide position, as a fraction of the script area's height (HTML: top:38%). */
    const val GUIDE_FRACTION = 0.38f
    /** Empty space above the first paragraph (HTML #track padding-top: 25vh). */
    const val TOP_PAD_FRACTION = 0.25f
    /** Empty space below the last paragraph (HTML #track padding-bottom: 65vh). */
    const val BOTTOM_PAD_FRACTION = 0.65f
    /** HTML: line-height 1.9 and margin-bottom 1.2em on each paragraph. */
    const val LINE_HEIGHT = 1.9f
    const val PARAGRAPH_GAP_EM = 1.2f
    /** HTML jump target: offsetTop − guide + 10; current paragraph test: offsetTop − guide ≤ scrollTop + 20. */
    const val JUMP_OFFSET_DP = 10f
    const val CURRENT_TOLERANCE_DP = 20f
    /** HTML step(): dt = min(Δt, 0.05 s); position += speed × dt (CSS px ≙ dp). */
    const val MAX_FRAME_SECONDS = 0.05f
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
    /** "Screen awake" toggle (HTML default: off). The screen also stays on while playing/recording. */
    val keepAwake: Boolean = false,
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
            .putBoolean(K_AWAKE, next.keepAwake)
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

    /** Google account connected for Drive (null = not signed in). */
    private val _driveEmail = MutableStateFlow(prefs.getString(K_DRIVE_EMAIL, null))
    val driveEmail: StateFlow<String?> = _driveEmail.asStateFlow()

    fun setDriveEmail(email: String?) {
        _driveEmail.value = email
        prefs.edit().putString(K_DRIVE_EMAIL, email).apply()
    }

    /** Last FCM token successfully written to Drive (shown in Settings). */
    var lastTokenWritten: String?
        get() = prefs.getString(K_TOKEN_WRITTEN, null)
        set(value) = prefs.edit().putString(K_TOKEN_WRITTEN, value).apply()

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
        keepAwake = prefs.getBoolean(K_AWAKE, false),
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
        const val K_AWAKE = "keep_awake"
        const val K_DRIVE_EMAIL = "drive_email"
        const val K_TOKEN_WRITTEN = "token_written"
        const val K_HIDDEN = "controls_hidden"
        const val K_MORE = "more_options_open"
        const val K_ONBOARDING = "onboarding_done"
        const val K_SEEDED = "samples_seeded"
        const val K_NOTIF_ASKED = "notification_permission_asked"
    }
}
