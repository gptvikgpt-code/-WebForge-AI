package com.vikgpt.currencyir

import android.app.Activity
import android.app.AlertDialog
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.hardware.ConsumerIrManager
import android.media.AudioRecord
import android.media.AudioFormat
import android.media.MediaRecorder
import android.content.pm.PackageManager
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.widget.*
import org.json.JSONArray
import org.json.JSONObject

class MainActivity : Activity() {
    private lateinit var ir: ConsumerIrManager
    private lateinit var status: TextView
    private var protocolIndex = 0
    private var frequencyHz = 38000
    private val scanHandler = Handler(Looper.getMainLooper())
    private var scanRunning = false
    private var scanProtocol = 0
    private var scanAddress = 0
    private var scanCommand = 0
    private var scanFrequencyIndex = 0
    private val scanFrequencies = intArrayOf(36000, 38000, 40000)
    private var scanDialog: AlertDialog? = null
    private var scanInfo: TextView? = null
    private var scanStartButton: Button? = null
    private var scanStopButton: Button? = null
    private var scanFoundButton: Button? = null
    private var lastCandidate = ""
    private var audioRecord: AudioRecord? = null
    @Volatile private var calibrationMode = false
    @Volatile private var calibrationCaptureRequested = false
    private val calibrationFrequencySamples = java.util.Collections.synchronizedList(mutableListOf<Double>())
    private var calibrationStatusView: TextView? = null
    private var calibrationListenButton: Button? = null
    private var calibrationCaptureButton: Button? = null
    private var calibrationStartPending = false
    @Volatile private var audioListening = false
    private var autoStartPending = false
    private var autoButton: Button? = null
    private var autoStopButton: Button? = null
    private var autoMode = false
    private val scanTick = object : Runnable { override fun run() { scanNext() } }
    private val protocols = listOf("NEC", "NEC Extended", "Samsung", "JVC", "Sony SIRC", "Philips RC5", "NEC2", "LG", "Sony SIRC-15", "Sony SIRC-20", "Panasonic / Kaseikyo", "Samsung 48-bit", "RC6")
    private val codes = mapOf("POWER" to 0x0C, "MENU" to 0x10, "DISPLAY" to 0x1C, "RETURN" to 0x0B,
        "OK" to 0x16, "MUTE" to 0x0D, "UP" to 0x18, "DOWN" to 0x19, "LEFT" to 0x1A, "RIGHT" to 0x1B,
        "1" to 1, "2" to 2, "3" to 3, "4" to 4, "5" to 5, "6" to 6, "7" to 7, "8" to 8, "9" to 9, "0" to 0)

    private val bg = Color.rgb(19, 23, 29)
    private val bodyColor = Color.rgb(39, 45, 54)
    private val white = Color.rgb(248, 249, 251)
    private val secondary = Color.rgb(173, 183, 195)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ir = getSystemService(Context.CONSUMER_IR_SERVICE) as ConsumerIrManager
        val prefs = getSharedPreferences("ir_settings", MODE_PRIVATE)
        protocolIndex = prefs.getInt("protocol", 0).coerceIn(0, protocols.lastIndex)
        frequencyHz = prefs.getInt("frequency", 38000).let { if (it in listOf(36000,38000,40000)) it else 38000 }
        buildRemote()
    }

    private fun rounded(color:Int, radius:Float, stroke:Int=Color.rgb(83,94,108)) =
        GradientDrawable().apply { setColor(color); cornerRadius=radius; setStroke(1,stroke) }

    private fun text(s:String, size:Float, color:Int=white, bold:Boolean=false) =
        TextView(this).apply {
            text=s; textSize=size; setTextColor(color); gravity=Gravity.CENTER
            includeFontPadding=false; if(bold) typeface=Typeface.DEFAULT_BOLD
        }

    private fun key(caption:String, command:String, kind:String="normal", height:Int=54):TextView =
        TextView(this).apply {
            text=caption; textSize=when(kind){"digit"->24f;"small"->13f;"power"->12f;else->15f}
            setTextColor(white); gravity=Gravity.CENTER; includeFontPadding=false
            typeface=Typeface.create("sans-serif-medium",Typeface.BOLD)
            background=rounded(when(kind) {
                "power" -> Color.rgb(167,52,48)
                "function" -> Color.rgb(39,91,117)
                "digit" -> Color.rgb(70,79,91)
                "nav" -> Color.rgb(55,67,82)
                else -> Color.rgb(57,66,78)
            }, if(kind=="digit") 34f else 13f)
            isClickable=true; isFocusable=true
            setOnClickListener { transmit(command) }
        }

    private fun row(parent:LinearLayout, items:List<Triple<String,String,String>>, h:Int) {
        val line=LinearLayout(this).apply { orientation=LinearLayout.HORIZONTAL; gravity=Gravity.CENTER }
        items.forEach { (caption,command,kind) ->
            line.addView(key(caption,command,kind,h),LinearLayout.LayoutParams(0,-1,1f).apply { setMargins(4,3,4,3) })
        }
        parent.addView(line,LinearLayout.LayoutParams(-1,0,1f))
    }

    private fun heading(parent:LinearLayout, value:String) {
        parent.addView(text(value,12f,secondary,true),LinearLayout.LayoutParams(-1,0,0.52f))
    }

    private fun buildRemote() {
        val root=LinearLayout(this).apply { orientation=LinearLayout.VERTICAL; setPadding(8,6,8,8); setBackgroundColor(bg) }
        val header=LinearLayout(this).apply {
            orientation=LinearLayout.VERTICAL; gravity=Gravity.CENTER
            background=rounded(Color.rgb(13,17,22),17f); setPadding(10,8,10,8)
        }
        header.addView(text("CURRENCY BOARD",10f,secondary,true))
        header.addView(text("ПУЛЬТ УПРАВЛЕНИЯ",17f,white,true))
        status=text(if(ir.hasIrEmitter()) "● ИК-передатчик телефона обнаружен" else "● ИК-передатчик не обнаружен",11f,Color.rgb(120,210,157))
        header.addView(status)
        root.addView(header,LinearLayout.LayoutParams(-1,68).apply { bottomMargin=6 })

        val shell=LinearLayout(this).apply {
            orientation=LinearLayout.VERTICAL; background=rounded(bodyColor,26f,Color.rgb(73,82,94))
            setPadding(8,6,8,8)
        }
        heading(shell,"УПРАВЛЕНИЕ")
        row(shell,listOf(Triple("ПИТАНИЕ","POWER","power"),Triple("MENU","MENU","function"),Triple("DISPLAY","DISPLAY","function")),58)
        row(shell,listOf(Triple("RETURN","RETURN","small"),Triple("MUTE","MUTE","small"),Triple("ВВОД","OK","small")),48)

        heading(shell,"ЦИФРОВАЯ КЛАВИАТУРА")
        row(shell,listOf(Triple("1","1","digit"),Triple("2","2","digit"),Triple("3","3","digit")),58)
        row(shell,listOf(Triple("4","4","digit"),Triple("5","5","digit"),Triple("6","6","digit")),58)
        row(shell,listOf(Triple("7","7","digit"),Triple("8","8","digit"),Triple("9","9","digit")),58)
        row(shell,listOf(Triple("−/−−","RETURN","small"),Triple("0","0","digit"),Triple("C","RETURN","small")),52)

        heading(shell,"НАВИГАЦИЯ")
        row(shell,listOf(Triple("▲","UP","nav")),46)
        row(shell,listOf(Triple("◀","LEFT","nav"),Triple("OK","OK","function"),Triple("▶","RIGHT","nav")),50)
        row(shell,listOf(Triple("▼","DOWN","nav")),46)

        root.addView(shell,LinearLayout.LayoutParams(-1,0,1f))
        val bottom=LinearLayout(this).apply { orientation=LinearLayout.HORIZONTAL; gravity=Gravity.CENTER_VERTICAL }
        val scan=TextView(this).apply {
            text="⌕ ПОИСК КОМАНД"; textSize=12f; setTextColor(white); gravity=Gravity.CENTER
            background=rounded(Color.rgb(39,91,117),14f); setPadding(6,10,6,10)
            setOnClickListener { showScanner() }
        }
        val settings=TextView(this).apply {
            text="⚙ НАСТРОЙКИ"; textSize=12f; setTextColor(white); gravity=Gravity.CENTER
            background=rounded(Color.rgb(52,61,73),14f); setPadding(6,10,6,10)
            setOnClickListener { showSignalSettings() }
        }
        bottom.addView(scan,LinearLayout.LayoutParams(0,48,1f).apply { setMargins(2,4,3,2) })
        bottom.addView(settings,LinearLayout.LayoutParams(0,48,1f).apply { setMargins(3,4,2,2) })
        root.addView(bottom)
        root.addView(text("Профиль сигнала экспериментальный • команды табло не подтверждены",10f,Color.rgb(237,181,110)),LinearLayout.LayoutParams(-1,34))
        setContentView(root)
    }

    private var manualProtocol = 0
    private var manualAddress = 0
    private var manualCommand = 0
    private var manualFrequencyIndex = 0
    private var manualSignalNumber = 0
    private var manualLastCandidate = ""
    private var manualInfo: TextView? = null
    private var manualSavedInfo: TextView? = null
    private var sentCodesView: TextView? = null
    private var scanCurrentSignalView: TextView? = null
    private var sentCodesScroll: ScrollView? = null
    private val sentCodeLog = ArrayList<String>()
    private var sentCodeCounter = 0
    private var lastCandidateNumber = 0
    private var lastCandidateProtocol = 0
    private var lastCandidateAddress = 0
    private var lastCandidateCommand = 0
    private var lastCandidateFrequency = 38000

    private fun showScanner() {
        if (!ir.hasIrEmitter()) {
            status.text = "На телефоне не найден ИК-передатчик"
            return
        }
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(20, 8, 20, 12)
            setBackgroundColor(bg)
        }
        panel.addView(text("АВТОПОДБОР ИК-КОДОВ", 18f, white, true))
        panel.addView(text("Нажимай «ПОДАТЬ СИГНАЛ». После каждого нажатия табло проверяй визуально и на слух. Если сигнал подходит — нажми «СОХРАНИТЬ». Сигналы телефон сам распознать не может.", 13f, secondary))
        sentCodeLog.clear()
        sentCodeCounter = 0
        lastCandidateNumber = 0
        manualInfo = text("Готов к отправке. Первый сигнал ещё не передан.", 14f, white, true)
        panel.addView(manualInfo)
        val send = Button(this).apply { text = "ПОДАТЬ СИГНАЛ" }
        val save = Button(this).apply { text = "СОХРАНИТЬ КОД"; isEnabled = false }
        val nextRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        nextRow.addView(send, LinearLayout.LayoutParams(0, -2, 1f))
        nextRow.addView(save, LinearLayout.LayoutParams(0, -2, 1f))
        panel.addView(nextRow)
        val autoRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val autoStart = Button(this).apply { text = "▶ АВТОПОДБОР" }
        val autoStop = Button(this).apply { text = "■ СТОП"; isEnabled = false }
        autoButton = autoStart
        autoStopButton = autoStop
        autoRow.addView(autoStart, LinearLayout.LayoutParams(0, -2, 1f))
        autoRow.addView(autoStop, LinearLayout.LayoutParams(0, -2, 1f))
        panel.addView(autoRow)
        panel.addView(text("Автоподбор слушает микрофон. При звуковом сигнале табло остановит перебор и сохранит последний отправленный код.", 12f, secondary))
        val calibrate = Button(this).apply { text = "🎧 КАЛИБРОВКА ПИСКА ТАБЛО" }
        panel.addView(calibrate)
        calibrate.setOnClickListener { showBeepCalibration() }
        scanCurrentSignalView = text("ОЖИДАНИЕ ПЕРВОГО СИГНАЛА", 16f, Color.rgb(255, 213, 92), true)
        scanCurrentSignalView?.setPadding(12, 14, 12, 14)
        scanCurrentSignalView?.background = rounded(Color.rgb(28, 38, 48), 14f, Color.rgb(255, 193, 7))
        panel.addView(scanCurrentSignalView, LinearLayout.LayoutParams(-1, -2).apply { topMargin = 10; bottomMargin = 10 })
        panel.addView(text("ЖУРНАЛ ОТПРАВЛЕННЫХ СИГНАЛОВ", 13f, secondary, true))
        sentCodesView = text("Пока сигналы не отправлялись.", 12f, white)
        sentCodesView?.gravity = Gravity.START or Gravity.TOP
        sentCodesView?.setPadding(12, 12, 12, 12)
        sentCodesView?.setBackgroundColor(bodyColor)
        sentCodesScroll = ScrollView(this).apply {
            isFillViewport = true
            setBackgroundColor(bodyColor)
            addView(sentCodesView)
        }
        panel.addView(sentCodesScroll, LinearLayout.LayoutParams(-1, 230))
        val savedTitle = text("СОХРАНЁННЫЕ КОДЫ", 13f, secondary, true)
        panel.addView(savedTitle)
        manualSavedInfo = text(savedCodesText(), 12f, white)
        panel.addView(manualSavedInfo)
        val dialog = AlertDialog.Builder(this).setTitle("Ручной перебор ИК-сигналов")
            .setView(panel).setNegativeButton("Закрыть", null).create()
        send.setOnClickListener {
            try {
                frequencyHz = scanFrequencies[manualFrequencyIndex]
                sendFrame(manualProtocol, manualAddress, manualCommand)
                manualSignalNumber++
                manualLastCandidate = "№$manualSignalNumber • ${protocols[manualProtocol]} • адрес $manualAddress • команда $manualCommand • ${frequencyHz / 1000} кГц"
                lastCandidate = manualLastCandidate
                lastCandidateProtocol = manualProtocol
                lastCandidateAddress = manualAddress
                lastCandidateCommand = manualCommand
                lastCandidateFrequency = frequencyHz
                lastCandidateNumber = appendSentCode(manualLastCandidate)
                manualInfo?.text = "ОТПРАВЛЕН СИГНАЛ\n$manualLastCandidate\n\nЕсли табло подало звук или изменилось — сохрани этот код."
                save.isEnabled = true
                status.text = "Отправлен: $manualLastCandidate"
                advanceManualCandidate()
            } catch (e: Exception) {
                manualInfo?.text = "Ошибка передачи: ${e.message}"
                status.text = "Ошибка ИК-передачи: ${e.message}"
            }
        }
        autoStart.setOnClickListener {
            if (checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                autoStartPending = true
                requestPermissions(arrayOf(android.Manifest.permission.RECORD_AUDIO), 741)
            } else startAutoScan()
        }
        autoStop.setOnClickListener {
            stopScan(); stopAudioListener(); autoMode = false
            autoStart.isEnabled = true; autoStop.isEnabled = false
            manualInfo?.text = "Автоподбор остановлен вручную. Последний сигнал: $lastCandidate"
        }
        save.setOnClickListener {
            if (manualLastCandidate.isBlank()) return@setOnClickListener
            val prefs = getSharedPreferences("ir_scan", MODE_PRIVATE)
            val array = try { JSONArray(prefs.getString("saved_codes", "[]") ?: "[]") } catch (_: Exception) { JSONArray() }
            val item = JSONObject().put("number", array.length() + 1).put("candidate", manualLastCandidate)
                .put("protocol", manualProtocol).put("address", manualAddress).put("command", manualCommand)
                .put("frequency", frequencyHz)
            array.put(item)
            prefs.edit().putString("saved_codes", array.toString()).putString("last_candidate", manualLastCandidate).apply()
            markLastSentCodeAsFound()
            manualSavedInfo?.text = savedCodesText()
            manualInfo?.text = "СОХРАНЕНО: КОД №${array.length()}\n$manualLastCandidate"
            status.text = "Сохранён код №${array.length()}"
        }
        dialog.setOnDismissListener { stopScan(); stopAudioListener(); autoMode = false; manualInfo = null; manualSavedInfo = null }
        dialog.show()
    }


    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 741 && autoStartPending) {
            autoStartPending = false
            if (grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) startAutoScan()
            else manualInfo?.text = "Для автостопа по писку нужен доступ к микрофону."
        }
        if (requestCode == 742 && calibrationStartPending) {
            calibrationStartPending = false
            if (grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) beginBeepCalibrationListening()
            else calibrationStatusView?.text = "Для калибровки нужен доступ к микрофону."
        }
    }

    private fun showBeepCalibration() {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(20, 12, 20, 12); setBackgroundColor(bg) }
        box.addView(text("ОБУЧЕНИЕ НА ЗВУКЕ ТАБЛО", 17f, white, true))
        box.addView(text("1. Нажми «СЛУШАТЬ». 2. Перезапусти табло кнопкой RESET или вызови его писк. 3. Пока табло пищит, нажми «ЗАПОМНИТЬ ПИСК». Приложение измерит характерную частоту звука.", 13f, secondary))
        calibrationStatusView = text("Калибровка ещё не запущена.", 14f, white, true)
        calibrationStatusView?.setPadding(0, 14, 0, 14)
        box.addView(calibrationStatusView)
        calibrationListenButton = Button(this).apply { text = "▶ СЛУШАТЬ" }
        calibrationCaptureButton = Button(this).apply { text = "● ЗАПОМНИТЬ ПИСК"; isEnabled = false }
        box.addView(calibrationListenButton); box.addView(calibrationCaptureButton)
        val existing = getSharedPreferences("ir_scan", MODE_PRIVATE).getFloat("board_tone_hz", 0f)
        box.addView(text(if (existing > 0f) "Сохранённый образец: ${existing.toInt()} Гц" else "Сохранённого образца пока нет.", 12f, secondary))
        val dialog = AlertDialog.Builder(this).setTitle("Калибровка звука").setView(box).setNegativeButton("Закрыть", null).create()
        calibrationListenButton?.setOnClickListener {
            if (checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) { calibrationStartPending = true; requestPermissions(arrayOf(android.Manifest.permission.RECORD_AUDIO), 742) }
            else beginBeepCalibrationListening()
        }
        calibrationCaptureButton?.setOnClickListener {
            calibrationFrequencySamples.clear(); calibrationCaptureRequested = true
            calibrationCaptureButton?.isEnabled = false
            calibrationStatusView?.text = "СЛУШАЮ ПИСК… Держи табло рядом с телефоном."
        }
        dialog.setOnDismissListener { calibrationMode = false; calibrationCaptureRequested = false; stopAudioListener(); calibrationStatusView = null; calibrationListenButton = null; calibrationCaptureButton = null }
        dialog.show()
    }

    private fun beginBeepCalibrationListening() {
        stopAudioListener(); calibrationMode = true; calibrationCaptureRequested = false; calibrationFrequencySamples.clear()
        if (startAudioListener()) { calibrationStatusView?.text = "Микрофон слушает. Вызови писк табло и нажми «ЗАПОМНИТЬ ПИСК» во время звука."; calibrationListenButton?.isEnabled = false; calibrationCaptureButton?.isEnabled = true }
        else { calibrationMode = false; calibrationStatusView?.text = "Не удалось включить микрофон." }
    }

    private fun startAutoScan() {
        if (!ir.hasIrEmitter()) { manualInfo?.text = "ИК-передатчик не найден."; return }
        if (!startAudioListener()) { manualInfo?.text = "Не удалось включить микрофон."; return }
        val prefs = getSharedPreferences("ir_scan", MODE_PRIVATE)
        scanProtocol = prefs.getInt("auto_protocol", 0).coerceIn(0, protocols.lastIndex)
        scanAddress = prefs.getInt("auto_address", 0).coerceIn(0, 255)
        scanCommand = prefs.getInt("auto_command", 0).coerceIn(0, 255)
        scanFrequencyIndex = prefs.getInt("auto_frequency", 0).coerceIn(0, scanFrequencies.lastIndex)
        autoMode = true; scanRunning = true
        autoButton?.isEnabled = false; autoStopButton?.isEnabled = true
        manualInfo?.text = "АВТОПОДБОР ЗАПУЩЕН\nПродолжаю с сохранённой позиции. Ожидаю писк табло…"
        scanNext()
    }

    private fun startAudioListener(): Boolean {
        return try {
            val rate = 16000
            val min = AudioRecord.getMinBufferSize(rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
            if (min <= 0) return false
            val recorder = AudioRecord(MediaRecorder.AudioSource.MIC, rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, maxOf(min, 4096))
            if (recorder.state != AudioRecord.STATE_INITIALIZED) { recorder.release(); return false }
            audioRecord = recorder
            audioListening = true
            recorder.startRecording()
            Thread {
                // Detect a sustained narrow-band tone, not merely a loud sound.
                // A beep must be loud enough, spectrally concentrated, and keep
                // approximately the same dominant frequency for several windows.
                val buffer = ShortArray(512) // 32 ms at 16 kHz
                var noiseFloor = 350.0
                var stableToneWindows = 0
                var previousToneHz = 0.0
                var warmupWindows = 0
                while (audioListening) {
                    val n = try { recorder.read(buffer, 0, buffer.size) } catch (_: Exception) { -1 }
                    if (n <= 0) continue
                    var sumSquares = 0.0
                    var peak = 0
                    for (i in 0 until n) {
                        val v = buffer[i].toInt()
                        val av = kotlin.math.abs(v)
                        if (av > peak) peak = av
                        sumSquares += v.toDouble() * v.toDouble()
                    }
                    val rms = kotlin.math.sqrt(sumSquares / n)
                    warmupWindows++
                    if (warmupWindows <= 10) {
                        noiseFloor = noiseFloor * 0.75 + rms * 0.25
                        continue
                    }

                    // Goertzel scan over audible beep frequencies. Speech and impacts
                    // usually do not hold one narrow dominant tone consistently.
                    var bestHz = 0.0
                    var bestPower = 0.0
                    val frequencies = 500..4000 step 125
                    for (hz in frequencies) {
                        val coeff = 2.0 * kotlin.math.cos(2.0 * Math.PI * hz / rate)
                        var q0: Double
                        var q1 = 0.0
                        var q2 = 0.0
                        for (i in 0 until n) {
                            q0 = coeff * q1 - q2 + buffer[i].toDouble()
                            q2 = q1
                            q1 = q0
                        }
                        val power = q1 * q1 + q2 * q2 - coeff * q1 * q2
                        if (power > bestPower) {
                            bestPower = power
                            bestHz = hz.toDouble()
                        }
                    }
                    val concentration = if (sumSquares > 0.0) bestPower / (n * sumSquares) else 0.0
                    val loudEnough = rms >= maxOf(900.0, noiseFloor * 2.2) && peak >= 1800
                    val toneLike = concentration >= 0.035
                    val stableFrequency = previousToneHz > 0.0 && kotlin.math.abs(bestHz - previousToneHz) <= 250.0

                    if (calibrationMode && calibrationCaptureRequested && loudEnough && toneLike) {
                        var learnedHz = 0.0
                        synchronized(calibrationFrequencySamples) {
                            calibrationFrequencySamples.add(bestHz)
                            if (calibrationFrequencySamples.size >= 4) {
                                val sorted = calibrationFrequencySamples.sorted()
                                learnedHz = sorted[sorted.size / 2]
                                calibrationCaptureRequested = false
                            }
                        }
                        if (learnedHz > 0.0) {
                            getSharedPreferences("ir_scan", MODE_PRIVATE).edit().putFloat("board_tone_hz", learnedHz.toFloat()).apply()
                            runOnUiThread { calibrationStatusView?.text = "✓ ОБРАЗЕЦ СОХРАНЁН: ${learnedHz.toInt()} Гц. Автоподбор будет искать звук около этой частоты."; calibrationCaptureButton?.isEnabled = true }
                        }
                    }
                    if (calibrationMode) {
                        if (!loudEnough) noiseFloor = noiseFloor * 0.97 + rms * 0.03
                        continue
                    }
                    val calibratedHz = getSharedPreferences("ir_scan", MODE_PRIVATE).getFloat("board_tone_hz", 0f).toDouble()
                    val matchesLearnedTone = calibratedHz <= 0.0 || kotlin.math.abs(bestHz - calibratedHz) <= 250.0

                    if (loudEnough && toneLike && matchesLearnedTone && (stableFrequency || stableToneWindows == 0)) {
                        stableToneWindows++
                        previousToneHz = bestHz
                    } else {
                        stableToneWindows = 0
                        previousToneHz = if (loudEnough && toneLike) bestHz else 0.0
                        if (!loudEnough) noiseFloor = noiseFloor * 0.97 + rms * 0.03
                    }

                    // Four consecutive 32 ms tonal windows (~128 ms) reduce false stops.
                    if (stableToneWindows >= 4 && audioListening) {
                        audioListening = false
                        runOnUiThread { onBoardBeepDetected() }
                        break
                    }
                }
            }.apply { name = "BoardToneDetector"; isDaemon = true; start() }
            true
        } catch (_: Exception) { stopAudioListener(); false }
    }

    private fun stopAudioListener() {
        audioListening = false
        try { audioRecord?.stop() } catch (_: Exception) {}
        try { audioRecord?.release() } catch (_: Exception) {}
        audioRecord = null
    }

    private fun onBoardBeepDetected() {
        if (!autoMode || !scanRunning) return
        stopScan(); stopAudioListener(); autoMode = false
        val prefs = getSharedPreferences("ir_scan", MODE_PRIVATE)
        val arr = try { JSONArray(prefs.getString("saved_codes", "[]") ?: "[]") } catch (_: Exception) { JSONArray() }
        val num = arr.length() + 1
        arr.put(JSONObject().put("number", num).put("candidate", lastCandidate).put("protocol", lastCandidateProtocol).put("address", lastCandidateAddress).put("command", lastCandidateCommand).put("frequency", lastCandidateFrequency))
        markLastSentCodeAsFound()
        prefs.edit().putString("saved_codes", arr.toString()).putString("last_candidate", lastCandidate).apply()
        manualSavedInfo?.text = savedCodesText()
        scanCurrentSignalView?.text = "✓ ТАБЛО ПОДАЛО ЗВУК\nНАЙДЕН И СОХРАНЁН КОД №$num\n$lastCandidate"
        scanCurrentSignalView?.setTextColor(Color.rgb(125, 235, 155))
        manualInfo?.text = "ПИСК ОБНАРУЖЕН!\nПеребор остановлен.\nСОХРАНЁН КОД №$num\n$lastCandidate"
        status.text = "Писк табло: сохранён код №$num"
        autoButton?.isEnabled = true; autoStopButton?.isEnabled = false
    }

    private fun advanceManualCandidate() {
        manualCommand++
        if (manualCommand >= 256) {
            manualCommand = 0
            manualAddress++
            if (manualAddress >= 32) {
                manualAddress = 0
                manualFrequencyIndex++
                if (manualFrequencyIndex >= scanFrequencies.size) {
                    manualFrequencyIndex = 0
                    manualProtocol++
                    if (manualProtocol >= protocols.size) manualProtocol = 0
                }
            }
        }
    }

    private fun appendSentCode(candidate: String): Int {
        sentCodeCounter++
        sentCodeLog.add(0, "№$sentCodeCounter  •  $candidate")
        while (sentCodeLog.size > 80) sentCodeLog.removeAt(sentCodeLog.lastIndex)
        sentCodesView?.text = sentCodeLog.joinToString("\n")
        sentCodesScroll?.post { sentCodesScroll?.fullScroll(ScrollView.FOCUS_UP) }
        return sentCodeCounter
    }

    private fun markLastSentCodeAsFound() {
        if (lastCandidateNumber <= 0) return
        val index = sentCodeLog.indexOfFirst { it.startsWith("№$lastCandidateNumber ") }
        if (index >= 0 && !sentCodeLog[index].contains("✓ ПОДОШЁЛ")) {
            sentCodeLog[index] += "   ✓ ПОДОШЁЛ — СОХРАНЁН"
            sentCodesView?.text = sentCodeLog.joinToString("\n")
        }
    }

    private fun savedCodesText(): String {
        val prefs = getSharedPreferences("ir_scan", MODE_PRIVATE)
        val array = try { JSONArray(prefs.getString("saved_codes", "[]") ?: "[]") } catch (_: Exception) { JSONArray() }
        if (array.length() == 0) return "Пока нет сохранённых кодов."
        return (0 until array.length()).joinToString("\n") { i ->
            val item = array.optJSONObject(i)
            "Код №${item?.optInt("number", i + 1)} — ${item?.optString("candidate", "")}"
        }
    }

    private fun stopScan() {
        scanRunning = false
        scanHandler.removeCallbacks(scanTick)
    }


    private fun scanNext() {
        if (!scanRunning) return
        if (scanProtocol >= protocols.size) {
            stopScan(); stopAudioListener(); autoMode = false
            scanInfo?.text = "Перебор завершён. Реакция не обнаружена."
            scanStartButton?.isEnabled = true; scanStopButton?.isEnabled = false; scanFoundButton?.isEnabled = false
            autoButton?.isEnabled = true; autoStopButton?.isEnabled = false
            manualInfo?.text = "Перебор профилей завершён без обнаружения писка."
            status.text = "Поиск завершён"; return
        }
        try {
            frequencyHz = scanFrequencies[scanFrequencyIndex]
            sendFrame(scanProtocol, scanAddress, scanCommand)
            lastCandidate = "${protocols[scanProtocol]} • адрес $scanAddress • команда $scanCommand • ${frequencyHz / 1000} кГц"
            lastCandidateProtocol = scanProtocol
            lastCandidateAddress = scanAddress
            lastCandidateCommand = scanCommand
            lastCandidateFrequency = frequencyHz
            lastCandidateNumber = appendSentCode(lastCandidate)
            scanInfo?.text = "Передано: $lastCandidate\nПрофиль ${scanProtocol + 1}/${protocols.size}"
            scanCurrentSignalView?.text = "СЕЙЧАС ОТПРАВЛЕН СИГНАЛ №$lastCandidateNumber\n$lastCandidate"
            if (autoMode) manualInfo?.text = "АВТОПОДБОР РАБОТАЕТ…\n$lastCandidate\nЖду звуковую реакцию табло."
            status.text = "Поиск: $lastCandidate"
        } catch (e: Exception) {
            stopScan(); stopAudioListener(); autoMode = false
            scanInfo?.text = "Ошибка передачи: ${e.message}"
            autoButton?.isEnabled = true; autoStopButton?.isEnabled = false
            status.text = "Ошибка ИК-передачи: ${e.message}"; return
        }
        scanCommand++
        if (scanCommand >= 256) {
            scanCommand = 0; scanAddress++
            if (scanAddress >= 256) {
                scanAddress = 0; scanFrequencyIndex++
                if (scanFrequencyIndex >= scanFrequencies.size) { scanFrequencyIndex = 0; scanProtocol++ }
            }
        }
        getSharedPreferences("ir_scan", MODE_PRIVATE).edit()
            .putInt("auto_protocol", scanProtocol).putInt("auto_address", scanAddress)
            .putInt("auto_command", scanCommand).putInt("auto_frequency", scanFrequencyIndex).apply()
        scanHandler.postDelayed(scanTick, 900)
    }

    private fun sendFrame(protocol: Int, address: Int, command: Int) {
        val data = when (protocols[protocol]) {
            "NEC" -> nec(address, command, false)
            "NEC Extended" -> nec(address, command, true)
            "Samsung" -> nec(address, command, false, 4500, 4500)
            "JVC" -> jvc(address, command)
            "Sony SIRC" -> sony(address, command, 12)
            "NEC2" -> nec(address, command, false)
            "LG" -> lg(address, command)
            "Sony SIRC-15" -> sony(address, command, 15)
            "Sony SIRC-20" -> sony(address, command, 20)
            "Panasonic / Kaseikyo" -> panasonic(address, command)
            "Samsung 48-bit" -> samsung48(address, command)
            "RC6" -> rc6(address, command)
            else -> rc5(address, command)
        }
        ir.transmit(frequencyHz, data)
    }

    override fun onDestroy() {
        stopScan()
        calibrationMode = false
        calibrationCaptureRequested = false
        stopAudioListener()
        super.onDestroy()
    }

    private fun showSignalSettings() {
        val layout=LinearLayout(this).apply { orientation=LinearLayout.VERTICAL; setPadding(22,8,22,4) }
        layout.addView(text("Протокол ИК",14f,white,true))
        val p=Spinner(this).apply { adapter=ArrayAdapter(this@MainActivity,android.R.layout.simple_spinner_dropdown_item,protocols); setSelection(protocolIndex) }
        layout.addView(p)
        layout.addView(text("Несущая частота",14f,white,true))
        val f=Spinner(this).apply { adapter=ArrayAdapter(this@MainActivity,android.R.layout.simple_spinner_dropdown_item,listOf("38 кГц","36 кГц","40 кГц")); setSelection(when(frequencyHz){36000->1;40000->2;else->0}) }
        layout.addView(f)
        AlertDialog.Builder(this).setTitle("Настройки сигнала").setView(layout)
            .setPositiveButton("Сохранить") { _,_ ->
                protocolIndex=p.selectedItemPosition
                frequencyHz=when(f.selectedItemPosition){1->36000;2->40000;else->38000}
                getSharedPreferences("ir_settings", MODE_PRIVATE).edit().putInt("protocol",protocolIndex).putInt("frequency",frequencyHz).apply()
                status.text="Настройки: ${protocols[protocolIndex]}, ${frequencyHz/1000} кГц"
            }.setNegativeButton("Отмена",null).show()
    }

    private fun transmit(key:String) {
        if(!ir.hasIrEmitter()){status.text="На телефоне не найден ИК-передатчик";return}
        val command=codes[key] ?: return
        try {
            val data=when(protocols[protocolIndex]) {
                "NEC" -> nec(0,command,false)
                "NEC Extended" -> nec(0,command,true)
                "Samsung" -> nec(7,command,false,4500,4500)
                "JVC" -> jvc(0xC0,command)
                "Sony SIRC" -> sony(1,command,12)
                "NEC2" -> nec(0,command,false)
                "LG" -> lg(0,command)
                "Sony SIRC-15" -> sony(1,command,15)
                "Sony SIRC-20" -> sony(1,command,20)
                "Panasonic / Kaseikyo" -> panasonic(0,command)
                "Samsung 48-bit" -> samsung48(0,command)
                "RC6" -> rc6(0,command)
                else -> rc5(0,command)
            }
            ir.transmit(frequencyHz,data)
            status.text="Сигнал отправлен • ${protocols[protocolIndex]} • ${frequencyHz/1000} кГц"
        } catch(e:Exception) { status.text="Ошибка ИК-передачи: ${e.message}" }
    }

    private fun nec(a:Int,c:Int,ext:Boolean,mark:Int=9000,space:Int=4500):IntArray {
        val bytes=if(ext) intArrayOf(a and 255,(a shr 8) and 255,c and 255,c.inv() and 255)
                  else intArrayOf(a and 255,a.inv() and 255,c and 255,c.inv() and 255)
        val out=ArrayList<Int>();out.add(mark);out.add(space)
        for(b in bytes)for(i in 0..7){out.add(560);out.add(if(((b shr i) and 1)==1)1690 else 560)}
        out.add(560);return out.toIntArray()
    }
    private fun jvc(a:Int,c:Int):IntArray {
        val frame=(a and 255) or ((c and 255) shl 8);val out=ArrayList<Int>()
        out.add(8400);out.add(4200)
        for(i in 0..15){out.add(525);out.add(if(((frame shr i) and 1)==1)1575 else 525)}
        out.add(525);return out.toIntArray()
    }
    private fun sony(device:Int,cmd:Int,bits:Int=12):IntArray {
        val frame=(cmd and ((1 shl minOf(bits,7))-1)) or ((device and 31) shl 7)
        val out=ArrayList<Int>();out.add(2400);out.add(600)
        for(i in 0 until bits){out.add(if(((frame shr i) and 1)==1)1200 else 600);out.add(600)}
        return out.toIntArray()
    }
    private fun lg(address:Int,command:Int):IntArray {
        val bytes=intArrayOf(address and 255,address.inv() and 255,command and 255,command.inv() and 255)
        val out=ArrayList<Int>();out.add(8000);out.add(4000)
        for(b in bytes) for(i in 0..7){out.add(560);out.add(if(((b shr i) and 1)==1)1690 else 560)}
        out.add(560); return out.toIntArray()
    }
    private fun panasonic(address:Int,command:Int):IntArray {
        val manufacturer=0x4004
        val frame=(manufacturer.toLong() shl 32) or ((address.toLong() and 0xFFFF) shl 16) or (command.toLong() and 0xFFFF)
        val out=ArrayList<Int>();out.add(3456);out.add(1728)
        for(i in 0 until 48){out.add(432);out.add(if(((frame shr i) and 1L)==1L)1296 else 432)}
        out.add(432); return out.toIntArray()
    }
    private fun samsung48(address:Int,command:Int):IntArray {
        val frame=(0x0707L shl 32) or ((address.toLong() and 0xFFFF) shl 16) or (command.toLong() and 0xFFFF)
        val out=ArrayList<Int>();out.add(4500);out.add(4500)
        for(i in 0 until 48){out.add(560);out.add(if(((frame shr i) and 1L)==1L)1690 else 560)}
        out.add(560); return out.toIntArray()
    }
    private fun rc6(address:Int,command:Int):IntArray {
        val bits=(1L shl 20) or ((address.toLong() and 0xFF) shl 8) or (command.toLong() and 0xFF)
        val out=ArrayList<Int>();out.add(2666);out.add(889)
        var previous=-1
        fun half(v:Int){if(out.isEmpty() || v!=previous) out.add(444) else out[out.lastIndex]=out.last()+444; previous=v}
        half(1); half(0)
        for(i in 20 downTo 0){val bit=((bits shr i) and 1L).toInt(); if(bit==1){half(1);half(0)}else{half(0);half(1)}}
        return out.toIntArray()
    }
    private fun rc5(address:Int,command:Int):IntArray {
        val frame=(1 shl 13) or (1 shl 12) or ((address and 31) shl 6) or (command and 63)
        val out=ArrayList<Int>();var previous=-1
        for(i in 13 downTo 0){val bit=(frame shr i) and 1;val halves=if(bit==1)intArrayOf(1,0)else intArrayOf(0,1)
            for(v in halves){if(out.isEmpty()||v!=previous)out.add(889)else out[out.lastIndex]=out.last()+889;previous=v}}
        return out.toIntArray()
    }
}