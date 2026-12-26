package dev.dietapp.ui.main

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.dietapp.Texts
import dev.dietapp.coreui.formatGrams
import dev.dietapp.data.domain.DayContent
import dev.dietapp.data.domain.FoodChoice
import dev.dietapp.data.domain.MessageSource
import dev.dietapp.data.domain.NoteKind
import dev.dietapp.data.domain.OutboxState
import dev.dietapp.data.domain.Profile
import dev.dietapp.data.domain.WeightCommand
import dev.dietapp.data.local.Capabilities
import dev.dietapp.data.local.LocalSettings
import dev.dietapp.data.local.NEEDS_KEY
import dev.dietapp.data.repo.DiaryRepository
import java.time.Clock
import java.time.LocalDate
import java.time.ZonedDateTime
import java.util.Locale
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** What the main screen can do. The view model implements it; the screen only knows this interface. */
interface MainActions {
    fun onDraftChange(text: String)
    fun onSend()
    fun onToggleSummary()
    fun onEditStart(entryId: String)
    fun onEditName(text: String)
    fun onEditGrams(text: String)
    fun onEditCommit()
    fun onEditDelete()
    fun onWeightTap(weightId: String)
    fun onWeightDelete(weightId: String)
    fun onMessageTap(messageId: String)

    /** "Повторить": the agent reads the message again. */
    fun onMessageRetry(messageId: String)

    /** "убрать": a message that could not be read is taken back. */
    fun onMessageDiscard(messageId: String)
    fun onNoteTap(noteId: Long)
    fun onBackToToday()
    fun onOpenSettings()
    fun onOpenHistory()
    fun onCloseSettings()
    fun onOpenCamera()
    fun onCloseCamera()
    fun onPhoto(jpeg: ByteArray)
    fun onCameraFailed()
    fun onGalleryFailed()
    fun onCameraDenied()
    /** One of the options of the offer [noteId] (several can be open at once, each on its line of the chat). */
    fun onProposalPick(noteId: Long, index: Int)
    fun onProposalCustom(noteId: Long)
    fun onProposalDraft(draft: ChoiceDraft)
    fun onProposalSave()
    fun onProposalSkip(noteId: Long)
    fun onProposalBack()
    fun onConfirm(record: Boolean)
    fun onBaseChange(noteId: Long, apply: Boolean)
    fun onQuestionSkip()

    /** A food swiped to the right: it leaves the chat at once and is deleted unless "вернуть" is tapped in time. */
    fun onEntrySwipe(entryId: String)
    fun onUndo()

    /** The chevron of a dish: its ingredients open or fold. */
    fun onPartsToggle(entryId: String)

    /** A tap on one ingredient of an open dish: its grams can be changed. */
    fun onPartEditStart(entryId: String, index: Int)
    fun onPartGrams(text: String)
    fun onPartCommit()
}

/** Where the unsent text of the input is kept across the app being closed by the system. */
private const val DRAFT = "draft"

@OptIn(ExperimentalCoroutinesApi::class) // flatMapLatest
@HiltViewModel
class MainViewModel @Inject constructor(
    private val diary: DiaryRepository,
    localSettings: LocalSettings,
    private val clock: Clock,
    /** Keeps what is being typed when the system closes the app in the background (Hilt hands in the screen's own). */
    private val saved: SavedStateHandle = SavedStateHandle(),
) : ViewModel(), MainActions {

    private val local = MutableStateFlow(today().let { Local(day = it, today = it, draft = saved.get<String>(DRAFT).orEmpty()) })
    private val _effects = MutableSharedFlow<UiEffect>(extraBufferCapacity = 8)
    val effects: SharedFlow<UiEffect> = _effects.asSharedFlow()

    val uiState: StateFlow<MainUiState> = combine(
        local,
        // the day the content belongs to goes along with it: in the moment another day is opened the old content is still here
        local.map { it.day }.distinctUntilChanged().flatMapLatest { day -> diary.observeDay(day).map { day to it } },
        diary.observeWeights(),
        diary.observeProfile(),
        localSettings.capabilities,
    ) { l, (contentDay, content), weights, profile, caps -> buildState(l, content, weights, profile, caps, loaded = contentDay == l.day) }
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5_000),
            buildState(local.value, DayContent.Empty, emptyList(), Profile(null, null), loaded = false),
        )

    init {
        viewModelScope.launch { diary.confirmations.collect { _effects.tryEmit(UiEffect.Confirm) } }
        // a photo message gets its small picture in the chat: read from the phone once, kept while the screen lives
        viewModelScope.launch {
            // what counted in the day last time, to tell a record that has just gone in for good from one that was there
            var knownDay: LocalDate? = null
            var known: Set<String> = emptySet()
            local.map { it.day }.distinctUntilChanged().flatMapLatest { day -> diary.observeDay(day).map { day to it } }.collect { (day, content) ->
                // "for good" is food that counts: not waiting for "записать", not still without numbers (a question, a proposal)
                val counted = content.entries.filter { !it.pending && it.kcal != null }.mapTo(HashSet()) { "e:${it.id}" } +
                    content.weights.map { "w:${it.id}" }
                // the first look at a day (the app opens, another day is picked) only learns what is there
                if (day == knownDay && (counted - known).isNotEmpty()) _effects.tryEmit(UiEffect.Added)
                knownDay = day
                known = counted
                content.messages.filter { it.hasImage && it.id !in local.value.thumbs }.forEach { m ->
                    diary.thumbnail(m.id)?.let { bytes -> update { s -> s.copy(thumbs = s.thumbs + (m.id to bytes)) } }
                }
            }
        }
    }

    private fun today(): LocalDate = LocalDate.now(clock)
    private fun now(): ZonedDateTime = ZonedDateTime.now(clock)
    private fun update(block: (Local) -> Local) {
        local.update(block)
        val draft = local.value.draft
        if (saved.get<String>(DRAFT) != draft) saved[DRAFT] = draft
    }

    /** Call when the app comes to the foreground: new day? pick up what other devices did. */
    fun onForeground() {
        val today = today()
        update { if (it.today == today) it else it.copy(today = today, day = if (it.day == it.today) today else it.day) }
        diary.requestSync(pull = true)
    }

    // ---------- input ----------

    override fun onDraftChange(text: String) =
        update { it.copy(draft = text, notice = null) }

    /** Text shared into the app: it goes into the input, it is not sent on its own. */
    fun onSharedText(text: String) {
        val clean = text.trim().take(MAX_SHARED)
        if (clean.isNotEmpty()) update { it.copy(draft = clean, screen = Screen.Main, notice = null) }
    }

    override fun onSend() {
        val l = local.value
        val text = l.draft.trim()
        if (text.isEmpty()) return
        val kg = WeightCommand.parse(text)
        // the agent reads everything but a weigh-in, and it cannot without a key: say so, and keep what was typed
        if (kg == null && uiState.value.needsKey) {
            showNotice(NEEDS_KEY)
            return
        }
        closeEdits()
        update { it.copy(draft = "", notice = null) }
        viewModelScope.launch {
            if (kg != null) {
                diary.addWeight(l.day, kg, clock.instant())
                _effects.tryEmit(UiEffect.Confirm)
            } else {
                withContext(NonCancellable) { diary.sendMessage(text, null, l.day, now(), MessageSource.Text) }
            }
        }
    }

    override fun onPhoto(jpeg: ByteArray) {
        val l = local.value
        val caption = l.draft.trim().takeIf { it.isNotEmpty() }
        closeEdits()
        update { it.copy(cameraOpen = false, draft = "", notice = null) }
        viewModelScope.launch { withContext(NonCancellable) { diary.sendMessage(caption, jpeg, l.day, now(), MessageSource.Photo) } }
    }

    /**
     * A new message means the person is done with the food or the ingredient they had open: what they changed is saved and the
     * row folds, so that the feed can follow the new message to the bottom (it stays put while something is open).
     */
    private fun closeEdits() {
        if (local.value.editing != null) onEditCommit()
        if (local.value.partEdit != null) onPartCommit()
    }

    override fun onOpenCamera() {
        if (uiState.value.needsKey) showNotice(NEEDS_KEY) else update { it.copy(cameraOpen = true, notice = null) }
    }
    override fun onCloseCamera() = update { it.copy(cameraOpen = false) }
    override fun onCameraDenied() = showNotice(Texts.CAMERA_DENIED)
    override fun onCameraFailed() {
        update { it.copy(cameraOpen = false) }
        showNotice(Texts.CAMERA_FAILED)
    }

    override fun onGalleryFailed() {
        update { it.copy(cameraOpen = false) }
        showNotice(Texts.GALLERY_FAILED)
    }

    // ---------- summary and days ----------

    override fun onToggleSummary() = update { it.copy(summaryExpanded = !it.summaryExpanded) }

    fun onSelectDay(day: LocalDate) = update { it.copy(day = day, screen = Screen.Main, editing = null, partEdit = null, weightActionsId = null) }

    override fun onBackToToday() = update { it.copy(day = it.today, editing = null, partEdit = null, weightActionsId = null) }
    override fun onOpenSettings() = update { it.copy(screen = Screen.Settings, editing = null) }
    override fun onCloseSettings() = update { it.copy(screen = Screen.Main) }
    fun onOpenFoods() = update { it.copy(screen = Screen.Foods) }
    fun onCloseFoods() = update { it.copy(screen = Screen.Settings) }
    fun onOpenJournal() = update { it.copy(screen = Screen.Journal) }
    fun onCloseJournal() = update { it.copy(screen = Screen.Settings) }
    fun onOpenWatch() = update { it.copy(screen = Screen.Watch) }
    fun onCloseWatch() = update { it.copy(screen = Screen.Settings) }
    fun onOpenMe() = update { it.copy(screen = Screen.Me) }
    fun onCloseMe() = update { it.copy(screen = Screen.Settings) }
    override fun onOpenHistory() {
        closeEdits()
        update { it.copy(screen = Screen.History) }
    }
    fun onCloseHistory() = update { it.copy(screen = Screen.Main) }
    fun onOpenAbout() = update { it.copy(screen = Screen.About) }
    fun onCloseAbout() = update { it.copy(screen = Screen.Settings) }
    fun onOpenAgent() = update { it.copy(screen = Screen.Agent) }
    fun onCloseAgent() = update { it.copy(screen = Screen.Settings) }
    fun onOpenExport() = update { it.copy(screen = Screen.Export) }
    fun onCloseExport() = update { it.copy(screen = Screen.History) }

    // ---------- editing in place ----------

    /** A tap on a food opens it; a tap on the open one folds it back, keeping what was changed. */
    override fun onEditStart(entryId: String) {
        val open = local.value.editing
        closeEdits()
        if (open?.entryId == entryId) return
        val entry = uiState.value.feed.filterIsInstance<FeedItem.EntryItem>().firstOrNull { it.entry.id == entryId }?.entry ?: return
        update {
            it.copy(editing = EditState(entryId, entry.name, formatGrams(entry.grams)), partEdit = null, weightActionsId = null)
        }
    }

    // ---------- the ingredients of a dish ----------

    override fun onPartsToggle(entryId: String) {
        onPartCommit()
        update { it.copy(expandedParts = if (entryId in it.expandedParts) it.expandedParts - entryId else it.expandedParts + entryId) }
    }

    override fun onPartEditStart(entryId: String, index: Int) {
        closeEdits()
        val entry = uiState.value.feed.filterIsInstance<FeedItem.EntryItem>().firstOrNull { it.entry.id == entryId }?.entry ?: return
        val part = entry.parts.getOrNull(index) ?: return
        update { it.copy(partEdit = PartEdit(entryId, index, formatGrams(part.grams)), editing = null, weightActionsId = null) }
    }

    override fun onPartGrams(text: String) =
        update { s -> s.copy(partEdit = s.partEdit?.copy(grams = text.filter { c -> c.isDigit() || c == '.' || c == ',' })) }

    override fun onPartCommit() {
        if (local.value.partEdit != null) saveEdit()
    }

    override fun onEditName(text: String) = update { s -> s.copy(editing = s.editing?.copy(name = text)) }

    override fun onEditGrams(text: String) =
        update { s -> s.copy(editing = s.editing?.copy(grams = text.filter { c -> c.isDigit() || c == '.' || c == ',' })) }

    private fun onEditCancel() = update { it.copy(editing = null, partEdit = null) }

    override fun onEditCommit() {
        if (local.value.editing != null) saveEdit()
    }

    // A quick Done → Record must wait for the portion write, including its read/modify/write in Room.
    private val saving = mutableMapOf<String, CompletableDeferred<Boolean>>()

    private fun pendingWrite(s: Local): (suspend () -> Unit)? {
        val edit = s.editing
        val part = s.partEdit
        val id = edit?.entryId ?: part?.entryId ?: return null
        val entry = uiState.value.feed.firstNotNullOfOrNull { (it as? FeedItem.EntryItem)?.entry?.takeIf { e -> e.id == id } } ?: return null
        if (edit != null) {
            val next = edit.preview(entry)
            if (next == entry) return null
            return { diary.updateEntry(id, next.grams.takeIf { it != entry.grams }, next.name) }
        }
        val next = part?.preview(entry) ?: return null
        if (next == entry) return null
        return { diary.updatePart(id, part.index, next.parts[part.index].grams) }
    }

    private fun saveEdit() {
        val s = local.value
        val id = s.editing?.entryId ?: s.partEdit?.entryId ?: return
        val write = pendingWrite(s)
        onEditCancel()
        if (write == null) return
        val result = CompletableDeferred<Boolean>()
        val previous = saving.put(id, result)
        viewModelScope.launch {
            var success = false
            try {
                previous?.await()
                write()
                success = true
                _effects.tryEmit(UiEffect.Confirm)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                update {
                    if (it.day == s.day && it.screen == Screen.Main && it.editing == null && it.partEdit == null && id !in it.hidden)
                        it.copy(editing = s.editing, partEdit = s.partEdit)
                    else it
                }
                showNotice(Texts.EDIT_FAILED)
            } finally {
                saving.remove(id, result)
                result.complete(success)
            }
        }
    }

    override fun onEditDelete() {
        val edit = local.value.editing ?: return
        update { it.copy(editing = null) }
        viewModelScope.launch { diary.deleteEntry(edit.entryId) }
    }

    // ---------- weights, waiting messages, notes ----------

    override fun onWeightTap(weightId: String) =
        update { it.copy(weightActionsId = if (it.weightActionsId == weightId) null else weightId, editing = null) }

    override fun onWeightDelete(weightId: String) {
        update { it.copy(weightActionsId = null) }
        viewModelScope.launch { diary.deleteWeight(weightId) }
    }

    /** A waiting message is nudged; a failed one has its own buttons; a processed one has nothing to do. */
    override fun onMessageTap(messageId: String) {
        val pending = uiState.value.feed.filterIsInstance<FeedItem.MessageItem>().firstOrNull { it.message.id == messageId }?.pending ?: return
        if (pending.state != OutboxState.Failed) viewModelScope.launch { diary.requestSync() }
    }

    override fun onMessageRetry(messageId: String) {
        viewModelScope.launch { withContext(NonCancellable) { diary.retryOutbox(messageId) } }
    }

    override fun onMessageDiscard(messageId: String) {
        viewModelScope.launch { diary.discardOutbox(messageId) }
    }

    override fun onNoteTap(noteId: Long) {
        val note = uiState.value.feed.filterIsInstance<FeedItem.NoteItem>().firstOrNull { it.note.id == noteId }?.note ?: return
        // the chat is a record: only an error report goes away when tapped
        if (note.kind == NoteKind.Error) viewModelScope.launch { diary.dismissNote(noteId) }
    }

    // ---------- confirming a food the model found ----------

    private fun openProposal(noteId: Long): ProposalUi? =
        uiState.value.feed.firstNotNullOfOrNull { (it as? FeedItem.NoteItem)?.proposal?.takeIf { p -> p.noteId == noteId } }

    override fun onProposalPick(noteId: Long, index: Int) {
        val p = openProposal(noteId) ?: return
        accept(p.noteId, p.choices.getOrNull(index) ?: return)
    }

    /** "свой вариант": start from the model's first option, the user corrects what they want. */
    override fun onProposalCustom(noteId: Long) {
        val p = openProposal(noteId) ?: return
        val first = p.choices.first()
        fun n(v: Double) = if (v == Math.rint(v)) v.toLong().toString() else "%.1f".format(Locale.ROOT, v)
        update {
            it.copy(
                customFor = p.noteId,
                custom = ChoiceDraft(first.name, n(first.per100.kcal), n(first.per100.protein), n(first.per100.fat), n(first.per100.carbs)),
            )
        }
    }

    override fun onProposalDraft(draft: ChoiceDraft) = update { it.copy(custom = draft) }

    /** Back from typing own values to the options. */
    override fun onProposalBack() = update { it.copy(customFor = null, custom = null) }

    override fun onProposalSave() {
        val p = local.value.customFor?.let(::openProposal) ?: return
        val draft = local.value.custom ?: return
        val per100 = draft.per100 ?: return
        accept(p.noteId, FoodChoice(draft.name.trim(), per100, source = Texts.PROPOSAL_OWN_SOURCE))
    }

    /** "пропустить": the entry stays without numbers; the food can still be added in the food base later. */
    override fun onProposalSkip(noteId: Long) {
        val p = openProposal(noteId) ?: return
        update { if (it.customFor == noteId) it.copy(customFor = null, custom = null) else it }
        viewModelScope.launch { diary.skipProposal(p.noteId) }
    }

    /** The open question is not worth answering: it is closed, the next message is a message of its own. */
    override fun onQuestionSkip() {
        val q = uiState.value.question ?: return
        viewModelScope.launch { diary.skipQuestion(q.id) }
    }

    // ---------- a change to the food base that waits for a yes ----------

    /** [apply]: the agent's change to the food base is made; otherwise it is dropped. */
    override fun onBaseChange(noteId: Long, apply: Boolean) {
        val c = uiState.value.feed.firstNotNullOfOrNull { (it as? FeedItem.NoteItem)?.baseChange?.takeIf { b -> b.noteId == noteId } } ?: return
        if (local.value.baseChangeBusy != null) return
        update { it.copy(baseChangeBusy = c.noteId) }
        viewModelScope.launch {
            diary.answerBaseChange(c.noteId, apply).fold(
                onSuccess = { update { it.copy(baseChangeBusy = null) } },
                onFailure = { e ->
                    update { it.copy(baseChangeBusy = null) }
                    showNotice(e.message ?: Texts.BASE_CHANGE_FAILED)
                },
            )
        }
    }

    // ---------- swiping a food away ----------

    private var pendingDelete: kotlinx.coroutines.Job? = null

    override fun onEntrySwipe(entryId: String) {
        val entry = uiState.value.feed.filterIsInstance<FeedItem.EntryItem>().firstOrNull { it.entry.id == entryId }?.entry ?: return
        commitDelete() // the one swiped before goes for good now: one "вернуть" at a time
        update {
            it.copy(
                hidden = it.hidden + entryId, undo = UndoUi(entryId, entry.name),
                editing = it.editing?.takeIf { e -> e.entryId != entryId }, partEdit = it.partEdit?.takeIf { e -> e.entryId != entryId },
            )
        }
        pendingDelete = viewModelScope.launch {
            delay(UNDO_MS)
            commitDelete()
        }
    }

    override fun onUndo() {
        val undo = local.value.undo ?: return
        pendingDelete?.cancel()
        pendingDelete = null
        update { it.copy(hidden = it.hidden - undo.entryId, undo = null) }
    }

    private fun commitDelete() {
        val undo = local.value.undo ?: return
        pendingDelete?.cancel()
        pendingDelete = null
        update { it.copy(undo = null) }
        // it stays hidden: the diary's own flow drops it once it is deleted, without it flashing back in between
        viewModelScope.launch { diary.deleteEntry(undo.entryId) }
    }

    // ---------- "Записать?" ----------

    /** [record]: the waiting food is counted from now on; otherwise it is taken back. */
    override fun onConfirm(record: Boolean) {
        val c = uiState.value.confirm ?: return
        val s = local.value
        if (s.confirmBusy || s.day != uiState.value.day) return
        val ids = c.entries.map { it.id }.filterNot { it in s.hidden }
        if (ids.isEmpty()) return
        val editingPending = (s.editing?.entryId ?: s.partEdit?.entryId) in ids
        if (record && editingPending) {
            if (s.editing?.valid == false) return
            val part = s.partEdit
            if (part != null && part.preview(c.entries.first { it.id == part.entryId }) == null) return
        }
        val write = if (editingPending && record) pendingWrite(s) else null
        val inFlight = ids.mapNotNull(saving::get)
        update { it.copy(confirmBusy = true) }
        viewModelScope.launch {
            try {
                for (save in inFlight) if (!save.await() && record) return@launch
                write?.invoke()
                diary.recordPending(ids, record)
                if (editingPending && local.value.editing == s.editing && local.value.partEdit == s.partEdit) onEditCancel()
                if (record) _effects.tryEmit(UiEffect.Confirm)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                showNotice(Texts.EDIT_FAILED)
            } finally {
                update { it.copy(confirmBusy = false) }
            }
        }
    }

    private fun accept(noteId: Long, choice: FoodChoice) {
        if (local.value.proposalBusy != null) return
        update { it.copy(proposalBusy = noteId) }
        viewModelScope.launch {
            diary.acceptProposal(noteId, choice).fold(
                onSuccess = {
                    update { it.copy(proposalBusy = null, customFor = null, custom = null) }
                    _effects.tryEmit(UiEffect.Confirm)
                },
                onFailure = { e ->
                    update { it.copy(proposalBusy = null) }
                    showNotice(e.message ?: Texts.CAMERA_FAILED)
                },
            )
        }
    }

    private fun showNotice(text: String) {
        update { it.copy(notice = text) }
        viewModelScope.launch {
            delay(NOTICE_MS)
            update { if (it.notice == text) it.copy(notice = null) else it }
        }
    }

    private companion object {
        const val NOTICE_MS = 4_000L
        const val UNDO_MS = 5_000L
        const val MAX_SHARED = 1_000
    }
}
