package com.daichi.remote

import android.content.Context
import android.hardware.ConsumerIrManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import kotlinx.coroutines.delay
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val ir = getSystemService(Context.CONSUMER_IR_SERVICE) as? ConsumerIrManager
        val hasIr = runCatching { ir?.hasIrEmitter() == true }.getOrDefault(false)
        setContent {
            MaterialTheme {
                RemoteScreen(
                    hasIr = hasIr,
                    send = { state ->
                        runCatching {
                            if (ir == null || !ir.hasIrEmitter()) {
                                "ИК-передатчик недоступен"
                            } else {
                                ir.transmit(38000, Tcl112.encode(state))
                                "ИК-команда отправлена (экспериментальный профиль)"
                            }
                        }.getOrElse { error ->
                            "Ошибка ИК: ${error.message ?: error.javaClass.simpleName}"
                        }
                    }
                )
            }
        }
    }
}

private data class AcState(
    var power: Boolean = true,
    var mode: Int = 1, // TCL112 heat mode
    var temp: Int = 30,
    var fan: Int = 0,
    var swingV: Int = 7,
    var turbo: Boolean = false,
    var econo: Boolean = false,
    var health: Boolean = false,
    var light: Boolean = false,
    var swingH: Boolean = true
)

private object Tcl112 {
    // TCL112AC framing, 38 kHz. DRC25-to-TCL112 compatibility is not confirmed.
    fun encode(s: AcState): IntArray {
        val b = intArrayOf(0x23,0xCB,0x26,0x01,0x00,0x00,0x00,0x00,0x40,0x00,0x00,0x00,0x88,0x00)
        if (s.power) b[5] = b[5] or (1 shl 2)
        if (s.econo) b[5] = b[5] or (1 shl 7)
        if (s.light) b[5] = b[5] or (1 shl 6)
        b[6] = (s.mode and 0x0F) or (if (s.health) 1 shl 4 else 0) or (if (s.turbo) 1 shl 5 else 0)
        val whole = s.temp.coerceIn(16,31)
        b[7] = (31 - whole) and 0x0F
        b[8] = (s.fan and 0x07) or ((s.swingV and 0x07) shl 3) or 0x40
        b[12] = (if (s.swingH) 1 shl 3 else 0) or (1 shl 7)
        b[13] = b.take(13).sum() and 0xFF
        val out = ArrayList<Int>(230)
        fun mark(us: Int) { out.add(us) }
        fun space(us: Int) { out.add(us) }
        mark(3000); space(1650)
        for (byte in b) for (bit in 0 until 8) {
            mark(500)
            space(if ((byte shr bit) and 1 == 1) 1050 else 325)
        }
        mark(500); space(20000)
        return out.toIntArray()
    }
}

@Composable
private fun RemoteScreen(hasIr: Boolean, send: (AcState) -> String) {
    var s by remember { mutableStateOf(AcState()) }
    var status by remember { mutableStateOf(if (hasIr) "ИК-ПЕРЕДАТЧИК ГОТОВ" else "ИК-ПЕРЕДАТЧИК НЕ ОБНАРУЖЕН") }
    var scanning by remember { mutableStateOf(false) }
    var scanTemp by remember { mutableIntStateOf(26) }
    fun act(n: AcState) { s=n; status=if(hasIr) send(n) else "ИК-передатчик не найден" }
    LaunchedEffect(scanning, scanTemp) {
        while (scanning) {
            val test = s.copy(power=true, mode=1, temp=scanTemp, fan=0, econo=false, turbo=false)
            s = test
            status = if (hasIr) send(test) + " · тест ${scanTemp} °C" else "ИК-передатчик не найден"
            delay(8000)
            scanTemp = if (scanTemp >= 30) 26 else scanTemp + 1
        }
    }
    val ink=Color(0xFF353535)
    Column(Modifier.fillMaxSize().background(Color(0xFFE8E8E6)).verticalScroll(rememberScrollState()).padding(18.dp), horizontalAlignment=Alignment.CenterHorizontally) {
        Column(Modifier.widthIn(max=390.dp).fillMaxWidth().background(Color(0xFFF8F8F5),RoundedCornerShape(34.dp)).border(1.dp,Color(0xFFD2D2CE),RoundedCornerShape(34.dp)).padding(horizontal=28.dp,vertical=24.dp), horizontalAlignment=Alignment.CenterHorizontally) {
            Column(Modifier.fillMaxWidth().height(142.dp).background(Color(0xFFB9C1B0),RoundedCornerShape(8.dp)).border(5.dp,Color(0xFFE4E4DE),RoundedCornerShape(8.dp)).padding(12.dp),verticalArrangement=Arrangement.SpaceBetween) {
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween) {
                    Text(when(s.mode){3->"❄";1->"☀";2->"💧";7->"FAN";else->"AUTO"},color=ink,fontSize=16.sp)
                    Text(if(s.power)"◉" else "○",color=ink)
                    Text(if(s.econo)"ECO" else "",color=ink,fontWeight=FontWeight.Bold)
                }
                Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.Bottom,horizontalArrangement=Arrangement.Center) {
                    Text(if(s.power)"${s.temp}°" else "--°",color=Color(0xFF252A25),fontSize=54.sp,fontWeight=FontWeight.Light)
                    Text("C",color=ink,fontSize=19.sp,modifier=Modifier.padding(bottom=8.dp))
                }
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween) {
                    Text("ВЕНТ. ${listOf("АВТО","1","2","3","4","5")[s.fan.coerceIn(0,5)]}",color=ink,fontSize=10.sp)
                    Text(if(s.swingV!=0||s.swingH)"↕ КАЧАНИЕ" else "",color=ink,fontSize=10.sp)
                    Text(if(s.turbo)"TURBO" else "",color=ink,fontSize=10.sp)
                }
            }
            Spacer(Modifier.height(18.dp))
            Row(Modifier.fillMaxWidth().height(38.dp),verticalAlignment=Alignment.CenterVertically) {
                RemoteButton("−",Modifier.weight(1f),ink){act(s.copy(temp=(s.temp-1).coerceAtLeast(16)))}
                Text("ECO",Modifier.weight(1.2f).clickable{act(s.copy(econo=!s.econo))},textAlign=TextAlign.Center,color=Color(0xFF32835A),fontSize=13.sp,fontWeight=FontWeight.Bold)
                RemoteButton("+",Modifier.weight(1f),ink){act(s.copy(temp=(s.temp+1).coerceAtMost(31)))}
            }
            Spacer(Modifier.height(14.dp))
            val keys=listOf("⏻" to "ПИТАНИЕ","РЕЖИМ" to "РЕЖИМ","ВЕНТ." to "ВЕНТИЛЯТОР","ТАЙМЕР" to "ТАЙМЕР","↕" to "КАЧАНИЕ ВЕРТ.","↔" to "КАЧАНИЕ ГОРИЗ.","☾" to "СОН","ТУРБО" to "ТУРБО","ЭКРАН" to "ДИСПЛЕЙ","ЗДОРОВЬЕ" to "ЗДОРОВЬЕ")
            keys.chunked(2).forEachIndexed { idx,pair ->
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(34.dp)) {
                    pair.forEach { (symbol,name) ->
                        Column(Modifier.weight(1f),horizontalAlignment=Alignment.CenterHorizontally) {
                            RemoteButton(symbol,Modifier.size(54.dp),ink) {
                                when(name) {
                                    "ПИТАНИЕ"->act(s.copy(power=!s.power))
                                    "РЕЖИМ"->act(s.copy(mode=when(s.mode){8->3;3->1;1->2;2->7;else->8}))
                                    "ВЕНТИЛЯТОР"->act(s.copy(fan=(s.fan+1)%6))
                                    "ТАЙМЕР"->status="Таймер (DRC25)"
                                    "КАЧАНИЕ ВЕРТ."->act(s.copy(swingV=if(s.swingV==0)7 else 0))
                                    "КАЧАНИЕ ГОРИЗ."->act(s.copy(swingH=!s.swingH))
                                    "СОН"->status="Режим сна (DRC25)"
                                    "ТУРБО"->act(s.copy(turbo=!s.turbo))
                                    "ДИСПЛЕЙ"->act(s.copy(light=!s.light))
                                    "ЗДОРОВЬЕ"->act(s.copy(health=!s.health))
                                }
                            }
                            Spacer(Modifier.height(4.dp))
                            Text(name,color=Color(0xFF696969),fontSize=9.sp)
                        }
                    }
                }
                if(idx!=4) Spacer(Modifier.height(13.dp))
            }
            Spacer(Modifier.height(26.dp))
            Text("°DAICHI",color=Color(0xFF777777),fontSize=18.sp,fontWeight=FontWeight.Bold,letterSpacing=1.sp)
        }
        Spacer(Modifier.height(12.dp))
        Button(
            onClick = { act(s.copy(power=true, mode=1, temp=30, fan=0, econo=false, turbo=false)) },
            modifier = Modifier.fillMaxWidth().widthIn(max=390.dp).height(54.dp),
            colors = ButtonDefaults.buttonColors(containerColor=Color(0xFFE87532)),
            shape = RoundedCornerShape(16.dp)
        ) {
            Text("ВКЛЮЧИТЬ ОБОГРЕВ · 30 °C", color=Color.White, fontWeight=FontWeight.Bold)
        }
        Spacer(Modifier.height(10.dp))
        Button(
            onClick = {
                if (scanning) {
                    scanning = false
                    status = "Сканирование остановлено"
                } else {
                    scanTemp = 26
                    scanning = true
                    status = "Поиск обогрева запущен"
                }
            },
            modifier = Modifier.fillMaxWidth().widthIn(max=390.dp).height(50.dp),
            colors = ButtonDefaults.buttonColors(containerColor=if (scanning) Color(0xFFB63D32) else Color(0xFF3D7657)),
            shape = RoundedCornerShape(16.dp)
        ) {
            Text(if (scanning) "ОСТАНОВИТЬ СКАНИРОВАНИЕ" else "НАЧАТЬ ПОИСК ОБОГРЕВА", color=Color.White, fontWeight=FontWeight.Bold)
        }
        if (scanning) {
            Spacer(Modifier.height(8.dp))
            Text("Повтор команды HEAT при 26–30 °C каждые 8 секунд. Когда почувствуешь тёплый воздух, нажми кнопку ниже.", color=Color(0xFF555555), fontSize=11.sp, textAlign=TextAlign.Center)
            Spacer(Modifier.height(8.dp))
            OutlinedButton(onClick = { scanning = false; status = "Обогрев подтверждён пользователем" }, modifier=Modifier.fillMaxWidth().widthIn(max=390.dp)) {
                Text("ОБОГРЕВ ЗАРАБОТАЛ — ОСТАНОВИТЬ")
            }
        }
        Spacer(Modifier.height(10.dp))
        Text(status,color=Color(0xFF555555),fontSize=12.sp,textAlign=TextAlign.Center)
        Text("Оформление и расположение кнопок по оригинальному DRC25. ИК-профиль экспериментальный.",color=Color(0xFF666666),fontSize=10.sp,textAlign=TextAlign.Center,modifier=Modifier.padding(top=6.dp))
    }
}

@Composable
private fun RemoteButton(label:String,modifier:Modifier,ink:Color,onClick:()->Unit) {
    Surface(modifier=modifier.clickable{onClick()},shape=RoundedCornerShape(50),color=Color(0xFFF9F9F6),shadowElevation=2.dp,border=androidx.compose.foundation.BorderStroke(1.dp,Color(0xFFBDBDB8))) {
        Box(contentAlignment=Alignment.Center) { Text(label,color=ink,fontSize=if(label.length>5)9.sp else 13.sp,fontWeight=FontWeight.Medium,textAlign=TextAlign.Center) }
    }
}
