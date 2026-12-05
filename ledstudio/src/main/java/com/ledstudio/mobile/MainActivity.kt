package com.ledstudio.mobile

import android.content.Context
import android.content.pm.PackageManager
import android.hardware.usb.UsbManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val Bg = Color(0xFF101216)
private val Panel = Color(0xFF1C2027)
private val Red = Color(0xFFFF3434)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(primary = Red, background = Bg, surface = Panel)) {
                Editor()
            }
        }
    }

    @Composable
    fun Editor() {
        var message by remember { mutableStateOf("ДОБРО ПОЖАЛОВАТЬ!") }
        var speed by remember { mutableFloatStateOf(3f) }
        var width by remember { mutableStateOf("128") }
        var height by remember { mutableStateOf("16") }
        var mode by remember { mutableStateOf("Бегущая строка") }
        var usbStatus by remember { mutableStateOf(scanUsb()) }
        var actionStatus by remember { mutableStateOf("Безопасная диагностика USB Gadget. Системные настройки не меняются.") }
        var gadgetStatus by remember { mutableStateOf(scanGadgetSupport()) }

        Column(
            Modifier.fillMaxSize().background(Bg).verticalScroll(rememberScrollState()).padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text("LED STUDIO", color = Red, fontSize = 25.sp)
            Text("MOBILE • ONBON BX-5U0", color = Color.LightGray, fontSize = 12.sp)

            Card(colors = CardDefaults.cardColors(containerColor = Panel)) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("ПРЕДПРОСМОТР", color = Color.LightGray, fontSize = 12.sp)
                    Canvas(Modifier.fillMaxWidth().height(100.dp).background(Color.Black, RoundedCornerShape(8.dp))) {
                        val paint = android.graphics.Paint().apply {
                            color = android.graphics.Color.RED
                            textSize = 34f
                            typeface = android.graphics.Typeface.DEFAULT_BOLD
                        }
                        drawContext.canvas.nativeCanvas.drawText(message.take(24), 8f, size.height / 2 + 12f, paint)
                    }
                    Text("Предпросмотр макета на телефоне.", color = Color.Gray, fontSize = 11.sp)
                }
            }

            Text("Текст сообщения", color = Color.White)
            BasicTextField(
                value = message,
                onValueChange = { message = it },
                modifier = Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(10.dp)).padding(14.dp),
                textStyle = androidx.compose.ui.text.TextStyle(color = Color.White, fontSize = 18.sp),
                decorationBox = { inner ->
                    if (message.isEmpty()) Text("Введите текст…", color = Color.Gray)
                    inner()
                }
            )

            Text("Режим", color = Color.White)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("Бегущая строка", "Статика", "Мигание").forEach {
                    FilterChip(selected = mode == it, onClick = { mode = it }, label = { Text(it) })
                }
            }

            Text("Скорость: ${speed.toInt()}", color = Color.White)
            Slider(value = speed, onValueChange = { speed = it }, valueRange = 1f..10f)

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(value = width, onValueChange = { width = it.filter(Char::isDigit) },
                    label = { Text("Ширина px") }, modifier = Modifier.weight(1f))
                OutlinedTextField(value = height, onValueChange = { height = it.filter(Char::isDigit) },
                    label = { Text("Высота px") }, modifier = Modifier.weight(1f))
            }

            Card(colors = CardDefaults.cardColors(containerColor = Panel)) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("ПРОВЕРКА ЭМУЛЯЦИИ ФЛЕШКИ", color = Red)
                    Text(gadgetStatus, color = Color.White, fontSize = 13.sp)
                    Button(onClick = { gadgetStatus = scanGadgetSupport() }, modifier = Modifier.fillMaxWidth()) {
                        Text("ПРОВЕРИТЬ USB MASS STORAGE")
                    }
                    Text(
                        "Это только безопасная диагностика. Приложение не включает USB Gadget, не записывает в системные разделы и не отправляет данные на контроллер.",
                        color = Color(0xFFFFD6A0), fontSize = 12.sp
                    )
                }
            }

            Card(colors = CardDefaults.cardColors(containerColor = Panel)) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("USB-ДИАГНОСТИКА", color = Red)
                    Text(usbStatus, color = Color.White, fontSize = 13.sp)
                    OutlinedButton(
                        onClick = { usbStatus = scanUsb(); actionStatus = "Проверка завершена. Смотри список USB-устройств выше." },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("ПРОВЕРИТЬ USB") }
                }
            }

            Card(colors = CardDefaults.cardColors(containerColor = Panel)) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("РЕЗУЛЬТАТ ДЕЙСТВИЯ", color = Red)
                    Text(actionStatus, color = Color.White, fontSize = 13.sp)
                }
            }

            Card(colors = CardDefaults.cardColors(containerColor = Panel)) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("ВАЖНО О BX-5U0", color = Red)
                    Text(
                        "USB-порт BX-5U0 работает как вход для USB-флешки. Телефон в режиме MTP не становится флешкой, а Android не предоставляет обычным приложениям режим USB Mass Storage для эмуляции накопителя. Поэтому эта версия диагностирует соединение, но пока не передаёт программу и не читает внутреннюю память контроллера.",
                        color = Color(0xFFFFD6A0), fontSize = 12.sp
                    )
                }
            }
        }
    }

    private fun scanUsb(): String {
        val checked = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date())
        val pm = packageManager
        val hostSupported = pm.hasSystemFeature(PackageManager.FEATURE_USB_HOST)
        val usb = getSystemService(Context.USB_SERVICE) as UsbManager
        val devices = usb.deviceList.values.toList()
        val accessories = usb.accessoryList ?: emptyArray()
        return buildString {
            append("Проверено: $checked\n")
            append(if (hostSupported) "USB Host/OTG на телефоне поддерживается.\n" else "USB Host/OTG не заявлен устройством.\n")
            append("USB-устройств, найденных телефоном как Host: ${devices.size}.\n")
            devices.forEachIndexed { index, device ->
                append("${index + 1}) ${device.deviceName}: VID=${device.vendorId}, PID=${device.productId}, интерфейсов=${device.interfaceCount}\n")
            }
            append("USB Accessory: ${accessories.size}.\n")
            if (devices.isEmpty() && accessories.isEmpty()) {
                append("Телефон не видит подключённый контроллер как USB-устройство. При данной схеме BX-5U0, вероятно, выступает USB Host и ожидает накопитель.")
            } else {
                append("Устройство обнаружено, но протокол Onbon для него ещё не установлен.")
            }
        }
    }

    private fun scanGadgetSupport(): String {
        val paths = listOf(
            "/config/usb_gadget/g1/functions",
            "/sys/kernel/config/usb_gadget/g1/functions",
            "/sys/class/android_usb/android0/functions"
        )
        val found = mutableListOf<String>()
        val inaccessible = mutableListOf<String>()
        for (path in paths) {
            try {
                val file = java.io.File(path)
                if (file.exists() && file.canRead()) {
                    val value = if (file.isDirectory) file.list()?.joinToString() ?: "(пусто)" else file.readText().trim()
                    found.add("$path → $value")
                } else if (file.exists()) {
                    inaccessible.add(path)
                }
            } catch (_: Exception) {
                inaccessible.add(path)
            }
        }
        val hasMassStorage = found.any { it.contains("mass_storage", ignoreCase = true) }
        return buildString {
            append("Проверка системных интерфейсов USB Gadget.\n")
            if (hasMassStorage) {
                append("НАЙДЕНА запись mass_storage в доступном системном интерфейсе.\n")
                append(found.joinToString("\n"))
                append("\nЭто ещё не означает, что APK имеет право включить режим накопителя.")
            } else if (found.isNotEmpty()) {
                append("В доступных системных интерфейсах mass_storage не найден.\n")
                append(found.joinToString("\n"))
                append("\nШтатная эмуляция флешки этим приложением не подтверждена.")
            } else {
                append("Системные интерфейсы USB Gadget недоступны для чтения обычному приложению.\n")
                append("Это ограничение доступа Android; результат НЕ доказывает, что функция отсутствует в ядре.")
            }
            if (inaccessible.isNotEmpty()) append("\nЗакрытые для чтения пути: " + inaccessible.joinToString())
        }
    }
}
