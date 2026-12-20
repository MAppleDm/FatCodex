package dev.dietapp.ui.main

import androidx.compose.ui.layout.ContentScale
import dev.dietapp.data.domain.Lang
import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.FlowRowScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.Button
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import android.graphics.BitmapFactory
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import dev.dietapp.Texts
import dev.dietapp.coreui.AppBubble
import dev.dietapp.coreui.AppTheme
import dev.dietapp.coreui.SwipeToDelete
import dev.dietapp.coreui.AppAppearance
import dev.dietapp.coreui.CalendarIcon
import dev.dietapp.coreui.DayLine
import dev.dietapp.coreui.DaySummary
import dev.dietapp.coreui.DetailLine
import dev.dietapp.coreui.EntryEditor
import dev.dietapp.coreui.EntryRow
import dev.dietapp.coreui.FeedNote
import dev.dietapp.coreui.ForwardIcon
import dev.dietapp.coreui.Hairline
import dev.dietapp.coreui.IconAction
import dev.dietapp.coreui.InputBar
import dev.dietapp.coreui.MoreIcon
import dev.dietapp.coreui.NoteTone
import dev.dietapp.coreui.MessageRow
import dev.dietapp.coreui.ProgressLine
import dev.dietapp.coreui.Sparkline
import dev.dietapp.coreui.TextAction
import dev.dietapp.coreui.formatInt
import dev.dietapp.coreui.formatKg
import dev.dietapp.data.domain.Entry
import dev.dietapp.data.domain.EntryStatus
import dev.dietapp.data.domain.NoteKind
import dev.dietapp.data.domain.OutboxState
import dev.dietapp.data.net.OFFLINE_MESSAGE
import dev.dietapp.ui.camera.CameraCapture
import dev.dietapp.ui.sound.LocalAddedSound
import java.time.format.DateTimeFormatter
import java.time.LocalDate
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.Flow
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import dev.dietapp.coreui.tap
import androidx.compose.ui.text.style.TextOverflow
import dev.dietapp.coreui.UnderlineField
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import dev.dietapp.coreui.formatGrams

private val DayFormat get() = DateTimeFormatter.ofPattern(if (Lang.en) "MMMM d" else "d MMMM", Lang.current.locale)

/**
 * The one screen: day summary on top, the feed in the middle, the input at the bottom.
 * [effects] carries the haptic confirmations; everything else is plain state.
 */
@Composable
fun MainScreen(state: MainUiState, actions: MainActions, effects: Flow<UiEffect>, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val focus = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val haptic = LocalHapticFeedback.current
    val sound = LocalAddedSound.current
    var conversationOpen by remember(state.day) { mutableStateOf(false) }
    val openConversation = {
        focus.clearFocus()
        keyboard?.hide()
        conversationOpen = true
    }
    LaunchedEffect(effects) {
        effects.collect { effect ->
            when (effect) {
                UiEffect.Confirm -> haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                UiEffect.Added -> sound.play()
            }
        }
    }

    val cameraPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) actions.onOpenCamera() else actions.onCameraDenied()
    }

    Box(modifier.fillMaxSize().background(AppTheme.colors.background)) {
        Column(Modifier.fillMaxSize().statusBarsPadding().imePadding()) {
            val coal = AppTheme.appearance == AppAppearance.Coal
            Column(
                Modifier.fillMaxWidth()
                    .padding(horizontal = if (coal) 12.dp else 0.dp, vertical = if (coal) 8.dp else 0.dp)
                    .clip(RoundedCornerShape(if (coal) 16.dp else 0.dp))
                    .background(AppTheme.colors.summary),
            ) {
                Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "FatCodex", style = AppTheme.type.body.copy(fontWeight = FontWeight.SemiBold),
                        maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
                    )
                    val shape = RoundedCornerShape(12.dp)
                    Row(
                        Modifier.testTag("history-date").clip(shape).border(1.dp, AppTheme.colors.border, shape)
                            .clickable(onClickLabel = Texts.HISTORY, role = Role.Button) {
                                focus.clearFocus()
                                keyboard?.hide()
                                actions.onOpenHistory()
                            }
                            .defaultMinSize(minHeight = 44.dp).padding(horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        CalendarIcon(AppTheme.colors.secondary)
                        Text(state.day.format(DayFormat), style = AppTheme.type.caption)
                    }
                    IconAction(actions::onOpenSettings, Texts.CD_SETTINGS) { MoreIcon(it) }
                }
                DaySummary(
                    kcal = state.totals.kcal.roundToInt(),
                    goal = state.goal,
                    protein = state.totals.protein.roundToInt(),
                    fat = state.totals.fat.roundToInt(),
                    carbs = state.totals.carbs.roundToInt(),
                    expanded = state.summaryExpanded,
                    onToggle = actions::onToggleSummary,
                    modifier = Modifier.testTag("summary"),
                    // another day, or the first load, shows its numbers at once; only a change of this day's total is counted
                    resetKey = state.day to state.loaded,
                ) { shownKcal -> SummaryDetails(state, shownKcal, openConversation) }
            }
            if (!coal) Hairline()

            if (!state.isToday) {
                DayLine(Texts.BACK_TO_TODAY, actions::onBackToToday)
            }

            Feed(state, actions, Modifier.weight(1f))

            // Open questions stay next to the relevant foods. Confirmation and undo sit above the input.
            state.confirm?.let { ConfirmPanel(it, actions) }
            state.undo?.let { UndoBar(it, actions) }
            state.notice?.let { Text(it, style = AppTheme.type.secondary, modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp).testTag("notice")) }
            InputBar(
                value = state.draft,
                onValueChange = actions::onDraftChange,
                onSend = actions::onSend,
                onCamera = {
                    val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
                    if (state.needsKey || granted) actions.onOpenCamera()
                    else cameraPermission.launch(Manifest.permission.CAMERA)
                },
                placeholder = Texts.INPUT_PLACEHOLDER,
                modifier = Modifier.navigationBarsPadding(),
            )
        }

        if (state.cameraOpen) {
            CameraCapture(
                onPhoto = actions::onPhoto, onFailed = actions::onCameraFailed, onGalleryFailed = actions::onGalleryFailed,
                onClose = actions::onCloseCamera,
            )
        }
        if (conversationOpen && state.conversation.isNotEmpty()) {
            ConversationSheet(state.conversation) { conversationOpen = false }
        }
    }
}

@Composable
private fun SummaryDetails(state: MainUiState, kcal: Int, openConversation: () -> Unit) {
    // the macros are already the second line of the header; here only what the header does not say.
    // [kcal] is the header's count, so the line and "Осталось" move with the number above them.
    state.goal?.let { goal ->
        ProgressLine(kcal.toFloat() / goal)
        Spacer(Modifier.height(8.dp))
        val left = goal - kcal
        // neutral wording either way: going over a goal is information, not a failure
        DetailLine(if (left >= 0) Texts.LEFT else Texts.OVER, "${formatInt(abs(left))} ${Texts.KCAL}")
    }
    state.weight?.let { w ->
        Spacer(Modifier.height(10.dp))
        // one weigh-in has no trend and nothing to draw yet
        val many = w.raw.size > 1
        DetailLine(Texts.WEIGHT, "${formatKg(w.latestKg)} ${Texts.KG}" + if (many) " · ${Texts.TREND} ${formatKg(w.trendKg)}" else "")
        if (many) Sparkline(w.raw, w.trend, Modifier.padding(top = 4.dp))
    }
    state.facts?.takeIf { !it.isEmpty }?.let { f ->
        Spacer(Modifier.height(10.dp))
        Text(Texts.WATCH, style = AppTheme.type.caption, modifier = Modifier.testTag("facts").padding(bottom = 2.dp))
        f.sleepMinutes?.let { DetailLine(Texts.FACT_SLEEP, Texts.sleepText(it)) }
        f.steps?.let { DetailLine(Texts.FACT_STEPS, formatInt(it)) }
        // several sessions of one kind are one line: "Тренировка ×4  120 мин"
        f.workouts.groupBy { it.kind }.forEach { (kind, sessions) ->
            DetailLine(Texts.workoutName(kind, sessions.size), "${sessions.sumOf { it.minutes }} ${Texts.MIN}")
        }
    }
    if (state.conversation.isNotEmpty()) {
        Row(Modifier.fillMaxWidth().padding(top = 6.dp).testTag("open-conversation").tap(onClick = openConversation)
            .heightIn(min = 44.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(Texts.DAY_CONVERSATION, style = AppTheme.type.secondary.copy(fontWeight = FontWeight.SemiBold, color = AppTheme.colors.recorded), modifier = Modifier.weight(1f))
            ForwardIcon(AppTheme.colors.recorded)
        }
    }
}

@Composable
private fun Feed(state: MainUiState, actions: MainActions, modifier: Modifier) {
    val listState = rememberLazyListState()
    val previous = remember { mutableStateOf<Pair<LocalDate, String?>?>(null) }
    val last = state.feed.lastOrNull()
    LaunchedEffect(state.day, state.loaded, state.feed.size, last?.key) {
        if (!state.loaded) return@LaunchedEffect
        val before = previous.value
        previous.value = state.day to last?.key
        if (state.editing != null || state.feed.isEmpty()) return@LaunchedEffect
        val oldLastKey = before?.second
        val wasAtLatest = listState.layoutInfo.visibleItemsInfo.takeLast(2).any { it.key == oldLastKey }
        if (before?.first != state.day || oldLastKey == null || wasAtLatest || (last is FeedItem.MessageItem && last.key != oldLastKey)) {
            listState.scrollToItem(state.feed.lastIndex)
        }
    }
    if (state.feed.isEmpty()) {
        Box(modifier.fillMaxWidth().padding(28.dp), contentAlignment = Alignment.Center) {
            if (state.loaded) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(Texts.NO_DAY_ENTRIES, style = AppTheme.type.body.copy(fontWeight = FontWeight.SemiBold), textAlign = TextAlign.Center)
                    if (state.isToday) Text(Texts.EMPTY_HINT, style = AppTheme.type.secondary, textAlign = TextAlign.Center)
                }
            }
        }
        return
    }
    LazyColumn(
        modifier.fillMaxWidth().testTag("feed"), state = listState,
        contentPadding = PaddingValues(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        items(state.feed, key = { it.key }) { item ->
            // No fade-out: a removed row that fades while the list scrolls to the bottom can stay behind as a ghost,
            // drawn over the row that took its place (seen on a device: the answered question over its answer).
            val animate = Modifier.animateItem(fadeInSpec = tween(120), placementSpec = tween(120), fadeOutSpec = null)
            when (item) {
                is FeedItem.EntryItem -> Column(animate) {
                    item.header?.let { MealHeading(it, it.preview(state.editing, state.partEdit)) }
                    EntryLine(item, state, actions, Modifier)
                }
                is FeedItem.WeightItem -> Column(
                    animate.padding(horizontal = 12.dp, vertical = 4.dp).clip(RoundedCornerShape(12.dp)).background(AppTheme.colors.surface),
                ) {
                    FlowRow(
                        Modifier.fillMaxWidth().tap { actions.onWeightTap(item.weight.id) }.heightIn(min = 44.dp)
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween, itemVerticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("${Texts.WEIGHT}  ${formatKg(item.weight.kg)} ${Texts.KG}", modifier = Modifier.padding(end = 10.dp),
                            style = AppTheme.type.mono.copy(fontWeight = FontWeight.Medium))
                        item.trendKg?.let { Text("${Texts.TREND} ${formatKg(it)} ${Texts.KG}", style = AppTheme.type.monoSecondary) }
                    }
                    if (item.actionsOpen) {
                        Row(Modifier.padding(horizontal = 8.dp)) {
                            Spacer(Modifier.weight(1f))
                            TextAction(Texts.DELETE, { actions.onWeightDelete(item.weight.id) }, color = AppTheme.colors.error)
                        }
                    }
                }
                is FeedItem.MessageItem -> Column(animate) {
                    val m = item.message
                    val p = item.pending
                    val failed = p?.state == OutboxState.Failed
                    val step = p?.agent
                    UserMessage(
                        item = item,
                        status = when {
                            p == null -> null
                            failed -> null // the red line under the message says it
                            step != null -> null // being read right now: the line under the message says what the agent does
                            p.error == OFFLINE_MESSAGE -> Texts.STATUS_OFFLINE
                            p.attempts > 0 -> Texts.STATUS_RETRY
                            else -> Texts.STATUS_WAITING
                        },
                        isError = failed,
                        progress = step?.let(Texts::agentStep),
                        onClick = if (p != null && !failed) ({ actions.onMessageTap(m.id) }) else null,
                        modifier = Modifier.testTag("message"),
                    )
                    if (failed) {
                        // the agent could not read it: one line of why, and the way to have it read again. A short reason and the
                        // buttons share a line; a long one (a refused key) takes its own and the buttons go below it.
                        FlowRow(
                            Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            itemVerticalAlignment = Alignment.CenterVertically,
                        ) {
                            p.error?.let {
                                Text(
                                    it, style = AppTheme.type.secondary.copy(color = AppTheme.colors.error),
                                    modifier = Modifier.padding(end = 8.dp).testTag("failed-note"),
                                )
                            }
                            TextAction(Texts.RETRY, { actions.onMessageRetry(m.id) }, Modifier.testTag("retry"), color = AppTheme.colors.error)
                            TextAction(Texts.REMOVE, { actions.onMessageDiscard(m.id) }, Modifier.testTag("discard"), color = AppTheme.colors.secondary)
                        }
                    }
                }
                is FeedItem.NoteItem -> when {
                    item.proposal != null -> ProposalCard(item.proposal, actions, animate)
                    item.baseChange != null -> BaseChangeCard(item.baseChange, actions, animate)
                    item.open -> QuestionCard(item.note.text, actions, animate)
                    else -> FeedNote(
                        text = item.note.text,
                        tone = if (item.note.kind == NoteKind.Error) NoteTone.Error else NoteTone.Info,
                        modifier = animate.testTag("note"),
                        onClick = if (item.note.kind == NoteKind.Error) ({ actions.onNoteTap(item.note.id) }) else null,
                    )
                }
            }
        }
    }
}

@Composable
private fun thumbnail(bytes: ByteArray?) = remember(bytes) {
    bytes?.let { BitmapFactory.decodeByteArray(it, 0, it.size)?.asImageBitmap() }
}

@Composable
private fun UserMessage(
    item: FeedItem.MessageItem, modifier: Modifier = Modifier, status: String? = null,
    isError: Boolean = false, progress: String? = null, onClick: (() -> Unit)? = null,
) {
    val thumb = thumbnail(item.thumb)
    val m = item.message
    MessageRow(
        text = listOfNotNull(Texts.PHOTO.takeIf { m.hasImage && thumb == null }, m.text).joinToString(" · "),
        thumbnail = thumb, thumbnailDescription = Texts.PHOTO, status = status, isError = isError,
        progress = progress, onClick = onClick, modifier = modifier,
    )
}

/** A read-only transcript. Live questions, retries and choices have a single set of controls in the diary. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ConversationSheet(items: List<FeedItem.ConversationItem>, close: () -> Unit) {
    ModalBottomSheet(
        onDismissRequest = close, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = AppTheme.colors.background,
    ) {
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(Texts.DAY_CONVERSATION, style = AppTheme.type.body.copy(fontWeight = FontWeight.SemiBold), modifier = Modifier.weight(1f))
            TextAction(Texts.EDIT_DONE, close, Modifier.testTag("close-conversation"), color = AppTheme.colors.recorded)
        }
        LazyColumn(Modifier.testTag("conversation"), contentPadding = PaddingValues(vertical = 12.dp)) {
            items(items, key = { it.key }) { item ->
                when (item) {
                    is FeedItem.MessageItem -> UserMessage(item)
                    is FeedItem.NoteItem -> when (item.note.kind) {
                        NoteKind.Answer -> MessageRow(item.note.text, status = null, isError = false, newTurn = false)
                        NoteKind.Question, NoteKind.Proposal, NoteKind.BaseChange -> FeedNote(item.note.text, NoteTone.Question)
                        NoteKind.Error -> FeedNote(item.note.text, NoteTone.Error)
                        NoteKind.Info, NoteKind.Reply -> FeedNote(item.note.text, NoteTone.Info)
                    }
                }
            }
        }
    }
}

@Composable
private fun MealHeading(header: MealHeader, total: MealTotals?) {
    val t = AppTheme.type
    val c = AppTheme.colors
    val photo = thumbnail(header.thumb)
    Row(
        Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (photo != null) {
            Image(photo, Texts.PHOTO, Modifier.size(40.dp).clip(RoundedCornerShape(10.dp)).testTag("meal-thumb"),
                contentScale = ContentScale.Crop)
        }
        header.time?.let {
            Text(Texts.clock(it), style = t.mono.copy(color = c.time, fontWeight = FontWeight.SemiBold),
                modifier = Modifier.testTag("entry-time"))
        }
        Hairline(Modifier.weight(1f))
        total?.let {
            Text("${Texts.MEAL_TOTAL} ${it.label()}", style = t.mono.copy(fontWeight = FontWeight.SemiBold),
                modifier = Modifier.testTag("meal-total"))
        }
    }
    if (total != null) {
        Text(
            macros(total.protein, total.fat, total.carbs),
            style = t.monoSecondary.copy(fontWeight = FontWeight.Medium, color = c.recorded),
            textAlign = TextAlign.End,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).testTag("meal-macros"),
        )
    }
}

@Composable
private fun EntryLine(item: FeedItem.EntryItem, state: MainUiState, actions: MainActions, modifier: Modifier) {
    val e = item.entry
    val editing = state.editing
    if (editing?.entryId != e.id) {
        val part = state.partEdit?.takeIf { it.entryId == e.id }
        val shown = part?.preview(e) ?: e
        val open = e.parts.isNotEmpty() && e.id in state.expandedParts
        // a swipe to the right deletes the food; "вернуть" above the input brings it back for a few seconds
        SwipeToDelete(Texts.DELETE, { actions.onEntrySwipe(e.id) }, modifier) { Column {
            EntryRow(
                name = e.name,
                grams = shown.grams,
                kcal = shown.kcal,
                approximate = e.status == EntryStatus.Uncertain,
                pending = e.pending,
                macros = shown.kcal?.let { portionMacros(shown) },
                expanded = if (e.parts.isEmpty()) null else open,
                onToggle = { actions.onPartsToggle(e.id) },
                onClick = { actions.onEditStart(e.id) },
                modifier = Modifier.testTag("entry"),
            )
            if (open) PartsList(e, part, actions)
        } }
        return
    }
    val shown = editing.preview(e)
    val p = e.per100
    EntryEditor(
        header = {
            EntryRow(
                name = shown.name, grams = shown.grams, kcal = shown.kcal, approximate = shown.status == EntryStatus.Uncertain,
                macros = shown.kcal?.let { portionMacros(shown) }, pending = e.pending,
                onClick = { actions.onEditStart(e.id) }, modifier = Modifier.testTag("entry"),
            )
        },
        source = when {
            p != null -> listOfNotNull(
                "${Texts.ENTRY_PER100}: ${num(p.kcal)} ${Texts.KCAL} · ${Texts.P} ${num(p.protein)} · ${Texts.F} ${num(p.fat)} · ${Texts.C} ${num(p.carbs)}",
                e.foodName?.takeIf { !it.equals(e.name, ignoreCase = true) },
            ).joinToString(" · ")
            e.kcal == null -> Texts.ENTRY_UNKNOWN
            else -> null
        },
        name = editing.name,
        grams = editing.grams,
        onName = actions::onEditName,
        onGrams = actions::onEditGrams,
        onDone = actions::onEditCommit,
        onDelete = actions::onEditDelete,
        modifier = modifier.testTag("editor"),
    )
}

/**
 * The ingredients of a dish that was eaten, under its row: what and how much of each. A tap on one lets its grams be changed
 * (more meat, no sour cream); the dish weighs what its ingredients now weigh and its numbers follow.
 */
@Composable
private fun PartsList(e: Entry, edit: PartEdit?, actions: MainActions) {
    val t = AppTheme.type
    Column(Modifier.fillMaxWidth().padding(start = 28.dp, end = 16.dp, bottom = 6.dp).testTag("parts")) {
        e.parts.forEachIndexed { i, p ->
            if (edit?.index == i) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(p.name, style = t.secondary, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    UnderlineField(
                        edit.grams, actions::onPartGrams, Modifier.width(76.dp).testTag("part-grams"), placeholder = Texts.GRAMS,
                        keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done, onImeAction = actions::onPartCommit, mono = true,
                    )
                    Text(" ${Texts.GRAMS}", style = t.monoSecondary)
                    TextAction(Texts.PART_DONE, actions::onPartCommit, Modifier.testTag("part-done"))
                }
            } else {
                Row(Modifier.fillMaxWidth().tap { actions.onPartEditStart(e.id, i) }.padding(vertical = 5.dp).testTag("part"), verticalAlignment = Alignment.CenterVertically) {
                    Text(p.name, style = t.secondary, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    Spacer(Modifier.width(12.dp))
                    Text("${formatGrams(p.grams)} ${Texts.GRAMS}", style = t.monoSecondary)
                    Text(formatInt(p.kcal), style = t.monoSecondary, textAlign = TextAlign.End, modifier = Modifier.width(60.dp))
                }
            }
        }
    }
}

/** A receipt can have several proposals. Each leaves the feed when the user chooses a value or skips it. */
@Composable
private fun ProposalCard(p: ProposalUi, actions: MainActions, modifier: Modifier) {
    val t = AppTheme.type
    val c = AppTheme.colors
    AppBubble(modifier.testTag("proposal"), wide = true) {
        Text(p.question, style = t.body.copy(fontWeight = FontWeight.SemiBold))
        val custom = p.custom
        if (custom == null) {
            val shape = RoundedCornerShape(12.dp)
            Spacer(Modifier.height(8.dp))
            p.choices.forEachIndexed { i, choice ->
                Row(
                    Modifier.fillMaxWidth().padding(top = 6.dp).clip(shape).background(c.background)
                        .border(1.dp, c.border, shape).tap(enabled = !p.busy) { actions.onProposalPick(p.noteId, i) }
                        .semantics { role = Role.Button }
                        .padding(start = 12.dp, end = 6.dp, top = 10.dp, bottom = 10.dp).testTag("choice"),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(choice.name, style = t.body)
                        val source = choice.source ?: choice.url?.let(::hostOf) ?: if (choice.estimated) Texts.PROPOSAL_TYPICAL else null
                        Text(
                            "${Texts.P} ${num(choice.per100.protein)} · ${Texts.F} ${num(choice.per100.fat)} · ${Texts.C} ${num(choice.per100.carbs)}",
                            style = t.caption,
                        )
                        source?.let { Text(it, style = t.caption, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                        if (choice.parts.isNotEmpty()) {
                            Text(Texts.dishOf(choice.parts), style = t.caption, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.testTag("choice-parts"))
                        }
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(horizontalAlignment = Alignment.End) {
                        Text("${if (choice.estimated) "~" else ""}${formatInt(choice.per100.kcal)}", style = t.mono.copy(color = c.recorded, fontWeight = FontWeight.SemiBold))
                        Text("${Texts.KCAL}/100 ${Texts.GRAMS}", style = t.caption)
                    }
                    ForwardIcon(c.secondary)
                }
            }
            ChatActions {
                ChatAction(Texts.PROPOSAL_SKIP, { actions.onProposalSkip(p.noteId) }, "proposal-skip", enabled = !p.busy)
                ChatAction(Texts.PROPOSAL_OWN, { actions.onProposalCustom(p.noteId) }, "proposal-own", enabled = !p.busy)
            }
        } else {
            UnderlineField(custom.name, { actions.onProposalDraft(custom.copy(name = it)) }, Modifier.testTag("own-name"),
                placeholder = Texts.FOODS_NAME, imeAction = ImeAction.Next)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(top = 4.dp)) {
                OwnNumber(Texts.KCAL, custom.kcal, "own-kcal", Modifier.weight(1f)) { actions.onProposalDraft(custom.copy(kcal = it)) }
                OwnNumber(Texts.P, custom.protein, "own-protein", Modifier.weight(1f)) { actions.onProposalDraft(custom.copy(protein = it)) }
                OwnNumber(Texts.F, custom.fat, "own-fat", Modifier.weight(1f)) { actions.onProposalDraft(custom.copy(fat = it)) }
                OwnNumber(Texts.C, custom.carbs, "own-carbs", Modifier.weight(1f)) { actions.onProposalDraft(custom.copy(carbs = it)) }
            }
            Text(Texts.FOODS_PER100, style = t.caption, modifier = Modifier.padding(top = 4.dp))
            ChatActions {
                ChatAction(Texts.CANCEL, actions::onProposalBack, "own-back", enabled = !p.busy)
                ChatAction(Texts.PROPOSAL_SAVE, actions::onProposalSave, "own-save", primary = true, enabled = custom.canSave && !p.busy)
            }
        }
    }
}

/**
 * The agent wants to delete or change one of the user's foods and may not without a yes: the question says what and
 * how the values would change, "да" makes the change, "нет" leaves the food as it is.
 */
@Composable
private fun BaseChangeCard(b: BaseChangeUi, actions: MainActions, modifier: Modifier) {
    AppBubble(modifier.testTag("base-change"), wide = true) {
        val lines = b.question.lines()
        Text(lines.first(), style = AppTheme.type.body.copy(fontWeight = FontWeight.SemiBold))
        lines.drop(1).forEach { Text(it, style = AppTheme.type.caption) }
        ChatActions {
            ChatAction(Texts.BASE_CHANGE_NO, { actions.onBaseChange(b.noteId, false) }, "base-change-no", enabled = !b.busy)
            ChatAction(Texts.BASE_CHANGE_YES, { actions.onBaseChange(b.noteId, true) }, "base-change-yes", primary = true, enabled = !b.busy)
        }
    }
}

/** The next message answers the open question, or "пропустить" closes it. */
@Composable
private fun QuestionCard(text: String, actions: MainActions, modifier: Modifier) {
    AppBubble(modifier.testTag("question-open"), wide = true) {
        Text(Texts.CLARIFICATION, style = AppTheme.type.caption.copy(color = AppTheme.colors.recorded, fontWeight = FontWeight.SemiBold))
        Text(text, style = AppTheme.type.body, modifier = Modifier.padding(top = 4.dp).testTag("question"))
        Text(Texts.QUESTION_HINT, style = AppTheme.type.secondary, modifier = Modifier.padding(top = 8.dp))
        ChatActions {
            ChatAction(Texts.SKIP, actions::onQuestionSkip, "question-skip")
        }
    }
}

/** "Удалено: гречка · вернуть" for the few seconds a swiped food can still come back. */
@Composable
private fun UndoBar(u: UndoUi, actions: MainActions) {
    Column(Modifier.fillMaxWidth().background(AppTheme.colors.background).testTag("undo")) {
        Hairline()
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(Texts.deleted(u.name), style = AppTheme.type.secondary, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            TextAction(Texts.UNDO, actions::onUndo, Modifier.testTag("undo-action"))
        }
    }
}

/** Pending foods and their combined energy, above the input. */
@Composable
private fun ConfirmPanel(c: ConfirmUi, actions: MainActions) {
    val t = AppTheme.type
    val colors = AppTheme.colors
    val shape = RoundedCornerShape(16.dp)
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 2.dp).clip(shape)
            .background(colors.summary).border(1.dp, colors.border, shape).testTag("confirm")
            .padding(start = 14.dp, end = 10.dp, top = 10.dp, bottom = 4.dp),
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(Texts.CONFIRM_QUESTION, style = t.body.copy(fontWeight = FontWeight.SemiBold), modifier = Modifier.weight(1f))
            c.total?.let {
                Text(it.label(), style = t.mono.copy(color = colors.recorded), modifier = Modifier.testTag("confirm-total"))
            }
        }
        Text(
            c.entries.joinToString(", ") { it.name }, style = t.secondary, maxLines = 2, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 4.dp).testTag("confirm-what"),
        )
        ChatActions {
            ChatAction(Texts.CONFIRM_DROP, { actions.onConfirm(false) }, "confirm-drop", enabled = !c.busy)
            ChatAction(Texts.CONFIRM_RECORD, { actions.onConfirm(true) }, "confirm-record", primary = true, enabled = !c.busy && c.valid)
        }
    }
}

@Composable
private fun ChatActions(content: @Composable FlowRowScope.() -> Unit) {
    FlowRow(
        Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.End),
        itemVerticalAlignment = Alignment.CenterVertically, content = content,
    )
}

@Composable
private fun ChatAction(text: String, onClick: () -> Unit, tag: String, primary: Boolean = false, enabled: Boolean = true) {
    val label: @Composable () -> Unit = {
        Text(text, style = AppTheme.type.secondary.copy(color = Color.Unspecified, fontWeight = FontWeight.SemiBold))
    }
    if (primary) {
        Button(onClick, modifier = Modifier.testTag(tag), enabled = enabled) { label() }
    } else {
        TextButton(onClick, modifier = Modifier.testTag(tag), enabled = enabled) { label() }
    }
}

private fun MealTotals.label() = "${if (approximate) "~" else ""}${formatInt(kcal)} ${Texts.KCAL}"

private fun portionMacros(entry: Entry) = macros(entry.protein, entry.fat, entry.carbs)

private fun macros(protein: Double?, fat: Double?, carbs: Double?): String {
    fun amount(v: Double?) = v?.let { num(Math.round(it * 10) / 10.0) } ?: "—"
    return "${Texts.P} ${amount(protein)} · ${Texts.F} ${amount(fat)} · ${Texts.C} ${amount(carbs)}"
}

@Composable
private fun OwnNumber(label: String, value: String, tag: String, modifier: Modifier, onChange: (String) -> Unit) {
    Column(modifier) {
        Text(label, style = AppTheme.type.caption)
        UnderlineField(
            value, { text -> onChange(text.filter { it.isDigit() || it == '.' || it == ',' }.take(6)) }, Modifier.testTag(tag),
            keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Next, mono = true,
        )
    }
}

private fun num(v: Double): String =
    if (v == Math.rint(v)) v.toLong().toString() else String.format(Locale.ROOT, "%.1f", v).let { if (Lang.en) it else it.replace('.', ',') }

private fun hostOf(url: String): String? = runCatching { java.net.URI(url).host?.removePrefix("www.") }.getOrNull()
