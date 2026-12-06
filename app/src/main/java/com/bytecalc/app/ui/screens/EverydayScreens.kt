package com.bytecalc.app.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bytecalc.app.data.Store
import com.bytecalc.app.engine.Fmt
import com.bytecalc.app.ui.components.*
import com.bytecalc.app.ui.theme.*
import kotlinx.coroutines.delay
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.Period
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.random.Random

private fun parseDate(s: String): LocalDate? = runCatching { LocalDate.parse(s.trim()) }.getOrNull()
private val pretty = DateTimeFormatter.ofPattern("EEE, d MMM yyyy")

// ============================================================ Date & time

@Composable
fun DateScreen(onMenu: () -> Unit) {
    var tab by remember { mutableStateOf("Between dates") }
    val today = LocalDate.now().toString()
    ScreenScaffold("Date & time", onMenu = onMenu) { pad ->
        Page(pad) {
            Chips(listOf("Between dates", "Add / subtract", "Age", "Time add"), tab, { tab = it })
            Text("Dates as yyyy-mm-dd (today: $today)", color = TextDim, fontSize = 13.sp)
            when (tab) {
                "Between dates" -> {
                    var a by remember { mutableStateOf(today) }
                    var b by remember { mutableStateOf(LocalDate.now().plusMonths(1).toString()) }
                    Field(a, { a = it }, "From", numeric = false)
                    Field(b, { b = it }, "To", numeric = false)
                    val d1 = parseDate(a); val d2 = parseDate(b)
                    if (d1 == null || d2 == null) ErrorText("Enter valid dates") else {
                        val days = ChronoUnit.DAYS.between(d1, d2)
                        val p = Period.between(minOf(d1, d2), maxOf(d1, d2))
                        var workdays = 0L
                        var d = minOf(d1, d2)
                        if (kotlin.math.abs(days) < 40000) while (d < maxOf(d1, d2)) {
                            if (d.dayOfWeek != DayOfWeek.FRIDAY && d.dayOfWeek != DayOfWeek.SATURDAY) workdays++
                            d = d.plusDays(1)
                        }
                        BigResult("$days days", "${p.years} years, ${p.months} months, ${p.days} days")
                        ResultRows(listOf(
                            "Weeks" to "${Fmt.d(days / 7.0, 6)}", "Hours" to "${days * 24}", "Minutes" to "${days * 1440}",
                            "Working days (Sun–Thu)" to workdays.toString()
                        ))
                    }
                }
                "Add / subtract" -> {
                    var a by remember { mutableStateOf(today) }
                    var y by remember { mutableStateOf("0") }
                    var m by remember { mutableStateOf("0") }
                    var dd by remember { mutableStateOf("30") }
                    var sub by remember { mutableStateOf(false) }
                    Field(a, { a = it }, "Start date", numeric = false)
                    Chips(listOf("Add", "Subtract"), if (sub) "Subtract" else "Add", { sub = it == "Subtract" })
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Field(y, { y = it }, "Years", Modifier.weight(1f)); Field(m, { m = it }, "Months", Modifier.weight(1f)); Field(dd, { dd = it }, "Days", Modifier.weight(1f))
                    }
                    val d = parseDate(a)
                    if (d == null) ErrorText("Enter a valid date") else {
                        val s = if (sub) -1L else 1L
                        val r = d.plusYears(s * (y.toLongOrNull() ?: 0)).plusMonths(s * (m.toLongOrNull() ?: 0)).plusDays(s * (dd.toLongOrNull() ?: 0))
                        BigResult(r.format(pretty), r.toString())
                    }
                }
                "Age" -> {
                    var dob by remember { mutableStateOf("2000-01-01") }
                    var on by remember { mutableStateOf(today) }
                    Field(dob, { dob = it }, "Date of birth", numeric = false)
                    Field(on, { on = it }, "Age on", numeric = false)
                    val b = parseDate(dob); val o = parseDate(on)
                    if (b == null || o == null || b > o) ErrorText("Enter valid dates") else {
                        val p = Period.between(b, o)
                        var next = b.withYear(o.year); if (next < o) next = next.plusYears(1)
                        BigResult("${p.years} years", "${p.months} months, ${p.days} days")
                        ResultRows(listOf(
                            "Total days" to ChronoUnit.DAYS.between(b, o).toString(),
                            "Total months" to ChronoUnit.MONTHS.between(b, o).toString(),
                            "Born on" to b.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.getDefault()),
                            "Next birthday" to "${next.format(pretty)} (in ${ChronoUnit.DAYS.between(o, next)} days)"
                        ))
                    }
                }
                else -> {
                    var times by remember { mutableStateOf("1:30:00 + 0:45:30 + 2:10:15") }
                    Field(times, { times = it }, "h:mm:ss values with + or −", numeric = false)
                    val total = runCatching {
                        var sec = 0L
                        Regex("([+\\-−]?)\\s*(\\d+(?::\\d{1,2}){0,2})").findAll(times).forEach { mt ->
                            val parts = mt.groupValues[2].split(':').map { it.toLong() }
                            val s = when (parts.size) { 3 -> parts[0] * 3600 + parts[1] * 60 + parts[2]; 2 -> parts[0] * 3600 + parts[1] * 60; else -> parts[0] * 3600 }
                            sec += if (mt.groupValues[1] == "-" || mt.groupValues[1] == "−") -s else s
                        }
                        sec
                    }.getOrNull()
                    if (total != null) {
                        val a = kotlin.math.abs(total)
                        BigResult((if (total < 0) "−" else "") + "%d:%02d:%02d".format(a / 3600, a / 60 % 60, a % 60), "${Fmt.d(total / 3600.0, 6)} hours · ${total / 60} minutes")
                    }
                }
            }
        }
    }
}

// ============================================================ CGPA (UGC Bangladesh scale)

private val GRADES = listOf(
    "A+" to 4.00, "A" to 3.75, "A-" to 3.50, "B+" to 3.25, "B" to 3.00, "B-" to 2.75,
    "C+" to 2.50, "C" to 2.25, "D" to 2.00, "F" to 0.00
)

private data class Course(val credit: String, val grade: String)

@Composable
fun CgpaScreen(onMenu: () -> Unit) {
    val courses = remember { mutableStateListOf(Course("3", "A+"), Course("3", "A"), Course("1.5", "A-")) }
    var prevCgpa by remember { mutableStateOf("") }
    var prevCredits by remember { mutableStateOf("") }
    ScreenScaffold("CGPA", onMenu = onMenu, actions = {
        IconButton(onClick = { courses.add(Course("3", "A")) }) { Icon(Icons.Default.Add, "Add course", tint = Yellow) }
    }) { pad ->
        Page(pad) {
            Text("UGC uniform grading (A+ = 4.00 … F = 0.00)", color = TextDim, fontSize = 13.sp)
            courses.forEachIndexed { i, c ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("${i + 1}", color = TextDim, modifier = Modifier.width(20.dp))
                    Field(c.credit, { courses[i] = c.copy(credit = it) }, "Credit", Modifier.weight(1f))
                    Picker("Grade", GRADES.map { it.first }, c.grade, { g -> "$g (${"%.2f".format(GRADES.first { it.first == g }.second)})" },
                        { courses[i] = c.copy(grade = it) }, Modifier.weight(1.3f))
                    IconButton(onClick = { courses.removeAt(i) }) { Icon(Icons.Default.Close, "Remove", tint = TextDim) }
                }
            }
            val valid = courses.mapNotNull { c -> num(c.credit)?.let { cr -> cr to GRADES.first { it.first == c.grade }.second } }
            val credits = valid.sumOf { it.first }
            val points = valid.sumOf { it.first * it.second }
            if (credits > 0) {
                val gpa = points / credits
                BigResult("%.2f".format(gpa), "Term GPA · ${Fmt.d(credits)} credits")
            }
            SectionTitle("Cumulative (optional)")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Field(prevCgpa, { prevCgpa = it }, "Previous CGPA", Modifier.weight(1f))
                Field(prevCredits, { prevCredits = it }, "Credits completed", Modifier.weight(1f))
            }
            val pc = num(prevCgpa); val pcr = num(prevCredits)
            if (pc != null && pcr != null && pcr + credits > 0) {
                BigResult("%.2f".format((pc * pcr + points) / (pcr + credits)), "New CGPA · ${Fmt.d(pcr + credits)} total credits")
            }
        }
    }
}

// ============================================================ Practice

@Composable
fun PracticeScreen(onMenu: () -> Unit) {
    val ctx = LocalContext.current
    val store = remember { Store.get(ctx) }
    var level by remember { mutableStateOf("Easy") }
    var running by remember { mutableStateOf(false) }
    var timeLeft by remember { mutableIntStateOf(60) }
    var score by remember { mutableIntStateOf(0) }
    var wrong by remember { mutableIntStateOf(0) }
    var best by remember { mutableIntStateOf(store.practiceBest) }
    var q by remember { mutableStateOf("" to 0L) }
    var answer by remember { mutableStateOf("") }
    val focus = remember { FocusRequester() }

    fun newQ() {
        val (maxN, ops) = when (level) { "Easy" -> 20 to "+-"; "Medium" -> 50 to "+-×"; else -> 99 to "+-×÷" }
        val op = ops[Random.nextInt(ops.length)]
        var a = Random.nextInt(2, maxN + 1); var b = Random.nextInt(2, maxN + 1)
        q = when (op) {
            '+' -> "$a + $b" to (a + b).toLong()
            '-' -> { if (b > a) { val t = a; a = b; b = t }; "$a − $b" to (a - b).toLong() }
            '×' -> { b = Random.nextInt(2, if (level == "Hard") 20 else 13); "$a × $b" to (a.toLong() * b) }
            else -> { b = Random.nextInt(2, 13); "${a * b} ÷ $b" to a.toLong() }
        }
        answer = ""
    }

    LaunchedEffect(running) {
        if (!running) return@LaunchedEffect
        while (timeLeft > 0) { delay(1000); timeLeft-- }
        running = false
        if (score > best) { best = score; store.practiceBest = score }
    }

    ScreenScaffold("Practice", onMenu = onMenu) { pad ->
        Page(pad) {
            if (!running) {
                Text("60-second mental math. Answer as many as you can.", color = TextDim)
                Chips(listOf("Easy", "Medium", "Hard"), level, { level = it })
                if (timeLeft == 0) BigResult("Score: $score", "Wrong: $wrong · Best: $best")
                else Text("Best score: $best", color = TextDim)
                PrimaryButton(if (timeLeft == 0) "Play again" else "Start", Modifier.fillMaxWidth()) {
                    score = 0; wrong = 0; timeLeft = 60; newQ(); running = true
                }
            } else {
                LinearProgressIndicator(progress = { timeLeft / 60f }, modifier = Modifier.fillMaxWidth(), color = Yellow, trackColor = KeyGrey)
                Row { Text("⏱ $timeLeft s", modifier = Modifier.weight(1f)); Text("✓ $score   ✗ $wrong", color = Yellow) }
                Text(q.first + " = ?", fontSize = 40.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(vertical = 20.dp))
                fun submit() {
                    val a = answer.trim().toLongOrNull() ?: return
                    if (a == q.second) score++ else wrong++
                    newQ()
                }
                OutlinedTextField(
                    value = answer, onValueChange = { s ->
                        answer = s.filter { it.isDigit() || it == '-' }
                        // auto-submit as soon as the answer is right
                        if (answer.toLongOrNull() == q.second) submit()
                    },
                    label = { Text("Answer") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { submit() }),
                    modifier = Modifier.fillMaxWidth().focusRequester(focus),
                    textStyle = LocalTextStyle.current.copy(fontSize = 28.sp),
                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Yellow, cursorColor = Yellow)
                )
                LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
                Text("Correct answers submit automatically. Press Done to skip a wrong one.", color = TextDim, fontSize = 12.sp)
            }
        }
    }
}
