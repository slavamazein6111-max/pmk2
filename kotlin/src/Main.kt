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
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextGeometricTransform
import androidx.compose.ui.text.style.TextOverflow
import kotlinx.coroutines.delay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.*

const val API = "https://api.pmkspo.ru/v1/schedule"

data class Lesson(val number: String, val title: String, val room: String, val teacher: String, val time: String, val group: String,
    val pair: Boolean = true, val changed: Boolean = false, val note: String = "")
data class Group(val id: String, val name: String, val lessons: List<Lesson>, val message: String = "")

fun parse(text: String): Triple<String, List<Group>, String> {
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
                    f("teacher_name", "teacher"), f("time", "start"), g.optString("name", id),
                    key == "pair", f("status").let { it.isNotEmpty() && it != "1" },
                    listOf(f("progress"), f("message")).filter { it.isNotEmpty() }.joinToString(" · "))
            }
        }
        Group(id, g.optString("name", id), list, if (g.isNull("message")) "" else g.optString("message"))
    }.sortedBy { it.name }.toList()
    return Triple(j.optString("date"), groups, if (j.isNull("message")) "" else j.optString("message"))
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

val Bg = Color(0xFF0B0405)
val Accent = Color(0xFFFF5A5F)
val Muted = Color.White.copy(alpha = 0.58f)

fun range(t: String): Pair<Int, Int>? {
    val n = Regex("(\\d{1,2})[:.](\\d{2})").findAll(t)
        .map { it.groupValues[1].toInt() * 60 + it.groupValues[2].toInt() }.toList()
    return if (n.size >= 2) n.first() to n.last() else null
}
fun clock(m: Int) = "%d:%02d".format(m / 60, m % 60)
fun day(s: String): Date? = runCatching { SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(s) }.getOrNull()
fun format(d: Date, p: String): String = SimpleDateFormat(p, Locale("ru")).format(d)

@Composable
fun Pill(text: String, on: Boolean, modifier: Modifier, click: () -> Unit) {
    Box(modifier.clip(RoundedCornerShape(99.dp)).background(if (on) Color.White else Color.Transparent)
        .clickable(onClick = click).padding(vertical = 9.dp), contentAlignment = Alignment.Center) {
        Text(text, color = if (on) Bg else Color.White, fontSize = 13.sp, maxLines = 1)
    }
}

@Composable
fun Chip(text: String, outline: Boolean) {
    val shape = RoundedCornerShape(9.dp)
    val look = if (outline) Modifier.border(1.dp, Color.White.copy(alpha = 0.25f), shape)
        else Modifier.background(Color.White.copy(alpha = 0.1f), shape)
    Text(text, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold,
        modifier = look.padding(horizontal = 8.dp, vertical = 4.dp))
}

@Composable
fun LessonRow(l: Lesson, mode: Int, today: Boolean, now: Int, next: Boolean = false) {
    val r = range(l.time)
    val live = today && r != null && now >= r.first && now < r.second
    val past = today && r != null && now >= r.second
    val shape = RoundedCornerShape(22.dp)
    val fill = when {
        live && !l.pair -> Modifier.background(Accent.copy(alpha = 0.18f)).border(1.dp, Accent, shape)
        l.pair -> Modifier.background(Brush.linearGradient(listOf(Color.White.copy(alpha = 0.19f), Color.White.copy(alpha = 0.07f))))
            .border(1.dp, Color.White.copy(alpha = 0.14f), shape)
            .drawBehind { drawRect(Accent, size = Size(4.dp.toPx(), size.height)) }
        else -> Modifier.drawBehind {
            drawRoundRect(Color.White.copy(alpha = 0.22f), cornerRadius = CornerRadius(22.dp.toPx()),
                style = Stroke(1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 10f))))
        }
    }
    // линия времени с точкой
    Row(Modifier.fillMaxWidth().alpha(if (past) 0.4f else 1f).drawBehind {
        val x = 52.dp.toPx()
        drawLine(Color.White.copy(alpha = 0.12f), Offset(x, 0f), Offset(x, size.height + 12.dp.toPx()), 2.dp.toPx())
        drawCircle(if (live) Accent else Color.Gray, 5.dp.toPx(), Offset(x, 20.dp.toPx()))
    }) {
        Column(Modifier.width(63.dp).padding(top = 11.dp)) {
            Text(r?.let { clock(it.first) } ?: l.number, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            if (r != null) Text(clock(r.second), color = Muted, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp, start = 6.dp))
        }
        Column(Modifier.weight(1f).clip(shape).then(fill).padding(horizontal = 18.dp, vertical = if (l.pair) 16.dp else 13.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(l.title, color = if (l.pair || live) Color.White else Muted,
                fontSize = if (l.pair) 18.sp else 15.sp, fontWeight = if (l.pair) FontWeight.Bold else FontWeight.Medium)
            val badge = listOfNotNull(if (live) "ИДЁТ" else if (next) "ДАЛЕЕ" else null,
                if (l.changed) "ИЗМЕНЕНИЕ" else null).joinToString(" · ")
            if (badge.isNotEmpty()) Text(badge, color = Accent, fontSize = 11.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.background(if (live) Color.White else Accent.copy(alpha = 0.2f), RoundedCornerShape(8.dp))
                    .padding(horizontal = 9.dp, vertical = 3.dp))
            val who = when (mode) { 0 -> l.teacher; 1 -> l.group; else -> listOf(l.group, l.teacher).filter { it.isNotEmpty() }.joinToString(" · ") }
            val room = if (mode == 2) "" else l.room
            if (room.isNotEmpty() || who.isNotEmpty()) Row(verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                if (room.isNotEmpty()) Chip(room, true)
                Text(who, color = Muted, fontSize = 14.sp)
            }
            // половинки: две равные части с перерывом 5 минут
            if (l.pair && r != null && r.second - r.first >= 60) {
                val half = (r.second - r.first - 5) / 2
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    Chip("${clock(r.first)}–${clock(r.first + half)}", false)
                    Text("5 мин", color = Muted, fontSize = 11.sp)
                    Chip("${clock(r.second - half)}–${clock(r.second)}", false)
                }
            }
            if (l.note.isNotEmpty()) Text(l.note, color = Muted, fontSize = 13.sp)
            if (live && r != null) LinearProgressIndicator(
                progress = { (now - r.first).toFloat() / (r.second - r.first).coerceAtLeast(1) },
                modifier = Modifier.fillMaxWidth().height(3.dp), color = Color.White)
        }
    }
}

@Composable
fun Screen() {
    val prefs = LocalContext.current.getSharedPreferences("pmk", Context.MODE_PRIVATE)
    var date by remember { mutableStateOf("") }
    var shown by remember { mutableStateOf("") }
    var groups by remember { mutableStateOf(emptyList<Group>()) }
    var favorite by remember { mutableStateOf(prefs.getString("favorite", "") ?: "") }
    var mode by remember { mutableIntStateOf(favorite.substringBefore(":").toIntOrNull() ?: prefs.getInt("mode", 0)) }
    var selected by remember { mutableStateOf(if (favorite.isNotEmpty()) favorite.substringAfter(":") else prefs.getString("ent$mode", "") ?: "") }
    var status by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }
    var reload by remember { mutableIntStateOf(0) }
    var menu by remember { mutableStateOf(false) }
    var tick by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { delay(15000); tick = System.currentTimeMillis() } }

    LaunchedEffect(date, reload) {
        status = "Загрузка…"
        groups = emptyList()
        val key = "day$date"
        fun show(text: String) {
            val (d, g, m) = parse(text)
            check(date.isEmpty() || d == date) { "нет такого дня" }
            shown = d
            groups = g
            message = m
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

    val all = groups.flatMap { it.lessons }
    val names = when (mode) {
        0 -> groups.map { it.name }
        1 -> all.map { it.teacher }
        else -> all.map { it.room }
    }.filter { it.isNotEmpty() }.distinct().sorted()
    val name = if (selected in names) selected else names.firstOrNull() ?: ""
    val lessons = all.filter { name == when (mode) { 0 -> it.group; 1 -> it.teacher; else -> it.room } }
        .sortedBy { range(it.time)?.first ?: 9999 }
    val cal = Calendar.getInstance().apply { timeInMillis = tick }
    val now = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
    val today = format(cal.time, "yyyy-MM-dd")
    val base = date.ifEmpty { shown }

    // большие перерывы (от 20 минут) и окна между парами
    val rows = mutableListOf<Lesson>()
    var end: Int? = null
    for (l in lessons) {
        val r = range(l.time)
        val e = end
        if (e != null && r != null && r.first - e >= 20) {
            val g = r.first - e
            val label = if (mode == 2) "Свободно" else if (g >= 60) "Окно" else "Перерыв"
            val length = if (g < 60) "$g мин" else "${g / 60} ч ${g % 60} мин"
            rows += Lesson("", "$label · $length", "", "", "${clock(e)}-${clock(r.first)}", "", pair = false)
        }
        rows += l
        if (r != null) end = maxOf(end ?: 0, r.second)
    }
    val nextLesson = if (base == today) lessons.firstOrNull { (range(it.time)?.first ?: -1) > now } else null
    val count = lessons.count { it.pair }
    val word = if (count == 1) "пара" else if (count in 2..4) "пары" else "пар"
    val notes = listOf(message, if (mode == 0) groups.find { it.name == name }?.message ?: "" else "")
        .filter { it.isNotEmpty() }

    val shift = rememberInfiniteTransition(label = "bg").animateFloat(
        0f, 1f, infiniteRepeatable(tween(9000), RepeatMode.Reverse), label = "shift")
    Box(Modifier.fillMaxSize().drawBehind {
        drawRect(Bg)
        drawRect(Brush.radialGradient(listOf(Color(0xFFEA3A30), Color.Transparent),
            Offset(size.width * 0.35f * shift.value, size.height), size.width * 1.2f))
        drawRect(Brush.radialGradient(listOf(Color(0xFFA3206F), Color.Transparent),
            Offset(size.width * (1f - 0.35f * shift.value), size.height * 0.95f), size.width))
    }) {
        Column(Modifier.fillMaxSize().systemBarsPadding().padding(horizontal = 16.dp)) {
            Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Расписание ", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                Text("ПМК", color = Accent, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                Text("BETA", color = Accent, fontSize = 10.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(start = 8.dp).background(Accent.copy(alpha = 0.2f), RoundedCornerShape(99.dp))
                        .padding(horizontal = 7.dp, vertical = 2.dp))
                Spacer(Modifier.weight(1f))
                TextButton({ reload++ }) { Text("⟳", color = Color.White, fontSize = 22.sp) }
                Pill("Сегодня", true, Modifier.width(80.dp)) { date = today; reload++ }
            }
            Row(Modifier.fillMaxWidth().background(Color.White.copy(alpha = 0.1f), RoundedCornerShape(99.dp)).padding(3.dp)) {
                listOf("Группа", "Преподаватель", "Аудитория").forEachIndexed { i, t ->
                    Pill(t, mode == i, Modifier.weight(1f)) {
                        mode = i
                        selected = prefs.getString("ent$i", "") ?: ""
                        prefs.edit().putInt("mode", i).apply()
                    }
                }
            }
            val start = day(base)
            if (start != null) key(base) {
                LazyRow(Modifier.padding(vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    items((-2..10).toList()) { n ->
                        val d = Calendar.getInstance().apply { time = start; add(Calendar.DATE, n) }.time
                        val id = format(d, "yyyy-MM-dd")
                        val on = id == base
                        val color = if (on) Bg else Color.White
                        Column(Modifier.width(46.dp).clip(RoundedCornerShape(16.dp))
                            .background(if (on) Color.White else Color.Transparent)
                            .clickable { date = id }.padding(vertical = 9.dp),
                            horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(format(d, "EE").uppercase(), color = color.copy(alpha = 0.6f), fontSize = 11.sp)
                            Text(format(d, "d"), color = color, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
            HorizontalDivider(color = Color.White.copy(alpha = 0.15f))
            Box(Modifier.padding(top = 20.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(name.ifEmpty { "…" } + " ⌄", color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        style = TextStyle(fontSize = 30.sp, fontWeight = FontWeight.Black,
                            textGeometricTransform = TextGeometricTransform(scaleX = 1.12f)),
                        modifier = Modifier.weight(1f, fill = false).clickable { menu = true })
                    Text(if (favorite == "$mode:$name") "★" else "☆", color = Color(0xFFF5A623), fontSize = 28.sp,
                        modifier = Modifier.padding(start = 14.dp).clickable {
                            favorite = "$mode:$name"
                            prefs.edit().putString("favorite", favorite).putInt("mode", mode).putString("ent$mode", name).apply()
                        })
                }
                DropdownMenu(menu, { menu = false }) {
                    names.forEach { n ->
                        DropdownMenuItem({ Text(n) }, {
                            selected = n
                            prefs.edit().putString("ent$mode", n).apply()
                            menu = false
                        })
                    }
                }
            }
            Text(status.ifEmpty { day(base)?.let { format(it, "EEEE, d MMMM") } ?.plus(if (count > 0) " · $count $word" else "")
                ?.plus(lessons.filter { it.pair }.mapNotNull { range(it.time) }.let { p ->
                    if (p.isEmpty()) "" else " · ${clock(p.first().first)}–${clock(p.last().second)}" }) ?: "" },
                color = Muted, fontSize = 14.sp, modifier = Modifier.padding(bottom = 16.dp))
            LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp), contentPadding = PaddingValues(bottom = 24.dp)) {
                items(notes) {
                    Text(it, color = Color.White, fontSize = 14.sp, modifier = Modifier.fillMaxWidth()
                        .background(Accent.copy(alpha = 0.24f), RoundedCornerShape(24.dp)).padding(16.dp))
                }
                items(rows) { LessonRow(it, mode, base == today, now, it === nextLesson) }
                if (lessons.isEmpty() && status.isEmpty()) item { Text("Пар нет", color = Muted) }
            }
        }
    }
}
