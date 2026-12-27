package com.example.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.InsertDriveFile
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.NoteAdd
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.terminal.FileEntry
import com.example.terminal.TerminalHomeBootstrap
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalTerminalPalette

/**
 * Live POSIX directory explorer synced with the terminal sandbox filesystem.
 * Supports one-tap cd into folders, editing files in nano, creating files/folders, and deleting.
 */
@Composable
fun FileBrowserPane(
    currentPath: String,
    shortPath: String,
    entries: List<FileEntry>,
    showHidden: Boolean,
    showCloseButton: Boolean,
    onClose: () -> Unit,
    onParent: () -> Unit,
    onRefresh: () -> Unit,
    onToggleHidden: () -> Unit,
    onOpenEntry: (FileEntry) -> Unit,
    onCreateFile: (String) -> Unit,
    onCreateFolder: (String) -> Unit,
    onDeleteEntry: (FileEntry) -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalTerminalPalette.current
    var createDialogMode by remember { mutableStateOf<String?>(null) } // "file" or "folder"
    var newNameText by remember { mutableStateOf("") }
    var pendingDelete by remember { mutableStateOf<FileEntry?>(null) }

    Column(
        modifier = modifier
            .fillMaxHeight()
            .background(palette.chromeBackground),
    ) {
        // Header bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Filled.Folder,
                contentDescription = null,
                tint = palette.promptPath,
                modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = stringResource(R.string.files_title),
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                color = palette.foreground,
                modifier = Modifier.weight(1f),
            )
            if (showCloseButton) {
                IconButton(onClick = onClose, modifier = Modifier.testTag("files_close_btn")) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = stringResource(R.string.cd_files),
                        tint = palette.foregroundMuted,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }

        // Current path pill
        Text(
            text = shortPath.ifBlank { currentPath },
            fontFamily = JetBrainsMonoFontFamily,
            fontSize = 11.sp,
            color = palette.promptPath,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .fillMaxWidth()
                .background(palette.surfaceElevated)
                .padding(horizontal = 12.dp, vertical = 6.dp),
        )

        // Action row (parent, refresh, hidden toggle, new file, new folder)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onParent, modifier = Modifier.testTag("files_parent_btn")) {
                Icon(
                    imageVector = Icons.Filled.ArrowUpward,
                    contentDescription = stringResource(R.string.cd_parent_dir),
                    tint = palette.foreground,
                    modifier = Modifier.size(18.dp),
                )
            }
            IconButton(onClick = onRefresh, modifier = Modifier.testTag("files_refresh_btn")) {
                Icon(
                    imageVector = Icons.Filled.Refresh,
                    contentDescription = stringResource(R.string.cd_refresh),
                    tint = palette.foreground,
                    modifier = Modifier.size(18.dp),
                )
            }
            IconButton(onClick = onToggleHidden, modifier = Modifier.testTag("files_hidden_btn")) {
                Icon(
                    imageVector = if (showHidden) Icons.Filled.Visibility else Icons.Filled.VisibilityOff,
                    contentDescription = "Toggle dotfiles",
                    tint = if (showHidden) palette.accent else palette.foregroundMuted,
                    modifier = Modifier.size(18.dp),
                )
            }
            IconButton(
                onClick = {
                    newNameText = ""
                    createDialogMode = "file"
                },
                modifier = Modifier.testTag("files_new_file_btn"),
            ) {
                Icon(
                    imageVector = Icons.Filled.NoteAdd,
                    contentDescription = stringResource(R.string.cd_new_file),
                    tint = palette.accent,
                    modifier = Modifier.size(18.dp),
                )
            }
            IconButton(
                onClick = {
                    newNameText = ""
                    createDialogMode = "folder"
                },
                modifier = Modifier.testTag("files_new_folder_btn"),
            ) {
                Icon(
                    imageVector = Icons.Filled.CreateNewFolder,
                    contentDescription = stringResource(R.string.cd_new_folder),
                    tint = palette.promptPath,
                    modifier = Modifier.size(18.dp),
                )
            }
        }

        HorizontalDivider(color = palette.borderSubtle, thickness = 1.dp)

        if (entries.isEmpty()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(16.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = stringResource(R.string.empty_dir),
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 12.sp,
                    color = palette.foregroundMuted,
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
            ) {
                items(entries, key = { it.path }) { entry ->
                    FileEntryRow(
                        entry = entry,
                        onOpen = { onOpenEntry(entry) },
                        onDelete = { pendingDelete = entry },
                    )
                    HorizontalDivider(
                        color = palette.borderSubtle.copy(alpha = 0.45f),
                        thickness = 0.5.dp,
                    )
                }
            }
        }
    }

    if (createDialogMode != null) {
        val isFolder = createDialogMode == "folder"
        AlertDialog(
            onDismissRequest = { createDialogMode = null },
            containerColor = palette.surfaceElevated,
            titleContentColor = palette.foreground,
            textContentColor = palette.foreground,
            title = {
                Text(
                    text = if (isFolder) "New folder" else "New file",
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.Bold,
                )
            },
            text = {
                OutlinedTextField(
                    value = newNameText,
                    onValueChange = { newNameText = it },
                    singleLine = true,
                    placeholder = {
                        Text(
                            text = if (isFolder) "folder_name" else "script.sh",
                            fontFamily = JetBrainsMonoFontFamily,
                        )
                    },
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (isFolder) onCreateFolder(newNameText) else onCreateFile(newNameText)
                        createDialogMode = null
                    },
                ) {
                    Text("Create", color = palette.accent)
                }
            },
            dismissButton = {
                TextButton(onClick = { createDialogMode = null }) {
                    Text("Cancel", color = palette.foregroundMuted)
                }
            },
        )
    }

    pendingDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            containerColor = palette.surfaceElevated,
            titleContentColor = palette.foreground,
            textContentColor = palette.foreground,
            title = { Text("Delete ${target.name}?", fontFamily = JetBrainsMonoFontFamily) },
            text = {
                Text(
                    text = if (target.isDirectory) "This removes the directory and all files inside." else "This permanently deletes the file.",
                    fontSize = 13.sp,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteEntry(target)
                        pendingDelete = null
                    },
                ) {
                    Text("Delete", color = palette.promptError)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) {
                    Text("Cancel", color = palette.foregroundMuted)
                }
            },
        )
    }
}

@Composable
private fun FileEntryRow(
    entry: FileEntry,
    onOpen: () -> Unit,
    onDelete: () -> Unit,
) {
    val palette = LocalTerminalPalette.current
    val iconColor = when {
        entry.isDirectory -> palette.promptPath
        entry.isSymlink -> palette.ansi[14]
        entry.isExecutable -> palette.promptUser
        else -> palette.foregroundMuted
    }
    val icon = when {
        entry.isDirectory -> Icons.Filled.Folder
        entry.isSymlink -> Icons.Filled.Link
        entry.isExecutable -> Icons.Filled.Terminal
        else -> Icons.AutoMirrored.Filled.InsertDriveFile
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(52.dp)
            .clickable { onOpen() }
            .padding(start = 12.dp, end = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = iconColor,
            modifier = Modifier.size(18.dp),
        )
        Spacer(modifier = Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = entry.name + if (entry.isDirectory) "/" else "",
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 13.sp,
                fontWeight = if (entry.isDirectory || entry.isExecutable) FontWeight.Bold else FontWeight.Normal,
                color = if (entry.isHidden) iconColor.copy(alpha = 0.78f) else iconColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = if (entry.isDirectory) {
                    entry.permissions
                } else {
                    "${entry.permissions}  ${TerminalHomeBootstrap.formatByteSize(entry.sizeBytes)}"
                },
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 10.sp,
                color = palette.foregroundMuted,
            )
        }
        IconButton(onClick = onDelete) {
            Icon(
                imageVector = Icons.Filled.DeleteOutline,
                contentDescription = stringResource(R.string.cd_delete_file),
                tint = palette.foregroundMuted.copy(alpha = 0.7f),
                modifier = Modifier.size(18.dp),
            )
        }
    }
}
