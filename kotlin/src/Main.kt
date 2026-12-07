package ru.slvdev.pmk

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.*

const val API = "https://api.pmkspo.ru/v1/schedule"

data class Lesson(val number: String, val title: String, val room: String, val teacher: String, val time: String)
data class Group(val id: String, val name: String, val lessons: List<Lesson>)

fun parse(text: String): Pair<String, List<Group>> {
    val j = JSONObject(text)
    val s = j.getJSONObject("schedule")
    val groups = s.keys().asSequence().map { id ->
        val g = s.getJSONObject(id)
        val list = mutableListOf<Lesson>()
        for (key in listOf("pair", "klchas")) {
            val a = g.optJSONArray(key) ?: continue
            for (i in 0 until a.length()) {
                val p = a.getJSONObject(i)
                fun f(vararg n: String) = n.firstNotNullOfOrNull { k ->
                    if (p.isNull(k)) null else p.optString(k).ifBlank { null }
                } ?: ""
                list += Lesson(f("number"), f("discipline"), f("auditory_name", "auditory"),
                    f("teacher_name", "teacher"), f("time", "start"))
            }
        }
        Group(id, g.optString("name", id), list)
    }.sortedBy { it.name }.toList()
    return j.optString("date") to groups
}

fun download(url: String): String {
    val c = URL(url).openConnection() as HttpURLConnection
    c.connectTimeout = 12000
    c.readTimeout = 12000
    try { return c.inputStream.bufferedReader().readText() } finally { c.disconnect() }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        setContent { MaterialTheme(colorScheme = darkColorScheme()) { Screen() } }
    }
}

@Composable
fun Screen() {
    val prefs = LocalContext.current.getSharedPreferences("pmk", Context.MODE_PRIVATE)
    var date by remember { mutableStateOf("") } // пусто = день, который отдаёт сервер
    var shown by remember { mutableStateOf("") }
    var groups by remember { mutableStateOf(emptyList<Group>()) }
    var selected by remember { mutableStateOf(prefs.getString("group", "") ?: "") }
    var status by remember { mutableStateOf("") }
    var reload by remember { mutableIntStateOf(0) }
    var menu by remember { mutableStateOf(false) }

    LaunchedEffect(date, reload) {
        status = "Загрузка…"
        groups = emptyList()
        val key = "day$date"
        fun show(text: String) {
            val (d, g) = parse(text)
            check(date.isEmpty() || d == date) { "нет такого дня" }
            shown = d
            groups = g
        }
        try {
            val text = withContext(Dispatchers.IO) { download(if (date.isEmpty()) API else "$API?date=$date") }
            show(text)
            prefs.edit().putString(key, text).apply()
            status = ""
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            val saved = prefs.getString(key, null)
            status = if (saved != null && runCatching { show(saved) }.isSuccess) "Сохранённая копия"
            else "Не удалось загрузить"
        }
    }

    fun move(days: Int) {
        val f = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val c = Calendar.getInstance()
        c.time = f.parse(date.ifEmpty { shown }) ?: Date()
        c.add(Calendar.DATE, days)
        date = f.format(c.time)
    }

    val shift = rememberInfiniteTransition(label = "bg").animateFloat(
        0f, 1f, infiniteRepeatable(tween(9000), RepeatMode.Reverse), label = "shift")
    val group = groups.find { it.id == selected } ?: groups.firstOrNull()
    val glass = Color.White.copy(alpha = 0.09f)

    // градиент читается только при отрисовке, поэтому экран не пересобирается каждый кадр
    Box(Modifier.fillMaxSize().drawBehind {
        drawRect(Color(0xFF0B0B1A))
        drawRect(Brush.radialGradient(listOf(Color(0xAA4F46E5), Color.Transparent),
            Offset(size.width * shift.value, size.height * 0.2f), size.width))
        drawRect(Brush.radialGradient(listOf(Color(0x88DB2777), Color.Transparent),
            Offset(size.width * (1 - shift.value), size.height * 0.8f), size.width))
    }) {
        Column(Modifier.fillMaxSize().systemBarsPadding().padding(16.dp)) {
            Text("Расписание ПМК", color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Bold)
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton({ move(-1) }, enabled = shown.isNotEmpty()) { Text("◀") }
                Text(date.ifEmpty { shown }, color = Color.White)
                TextButton({ move(1) }, enabled = shown.isNotEmpty()) { Text("▶") }
                TextButton({ reload++ }) { Text("Обновить") }
            }
            Box {
                Button({ menu = true }) { Text(group?.name ?: "Группа") }
                DropdownMenu(menu, { menu = false }) {
                    groups.forEach { g ->
                        DropdownMenuItem({ Text(g.name) }, {
                            selected = g.id
                            prefs.edit().putString("group", g.id).apply()
                            menu = false
                        })
                    }
                }
            }
            if (status.isNotEmpty()) Text(status, color = Color.LightGray)
            LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(top = 12.dp)) {
                items(group?.lessons.orEmpty()) { l ->
                    Column(Modifier.fillMaxWidth().background(glass, RoundedCornerShape(20.dp)).padding(16.dp)) {
                        Text("${l.number}  ${l.time}", color = Color(0xFFA5B4FC))
                        Text(l.title, color = Color.White, fontSize = 18.sp)
                        Text(listOf(l.room, l.teacher).filter { it.isNotEmpty() }.joinToString(" · "), color = Color.LightGray)
                    }
                }
            }
        }
    }
}
