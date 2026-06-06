package com.example.lr3

import android.Manifest
import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.TimePickerDialog
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.max
import kotlin.math.min

class MainActivity : AppCompatActivity() {

    companion object {
        private const val PREFS_NAME = "pressure_diary_storage"
        private const val KEY_MEASUREMENTS = "measurements"
        private const val KEY_NEXT_ID = "next_id"
        private const val KEY_REMINDER_ENABLED = "reminder_enabled"
        private const val KEY_REMINDER_HOUR = "reminder_hour"
        private const val KEY_REMINDER_MINUTE = "reminder_minute"

        private const val CHANNEL_ID = "pressure_diary_channel"

        private const val COLOR_BG = 0xFFF4F8FB.toInt()
        private const val COLOR_CARD = 0xFFFFFFFF.toInt()
        private const val COLOR_TEXT = 0xFF102A43.toInt()
        private const val COLOR_MUTED = 0xFF627D98.toInt()
        private const val COLOR_BLUE = 0xFF1565C0.toInt()
        private const val COLOR_BLUE_DARK = 0xFF0D47A1.toInt()
        private const val COLOR_GREEN = 0xFF1B8A5A.toInt()
        private const val COLOR_ORANGE = 0xFFF57C00.toInt()
        private const val COLOR_RED = 0xFFC62828.toInt()
        private const val COLOR_PURPLE = 0xFF6A1B9A.toInt()
    }

    private lateinit var root: LinearLayout
    private lateinit var tvLastResult: TextView
    private lateinit var tvAverage: TextView
    private lateinit var tvReminder: TextView
    private lateinit var tvHistoryTitle: TextView
    private lateinit var historyContainer: LinearLayout
    private lateinit var graphView: PressureGraphView

    private lateinit var inputSys: EditText
    private lateinit var inputDia: EditText
    private lateinit var inputPulse: EditText
    private lateinit var inputNote: EditText

    private lateinit var btnMoodGood: Button
    private lateinit var btnMoodNormal: Button
    private lateinit var btnMoodBad: Button

    private val measurements = mutableListOf<PressureRecord>()
    private var nextId = 1
    private var selectedMood = "Нормально"

    private val dateFormatFull = SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.getDefault())
    private val dateFormatShort = SimpleDateFormat("dd.MM HH:mm", Locale.getDefault())

    data class PressureRecord(
        val id: Int,
        val systolic: Int,
        val diastolic: Int,
        val pulse: Int,
        val mood: String,
        val note: String,
        val timeMillis: Long
    )

    private data class PressureStatus(
        val title: String,
        val color: Int
    )

    private val notificationPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) {
                Toast.makeText(this, "Уведомления разрешены", Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(this, "Уведомления запрещены", Toast.LENGTH_SHORT).show()
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        createNotificationChannel()
        requestNotificationPermissionIfNeeded()

        loadMeasurements()
        buildUi()
        refreshScreen()
    }

    override fun onPause() {
        super.onPause()
        saveMeasurements()
    }

    override fun onDestroy() {
        super.onDestroy()
        saveMeasurements()
    }

    private fun buildUi() {
        val scrollView = ScrollView(this).apply {
            setBackgroundColor(COLOR_BG)
            isFillViewport = true
        }

        root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(16), dp(16), dp(24))
        }

        scrollView.addView(
            root,
            ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        )

        setContentView(scrollView)

        addHeader()
        addInputCard()
        addResultCard()
        addGraphCard()
        addHistoryCard()
    }

    private fun addHeader() {
        val title = TextView(this).apply {
            text = "Дневник давления"
            setTextColor(COLOR_TEXT)
            textSize = 28f
            typeface = Typeface.DEFAULT_BOLD
        }

        val subtitle = TextView(this).apply {
            text = "Записи, график, история и напоминания измерить давление"
            setTextColor(COLOR_MUTED)
            textSize = 14f
            setPadding(0, dp(4), 0, 0)
        }

        val info = TextView(this).apply {
            text = "ЛР №3 · Медицинское приложение · Вариант 1"
            setTextColor(COLOR_BLUE_DARK)
            textSize = 13f
            setPadding(dp(12), dp(8), dp(12), dp(8))
            background = roundedBg(0xFFE3F2FD.toInt(), dp(100))
        }

        root.addView(title)
        root.addView(subtitle)
        root.addView(info, marginTop(dp(12)))
    }

    private fun addInputCard() {
        val card = cardContainer()

        val cardTitle = TextView(this).apply {
            text = "Новое измерение"
            setTextColor(COLOR_TEXT)
            textSize = 20f
            typeface = Typeface.DEFAULT_BOLD
        }

        val cardHint = TextView(this).apply {
            text = "Введите показатели тонометра. Дата и время сохраняются автоматически."
            setTextColor(COLOR_MUTED)
            textSize = 13f
            setPadding(0, dp(4), 0, dp(8))
        }

        inputSys = createNumberInput("Верхнее давление, мм рт. ст.")
        inputDia = createNumberInput("Нижнее давление, мм рт. ст.")
        inputPulse = createNumberInput("Пульс, уд/мин")

        inputNote = EditText(this).apply {
            hint = "Заметка: самочувствие, лекарства, стресс, кофе..."
            setTextColor(COLOR_TEXT)
            setHintTextColor(COLOR_MUTED)
            textSize = 15f
            minLines = 2
            maxLines = 4
            background = roundedStrokeBg(0xFFF8FBFD.toInt(), 0xFFD9E2EC.toInt(), dp(14))
            setPadding(dp(14), dp(10), dp(14), dp(10))
        }

        val moodTitle = TextView(this).apply {
            text = "Самочувствие"
            setTextColor(COLOR_TEXT)
            textSize = 15f
            typeface = Typeface.DEFAULT_BOLD
            setPadding(0, dp(10), 0, dp(6))
        }

        val moodRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
        }

        btnMoodGood = moodButton("Хорошо")
        btnMoodNormal = moodButton("Нормально")
        btnMoodBad = moodButton("Плохо")

        btnMoodGood.setOnClickListener { selectMood("Хорошо") }
        btnMoodNormal.setOnClickListener { selectMood("Нормально") }
        btnMoodBad.setOnClickListener { selectMood("Плохо") }

        moodRow.addView(btnMoodGood, weightParams())
        moodRow.addView(btnMoodNormal, weightParams(dp(8)))
        moodRow.addView(btnMoodBad, weightParams(dp(8)))

        val saveButton = mainButton("Сохранить измерение").apply {
            setOnClickListener { saveNewMeasurement() }
        }

        val reminderButton = outlineButton("Напоминание измерить давление").apply {
            setOnClickListener { showReminderTimeDialog() }
        }

        tvReminder = TextView(this).apply {
            setTextColor(COLOR_MUTED)
            textSize = 13f
            setPadding(0, dp(8), 0, 0)
        }

        selectMood("Нормально")

        card.addView(cardTitle)
        card.addView(cardHint)
        card.addView(inputSys, marginTop(dp(8)))
        card.addView(inputDia, marginTop(dp(8)))
        card.addView(inputPulse, marginTop(dp(8)))
        card.addView(moodTitle)
        card.addView(moodRow)
        card.addView(inputNote, marginTop(dp(10)))
        card.addView(saveButton, marginTop(dp(12)))
        card.addView(reminderButton, marginTop(dp(8)))
        card.addView(tvReminder)

        root.addView(card, marginTop(dp(16)))
    }

    private fun addResultCard() {
        val card = cardContainer()

        val title = TextView(this).apply {
            text = "Текущий анализ"
            setTextColor(COLOR_TEXT)
            textSize = 20f
            typeface = Typeface.DEFAULT_BOLD
        }

        tvLastResult = TextView(this).apply {
            setTextColor(COLOR_TEXT)
            textSize = 16f
            setPadding(0, dp(8), 0, 0)
        }

        tvAverage = TextView(this).apply {
            setTextColor(COLOR_MUTED)
            textSize = 14f
            setPadding(0, dp(8), 0, 0)
        }

        card.addView(title)
        card.addView(tvLastResult)
        card.addView(tvAverage)

        root.addView(card, marginTop(dp(14)))
    }

    private fun addGraphCard() {
        val card = cardContainer()

        val title = TextView(this).apply {
            text = "График давления"
            setTextColor(COLOR_TEXT)
            textSize = 20f
            typeface = Typeface.DEFAULT_BOLD
        }

        val hint = TextView(this).apply {
            text = "Синяя линия — верхнее давление, зелёная — нижнее."
            setTextColor(COLOR_MUTED)
            textSize = 13f
            setPadding(0, dp(4), 0, dp(8))
        }

        graphView = PressureGraphView(this).apply {
            setBackgroundColor(Color.TRANSPARENT)
        }

        card.addView(title)
        card.addView(hint)
        card.addView(
            graphView,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(230)
            ).apply {
                topMargin = dp(6)
            }
        )

        root.addView(card, marginTop(dp(14)))
    }

    private fun addHistoryCard() {
        val card = cardContainer()

        tvHistoryTitle = TextView(this).apply {
            text = "История измерений"
            setTextColor(COLOR_TEXT)
            textSize = 20f
            typeface = Typeface.DEFAULT_BOLD
        }

        val buttonsRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
        }

        val summaryButton = outlineButton("Сводка").apply {
            setOnClickListener { showSummaryDialog() }
        }

        val clearButton = dangerButton("Очистить").apply {
            setOnClickListener { confirmClearHistory() }
        }

        buttonsRow.addView(summaryButton, weightParams())
        buttonsRow.addView(clearButton, weightParams(dp(8)))

        historyContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }

        card.addView(tvHistoryTitle)
        card.addView(buttonsRow, marginTop(dp(10)))
        card.addView(historyContainer, marginTop(dp(8)))

        root.addView(card, marginTop(dp(14)))
    }

    private fun saveNewMeasurement() {
        hideKeyboard()

        val sys = inputSys.text.toString().trim().toIntOrNull()
        val dia = inputDia.text.toString().trim().toIntOrNull()
        val pulse = inputPulse.text.toString().trim().toIntOrNull()
        val note = inputNote.text.toString().trim()

        if (sys == null || dia == null || pulse == null) {
            Toast.makeText(this, "Заполни давление и пульс числами", Toast.LENGTH_LONG).show()
            return
        }

        if (sys !in 60..260) {
            Toast.makeText(this, "Верхнее давление должно быть от 60 до 260", Toast.LENGTH_LONG).show()
            return
        }

        if (dia !in 40..180) {
            Toast.makeText(this, "Нижнее давление должно быть от 40 до 180", Toast.LENGTH_LONG).show()
            return
        }

        if (pulse !in 35..220) {
            Toast.makeText(this, "Пульс должен быть от 35 до 220", Toast.LENGTH_LONG).show()
            return
        }

        if (dia >= sys) {
            Toast.makeText(this, "Нижнее давление не должно быть выше верхнего", Toast.LENGTH_LONG).show()
            return
        }

        val record = PressureRecord(
            id = nextId++,
            systolic = sys,
            diastolic = dia,
            pulse = pulse,
            mood = selectedMood,
            note = note,
            timeMillis = System.currentTimeMillis()
        )

        measurements.add(0, record)
        saveMeasurements()

        inputSys.setText("")
        inputDia.setText("")
        inputPulse.setText("")
        inputNote.setText("")
        selectMood("Нормально")

        refreshScreen()

        Toast.makeText(this, "Измерение сохранено", Toast.LENGTH_SHORT).show()
    }

    private fun refreshScreen() {
        updateReminderText()
        updateResultCard()
        updateGraph()
        updateHistory()
    }

    private fun updateReminderText() {
        val prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
        val enabled = prefs.getBoolean(KEY_REMINDER_ENABLED, false)

        if (!enabled) {
            tvReminder.text = "Напоминание не установлено."
            return
        }

        val hour = prefs.getInt(KEY_REMINDER_HOUR, 9)
        val minute = prefs.getInt(KEY_REMINDER_MINUTE, 0)

        tvReminder.text = String.format(
            Locale.getDefault(),
            "Напоминание включено: каждый день в %02d:%02d",
            hour,
            minute
        )
    }

    private fun updateResultCard() {
        if (measurements.isEmpty()) {
            tvLastResult.text = "Пока нет записей. Добавь первое измерение."
            tvAverage.text = "Средние значения появятся после сохранения данных."
            return
        }

        val last = measurements.first()
        val status = classifyPressure(last.systolic, last.diastolic)

        tvLastResult.text =
            "Последнее: ${last.systolic}/${last.diastolic}, пульс ${last.pulse}. ${status.title}"

        val avgSys = measurements.map { it.systolic }.average()
        val avgDia = measurements.map { it.diastolic }.average()
        val avgPulse = measurements.map { it.pulse }.average()

        tvAverage.text = String.format(
            Locale.getDefault(),
            "Среднее по дневнику: %.0f/%.0f, пульс %.0f. Всего записей: %d",
            avgSys,
            avgDia,
            avgPulse,
            measurements.size
        )
    }

    private fun updateGraph() {
        graphView.setRecords(measurements)
    }

    private fun updateHistory() {
        historyContainer.removeAllViews()

        tvHistoryTitle.text = "История измерений (${measurements.size})"

        if (measurements.isEmpty()) {
            val empty = TextView(this).apply {
                text = "История пустая."
                setTextColor(COLOR_MUTED)
                textSize = 14f
                setPadding(0, dp(8), 0, 0)
            }

            historyContainer.addView(empty)
            return
        }

        for (record in measurements) {
            historyContainer.addView(createHistoryItem(record), marginTop(dp(8)))
        }
    }

    private fun createHistoryItem(record: PressureRecord): View {
        val status = classifyPressure(record.systolic, record.diastolic)

        val item = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = roundedStrokeBg(0xFFF8FBFD.toInt(), 0xFFD9E2EC.toInt(), dp(16))
            setPadding(dp(12), dp(10), dp(12), dp(10))
        }

        val topRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val pressureText = TextView(this).apply {
            text = "${record.systolic}/${record.diastolic}"
            setTextColor(status.color)
            textSize = 24f
            typeface = Typeface.DEFAULT_BOLD
        }

        val dateText = TextView(this).apply {
            text = dateFormatFull.format(Date(record.timeMillis))
            setTextColor(COLOR_MUTED)
            textSize = 12f
            gravity = Gravity.END
        }

        topRow.addView(pressureText, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        topRow.addView(dateText, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))

        val details = TextView(this).apply {
            text = "Пульс: ${record.pulse} · Самочувствие: ${record.mood} · ${status.title}"
            setTextColor(COLOR_TEXT)
            textSize = 14f
            setPadding(0, dp(4), 0, 0)
        }

        val noteText = TextView(this).apply {
            text = if (record.note.isBlank()) "Заметка не указана" else record.note
            setTextColor(COLOR_MUTED)
            textSize = 13f
            setPadding(0, dp(4), 0, 0)
        }

        val deleteButton = outlineButton("Удалить запись").apply {
            setOnClickListener { confirmDeleteRecord(record) }
        }

        item.addView(topRow)
        item.addView(details)
        item.addView(noteText)
        item.addView(deleteButton, marginTop(dp(8)))

        return item
    }

    private fun classifyPressure(sys: Int, dia: Int): PressureStatus {
        return when {
            sys < 90 || dia < 60 -> PressureStatus("Низкое давление", COLOR_PURPLE)
            sys >= 180 || dia >= 120 -> PressureStatus("Кризовое значение", COLOR_RED)
            sys >= 140 || dia >= 90 -> PressureStatus("Высокое давление", COLOR_RED)
            sys >= 130 || dia >= 85 -> PressureStatus("Повышенное давление", COLOR_ORANGE)
            sys in 90..129 && dia in 60..84 -> PressureStatus("Норма", COLOR_GREEN)
            else -> PressureStatus("Требуется контроль", COLOR_ORANGE)
        }
    }

    private fun selectMood(mood: String) {
        selectedMood = mood

        styleMoodButton(btnMoodGood, mood == "Хорошо")
        styleMoodButton(btnMoodNormal, mood == "Нормально")
        styleMoodButton(btnMoodBad, mood == "Плохо")
    }

    private fun showReminderTimeDialog() {
        val now = Calendar.getInstance()

        TimePickerDialog(
            this,
            { _, hourOfDay, minute ->
                val prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE)

                prefs.edit()
                    .putBoolean(KEY_REMINDER_ENABLED, true)
                    .putInt(KEY_REMINDER_HOUR, hourOfDay)
                    .putInt(KEY_REMINDER_MINUTE, minute)
                    .apply()

                scheduleReminder(hourOfDay, minute)
                updateReminderText()

                Toast.makeText(
                    this,
                    String.format(Locale.getDefault(), "Напоминание установлено на %02d:%02d", hourOfDay, minute),
                    Toast.LENGTH_SHORT
                ).show()
            },
            now.get(Calendar.HOUR_OF_DAY),
            now.get(Calendar.MINUTE),
            true
        ).show()
    }

    private fun scheduleReminder(hour: Int, minute: Int) {
        val alarmManager = getSystemService(Context.ALARM_SERVICE) as AlarmManager

        val intent = Intent(this, ReminderReceiver::class.java).apply {
            action = ReminderReceiver.ACTION_PRESSURE_REMINDER
        }

        val pendingIntent = PendingIntent.getBroadcast(
            this,
            ReminderReceiver.REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val calendar = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)

            if (timeInMillis <= System.currentTimeMillis()) {
                add(Calendar.DAY_OF_YEAR, 1)
            }
        }

        alarmManager.setAndAllowWhileIdle(
            AlarmManager.RTC_WAKEUP,
            calendar.timeInMillis,
            pendingIntent
        )
    }

    private fun confirmDeleteRecord(record: PressureRecord) {
        AlertDialog.Builder(this)
            .setTitle("Удалить запись?")
            .setMessage("${record.systolic}/${record.diastolic}, ${dateFormatFull.format(Date(record.timeMillis))}")
            .setPositiveButton("Удалить") { _, _ ->
                measurements.remove(record)
                saveMeasurements()
                refreshScreen()
            }
            .setNegativeButton("Отмена", null)
            .show()
    }

    private fun confirmClearHistory() {
        if (measurements.isEmpty()) {
            Toast.makeText(this, "История уже пустая", Toast.LENGTH_SHORT).show()
            return
        }

        AlertDialog.Builder(this)
            .setTitle("Очистить историю?")
            .setMessage("Будут удалены все измерения давления.")
            .setPositiveButton("Очистить") { _, _ ->
                measurements.clear()
                saveMeasurements()
                refreshScreen()
            }
            .setNegativeButton("Отмена", null)
            .show()
    }

    private fun showSummaryDialog() {
        if (measurements.isEmpty()) {
            Toast.makeText(this, "Нет данных для сводки", Toast.LENGTH_SHORT).show()
            return
        }

        val avgSys = measurements.map { it.systolic }.average()
        val avgDia = measurements.map { it.diastolic }.average()
        val avgPulse = measurements.map { it.pulse }.average()
        val maxSys = measurements.maxOf { it.systolic }
        val minSys = measurements.minOf { it.systolic }
        val highCount = measurements.count { it.systolic >= 140 || it.diastolic >= 90 }

        val text = """
            Количество записей: ${measurements.size}
            
            Среднее давление: ${"%.0f".format(avgSys)}/${"%.0f".format(avgDia)}
            Средний пульс: ${"%.0f".format(avgPulse)}
            
            Максимальное верхнее: $maxSys
            Минимальное верхнее: $minSys
            
            Записей с высоким давлением: $highCount
        """.trimIndent()

        AlertDialog.Builder(this)
            .setTitle("Сводка по дневнику")
            .setMessage(text)
            .setPositiveButton("ОК", null)
            .show()
    }

    private fun saveMeasurements() {
        val array = JSONArray()

        for (record in measurements) {
            val obj = JSONObject()
            obj.put("id", record.id)
            obj.put("systolic", record.systolic)
            obj.put("diastolic", record.diastolic)
            obj.put("pulse", record.pulse)
            obj.put("mood", record.mood)
            obj.put("note", record.note)
            obj.put("timeMillis", record.timeMillis)
            array.put(obj)
        }

        getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
            .edit()
            .putString(KEY_MEASUREMENTS, array.toString())
            .putInt(KEY_NEXT_ID, nextId)
            .apply()
    }

    private fun loadMeasurements() {
        val prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE)

        nextId = prefs.getInt(KEY_NEXT_ID, 1)

        val json = prefs.getString(KEY_MEASUREMENTS, null) ?: return

        try {
            val array = JSONArray(json)
            measurements.clear()

            for (i in 0 until array.length()) {
                val obj = array.getJSONObject(i)

                measurements.add(
                    PressureRecord(
                        id = obj.getInt("id"),
                        systolic = obj.getInt("systolic"),
                        diastolic = obj.getInt("diastolic"),
                        pulse = obj.getInt("pulse"),
                        mood = obj.optString("mood", "Нормально"),
                        note = obj.optString("note", ""),
                        timeMillis = obj.getLong("timeMillis")
                    )
                )
            }

            measurements.sortByDescending { it.timeMillis }
        } catch (e: Exception) {
            prefs.edit().remove(KEY_MEASUREMENTS).apply()
            measurements.clear()
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Напоминания давления",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Уведомления о необходимости измерить давление"
            }

            val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            manager.createNotificationChannel(channel)
        }
    }

    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) ==
                    PackageManager.PERMISSION_GRANTED

            if (!granted) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    private fun cardContainer(): LinearLayout {
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = roundedBg(COLOR_CARD, dp(22))
            elevation = dp(2).toFloat()
            setPadding(dp(16), dp(16), dp(16), dp(16))
        }
    }

    private fun createNumberInput(hintText: String): EditText {
        return EditText(this).apply {
            hint = hintText
            inputType = InputType.TYPE_CLASS_NUMBER
            setTextColor(COLOR_TEXT)
            setHintTextColor(COLOR_MUTED)
            textSize = 16f
            setSingleLine(true)
            background = roundedStrokeBg(0xFFF8FBFD.toInt(), 0xFFD9E2EC.toInt(), dp(14))
            setPadding(dp(14), 0, dp(14), 0)
            minHeight = dp(52)
        }
    }

    private fun moodButton(textValue: String): Button {
        return Button(this).apply {
            text = textValue
            textSize = 13f
            isAllCaps = false
            setTextColor(COLOR_TEXT)
            background = roundedStrokeBg(0xFFF8FBFD.toInt(), 0xFFD9E2EC.toInt(), dp(14))
        }
    }

    private fun styleMoodButton(button: Button, selected: Boolean) {
        if (selected) {
            button.setTextColor(Color.WHITE)
            button.background = roundedBg(COLOR_BLUE, dp(14))
        } else {
            button.setTextColor(COLOR_TEXT)
            button.background = roundedStrokeBg(0xFFF8FBFD.toInt(), 0xFFD9E2EC.toInt(), dp(14))
        }
    }

    private fun mainButton(textValue: String): Button {
        return Button(this).apply {
            text = textValue
            textSize = 15f
            isAllCaps = false
            setTextColor(Color.WHITE)
            typeface = Typeface.DEFAULT_BOLD
            minHeight = dp(52)
            background = roundedBg(COLOR_BLUE, dp(16))
        }
    }

    private fun outlineButton(textValue: String): Button {
        return Button(this).apply {
            text = textValue
            textSize = 14f
            isAllCaps = false
            setTextColor(COLOR_BLUE_DARK)
            minHeight = dp(46)
            background = roundedStrokeBg(0xFFFFFFFF.toInt(), 0xFFB3D4FC.toInt(), dp(14))
        }
    }

    private fun dangerButton(textValue: String): Button {
        return Button(this).apply {
            text = textValue
            textSize = 14f
            isAllCaps = false
            setTextColor(Color.WHITE)
            minHeight = dp(46)
            background = roundedBg(COLOR_RED, dp(14))
        }
    }

    private fun roundedBg(color: Int, radius: Int): GradientDrawable {
        return GradientDrawable().apply {
            setColor(color)
            cornerRadius = radius.toFloat()
        }
    }

    private fun roundedStrokeBg(color: Int, strokeColor: Int, radius: Int): GradientDrawable {
        return GradientDrawable().apply {
            setColor(color)
            setStroke(dp(1), strokeColor)
            cornerRadius = radius.toFloat()
        }
    }

    private fun marginTop(top: Int): LinearLayout.LayoutParams {
        return LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply {
            topMargin = top
        }
    }

    private fun weightParams(startMargin: Int = 0): LinearLayout.LayoutParams {
        return LinearLayout.LayoutParams(
            0,
            ViewGroup.LayoutParams.WRAP_CONTENT,
            1f
        ).apply {
            if (startMargin > 0) {
                marginStart = startMargin
            }
        }
    }

    private fun dp(value: Int): Int {
        return (value * resources.displayMetrics.density).toInt()
    }

    private fun hideKeyboard() {
        val view = currentFocus ?: View(this)
        val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        imm.hideSoftInputFromWindow(view.windowToken, 0)
    }

    inner class PressureGraphView(context: Context) : View(context) {

        private var graphRecords: List<PressureRecord> = emptyList()

        private val axisPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFBCCCDC.toInt()
            strokeWidth = dp(1).toFloat()
        }

        private val sysPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_BLUE
            strokeWidth = dp(3).toFloat()
            style = Paint.Style.STROKE
        }

        private val diaPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_GREEN
            strokeWidth = dp(3).toFloat()
            style = Paint.Style.STROKE
        }

        private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_MUTED
            textSize = dp(11).toFloat()
        }

        private val pointSysPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_BLUE
            style = Paint.Style.FILL
        }

        private val pointDiaPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_GREEN
            style = Paint.Style.FILL
        }

        fun setRecords(records: List<PressureRecord>) {
            graphRecords = records.take(12).reversed()
            invalidate()
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)

            val w = width.toFloat()
            val h = height.toFloat()

            val left = dp(36).toFloat()
            val top = dp(16).toFloat()
            val right = w - dp(14)
            val bottom = h - dp(34)

            canvas.drawRoundRect(
                RectF(0f, 0f, w, h),
                dp(18).toFloat(),
                dp(18).toFloat(),
                Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = 0xFFF8FBFD.toInt()
                }
            )

            canvas.drawLine(left, top, left, bottom, axisPaint)
            canvas.drawLine(left, bottom, right, bottom, axisPaint)

            if (graphRecords.isEmpty()) {
                val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = COLOR_MUTED
                    textSize = dp(14).toFloat()
                    textAlign = Paint.Align.CENTER
                }

                canvas.drawText(
                    "График появится после добавления измерений",
                    w / 2f,
                    h / 2f,
                    p
                )
                return
            }

            val allValues = graphRecords.flatMap { listOf(it.systolic, it.diastolic) }
            val minValue = max(40, allValues.minOrNull()!! - 10)
            val maxValue = min(220, allValues.maxOrNull()!! + 10)

            val range = max(1, maxValue - minValue)

            fun yFor(value: Int): Float {
                val ratio = (value - minValue).toFloat() / range.toFloat()
                return bottom - ratio * (bottom - top)
            }

            fun xFor(index: Int): Float {
                if (graphRecords.size == 1) return (left + right) / 2f
                return left + index * ((right - left) / (graphRecords.size - 1))
            }

            for (i in 0..4) {
                val value = minValue + (range * i / 4)
                val y = yFor(value)

                canvas.drawLine(left, y, right, y, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = 0xFFE6EEF5.toInt()
                    strokeWidth = dp(1).toFloat()
                })

                canvas.drawText(value.toString(), dp(4).toFloat(), y + dp(4), textPaint)
            }

            for (i in 0 until graphRecords.size - 1) {
                val current = graphRecords[i]
                val next = graphRecords[i + 1]

                canvas.drawLine(
                    xFor(i),
                    yFor(current.systolic),
                    xFor(i + 1),
                    yFor(next.systolic),
                    sysPaint
                )

                canvas.drawLine(
                    xFor(i),
                    yFor(current.diastolic),
                    xFor(i + 1),
                    yFor(next.diastolic),
                    diaPaint
                )
            }

            for (i in graphRecords.indices) {
                val record = graphRecords[i]
                val x = xFor(i)

                canvas.drawCircle(x, yFor(record.systolic), dp(4).toFloat(), pointSysPaint)
                canvas.drawCircle(x, yFor(record.diastolic), dp(4).toFloat(), pointDiaPaint)

                if (i == 0 || i == graphRecords.lastIndex) {
                    canvas.drawText(
                        dateFormatShort.format(Date(record.timeMillis)),
                        x - dp(24),
                        bottom + dp(22),
                        textPaint
                    )
                }
            }
        }
    }
}