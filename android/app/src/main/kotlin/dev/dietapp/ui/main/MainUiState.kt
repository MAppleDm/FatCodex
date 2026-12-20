package dev.dietapp.ui.main

import dev.dietapp.data.domain.DayContent
import dev.dietapp.data.domain.Dish
import dev.dietapp.data.domain.Entry
import dev.dietapp.data.domain.EntryStatus
import dev.dietapp.data.domain.FoodChoice
import dev.dietapp.data.domain.NoteKind
import dev.dietapp.data.domain.Message
import dev.dietapp.data.domain.Note
import dev.dietapp.data.domain.NutrientMath
import dev.dietapp.data.domain.OutboxMessage
import dev.dietapp.data.domain.Profile
import dev.dietapp.data.domain.Totals
import dev.dietapp.data.domain.Weight
import dev.dietapp.data.domain.WeightTrend
import dev.dietapp.data.local.Capabilities
import java.time.Instant
import java.time.LocalDate

enum class Screen { Main, Settings, Foods, Journal, Export, Agent, About, History, Me, Watch }


/** Shared by the foods from one input. Only the first visible row carries the header. */
data class MealHeader(private val foods: List<Entry>, val thumb: ByteArray?) {
    val time = foods.firstOrNull { !it.pending }?.eatenAt
    val total = if (foods.size > 1 && foods.none { it.pending }) foods.mealTotals() else null

    fun preview(edit: EditState?, part: PartEdit?): MealTotals? {
        if (total == null) return null
        val next = foods.preview(edit, part) ?: return null
        return if (next === foods) total else next.mealTotals()
    }
}

data class MealTotals(
    val kcal: Double,
    val protein: Double?,
    val fat: Double?,
    val carbs: Double?,
    val approximate: Boolean,
)

/** Round only after summing. A missing nutrient makes just that nutrient unknown. */
private fun List<Entry>.mealTotals(): MealTotals? {
    if (isEmpty() || any { it.kcal == null }) return null
    val totals = Totals.of(this)
    return MealTotals(
        kcal = totals.kcal,
        protein = totals.protein.takeIf { all { it.protein != null } },
        fat = totals.fat.takeIf { all { it.fat != null } },
        carbs = totals.carbs.takeIf { all { it.carbs != null } },
        approximate = any { it.status == EntryStatus.Uncertain },
    )
}

sealed interface FeedItem {
    val key: String

    data class EntryItem(val entry: Entry, val header: MealHeader? = null) : FeedItem {
        override val key get() = "e:${entry.id}"
    }

    data class WeightItem(val weight: Weight, val trendKg: Double?, val actionsOpen: Boolean) : FeedItem {
        override val key get() = "w:${weight.id}"
    }

    /** The full exchange stays available from the day summary even after a decision leaves the feed. */
    sealed interface ConversationItem : FeedItem

    data class MessageItem(val message: Message, val pending: OutboxMessage?, val thumb: ByteArray? = null) : ConversationItem {
        override val key get() = "m:${message.id}"
    }

    /**
     * A line from the app, or the user's pick. While it waits for the user: [proposal] for an offer of values,
     * [baseChange] for a change to the food base, [open] for a question answered by the next message.
     */
    data class NoteItem(
        val note: Note,
        val proposal: ProposalUi? = null,
        val baseChange: BaseChangeUi? = null,
        val open: Boolean = false,
    ) : ConversationItem {
        override val key get() = "n:${note.id}"

        val actionable get() = open || proposal != null || baseChange != null
        val result get() = note.kind == NoteKind.Reply || note.kind == NoteKind.Error
    }
}

/** Keep the initial text so closing the editor cannot silently round the stored amount or undo a concurrent correction. */
data class EditState(
    val entryId: String, val name: String, val grams: String,
    val initialName: String = name, val initialGrams: String = grams,
) {
    val amount get() = grams.replace(',', '.').toDoubleOrNull()?.takeIf { it > 0 && it <= 5000 }
    val valid get() = name.isNotBlank() && (grams == initialGrams || amount != null)

    fun preview(entry: Entry): Entry {
        val renamed = if (name == initialName || name.isBlank()) entry else entry.copy(name = name.trim())
        val value = amount?.takeIf { grams != initialGrams && it != entry.grams } ?: return renamed
        // The diary also clears the estimate when the person supplies an exact amount.
        val scaled = NutrientMath.rescale(renamed, value)
        return if (entry.status == EntryStatus.Uncertain) scaled.copy(status = EntryStatus.Ok) else scaled
    }
}

/** One ingredient of a dish being changed: which entry, which ingredient, and the grams as typed. */
data class PartEdit(val entryId: String, val index: Int, val grams: String, val initialGrams: String = grams) {
    /** Zero removes this ingredient's contribution, but the whole dish must still weigh something. */
    fun preview(entry: Entry): Entry? {
        val part = entry.parts.getOrNull(index) ?: return null
        if (grams == initialGrams) return entry
        val value = grams.replace(',', '.').toDoubleOrNull()?.takeIf { it in 0.0..Dish.MAX_PART_GRAMS } ?: return null
        if (value == part.grams) return entry
        val parts = entry.parts.toMutableList().also { it[index] = part.copy(grams = value) }
        val per100 = Dish.per100(parts) ?: return null
        val sum = Dish.totals(parts)
        return entry.copy(parts = parts, grams = Dish.grams(parts), per100 = per100,
            kcal = sum.kcal, protein = sum.protein, fat = sum.fat, carbs = sum.carbs)
    }
}

data class WeightSummary(val latestKg: Double, val trendKg: Double, val raw: List<Double>, val trend: List<Double>)

/** Everything the main screen renders. */
data class MainUiState(
    val day: LocalDate,
    val today: LocalDate,
    val goal: Int?,
    val totals: Totals,
    val feed: List<FeedItem>,
    val conversation: List<FeedItem.ConversationItem> = emptyList(),
    val summaryExpanded: Boolean = false,
    /** What is on screen is this day's own content: false before it has been read and in the moment another day is opened. */
    val loaded: Boolean = true,
    val weight: WeightSummary? = null,
    val draft: String = "",
    val editing: EditState? = null,
    /** A short transient message above the input. */
    val notice: String? = null,
    val cameraOpen: Boolean = false,
    val screen: Screen = Screen.Main,
    val capabilities: Capabilities = Capabilities(),
    /** The latest offer of values still waiting for a pick (each open one is also on its line of the feed). */
    val proposal: ProposalUi? = null,
    /** The latest "Удалить «X» из базы?" still waiting for a yes or a no. */
    val baseChange: BaseChangeUi? = null,
    /** The app's open question, answered by the next message. */
    val question: Note? = null,
    /** "Записать?" for the day's food that waits for the user, shown above the input. */
    val confirm: ConfirmUi? = null,
    /** A food just swiped away: "вернуть" brings it back for a few seconds, then it is deleted. */
    val undo: UndoUi? = null,
    /** Dishes whose ingredients are shown (entry ids), and the ingredient being changed. */
    val expandedParts: Set<String> = emptySet(),
    val partEdit: PartEdit? = null,
    /** What the watch said about this day, if anything. */
    val facts: dev.dietapp.data.domain.DayFacts? = null,
) {
    val isToday get() = day == today
    val isEmpty get() = feed.isEmpty()

    /** Without a server and without a model key nothing but a weigh-in can be read, so sending and the camera say so instead. */
    val needsKey get() = capabilities.local && !capabilities.modelKey
}

/**
 * "Нашёл «сосиски Ремит рубленые». Какие значения занести в базу?" with the options, or the user's own values being
 * typed ([custom] not null).
 */
data class ProposalUi(
    val noteId: Long,
    val question: String,
    val choices: List<FoodChoice>,
    val custom: ChoiceDraft? = null,
    val busy: Boolean = false,
)

/** A change to the user's food base waiting for "да" or "нет". [question] may have several lines (what it is now, what it becomes). */
data class BaseChangeUi(val noteId: Long, val question: String, val busy: Boolean = false)

/** "Удалено: гречка · вернуть". */
data class UndoUi(val entryId: String, val name: String)

/** The day's food waiting for "записать" or "не записывать". */
data class ConfirmUi(val entries: List<Entry>, val busy: Boolean = false, val valid: Boolean = true) {
    val total = if (valid) entries.mealTotals() else null

    fun preview(edit: EditState?, part: PartEdit?): ConfirmUi {
        val next = entries.preview(edit, part) ?: return copy(valid = false)
        return if (next === entries) this else copy(entries = next)
    }
}

/** Only the group being edited previews a new portion. Null means the amount cannot be totalled yet. */
private fun List<Entry>.preview(edit: EditState?, part: PartEdit?): List<Entry>? {
    val id = edit?.entryId ?: part?.entryId ?: return this
    val index = indexOfFirst { it.id == id }
    if (index < 0) return this
    val entry = this[index]
    val next = if (edit != null) edit.preview(entry).takeIf { edit.valid } else part?.preview(entry)
    if (next == null) return null
    return if (next === entry) this else toMutableList().also { it[index] = next }
}

/** The user's own values for a proposed food, as typed. */
data class ChoiceDraft(
    val name: String = "",
    val kcal: String = "",
    val protein: String = "",
    val fat: String = "",
    val carbs: String = "",
) {
    val per100: dev.dietapp.data.domain.Per100?
        get() {
            val v = listOf(kcal, protein, fat, carbs).map { it.replace(',', '.').toDoubleOrNull() ?: return null }
            return dev.dietapp.data.domain.Per100(v[0], v[1], v[2], v[3])
        }
    val canSave get() = name.isNotBlank() && per100 != null
}

/** One-shot things the UI does that are not state. */
sealed interface UiEffect {
    /** A record was confirmed: a short haptic tick instead of any visual flourish. */
    data object Confirm : UiEffect

    /** A food (or a weight) is in the diary for good, counted: the short sound, like a messenger's for a message. */
    data object Added : UiEffect
}

/** The parts of the state that only live in the view model. */
internal data class Local(
    val day: LocalDate,
    val today: LocalDate,
    val draft: String = "",
    val summaryExpanded: Boolean = false,
    val editing: EditState? = null,
    val weightActionsId: String? = null,
    val notice: String? = null,
    val cameraOpen: Boolean = false,
    val screen: Screen = Screen.Main,
    /** The proposal being answered with the user's own values, and those values. */
    val customFor: Long? = null,
    val custom: ChoiceDraft? = null,
    val proposalBusy: Long? = null,
    val baseChangeBusy: Long? = null,
    val confirmBusy: Boolean = false,
    /** The small pictures of the day's photo messages, by message id, as they have been read from the phone. */
    val thumbs: Map<String, ByteArray> = emptyMap(),
    val expandedParts: Set<String> = emptySet(),
    val partEdit: PartEdit? = null,
    /** Foods swiped away and not deleted yet (the undo window): out of the feed and the totals. */
    val hidden: Set<String> = emptySet(),
    val undo: UndoUi? = null,
)

private const val TREND_POINTS = 30

internal fun buildState(
    local: Local,
    dayContent: DayContent,
    allWeights: List<Weight>,
    profile: Profile,
    capabilities: Capabilities = Capabilities(),
    loaded: Boolean = true,
): MainUiState {
    val content = when {
        !loaded -> DayContent.Empty
        local.hidden.isEmpty() -> dayContent
        else -> dayContent.copy(entries = dayContent.entries.filter { it.id !in local.hidden })
    }
    val trend = WeightTrend.compute(allWeights)
    val trendByDay = trend.associate { it.day to it.trend }

    // A swiped entry and its open controls disappear and return together during the undo window.
    val active = content.notes.filter { !it.resolved && it.targetEntryId !in local.hidden }
    val proposals = active.filter { it.kind == NoteKind.Proposal && it.choices.isNotEmpty() }.associate { n ->
        n.id to ProposalUi(
            noteId = n.id, question = n.text, choices = n.choices,
            custom = local.custom?.takeIf { local.customFor == n.id },
            busy = local.proposalBusy == n.id,
        )
    }
    val changes = active.filter { it.kind == NoteKind.BaseChange }.associate { n ->
        n.id to BaseChangeUi(n.id, n.text, busy = local.baseChangeBusy == n.id)
    }
    val question = active.lastOrNull { it.kind == NoteKind.Question }

    val pending = content.outbox.associateBy { it.id }
    val messages = content.messages.associateByTo(linkedMapOf()) { it.id }
    for (o in content.outbox) messages.getOrPut(o.id) { Message(o.id, o.day, o.text, o.hasImage, o.createdAt) }
    val meals = content.entries.groupBy { e -> e.mealId?.let { "m:$it" } ?: "e:${e.id}" }
    val notes = content.notes.map { n -> FeedItem.NoteItem(n, proposals[n.id], changes[n.id], open = n.id == question?.id) }
    // Only repeat the original text when there is no food to give an answer or question context.
    val needsContext = notes.filter { it.result || it.open }.mapNotNullTo(hashSetOf()) { it.note.messageId }
    data class Row(val at: Instant, val anchor: String, val order: Int, val item: FeedItem)
    val rows = buildList {
        messages.values.forEach { add(Row(it.at, "m:${it.id}", 0, FeedItem.MessageItem(it, pending[it.id], local.thumbs[it.id]))) }
        for ((anchor, meal) in meals) {
            val foods = meal.sortedWith(compareBy(Entry::position, Entry::id))
            val first = foods.first()
            val at = messages[first.mealId]?.at ?: first.eatenAt
            val header = MealHeader(foods, local.thumbs[first.mealId])
            foods.forEachIndexed { index, e ->
                add(Row(at, anchor, 1, FeedItem.EntryItem(e, header.takeIf { index == 0 })))
            }
        }
        content.weights.forEach {
            add(Row(it.updatedAt, "w:${it.id}", 0, FeedItem.WeightItem(it, trendByDay[it.day], local.weightActionsId == it.id)))
        }
        notes.forEach { item ->
            val m = messages[item.note.messageId]
            add(Row(m?.at ?: item.note.createdAt, m?.let { "m:${it.id}" } ?: "n", 2, item))
        }
    }.sortedWith(compareBy(Row::at, Row::anchor, Row::order)).map { it.item }
    val feed = rows.filter { item ->
        when (item) {
            is FeedItem.EntryItem, is FeedItem.WeightItem -> true
            is FeedItem.MessageItem -> item.pending != null || (item.key !in meals && item.message.id in needsContext)
            is FeedItem.NoteItem -> item.actionable || item.result
        }
    }

    // a food a question or an offer is about waits for its answer, not for "записать": recording it now would count it without numbers
    val asked = active.filter { it.kind == NoteKind.Question || it.id in proposals }.mapNotNullTo(HashSet()) { it.targetEntryId }
    val waiting = content.entries.filter { it.pending && it.id !in asked }
    val confirm = if (waiting.isEmpty()) null else ConfirmUi(waiting, busy = local.confirmBusy).preview(local.editing, local.partEdit)

    val points = trend.takeLast(TREND_POINTS)
    return MainUiState(
        day = local.day,
        today = local.today,
        goal = profile.calorieGoal,
        // food waiting for "записать" is shown, but not counted until it is confirmed
        totals = Totals.of(content.entries.filterNot { it.pending }),
        feed = feed,
        conversation = rows.filterIsInstance<FeedItem.ConversationItem>(),
        summaryExpanded = local.summaryExpanded,
        loaded = loaded,
        weight = points.lastOrNull()?.let {
            WeightSummary(it.raw, it.trend, points.map { p -> p.raw }, points.map { p -> p.trend })
        },
        draft = local.draft,
        editing = local.editing,
        notice = local.notice,
        cameraOpen = local.cameraOpen,
        screen = local.screen,
        capabilities = capabilities,
        proposal = proposals.values.lastOrNull(),
        baseChange = changes.values.lastOrNull(),
        question = question,
        confirm = confirm,
        undo = local.undo,
        expandedParts = local.expandedParts,
        partEdit = local.partEdit,
        facts = content.facts,
    )
}
