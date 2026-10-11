package io.github.matteopollet.stepset.session

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleService
import androidx.lifecycle.lifecycleScope
import io.github.matteopollet.stepset.MainActivity
import io.github.matteopollet.stepset.R
import io.github.matteopollet.stepset.StepsetApplication
import io.github.matteopollet.stepset.data.Settings
import io.github.matteopollet.stepset.domain.Rest
import io.github.matteopollet.stepset.domain.WorkoutState
import io.github.matteopollet.stepset.domain.completeSet
import io.github.matteopollet.stepset.domain.skipRest
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Keeps the workout alive while the phone is locked or in a pocket: an ongoing
 * notification with the rest countdown, lock-screen actions, and vibration/sound
 * alerts when rest is almost over and over.
 */
class WorkoutService : LifecycleService() {

    private val container by lazy { (application as StepsetApplication).container }
    private var restAlerts: Job? = null
    private var lastState: WorkoutState? = null

    override fun onCreate() {
        super.onCreate()
        createChannel()
        lifecycleScope.launch {
            container.activeWorkout.loaded.first { it }
            combine(container.activeWorkout.active, container.settings.settings) { active, settings ->
                active?.state to settings
            }.distinctUntilChanged().collect { (state, settings) ->
                if (state == null) {
                    stopSelf()
                    return@collect
                }
                show(state)
                scheduleRestAlerts(state.rest, state, settings)
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        promote(buildNotification(lastState))
        when (intent?.action) {
            ACTION_COMPLETE_SET -> container.activeWorkout.update { completeSet(System.currentTimeMillis()) }
            ACTION_SKIP_REST -> container.activeWorkout.update { skipRest() }
        }
        return START_STICKY
    }

    private fun show(state: WorkoutState) {
        lastState = state
        getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, buildNotification(state))
    }

    private fun promote(notification: Notification) {
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
        } else {
            0
        }
        ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, type)
    }

    private fun buildNotification(state: WorkoutState?): Notification {
        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_WORKOUT)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setContentIntent(openAppIntent())
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
        if (state == null) return builder.setContentTitle(getString(R.string.app_name)).build()

        val current = state.current
        val rest = state.rest
        val now = System.currentTimeMillis()
        builder.setContentTitle(state.sessionName)
        when {
            current == null -> builder.setContentText(getString(R.string.notification_all_done))
            rest != null && rest.endsAtMs > now -> builder
                .setContentText(getString(R.string.notification_resting, current.name))
                .setUsesChronometer(true)
                .setChronometerCountDown(true)
                .setWhen(rest.endsAtMs)
                .setShowWhen(true)
            rest != null -> builder
                .setContentText(getString(R.string.notification_rest_over, current.name))
                .setUsesChronometer(true)
                .setWhen(rest.endsAtMs)
            else -> builder.setContentText(
                getString(R.string.notification_lifting, current.name, current.logged.size + 1, maxOf(current.targetSets, current.logged.size + 1)),
            )
        }
        if (current != null) {
            builder.addAction(0, getString(R.string.session_set_done), serviceIntent(ACTION_COMPLETE_SET))
        }
        if (rest != null) {
            builder.addAction(0, getString(R.string.rest_skip), serviceIntent(ACTION_SKIP_REST))
        }
        return builder.build()
    }

    private fun scheduleRestAlerts(rest: Rest?, state: WorkoutState, settings: Settings) {
        restAlerts?.cancel()
        if (rest == null) return
        restAlerts = lifecycleScope.launch {
            val almostAt = rest.endsAtMs - Rest.ALMOST_DONE_MS
            val untilAlmost = almostAt - System.currentTimeMillis()
            if (untilAlmost > 0) {
                delay(untilAlmost)
                if (settings.vibrate) vibrate(longArrayOf(0, 60))
            }
            val untilEnd = rest.endsAtMs - System.currentTimeMillis()
            if (untilEnd > 0) {
                delay(untilEnd)
                if (settings.vibrate) vibrate(longArrayOf(0, 250, 120, 250))
                if (settings.sound) ding()
                show(state)
            }
        }
    }

    /** The user's notification ding on the alarm stream, so it reaches earphones even on silent. */
    private fun ding() {
        val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION) ?: return
        runCatching {
            MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build(),
                )
                setDataSource(this@WorkoutService, uri)
                setOnCompletionListener { it.release() }
                setOnErrorListener { player, _, _ -> player.release(); true }
                prepare()
                start()
            }
        }
    }

    private fun vibrate(pattern: LongArray) {
        val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            getSystemService(VibratorManager::class.java).defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            getSystemService(Vibrator::class.java)
        }
        vibrator.vibrate(VibrationEffect.createWaveform(pattern, -1))
    }

    private fun createChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID,
            getString(R.string.notification_channel_workout),
            NotificationManager.IMPORTANCE_LOW,
        ).apply { description = getString(R.string.notification_channel_workout_body) }
        getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    private fun openAppIntent(): PendingIntent = PendingIntent.getActivity(
        this,
        0,
        Intent(this, MainActivity::class.java).setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun serviceIntent(action: String): PendingIntent = PendingIntent.getService(
        this,
        action.hashCode(),
        Intent(this, WorkoutService::class.java).setAction(action),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    companion object {
        private const val CHANNEL_ID = "workout"
        private const val NOTIFICATION_ID = 1
        private const val ACTION_COMPLETE_SET = "io.github.matteopollet.stepset.COMPLETE_SET"
        private const val ACTION_SKIP_REST = "io.github.matteopollet.stepset.SKIP_REST"

        fun start(context: Context) {
            ContextCompat.startForegroundService(context, Intent(context, WorkoutService::class.java))
        }
    }
}
