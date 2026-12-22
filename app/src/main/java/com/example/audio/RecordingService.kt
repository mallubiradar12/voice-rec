package com.example.audio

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
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.example.MainActivity
import com.example.R
import com.example.VoxProApplication
import com.example.data.AudioFormat
import com.example.data.AudioQuality
import com.example.data.RecordingMode
import com.example.data.formatDuration
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

class RecordingService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var stateObserverJob: Job? = null
    private var wakeLock: PowerManager.WakeLock? = null

    private val engine: AudioRecordingEngine
        get() = (application as VoxProApplication).container.recordingEngine

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> {
                val title = intent.getStringExtra(EXTRA_TITLE).orEmpty()
                val modeName = intent.getStringExtra(EXTRA_MODE) ?: RecordingMode.STANDARD.name
                val formatName = intent.getStringExtra(EXTRA_FORMAT) ?: AudioFormat.M4A.name
                val sampleRate = intent.getIntExtra(EXTRA_SAMPLE_RATE, 44100)
                val channels = intent.getIntExtra(EXTRA_CHANNELS, 1)
                val qualityName = intent.getStringExtra(EXTRA_QUALITY) ?: AudioQuality.HIGH.name
                val micId = intent.getIntExtra(EXTRA_MIC_ID, -1)
                val micLabel = intent.getStringExtra(EXTRA_MIC_LABEL) ?: "System Default"

                val mode = runCatching { RecordingMode.valueOf(modeName) }.getOrDefault(RecordingMode.STANDARD)
                val format = runCatching { AudioFormat.valueOf(formatName) }.getOrDefault(AudioFormat.M4A)
                val quality = runCatching { AudioQuality.valueOf(qualityName) }.getOrDefault(AudioQuality.HIGH)

                promoteToForeground(buildNotification(title.ifBlank { mode.displayName }, 0L, false))
                acquireWakeLock()

                val res = engine.startRecording(
                    title = title,
                    mode = mode,
                    format = format,
                    sampleRate = sampleRate,
                    channels = channels,
                    quality = quality,
                    preferredMicId = micId,
                    preferredMicLabel = micLabel
                )
                if (res.isFailure) {
                    releaseWakeLock()
                    stopForegroundAndSelf()
                } else {
                    observeRecordingState()
                }
            }
            ACTION_PAUSE -> engine.pauseRecording()
            ACTION_RESUME -> engine.resumeRecording()
            ACTION_STOP -> {
                serviceScope.launch {
                    engine.stopAndSave()
                    releaseWakeLock()
                    stopForegroundAndSelf()
                }
            }
            ACTION_DISCARD -> {
                serviceScope.launch {
                    engine.discardRecording()
                    releaseWakeLock()
                    stopForegroundAndSelf()
                }
            }
        }
        return START_NOT_STICKY
    }

    private fun observeRecordingState() {
        stateObserverJob?.cancel()
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        var lastSecond = -1L
        var lastPhase: RecordingPhase? = null
        stateObserverJob = serviceScope.launch {
            engine.state.collectLatest { state ->
                if (state.phase == RecordingPhase.IDLE || state.phase == RecordingPhase.ERROR) {
                    releaseWakeLock()
                    stopForegroundAndSelf()
                    return@collectLatest
                }
                val sec = state.elapsedMs / 1000L
                if (sec != lastSecond || state.phase != lastPhase) {
                    lastSecond = sec
                    lastPhase = state.phase
                    val paused = state.phase == RecordingPhase.PAUSED
                    manager.notify(
                        NOTIFICATION_ID,
                        buildNotification(state.title, state.elapsedMs, paused)
                    )
                }
            }
        }
    }

    private fun promoteToForeground(notification: Notification) {
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
        } else {
            0
        }
        ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, type)
    }

    private fun buildNotification(title: String, elapsedMs: Long, isPaused: Boolean): Notification {
        val openAppIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_OPEN_RECORDER, true)
        }
        val contentPending = PendingIntent.getActivity(
            this,
            0,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val toggleActionIntent = Intent(this, RecordingService::class.java).apply {
            action = if (isPaused) ACTION_RESUME else ACTION_PAUSE
        }
        val togglePending = PendingIntent.getService(
            this,
            1,
            toggleActionIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopActionIntent = Intent(this, RecordingService::class.java).apply {
            action = ACTION_STOP
        }
        val stopPending = PendingIntent.getService(
            this,
            2,
            stopActionIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val statusTitle = if (isPaused) getString(R.string.notification_paused_title)
        else getString(R.string.notification_recording_title)
        val statusText = "$title • ${formatDuration(elapsedMs)}"

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentTitle(statusTitle)
            .setContentText(statusText)
            .setContentIntent(contentPending)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .addAction(
                0,
                if (isPaused) getString(R.string.action_resume) else getString(R.string.action_pause),
                togglePending
            )
            .addAction(0, getString(R.string.action_stop_save), stopPending)
            .build()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.notification_channel_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(R.string.notification_channel_desc)
                setShowBadge(false)
            }
            val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            manager.createNotificationChannel(channel)
        }
    }

    private fun acquireWakeLock() {
        if (wakeLock?.isHeld == true) return
        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        wakeLock = pm.newWakeLock(
            PowerManager.PARTIAL_WAKE_LOCK,
            "VoxPro::RecordingWakeLock"
        ).apply {
            acquire(4 * 60 * 60 * 1000L) // max 4 hours safety timeout
        }
    }

    private fun releaseWakeLock() {
        runCatching {
            if (wakeLock?.isHeld == true) wakeLock?.release()
        }
        wakeLock = null
    }

    private fun stopForegroundAndSelf() {
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        stateObserverJob?.cancel()
        releaseWakeLock()
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        private const val CHANNEL_ID = "voxpro_recording_channel"
        private const val NOTIFICATION_ID = 1001

        const val ACTION_START = "com.example.voxpro.ACTION_START"
        const val ACTION_PAUSE = "com.example.voxpro.ACTION_PAUSE"
        const val ACTION_RESUME = "com.example.voxpro.ACTION_RESUME"
        const val ACTION_STOP = "com.example.voxpro.ACTION_STOP"
        const val ACTION_DISCARD = "com.example.voxpro.ACTION_DISCARD"

        const val EXTRA_TITLE = "extra_title"
        const val EXTRA_MODE = "extra_mode"
        const val EXTRA_FORMAT = "extra_format"
        const val EXTRA_SAMPLE_RATE = "extra_sample_rate"
        const val EXTRA_CHANNELS = "extra_channels"
        const val EXTRA_QUALITY = "extra_quality"
        const val EXTRA_MIC_ID = "extra_mic_id"
        const val EXTRA_MIC_LABEL = "extra_mic_label"
        const val EXTRA_OPEN_RECORDER = "extra_open_recorder"

        fun startIntent(
            context: Context,
            title: String,
            mode: RecordingMode,
            format: AudioFormat,
            sampleRate: Int,
            channels: Int,
            quality: AudioQuality,
            micId: Int,
            micLabel: String
        ): Intent = Intent(context, RecordingService::class.java).apply {
            action = ACTION_START
            putExtra(EXTRA_TITLE, title)
            putExtra(EXTRA_MODE, mode.name)
            putExtra(EXTRA_FORMAT, format.name)
            putExtra(EXTRA_SAMPLE_RATE, sampleRate)
            putExtra(EXTRA_CHANNELS, channels)
            putExtra(EXTRA_QUALITY, quality.name)
            putExtra(EXTRA_MIC_ID, micId)
            putExtra(EXTRA_MIC_LABEL, micLabel)
        }

        fun controlIntent(context: Context, action: String): Intent =
            Intent(context, RecordingService::class.java).apply { this.action = action }
    }
}
