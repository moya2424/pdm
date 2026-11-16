package pt.traillink.app.data.hardware

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import pt.traillink.app.MainActivity
import pt.traillink.app.R
import pt.traillink.app.TrailLinkApplication
import pt.traillink.app.util.formatDistance

/**
 * Foreground service (type `location`) that keeps recording the route while the screen
 * is off or the app is in the background. It collects [LocationTracker.locationUpdates]
 * (GPS provider only while GPS is on, accuracy filter) and feeds [RouteRecorder], which
 * applies the jump/minimum-step rules. The ongoing notification shows the progress and
 * has a "Parar" action.
 */
class RouteRecordingService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var collectJob: Job? = null
    private val recorder get() = RouteRecorder.shared

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                recorder.stop()
                stopRecording()
                return START_NOT_STICKY
            }
            else -> startRecording()
        }
        return START_NOT_STICKY
    }

    private fun startRecording() {
        createChannel(this)
        val started = runCatching {
            ServiceCompat.startForeground(
                this,
                NOTIFICATION_ID,
                buildNotification(recorder.state.value),
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
                } else {
                    0
                },
            )
        }
        if (started.isFailure) {
            // Missing location permission or start not allowed from the background.
            recorder.fail("Não foi possível iniciar a gravação em segundo plano. Verifica as permissões de localização.")
            stopSelf()
            return
        }
        if (collectJob?.isActive == true) return

        val tracker = (application as TrailLinkApplication).container.locationTracker
        collectJob = scope.launch {
            runCatching {
                tracker.locationUpdates().collect { sample ->
                    if (recorder.onSample(sample)) updateNotification()
                }
            }
            // The flow only ends on its own when the permission is missing or revoked.
            if (recorder.state.value.active) {
                recorder.fail("A gravação GPS parou. Verifica as permissões de localização.")
            }
            stopRecording()
        }
    }

    private fun stopRecording() {
        collectJob?.cancel()
        collectJob = null
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        // Stopped from the screen (stopService) or by the system.
        recorder.stop()
        scope.cancel()
        super.onDestroy()
    }

    private fun updateNotification() {
        val manager = getSystemService(NotificationManager::class.java)
        runCatching { manager.notify(NOTIFICATION_ID, buildNotification(recorder.state.value)) }
    }

    private fun buildNotification(state: RouteRecordingState): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(MainActivity.EXTRA_DESTINATION, MainActivity.DESTINATION_CREATE_TRAIL)
        }
        val open = PendingIntent.getActivity(
            this,
            1,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val stop = PendingIntent.getService(
            this,
            2,
            Intent(this, RouteRecordingService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val points = state.points.size
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(ContextCompat.getColor(this, R.color.trail_primary))
            .setContentTitle("A gravar percurso")
            .setContentText("$points ${if (points == 1) "ponto" else "pontos"} · ${formatDistance(state.distanceKm)}")
            .setContentIntent(open)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .addAction(0, "Parar", stop)
            .build()
    }

    companion object {
        const val ACTION_START = "pt.traillink.app.action.START_RECORDING"
        const val ACTION_STOP = "pt.traillink.app.action.STOP_RECORDING"
        private const val CHANNEL_ID = "traillink_route_recording"
        private const val NOTIFICATION_ID = 4210

        fun createChannel(context: Context) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Gravação de percurso",
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = "Aviso permanente enquanto o GPS grava uma caminhada."
                setShowBadge(false)
            }
            context.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }
}

/** Starts and stops [RouteRecordingService]; used by the create-trail screen. */
open class RouteRecordingController(private val context: Context?) {
    open val recorder: RouteRecorder get() = RouteRecorder.shared

    open fun start(initialPoints: List<pt.traillink.app.domain.model.Waypoint>) {
        val ctx = context ?: return
        recorder.begin(initialPoints)
        val intent = Intent(ctx, RouteRecordingService::class.java).setAction(RouteRecordingService.ACTION_START)
        runCatching { ContextCompat.startForegroundService(ctx, intent) }
            .onFailure { recorder.fail("Não foi possível iniciar a gravação GPS.") }
    }

    open fun stop() {
        recorder.stop()
        val ctx = context ?: return
        ctx.stopService(Intent(ctx, RouteRecordingService::class.java))
    }
}
