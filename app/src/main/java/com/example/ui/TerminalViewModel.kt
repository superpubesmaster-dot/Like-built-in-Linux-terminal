package com.example.ui

import android.app.Application
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.TerminalPreferencesRepository
import com.example.terminal.CursorStyle
import com.example.terminal.FileEntry
import com.example.terminal.ShellSession
import com.example.terminal.TabSnapshot
import com.example.terminal.TerminalFont
import com.example.terminal.TerminalHomeBootstrap
import com.example.terminal.TerminalSettings
import com.example.ui.theme.TerminalPalettes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

data class SearchUiState(
    val visible: Boolean = false,
    val query: String = "",
    val matchingLineIds: List<Long> = emptyList(),
    val activeMatchIndex: Int = -1,
)

data class TerminalUiState(
    val tabs: List<TabSnapshot> = emptyList(),
    val activeTabId: String = "",
    val activeTab: TabSnapshot? = null,
    val settings: TerminalSettings = TerminalSettings(),
    val ctrlActive: Boolean = false,
    val altActive: Boolean = false,
    val search: SearchUiState = SearchUiState(),
    val showSettings: Boolean = false,
    val showFilesPane: Boolean = false,
    val showHiddenFiles: Boolean = true,
    val fileBrowserPath: String = "",
    val fileEntries: List<FileEntry> = emptyList(),
    val toastMessage: String? = null,
)

@OptIn(ExperimentalCoroutinesApi::class)
class TerminalViewModel(application: Application) : AndroidViewModel(application) {
    private val prefsRepo = TerminalPreferencesRepository(application.applicationContext)
    private val homeDir: File = TerminalHomeBootstrap.ensureHomeInitialized(application.applicationContext)
    private val tmpDir: File = File(application.cacheDir, "tmp").apply { mkdirs() }

    private val _sessions = MutableStateFlow<List<ShellSession>>(emptyList())
    private val _activeTabId = MutableStateFlow("")
    private val _ctrlActive = MutableStateFlow(false)
    private val _altActive = MutableStateFlow(false)
    private val _search = MutableStateFlow(SearchUiState())
    private val _showSettings = MutableStateFlow(false)
    private val _showFilesPane = MutableStateFlow(false)
    private val _showHiddenFiles = MutableStateFlow(true)
    private val _fileBrowserPath = MutableStateFlow(homeDir.absolutePath)
    private val _fileEntries = MutableStateFlow<List<FileEntry>>(emptyList())
    private val _toastMessage = MutableStateFlow<String?>(null)

    private val _bellEvents = MutableSharedFlow<Unit>(extraBufferCapacity = 4)
    val bellEvents = _bellEvents.asSharedFlow()

    val settings: StateFlow<TerminalSettings> = prefsRepo.settingsFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = TerminalSettings(),
    )

    private val tabSnapshotsFlow: StateFlow<List<TabSnapshot>> = _sessions
        .flatMapLatest { sessions ->
            if (sessions.isEmpty()) {
                flowOf(emptyList())
            } else {
                combine(sessions.map { it.snapshot }) { arr -> arr.toList() }
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = emptyList(),
        )

    private val chromeStateFlow = combine(
        _ctrlActive,
        _altActive,
        _search,
        _showSettings,
        _showFilesPane,
    ) { ctrl, alt, search, showSettings, showFiles ->
        ChromeState(ctrl, alt, search, showSettings, showFiles)
    }

    private val fileStateFlow = combine(
        _showHiddenFiles,
        _fileBrowserPath,
        _fileEntries,
        _toastMessage,
    ) { showHidden, path, entries, toast ->
        FileState(showHidden, path, entries, toast)
    }

    val uiState: StateFlow<TerminalUiState> = combine(
        tabSnapshotsFlow,
        _activeTabId,
        settings,
        chromeStateFlow,
        fileStateFlow,
    ) { tabs, activeId, prefs, chrome, file ->
        val active = tabs.find { it.id == activeId } ?: tabs.firstOrNull()
        val computedSearch = if (chrome.search.visible && chrome.search.query.isNotBlank() && active != null) {
            val matches = active.lines
                .filter { it.plainText.contains(chrome.search.query, ignoreCase = true) }
                .map { it.id }
            val idx = if (matches.isEmpty()) -1 else chrome.search.activeMatchIndex.coerceIn(0, matches.lastIndex)
            chrome.search.copy(matchingLineIds = matches, activeMatchIndex = idx)
        } else {
            chrome.search.copy(matchingLineIds = emptyList(), activeMatchIndex = -1)
        }
        TerminalUiState(
            tabs = tabs,
            activeTabId = active?.id.orEmpty(),
            activeTab = active,
            settings = prefs,
            ctrlActive = chrome.ctrl,
            altActive = chrome.alt,
            search = computedSearch,
            showSettings = chrome.showSettings,
            showFilesPane = chrome.showFiles,
            showHiddenFiles = file.showHidden,
            fileBrowserPath = file.path,
            fileEntries = file.entries,
            toastMessage = file.toast,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = TerminalUiState(settings = TerminalSettings(), fileBrowserPath = homeDir.absolutePath),
    )

    private data class ChromeState(
        val ctrl: Boolean,
        val alt: Boolean,
        val search: SearchUiState,
        val showSettings: Boolean,
        val showFiles: Boolean,
    )

    private data class FileState(
        val showHidden: Boolean,
        val path: String,
        val entries: List<FileEntry>,
        val toast: String?,
    )

    init {
        createNewTab()
        refreshFileBrowser(homeDir.absolutePath)
        viewModelScope.launch {
            settings.collect { prefs ->
                _sessions.value.forEach { it.updateScrollbackLimit(prefs.scrollbackLimit) }
            }
        }
    }

    private fun activeSession(): ShellSession? {
        val list = _sessions.value
        return list.find { it.id == _activeTabId.value } ?: list.firstOrNull()
    }

    // --- Tab Management ---

    fun createNewTab() {
        val current = _sessions.value
        if (current.size >= 8) {
            showToast("Maximum of 8 tabs open")
            return
        }
        val session = ShellSession(
            context = getApplication<Application>().applicationContext,
            homeDir = homeDir,
            tmpDir = tmpDir,
            onBellEvent = { _bellEvents.tryEmit(Unit) },
            onRequestCloseTab = { tabId -> closeTab(tabId) },
            paletteNameProvider = { TerminalPalettes.byId(settings.value.paletteId).displayName },
            initialScrollbackLimit = settings.value.scrollbackLimit,
        )
        _sessions.value = current + session
        _activeTabId.value = session.id
        _ctrlActive.value = false
        _altActive.value = false
    }

    fun selectTab(tabId: String) {
        if (_sessions.value.any { it.id == tabId }) {
            _activeTabId.value = tabId
            val activeCwd = activeSession()?.snapshot?.value?.cwd
            if (activeCwd != null) {
                refreshFileBrowser(activeCwd)
            }
        }
    }

    fun closeTab(tabId: String) {
        val current = _sessions.value
        val target = current.find { it.id == tabId } ?: return
        target.dispose()
        val remaining = current.filterNot { it.id == tabId }
        if (remaining.isEmpty()) {
            _sessions.value = emptyList()
            createNewTab()
        } else {
            _sessions.value = remaining
            if (_activeTabId.value == tabId) {
                _activeTabId.value = remaining.last().id
            }
        }
    }

    // --- Input & Modifier Handling ---

    fun onInputChanged(newText: String, newCursor: Int = newText.length) {
        val session = activeSession() ?: return
        // Apply sticky Ctrl/Alt modifier if user typed a single character
        if (_ctrlActive.value && newText.length == session.snapshot.value.inputBuffer.length + 1) {
            val ch = newText.getOrNull((newCursor - 1).coerceAtLeast(0))?.lowercaseChar()
            _ctrlActive.value = false
            if (ch != null && handleCtrlChord(ch, session)) return
        }
        if (_altActive.value && newText.length == session.snapshot.value.inputBuffer.length + 1) {
            val ch = newText.getOrNull((newCursor - 1).coerceAtLeast(0))?.lowercaseChar()
            _altActive.value = false
            if (ch != null && handleAltChord(ch, session)) return
        }
        session.updateInput(newText, newCursor)
    }

    private fun handleCtrlChord(ch: Char, session: ShellSession): Boolean {
        val editor = session.snapshot.value.editor
        if (editor != null) {
            return when (ch) {
                'x' -> { session.closeNanoEditor(force = false); true }
                'o' -> { session.saveNanoFile(); true }
                'g' -> { session.toggleNanoHelp(); true }
                'k' -> { session.nanoCutCurrentLine(); true }
                'u' -> { session.nanoUncutLine(); true }
                'w' -> { session.toggleNanoSearch(); true }
                else -> false
            }
        }
        return when (ch) {
            'c' -> { session.sendInterrupt(); true }
            'd' -> { session.sendEof(); true }
            'l' -> { session.clearScreen(); true }
            'r' -> { session.startReverseSearch(); true }
            'a' -> { session.moveCursorToStart(); true }
            'e' -> { session.moveCursorToEnd(); true }
            'u' -> { session.killToStart(); true }
            'k' -> { session.killToEnd(); true }
            'w' -> { session.deleteWordBackward(); true }
            else -> false
        }
    }

    private fun handleAltChord(ch: Char, session: ShellSession): Boolean {
        return when (ch) {
            'b' -> { session.moveCursor(-4); true }
            'f' -> { session.moveCursor(4); true }
            'd' -> { session.deleteWordBackward(); true }
            else -> false
        }
    }

    fun toggleCtrl() {
        _ctrlActive.value = !_ctrlActive.value
    }

    fun toggleAlt() {
        _altActive.value = !_altActive.value
    }

    fun sendCtrlShortcut(ch: Char) {
        _ctrlActive.value = false
        val session = activeSession() ?: return
        handleCtrlChord(ch, session)
    }

    fun submitInput() {
        activeSession()?.submitInput()
    }

    fun insertSnippet(text: String) {
        activeSession()?.insertAtCursor(text)
    }

    fun pressEscape() {
        _ctrlActive.value = false
        _altActive.value = false
        val session = activeSession() ?: return
        when {
            session.snapshot.value.reverseSearch != null -> session.cancelReverseSearch()
            session.snapshot.value.editor?.showHelpOverlay == true -> session.toggleNanoHelp()
            session.snapshot.value.editor?.showSearchPrompt == true -> session.toggleNanoSearch()
            _search.value.visible -> closeSearch()
        }
    }

    fun pressTab() { activeSession()?.triggerTabCompletion() }
    fun pressUp() { activeSession()?.historyPrevious() }
    fun pressDown() { activeSession()?.historyNext() }
    fun pressLeft() { activeSession()?.moveCursor(-1) }
    fun pressRight() { activeSession()?.moveCursor(1) }
    fun pressHome() { activeSession()?.moveCursorToStart() }
    fun pressEnd() { activeSession()?.moveCursorToEnd() }
    fun sendInterrupt() { activeSession()?.sendInterrupt() }
    fun sendEof() { activeSession()?.sendEof() }
    fun clearScreen() { activeSession()?.clearScreen() }
    fun resetTerminal() { activeSession()?.resetTerminal() }

    // --- Reverse History Search ---

    fun startReverseSearch() { activeSession()?.startReverseSearch() }
    fun updateReverseSearchQuery(q: String) { activeSession()?.updateReverseSearchQuery(q) }
    fun acceptReverseSearch(execute: Boolean) { activeSession()?.acceptReverseSearch(execute) }
    fun cancelReverseSearch() { activeSession()?.cancelReverseSearch() }

    // --- Built-in Nano Editor ---

    fun updateNanoText(text: String) { activeSession()?.updateNanoText(text) }
    fun saveNanoFile() { activeSession()?.saveNanoFile() }
    fun closeNanoEditor(force: Boolean) { activeSession()?.closeNanoEditor(force) }
    fun saveAndCloseNanoEditor() { activeSession()?.saveAndCloseNanoEditor() }
    fun toggleNanoHelp() { activeSession()?.toggleNanoHelp() }
    fun toggleNanoSearch() { activeSession()?.toggleNanoSearch() }
    fun updateNanoSearchQuery(q: String) { activeSession()?.updateNanoSearchQuery(q) }
    fun nanoCutLine() { activeSession()?.nanoCutCurrentLine() }
    fun nanoUncutLine() { activeSession()?.nanoUncutLine() }

    // --- Find in Scrollback ---

    fun toggleSearch() {
        val cur = _search.value
        _search.value = if (cur.visible) SearchUiState() else SearchUiState(visible = true)
    }

    fun closeSearch() {
        _search.value = SearchUiState()
    }

    fun updateSearchQuery(query: String) {
        _search.value = _search.value.copy(query = query, activeMatchIndex = 0)
    }

    fun nextSearchMatch() {
        val matches = uiState.value.search.matchingLineIds
        if (matches.isEmpty()) return
        val next = (uiState.value.search.activeMatchIndex + 1) % matches.size
        _search.value = _search.value.copy(activeMatchIndex = next)
    }

    fun prevSearchMatch() {
        val matches = uiState.value.search.matchingLineIds
        if (matches.isEmpty()) return
        val prev = if (uiState.value.search.activeMatchIndex <= 0) matches.lastIndex else uiState.value.search.activeMatchIndex - 1
        _search.value = _search.value.copy(activeMatchIndex = prev)
    }

    // --- Clipboard & Export ---

    fun copyAllScrollback() {
        val text = activeSession()?.exportTranscript().orEmpty()
        val cm = getApplication<Application>().getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("TermShell Output", text))
        showToast("Copied scrollback to clipboard")
    }

    fun pasteFromClipboard() {
        val cm = getApplication<Application>().getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val clip = cm.primaryClip?.getItemAt(0)?.coerceToText(getApplication())?.toString()
        if (!clip.isNullOrEmpty()) {
            activeSession()?.insertAtCursor(clip)
        } else {
            showToast("Clipboard is empty")
        }
    }

    fun getExportTranscript(): String = activeSession()?.exportTranscript().orEmpty()

    // --- File Browser Pane ---

    fun toggleFilesPane() {
        val next = !_showFilesPane.value
        _showFilesPane.value = next
        if (next) {
            val cwd = activeSession()?.snapshot?.value?.cwd ?: homeDir.absolutePath
            refreshFileBrowser(cwd)
        }
    }

    fun setFilesPaneVisible(visible: Boolean) {
        _showFilesPane.value = visible
        if (visible) {
            val cwd = activeSession()?.snapshot?.value?.cwd ?: homeDir.absolutePath
            refreshFileBrowser(cwd)
        }
    }

    fun toggleHiddenFiles() {
        _showHiddenFiles.value = !_showHiddenFiles.value
        refreshFileBrowser(_fileBrowserPath.value)
    }

    fun refreshFileBrowser(path: String = _fileBrowserPath.value) {
        viewModelScope.launch {
            val entries = withContext(Dispatchers.IO) {
                TerminalHomeBootstrap.listDirectory(path, showHidden = _showHiddenFiles.value)
            }
            _fileBrowserPath.value = path
            _fileEntries.value = entries
        }
    }

    fun navigateToParentDir() {
        val parent = File(_fileBrowserPath.value).parentFile ?: return
        if (parent.canRead()) {
            refreshFileBrowser(parent.absolutePath)
        }
    }

    fun openFileEntry(entry: FileEntry) {
        val session = activeSession() ?: return
        if (entry.isDirectory) {
            refreshFileBrowser(entry.path)
            session.runDirectCommand("cd '${entry.path.replace("'", "'\\''")}'")
        } else {
            _showFilesPane.value = false
            session.openNanoEditor(entry.path)
        }
    }

    fun createNewFile(name: String) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            val file = File(_fileBrowserPath.value, trimmed)
            if (!file.exists()) {
                file.createNewFile()
                refreshFileBrowser(_fileBrowserPath.value)
                withContext(Dispatchers.Main) { showToast("Created $trimmed") }
            }
        }
    }

    fun createNewFolder(name: String) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            val dir = File(_fileBrowserPath.value, trimmed)
            if (!dir.exists()) {
                dir.mkdirs()
                refreshFileBrowser(_fileBrowserPath.value)
                withContext(Dispatchers.Main) { showToast("Created folder $trimmed") }
            }
        }
    }

    fun deleteFileEntry(entry: FileEntry) {
        viewModelScope.launch(Dispatchers.IO) {
            val target = File(entry.path)
            val ok = if (target.isDirectory) target.deleteRecursively() else target.delete()
            refreshFileBrowser(_fileBrowserPath.value)
            withContext(Dispatchers.Main) {
                showToast(if (ok) "Deleted ${entry.name}" else "Unable to delete ${entry.name}")
            }
        }
    }

    fun shortenPath(path: String): String {
        return activeSession()?.shortenPath(path) ?: path
    }

    // --- Settings ---

    fun setShowSettings(visible: Boolean) { _showSettings.value = visible }

    fun setPalette(id: String) = updatePrefs { it.copy(paletteId = id) }
    fun setFont(font: TerminalFont) = updatePrefs { it.copy(font = font) }
    fun setFontSize(sp: Float) = updatePrefs { it.copy(fontSizeSp = sp.coerceIn(10f, 22f)) }
    fun setCursorStyle(style: CursorStyle) = updatePrefs { it.copy(cursorStyle = style) }
    fun setCursorBlink(enabled: Boolean) = updatePrefs { it.copy(cursorBlink = enabled) }
    fun setWordWrap(enabled: Boolean) = updatePrefs { it.copy(wordWrap = enabled) }
    fun setShowExtraKeys(enabled: Boolean) = updatePrefs { it.copy(showExtraKeys = enabled) }
    fun setHapticBell(enabled: Boolean) = updatePrefs { it.copy(hapticBell = enabled) }
    fun setScrollbackLimit(limit: Int) = updatePrefs { it.copy(scrollbackLimit = limit) }
    fun setShowExitCode(enabled: Boolean) = updatePrefs { it.copy(showExitCodeInPrompt = enabled) }

    fun restoreDefaultDotfiles() {
        viewModelScope.launch(Dispatchers.IO) {
            TerminalHomeBootstrap.ensureHomeInitialized(
                context = getApplication<Application>().applicationContext,
                forceResetDotfiles = true,
            )
            withContext(Dispatchers.Main) {
                showToast("Restored default .shrc, .bashrc & .profile")
            }
        }
    }

    private fun updatePrefs(transform: (TerminalSettings) -> TerminalSettings) {
        viewModelScope.launch {
            prefsRepo.update(transform)
        }
    }

    fun showToast(msg: String) {
        _toastMessage.value = msg
    }

    fun clearToast() {
        _toastMessage.value = null
    }

    override fun onCleared() {
        _sessions.value.forEach { it.dispose() }
        super.onCleared()
    }
}
