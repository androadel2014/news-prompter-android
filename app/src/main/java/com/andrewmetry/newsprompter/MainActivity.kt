package com.andrewmetry.newsprompter

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.andrewmetry.newsprompter.cloud.Notifications
import com.andrewmetry.newsprompter.ui.AppNav
import com.andrewmetry.newsprompter.ui.theme.NewsPrompterTheme
import kotlinx.coroutines.flow.MutableStateFlow

class MainActivity : ComponentActivity() {

    /** Assignment id from a tapped notification, consumed by the navigation graph. */
    private val pendingAssignment = MutableStateFlow<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        if (savedInstanceState == null) handleIntent(intent)
        setContent {
            NewsPrompterTheme {
                AppNav(pendingAssignment = pendingAssignment)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent?) {
        val id = intent?.getStringExtra(Notifications.EXTRA_ASSIGNMENT_ID)?.takeIf { it.isNotBlank() } ?: return
        pendingAssignment.value = id
        intent.removeExtra(Notifications.EXTRA_ASSIGNMENT_ID)
    }
}
