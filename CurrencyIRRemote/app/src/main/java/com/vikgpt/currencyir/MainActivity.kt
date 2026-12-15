package com.vikgpt.currencyir

import android.app.Activity
import android.os.Bundle
import android.hardware.ConsumerIrManager
import android.content.Context
import android.graphics.Color
import android.view.Gravity
import android.widget.*

class MainActivity : Activity() {
    private lateinit var ir: ConsumerIrManager
    private lateinit var status: TextView
    private lateinit var log: TextView

    // JVC RM-C364 profile: 38 kHz, fixed address 0xC0, command byte from the RM-C360/C364 IR database.
    private val address = 0xC0
    private val keys = mapOf(
        "POWER" to 0xE8, "DISPLAY" to 0x20, "MUTING" to 0x38,
        "RETURN" to 0xA0, "0" to 0x04, "1" to 0x84, "2" to 0x44,
        "3" to 0xC4, "4" to 0x24, "5" to 0xA4, "6" to 0x64,
        "7" to 0xE4, "8" to 0x14, "9" to 0x94, "-/--" to 0xB9,
        "ВВЕРХ" to 0x3E, "ВНИЗ" to 0xDE, "ВЛЕВО" to 0xDA, "ВПРАВО" to 0x5A,
        "КАНАЛ +" to 0x98, "КАНАЛ -" to 0x18,
        "ГРОМКОСТЬ +" to 0x78, "ГРОМКОСТЬ -" to 0xF8,
        "CHANNEL SCAN" to 0xCE, "OFF TIMER" to 0xC0
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ir = getSystemService(Context.CONSUMER_IR_SERVICE) as ConsumerIrManager
        buildUi()
        status.text = if (ir.hasIrEmitter()) "ИК-передатчик телефона обнаружен · профиль JVC RM-C364 · 38 кГц"
            else "Android не обнаружил ИК-передатчик"
    }

    private fun buildUi() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(18, 18, 18, 24)
            setBackgroundColor(Color.rgb(22, 27, 34))
        }
        fun text(s: String, size: Float, color: Int = Color.WHITE) =
            TextView(this).apply { text = s; textSize = size; setTextColor(color); gravity = Gravity.CENTER; setPadding(4, 8, 4, 8) }
        fun row(vararg labels: String) {
            val r = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER }
            labels.forEach { label ->
                val b = Button(this).apply {
                    text = label
                    textSize = 13f
                    isAllCaps = false
                    setOnClickListener { sendKey(label) }
                }
                r.addView(b, LinearLayout.LayoutParams(0, 54, 1f).apply { setMargins(3, 3, 3, 3) })
            }
            root.addView(r)
        }
        root.addView(text("ПУЛЬТ ВАЛЮТНОГО ТАБЛО", 22f))
        root.addView(text("Профиль JVC RM-C364 · ИК 38 кГц", 14f, Color.LTGRAY))
        status = text("Проверка ИК…", 13f, Color.rgb(120, 200, 150))
        root.addView(status)
        row("POWER", "DISPLAY", "MUTING")
        row("OFF TIMER", "CHANNEL SCAN", "RETURN")
        root.addView(text("Цифры", 15f))
        row("1", "2", "3")
        row("4", "5", "6")
        row("7", "8", "9")
        row("0", "-/--", "POWER")
        root.addView(text("Навигация", 15f))
        row("ВВЕРХ")
        row("ВЛЕВО", "RETURN", "ВПРАВО")
        row("ВНИЗ")
        root.addView(text("Дополнительные кнопки", 15f))
        row("КАНАЛ -", "КАНАЛ +")
        row("ГРОМКОСТЬ -", "ГРОМКОСТЬ +")
        log = text("Нажми кнопку и смотри на табло. Команды отправляются как JVC, адрес C0.", 13f, Color.LTGRAY)
        root.addView(log)
        root.addView(text("Важно: это профиль RM-C364/JVC, найденный в документации к некоторым валютным табло. Совместимость именно с твоей платой пока не подтверждена.", 12f, Color.rgb(255, 190, 100)))
        setContentView(ScrollView(this).apply { addView(root) })
    }

    private fun sendKey(label: String) {
        if (!ir.hasIrEmitter()) {
            log.text = "ИК-передатчик не обнаружен."
            return
        }
        val cmd = keys[label]
        if (cmd == null) {
            log.text = "Для кнопки $label пока нет проверенного кода."
            return
        }
        try {
            ir.transmit(38000, jvc(address, cmd))
            log.text = "Отправлена команда $label · JVC C0:%02X".format(cmd)
        } catch (e: Exception) {
            log.text = "Ошибка передачи: ${e.message}"
        }
    }

    private fun jvc(addr: Int, cmd: Int): IntArray {
        val frame = (addr and 0xFF) or ((cmd and 0xFF) shl 8)
        val out = ArrayList<Int>()
        out.add(8504); out.add(4154)
        for (i in 0 until 16) {
            out.add(542)
            out.add(if (((frame ushr i) and 1) == 1) 1560 else 511)
        }
        out.add(541)
        return out.toIntArray()
    }
}