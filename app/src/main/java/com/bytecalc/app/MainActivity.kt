package com.bytecalc.app

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.bytecalc.app.data.HistoryDb
import com.bytecalc.app.data.Store
import com.bytecalc.app.service.BubbleService
import com.bytecalc.app.ui.components.LocalModeSwipe
import com.bytecalc.app.ui.screens.*
import com.bytecalc.app.ui.theme.*
import kotlinx.coroutines.launch

/** id, title, drawer group */
data class Mode(val id: String, val title: String, val group: String)

val MODES = listOf(
    Mode("calc", "Calculator", "Calculate"),
    Mode("programmer", "Programmer", "Calculate"),
    Mode("notepad", "Notepad", "Calculate"),
    Mode("converter", "Unit converter", "Convert"),
    Mode("currency", "Currency", "Convert"),
    Mode("finance", "Finance & everyday", "Convert"),
    Mode("equation", "Equation solver", "Math"),
    Mode("matrix", "Matrices", "Math"),
    Mode("complex", "Complex numbers", "Math"),
    Mode("stats", "Statistics", "Math"),
    Mode("graph", "Graphing", "Math"),
    Mode("functions", "Variables & functions", "Math"),
    Mode("devtools", "Developer tools", "Engineering"),
    Mode("logic", "Logic & K-map", "Engineering"),
    Mode("constants", "Constants & formulas", "Engineering"),
    Mode("date", "Date & time", "Everyday"),
    Mode("cgpa", "CGPA", "Everyday"),
    Mode("practice", "Practice", "Everyday"),
    Mode("history", "History", "App"),
    Mode("settings", "Settings", "App"),
    Mode("about", "About", "App"),
)

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.BLACK),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.BLACK)
        )
        super.onCreate(savedInstanceState)
        val store = Store.get(this)
        HistoryDb.get(this).clearOlderThan(store.autoClearDays)
        val start = intent?.getStringExtra("screen") ?: "calc"

        setContent {
            ByteCalcTheme {
                Box(Modifier.fillMaxSize().background(Black).systemBarsPadding()) {
                    App(start, onBubble = { startBubble() })
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        applyRefreshRate()
    }

    /** Requests the highest refresh rate (e.g. 120 Hz) the display supports at the current resolution. */
    @Suppress("DEPRECATION")
    fun applyRefreshRate() {
        val d = (if (Build.VERSION.SDK_INT >= 30) display else windowManager.defaultDisplay) ?: return
        val params = window.attributes
        if (Store.get(this).highRefresh) {
            val cur = d.mode
            val best = d.supportedModes
                .filter { it.physicalWidth == cur.physicalWidth && it.physicalHeight == cur.physicalHeight }
                .maxByOrNull { it.refreshRate } ?: return
            params.preferredDisplayModeId = best.modeId
            params.preferredRefreshRate = best.refreshRate
        } else {
            params.preferredDisplayModeId = 0
            params.preferredRefreshRate = 0f
        }
        window.attributes = params
    }

    private fun startBubble() {
        if (!Settings.canDrawOverlays(this)) {
            Toast.makeText(this, "Allow \"Display over other apps\" for ByteCalc, then tap again", Toast.LENGTH_LONG).show()
            startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
            return
        }
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 1)
        }
        ContextCompat.startForegroundService(this, Intent(this, BubbleService::class.java))
        moveTaskToBack(true)
    }
}

@Composable
fun App(start: String, onBubble: () -> Unit) {
    var screen by rememberSaveable { mutableStateOf(start) }
    val drawer = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val openMenu: () -> Unit = { scope.launch { drawer.open() } }
    val home: () -> Unit = { screen = "calc" }

    // swipe order = every mode except History / Settings / About
    val swipeOrder = remember { MODES.filter { it.group != "App" }.map { it.id } }
    val swipeMode: (Int) -> Unit = { dir ->
        val i = swipeOrder.indexOf(screen).let { if (it < 0) 0 else it }
        screen = swipeOrder[(i + dir + swipeOrder.size) % swipeOrder.size]
    }

    BackHandler(enabled = drawer.isOpen) { scope.launch { drawer.close() } }
    BackHandler(enabled = !drawer.isOpen && screen != "calc") { screen = "calc" }

    CompositionLocalProvider(LocalModeSwipe provides swipeMode) {
    ModalNavigationDrawer(
        drawerState = drawer,
        gesturesEnabled = drawer.isOpen,
        drawerContent = {
            ModalDrawerSheet(drawerContainerColor = Color(0xFF0B0B0C), modifier = Modifier.width(300.dp)) {
                Column(Modifier.verticalScroll(rememberScrollState()).padding(vertical = 12.dp)) {
                    Text("ByteCalc", color = Yellow, fontSize = 26.sp, fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp))
                    MODES.groupBy { it.group }.forEach { (group, modes) ->
                        Text(group.uppercase(), color = TextDim, fontSize = 12.sp, modifier = Modifier.padding(start = 24.dp, top = 14.dp, bottom = 4.dp))
                        modes.forEach { md ->
                            NavigationDrawerItem(
                                label = { Text(md.title) },
                                selected = screen == md.id,
                                onClick = { screen = md.id; scope.launch { drawer.close() } },
                                colors = NavigationDrawerItemDefaults.colors(
                                    selectedContainerColor = KeyOp, selectedTextColor = Yellow,
                                    unselectedContainerColor = Color.Transparent, unselectedTextColor = Color.White
                                ),
                                modifier = Modifier.padding(horizontal = 12.dp).height(46.dp)
                            )
                        }
                    }
                    if (BuildConfig.BUBBLE) {
                    Text("TOOLS", color = TextDim, fontSize = 12.sp, modifier = Modifier.padding(start = 24.dp, top = 14.dp, bottom = 4.dp))
                    NavigationDrawerItem(
                        label = { Text("Floating calculator") }, selected = false,
                        onClick = { scope.launch { drawer.close() }; onBubble() },
                        colors = NavigationDrawerItemDefaults.colors(unselectedContainerColor = Color.Transparent, unselectedTextColor = Color.White),
                        modifier = Modifier.padding(horizontal = 12.dp).height(46.dp)
                    )
                    }
                }
            }
        }
    ) {
        when (screen) {
            "calc" -> CalculatorScreen(onMenu = openMenu, onHistory = { screen = "history" })
            "programmer" -> ProgrammerScreen(openMenu)
            "notepad" -> NotepadScreen(openMenu)
            "converter" -> ConverterScreen(openMenu)
            "currency" -> CurrencyScreen(openMenu)
            "finance" -> FinanceScreen(openMenu)
            "equation" -> EquationScreen(openMenu)
            "matrix" -> MatrixScreen(openMenu)
            "complex" -> ComplexScreen(openMenu)
            "stats" -> StatsScreen(openMenu)
            "graph" -> GraphScreen(openMenu)
            "functions" -> FunctionsScreen(openMenu)
            "devtools" -> DevToolsScreen(openMenu)
            "logic" -> LogicScreen(openMenu)
            "constants" -> ConstantsScreen(openMenu, toCalc = home)
            "date" -> DateScreen(openMenu)
            "cgpa" -> CgpaScreen(openMenu)
            "practice" -> PracticeScreen(openMenu)
            "history" -> HistoryScreen(openMenu, toCalc = home)
            "settings" -> SettingsScreen(openMenu)
            "about" -> AboutScreen(openMenu)
            else -> CalculatorScreen(onMenu = openMenu, onHistory = { screen = "history" })
        }
    }
    }
}
