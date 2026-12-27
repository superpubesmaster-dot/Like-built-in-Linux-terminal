package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.SaveAlt
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.StopCircle
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.terminal.CursorStyle
import com.example.terminal.ReverseSearchState
import com.example.terminal.TabSnapshot
import com.example.terminal.TerminalFont
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalTerminalPalette
import com.example.ui.theme.UbuntuMonoFontFamily
import kotlinx.coroutines.delay

@Composable
fun TerminalScreen(
    viewModel: TerminalViewModel,
    onExportTranscript: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val palette = LocalTerminalPalette.current
    val snackbarHostState = remember { SnackbarHostState() }
    val activeTab = state.activeTab
    val fontFamily = if (state.settings.font == TerminalFont.UBUNTU_MONO) {
        UbuntuMonoFontFamily
    } else {
        JetBrainsMonoFontFamily
    }

    LaunchedEffect(state.toastMessage) {
        state.toastMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearToast()
        }
    }

    // Hierarchical BackHandler for sub-surfaces
    BackHandler(
        enabled = state.showSettings ||
            state.showFilesPane ||
            state.search.visible ||
            activeTab?.reverseSearch != null ||
            activeTab?.editor != null,
    ) {
        when {
            state.showSettings -> viewModel.setShowSettings(false)
            state.showFilesPane -> viewModel.setFilesPaneVisible(false)
            state.search.visible -> viewModel.closeSearch()
            activeTab?.reverseSearch != null -> viewModel.cancelReverseSearch()
            activeTab?.editor != null -> viewModel.closeNanoEditor(force = false)
        }
    }

    Scaffold(
        containerColor = palette.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { _ ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(palette.chromeBackground)
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding(),
        ) {
            // Top Linux terminal tab bar
            TerminalTabBar(
                tabs = state.tabs,
                activeTabId = state.activeTabId,
                filesPaneOpen = state.showFilesPane,
                searchOpen = state.search.visible,
                onSelectTab = viewModel::selectTab,
                onCloseTab = viewModel::closeTab,
                onNewTab = viewModel::createNewTab,
                onToggleFiles = viewModel::toggleFilesPane,
                onToggleSearch = viewModel::toggleSearch,
                onCopyAll = viewModel::copyAllScrollback,
                onPaste = viewModel::pasteFromClipboard,
                onExport = onExportTranscript,
                onClear = viewModel::clearScreen,
                onReset = viewModel::resetTerminal,
                onSendEof = viewModel::sendEof,
                onOpenSettings = { viewModel.setShowSettings(true) },
            )

            // Find in scrollback bar
            AnimatedVisibility(visible = state.search.visible) {
                SearchBar(
                    search = state.search,
                    onQueryChange = viewModel::updateSearchQuery,
                    onPrev = viewModel::prevSearchMatch,
                    onNext = viewModel::nextSearchMatch,
                    onClose = viewModel::closeSearch,
                )
            }

            // Main content area: adaptive supporting pane on wide screens (tablets/DeX)
            BoxWithConstraints(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
            ) {
                val isWide = maxWidth >= 840.dp

                Row(modifier = Modifier.fillMaxSize()) {
                    // Main terminal / nano editor viewport
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .background(palette.background),
                    ) {
                        if (activeTab?.editor != null) {
                            NanoEditorView(
                                state = activeTab.editor,
                                fontFamily = fontFamily,
                                fontSizeSp = state.settings.fontSizeSp,
                                onTextChange = viewModel::updateNanoText,
                                onSave = viewModel::saveNanoFile,
                                onExit = { viewModel.closeNanoEditor(force = false) },
                                onSaveAndExit = viewModel::saveAndCloseNanoEditor,
                                onDiscardAndExit = { viewModel.closeNanoEditor(force = true) },
                                onToggleHelp = viewModel::toggleNanoHelp,
                                onToggleSearch = viewModel::toggleNanoSearch,
                                onSearchQueryChange = viewModel::updateNanoSearchQuery,
                                onCutLine = viewModel::nanoCutLine,
                                onUncutLine = viewModel::nanoUncutLine,
                            )
                        } else if (activeTab != null) {
                            TerminalViewport(
                                tab = activeTab,
                                fontFamily = fontFamily,
                                fontSizeSp = state.settings.fontSizeSp,
                                cursorStyle = state.settings.cursorStyle,
                                cursorBlink = state.settings.cursorBlink,
                                wordWrap = state.settings.wordWrap,
                                showExitCodeInPrompt = state.settings.showExitCodeInPrompt,
                                search = state.search,
                                onInputChanged = viewModel::onInputChanged,
                                onSubmit = viewModel::submitInput,
                                onPinchZoom = { scale ->
                                    viewModel.setFontSize(state.settings.fontSizeSp * scale)
                                },
                                onHardwareCtrl = viewModel::sendCtrlShortcut,
                                onPressTab = viewModel::pressTab,
                                onPressUp = viewModel::pressUp,
                                onPressDown = viewModel::pressDown,
                                onPressEscape = viewModel::pressEscape,
                                onTapCompletion = { hint ->
                                    viewModel.insertSnippet(hint.substringAfterLast('/') + if (hint.endsWith('/')) "" else " ")
                                },
                            )
                        }

                        // Compact overlay file browser drawer
                        if (!isWide && state.showFilesPane) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(Color.Black.copy(alpha = 0.45f))
                                    .clickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null,
                                    ) { viewModel.setFilesPaneVisible(false) },
                            )
                            FileBrowserPane(
                                currentPath = state.fileBrowserPath,
                                shortPath = viewModel.shortenPath(state.fileBrowserPath),
                                entries = state.fileEntries,
                                showHidden = state.showHiddenFiles,
                                showCloseButton = true,
                                onClose = { viewModel.setFilesPaneVisible(false) },
                                onParent = viewModel::navigateToParentDir,
                                onRefresh = { viewModel.refreshFileBrowser() },
                                onToggleHidden = viewModel::toggleHiddenFiles,
                                onOpenEntry = viewModel::openFileEntry,
                                onCreateFile = viewModel::createNewFile,
                                onCreateFolder = viewModel::createNewFolder,
                                onDeleteEntry = viewModel::deleteFileEntry,
                                modifier = Modifier
                                    .widthIn(min = 260.dp, max = 320.dp)
                                    .align(Alignment.CenterEnd),
                            )
                        }
                    }

                    // Persistent side supporting pane on wide tablet / foldable displays
                    if (isWide && state.showFilesPane) {
                        Box(
                            modifier = Modifier
                                .width(1.dp)
                                .fillMaxHeight()
                                .background(palette.borderSubtle),
                        )
                        FileBrowserPane(
                            currentPath = state.fileBrowserPath,
                            shortPath = viewModel.shortenPath(state.fileBrowserPath),
                            entries = state.fileEntries,
                            showHidden = state.showHiddenFiles,
                            showCloseButton = true,
                            onClose = { viewModel.setFilesPaneVisible(false) },
                            onParent = viewModel::navigateToParentDir,
                            onRefresh = { viewModel.refreshFileBrowser() },
                            onToggleHidden = viewModel::toggleHiddenFiles,
                            onOpenEntry = viewModel::openFileEntry,
                            onCreateFile = viewModel::createNewFile,
                            onCreateFolder = viewModel::createNewFolder,
                            onDeleteEntry = viewModel::deleteFileEntry,
                            modifier = Modifier.width(300.dp),
                        )
                    }
                }
            }

            // Ctrl+R reverse history search bar
            activeTab?.reverseSearch?.let { rSearch ->
                ReverseSearchBar(
                    state = rSearch,
                    onQueryChange = viewModel::updateReverseSearchQuery,
                    onCycleOlder = viewModel::startReverseSearch,
                    onAccept = { viewModel.acceptReverseSearch(execute = false) },
                    onExecute = { viewModel.acceptReverseSearch(execute = true) },
                    onCancel = viewModel::cancelReverseSearch,
                )
            }

            // Docked extra-keys bar above keyboard
            if (state.settings.showExtraKeys) {
                ExtraKeysBar(
                    ctrlActive = state.ctrlActive,
                    altActive = state.altActive,
                    isEditorOpen = activeTab?.editor != null,
                    onEsc = viewModel::pressEscape,
                    onTab = viewModel::pressTab,
                    onToggleCtrl = viewModel::toggleCtrl,
                    onToggleAlt = viewModel::toggleAlt,
                    onInsert = viewModel::insertSnippet,
                    onHome = viewModel::pressHome,
                    onEnd = viewModel::pressEnd,
                    onUp = viewModel::pressUp,
                    onDown = viewModel::pressDown,
                    onLeft = viewModel::pressLeft,
                    onRight = viewModel::pressRight,
                    onCtrlC = viewModel::sendInterrupt,
                    onCtrlD = viewModel::sendEof,
                    onCtrlL = viewModel::clearScreen,
                    onCtrlR = viewModel::startReverseSearch,
                    onSaveNano = viewModel::saveNanoFile,
                    onExitNano = { viewModel.closeNanoEditor(force = false) },
                )
            }
        }
    }

    if (state.showSettings) {
        SettingsSheet(
            settings = state.settings,
            onDismiss = { viewModel.setShowSettings(false) },
            onSelectPalette = viewModel::setPalette,
            onSelectFont = viewModel::setFont,
            onChangeFontSize = viewModel::setFontSize,
            onSelectCursorStyle = viewModel::setCursorStyle,
            onToggleCursorBlink = viewModel::setCursorBlink,
            onToggleWordWrap = viewModel::setWordWrap,
            onToggleExtraKeys = viewModel::setShowExtraKeys,
            onToggleHapticBell = viewModel::setHapticBell,
            onToggleExitCode = viewModel::setShowExitCode,
            onSelectScrollback = viewModel::setScrollbackLimit,
            onRestoreDotfiles = viewModel::restoreDefaultDotfiles,
        )
    }
}

@Composable
private fun TerminalTabBar(
    tabs: List<TabSnapshot>,
    activeTabId: String,
    filesPaneOpen: Boolean,
    searchOpen: Boolean,
    onSelectTab: (String) -> Unit,
    onCloseTab: (String) -> Unit,
    onNewTab: () -> Unit,
    onToggleFiles: () -> Unit,
    onToggleSearch: () -> Unit,
    onCopyAll: () -> Unit,
    onPaste: () -> Unit,
    onExport: () -> Unit,
    onClear: () -> Unit,
    onReset: () -> Unit,
    onSendEof: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val palette = LocalTerminalPalette.current
    var menuExpanded by remember { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxWidth().background(palette.chromeBackground)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Scrollable session tabs
            Row(
                modifier = Modifier
                    .weight(1f)
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                tabs.forEachIndexed { index, tab ->
                    val isSelected = tab.id == activeTabId
                    Row(
                        modifier = Modifier
                            .height(48.dp)
                            .clip(RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp))
                            .background(if (isSelected) palette.background else Color.Transparent)
                            .border(
                                width = if (isSelected) 1.dp else 0.dp,
                                color = if (isSelected) palette.borderSubtle else Color.Transparent,
                                shape = RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp),
                            )
                            .clickable { onSelectTab(tab.id) }
                            .padding(start = 10.dp, end = if (tabs.size > 1) 0.dp else 10.dp)
                            .testTag("terminal_tab_$index"),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        // Status dot: green when idle, yellow/accent pulse when running command
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(
                                    when {
                                        tab.isRunningCommand -> palette.ansi[11]
                                        tab.lastExitCode != 0 -> palette.promptError
                                        isSelected -> palette.accent
                                        else -> palette.foregroundMuted.copy(alpha = 0.5f)
                                    }
                                ),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "${index + 1}: ${tab.title}",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 12.sp,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                            color = if (isSelected) palette.foreground else palette.foregroundMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.widthIn(max = 128.dp),
                        )
                        if (tabs.size > 1) {
                            IconButton(
                                onClick = { onCloseTab(tab.id) },
                                modifier = Modifier.testTag("close_tab_$index"),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Close,
                                    contentDescription = stringResource(R.string.cd_close_tab),
                                    tint = palette.foregroundMuted,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        }
                    }
                }
            }

            IconButton(onClick = onNewTab, modifier = Modifier.testTag("new_tab_btn")) {
                Icon(
                    imageVector = Icons.Filled.Add,
                    contentDescription = stringResource(R.string.cd_new_tab),
                    tint = palette.foreground,
                    modifier = Modifier.size(20.dp),
                )
            }
            IconButton(onClick = onToggleFiles, modifier = Modifier.testTag("toggle_files_btn")) {
                Icon(
                    imageVector = Icons.Filled.FolderOpen,
                    contentDescription = stringResource(R.string.cd_files),
                    tint = if (filesPaneOpen) palette.accent else palette.foregroundMuted,
                    modifier = Modifier.size(20.dp),
                )
            }
            IconButton(onClick = onToggleSearch, modifier = Modifier.testTag("toggle_search_btn")) {
                Icon(
                    imageVector = Icons.Filled.Search,
                    contentDescription = stringResource(R.string.cd_search),
                    tint = if (searchOpen) palette.accent else palette.foregroundMuted,
                    modifier = Modifier.size(20.dp),
                )
            }

            Box {
                IconButton(
                    onClick = { menuExpanded = true },
                    modifier = Modifier.testTag("more_options_btn"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.MoreVert,
                        contentDescription = stringResource(R.string.cd_more_options),
                        tint = palette.foregroundMuted,
                        modifier = Modifier.size(20.dp),
                    )
                }
                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false },
                    containerColor = palette.surfaceElevated,
                ) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.menu_paste), color = palette.foreground) },
                        leadingIcon = { Icon(Icons.Filled.ContentPaste, null, tint = palette.foregroundMuted) },
                        onClick = { menuExpanded = false; onPaste() },
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.menu_copy_all), color = palette.foreground) },
                        leadingIcon = { Icon(Icons.Filled.ContentCopy, null, tint = palette.foregroundMuted) },
                        onClick = { menuExpanded = false; onCopyAll() },
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.menu_export), color = palette.foreground) },
                        leadingIcon = { Icon(Icons.Filled.SaveAlt, null, tint = palette.foregroundMuted) },
                        onClick = { menuExpanded = false; onExport() },
                    )
                    HorizontalDivider(color = palette.borderSubtle)
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.menu_clear), color = palette.foreground) },
                        leadingIcon = { Icon(Icons.Filled.DeleteSweep, null, tint = palette.foregroundMuted) },
                        onClick = { menuExpanded = false; onClear() },
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.menu_reset), color = palette.foreground) },
                        leadingIcon = { Icon(Icons.Filled.RestartAlt, null, tint = palette.foregroundMuted) },
                        onClick = { menuExpanded = false; onReset() },
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.menu_send_eof), color = palette.foreground) },
                        leadingIcon = { Icon(Icons.Filled.StopCircle, null, tint = palette.foregroundMuted) },
                        onClick = { menuExpanded = false; onSendEof() },
                    )
                    HorizontalDivider(color = palette.borderSubtle)
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.menu_preferences), color = palette.foreground) },
                        leadingIcon = { Icon(Icons.Filled.Settings, null, tint = palette.accent) },
                        onClick = { menuExpanded = false; onOpenSettings() },
                    )
                }
            }
        }
        HorizontalDivider(color = palette.borderSubtle, thickness = 1.dp)
    }
}

@Composable
private fun TerminalViewport(
    tab: TabSnapshot,
    fontFamily: androidx.compose.ui.text.font.FontFamily,
    fontSizeSp: Float,
    cursorStyle: CursorStyle,
    cursorBlink: Boolean,
    wordWrap: Boolean,
    showExitCodeInPrompt: Boolean,
    search: SearchUiState,
    onInputChanged: (String, Int) -> Unit,
    onSubmit: () -> Unit,
    onPinchZoom: (Float) -> Unit,
    onHardwareCtrl: (Char) -> Unit,
    onPressTab: () -> Unit,
    onPressUp: () -> Unit,
    onPressDown: () -> Unit,
    onPressEscape: () -> Unit,
    onTapCompletion: (String) -> Unit,
) {
    val palette = LocalTerminalPalette.current
    val listState = rememberLazyListState()
    val focusRequester = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current

    var cursorVisible by remember { mutableStateOf(true) }
    LaunchedEffect(cursorBlink) {
        if (!cursorBlink) {
            cursorVisible = true
            return@LaunchedEffect
        }
        while (true) {
            delay(530L)
            cursorVisible = !cursorVisible
        }
    }

    // Keep terminal scrolled to the bottom prompt as new output streams in
    LaunchedEffect(tab.lines.size, tab.currentLineRuns.size, tab.inputBuffer) {
        if (!search.visible && tab.lines.isNotEmpty()) {
            listState.scrollToItem(tab.lines.size)
        }
    }

    // Jump to active search match line
    LaunchedEffect(search.activeMatchIndex, search.matchingLineIds) {
        if (search.visible && search.activeMatchIndex in search.matchingLineIds.indices) {
            val targetId = search.matchingLineIds[search.activeMatchIndex]
            val idx = tab.lines.indexOfFirst { it.id == targetId }
            if (idx >= 0) {
                listState.animateScrollToItem(idx)
            }
        }
    }

    // Focus keyboard immediately when tab loads
    LaunchedEffect(tab.id) {
        focusRequester.requestFocus()
    }

    val activeMatchLineId = search.matchingLineIds.getOrNull(search.activeMatchIndex)
    val lineHeightSp = fontSizeSp * 1.38f

    Box(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                detectTransformGestures { _, _, zoom, _ ->
                    if (kotlin.math.abs(zoom - 1f) > 0.03f) {
                        onPinchZoom(zoom)
                    }
                }
            }
            .pointerInput(Unit) {
                detectTapGestures {
                    focusRequester.requestFocus()
                    keyboardController?.show()
                }
            },
    ) {
        val hScrollState = rememberScrollState()
        val scrollModifier = if (wordWrap) {
            Modifier.fillMaxSize()
        } else {
            Modifier
                .fillMaxSize()
                .horizontalScroll(hScrollState)
        }

        Column(modifier = scrollModifier) {
            SelectionContainer(modifier = Modifier.weight(1f).fillMaxWidth()) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                        .testTag("terminal_output_list"),
                ) {
                    items(items = tab.lines, key = { it.id }) { line ->
                        val annotated = remember(line, palette, search.query, activeMatchLineId) {
                            AnsiComposeRenderer.toAnnotatedString(
                                runs = line.runs,
                                palette = palette,
                                searchQuery = if (search.visible) search.query else "",
                                isActiveMatchLine = line.id == activeMatchLineId,
                            )
                        }
                        Text(
                            text = if (annotated.isEmpty()) AnnotatedString(" ") else annotated,
                            fontFamily = fontFamily,
                            fontSize = fontSizeSp.sp,
                            lineHeight = lineHeightSp.sp,
                            softWrap = wordWrap,
                            color = palette.foreground,
                        )
                    }

                    // Active inline prompt + live input buffer + authentic blinking cursor
                    item(key = "active_prompt_row") {
                        val promptAndInput = remember(
                            tab.currentLineRuns,
                            tab.user,
                            tab.host,
                            tab.shortCwd,
                            tab.lastExitCode,
                            tab.isRunningCommand,
                            tab.inputBuffer,
                            tab.inputCursorPos,
                            palette,
                            cursorVisible,
                            cursorStyle,
                            showExitCodeInPrompt,
                        ) {
                            buildInlinePromptAnnotated(
                                tab = tab,
                                palette = palette,
                                cursorVisible = cursorVisible,
                                cursorStyle = cursorStyle,
                                showExitCode = showExitCodeInPrompt,
                            )
                        }
                        Text(
                            text = promptAndInput,
                            fontFamily = fontFamily,
                            fontSize = fontSizeSp.sp,
                            lineHeight = lineHeightSp.sp,
                            softWrap = wordWrap,
                            color = palette.foreground,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 12.dp)
                                .testTag("terminal_active_prompt"),
                        )
                    }
                }
            }

            // Inline Bash-style tab completion candidates strip
            AnimatedVisibility(visible = tab.tabCompletionHints.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(palette.surfaceElevated)
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 8.dp, vertical = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    tab.tabCompletionHints.forEach { hint ->
                        Box(
                            modifier = Modifier
                                .height(48.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .clickable { onTapCompletion(hint) }
                                .padding(horizontal = 8.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = hint,
                                fontFamily = fontFamily,
                                fontSize = 12.sp,
                                color = if (hint.endsWith("/")) palette.promptPath else palette.foreground,
                                fontWeight = if (hint.endsWith("/")) FontWeight.Bold else FontWeight.Normal,
                            )
                        }
                    }
                }
            }
        }

        // Hidden-visual BasicTextField providing seamless IME + hardware keyboard input directly at prompt
        val tfValue = TextFieldValue(
            text = tab.inputBuffer,
            selection = TextRange(tab.inputCursorPos.coerceIn(0, tab.inputBuffer.length)),
        )
        BasicTextField(
            value = tfValue,
            onValueChange = { updated ->
                onInputChanged(updated.text, updated.selection.end)
            },
            textStyle = TextStyle(color = Color.Transparent, fontSize = 1.sp),
            cursorBrush = SolidColor(Color.Transparent),
            singleLine = true,
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.None,
                autoCorrectEnabled = false,
                keyboardType = KeyboardType.Ascii,
                imeAction = ImeAction.Send,
            ),
            keyboardActions = KeyboardActions(
                onSend = { onSubmit() },
                onDone = { onSubmit() },
                onGo = { onSubmit() },
            ),
            modifier = Modifier
                .size(1.dp)
                .alpha(0f)
                .focusRequester(focusRequester)
                .testTag("terminal_input_field")
                .onPreviewKeyEvent { event ->
                    if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                    if (event.isCtrlPressed) {
                        val ch = when (event.key) {
                            Key.C -> 'c'
                            Key.D -> 'd'
                            Key.L -> 'l'
                            Key.R -> 'r'
                            Key.A -> 'a'
                            Key.E -> 'e'
                            Key.U -> 'u'
                            Key.K -> 'k'
                            Key.W -> 'w'
                            else -> null
                        }
                        if (ch != null) {
                            onHardwareCtrl(ch)
                            return@onPreviewKeyEvent true
                        }
                    }
                    when (event.key) {
                        Key.Enter, Key.NumPadEnter -> {
                            onSubmit()
                            true
                        }
                        Key.Tab -> {
                            onPressTab()
                            true
                        }
                        Key.DirectionUp -> {
                            onPressUp()
                            true
                        }
                        Key.DirectionDown -> {
                            onPressDown()
                            true
                        }
                        Key.Escape -> {
                            onPressEscape()
                            true
                        }
                        else -> false
                    }
                },
        )
    }
}

private fun buildInlinePromptAnnotated(
    tab: TabSnapshot,
    palette: com.example.ui.theme.TerminalPalette,
    cursorVisible: Boolean,
    cursorStyle: CursorStyle,
    showExitCode: Boolean,
): AnnotatedString {
    return buildAnnotatedString {
        if (tab.currentLineRuns.isNotEmpty()) {
            append(AnsiComposeRenderer.toAnnotatedString(tab.currentLineRuns, palette))
        }

        if (!tab.isRunningCommand) {
            if (showExitCode && tab.lastExitCode != 0) {
                val start = length
                append("[${tab.lastExitCode}] ")
                addStyle(
                    SpanStyle(color = palette.promptError, fontWeight = FontWeight.Bold),
                    start,
                    length,
                )
            }
            val uStart = length
            append("${tab.user}@${tab.host}")
            addStyle(
                SpanStyle(color = palette.promptUser, fontWeight = FontWeight.Bold),
                uStart,
                length,
            )
            append(":")
            val pStart = length
            append(tab.shortCwd)
            addStyle(
                SpanStyle(color = palette.promptPath, fontWeight = FontWeight.Bold),
                pStart,
                length,
            )
            append("$ ")
        }

        // Render typed command with authentic block/underline/bar cursor directly at cursorPos
        val text = tab.inputBuffer
        val pos = tab.inputCursorPos.coerceIn(0, text.length)
        val before = text.substring(0, pos)
        val cursorChar = if (pos < text.length) text[pos].toString() else " "
        val after = if (pos < text.length) text.substring(pos + 1) else ""

        append(before)

        val cStart = length
        if (cursorVisible && cursorStyle == CursorStyle.BAR) {
            append("▎")
            addStyle(SpanStyle(color = palette.cursor, fontWeight = FontWeight.Bold), cStart, length)
            append(if (pos < text.length) cursorChar else "")
        } else {
            append(cursorChar)
            if (cursorVisible) {
                when (cursorStyle) {
                    CursorStyle.BLOCK -> addStyle(
                        SpanStyle(
                            background = palette.cursor,
                            color = palette.background,
                            fontWeight = FontWeight.Bold,
                        ),
                        cStart,
                        length,
                    )
                    CursorStyle.UNDERLINE -> addStyle(
                        SpanStyle(
                            color = palette.cursor,
                            textDecoration = androidx.compose.ui.text.style.TextDecoration.Underline,
                        ),
                        cStart,
                        length,
                    )
                    CursorStyle.BAR -> Unit
                }
            }
        }
        append(after)
    }
}

@Composable
private fun SearchBar(
    search: SearchUiState,
    onQueryChange: (String) -> Unit,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onClose: () -> Unit,
) {
    val palette = LocalTerminalPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(palette.surfaceElevated)
            .padding(horizontal = 8.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BasicTextField(
            value = search.query,
            onValueChange = onQueryChange,
            singleLine = true,
            textStyle = TextStyle(
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 13.sp,
                color = palette.foreground,
            ),
            cursorBrush = SolidColor(palette.cursor),
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 6.dp, vertical = 8.dp)
                .testTag("search_input"),
            decorationBox = { inner ->
                if (search.query.isEmpty()) {
                    Text(
                        text = stringResource(R.string.search_placeholder),
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 13.sp,
                        color = palette.foregroundMuted,
                    )
                }
                inner()
            },
        )
        Text(
            text = if (search.matchingLineIds.isEmpty()) {
                "0/0"
            } else {
                "${search.activeMatchIndex + 1}/${search.matchingLineIds.size}"
            },
            fontFamily = JetBrainsMonoFontFamily,
            fontSize = 11.sp,
            color = palette.foregroundMuted,
            modifier = Modifier.padding(horizontal = 4.dp),
        )
        IconButton(onClick = onPrev) {
            Icon(Icons.Filled.KeyboardArrowUp, stringResource(R.string.cd_prev_match), tint = palette.foreground)
        }
        IconButton(onClick = onNext) {
            Icon(Icons.Filled.KeyboardArrowDown, stringResource(R.string.cd_next_match), tint = palette.foreground)
        }
        IconButton(onClick = onClose) {
            Icon(Icons.Filled.Close, stringResource(R.string.cd_close_search), tint = palette.foregroundMuted)
        }
    }
    HorizontalDivider(color = palette.borderSubtle, thickness = 1.dp)
}

@Composable
private fun ReverseSearchBar(
    state: ReverseSearchState,
    onQueryChange: (String) -> Unit,
    onCycleOlder: () -> Unit,
    onAccept: () -> Unit,
    onExecute: () -> Unit,
    onCancel: () -> Unit,
) {
    val palette = LocalTerminalPalette.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(palette.surfaceElevated)
            .padding(horizontal = 10.dp, vertical = 6.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "(reverse-i-search)`",
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 12.sp,
                color = palette.accent,
            )
            BasicTextField(
                value = state.query,
                onValueChange = onQueryChange,
                singleLine = true,
                textStyle = TextStyle(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 12.sp,
                    color = palette.foreground,
                    fontWeight = FontWeight.Bold,
                ),
                cursorBrush = SolidColor(palette.cursor),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { onExecute() }),
                modifier = Modifier.weight(1f),
            )
            Text(
                text = "': ${state.matchedCommand.ifEmpty { "no match" }}",
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 12.sp,
                color = palette.foreground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .height(48.dp)
                    .clickable { onCycleOlder() }
                    .padding(horizontal = 12.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "Older (^R)",
                    fontSize = 12.sp,
                    color = palette.promptPath,
                )
            }
            Box(
                modifier = Modifier
                    .height(48.dp)
                    .clickable { onAccept() }
                    .padding(horizontal = 12.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "Use",
                    fontSize = 12.sp,
                    color = palette.accent,
                    fontWeight = FontWeight.Bold,
                )
            }
            Box(
                modifier = Modifier
                    .height(48.dp)
                    .clickable { onCancel() }
                    .padding(horizontal = 12.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "Cancel",
                    fontSize = 12.sp,
                    color = palette.foregroundMuted,
                )
            }
        }
    }
}
