package com.vikgpt.currencyir

import android.app.Activity
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.hardware.ConsumerIrManager
import android.content.Context
import android.graphics.Color
import android.view.Gravity
import android.widget.*
import java.util.concurrent.atomic.AtomicBoolean

class MainActivity : Activity() {
    private lateinit var ir: ConsumerIrManager
    private lateinit var status: TextView
    private lateinit var protocol: Spinner
    private lateinit var frequency: Spinner
    private lateinit var address: EditText
    private lateinit var command: EditText
    private lateinit var allAddresses: CheckBox
    private lateinit var progress: ProgressBar
    private lateinit var log: TextView
    private val handler = Handler(Looper.getMainLooper())
    private val scanning = AtomicBoolean(false)
    @Volatile private var scanThread: Thread? = null

    private val protocols = listOf("NEC", "NEC Extended", "Samsung 32-bit", "Sony SIRC", "JVC", "Philips RC5")
    private val addressMax = intArrayOf(255, 65535, 255, 31, 255, 31)
    private val commandMax = intArrayOf(255, 255, 255, 127, 255, 63)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ir = getSystemService(Context.CONSUMER_IR_SERVICE) as ConsumerIrManager
        buildUi()
        updateStatus()
    }

    override fun onDestroy() {
        stopScan()
        super.onDestroy()
    }

    private fun buildUi() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(22, 18, 22, 24)
            setBackgroundColor(Color.rgb(20, 25, 32))
        }
        fun label(value: String, size: Float = 16f): TextView =
            TextView(this).apply {
                text = value; textSize = size; setTextColor(Color.WHITE)
                setPadding(0, 9, 0, 7)
            }
        fun button(value: String, action: () -> Unit) {
            root.addView(Button(this).apply { text = value; setOnClickListener { action() } })
        }

        root.addView(label("УНИВЕРСАЛЬНЫЙ ИК-ПУЛЬТ", 22f))
        root.addView(label("Поиск команд для валютного табло", 15f))
        status = label("Проверка ИК-передатчика…", 13f)
        root.addView(status)

        root.addView(label("Протокол для перебора"))
        protocol = Spinner(this).apply {
            adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item, protocols)
        }
        root.addView(protocol)

        root.addView(label("Несущая частота"))
        frequency = Spinner(this).apply {
            adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item,
                listOf("38 кГц (обычно)", "36 кГц", "40 кГц"))
        }
        root.addView(frequency)

        root.addView(label("Адрес устройства (HEX)"))
        address = EditText(this).apply {
            setSingleLine(); setText("00"); setTextColor(Color.WHITE); setHintTextColor(Color.LTGRAY)
            setBackgroundColor(Color.rgb(42, 49, 59))
        }
        root.addView(address)

        allAddresses = CheckBox(this).apply {
            text = "Перебирать все адреса (дольше)"
            setTextColor(Color.WHITE)
            isChecked = false
        }
        root.addView(allAddresses)

        root.addView(label("Команда для ручной отправки (HEX)"))
        command = EditText(this).apply {
            setSingleLine(); setText("10"); setTextColor(Color.WHITE); setHintTextColor(Color.LTGRAY)
            setBackgroundColor(Color.rgb(42, 49, 59))
        }
        root.addView(command)

        button("ОТПРАВИТЬ КОМАНДУ") { sendManual() }
        button("НАЧАТЬ АВТОПОИСК") { startScan() }
        button("ОСТАНОВИТЬ ПОИСК") { stopScan() }

        progress = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100; progress = 0
        }
        root.addView(progress)
        log = label("Готов к поиску.", 14f)
        root.addView(log)
        root.addView(label(
            "Как искать: направь верхнюю часть телефона на ИК-приёмник табло. Запусти поиск и смотри на табло. " +
            "Если дисплей отреагировал — нажми «Остановить поиск» и запиши адрес/команду из журнала. " +
            "Повтори для других протоколов, если реакции нет.", 13f))
        root.addView(label(
            "Важно: у валютных табло нет единого универсального ИК-стандарта. Приложение перебирает несколько распространённых форматов; " +
            "оно не может принимать/обучаться сигналам, а реакцию табло нужно замечать глазами.", 12f))
        setContentView(ScrollView(this).apply { addView(root) })
    }

    private fun updateStatus() {
        status.text = if (ir.hasIrEmitter()) {
            val ranges = try { ir.carrierFrequencies } catch (_: Exception) { null }
            "ИК-передатчик найден" + (ranges?.joinToString(prefix = " · ", separator = ", ") {
                "${it.minFrequency / 1000}-${it.maxFrequency / 1000} кГц"
            } ?: "")
        } else "ИК-передатчик не обнаружен системой Android."
    }

    private fun carrier(): Int = when (frequency.selectedItemPosition) {
        1 -> 36000
        2 -> 40000
        else -> 38000
    }

    private fun parseHex(field: EditText, max: Int): Int? =
        field.text.toString().trim().removePrefix("0x").removePrefix("0X")
            .toIntOrNull(16)?.takeIf { it in 0..max }

    private fun sendManual() {
        val p = protocol.selectedItemPosition
        val a = parseHex(address, addressMax[p])
        val c = parseHex(command, commandMax[p])
        if (a == null || c == null) {
            log.text = "Неверный HEX. Адрес: 00-${addressMax[p].toString(16).uppercase()}, команда: 00-${commandMax[p].toString(16).uppercase()}."
            return
        }
        sendFrame(p, a, c)
        log.text = "Отправлено: ${protocols[p]}, адрес %X, команда %X".format(a, c)
    }

    private fun startScan() {
        if (!ir.hasIrEmitter()) {
            log.text = "ИК-передатчик не обнаружен."
            return
        }
        if (!scanning.compareAndSet(false, true)) return
        val p = protocol.selectedItemPosition
        val startAddress = parseHex(address, addressMax[p])
        if (startAddress == null) {
            scanning.set(false); log.text = "Проверь адрес в HEX."; return
        }
        val addresses = if (allAddresses.isChecked) (0..addressMax[p]).toList() else listOf(startAddress)
        val maxCommand = commandMax[p]
        val total = addresses.size * (maxCommand + 1)
        progress.progress = 0
        log.text = "Поиск: ${protocols[p]}. Команд: $total. Направь телефон на табло."
        scanThread = Thread {
            var sent = 0
            try {
                for (a in addresses) {
                    for (c in 0..maxCommand) {
                        if (!scanning.get()) break
                        ir.transmit(carrier(), makePattern(p, a, c))
                        sent++
                        if (sent % 8 == 0 || sent == total) {
                            val currentSent = sent
                            handler.post {
                                progress.progress = (currentSent * 100 / total).coerceIn(0, 100)
                                log.text = "Поиск ${protocols[p]}: адрес %02X, команда %02X · $currentSent / $total"
                                    .format(a, c)
                            }
                        }
                        Thread.sleep(320)
                    }
                    if (!scanning.get()) break
                }
            } catch (e: Exception) {
                handler.post { log.text = "Ошибка ИК-передачи: ${e.message}" }
            } finally {
                scanning.set(false)
                handler.post {
                    if (sent >= total) {
                        progress.progress = 100
                        log.text = "Перебор завершён: $sent команд. Если реакции не было, выбери другой протокол/частоту."
                    } else if (sent > 0) {
                        log.text = "Поиск остановлен после $sent команд."
                    }
                }
            }
        }.apply { name = "CurrencyIRScanner"; start() }
    }

    private fun stopScan() {
        scanning.set(false)
        scanThread?.interrupt()
        scanThread = null
    }

    private fun sendFrame(proto: Int, addr: Int, cmd: Int) {
        try {
            ir.transmit(carrier(), makePattern(proto, addr, cmd))
        } catch (e: Exception) {
            log.text = "Ошибка передачи: ${e.message}"
        }
    }

    private fun makePattern(proto: Int, addr: Int, cmd: Int): IntArray = when (proto) {
        0 -> nec(addr, cmd, false)
        1 -> nec(addr, cmd, true)
        2 -> samsung(addr, cmd)
        3 -> sony(addr, cmd)
        4 -> jvc(addr, cmd)
        else -> rc5(addr, cmd)
    }

    private fun nec(addr: Int, cmd: Int, extended: Boolean): IntArray {
        val a = if (extended) addr and 0xFFFF else (addr and 0xFF) or (((addr.inv()) and 0xFF) shl 8)
        val frame = (a.toLong() and 0xFFFFL) or ((cmd.toLong() and 0xFF) shl 16) or
            ((((cmd.inv()) and 0xFF).toLong()) shl 24)
        val out = ArrayList<Int>()
        out.add(9000); out.add(4500)
        for (i in 0 until 32) {
            out.add(560); out.add(if (((frame shr i) and 1L) == 1L) 1690 else 560)
        }
        out.add(560)
        return out.toIntArray()
    }

    private fun samsung(addr: Int, cmd: Int): IntArray {
        val frame = (addr and 0xFF) or (((addr.inv()) and 0xFF) shl 8) or
            ((cmd and 0xFF) shl 16) or (((cmd.inv()) and 0xFF) shl 24)
        val out = ArrayList<Int>()
        out.add(4500); out.add(4500)
        for (i in 0 until 32) {
            out.add(560); out.add(if (((frame ushr i) and 1) == 1) 1690 else 560)
        }
        out.add(560)
        return out.toIntArray()
    }

    private fun sony(addr: Int, cmd: Int): IntArray {
        val frame = (cmd and 0x7F) or ((addr and 0x1F) shl 7)
        val out = ArrayList<Int>()
        out.add(2400); out.add(600)
        for (i in 0 until 12) {
            out.add(if (((frame ushr i) and 1) == 1) 1200 else 600)
            out.add(600)
        }
        return out.toIntArray()
    }

    private fun jvc(addr: Int, cmd: Int): IntArray {
        val frame = (addr and 0xFF) or ((cmd and 0xFF) shl 8)
        val out = ArrayList<Int>()
        out.add(8400); out.add(4200)
        for (i in 0 until 16) {
            out.add(525); out.add(if (((frame ushr i) and 1) == 1) 1575 else 525)
        }
        out.add(525)
        return out.toIntArray()
    }

    private fun rc5(addr: Int, cmd: Int): IntArray {
        val bits = ArrayList<Int>()
        bits.add(1); bits.add(1); bits.add(1) // start bits and field bit
        for (i in 4 downTo 0) bits.add((addr ushr i) and 1)
        for (i in 5 downTo 0) bits.add((cmd ushr i) and 1)
        val half = ArrayList<Int>()
        for (bit in bits) {
            if (bit == 1) { half.add(1); half.add(0) } else { half.add(0); half.add(1) }
        }
        val durations = ArrayList<Int>()
        var current = half[0]
        var count = 1
        for (i in 1 until half.size) {
            if (half[i] == current) count++ else {
                durations.add(count * 889); current = half[i]; count = 1
            }
        }
        durations.add(count * 889)
        val pattern = ArrayList<Int>()
        var mark = true
        for (duration in durations) {
            pattern.add(if (mark) duration else duration)
            mark = !mark
        }
        return pattern.toIntArray()
    }
}
