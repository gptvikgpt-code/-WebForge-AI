package com.daichi.remote

import android.content.Context
import android.hardware.ConsumerIrManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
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
    var mode: Int = 3, // TCL112: 1 heat, 2 dry, 3 cool, 7 fan, 8 auto
    var temp: Int = 24,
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
    var state by remember { mutableStateOf(AcState()) }
    var status by remember { mutableStateOf(if (hasIr) "ИК-передатчик обнаружен" else "ИК-передатчик не обнаружен") }
    fun transmit(next: AcState) {
        state = next
        if (hasIr) { status = send(next) }
        else status = "На телефоне не обнаружен ИК-передатчик"
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text("DAICHI EVEREST", style = MaterialTheme.typography.headlineSmall)
        Text("Пульт DRC25 • экспериментальная версия", style = MaterialTheme.typography.bodyMedium)
        Spacer(Modifier.height(18.dp))
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(if (state.power) "ВКЛЮЧЁН" else "ВЫКЛЮЧЕН", style = MaterialTheme.typography.titleMedium)
                Text("${state.temp}°C", style = MaterialTheme.typography.displayLarge)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Button(onClick = { transmit(state.copy(temp = (state.temp-1).coerceAtLeast(16))) }) { Text("−") }
                    Spacer(Modifier.width(20.dp))
                    Button(onClick = { transmit(state.copy(temp = (state.temp+1).coerceAtMost(31))) }) { Text("+") }
                }
                Spacer(Modifier.height(12.dp))
                Button(onClick = { transmit(state.copy(power = !state.power)) }, modifier = Modifier.fillMaxWidth()) {
                    Text(if (state.power) "⏻ Выключить" else "⏻ Включить")
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        Text("Режим работы", style = MaterialTheme.typography.titleMedium)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("Авто" to 8, "Холод" to 3, "Тепло" to 1, "Осуш." to 2, "Вент." to 7).forEach { (label, value) ->
                Button(onClick = { transmit(state.copy(mode=value)) }, modifier=Modifier.weight(1f), contentPadding=PaddingValues(2.dp)) { Text(label) }
            }
        }
        Spacer(Modifier.height(12.dp))
        Text("Скорость вентилятора")
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("Авто" to 0,"Низкая" to 2,"Средняя" to 3,"Высокая" to 5).forEach { (label,value) ->
                OutlinedButton(onClick={transmit(state.copy(fan=value))}, modifier=Modifier.weight(1f), contentPadding=PaddingValues(2.dp)) { Text(label) }
            }
        }
        Spacer(Modifier.height(10.dp))
        listOf(
            Triple("Турбо", state.turbo) { v: Boolean -> state.copy(turbo=v) },
            Triple("Эко", state.econo) { v: Boolean -> state.copy(econo=v) },
            Triple("Ионизация", state.health) { v: Boolean -> state.copy(health=v) },
            Triple("Подсветка", state.light) { v: Boolean -> state.copy(light=v) },
            Triple("Вертикальные жалюзи", state.swingV != 0) { v: Boolean -> state.copy(swingV=if(v) 7 else 0) },
            Triple("Горизонтальные жалюзи", state.swingH) { v: Boolean -> state.copy(swingH=v) }
        ).forEach { (label, checked, update) ->
            Row(Modifier.fillMaxWidth(), verticalAlignment=Alignment.CenterVertically) {
                Text(label, Modifier.weight(1f))
                Switch(checked=checked, onCheckedChange={transmit(update(it))})
            }
        }
        Spacer(Modifier.height(12.dp))
        Text(status, style=MaterialTheme.typography.bodySmall)
        Spacer(Modifier.height(10.dp))
        Text("Важно: протокол TCL112AC выбран как экспериментальный профиль. Совместимость именно с DRC25/DA35EVQ1 пока не подтверждена. Если кондиционер не реагирует, это не неисправность телефона — потребуется уточнить ИК-протокол.", style=MaterialTheme.typography.bodySmall)
    }
}