package com.vikgpt.currencyir

import android.app.Activity
import android.os.Bundle
import android.hardware.ConsumerIrManager
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.widget.*

class MainActivity : Activity() {
    private lateinit var ir: ConsumerIrManager
    private lateinit var status: TextView
    private lateinit var log: TextView

    // Candidate JVC-style command set. Exact compatibility with this board is not yet verified.
    private val address = 0xC0
    private val keys = mapOf(
        "POWER" to 0xE8, "DISPLAY" to 0x20, "MUTING" to 0x38,
        "RETURN" to 0xA0, "0" to 0x04, "1" to 0x84, "2" to 0x44,
        "3" to 0xC4, "4" to 0x24, "5" to 0xA4, "6" to 0x64,
        "7" to 0xE4, "8" to 0x14, "9" to 0x94, "-/--" to 0xB9,
        "UP" to 0x3E, "DOWN" to 0xDE, "LEFT" to 0xDA, "RIGHT" to 0x5A,
        "CHANNEL+" to 0x98, "CHANNEL-" to 0x18,
        "VOL+" to 0x78, "VOL-" to 0xF8,
        "SCAN" to 0xCE, "TIMER" to 0xC0
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ir = getSystemService(Context.CONSUMER_IR_SERVICE) as ConsumerIrManager
        buildUi()
        status.text = if (ir.hasIrEmitter()) "ИК-передатчик телефона обнаружен"
            else "ИК-передатчик телефона не обнаружен"
    }

    private fun buildUi() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(16, 18, 16, 24)
            setBackgroundColor(Color.rgb(20, 27, 38))
        }
        fun text(s: String, size: Float, color: Int = Color.WHITE, bold: Boolean = false) =
            TextView(this).apply {
                text = s
                textSize = size
                setTextColor(color)
                gravity = Gravity.CENTER
                setPadding(5, 8, 5, 8)
                if (bold) setTypeface(null, Typeface.BOLD)
            }
        fun section(s: String) {
            root.addView(text(s, 15f, Color.rgb(167, 190, 218), true))
        }
        fun row(vararg buttons: Pair<String, String>) {
            val r = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER
            }
            buttons.forEach { (caption, code) ->
                val b = TextView(this).apply {
                    text = caption
                    textSize = 14f
                    setTextColor(Color.WHITE)
                    gravity = Gravity.CENTER
                    typeface = Typeface.DEFAULT_BOLD
                    setPadding(4, 8, 4, 8)
                    background = GradientDrawable().apply {
                        setColor(Color.rgb(48, 65, 87))
                        cornerRadius = 14f
                        setStroke(1, Color.rgb(82, 105, 134))
                    }
                    isClickable = true
                    isFocusable = true
                    setOnClickListener { sendKey(code) }
                }
                r.addView(b, LinearLayout.LayoutParams(0, 54, 1f).apply {
                    setMargins(4, 4, 4, 4)
                })
            }
            root.addView(r)
        }

        root.addView(text("ПУЛЬТ ВАЛЮТНОГО ТАБЛО", 21f, Color.WHITE, true))
        root.addView(text("ИК-пульт · тестовый профиль команд", 13f, Color.LTGRAY))
        status = text("Проверка ИК-передатчика…", 13f, Color.rgb(116, 215, 164))
        root.addView(status)

        section("УПРАВЛЕНИЕ")
        row("⏻\nПИТАНИЕ" to "POWER", "DISPLAY" to "DISPLAY", "MUTE" to "MUTING")
        row("ТАЙМЕР" to "TIMER", "СКАНИРОВАНИЕ" to "SCAN", "НАЗАД" to "RETURN")

        section("ЦИФРОВАЯ КЛАВИАТУРА")
        row("1" to "1", "2" to "2", "3" to "3")
        row("4" to "4", "5" to "5", "6" to "6")
        row("7" to "7", "8" to "8", "9" to "9")
        row("−/−−" to "-/--", "0" to "0", "ВВОД" to "RETURN")

        section("НАВИГАЦИЯ")
        row("▲" to "UP")
        row("◀" to "LEFT", "OK" to "RETURN", "▶" to "RIGHT")
        row("▼" to "DOWN")

        section("ДОПОЛНИТЕЛЬНО")
        row("КАНАЛ −" to "CHANNEL-", "КАНАЛ +" to "CHANNEL+")
        row("ГРОМКОСТЬ −" to "VOL-", "ГРОМКОСТЬ +" to "VOL+")

        log = text("Нажмите кнопку и проверьте реакцию табло.", 13f, Color.LTGRAY)
        root.addView(log)
        root.addView(text("Внимание: команды JVC приведены как проверяемая гипотеза. Точный протокол платы пока не установлен.", 12f, Color.rgb(255, 190, 100)))
        setContentView(ScrollView(this).apply { addView(root) })
    }

    private fun sendKey(key: String) {
        if (!ir.hasIrEmitter()) {
            log.text = "ИК-передатчик не обнаружен."
            return
        }
        val cmd = keys[key]
        if (cmd == null) {
            log.text = "Команда не настроена: $key"
            return
        }
        try {
            ir.transmit(38000, jvc(address, cmd))
            log.text = "ИК-команда отправлена: $key"
        } catch (e: SecurityException) {
            log.text = "Нет разрешения TRANSMIT_IR. Установите обновлённую версию приложения."
        } catch (e: Exception) {
            log.text = "Ошибка ИК-передачи: ${e.message}"
        }
    }

    private fun jvc(addr: Int, cmd: Int): IntArray {
        val frame = (addr and 0xFF) or ((cmd and 0xFF) shl 8)
        val out = ArrayList<Int>()
        out.add(8400); out.add(4200)
        for (i in 0 until 16) {
            out.add(525)
            out.add(if (((frame ushr i) and 1) == 1) 1575 else 525)
        }
        out.add(525)
        return out.toIntArray()
    }
}