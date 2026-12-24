package com.satobii.player.player

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.graphics.PixelFormat
import android.os.Build
import android.os.IBinder
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.core.app.NotificationCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.satobii.player.MainActivity

class FloatingPlayerService : Service() {
    private var player: ExoPlayer? = null
    private var windowManager: WindowManager? = null
    private var overlay: View? = null
    private var layoutParams: WindowManager.LayoutParams? = null
    private var playPauseBtn: TextView? = null
    private var errorCount = 0

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopOverlay()
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_START -> {
                val uris = intent.getStringArrayListExtra(EXTRA_URIS).orEmpty()
                val index = intent.getIntExtra(EXTRA_INDEX, 0)
                val position = intent.getLongExtra(EXTRA_POSITION, 0L).coerceAtLeast(0L)
                if (uris.isEmpty()) {
                    stopSelf()
                    return START_NOT_STICKY
                }
                startForeground(NOTIFICATION_ID, buildNotification())
                showOverlay(uris, index, position)
            }
        }
        return START_NOT_STICKY
    }

    private fun buildNotification(): Notification {
        val channelId = "astra_playback"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                channelId,
                "Astra Player playback",
                NotificationManager.IMPORTANCE_LOW
            )
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
        val openPending = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val stopPending = PendingIntent.getService(
            this,
            1,
            Intent(this, FloatingPlayerService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, channelId)
            .setContentTitle("Astra Player")
            .setContentText("Floating video is playing")
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setContentIntent(openPending)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Close", stopPending)
            .setOngoing(true)
            .build()
    }

    private fun showOverlay(uris: List<String>, startIndex: Int, startPosition: Long) {
        stopOverlay()
        errorCount = 0

        val exo = ExoPlayer.Builder(this).build().apply {
            repeatMode = Player.REPEAT_MODE_ALL
            addListener(object : Player.Listener {
                override fun onIsPlayingChanged(isPlaying: Boolean) {
                    playPauseBtn?.text = if (isPlaying) "⏸" else "▶"
                }

                override fun onPlayerError(error: PlaybackException) {
                    errorCount++
                    if (errorCount >= uris.size.coerceAtLeast(1) || mediaItemCount <= 1) {
                        Toast.makeText(
                            this@FloatingPlayerService,
                            "Unable to play video in floating window.",
                            Toast.LENGTH_SHORT
                        ).show()
                        stopOverlay()
                        stopForeground(STOP_FOREGROUND_REMOVE)
                        stopSelf()
                    } else {
                        seekToNextMediaItem()
                        prepare()
                        playWhenReady = true
                    }
                }
            })
            setMediaItems(
                uris.map { MediaItem.fromUri(it) },
                startIndex.coerceIn(0, uris.lastIndex),
                startPosition
            )
            prepare()
            playWhenReady = true
            play()
        }
        player = exo

        val root = FrameLayout(this)
        val video = PlayerView(this).apply {
            player = exo
            useController = true
            resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
        }
        root.addView(
            video,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        )

        val topControls = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val toggleBtn = TextView(this).apply {
            text = "⏸"
            textSize = 15f
            setTextColor(android.graphics.Color.WHITE)
            setPadding(16, 10, 16, 10)
            setBackgroundColor(0x99000000.toInt())
            setOnClickListener {
                val p = player ?: return@setOnClickListener
                if (p.isPlaying) p.pause() else p.play()
            }
        }
        playPauseBtn = toggleBtn
        topControls.addView(toggleBtn)

        val closeBtn = TextView(this).apply {
            text = "✕"
            textSize = 16f
            setTextColor(android.graphics.Color.WHITE)
            setPadding(18, 10, 18, 10)
            setBackgroundColor(0x99000000.toInt())
            setOnClickListener {
                stopOverlay()
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
        }
        topControls.addView(closeBtn)

        val controlsParams = FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.WRAP_CONTENT,
            FrameLayout.LayoutParams.WRAP_CONTENT,
            Gravity.TOP or Gravity.END
        )
        root.addView(topControls, controlsParams)

        val screenW = resources.displayMetrics.widthPixels
        val screenH = resources.displayMetrics.heightPixels
        val width = (screenW * 0.78f).toInt()
        val height = (width * 9f / 16f).toInt()
        val params = WindowManager.LayoutParams(
            width,
            height,
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            } else {
                @Suppress("DEPRECATION")
                WindowManager.LayoutParams.TYPE_PHONE
            },
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = 24
            y = 160
        }

        val dragHandle = TextView(this).apply {
            text = "ASTRA  ·  MOVE"
            textSize = 10f
            setTextColor(android.graphics.Color.WHITE)
            setPadding(14, 10, 14, 10)
            setBackgroundColor(0xAA111111.toInt())
        }
        val handleParams = FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.WRAP_CONTENT,
            FrameLayout.LayoutParams.WRAP_CONTENT,
            Gravity.TOP or Gravity.START
        )
        root.addView(dragHandle, handleParams)
        dragHandle.setOnTouchListener(object : View.OnTouchListener {
            private var downX = 0
            private var downY = 0
            private var startX = 0
            private var startY = 0

            override fun onTouch(v: View, event: MotionEvent): Boolean {
                when (event.action) {
                    MotionEvent.ACTION_DOWN -> {
                        downX = event.rawX.toInt()
                        downY = event.rawY.toInt()
                        startX = params.x
                        startY = params.y
                        return true
                    }
                    MotionEvent.ACTION_MOVE -> {
                        val maxX = (screenW - params.width).coerceAtLeast(0)
                        val maxY = (screenH - params.height).coerceAtLeast(0)
                        params.x = (startX + event.rawX.toInt() - downX).coerceIn(0, maxX)
                        params.y = (startY + event.rawY.toInt() - downY).coerceIn(0, maxY)
                        try {
                            windowManager?.updateViewLayout(root, params)
                        } catch (_: Exception) {
                        }
                        return true
                    }
                    MotionEvent.ACTION_UP -> {
                        v.performClick()
                        return true
                    }
                }
                return false
            }
        })

        try {
            windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
            windowManager?.addView(root, params)
            overlay = root
            layoutParams = params
        } catch (_: Exception) {
            exo.release()
            player = null
            playPauseBtn = null
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
    }

    private fun stopOverlay() {
        try {
            overlay?.let { windowManager?.removeView(it) }
        } catch (_: Exception) {
        }
        overlay = null
        layoutParams = null
        playPauseBtn = null
        player?.release()
        player = null
    }

    override fun onDestroy() {
        stopOverlay()
        super.onDestroy()
    }

    companion object {
        const val ACTION_START = "com.satobii.player.FLOAT_START"
        const val ACTION_STOP = "com.satobii.player.FLOAT_STOP"
        const val EXTRA_URIS = "video_uris"
        const val EXTRA_INDEX = "start_index"
        const val EXTRA_POSITION = "start_position"
        private const val NOTIFICATION_ID = 701
    }
}
