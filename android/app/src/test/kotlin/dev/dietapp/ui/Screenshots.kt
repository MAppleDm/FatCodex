package dev.dietapp.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.dietapp.MainDispatcherRule
import dev.dietapp.TODAY
import dev.dietapp.coreui.AppTheme
import dev.dietapp.coreui.AppAppearance
import dev.dietapp.data.domain.DayContent
import dev.dietapp.data.domain.EntryStatus
import dev.dietapp.data.domain.Note
import dev.dietapp.data.domain.NoteKind
import dev.dietapp.data.domain.OutboxMessage
import dev.dietapp.data.domain.OutboxState
import dev.dietapp.data.domain.Profile
import dev.dietapp.data.domain.Weight
import dev.dietapp.entry
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Density
import androidx.compose.ui.platform.LocalDensity
import dev.dietapp.data.domain.Food
import dev.dietapp.data.domain.Message
import dev.dietapp.data.domain.Per100
import dev.dietapp.ui.foods.FoodEdit
import dev.dietapp.ui.foods.FoodsActions
import dev.dietapp.ui.foods.FoodsScreen
import dev.dietapp.ui.foods.FoodsUiState
import dev.dietapp.ui.login.LoginScreen
import dev.dietapp.ui.login.LoginStep
import dev.dietapp.ui.login.LoginUiState
import dev.dietapp.ui.main.EditState
import dev.dietapp.ui.main.MainActions
import dev.dietapp.ui.main.MainScreen
import dev.dietapp.ui.main.MainUiState
import dev.dietapp.ui.main.buildState
import dev.dietapp.ui.main.Local
import dev.dietapp.ui.about.AboutScreen
import dev.dietapp.ui.agent.AgentScreen
import dev.dietapp.ui.history.HistoryScreen
import dev.dietapp.ui.settings.SettingsScreen
import dev.dietapp.ui.settings.SettingsUiState
import java.io.File
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.flow.emptyFlow
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Renders the screens to PNG so the design can be looked at without a device:
 *   ./gradlew :app:testDebugUnitTest --tests "*ScreenshotTest" -Pscreenshots=<output dir>
 * Skipped in normal runs.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w360dp-h740dp-xhdpi")
class ScreenshotTest {
    @get:Rule(order = 0) val mainRule = MainDispatcherRule()
    @get:Rule(order = 1) val compose = createComposeRule()

    private val outDir: File? = System.getProperty("screenshots.dir")?.takeIf { it.isNotBlank() }?.let(::File)

    private object Noop : MainActions {
        override fun onProposalPick(noteId: Long, index: Int) = Unit
        override fun onProposalCustom(noteId: Long) = Unit
        override fun onProposalDraft(draft: dev.dietapp.ui.main.ChoiceDraft) = Unit
        override fun onProposalSave() = Unit
        override fun onProposalSkip(noteId: Long) = Unit
        override fun onProposalBack() = Unit
        override fun onConfirm(record: Boolean) = Unit
        override fun onBaseChange(noteId: Long, apply: Boolean) = Unit
        override fun onEntrySwipe(entryId: String) = Unit
        override fun onUndo() = Unit
        override fun onQuestionSkip() = Unit
        override fun onDraftChange(text: String) = Unit
        override fun onSend() = Unit
        override fun onToggleSummary() = Unit
        override fun onEditStart(entryId: String) = Unit
        override fun onEditName(text: String) = Unit
        override fun onEditGrams(text: String) = Unit
        override fun onEditCommit() = Unit
        override fun onEditDelete() = Unit
        override fun onWeightTap(weightId: String) = Unit
        override fun onWeightDelete(weightId: String) = Unit
        override fun onMessageTap(messageId: String) = Unit
        override fun onPartsToggle(entryId: String) = Unit
        override fun onPartEditStart(entryId: String, index: Int) = Unit
        override fun onPartGrams(text: String) = Unit
        override fun onPartCommit() = Unit
        override fun onMessageRetry(messageId: String) = Unit
        override fun onMessageDiscard(messageId: String) = Unit
        override fun onNoteTap(noteId: Long) = Unit
        override fun onBackToToday() = Unit
        override fun onOpenSettings() = Unit
        override fun onOpenHistory() = Unit
        override fun onCameraDenied() = Unit
        override fun onCloseSettings() = Unit
        override fun onOpenCamera() = Unit
        override fun onCloseCamera() = Unit
        override fun onPhoto(jpeg: ByteArray) = Unit
        override fun onCameraFailed() = Unit
        override fun onGalleryFailed() = Unit
    }

    private object NoopFoods : FoodsActions {
        override fun onQuery(text: String) = Unit
        override fun onNew() = Unit
        override fun onEdit(food: Food) = Unit
        override fun onEditChange(edit: FoodEdit) = Unit
        override fun onSave() = Unit
        override fun onDelete() = Unit
        override fun onCancel() = Unit
    }

    private fun shot(name: String, dark: Boolean, appearance: AppAppearance = AppAppearance.System, content: @Composable () -> Unit) {
        val dir = outDir
        assumeTrue("set -Pscreenshots=<dir> to render screenshots", dir != null)
        compose.setContent { AppTheme(darkTheme = dark, appearance = appearance) { content() } }
        compose.waitForIdle()
        dir!!.mkdirs()
        File(dir, "$name.png").outputStream().use {
            compose.onRoot().captureToImage().asAndroidBitmap().compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it)
        }
    }

    private fun sampleState(expanded: Boolean = false, editing: EditState? = null, withExtras: Boolean = true): MainUiState {
        val at = { h: Int, m: Int -> "2026-09-30T%02d:%02d:00Z".format(h, m) }
        val messages = listOf(
            Message("m1", TODAY, "овсянка 60 г и банан", false, Instant.parse(at(4, 55))),
            Message("m2", TODAY, "куриная грудка 150, гречка 200, масло", false, Instant.parse(at(9, 30))),
        ) + if (withExtras) listOf(
            Message("m3", TODAY, "казеиновый протеин 30 грамм с водой", false, Instant.parse(at(12, 40))),
            Message("m4", TODAY, "суши", false, Instant.parse(at(13, 10))),
            Message("p1", TODAY, "кофе с молоком", false, Instant.parse(at(14, 0))),
        ) else emptyList()
        val entries = listOf(
            entry("1", "овсянка на молоке", 60.0, 228.0, at = at(4, 55)).copy(mealId = "m1", protein = 8.1, fat = 4.2, carbs = 38.0),
            entry("2", "банан", 120.0, 107.0, at = at(4, 55)).copy(mealId = "m1", position = 1, protein = 1.3, fat = 0.4, carbs = 27.4),
            entry("3", "куриная грудка", 150.0, 248.0, at = at(9, 30)).copy(mealId = "m2", protein = 46.5, fat = 5.4, carbs = 0.0),
            entry("4", "гречка", 200.0, 184.0, at = at(9, 30)).copy(mealId = "m2", position = 1, protein = 6.8, fat = 1.2, carbs = 39.9),
            entry("5", "сливочное масло", 20.0, 143.0, at = at(9, 30), status = EntryStatus.Uncertain)
                .copy(mealId = "m2", position = 2, protein = 0.2, fat = 16.2, carbs = 0.0),
        ) + if (withExtras) listOf(
            entry("7", "казеиновый протеин", 30.0, 108.0, at = at(12, 40), status = EntryStatus.Uncertain)
                .copy(mealId = "m3", protein = 24.0, fat = 0.5, carbs = 2.4),
            entry("8", "вода", 250.0, 0.0, at = at(12, 40)).copy(mealId = "m3", position = 1, protein = 0.0, fat = 0.0, carbs = 0.0),
            entry("6", "суши", 300.0, null, at = at(13, 10), status = EntryStatus.Unmatched).copy(mealId = "m4"),
        ) else emptyList()
        val weights = listOf(83.1, 82.9, 83.0, 82.6, 82.4, 82.5, 82.1).mapIndexed { i, kg ->
            Weight("w$i", LocalDate.parse("2026-09-24").plusDays(i.toLong()), kg, Instant.parse("2026-09-${24 + i}T05:00:00Z"))
        }
        val content = DayContent(
            entries = entries,
            outbox = if (withExtras) listOf(
                OutboxMessage("p1", "кофе с молоком", false, TODAY, Instant.parse("2026-09-30T14:00:00Z"), OutboxState.Queued, "Нет связи с сервером.", 1),
            ) else emptyList(),
            notes = if (withExtras) listOf(
                Note(2, TODAY, NoteKind.Info, "Добавил в базу: казеиновый протеин — 360 ккал · Б 80 · Ж 1,5 · У 8 на 100 г (оценка)", null,
                    Instant.parse("2026-09-30T12:40:05Z"), "m3"),
                Note(1, TODAY, NoteKind.Question, "Не нашёл «суши» в базе продуктов. Что это точнее?", "6", Instant.parse("2026-09-30T13:11:00Z"), "m4"),
            ) else emptyList(),
            weights = weights.filter { it.day == TODAY },
            messages = messages,
        )
        return buildState(Local(day = TODAY, today = TODAY, summaryExpanded = expanded, editing = editing), content, weights, Profile("me@example.com", 1900))
    }

    @Test fun mainResultsPaper() = shot("main_results_paper", dark = false) {
        MainScreen(sampleState(withExtras = false), Noop, emptyFlow())
    }

    @Test fun mainResultsCoal() = shot("main_results_coal", dark = true) {
        MainScreen(sampleState(withExtras = false), Noop, emptyFlow())
    }

    @Test fun mainResultsMatcha() = shot("main_results_matcha", dark = false, appearance = AppAppearance.Matcha) {
        MainScreen(sampleState(withExtras = false), Noop, emptyFlow())
    }

    @Test fun mainLight() = shot("main_light", dark = false) { MainScreen(sampleState(), Noop, emptyFlow()) }

    @Test fun mainDark() = shot("main_dark", dark = true) { MainScreen(sampleState(), Noop, emptyFlow()) }

    @Test fun mainMatcha() = shot("main_matcha", dark = false, appearance = AppAppearance.Matcha) {
        MainScreen(sampleState(), Noop, emptyFlow())
    }

    @Test fun mainExpandedMatcha() = shot("main_expanded_matcha", dark = false, appearance = AppAppearance.Matcha) {
        MainScreen(sampleState(expanded = true), Noop, emptyFlow())
    }

    @Test @Config(qualifiers = "w320dp-h640dp-xhdpi")
    fun mainMatchaLargeText() = shot("main_matcha_large_text", dark = false, appearance = AppAppearance.Matcha) {
        val density = LocalDensity.current
        CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale = 1.5f)) {
            MainScreen(sampleState(withExtras = false), Noop, emptyFlow())
        }
    }

    @Test fun settingsMatcha() = shot("settings_matcha", dark = false, appearance = AppAppearance.Matcha) {
        SettingsScreen(SettingsUiState(local = true, foodCount = 42), {}, {}, appearance = AppAppearance.Matcha)
    }

    @Test fun themePickerMatcha() = shot("theme_picker_matcha", dark = false, appearance = AppAppearance.Matcha) {
        dev.dietapp.ui.theme.ThemePicker(AppAppearance.Matcha, {}, {})
    }

    @Test fun mainExpandedLight() = shot("main_expanded_light", dark = false) {
        MainScreen(sampleState(expanded = true), Noop, emptyFlow())
    }

    @Test fun mainEditingDark() = shot("main_editing_dark", dark = true) {
        MainScreen(sampleState(editing = EditState("3", "куриная грудка", "150")), Noop, emptyFlow())
    }

    /** Pasta and sausages are recorded, the resolved proposal is in history and borscht still awaits confirmation. */
    private fun chatContent(english: Boolean = false): DayContent {
        val t = { s: String -> Instant.parse("2026-09-30T12:$s:00Z") }
        fun l(ru: String, en: String) = if (english) en else ru
        val choices = listOf(
            dev.dietapp.data.domain.FoodChoice("Сосиски Рубленые [Ремит]", Per100(190.0, 13.0, 15.0, 1.0), "health-diet.ru",
                "https://health-diet.ru/base_of_food/sostav/232505.php"),
        )
        return DayContent(
            entries = listOf(
                entry("1", l("макароны вареные", "boiled pasta"), 200.0, 316.0, at = "2026-09-30T11:36:00Z")
                    .copy(mealId = "m1", protein = 11.6, fat = 1.8, carbs = 61.8, per100 = Per100(158.0, 5.8, 0.9, 30.9),
                        foodName = "Pasta, cooked, enriched, without added salt"),
                entry("2", l("сосиски ремит рубленые", "Remit sausages"), 50.0, 95.0, at = "2026-09-30T12:47:00Z")
                    .copy(mealId = "m2", protein = 6.5, fat = 7.5, carbs = 0.5, per100 = Per100(190.0, 13.0, 15.0, 1.0),
                        foodName = "Сосиски Рубленые [Ремит]"),
                entry("3", l("борщ", "borscht"), 300.0, 147.0, at = "2026-09-30T13:20:00Z", status = EntryStatus.Uncertain)
                    .copy(mealId = "m3", protein = 3.3, fat = 7.2, carbs = 15.6, per100 = Per100(49.0, 1.1, 2.4, 5.2), pending = true),
            ),
            outbox = emptyList(),
            notes = listOf(
                Note(1, TODAY, NoteKind.Proposal, l("Нашёл «Сосиски Рубленые [Ремит]» — 190 ккал, Б 13 Ж 15 У 1 на 100 г. Подходит?",
                    "Found “Сосиски Рубленые [Ремит]”: 190 kcal, P 13 F 15 C 1 per 100 g. Is that it?"), "2",
                    t("48"), "m2", resolved = true, choices = choices),
                Note(2, TODAY, NoteKind.Answer, "Сосиски Рубленые [Ремит] · health-diet.ru", "2", t("49"), "m2", resolved = true),
                Note(3, TODAY, NoteKind.Info, l("Добавил в базу: Сосиски Рубленые [Ремит] — 190 ккал · Б 13 · Ж 15 · У 1 на 100 г",
                    "Added to the base: Сосиски Рубленые [Ремит] — 190 kcal · P 13 · F 15 · C 1 per 100 g"), "2", t("50"), "m2", resolved = true),
            ),
            weights = emptyList(),
            messages = listOf(
                Message("m1", TODAY, l("Макароны вареные 200 грамм", "boiled pasta 200 g"), false, Instant.parse("2026-09-30T11:36:00Z")),
                Message("m2", TODAY, l("Сосиски ремит рубленые 50 грамм", "Remit sausages 50 g"), false, Instant.parse("2026-09-30T12:47:00Z")),
                Message("m3", TODAY, l("борщ тарелка", "a plate of borscht"), false, Instant.parse("2026-09-30T13:20:00Z")),
            ),
        )
    }

    @Test fun mainChatDark() = shot("main_chat_dark", dark = true) {
        MainScreen(buildState(Local(TODAY, TODAY), chatContent(), emptyList(), Profile(null, 2200)), Noop, emptyFlow())
    }

    /** The sausages opened: their numbers, the amount and the name to correct. */
    @Test fun mainChatOpenedDark() = shot("main_chat_opened_dark", dark = true) {
        MainScreen(buildState(Local(TODAY, TODAY, editing = EditState("2", "сосиски ремит рубленые", "50")), chatContent(),
            emptyList(), Profile(null, 2200)), Noop, emptyFlow())
    }

    /** The agent asks: a question already answered by a message, and values for a food offered right in the chat. */
    private fun askingContent(): DayContent {
        val t = { s: String -> Instant.parse("2026-09-30T16:$s:00Z") }
        val choices = listOf(
            dev.dietapp.data.domain.FoodChoice("Курица с морковью и луком, запечённая с майонезом", Per100(160.0, 18.0, 9.5, 1.0), "типичный рецепт",
                estimated = true, parts = listOf(
                    dev.dietapp.data.domain.DishPart("куриное бедро", 70.0, Per100(185.0, 19.0, 12.0, 0.0)),
                    dev.dietapp.data.domain.DishPart("майонез", 10.0, Per100(629.0, 2.8, 67.0, 3.7)),
                    dev.dietapp.data.domain.DishPart("морковь и лук", 20.0, Per100(37.0, 1.2, 0.1, 7.8)),
                )),
            dev.dietapp.data.domain.FoodChoice("Курица запечённая с майонезом", Per100(198.0, 20.7, 11.3, 2.1), "health-diet.ru",
                "https://health-diet.ru/table_calorie_users/4561541/"),
        )
        return DayContent(
            entries = listOf(
                entry("1", "суп с фрикадельками и щавелем", 500.0, 225.0, at = "2026-09-30T16:01:00Z")
                    .copy(mealId = "m1", protein = 9.0, fat = 4.5, carbs = 4.5, per100 = Per100(45.0, 1.8, 0.9, 0.9)),
                entry("2", "курица с морковкой и майонезом", 130.0, null, at = "2026-09-30T16:10:00Z")
                    .copy(mealId = "m3", pending = true),
            ),
            outbox = emptyList(),
            notes = listOf(
                Note(1, TODAY, NoteKind.Question, "Сколько примерно грамм супа — тарелка?", "1", t("02"), "m1", resolved = true),
                Note(2, TODAY, NoteKind.Info, "Исправил: суп с фрикадельками и щавелем — 500 г, 225 ккал", "1", t("04"), "m2", resolved = true),
                Note(3, TODAY, NoteKind.Proposal, "Курицы с майонезом нет в базе. Какие значения взять?", "2", t("11"), "m3", choices = choices),
            ),
            weights = emptyList(),
            messages = listOf(
                Message("m1", TODAY, "Суп с фрикадельками и щавелем", false, t("01")),
                Message("m2", TODAY, "500 грамм", false, t("03"), aboutEntryId = "1"),
                Message("m3", TODAY, "Курица с морковкой и майонезом в духовке, грамм 130", false, t("10")),
            ),
        )
    }

    @Test fun chatAskingDark() = shot("chat_asking_dark", dark = true) {
        MainScreen(buildState(Local(TODAY, TODAY), askingContent(), emptyList(), Profile(null, 2200)), Noop, emptyFlow())
    }

    @Test fun chatAskingLight() = shot("chat_asking_light", dark = false) {
        MainScreen(buildState(Local(TODAY, TODAY), askingContent(), emptyList(), Profile(null, 2200)), Noop, emptyFlow())
    }

    /** The pasta swiped away: gone from the chat and the total, "вернуть" above the input for a few seconds. */
    @Test fun chatUndoMatcha() = shot("chat_undo_matcha", dark = false, appearance = AppAppearance.Matcha) {
        MainScreen(buildState(Local(TODAY, TODAY, hidden = setOf("1"), undo = dev.dietapp.ui.main.UndoUi("1", "макароны вареные")),
            chatContent(), emptyList(), Profile(null, 2200)), Noop, emptyFlow())
    }

    @Test fun mainChatEnglishLight() {
        dev.dietapp.data.domain.Lang.current = dev.dietapp.data.domain.Language.En
        dev.dietapp.coreui.CoreTexts.english = true
        try {
            shot("main_chat_en_light", dark = false) {
                MainScreen(buildState(Local(TODAY, TODAY), chatContent(english = true), emptyList(), Profile(null, 2200)), Noop, emptyFlow())
            }
        } finally {
            dev.dietapp.data.domain.Lang.current = dev.dietapp.data.domain.Language.Ru
            dev.dietapp.coreui.CoreTexts.english = false
        }
    }

    /** An entry opened: its numbers for the portion and per 100 g. */
    @Test fun mainEntryFactsDark() = shot("main_entry_facts_dark", dark = true) {
        val content = DayContent(
            entries = listOf(
                entry("1", "макароны вареные", 200.0, 316.0, at = "2026-09-30T11:36:00Z").copy(mealId = "m1", protein = 11.6, fat = 1.8,
                    carbs = 61.8, per100 = Per100(158.0, 5.8, 0.9, 30.9), foodName = "Pasta, cooked, enriched, without added salt"),
            ),
            outbox = emptyList(), notes = emptyList(), weights = emptyList(),
            messages = listOf(Message("m1", TODAY, "Макароны вареные 200 грамм", false, Instant.parse("2026-09-30T11:36:00Z"))),
        )
        MainScreen(buildState(Local(TODAY, TODAY, editing = EditState("1", "макароны вареные", "200")), content, emptyList(),
            Profile(null, 2200)), Noop, emptyFlow())
    }

    @Test fun mainEmptyLight() = shot("main_empty_light", dark = false) {
        MainScreen(buildState(Local(TODAY, TODAY), DayContent.Empty, emptyList(), Profile("me@example.com", 1900)), Noop, emptyFlow())
    }

    @Test fun foodsLight() = shot("foods_light", dark = false) {
        val now = Instant.parse("2026-09-30T12:40:05Z")
        FoodsScreen(
            FoodsUiState(
                query = "протеин",
                mine = listOf(
                    Food(1, "казеиновый протеин", listOf("казеин"), Per100(360.0, 80.0, 1.5, 8.0), true, "типичная этикетка", now),
                    Food(2, "протеиновый батончик Bombbar", emptyList(), Per100(316.0, 30.0, 10.0, 26.0), false, "с упаковки", now),
                ),
                total = 2,
            ),
            NoopFoods, {}, {}, {},
        )
    }

    @Test fun foodEditorDark() = shot("food_editor_dark", dark = true) {
        FoodsScreen(
            FoodsUiState(
                editing = FoodEdit(1, "казеиновый протеин", "казеин", "360", "80", "1.5", "8", "типичная этикетка", estimated = true),
                total = 2,
            ),
            NoopFoods, {}, {}, {},
        )
    }

    /** The launcher icon as a round launcher would show it. */
    @Test fun appIcon() = shot("app_icon", dark = false) {
        Box(Modifier.size(192.dp).clip(CircleShape).background(colorResource(dev.dietapp.R.color.ic_launcher_background)), contentAlignment = Alignment.Center) {
            Image(painterResource(dev.dietapp.R.drawable.ic_launcher_foreground), null, Modifier.size(192.dp * 108 / 72))
        }
    }

    @Test fun loginLight() = shot("login_light", dark = false) {
        LoginScreen(LoginUiState(loading = false, step = LoginStep.Code, email = "me@example.com", code = "48", error = null),
            {}, {}, {}, {}, {}, {})
    }

    @Test fun loginEmailLight() = shot("login_email_light", dark = false) {
        LoginScreen(LoginUiState(loading = false, step = LoginStep.Email), {}, {}, {}, {}, {}, {})
    }

    @Test fun loginKeyLight() = shot("login_key_light", dark = false) {
        LoginScreen(LoginUiState(loading = false, serverEnabled = false, step = LoginStep.Key, key = "sk-3f9a2c61d0b84e7a"),
            {}, {}, {}, {}, {}, {})
    }

    @Test fun settingsDark() = shot("settings_dark", dark = true) {
        SettingsScreen(
            SettingsUiState(
                email = "me@example.com", savedGoal = 1900,
                history = listOf(29, 28, 27, 26).mapIndexed { i, d ->
                    dev.dietapp.data.domain.DaySummary(LocalDate.parse("2026-09-$d"), dev.dietapp.data.domain.Totals(1420.0 + i * 130, 90.0, 50.0, 140.0))
                },
            ),
            {}, {},
        )
    }

    @Test fun agentLight() = shot("agent_light", dark = false) {
        AgentScreen(
            SettingsUiState(
                savedGoal = 1900, local = true, hasKey = true, promptOpen = true,
                agentPrompt = "You turn what a person ate into foods and grams.\nNever estimate or mention calories.\n\nLocal mode. Besides record_food you have these tools: search_foods(query), propose_food(...), delete_food(id, sure).",
            ),
            {}, {}, {}, {}, {},
        )
    }

    /** Six weeks of a diary: most days there, some forgotten, a few light ones, a few over the goal. */
    private fun historyDays() = (0L..40L).filter { it % 9L != 4L && it != 11L }.map { back ->
        val kcal = when (back % 7) {
            0L -> 2350.0
            1L -> 1750.0
            2L -> 1980.0
            3L -> 640.0
            4L -> 1420.0
            5L -> 2100.0
            else -> 1190.0
        } + back * 3
        dev.dietapp.data.domain.DaySummary(LocalDate.parse("2026-09-29").minusDays(back), dev.dietapp.data.domain.Totals(kcal, 90.0, 50.0, 140.0))
    }

    @Test fun historyLight() = shot("history_light", dark = false) {
        HistoryScreen(days = historyDays(), goal = 1900, onBack = {}, onPickDay = {}, today = TODAY)
    }

    @Test fun historyDark() = shot("history_dark", dark = true) {
        HistoryScreen(days = historyDays(), goal = 1900, onBack = {}, onPickDay = {}, today = TODAY)
    }

    private object NoopBody : dev.dietapp.ui.body.BodyActions {
        override fun onSex(sex: dev.dietapp.data.domain.Sex) = Unit
        override fun onAge(age: Int) = Unit
        override fun onHeight(cm: Int) = Unit
        override fun onWeight(kg: Double) = Unit
        override fun onActivity(activity: dev.dietapp.data.domain.Activity) = Unit
        override fun onAdjustment(kcal: Int) = Unit
        override fun onNext() = Unit
        override fun onBack() = Unit
        override fun onFinish() = Unit
    }

    private val answeredEstimate =
        dev.dietapp.data.domain.Energy.estimate(dev.dietapp.data.domain.Sex.Male, 31, 178, 78.5, dev.dietapp.data.domain.Activity.Moderate)
    private val answered = dev.dietapp.ui.body.BodyUiState(
        sex = dev.dietapp.data.domain.Sex.Male, age = 31, heightCm = 178, weightKg = 78.5,
        activity = dev.dietapp.data.domain.Activity.Moderate,
        estimate = answeredEstimate,
        adjustment = -300, goal = dev.dietapp.data.domain.DailyGoal.of(answeredEstimate, -300),
    )

    @Test fun wizardSexLight() = shot("wizard_sex_light", dark = false) {
        dev.dietapp.ui.body.BodyWizardScreen(dev.dietapp.ui.body.BodyUiState(sex = dev.dietapp.data.domain.Sex.Female, step = 0), NoopBody)
    }

    @Test fun wizardAgeDark() = shot("wizard_age_dark", dark = true) {
        dev.dietapp.ui.body.BodyWizardScreen(answered.copy(step = 1), NoopBody)
    }

    @Test fun wizardWeightLight() = shot("wizard_weight_light", dark = false) {
        dev.dietapp.ui.body.BodyWizardScreen(answered.copy(step = 3), NoopBody)
    }

    @Test fun wizardActivityLight() = shot("wizard_activity_light", dark = false) {
        dev.dietapp.ui.body.BodyWizardScreen(answered.copy(step = 4), NoopBody)
    }

    @Test fun wizardResultDark() = shot("wizard_result_dark", dark = true) {
        dev.dietapp.ui.body.BodyWizardScreen(answered.copy(step = dev.dietapp.ui.body.BodyUiState.RESULT), NoopBody)
    }

    @Test fun meLight() = shot("me_light", dark = false) {
        dev.dietapp.ui.body.MeScreen(answered, NoopBody, onBack = {})
    }

    @Test fun meLimitedDark() = shot("me_limited_dark", dark = true) {
        val low = dev.dietapp.data.domain.Energy.estimate(dev.dietapp.data.domain.Sex.Female, 60, 150, 45.0, dev.dietapp.data.domain.Activity.Sedentary)
        dev.dietapp.ui.body.MeScreen(
            answered.copy(
                sex = dev.dietapp.data.domain.Sex.Female, age = 60, heightCm = 150, weightKg = 45.0,
                activity = dev.dietapp.data.domain.Activity.Sedentary, estimate = low,
                adjustment = -300, goal = 1200, goalLimited = true,
            ),
            NoopBody, onBack = {},
        )
    }

    @Test fun chatFailedLight() = shot("chat_failed_light", dark = false) {
        val at = Instant.parse("2026-09-30T13:40:00Z")
        val content = DayContent(
            entries = emptyList(), notes = emptyList(), weights = emptyList(),
            outbox = listOf(
                OutboxMessage(
                    "f1", "Фиш бургер, мороженое, биг хит", false, TODAY, at, OutboxState.Failed,
                    "Нет связи с агентом.", 3,
                ),
            ),
            messages = listOf(Message("f1", TODAY, "Фиш бургер, мороженое, биг хит", false, at)),
        )
        MainScreen(buildState(Local(TODAY, TODAY), content, emptyList(), Profile(null, 2200)), Noop, emptyFlow())
    }

    @Test fun chatFailedKeyDark() = shot("chat_failed_key_dark", dark = true) {
        val at = Instant.parse("2026-09-30T13:40:00Z")
        val content = DayContent(
            entries = listOf(entry("e1", name = "обед", grams = 800.0, kcal = 2196.0, protein = 105.0, fat = 117.0, carbs = 182.0)),
            notes = emptyList(), weights = emptyList(),
            outbox = listOf(
                OutboxMessage(
                    "f1", "Батон 50 грамм, любительская колбаса мясновъ 100 грамм", false, TODAY, at, OutboxState.Failed,
                    "Ключ DeepSeek не подошёл (HTTP 402: Insufficient Balance). Проверь его в «Настройки → Агент».", 1,
                ),
                OutboxMessage("f2", "Фиш бургер, мороженое", false, TODAY, at.plusSeconds(60), OutboxState.Failed, "Нет связи с агентом.", 3),
            ),
            messages = listOf(
                Message("f1", TODAY, "Батон 50 грамм, любительская колбаса мясновъ 100 грамм", false, at),
                Message("f2", TODAY, "Фиш бургер, мороженое", false, at.plusSeconds(60)),
            ),
        )
        MainScreen(
            buildState(Local(TODAY, TODAY), content, emptyList(), Profile(null, 2440)),
            Noop, emptyFlow(),
        )
    }

    private val borschtParts = listOf(
        dev.dietapp.data.domain.DishPart("свёкла", 40.0, Per100(43.0, 1.6, 0.2, 9.6)),
        dev.dietapp.data.domain.DishPart("капуста", 50.0, Per100(27.0, 1.8, 0.1, 4.7)),
        dev.dietapp.data.domain.DishPart("картофель", 60.0, Per100(77.0, 2.0, 0.4, 16.3)),
        dev.dietapp.data.domain.DishPart("говядина", 45.0, Per100(250.0, 26.0, 15.0, 0.0)),
        dev.dietapp.data.domain.DishPart("сметана", 15.0, Per100(206.0, 2.8, 20.0, 3.2)),
        dev.dietapp.data.domain.DishPart("бульон", 90.0, Per100(0.0, 0.0, 0.0, 0.0)),
    )

    private fun borschtEntry(): dev.dietapp.data.domain.Entry {
        val total = dev.dietapp.data.domain.Dish.totals(borschtParts)
        val per = dev.dietapp.data.domain.Dish.per100(borschtParts)!!
        return entry("d1", name = "борщ", grams = dev.dietapp.data.domain.Dish.grams(borschtParts), kcal = total.kcal, protein = total.protein, fat = total.fat, carbs = total.carbs)
            .copy(parts = borschtParts, per100 = per, status = EntryStatus.Uncertain)
    }

    @Test fun dishOpenDark() = shot("dish_open_dark", dark = true) {
        val content = DayContent(
            entries = listOf(entry("e0", name = "гречка", grams = 200.0, kcal = 184.0), borschtEntry()),
            outbox = emptyList(), notes = emptyList(), weights = emptyList(),
        )
        MainScreen(buildState(Local(TODAY, TODAY, expandedParts = setOf("d1")), content, emptyList(), Profile(null, 2440)), Noop, emptyFlow())
    }

    @Test fun dishEditingLight() = shot("dish_editing_light", dark = false) {
        val content = DayContent(entries = listOf(borschtEntry()), outbox = emptyList(), notes = emptyList(), weights = emptyList())
        MainScreen(
            buildState(Local(TODAY, TODAY, expandedParts = setOf("d1"), partEdit = dev.dietapp.ui.main.PartEdit("d1", 3, "70")), content, emptyList(), Profile(null, 2440)),
            Noop, emptyFlow(),
        )
    }

    /** The count of the total after a food is recorded, frame by frame: the middle of the animation can be looked at. */
    @Test fun summaryCountingDark() {
        val dir = outDir
        assumeTrue("set -Pscreenshots=<dir> to render screenshots", dir != null)
        fun state(vararg kcal: Double) = buildState(
            Local(TODAY, TODAY),
            DayContent(entries = kcal.mapIndexed { i, k -> entry("c$i", "блюдо $i", 200.0, k, at = "2026-09-30T05:00:00Z") }, outbox = emptyList(), notes = emptyList(), weights = emptyList()),
            emptyList(), Profile(null, 2440),
        )
        val shown = androidx.compose.runtime.mutableStateOf(state(600.0, 418.0))
        compose.setContent { AppTheme(darkTheme = true) { MainScreen(shown.value, Noop, emptyFlow()) } }
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
        shown.value = state(600.0, 418.0, 450.0)
        dir!!.mkdirs()
        var at = 0L
        for (t in listOf(40L, 160L, 420L, 1200L)) {
            compose.mainClock.advanceTimeBy(t - at)
            at = t
            File(dir, "summary_count_${t}ms.png").outputStream().use {
                compose.onRoot().captureToImage().asAndroidBitmap().compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it)
            }
        }
    }

    @Test fun lockDark() = shot("lock_dark", dark = true) { dev.dietapp.ui.lock.LockScreen(onOpen = {}) }

    @Test fun lockLight() = shot("lock_light", dark = false) { dev.dietapp.ui.lock.LockScreen(onOpen = {}) }

    @Test fun settingsLockLight() = shot("settings_lock_light", dark = false) {
        SettingsScreen(SettingsUiState(), onBack = {}, onLogout = {}, lockOn = true)
    }

    @Test fun settingsFontLight() = shot("settings_font_light", dark = false) {
        SettingsScreen(
            SettingsUiState(), onBack = {}, onLogout = {},
            font = dev.dietapp.ui.font.FontChoice(dev.dietapp.ui.font.FontKind.File, "VerdanaPro-Regular"),
        )
    }

    @Test fun agentWorkingLight() = shot("agent_working_light", dark = false) {
        val waiting = dev.dietapp.data.domain.OutboxMessage(
            "w1", "борщ со сметаной, бутерброд с сыром и чай без сахара", false, TODAY, Instant.parse("2026-09-30T14:00:00Z"), dev.dietapp.data.domain.OutboxState.Queued, null, 0,
            dev.dietapp.data.domain.AgentStatus(dev.dietapp.data.domain.AgentStep.ReadPage, "health-diet.ru"),
        )
        val content = DayContent(entries = emptyList(), outbox = listOf(waiting), notes = emptyList(), weights = emptyList())
        MainScreen(buildState(Local(TODAY, TODAY), content, emptyList(), Profile(null, 2440)), Noop, emptyFlow())
    }

    @Test fun summaryWatchLight() = shot("summary_watch_light", dark = false) {
        val content = DayContent(
            entries = listOf(entry("e0", name = "гречка", grams = 200.0, kcal = 184.0)), outbox = emptyList(), notes = emptyList(), weights = emptyList(),
            facts = dev.dietapp.data.domain.DayFacts(
                TODAY, sleepMinutes = 440, steps = 8412,
                workouts = listOf(
                    dev.dietapp.data.domain.Workout(dev.dietapp.data.domain.WorkoutKind.Running, 45),
                    dev.dietapp.data.domain.Workout(dev.dietapp.data.domain.WorkoutKind.Other, 30),
                    dev.dietapp.data.domain.Workout(dev.dietapp.data.domain.WorkoutKind.Other, 25),
                    dev.dietapp.data.domain.Workout(dev.dietapp.data.domain.WorkoutKind.Other, 40),
                ),
            ),
        )
        val weighIn = Weight("w0", TODAY, 119.5, Instant.parse("2026-09-30T05:00:00Z")) // a single weigh-in: no sparkline yet
        MainScreen(buildState(Local(TODAY, TODAY, summaryExpanded = true), content, listOf(weighIn), Profile(null, 2440)), Noop, emptyFlow())
    }

    @Test fun summaryPastDayDark() = shot("summary_past_day_dark", dark = true) {
        val past = TODAY.minusDays(2)
        val weights = listOf(83.1, 82.9, 83.0, 82.6, 82.4).mapIndexed { i, kg ->
            Weight("w$i", past.minusDays(4L - i), kg, Instant.parse("2026-09-${24 + i}T05:00:00Z"))
        }
        val content = DayContent(
            entries = listOf(entry("e0", name = "гречка", grams = 200.0, kcal = 184.0).copy(day = past)),
            outbox = emptyList(), notes = emptyList(), weights = weights.filter { it.day == past },
        )
        MainScreen(buildState(Local(past, TODAY, summaryExpanded = true), content, weights, Profile(null, 2440)), Noop, emptyFlow())
    }

    @Test fun watchConnectedDark() = shot("watch_connected_dark", dark = true) {
        dev.dietapp.ui.watch.WatchScreen(
            dev.dietapp.data.repo.WatchState(dev.dietapp.data.watch.WatchAvailability.Ready, true, true, Instant.parse("2026-09-30T18:14:00Z")),
            {}, {}, {}, {},
        )
    }

    @Test fun watchOffLight() = shot("watch_off_light", dark = false) {
        dev.dietapp.ui.watch.WatchScreen(dev.dietapp.data.repo.WatchState(dev.dietapp.data.watch.WatchAvailability.Ready), {}, {}, {}, {})
    }

    @Test fun foodDishEditorLight() = shot("food_dish_editor_light", dark = false) {
        val per = dev.dietapp.data.domain.Dish.per100(borschtParts)!!
        FoodsScreen(
            FoodsUiState(
                editing = FoodEdit(
                    1, "борщ", "", "%.1f".format(java.util.Locale.ROOT, per.kcal), "%.1f".format(java.util.Locale.ROOT, per.protein),
                    "%.1f".format(java.util.Locale.ROOT, per.fat), "%.1f".format(java.util.Locale.ROOT, per.carbs), "типичный рецепт",
                    estimated = true, original = per, parts = borschtParts,
                ),
                total = 1,
            ),
            NoopFoods, {}, {}, {},
        )
    }

    @Test fun meEmptyDark() = shot("me_empty_dark", dark = true) {
        dev.dietapp.ui.body.MeScreen(dev.dietapp.ui.body.BodyUiState(), NoopBody, onBack = {})
    }

    @Test fun chatWithPhotoLight() = shot("chat_photo_light", dark = false) {
        fun picture(width: Int, height: Int, color: Int): ByteArray {
            val bitmap = android.graphics.Bitmap.createBitmap(width, height, android.graphics.Bitmap.Config.ARGB_8888)
            android.graphics.Canvas(bitmap).apply {
                drawColor(color)
                drawCircle(width / 2f, height / 2f, height / 3f, android.graphics.Paint().apply { this.color = android.graphics.Color.rgb(240, 240, 235) })
            }
            return java.io.ByteArrayOutputStream().also { bitmap.compress(android.graphics.Bitmap.CompressFormat.JPEG, 85, it) }.toByteArray()
        }
        val at = { h: Int, m: Int -> Instant.parse("2026-09-30T%02d:%02d:00Z".format(h, m)) }
        val content = DayContent(
            entries = listOf(
                entry("b", "банан", 120.0, 107.0, at = at(8, 5).toString(), protein = 1.3, fat = 0.4, carbs = 27.4)
                    .copy(mealId = "p1"),
                borschtEntry().copy(mealId = "p2", eatenAt = at(13, 10)),
                entry("tea", "чай", 200.0, 0.0, at = at(13, 10).toString(), protein = 0.0, fat = 0.0, carbs = 0.0)
                    .copy(mealId = "p2", position = 1),
                entry("g", at = at(14, 0).toString()).copy(mealId = "p3"),
            ),
            outbox = emptyList(), notes = emptyList(), weights = emptyList(),
            messages = listOf(
                Message("p1", TODAY, null, true, at(8, 5)),
                Message("p2", TODAY, "обед в кафе", true, at(13, 10)),
                Message("p3", TODAY, "гречка 200 г", false, at(14, 0)),
            ),
        )
        val thumbs = mapOf("p1" to picture(300, 400, android.graphics.Color.rgb(176, 140, 96)), "p2" to picture(400, 300, android.graphics.Color.rgb(96, 128, 112)))
        MainScreen(buildState(Local(TODAY, TODAY, thumbs = thumbs), content, emptyList(), Profile(null, 2200)), Noop, emptyFlow())
    }

    @Test fun aboutLight() = shot("about_light", dark = false) {
        AboutScreen(local = true, version = "0.2.0", onBack = {}, onOpenUrl = {})
    }

    @Test fun aboutDark() = shot("about_dark", dark = true) {
        AboutScreen(local = false, version = "0.2.0", onBack = {}, onOpenUrl = {})
    }

    @Test fun aboutEraseLight() = shot("about_erase_light", dark = false) {
        AboutScreen(local = true, version = "0.2.0", onBack = {}, onOpenUrl = {}, eraseArmed = false)
    }

    @Test fun aboutEraseArmedDark() = shot("about_erase_armed_dark", dark = true) {
        AboutScreen(local = true, version = "0.2.0", onBack = {}, onOpenUrl = {}, eraseArmed = true)
    }

    @Test fun agentDark() = shot("agent_dark", dark = true) {
        AgentScreen(SettingsUiState(savedGoal = 1900, local = true, hasKey = false), {}, {}, {}, {}, {})
    }

    @Test fun settingsLocalLight() = shot("settings_local_light", dark = false) {
        SettingsScreen(
            SettingsUiState(
                savedGoal = 1900, local = true, hasKey = false,
                history = listOf(29, 28, 27).mapIndexed { i, d ->
                    dev.dietapp.data.domain.DaySummary(LocalDate.parse("2026-09-$d"), dev.dietapp.data.domain.Totals(1420.0 + i * 130, 90.0, 50.0, 140.0))
                },
            ),
            {}, {},
        )
    }
}
