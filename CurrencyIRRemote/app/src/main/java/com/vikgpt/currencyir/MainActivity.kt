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
import android.content.res.ColorStateList

class MainActivity : Activity() {
    private lateinit var ir: ConsumerIrManager
    private lateinit var status: TextView
    private lateinit var log: TextView

    // Candidate command profile only; exact compatibility with this currency board is unverified.
    private val address = 0xC0
    private val keys = mapOf(
        "POWER" to 0xE8, "DISPLAY" to 0x20, "MUTING" to 0x38,
        "RETURN" to 0xA0, "0" to 0x04, "1" to 0x84, "2" to 0x44,
        "3" to 0xC4, "4" to 0x24, "5" to 0xA4, "6" to 0x64,
        "7" to 0xE4, "8" to 0x14, "9" to 0x94, "-/--" to 0xB9,
        "UP" to 0x3E, "DOWN" to 0xDE, "LEFT" to 0xDA, "RIGHT" to 0x5A,
        "CHANNEL+" to 0x98, "CHANNEL-" to 0x18,
        "VOL+" to 0x78, "VOL-" to 0xF8, "SCAN" to 0xCE, "TIMER" to 0xC0
    )

    private val bg = Color.rgb(28, 31, 36)
    private val panel = Color.rgb(43, 47, 54)
    private val keyColor = Color.rgb(72, 78, 87)
    private val keyEdge = Color.rgb(104, 112, 123)
    private val textColor = Color.rgb(245, 246, 248)
    private val muted = Color.rgb(176, 184, 194)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ir = getSystemService(Context.CONSUMER_IR_SERVICE) as ConsumerIrManager
        buildUi()
        status.text = if (ir.hasIrEmitter()) "ИК-передатчик готов • 38 кГц"
            else "ИК-передатчик не обнаружен"
    }

    private fun shape(color: Int, radius: Float, stroke: Int = keyEdge): GradientDrawable =
        GradientDrawable().apply {
            setColor(color)
            cornerRadius = radius
            setStroke(1, stroke)
        }

    private fun label(value: String, size: Float, color: Int = textColor, bold: Boolean = false): TextView =
        TextView(this).apply {
            text = value
            textSize = size
            setTextColor(color)
            gravity = Gravity.CENTER
            if (bold) typeface = Typeface.DEFAULT_BOLD
            setPadding(6, 5, 6, 5)
        }

    private fun makeKey(caption: String, code: String, kind: String = "normal"): TextView =
        TextView(this).apply {
            text = caption
            textSize = when (kind) { "number" -> 23f; "power" -> 15f; else -> 14f }
            setTextColor(if (kind == "power") Color.WHITE else textColor)
            typeface = Typeface.create("sans-serif", Typeface.BOLD)
            gravity = Gravity.CENTER
            includeFontPadding = false
            letterSpacing = 0f
            maxLines = 2
            ellipsize = android.text.TextUtils.TruncateAt.END
            setPadding(5, 5, 5, 5)
            background = shape(when (kind) {
                "power" -> Color.rgb(170, 48, 44)
                "number" -> Color.rgb(72, 81, 94)
                "nav" -> Color.rgb(55, 67, 82)
                "function" -> Color.rgb(39, 91, 116)
                else -> keyColor
            }, if (kind == "number") 34f else 13f)
            isClickable = true
            isFocusable = true
            setOnClickListener { sendKey(code) }
        }

    private fun addRow(parent: LinearLayout, items: List<Triple<String, String, String>>, height: Int = 58) {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        items.forEach { (caption, code, kind) ->
            val button = makeKey(caption, code, kind)
            row.addView(button, LinearLayout.LayoutParams(0, height, 1f).apply {
                setMargins(4, 4, 4, 4)
            })
        }
        parent.addView(row, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, height + 8
        ))
    }

    private fun section(parent: LinearLayout, name: String) {
        parent.addView(label(name, 11f, muted, true), LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 34
        ))
    }

    private fun buildUi() {
        val outer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setBackgroundColor(bg)
            setPadding(12, 12, 12, 18)
        }

        // Top panel resembling the small LCD area on a physical remote.
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            background = shape(Color.rgb(17, 22, 27), 18f, Color.rgb(67, 76, 86))
            setPadding(12, 8, 12, 8)
        }
        header.addView(label("CURRENCY", 10f, Color.rgb(145, 164, 180), true))
        header.addView(label("ПУЛЬТ УПРАВЛЕНИЯ", 19f, textColor, true))
        status = label("Проверка ИК-передатчика…", 11f, Color.rgb(123, 205, 157))
        header.addView(status)
        outer.addView(header, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 94
        ).apply { setMargins(2, 0, 2, 12) })

        // Physical remote body.
        val body = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = shape(panel, 24f, Color.rgb(78, 84, 94))
            setPadding(10, 8, 10, 12)
        }

        section(body, "ОСНОВНЫЕ КНОПКИ")
        addRow(body, listOf(
            Triple("⏻\nPOWER", "POWER", "power"),
            Triple("DISPLAY", "DISPLAY", "function"),
            Triple("MUTE", "MUTING", "normal")
        ), 58)
        addRow(body, listOf(
            Triple("TIMER", "TIMER", "normal"),
            Triple("SCAN", "SCAN", "normal"),
            Triple("RETURN", "RETURN", "normal")
        ), 48)

        section(body, "ЦИФРОВАЯ КЛАВИАТУРА")
        addRow(body, listOf(Triple("1","1","number"),Triple("2","2","number"),Triple("3","3","number")), 58)
        addRow(body, listOf(Triple("4","4","number"),Triple("5","5","number"),Triple("6","6","number")), 58)
        addRow(body, listOf(Triple("7","7","number"),Triple("8","8","number"),Triple("9","9","number")), 58)
        addRow(body, listOf(Triple("−/−−","-/--","normal"),Triple("0","0","number"),Triple("ВВОД","RETURN","function")), 52)

        section(body, "НАВИГАЦИЯ")
        val nav = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
        }
        fun navButton(caption: String, code: String, width: Int) {
            val b = makeKey(caption, code, "nav")
            nav.addView(b, LinearLayout.LayoutParams(width, 46).apply {
                setMargins(4, 3, 4, 3)
            })
        }
        navButton("▲", "UP", 104)
        val middle = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        listOf(Triple("◀","LEFT","nav"),Triple("OK","RETURN","function"),Triple("▶","RIGHT","nav")).forEach { (cap, code, kind) ->
            middle.addView(makeKey(cap, code, kind), LinearLayout.LayoutParams(88, 48).apply {
                setMargins(4, 3, 4, 3)
            })
        }
        nav.addView(middle)
        navButton("▼", "DOWN", 104)
        body.addView(nav)

        section(body, "ДОПОЛНИТЕЛЬНО")
        addRow(body, listOf(Triple("CH −","CHANNEL-","normal"),Triple("CH +","CHANNEL+","normal")), 48)
        addRow(body, listOf(Triple("VOL −","VOL-","normal"),Triple("VOL +","VOL+","normal")), 48)

        log = label("Готов к отправке команд", 12f, muted)
        body.addView(log, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 42
        ))
        body.addView(label("Профиль команд JVC RM-C364 • совместимость с этим табло не подтверждена", 10f, Color.rgb(239, 184, 111)))

        outer.addView(body, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ))
        val scroll = ScrollView(this).apply {
            isFillViewport = true
            setBackgroundColor(bg)
            addView(outer, ScrollView.LayoutParams(ScrollView.LayoutParams.MATCH_PARENT, ScrollView.LayoutParams.WRAP_CONTENT))
        }
        setContentView(scroll)
    }

    private fun sendKey(key: String) {
        if (!ir.hasIrEmitter()) {
            log.text = "ИК-передатчик не обнаружен"
            return
        }
        val cmd = keys[key]
        if (cmd == null) {
            log.text = "Команда не настроена: $key"
            return
        }
        try {
            ir.transmit(38000, jvc(address, cmd))
            log.text = "Отправлена команда: $key"
        } catch (e: SecurityException) {
            log.text = "Нет разрешения на ИК-передачу"
        } catch (e: Exception) {
            log.text = "Ошибка передачи: ${e.message}"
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