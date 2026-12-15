package com.vikgpt.currencyir

import android.app.Activity
import android.os.Bundle
import android.hardware.ConsumerIrManager
import android.content.Context
import android.graphics.Color
import android.view.Gravity
import android.view.ViewGroup
import android.widget.*

class MainActivity : Activity() {
    private lateinit var ir: ConsumerIrManager
    private lateinit var status: TextView
    private lateinit var frequency: Spinner
    private lateinit var address: EditText
    private lateinit var command: EditText
    private lateinit var log: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ir = getSystemService(Context.CONSUMER_IR_SERVICE) as ConsumerIrManager
        buildUi()
        updateStatus()
    }

    private fun buildUi() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(22, 22, 22, 22)
            setBackgroundColor(Color.rgb(24, 29, 36))
        }
        fun text(value: String, size: Float = 16f): TextView =
            TextView(this).apply { text = value; textSize = size; setTextColor(Color.WHITE); setPadding(0, 10, 0, 10) }
        root.addView(text("CURRENCY IR REMOTE", 23f))
        root.addView(text("Диагностика ИК-передатчика Xiaomi"))
        status = text("Проверка ИК-передатчика…")
        root.addView(status)

        root.addView(text("Несущая частота"))
        frequency = Spinner(this).apply {
            adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item,
                listOf("36 кГц", "38 кГц", "40 кГц"))
        }
        root.addView(frequency)

        root.addView(text("NEC: адрес (HEX, 00–FF)"))
        address = EditText(this).apply {
            setSingleLine()
            setText("00")
            setTextColor(Color.WHITE)
            setHintTextColor(Color.LTGRAY)
            hint = "00"
        }
        root.addView(address)

        root.addView(text("NEC: команда (HEX, 00–FF)"))
        command = EditText(this).apply {
            setSingleLine()
            setText("10")
            setTextColor(Color.WHITE)
            setHintTextColor(Color.LTGRAY)
            hint = "10"
        }
        root.addView(command)

        val send = Button(this).apply {
            text = "Отправить одну NEC-команду"
            setOnClickListener { sendNec() }
        }
        root.addView(send)

        val sony = Button(this).apply {
            text = "Отправить тестовый Sony SIRC (12 бит)"
            setOnClickListener { sendSony() }
        }
        root.addView(sony)

        val samsung = Button(this).apply {
            text = "Отправить Samsung (32 бита)"
            setOnClickListener { sendSamsung() }
        }
        root.addView(samsung)

        root.addView(text("Журнал"))
        log = text("Команды ещё не отправлялись.", 13f)
        root.addView(log)

        root.addView(text("Важно: протокол валютного табло пока неизвестен. Эти кнопки проверяют совместимость ИК-передатчика и распространённые форматы, но не гарантируют управление табло. Не отправляйте команды многократно без проверки реакции.", 13f))

        val scroll = ScrollView(this).apply { addView(root) }
        setContentView(scroll)
    }

    private fun updateStatus() {
        status.text = if (ir.hasIrEmitter()) {
            val ranges = try { ir.carrierFrequencies } catch (_: Exception) { null }
            "ИК-передатчик обнаружен. Диапазоны: " +
                (ranges?.joinToString { "${it.minFrequency / 1000}-${it.maxFrequency / 1000} кГц" } ?: "не сообщены системой")
        } else {
            "ИК-передатчик Android не обнаружен. Проверьте поддержку ИК в телефоне."
        }
    }

    private fun carrier(): Int = when (frequency.selectedItemPosition) {
        0 -> 36000
        2 -> 40000
        else -> 38000
    }

    private fun transmit(pattern: IntArray, label: String) {
        if (!ir.hasIrEmitter()) {
            log.text = "Ошибка: система не обнаружила ИК-передатчик."
            return
        }
        try {
            ir.transmit(carrier(), pattern)
            log.text = "Отправлено: $label\nНесущая: ${carrier() / 1000} кГц\nПроверьте табло визуально."
        } catch (e: Exception) {
            log.text = "Ошибка передачи: ${e.message}"
        }
    }

    private fun parseByte(field: EditText): Int? =
        field.text.toString().trim().removePrefix("0x").removePrefix("0X")
            .toIntOrNull(16)?.takeIf { it in 0..255 }

    private fun sendNec() {
        val a = parseByte(address)
        val c = parseByte(command)
        if (a == null || c == null) {
            log.text = "Введите адрес и команду как HEX-байты от 00 до FF."
            return
        }
        val frame = a or (a xor 0xFF shl 8) or (c shl 16) or ((c xor 0xFF) shl 24)
        val p = ArrayList<Int>()
        p.add(9000); p.add(4500)
        for (i in 0 until 32) {
            p.add(560)
            p.add(if (((frame ushr i) and 1) == 1) 1690 else 560)
        }
        p.add(560)
        transmit(p.toIntArray(), "NEC address=%02X command=%02X".format(a, c))
    }

    private fun sendSony() {
        val p = ArrayList<Int>()
        p.add(2400); p.add(600)
        val code = 0x10 or (0x01 shl 7) // example SIRC command/address only; not a tab-specific code
        for (i in 0 until 12) {
            p.add(if (((code ushr i) and 1) == 1) 1200 else 600)
            p.add(600)
        }
        transmit(p.toIntArray(), "Sony SIRC 12-bit example")
    }

    private fun sendSamsung() {
        val frame = 0xE0E040BF.toInt()
        val p = ArrayList<Int>()
        p.add(4500); p.add(4500)
        for (i in 0 until 32) {
            p.add(560)
            p.add(if (((frame ushr i) and 1) == 1) 1690 else 560)
        }
        p.add(560)
        transmit(p.toIntArray(), "Samsung 32-bit example")
    }
}
