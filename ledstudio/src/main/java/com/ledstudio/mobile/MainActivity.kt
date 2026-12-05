package com.ledstudio.mobile

import android.hardware.usb.UsbManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import java.io.OutputStreamWriter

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
        var status by remember { mutableStateOf("Готово к созданию макета.") }
        var usbStatus by remember { mutableStateOf(readUsbStatus()) }

        val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
            if (uri != null) {
                try {
                    contentResolver.openOutputStream(uri)?.use { out ->
                        OutputStreamWriter(out, Charsets.UTF_8).use {
                            it.write(
                                "LED Studio Mobile project\n" +
                                "CONTROLLER=BX-5U0\nMODE=$mode\nTEXT=$message\n" +
                                "SPEED=${speed.toInt()}\nWIDTH=$width\nHEIGHT=$height\n"
                            )
                        }
                    }
                    status = "Макет сохранён. Это файл проекта, не подтверждённый формат Onbon."
                } catch (e: Exception) {
                    status = "Ошибка сохранения: ${e.message}"
                }
            }
        }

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

            Button(onClick = { save.launch("ledstudio-project.txt") }, modifier = Modifier.fillMaxWidth()) {
                Text("Сохранить проект")
            }

            Card(colors = CardDefaults.cardColors(containerColor = Panel)) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("USB-ДИАГНОСТИКА", color = Red)
                    Text(usbStatus, color = Color.White, fontSize = 13.sp)
                    OutlinedButton(onClick = { usbStatus = readUsbStatus() }, modifier = Modifier.fillMaxWidth()) {
                        Text("Проверить USB ещё раз")
                    }
                    Text(
                        "Важно: BX-5U0 штатно использует USB-порт для USB-накопителя. Этот экран проверяет доступные Android USB-интерфейсы, но не означает, что контроллер уже принимает данные.",
                        color = Color(0xFFFFD6A0), fontSize = 12.sp
                    )
                }
            }

            Card(colors = CardDefaults.cardColors(containerColor = Panel)) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("О СОВМЕСТИМОСТИ", color = Red)
                    Text(
                        "Родной формат Onbon и передача программы на BX-5U0 пока не реализованы. TXT-файл нельзя загрузить на табло как готовую программу. Для следующего этапа нужен Android SDK Onbon и проверка его способа связи с BX-5U0.",
                        color = Color.White, fontSize = 13.sp
                    )
                }
            }
            Text(status, color = Color.LightGray, fontSize = 12.sp)
        }
    }

    private fun readUsbStatus(): String {
        val pm = packageManager
        val hostSupported = pm.hasSystemFeature(PackageManager.FEATURE_USB_HOST)
        val usb = getSystemService(Context.USB_SERVICE) as UsbManager
        val devices = usb.deviceList.values
        val accessories = usb.accessoryList ?: emptyArray()
        return buildString {
            append(if (hostSupported) "Телефон поддерживает USB Host (OTG). " else "Телефон не сообщает поддержку USB Host. ")
            append("USB-устройств, видимых приложению в режиме Host: ${devices.size}. ")
            append("USB Accessory: ${accessories.size}. ")
            if (devices.isEmpty() && accessories.isEmpty()) {
                append("При подключении телефон, вероятно, работает как USB-устройство для внешнего Host. Прямой обмен с BX-5U0 этим способом пока не подтверждён.")
            } else {
                append("Обнаружены USB-интерфейсы. Это ещё не подтверждает совместимость протокола Onbon.")
            }
        }
    }
}
