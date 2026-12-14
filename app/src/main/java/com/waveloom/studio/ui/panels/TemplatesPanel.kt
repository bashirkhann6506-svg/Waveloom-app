package com.waveloom.studio.ui.panels

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.waveloom.studio.core.model.DefaultTemplate
import com.waveloom.studio.core.model.ProjectState
import com.waveloom.studio.core.template.SavedTemplateInfo
import com.waveloom.studio.core.template.TemplateArchiveManager
import com.waveloom.studio.ui.editor.EditorController
import com.waveloom.studio.ui.theme.WaveLoomColors
import kotlinx.coroutines.launch

@Composable
fun TemplatesPanel(
    project: ProjectState,
    editor: EditorController
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val archiveManager = remember(context) { TemplateArchiveManager(context.applicationContext) }

    var templateName by remember(project.templateName) { mutableStateOf(project.templateName) }
    var savedTemplates by remember { mutableStateOf<List<SavedTemplateInfo>>(emptyList()) }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var isError by remember { mutableStateOf(false) }

    suspend fun refreshList() {
        savedTemplates = archiveManager.listSavedTemplates()
    }

    LaunchedEffect(Unit) {
        refreshList()
    }

    val exportDocLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/zip")
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                runCatching {
                    archiveManager.exportToUri(project, uri, templateName)
                }.onSuccess {
                    isError = false
                    statusMessage = "Exported template bundle (.wloom)"
                }.onFailure { err ->
                    isError = true
                    statusMessage = err.message ?: "Failed to export template"
                }
            }
        }
    }

    val importDocLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                runCatching {
                    archiveManager.loadFromUri(uri)
                }.onSuccess { loaded ->
                    editor.replaceProjectState(loaded)
                    templateName = loaded.templateName
                    isError = false
                    statusMessage = "Loaded \"${loaded.templateName}\""
                }.onFailure { err ->
                    isError = true
                    statusMessage = err.message ?: "Invalid template archive"
                }
            }
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (statusMessage != null) {
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = if (isError) WaveLoomColors.CoralBeat.copy(alpha = 0.16f) else WaveLoomColors.CyanAccent.copy(alpha = 0.14f),
                border = BorderStroke(
                    1.dp,
                    if (isError) WaveLoomColors.CoralBeat else WaveLoomColors.CyanAccent
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = statusMessage.orEmpty(),
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (isError) WaveLoomColors.CoralBeat else WaveLoomColors.CyanAccent,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                )
            }
        }

        // Built-in Default Template
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = WaveLoomColors.Surface,
            border = BorderStroke(1.dp, WaveLoomColors.Border),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "DEFAULT TEMPLATE",
                        style = MaterialTheme.typography.labelMedium,
                        color = WaveLoomColors.CyanAccent
                    )
                    Text(
                        text = "Blurred BG (beat zoom) · Center Cover · L/R White Waves",
                        style = MaterialTheme.typography.bodyMedium,
                        color = WaveLoomColors.TextSecondary
                    )
                }
                Spacer(Modifier.width(8.dp))
                OutlinedButton(
                    onClick = {
                        val def = DefaultTemplate.create()
                        editor.replaceProjectState(def)
                        templateName = def.templateName
                        isError = false
                        statusMessage = "Loaded Default template"
                    },
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Icon(Icons.Rounded.RestartAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Load")
                }
            }
        }

        // Save, Export & Share Current Template
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = WaveLoomColors.Surface,
            border = BorderStroke(1.dp, WaveLoomColors.Border),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "SAVE / EXPORT / SHARE (.WLOOM ZIP)",
                    style = MaterialTheme.typography.labelMedium,
                    color = WaveLoomColors.CyanAccent
                )

                OutlinedTextField(
                    value = templateName,
                    onValueChange = { templateName = it },
                    label = { Text("Template Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = {
                            scope.launch {
                                runCatching {
                                    archiveManager.saveToLibrary(project, templateName)
                                }.onSuccess { saved ->
                                    refreshList()
                                    isError = false
                                    statusMessage = "Saved ${saved.name}"
                                }.onFailure { err ->
                                    isError = true
                                    statusMessage = err.message ?: "Save failed"
                                }
                            }
                        },
                        shape = RoundedCornerShape(8.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = WaveLoomColors.CyanAccent,
                            contentColor = Color(0xFF041318)
                        ),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Save")
                    }

                    OutlinedButton(
                        onClick = {
                            val slug = templateName.trim().ifBlank { "WaveLoom_Template" }
                            exportDocLauncher.launch("$slug.wloom")
                        },
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Save As")
                    }

                    OutlinedButton(
                        onClick = {
                            scope.launch {
                                runCatching {
                                    archiveManager.createShareIntent(project, templateName)
                                }.onSuccess { sendIntent ->
                                    context.startActivity(Intent.createChooser(sendIntent, "Share WaveLoom Template"))
                                }.onFailure { err ->
                                    isError = true
                                    statusMessage = err.message ?: "Share failed"
                                }
                            }
                        },
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Share")
                    }
                }

                OutlinedButton(
                    onClick = {
                        importDocLauncher.launch(arrayOf("application/zip", "application/octet-stream", "*/*"))
                    },
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Load Template File (.wloom / .zip)")
                }
            }
        }

        // Saved Templates Library
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = WaveLoomColors.Surface,
            border = BorderStroke(1.dp, WaveLoomColors.Border),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "SAVED TEMPLATES (${savedTemplates.size})",
                    style = MaterialTheme.typography.labelMedium,
                    color = WaveLoomColors.CyanAccent
                )

                if (savedTemplates.isEmpty()) {
                    Text(
                        text = "No saved templates yet. Tap Save to bundle your current layout and images.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = WaveLoomColors.TextSecondary
                    )
                } else {
                    savedTemplates.forEach { info ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(WaveLoomColors.CanvasBg)
                                .border(1.dp, WaveLoomColors.Border, RoundedCornerShape(8.dp))
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = info.displayName,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = WaveLoomColors.TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${(info.sizeBytes / 1024L).coerceAtLeast(1L)} KB · .wloom",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = WaveLoomColors.TextSecondary
                                )
                            }

                            OutlinedButton(
                                onClick = {
                                    scope.launch {
                                        runCatching {
                                            archiveManager.loadFromFile(info.file)
                                        }.onSuccess { loaded ->
                                            editor.replaceProjectState(loaded)
                                            templateName = loaded.templateName
                                            isError = false
                                            statusMessage = "Loaded ${info.displayName}"
                                        }.onFailure { err ->
                                            isError = true
                                            statusMessage = err.message ?: "Failed to load template"
                                        }
                                    }
                                },
                                shape = RoundedCornerShape(6.dp)
                            ) {
                                Text("Load")
                            }

                            IconButton(
                                onClick = {
                                    val intent = archiveManager.buildShareIntentForFile(info.file, info.displayName)
                                    context.startActivity(Intent.createChooser(intent, "Share ${info.displayName}"))
                                }
                            ) {
                                Icon(Icons.Rounded.Share, contentDescription = "Share", tint = WaveLoomColors.CyanAccent)
                            }

                            IconButton(
                                onClick = {
                                    scope.launch {
                                        archiveManager.deleteSavedTemplate(info.file)
                                        refreshList()
                                    }
                                }
                            ) {
                                Icon(Icons.Rounded.Delete, contentDescription = "Delete", tint = WaveLoomColors.CoralBeat)
                            }
                        }
                    }
                }
            }
        }
    }
}
