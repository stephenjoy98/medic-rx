package io.github.stephenjoy98.medicrx

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import io.github.stephenjoy98.medicrx.cloud.Account
import io.github.stephenjoy98.medicrx.cloud.Names
import io.github.stephenjoy98.medicrx.cloud.SyncWorker
import io.github.stephenjoy98.medicrx.data.Prefs
import io.github.stephenjoy98.medicrx.remind.Reminders
import io.github.stephenjoy98.medicrx.store.Meds
import io.github.stephenjoy98.medicrx.update.UpdateWorker
import io.github.stephenjoy98.medicrx.update.Updater

/** Starts the settings, the store and the background jobs. */
class MedicRxApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Prefs.init(this)
        // Pictures for drafts that were never saved: the drafts themselves went when the app was closed.
        java.io.File(cacheDir, "drafts").deleteRecursively()
        Meds.init(this)
        Names.init(this)
        Account.init(this)
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(Updater.CHANNEL_ID, "Updates", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "A new version of MedicRx is available or ready to install"
            },
        )
        UpdateWorker.schedule(this)
        SyncWorker.schedule(this)
        Reminders.createChannel(this)
        Reminders.schedule(this)
    }
}
