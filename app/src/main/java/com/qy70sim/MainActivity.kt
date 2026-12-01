package com.qy70sim

import android.os.Bundle
import android.net.Uri
import android.util.Log
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.qy70sim.model.Project
import com.qy70sim.model.ProjectStore
import com.qy70sim.model.defaultSettings
import com.qy70sim.model.emptySections
import com.qy70sim.model.PPQ
import com.qy70sim.ui.Accent
import com.qy70sim.ui.QyScreen

class MainActivity : ComponentActivity() {
    private val vm: QyViewModel by viewModels()

    private fun readThirdPartyLicenses(): String = buildString {
        append(assets.open("licenses/THIRD_PARTY_NOTICES.txt").bufferedReader(Charsets.UTF_8).use { it.readText() })
        append("\n\n")
        for (path in listOf(
            "licenses/GeneralUser-GS-LICENSE.txt",
            "licenses/TinySoundFont-MIT.txt",
            "licenses/Apache-2.0.txt",
        )) {
            append(assets.open(path).bufferedReader(Charsets.UTF_8).use { it.readText() })
            append("\n\n")
        }
    }

    private fun reportError(action: String, e: Exception) {
        Log.e("Qy70", action, e)
        Toast.makeText(this, "$action: ${e.message}", Toast.LENGTH_LONG).show()
    }

    private fun saveProject(uri: Uri) {
        try {
            val project = vm.snapshot()
            val data = ProjectStore.serialize(project).toByteArray(Charsets.UTF_8)
            requireNotNull(contentResolver.openOutputStream(uri, "wt")) { "Cannot write project; use Save as" }
                .use { it.write(data) }
            vm.projectUri = uri
            vm.saved(project)
            Toast.makeText(this, "Project saved", Toast.LENGTH_SHORT).show()
        } catch (e: Exception) {
            reportError("Save failed; try Save as", e)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
        setContent {
            var pending by remember { mutableStateOf<(() -> Unit)?>(null) }
            val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
                if (uri != null) {
                    try {
                        val text = requireNotNull(contentResolver.openInputStream(uri)) { "Cannot open project" }
                            .bufferedReader(Charsets.UTF_8).use { it.readText() }
                        vm.setProject(ProjectStore.parse(text))
                        vm.projectUri = uri
                    } catch (e: Exception) {
                        reportError("Open failed", e)
                    }
                }
            }
            val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
                if (uri != null) {
                    saveProject(uri)
                }
            }
            val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("audio/midi")) { uri ->
                if (uri != null) {
                    try {
                        requireNotNull(contentResolver.openOutputStream(uri, "wt")) { "Cannot write MIDI" }
                            .use { it.write(vm.exportMidi()) }
                        Toast.makeText(this, "MIDI exported", Toast.LENGTH_SHORT).show()
                    } catch (e: Exception) {
                        reportError("Export failed", e)
                    }
                }
            }
            fun guarded(action: () -> Unit) {
                if (!vm.ready) {
                    Toast.makeText(this, "Audio is not ready", Toast.LENGTH_SHORT).show()
                } else if (vm.dirty) {
                    pending = action
                } else {
                    action()
                }
            }
            BackHandler(enabled = vm.dirty) { pending = { finish() } }
            MaterialTheme(colorScheme = darkColorScheme(primary = Accent)) {
                QyScreen(
                    vm,
                    onExport = { export.launch("CVA-MSeQ-project.mid") },
                    onNew = { guarded { vm.setProject(Project(emptySections(), defaultSettings(), 120, PPQ / 4)) } },
                    onOpen = { guarded { open.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) } },
                    onSave = { vm.projectUri?.let { saveProject(it) } ?: save.launch("CVA-MSeQ-project.json") },
                    onSaveAs = { save.launch("CVA-MSeQ-project.json") },
                    onClose = { guarded { vm.setProject(null) } },
                    onLegacy = { guarded {
                        try {
                            vm.setProject(vm.legacyProject(), markSaved = false)
                        } catch (e: Exception) {
                            reportError("Previous project import failed", e)
                        }
                    } },
                    onLicenses = { readThirdPartyLicenses() },
                )
                if (pending != null) {
                    AlertDialog(
                        onDismissRequest = { pending = null },
                        title = { Text("Unsaved changes") },
                        text = { Text("Discard changes? Cancel and use Save as first to keep them.") },
                        confirmButton = {
                            TextButton(onClick = {
                                val action = pending
                                pending = null
                                action?.invoke()
                            }) { Text("Discard") }
                        },
                        dismissButton = { TextButton(onClick = { pending = null }) { Text("Cancel") } },
                    )
                }
            }
        }
    }
}
