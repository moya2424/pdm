package pt.traillink.app

import android.app.Application
import kotlinx.coroutines.launch
import org.osmdroid.config.Configuration
import pt.traillink.app.data.notifications.NotificationSyncWorker
import pt.traillink.app.di.AppContainer

class TrailLinkApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        Configuration.getInstance().userAgentValue = packageName
        container = AppContainer(this)
        container.notifier.createChannel()
        NotificationSyncWorker.schedule(this)

        // Warm the offline cache so the first screen can render instantly, even
        // before the gateway has answered (or while the device is offline).
        container.appScope.launch {
            container.repository.ensureSeeded()
        }
    }
}
