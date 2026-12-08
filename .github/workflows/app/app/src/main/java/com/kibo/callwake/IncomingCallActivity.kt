package com.kibo.callwake

import android.app.KeyguardManager
import android.app.NotificationManager
import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.Ringtone
import android.media.RingtoneManager
import android.net.Uri
import android.os.*
import android.speech.tts.TextToSpeech
import android.view.Gravity
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import java.util.Locale

class IncomingCallActivity : AppCompatActivity(), TextToSpeech.OnInitListener {

    private var ringtone: Ringtone? = null
    private var vibrator: Vibrator? = null
    private var tts: TextToSpeech? = null
    private var mediaPlayer: MediaPlayer? = null
    private var isAnswered = false
    private var secondsElapsed = 0

    private lateinit var tvCallStatus: TextView
    private lateinit var btnAnswer: Button
    private lateinit var btnDecline: Button

    private val timerHandler = Handler(Looper.getMainLooper())
    private val timerRunnable = object : Runnable {
        override fun run() {
            secondsElapsed++
            val mins = secondsElapsed / 60
            val secs = secondsElapsed % 60
            tvCallStatus.text = String.format(Locale.getDefault(), "%02d:%02d", mins, secs)
            timerHandler.postDelayed(this, 1000)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Wake screen over lockscreen
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
            val km = getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
            km.requestDismissKeyguard(this, null)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                        WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON or
                        WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
            )
        }

        val prefs = getSharedPreferences("CallWakePrefs", Context.MODE_PRIVATE)
        val callerName = prefs.getString("caller_name", "Wake Up Call") ?: "Wake Up Call"
        val callerId = prefs.getString("caller_id", "+91 00000 00000") ?: "+91 00000 00000"

        // Realistic dark call UI
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setBackgroundColor(0xFF0A0A0F.toInt())
            setPadding(64, 160, 64, 140)
        }

        val avatar = TextView(this).apply {
            text = callerName.take(1).uppercase(Locale.getDefault())
            textSize = 42f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(0xFF2B1520.toInt())
                setStroke(4, 0xFFFF2A55.toInt())
            }
            layoutParams = LinearLayout.LayoutParams(240, 240)
        }

        val tvName = TextView(this).apply {
            text = callerName
            textSize = 32f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            setPadding(0, 48, 0, 12)
        }

        val tvNumber = TextView(this).apply {
            text = callerId
            textSize = 18f
            setTextColor(0xFF9E9EA8.toInt())
            gravity = Gravity.CENTER
        }

        tvCallStatus = TextView(this).apply {
            text = "Incoming mobile call..."
            textSize = 16f
            setTextColor(0xFFFF2A55.toInt())
            gravity = Gravity.CENTER
            setPadding(0, 32, 0, 0)
        }

        val spacer = LinearLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
            )
        }

        val buttonRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }

        btnDecline = Button(this).apply {
            text = "DECLINE"
            setTextColor(Color.WHITE)
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(0xFFE53935.toInt())
            }
            layoutParams = LinearLayout.LayoutParams(220, 220).apply {
                marginEnd = 80
            }
            setOnClickListener { endCall() }
        }

        btnAnswer = Button(this).apply {
            text = "ANSWER"
            setTextColor(Color.WHITE)
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(0xFF00C853.toInt())
            }
            layoutParams = LinearLayout.LayoutParams(220, 220).apply {
                marginStart = 80
            }
            setOnClickListener { answerCall() }
        }

        buttonRow.addView(btnDecline)
        buttonRow.addView(btnAnswer)

        root.addView(avatar)
        root.addView(tvName)
        root.addView(tvNumber)
        root.addView(tvCallStatus)
        root.addView(spacer)
        root.addView(buttonRow)

        setContentView(root)

        tts = TextToSpeech(this, this)
        startRinging()
    }

    private fun startRinging() {
        try {
            val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
            ringtone = RingtoneManager.getRingtone(applicationContext, uri)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                ringtone?.isLooping = true
            }
            ringtone?.play()
        } catch (_: Exception) {
        }

        vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val vm = getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
            vm.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
        }

        val pattern = longArrayOf(0, 1000, 1000)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            vibrator?.vibrate(VibrationEffect.createWaveform(pattern, 0))
        } else {
            @Suppress("DEPRECATION")
            vibrator?.vibrate(pattern, 0)
        }
    }

    private fun stopRinging() {
        ringtone?.stop()
        vibrator?.cancel()
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.cancel(999)
    }

    private fun answerCall() {
        if (isAnswered) return
        isAnswered = true
        stopRinging()

        btnAnswer.visibility = android.view.View.GONE
        btnDecline.text = "END"
        (btnDecline.layoutParams as LinearLayout.LayoutParams).marginEnd = 0

        tvCallStatus.setTextColor(0xFF00E676.toInt())
        tvCallStatus.text = "00:00"
        timerHandler.postDelayed(timerRunnable, 1000)

        playCustomNote()
    }

    private fun playCustomNote() {
        val prefs = getSharedPreferences("CallWakePrefs", Context.MODE_PRIVATE)
        val audioUriString = prefs.getString("audio_uri", null)
        val voiceNote = prefs.getString("voice_note", "Good morning! Time to wake up.") ?: ""

        if (audioUriString != null) {
            try {
                mediaPlayer = MediaPlayer().apply {
                    setAudioAttributes(
                        AudioAttributes.Builder()
                            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .build()
                    )
                    setDataSource(applicationContext, Uri.parse(audioUriString))
                    isLooping = true
                    prepare()
                    start()
                }
                return
            } catch (_: Exception) {
            }
        }

        // Speak the typed custom note repeatedly
        val params = Bundle()
        tts?.speak(voiceNote, TextToSpeech.QUEUE_FLUSH, params, "wake_note")
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            tts?.language = Locale.getDefault()
        }
    }

    private fun endCall() {
        stopRinging()
        timerHandler.removeCallbacks(timerRunnable)
        mediaPlayer?.stop()
        mediaPlayer?.release()
        tts?.stop()
        tts?.shutdown()
        finish()
    }

    override fun onDestroy() {
        super.onDestroy()
        stopRinging()
        timerHandler.removeCallbacks(timerRunnable)
        mediaPlayer?.release()
        tts?.shutdown()
    }
}
