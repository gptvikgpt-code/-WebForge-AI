package com.vikgpt.currencyir

import android.app.Activity
import android.app.AlertDialog
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.hardware.ConsumerIrManager
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.widget.*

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
    private var scanDialog: AlertDialog? = null
    private var scanInfo: TextView? = null
    private var scanStartButton: Button? = null
    private var scanStopButton: Button? = null
    private var scanFoundButton: Button? = null
    private var lastCandidate = ""
    private val scanTick = object : Runnable { override fun run() { scanNext() } }
    private val protocols = listOf("NEC", "NEC Extended", "Samsung", "JVC", "Sony SIRC", "Philips RC5")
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

    private fun showScanner() {
        if (!ir.hasIrEmitter()) {
            status.text = "На телефоне не найден ИК-передатчик"
            return
        }
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(22, 8, 22, 12)
        }
        panel.addView(text("Тестирование ИК-команд", 17f, white, true))
        panel.addView(text("Телефон отправляет тестовые сигналы. Следи за табло. При заметной реакции нажми «Нашёл». Телефон не может сам определить ответ табло; найденный сигнал нужно проверить повторно.", 13f, secondary))
        scanInfo = text("Готово к запуску • 6 протоколов • 8 адресов • 32 команды", 13f, white, true)
        panel.addView(scanInfo)
        panel.addView(text("Перебор идёт последовательно, примерно один сигнал каждые 350 мс. Можно остановить в любой момент.", 12f, secondary))
        val buttons = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val start = Button(this).apply { text = "НАЧАТЬ" }
        val stop = Button(this).apply { text = "СТОП"; isEnabled = false }
        val found = Button(this).apply { text = "НАШЁЛ"; isEnabled = false }
        scanStartButton = start; scanStopButton = stop; scanFoundButton = found
        buttons.addView(start, LinearLayout.LayoutParams(0, -2, 1f))
        buttons.addView(stop, LinearLayout.LayoutParams(0, -2, 1f))
        buttons.addView(found, LinearLayout.LayoutParams(0, -2, 1f))
        panel.addView(buttons)
        val dialog = AlertDialog.Builder(this).setTitle("Поиск команд").setView(panel)
            .setNegativeButton("Закрыть", null).create()
        scanDialog = dialog
        start.setOnClickListener {
            if (scanRunning) return@setOnClickListener
            scanProtocol = 0; scanAddress = 0; scanCommand = 0
            scanRunning = true
            start.isEnabled = false; stop.isEnabled = true; found.isEnabled = true
            scanInfo?.text = "Поиск запущен…"
            scanHandler.post(scanTick)
        }
        stop.setOnClickListener {
            stopScan()
            scanInfo?.text = "Остановлено. Последний сигнал: $lastCandidate"
            start.isEnabled = true; stop.isEnabled = false
        }
        found.setOnClickListener {
            stopScan()
            val candidate = lastCandidate
            getSharedPreferences("ir_scan", MODE_PRIVATE).edit().putString("last_candidate", candidate).apply()
            scanInfo?.text = "Кандидат сохранён: $candidate"
            scanFoundButton?.isEnabled = false
            status.text = "Сохранён найденный кандидат: $candidate"
            start.isEnabled = true; stop.isEnabled = false
        }
        dialog.setOnDismissListener { stopScan(); scanDialog = null; scanInfo = null; scanStartButton = null; scanStopButton = null; scanFoundButton = null }
        dialog.show()
    }

    private fun stopScan() {
        scanRunning = false
        scanHandler.removeCallbacks(scanTick)
    }

    private fun scanNext() {
        if (!scanRunning) return
        if (scanProtocol >= protocols.size) {
            stopScan()
            scanInfo?.text = "Перебор завершён. Реакция не подтверждена."
            scanStartButton?.isEnabled = true; scanStopButton?.isEnabled = false; scanFoundButton?.isEnabled = false
            status.text = "Поиск завершён: проверь, заметил ли ты реакцию табло"
            return
        }
        try {
            sendFrame(scanProtocol, scanAddress, scanCommand)
            lastCandidate = "${protocols[scanProtocol]} • адрес $scanAddress • команда $scanCommand"
            scanInfo?.text = "Передано: $lastCandidate\nПротокол ${scanProtocol + 1}/${protocols.size}"
            status.text = "Поиск: $lastCandidate"
        } catch (e: Exception) {
            stopScan()
            scanInfo?.text = "Ошибка передачи: ${e.message}"
            scanStartButton?.isEnabled = true; scanStopButton?.isEnabled = false; scanFoundButton?.isEnabled = false
            status.text = "Ошибка ИК-передачи: ${e.message}"
            return
        }
        scanCommand++
        if (scanCommand >= 32) {
            scanCommand = 0
            scanAddress++
            if (scanAddress >= 8) {
                scanAddress = 0
                scanProtocol++
            }
        }
        scanHandler.postDelayed(scanTick, 350)
    }

    private fun sendFrame(protocol: Int, address: Int, command: Int) {
        val data = when (protocols[protocol]) {
            "NEC" -> nec(address, command, false)
            "NEC Extended" -> nec(address, command, true)
            "Samsung" -> nec(address, command, false, 4500, 4500)
            "JVC" -> jvc(address, command)
            "Sony SIRC" -> sony(address, command)
            else -> rc5(address, command)
        }
        ir.transmit(frequencyHz, data)
    }

    override fun onDestroy() {
        stopScan()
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
                "Sony SIRC" -> sony(1,command)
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
    private fun sony(device:Int,cmd:Int):IntArray {
        val frame=(cmd and 127) or ((device and 31) shl 7);val out=ArrayList<Int>();out.add(2400);out.add(600)
        for(i in 0..11){out.add(if(((frame shr i) and 1)==1)1200 else 600);out.add(600)}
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