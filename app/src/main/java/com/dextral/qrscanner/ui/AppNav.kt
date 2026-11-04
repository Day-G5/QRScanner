package com.dextral.qrscanner.ui

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.QrCode
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.dextral.qrscanner.AppContainer
import com.dextral.qrscanner.R
import com.dextral.qrscanner.actions.CodeActions
import com.dextral.qrscanner.data.HistoryEntity
import com.dextral.qrscanner.scan.ParsedCode
import com.dextral.qrscanner.scan.RawCode
import com.dextral.qrscanner.scan.ResultParser
import com.dextral.qrscanner.scan.ScanResult
import com.dextral.qrscanner.ui.common.Feedback
import com.dextral.qrscanner.ui.generate.GenerateScreen
import com.dextral.qrscanner.ui.history.HistoryScreen
import com.dextral.qrscanner.ui.result.ResultScreen
import com.dextral.qrscanner.ui.scan.ScanScreen
import com.dextral.qrscanner.ui.settings.SettingsScreen
import kotlinx.coroutines.launch

private object Routes {
    const val SCAN = "scan"
    const val GENERATE = "generate"
    const val HISTORY = "history"
    const val SETTINGS = "settings"
    const val RESULT = "result"
}

private class Tab(val route: String, val label: Int, val icon: ImageVector)

private val TABS = listOf(
    Tab(Routes.SCAN, R.string.scan, Icons.Filled.QrCodeScanner),
    Tab(Routes.GENERATE, R.string.generate, Icons.Filled.QrCode),
    Tab(Routes.HISTORY, R.string.history, Icons.Filled.History),
    Tab(Routes.SETTINGS, R.string.settings, Icons.Filled.Settings),
)

@Composable
fun AppNav(container: AppContainer) {
    val context = LocalContext.current
    val nav = rememberNavController()
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val adsRemoved by container.billingManager.adsRemoved.collectAsState()
    val adsReady by container.adsManager.ready.collectAsState()
    val showAds = adsReady && !adsRemoved
    val route = nav.currentBackStackEntryAsState().value?.destination?.route

    // Purchase messages (pending / failed / unavailable).
    LaunchedEffect(Unit) {
        container.billingManager.messages.collect { snackbar.showSnackbar(context.getString(it)) }
    }

    fun showMessage(resId: Int) {
        scope.launch { snackbar.showSnackbar(context.getString(resId)) }
    }

    fun onScanned(code: RawCode) {
        val s = container.settings.settings.value
        Feedback.scanned(context, s.beep, s.vibrate)
        val parsed = ResultParser.parse(code.text, code.format)
        scope.launch {
            // A failing database must never block showing the result.
            val id = if (s.saveScans) {
                runCatching {
                    container.historyRepository.add(
                        HistoryEntity(
                            kind = HistoryEntity.SCANNED, format = code.format.name, type = parsed.type.name,
                            content = code.text, title = parsed.title, timestampMs = System.currentTimeMillis(),
                        )
                    )
                }.getOrNull()
            } else null
            container.currentResult.value = ScanResult(code.text, code.format, parsed, id)
            // Auto-open is opt-in and skipped for anything that looks suspicious: those always show the result first.
            if (s.autoOpenUrls && parsed is ParsedCode.Url && parsed.warnings.isEmpty()) {
                CodeActions.openUrl(context, parsed.url)
            } else {
                nav.navigate(Routes.RESULT) { launchSingleTop = true }
            }
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = {
            if (route in TABS.map { it.route }) {
                NavigationBar {
                    for (t in TABS) {
                        NavigationBarItem(
                            selected = route == t.route,
                            onClick = {
                                nav.navigate(t.route) {
                                    popUpTo(nav.graph.findStartDestination().id) { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = { Icon(t.icon, contentDescription = null) },
                            label = { Text(stringResource(t.label)) },
                        )
                    }
                }
            }
        },
    ) { padding ->
        NavHost(nav, startDestination = Routes.SCAN, modifier = Modifier.padding(padding)) {
            composable(Routes.SCAN) { ScanScreen(onCode = ::onScanned, showMessage = ::showMessage) }
            composable(Routes.GENERATE) { GenerateScreen(container, showAds) }
            composable(Routes.HISTORY) { HistoryScreen(container, showAds, onOpen = { nav.navigate(Routes.RESULT) { launchSingleTop = true } }) }
            composable(Routes.SETTINGS) { SettingsScreen(container) }
            composable(Routes.RESULT) { ResultScreen(container) { nav.popBackStack() } }
        }
    }
}
