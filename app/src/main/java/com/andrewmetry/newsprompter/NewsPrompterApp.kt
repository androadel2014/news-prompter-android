package com.andrewmetry.newsprompter

import android.app.Application
import com.andrewmetry.newsprompter.cloud.CloudSync
import com.andrewmetry.newsprompter.cloud.Notifications
import com.andrewmetry.newsprompter.upload.UploadScheduler
import kotlinx.coroutines.launch

class NewsPrompterApp : Application() {
    override fun onCreate() {
        super.onCreate()
        AppGraph.init(this)
        Notifications.createChannels(this)
        AppGraph.appScope.launch {
            AppGraph.seedSamplesIfNeeded()
            // Any upload interrupted by an app/phone shutdown is put back in the queue.
            UploadScheduler.reconcile(this@NewsPrompterApp)
        }
        CloudSync.start(this)
    }
}
