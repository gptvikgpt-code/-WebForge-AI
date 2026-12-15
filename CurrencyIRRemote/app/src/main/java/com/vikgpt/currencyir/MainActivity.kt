package com.vikgpt.currencyir

import android.app.Activity
import android.os.Bundle
import android.hardware.ConsumerIrManager
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.widget.*

class MainActivity : Activity() {
    private lateinit var ir: ConsumerIrManager
    private lateinit var protocol: Spinner
    private lateinit var frequency: Spinner
    private lateinit var status: TextView
    private val profiles = listOf("NEC", "NEC Extended", "Samsung", "JVC", "Sony SIRC", "Philips RC5")
    private val codes = mapOf("POWER" to 0x0C, "MENU" to 0x10, "DISPLAY" to 0x1C, "RETURN" to 0x0B,
        "OK" to 0x16, "UP" to 0x18, "DOWN" to 0x19, "LEFT" to 0x1A, "RIGHT" to 0x1B,
        "1" to 1, "2" to 2, "3" to 3, "4" to 4, "5" to 5, "6" to 6, "7" to 7, "8" to 8, "9" to 9, "0" to 0)
    private val white = Color.WHITE
    private val muted = Color.LTGRAY

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ir = getSystemService(Context.CONSUMER_IR_SERVICE) as ConsumerIrManager
        val root = LinearLayout(this).apply { orientation=1; setPadding(12,12,12,16); setBackgroundColor(Color.rgb(20,25,33)) }
        val head = label("ВАЛЮТНОЕ ТАБЛО\nУНИВЕРСАЛЬНЫЙ ИК-ПУЛЬТ",20,white,true)
        root.addView(head, LinearLayout.LayoutParams(-1,76))
        status = label(if(ir.hasIrEmitter()) "ИК-передатчик готов" else "ИК-передатчик не найден",13,Color.rgb(110,220,155))
        root.addView(status, LinearLayout.LayoutParams(-1,40))
        val cfg = LinearLayout(this).apply { orientation=1; background=shape(Color.rgb(43,51,63),16f); setPadding(10,8,10,8) }
        cfg.addView(label("ПРОТОКОЛ",12,muted,true))
        protocol = Spinner(this).apply { adapter=ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item, profiles) }
        cfg.addView(protocol, LinearLayout.LayoutParams(-1,48))
        cfg.addView(label("ЧАСТОТА",12,muted,true))
        frequency = Spinner(this).apply { adapter=ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item, listOf("38 кГц","36 кГц","40 кГц")) }
        cfg.addView(frequency, LinearLayout.LayoutParams(-1,48))
        root.addView(cfg, LinearLayout.LayoutParams(-1,-2).apply { bottomMargin=10 })
        val panel = LinearLayout(this).apply { orientation=1; background=shape(Color.rgb(43,51,63),18f); setPadding(8,8,8,10) }
        panel.addView(label("ОСНОВНЫЕ КОМАНДЫ",12,muted,true))
        row(panel,listOf("⏻ POWER" to "POWER","MENU" to "MENU","DISPLAY" to "DISPLAY"),54)
        row(panel,listOf("RETURN" to "RETURN","OK" to "OK"),50)
        panel.addView(label("ЦИФРЫ",12,muted,true))
        row(panel,listOf("1" to "1","2" to "2","3" to "3"),58)
        row(panel,listOf("4" to "4","5" to "5","6" to "6"),58)
        row(panel,listOf("7" to "7","8" to "8","9" to "9"),58)
        row(panel,listOf("0" to "0"),54)
        panel.addView(label("НАВИГАЦИЯ",12,muted,true))
        row(panel,listOf("▲" to "UP"),48)
        row(panel,listOf("◀" to "LEFT","OK" to "OK","▶" to "RIGHT"),50)
        row(panel,listOf("▼" to "DOWN"),48)
        root.addView(panel,LinearLayout.LayoutParams(-1,-2))
        root.addView(label("Выбирай протокол, затем нажимай кнопку. После каждого профиля проверяй реакцию табло.",12,Color.rgb(245,190,115)),LinearLayout.LayoutParams(-1,-2))
        setContentView(ScrollView(this).apply { addView(root) })
    }

    private fun label(s:String,size:Int,color:Int,bold:Boolean=false)=TextView(this).apply {
        text=s; textSize=size.toFloat(); setTextColor(color); gravity=Gravity.CENTER; includeFontPadding=false
        if(bold) typeface=Typeface.DEFAULT_BOLD
    }
    private fun shape(c:Int,r:Float)=GradientDrawable().apply { setColor(c); cornerRadius=r; setStroke(1,Color.rgb(83,98,116)) }
    private fun row(parent:LinearLayout, items:List<Pair<String,String>>, h:Int) {
        val r=LinearLayout(this).apply { orientation=0 }
        items.forEach { (caption,key) ->
            val b=TextView(this).apply {
                text=caption; textSize=if(key.length==1) 22f else 14f; setTextColor(white); gravity=Gravity.CENTER
                includeFontPadding=false; typeface=Typeface.DEFAULT_BOLD; background=shape(Color.rgb(69,83,103),13f)
                isClickable=true; setOnClickListener { transmit(key) }
            }
            r.addView(b,LinearLayout.LayoutParams(0,h,1f).apply { setMargins(4,4,4,4) })
        }
        parent.addView(r,LinearLayout.LayoutParams(-1,h+8))
    }
    private fun transmit(key:String) {
        val command=codes[key] ?: return
        val hz=when(frequency.selectedItemPosition){1->36000;2->40000;else->38000}
        val name=profiles[protocol.selectedItemPosition]
        try {
            val data=when(name) {
                "NEC" -> nec(0x00,command,false)
                "NEC Extended" -> nec(0x00,command,true)
                "Samsung" -> nec(0x07,command,false,4500,4500)
                "JVC" -> jvc(0xC0,command)
                "Sony SIRC" -> sony(1,command)
                else -> rc5(0,command)
            }
            ir.transmit(hz,data)
            status.text="Отправлено: $name / $key / ${hz/1000} кГц"
        } catch(e:Exception) { status.text="Ошибка ИК: ${e.message}" }
    }
    private fun nec(a:Int,c:Int,ext:Boolean,headerMark:Int=9000,headerSpace:Int=4500):IntArray {
        val bytes=if(ext) intArrayOf(a and 255,(a shr 8) and 255,c and 255,c.inv() and 255)
                  else intArrayOf(a and 255,a.inv() and 255,c and 255,c.inv() and 255)
        val out=ArrayList<Int>(); out.add(headerMark); out.add(headerSpace)
        for(b in bytes) for(i in 0..7){out.add(560);out.add(if(((b shr i) and 1)==1)1690 else 560)}
        out.add(560); return out.toIntArray()
    }
    private fun jvc(a:Int,c:Int):IntArray {
        val frame=(a and 255) or ((c and 255) shl 8); val out=ArrayList<Int>()
        out.add(8400);out.add(4200)
        for(i in 0..15){out.add(525);out.add(if(((frame shr i) and 1)==1)1575 else 525)}
        out.add(525);return out.toIntArray()
    }
    private fun sony(device:Int,cmd:Int):IntArray {
        val frame=(cmd and 127) or ((device and 31) shl 7);val out=ArrayList<Int>()
        out.add(2400);out.add(600)
        for(i in 0..11){out.add(if(((frame shr i) and 1)==1)1200 else 600);out.add(600)}
        return out.toIntArray()
    }
    private fun rc5(address:Int,command:Int):IntArray {
        val frame=(1 shl 13) or (1 shl 12) or ((address and 31) shl 6) or (command and 63)
        val out=ArrayList<Int>(); var previous=-1
        for(i in 13 downTo 0) {
            val bit=(frame shr i) and 1
            val halves=if(bit==1) intArrayOf(1,0) else intArrayOf(0,1)
            for(v in halves) {
                if(out.isEmpty() || v!=previous) out.add(889) else out[out.lastIndex]=out.last()+889
                previous=v
            }
        }
        return out.toIntArray()
    }
}