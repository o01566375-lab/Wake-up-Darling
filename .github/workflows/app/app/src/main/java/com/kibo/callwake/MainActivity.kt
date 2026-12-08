package com.kibo.callwake

import android.Manifest
import android.app.AlarmManager
import android.app.PendingIntent
import android.app.TimePickerDialog
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.*
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import java.util.Calendar
import java.util.Locale

class MainActivity : AppCompatActivity() {

    private var selectedHour = 7
    private var selectedMinute = 0
    private var selectedAudioUri: String? = null

    private lateinit var tvTime: TextView
    private lateinit var etCallerName: EditText
    private lateinit var etCallerId: EditText
    private lateinit var etVoiceNote: EditText
    private lateinit var tvAudioFile: TextView

    private val pickAudioLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
            selectedAudioUri = uri.toString()
            tvAudioFile.text = "Selected audio: ${uri.lastPathSegment ?: "Custom Audio"}"
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Build clean dark-crimson UI programmatically (no extra XML layout files needed!)
        val scroll = ScrollView(this).apply {
            setBackgroundColor(0xFF0D0D12.toInt())
        }
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(56, 72, 56, 72)
        }

        val title = TextView(this).apply {
            text = "CALLWAKE"
            textSize = 26f
            setTextColor(0xFFFF2A55.toInt())
            paint.isFakeBoldText = true
        }

        val subtitle = TextView(this).apply {
            text = "Schedule a custom incoming wake-up call"
            textSize = 14f
            setTextColor(0xFF9E9EA8.toInt())
            setPadding(0, 4, 0, 48)
        }

        tvTime = TextView(this).apply {
            text = "07:00 AM"
            textSize = 44f
            setTextColor(0xFFFFFFFF.toInt())
            paint.isFakeBoldText = true
            setPadding(0, 16, 0, 16)
        }

        val btnPickTime = Button(this).apply {
            text = "SET CALL TIME"
            setBackgroundColor(0xFF1F1F29.toInt())
            setTextColor(0xFFFFFFFF.toInt())
            setOnClickListener { openTimePicker() }
        }

        etCallerName = EditText(this).apply {
            hint = "Caller Name (e.g. Boss, Urgent, Future Me)"
            setTextColor(0xFFFFFFFF.toInt())
            setHintTextColor(0xFF6E6E7A.toInt())
            setBackgroundColor(0xFF181820.toInt())
            setPadding(36, 36, 36, 36)
        }

        etCallerId = EditText(this).apply {
            hint = "Caller ID / Number (e.g. +91 98765 43210)"
            setTextColor(0xFFFFFFFF.toInt())
            setHintTextColor(0xFF6E6E7A.toInt())
            setBackgroundColor(0xFF181820.toInt())
            setPadding(36, 36, 36, 36)
        }

        etVoiceNote = EditText(this).apply {
            hint = "Voice Note to speak when answered..."
            minLines = 3
            setTextColor(0xFFFFFFFF.toInt())
            setHintTextColor(0xFF6E6E7A.toInt())
            setBackgroundColor(0xFF181820.toInt())
            setPadding(36, 36, 36, 36)
        }

        tvAudioFile = TextView(this).apply {
            text = "Optional: Using Text-to-Speech note above"
            textSize = 13f
            setTextColor(0xFF9E9EA8.toInt())
            setPadding(0, 24, 0, 12)
        }

        val btnPickAudio = Button(this).apply {
            text = "PICK AUDIO FILE INSTEAD (OPTIONAL)"
            setBackgroundColor(0xFF1F1F29.toInt())
            setTextColor(0xFFCCCCCC.toInt())
            setOnClickListener { pickAudioLauncher.launch(arrayOf("audio/*")) }
        }

        val btnSaveAlarm = Button(this).apply {
            text = "SCHEDULE WAKE-UP CALL"
            setBackgroundColor(0xFFFF2A55.toInt())
            setTextColor(0xFFFFFFFF.toInt())
            paint.isFakeBoldText = true
            setOnClickListener { saveAndScheduleCall() }
        }

        val btnTestNow = Button(this).apply {
            text = "TEST CALL SCREEN NOW"
            setBackgroundColor(0xFF282834.toInt())
            setTextColor(0xFFFFFFFF.toInt())
            setOnClickListener {
                savePrefs()
                startActivity(Intent(this@MainActivity, IncomingCallActivity::class.java))
            }
        }

        fun space(h: Int) = Space(this).apply { minimumHeight = h }

        layout.addView(title)
        layout.addView(subtitle)
        layout.addView(tvTime)
        layout.addView(btnPickTime)
        layout.addView(space(36))
        layout.addView(etCallerName)
        layout.addView(space(24))
        layout.addView(etCallerId)
        layout.addView(space(24))
        layout.addView(etVoiceNote)
        layout.addView(tvAudioFile)
        layout.addView(btnPickAudio)
        layout.addView(space(48))
        layout.addView(btnSaveAlarm)
        layout.addView(space(20))
        layout.addView(btnTestNow)

        scroll.addView(layout)
        setContentView(scroll)

        loadPrefs()
        requestNeededPermissions()
    }

    private fun openTimePicker() {
        TimePickerDialog(this, { _, hourOfDay, minute ->
            selectedHour = hourOfDay
            selectedMinute = minute
            updateTimeDisplay()
        }, selectedHour, selectedMinute, false).show()
    }

    private fun updateTimeDisplay() {
        val amPm = if (selectedHour >= 12) "PM" else "AM"
        val hour12 = if (selectedHour % 12 == 0) 12 else selectedHour % 12
        tvTime.text = String.format(Locale.getDefault(), "%02d:%02d %s", hour12, selectedMinute, amPm)
    }

    private fun savePrefs() {
        val prefs = getSharedPreferences("CallWakePrefs", Context.MODE_PRIVATE)
        prefs.edit()
            .putInt("hour", selectedHour)
            .putInt("minute", selectedMinute)
            .putString("caller_name", etCallerName.text.toString().ifBlank { "Wake Up Call" })
            .putString("caller_id", etCallerId.text.toString().ifBlank { "+91 00000 00000" })
            .putString("voice_note", etVoiceNote.text.toString().ifBlank { "Good morning! Time to wake up right now." })
            .putString("audio_uri", selectedAudioUri)
            .apply()
    }

    private fun loadPrefs() {
        val prefs = getSharedPreferences("CallWakePrefs", Context.MODE_PRIVATE)
        selectedHour = prefs.getInt("hour", 7)
        selectedMinute = prefs.getInt("minute", 0)
        etCallerName.setText(prefs.getString("caller_name", ""))
        etCallerId.setText(prefs.getString("caller_id", ""))
        etVoiceNote.setText(prefs.getString("voice_note", ""))
        selectedAudioUri = prefs.getString("audio_uri", null)
        if (selectedAudioUri != null) {
            tvAudioFile.text = "Custom audio file saved"
        }
        updateTimeDisplay()
    }

    private fun saveAndScheduleCall() {
        savePrefs()

        val calendar = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, selectedHour)
            set(Calendar.MINUTE, selectedMinute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            if (timeInMillis <= System.currentTimeMillis()) {
                add(Calendar.DAY_OF_YEAR, 1)
            }
        }

        val alarmManager = getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val intent = Intent(this, AlarmReceiver::class.java)
        val pendingIntent = PendingIntent.getBroadcast(
            this, 101, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val showIntent = PendingIntent.getActivity(
            this, 102, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val clockInfo = AlarmManager.AlarmClockInfo(calendar.timeInMillis, showIntent)
        alarmManager.setAlarmClock(clockInfo, pendingIntent)

        Toast.makeText(this, "Call scheduled for ${tvTime.text}", Toast.LENGTH_LONG).show()
    }

    private fun requestNeededPermissions() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED
            ) {
                ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
            }
        }
        if (!Settings.canDrawOverlays(this)) {
            Toast.makeText(this, "Please allow 'Display over other apps' so the call screen pops up automatically", Toast.LENGTH_LONG).show()
            startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
        }
    }
}
