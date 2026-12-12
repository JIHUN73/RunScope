package app.runscope.mobile.ui

import androidx.core.content.edit
import androidx.compose.animation.fadeIn
import androidx.compose.ui.platform.LocalContext
import androidx.compose.animation.fadeOut
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import app.runscope.mobile.R
import app.runscope.mobile.RunViewModel
import app.runscope.mobile.data.SampleReport
import app.runscope.mobile.data.SampleReports

private enum class Tab(val route: String, val label: String, val icon: Int) {
    HOME("home", "홈", R.drawable.ic_home),
    PREPARE("prepare", "영상 준비", R.drawable.ic_focus),
    REPORT("report", "리포트", R.drawable.ic_report),
    SETTINGS("settings", "설정", R.drawable.ic_settings),
}

private enum class Sheet { GUIDE, REPORTS }

private const val savedRoute = "saved/{id}"
private const val compareRoute = "compare/{first}/{second}"
private const val sampleRoute = "sample/{reportId}"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun RunScopeApp(model: RunViewModel) {
    val context = LocalContext.current
    val illustration = rememberIllustration()
    val prefs = remember { context.getSharedPreferences("display", 0) }
    var intro by rememberSaveable { mutableStateOf(!prefs.getBoolean("introSeen", false)) }
    val nav = rememberNavController()
    val entry by nav.currentBackStackEntryAsState()
    val route = entry?.destination?.route ?: Tab.HOME.route
    val active = Tab.entries.firstOrNull { it.route == route }
    var sheet by rememberSaveable { mutableStateOf<Sheet?>(null) }

    fun selectTab(tab: Tab) {
        if (tab == active) return
        if (tab == Tab.HOME) {
            nav.popBackStack(Tab.HOME.route, inclusive = false)
        } else {
            nav.navigate(tab.route) {
                popUpTo(Tab.HOME.route)
                launchSingleTop = true
            }
        }
    }

    fun openSample(report: SampleReport) {
        sheet = null
        nav.navigate("sample/${report.id}") { launchSingleTop = true }
    }

    if (intro) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Box(Modifier.safeDrawingPadding()) {
                WelcomeScreen(model.isDemo) {
                    prefs.edit { putBoolean("introSeen", true) }
                    intro = false
                }
            }
        }
        return
    }

    Scaffold(
        modifier = Modifier.imePadding().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopBar(
                active = active, route = route, onBack = { nav.popBackStack() },
                onGuide = { sheet = Sheet.GUIDE }, onReports = { sheet = Sheet.REPORTS },
            )
        },
        bottomBar = { TabBar(active, ::selectTab) },
    ) { padding ->
        NavHost(
            navController = nav, startDestination = Tab.HOME.route,
            modifier = Modifier.padding(padding).consumeWindowInsets(padding),
            enterTransition = { fadeIn(tween(140)) }, exitTransition = { fadeOut(tween(100)) },
        ) {
            composable(Tab.HOME.route) {
                HomeScreen(model, { selectTab(Tab.PREPARE) },
                    { nav.navigate("saved/$it") }, { openSample(illustration.first) })
            }
            composable(Tab.SETTINGS.route) {
                SettingsScreen(model, { sheet = Sheet.GUIDE }, { intro = true })
            }
            composable(Tab.PREPARE.route) {
                PrepareScreen(model, onGuide = { sheet = Sheet.GUIDE }, onExample = { sheet = Sheet.REPORTS },
                    onReport = { nav.navigate("saved/$it") })
            }
            composable(Tab.REPORT.route) {
                HistoryScreen(model, onPrepare = { selectTab(Tab.PREPARE) },
                    onOpen = { nav.navigate("saved/$it") },
                    onCompare = { first, second -> nav.navigate("compare/$first/$second") })
            }
            composable(savedRoute) { destination ->
                val id = destination.arguments?.getString("id")?.toLongOrNull()
                val record = model.records?.find { it.id == id }
                if (record != null) {
                    SampleReportScreen(remember(record) { record.asReport() }, record)
                } else MissingRecord(model)
            }
            composable(compareRoute) { destination ->
                val ids = destination.arguments
                val first = model.records?.find { it.id == ids?.getString("first")?.toLongOrNull() }
                val second = model.records?.find { it.id == ids?.getString("second")?.toLongOrNull() }
                if (first != null && second != null) CompareScreen(first, second)
                else MissingRecord(model)
            }
            composable(sampleRoute) { sampleEntry ->
                val id = sampleEntry.arguments?.getString("reportId")
                if (id == illustration.first.id) SampleReportScreen(illustration.first, illustration.second)
                else SampleReportScreen(SampleReports.find(id))
            }
        }
    }

    sheet?.let { visible ->
        ModalBottomSheet(
            onDismissRequest = { sheet = null },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = Color.White,
        ) {
            when (visible) {
                Sheet.GUIDE -> GuideSheet(onClose = { sheet = null })
                Sheet.REPORTS -> ReportsSheet(entry?.arguments?.getString("reportId"), ::openSample)
            }
        }
    }
}

@Composable
private fun MissingRecord(model: RunViewModel) {
    Page {
        if (model.records == null && model.storageError == null) LinearProgressIndicator()
        else Text(model.storageError ?: "삭제된 기록이에요.")
    }
}

@Composable
private fun TopBar(active: Tab?, route: String, onBack: () -> Unit, onGuide: () -> Unit, onReports: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top))
            .heightIn(min = 62.dp).padding(start = if (active != null) 20.dp else 6.dp, end = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (active == Tab.HOME) {
            Box(
                Modifier.size(33.dp).background(MaterialTheme.colorScheme.primary, RoundedCornerShape(10.dp)),
                contentAlignment = Alignment.Center,
            ) { Image(painterResource(R.drawable.run_mark), null, Modifier.size(27.dp)) }
            Spacer(Modifier.width(8.dp))
            Text("RunScope", fontSize = 24.sp, fontWeight = FontWeight.Black, fontStyle = FontStyle.Italic,
                letterSpacing = (-1.3).sp, color = Ink)
        } else {
            if (active == null) IconButton(onClick = onBack) { Glyph(R.drawable.ic_back, "뒤로 가기") }
            val title = when (active) {
                null -> when (route) {
                    savedRoute -> "저장한 리포트"
                    compareRoute -> "기록 비교"
                    else -> "예시 리포트"
                }
                Tab.REPORT -> "내 리포트"
                else -> active.label
            }
            Text(title, style = MaterialTheme.typography.titleMedium, color = Ink)
        }
        Spacer(Modifier.weight(1f))
        if (route == sampleRoute) {
            TextButton(onClick = onReports) {
                Text("리포트 선택", style = MaterialTheme.typography.labelMedium)
                Spacer(Modifier.width(3.dp))
                Glyph(R.drawable.ic_down, tint = LocalContentColor.current, size = 15.dp)
            }
        } else if (active == Tab.HOME) {
            TextButton(onClick = onGuide) {
                Glyph(R.drawable.ic_guide, tint = Muted, size = 17.dp)
                Spacer(Modifier.width(6.dp))
                Text("촬영 가이드", color = Muted, style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}

@Composable
private fun TabBar(active: Tab?, onSelect: (Tab) -> Unit) {
    Column(Modifier.fillMaxWidth().background(Color.White).navigationBarsPadding()) {
        HorizontalDivider(color = Line, thickness = 1.dp)
        Row(Modifier.fillMaxWidth().selectableGroup()) {
            for (tab in Tab.entries) {
                val selected = tab == active
                val ink = if (selected) MaterialTheme.colorScheme.primary else Muted
                Column(
                    Modifier.weight(1f).selectable(selected, role = Role.Tab, onClick = { onSelect(tab) })
                        .heightIn(min = 60.dp).padding(vertical = 5.dp),
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
                ) {
                    Box(
                        Modifier.size(width = 52.dp, height = 27.dp).clip(RoundedCornerShape(14.dp))
                            .background(if (selected) Mist else Color.Transparent),
                        contentAlignment = Alignment.Center,
                    ) { Glyph(tab.icon, tint = ink, size = 20.dp) }
                    Spacer(Modifier.height(2.dp))
                    Text(tab.label, style = MaterialTheme.typography.labelSmall, color = ink,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium)
                }
            }
        }
    }
}
