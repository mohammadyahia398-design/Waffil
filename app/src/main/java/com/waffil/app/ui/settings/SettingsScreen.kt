package com.waffil.app.ui.settings

import com.waffil.app.ui.theme.DuoIcon
import com.waffil.app.ui.theme.DuoKind
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.waffil.app.data.db.ReaderMode
import com.waffil.app.data.downloads.formatBytes
import com.waffil.app.data.settings.ThemeMode
import com.waffil.app.data.settings.UpdateInterval
import android.Manifest
import android.os.Build
import com.waffil.app.ui.lock.AppLock
import kotlinx.coroutines.launch
import com.waffil.app.ui.theme.Canvas
import com.waffil.app.ui.theme.Green
import com.waffil.app.ui.theme.Ink
import com.waffil.app.ui.theme.Muted
import org.koin.androidx.compose.koinViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(onBack: () -> Unit, onOpenDownloads: () -> Unit = {}, viewModel: SettingsViewModel = koinViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val activity = LocalContext.current as? FragmentActivity
    // Turning the lock on or off both need a successful unlock first.
    fun toggleAppLock(enabled: Boolean) {
        when {
            activity == null -> Unit
            enabled && !AppLock.isAvailable(activity) ->
                scope.launch { snackbar.showSnackbar("Set a screen lock or fingerprint on your device first.") }
            else -> AppLock.authenticate(
                activity,
                subtitle = if (enabled) "Confirm to turn on App lock" else "Confirm to turn off App lock",
                onSuccess = { viewModel.onAction(SettingsAction.SetAppLock(enabled)) },
            )
        }
    }

    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        uri?.let { viewModel.onAction(SettingsAction.ExportBackup(it)) }
    }
    val restore = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let { viewModel.onAction(SettingsAction.RestoreBackup(it)) }
    }
    // Android 13+ asks before an app may post the new-chapters notification.
    val notificationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (!granted) scope.launch { snackbar.showSnackbar("Updates will still run, but without notifications.") }
    }
    fun setUpdateInterval(interval: UpdateInterval) {
        viewModel.onAction(SettingsAction.SetUpdateInterval(interval))
        if (interval != UpdateInterval.OFF && Build.VERSION.SDK_INT >= 33) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    LaunchedEffect(state.message) {
        state.message?.let {
            snackbar.showSnackbar(it)
            viewModel.onAction(SettingsAction.DismissMessage)
        }
    }

    Scaffold(
        containerColor = Canvas,
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                title = { Text("Settings", fontWeight = FontWeight.Bold, color = Ink) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        DuoIcon(DuoKind.BACK, contentDescription = "Back", tint = Green)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Canvas),
            )
        },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).padding(horizontal = 20.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (state.isBusy) LinearProgressIndicator(Modifier.fillMaxWidth(), color = Green)

            SectionTitle("Appearance")
            Text("Theme", color = Ink, fontSize = 14.sp)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ThemeMode.entries.forEach { theme ->
                    FilterChip(
                        selected = state.settings.theme == theme,
                        onClick = { viewModel.onAction(SettingsAction.SetTheme(theme)) },
                        label = { Text(theme.label) },
                    )
                }
            }

            SectionTitle("Reading")
            Text("Default mode for new titles", color = Ink, fontSize = 14.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(
                    ReaderMode.PAGED_RTL to "Right to left",
                    ReaderMode.PAGED_LTR to "Left to right",
                    ReaderMode.WEBTOON to "Webtoon",
                ).forEach { (mode, label) ->
                    FilterChip(
                        selected = state.settings.defaultReaderMode == mode,
                        onClick = { viewModel.onAction(SettingsAction.SetDefaultMode(mode)) },
                        label = { Text(label) },
                    )
                }
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Keep screen on while reading", color = Ink, fontSize = 14.sp)
                Switch(checked = state.settings.keepScreenOn, onCheckedChange = { viewModel.onAction(SettingsAction.SetKeepScreenOn(it)) })
            }

            SectionTitle("Library updates")
            Text("Check online titles for new chapters", color = Ink, fontSize = 14.sp)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                UpdateInterval.entries.forEach { interval ->
                    FilterChip(
                        selected = state.settings.updateInterval == interval,
                        onClick = { setUpdateInterval(interval) },
                        label = { Text(interval.label) },
                    )
                }
            }
            if (state.settings.updateInterval != UpdateInterval.OFF) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Only on Wi-Fi", color = Ink, fontSize = 14.sp, modifier = Modifier.weight(1f))
                    Switch(checked = state.settings.updateWifiOnly, onCheckedChange = { viewModel.onAction(SettingsAction.SetUpdateWifiOnly(it)) })
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Only while charging", color = Ink, fontSize = 14.sp, modifier = Modifier.weight(1f))
                    Switch(checked = state.settings.updateCharging, onCheckedChange = { viewModel.onAction(SettingsAction.SetUpdateCharging(it)) })
                }
            }

            SectionTitle("Privacy")
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Column(Modifier.weight(1f)) {
                    Text("App lock", color = Ink, fontSize = 14.sp)
                    Text("Ask for fingerprint or screen lock when opening Waffil, and after 1 minute away.", color = Muted, fontSize = 12.sp, lineHeight = 18.sp)
                }
                Switch(checked = state.settings.appLock, onCheckedChange = { toggleAppLock(it) })
            }

            SectionTitle("Backup")
            Text(
                "A backup stores progress, categories, favorites and settings, not the files. Restore after re-adding your files and matching titles are updated.",
                color = Muted, fontSize = 12.sp, lineHeight = 18.sp,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { export.launch("waffil-backup.json") }, enabled = !state.isBusy) { Text("Back up") }
                OutlinedButton(onClick = { restore.launch(arrayOf("application/json", "*/*")) }, enabled = !state.isBusy) { Text("Restore") }
            }

            SectionTitle("Downloads")
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Column(Modifier.weight(1f)) {
                    Text("Delete after reading", color = Ink, fontSize = 14.sp)
                    Text("Remove a downloaded chapter once you have finished it and opened another.", color = Muted, fontSize = 12.sp, lineHeight = 18.sp)
                }
                Switch(checked = state.settings.deleteReadDownloads, onCheckedChange = { viewModel.onAction(SettingsAction.SetDeleteReadDownloads(it)) })
            }
            Text(
                "${state.downloadedChapters} chapter${if (state.downloadedChapters == 1) "" else "s"} saved · ${formatBytes(state.downloadBytes)}",
                color = Muted, fontSize = 12.sp, lineHeight = 18.sp,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onOpenDownloads) { Text("Manage downloads") }
                OutlinedButton(
                    onClick = { viewModel.onAction(SettingsAction.DeleteAllDownloads) },
                    enabled = state.downloadedChapters > 0 && !state.isBusy,
                ) { Text("Delete all") }
            }

            SectionTitle("Storage")
            Text("Extracted RAR / 7z pages and archive copies are kept in cache so reopening is fast.", color = Muted, fontSize = 12.sp, lineHeight = 18.sp)
            OutlinedButton(onClick = { viewModel.onAction(SettingsAction.ClearCache) }, enabled = !state.isBusy) { Text("Clear cache") }
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(text.uppercase(), fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.7.sp, color = Muted, modifier = Modifier.padding(top = 12.dp))
}
