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
        var actionStatus by remember { mutableStateOf("Подключи BX-5U0 кабелем и нажми «Проверить USB».") }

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

            Button(
                onClick = {
                    usbStatus = scanUsb()
                    actionStatus = sendAttempt(usbStatus, message, mode, speed.toInt(), width, height)
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("ОТПРАВИТЬ НА ТАБЛО")
            }

            OutlinedButton(
                onClick = {
                    usbStatus = scanUsb()
                    actionStatus = "BX-5U0 не предоставляет внутреннюю память как USB-диск. Его USB-разъём принимает внешний USB-накопитель и импортирует программу; прочитать список программ из памяти контроллера через этот порт нельзя."
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("ПРОЧИТАТЬ ПАМЯТЬ ТАБЛО")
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

    private fun sendAttempt(
        usbStatus: String,
        text: String,
        mode: String,
        speed: Int,
        width: String,
        height: String
    ): String {
        val usb = getSystemService(Context.USB_SERVICE) as UsbManager
        if (usb.deviceList.isEmpty()) {
            return "ОТПРАВКА НЕ ВЫПОЛНЕНА. Android не обнаружил BX-5U0 как USB-устройство в режиме Host. Контроллер BX-5U0 ожидает USB-накопитель, а подключённый телефон работает как MTP-устройство. Данные на табло не отправлены. Текст сохранён в поле редактора, ничего не изменено на контроллере."
        }
        return "USB-устройство найдено, но отправка остановлена: в приложении ещё нет подтверждённого протокола Onbon BX-5U0 и генератора родного файла программы. Ничего не отправлено. Найденное устройство: ${usb.deviceList.values.first().deviceName}."
    }
}
