package com.andrewmetry.newsprompter

import android.app.Application
import com.andrewmetry.newsprompter.data.AssignmentRepository
import com.andrewmetry.newsprompter.data.RecordingRepository
import com.andrewmetry.newsprompter.data.ScriptRepository
import com.andrewmetry.newsprompter.data.SettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import java.io.File

/** Tiny service locator: one instance of each repository for the whole process. */
object AppGraph {
    lateinit var app: Application
        private set
    lateinit var settings: SettingsRepository
        private set
    lateinit var scripts: ScriptRepository
        private set
    lateinit var assignments: AssignmentRepository
        private set
    lateinit var recordings: RecordingRepository
        private set

    /** Lives as long as the process; used for work that must outlive a screen. */
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    fun init(application: Application) {
        app = application
        val dataDir = File(application.filesDir, "data").apply { mkdirs() }
        settings = SettingsRepository(application)
        scripts = ScriptRepository(dataDir)
        assignments = AssignmentRepository(dataDir)
        recordings = RecordingRepository(dataDir)
    }

    suspend fun seedSamplesIfNeeded() {
        if (settings.samplesSeeded) return
        if (scripts.items.value.isEmpty()) scripts.addSamples(SampleScripts.all)
        settings.samplesSeeded = true
    }
}

object SampleScripts {
    private val arabic = """
        مرحباً بكم في نشرة اليوم.
        هذا نص تجريبي لتعرف كيف يعمل الملقّن: يتحرك النص للأعلى بسرعة ثابتة، والفقرة الحالية تظهر مضيئة عند خط القراءة.
        استخدم زر التشغيل للبدء والإيقاف، وغيّر السرعة بزرّي ناقص وزائد، فكل ضغطة تغيّرها بمقدار واحد فقط.
        يمكنك الضغط على أي فقرة للانتقال إليها مباشرة، أو استخدام أزرار الفقرة السابقة والتالية.
        عندما تكون جاهزاً، شغّل الكاميرا واضغط على «بدء التسجيل»، وسيُرفع الفيديو تلقائياً بعد انتهائك.
        شكراً لمتابعتكم، وإلى اللقاء في النشرة القادمة.
    """.trimIndent()

    private val english = """
        Good evening, and welcome to tonight's update.
        This is a practice script so you can feel how the prompter moves. The highlighted paragraph sits on the reading guide, a little above the middle of the script area.
        Press Play to start scrolling. Use minus and plus to change the speed by exactly one step per tap, or drag the slider for bigger changes.
        Tap any paragraph to jump to it, or use Previous and Next.
        When you're ready, turn the camera on and press Start video recording. Your video saves on the phone and uploads to your assistant automatically.
        That's all for now. Thanks for watching.
    """.trimIndent()

    val all: List<Pair<String, String>> = listOf(
        "نص تجريبي — النشرة" to arabic,
        "Practice script — English" to english,
    )
}
