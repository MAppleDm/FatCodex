package dev.dietapp.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.dietapp.Texts
import dev.dietapp.coreui.AppAppearance
import dev.dietapp.coreui.AppTheme
import dev.dietapp.coreui.BackIcon
import dev.dietapp.coreui.ChevronIcon
import dev.dietapp.coreui.ForwardIcon
import dev.dietapp.coreui.Hairline
import dev.dietapp.coreui.IconAction
import dev.dietapp.coreui.formatInt
import dev.dietapp.coreui.tap
import dev.dietapp.ui.font.FontChoice
import dev.dietapp.ui.font.FontKind
import dev.dietapp.ui.lock.LockSupport
import dev.dietapp.ui.theme.ThemePicker

@Composable
fun SettingsScreen(
    state: SettingsUiState,
    onBack: () -> Unit,
    onLogout: () -> Unit,
    onOpenFoods: () -> Unit = {},
    onOpenMe: () -> Unit = {},
    onOpenWatch: () -> Unit = {},
    onOpenAbout: () -> Unit = {},
    onToggleLanguage: () -> Unit = {},
    appearance: AppAppearance = AppAppearance.System,
    onAppearance: (AppAppearance) -> Unit = {},
    onOpenAgent: () -> Unit = {},
    onOpenJournal: () -> Unit = {},
    font: FontChoice = FontChoice(),
    fontFailed: Boolean = false,
    onFont: (FontKind) -> Unit = {},
    onPickFontFile: () -> Unit = {},
    soundOn: Boolean = true,
    onToggleSound: () -> Unit = {},
    lockOn: Boolean = false,
    lockSupport: LockSupport = LockSupport.Ready,
    onToggleLock: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    var pickingTheme by rememberSaveable { mutableStateOf(false) }
    var pickingFont by rememberSaveable { mutableStateOf(false) }

    Column(modifier.fillMaxSize().background(AppTheme.colors.background).statusBarsPadding().navigationBarsPadding()) {
        PreferencesHeader(Texts.SETTINGS, onBack)
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 16.dp).testTag("settings-top"),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            PreferenceGroup(Texts.SETTINGS_DIARY) {
                PreferenceLink(Texts.ME, onOpenMe, Modifier.testTag("me-entry"))
                Hairline()
                if (state.local) {
                    PreferenceLink(Texts.FOODS, onOpenFoods, Modifier.testTag("foods-entry"), value = formatInt(state.foodCount))
                    Hairline()
                }
                PreferenceLink(Texts.DEVICES, onOpenWatch, Modifier.testTag("watch-entry"))
            }

            if (state.local) {
                PreferenceGroup(Texts.ABOUT_MODEL) {
                    PreferenceLink(Texts.AGENT, onOpenAgent, Modifier.testTag("agent-entry"))
                    Hairline()
                    PreferenceLink(Texts.JOURNAL, onOpenJournal, Modifier.testTag("journal-entry"))
                }
            }

            PreferenceGroup(Texts.SETTINGS_APPEARANCE) {
                PreferenceLink(Texts.THEME, { pickingTheme = true }, Modifier.testTag("theme-entry"), value = Texts.themeName(appearance))
                Hairline()
                val fontName = when (font.kind) {
                    FontKind.Inter -> Texts.FONT_INTER
                    FontKind.System -> Texts.FONT_SYSTEM
                    FontKind.File -> font.fileName ?: Texts.FONT
                }
                PreferenceLink(Texts.FONT, { pickingFont = !pickingFont }, Modifier.testTag("font-entry"), value = fontName, expanded = pickingFont)
                if (pickingFont) {
                    PreferenceLink(Texts.FONT_INTER, { onFont(FontKind.Inter); pickingFont = false }, Modifier.testTag("font-inter"), showChevron = false)
                    PreferenceLink(Texts.FONT_SYSTEM, { onFont(FontKind.System); pickingFont = false }, Modifier.testTag("font-system"), showChevron = false)
                    font.fileName?.let { name ->
                        PreferenceLink(name, { onFont(FontKind.File); pickingFont = false }, Modifier.testTag("font-file"), showChevron = false)
                    }
                    PreferenceLink(Texts.FONT_PICK, onPickFontFile, Modifier.testTag("font-pick"))
                }
                if (fontFailed) {
                    Text(
                        Texts.FONT_FAILED, style = AppTheme.type.caption.copy(color = AppTheme.colors.error),
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp).testTag("font-failed"),
                    )
                }
                Hairline()
                PreferenceLink(Texts.LANGUAGE, onToggleLanguage, Modifier.testTag("language"), value = Texts.LANGUAGE_NAME, showChevron = false)
            }

            PreferenceGroup(Texts.SETTINGS_DEVICE) {
                PreferenceSwitch(Texts.SOUND, soundOn, onToggleSound, Modifier.testTag("sound-entry"))
                Hairline()
                val lockHint = when {
                    lockSupport == LockSupport.Ready -> null
                    lockOn -> Texts.LOCK_BROKEN
                    lockSupport == LockSupport.NotSet -> Texts.LOCK_NOT_SET
                    else -> Texts.LOCK_UNAVAILABLE
                }
                PreferenceSwitch(Texts.LOCK, lockOn, onToggleLock, Modifier.testTag("lock-entry"), enabled = lockOn || lockSupport == LockSupport.Ready, hint = lockHint)
            }

            if (!state.local) {
                PreferenceGroup(Texts.SETTINGS_ACCOUNT) {
                    state.email?.let {
                        Text(it, style = AppTheme.type.secondary, modifier = Modifier.padding(14.dp))
                        Hairline()
                    }
                    PreferenceLink(Texts.LOG_OUT, onLogout, Modifier.testTag("logout"), showChevron = false)
                }
            }

            PreferenceGroup {
                PreferenceLink(Texts.ABOUT, onOpenAbout, Modifier.testTag("about-entry"))
            }
        }
    }

    if (pickingTheme) ThemePicker(
        selected = appearance,
        onSelect = { onAppearance(it); pickingTheme = false },
        onDismiss = { pickingTheme = false },
    )
}

@Composable
internal fun PreferencesHeader(title: String, onBack: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(start = 4.dp, end = 16.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconAction(onBack, Texts.CD_BACK) { BackIcon(it) }
        Text(title, style = AppTheme.type.body.copy(fontSize = 20.sp, lineHeight = 26.sp, fontWeight = FontWeight.SemiBold))
    }
    Hairline()
}

@Composable
internal fun PreferenceGroup(title: String? = null, content: @Composable ColumnScope.() -> Unit) {
    val c = AppTheme.colors
    val shape = RoundedCornerShape(16.dp)
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        title?.let {
            Text(it, style = AppTheme.type.secondary.copy(fontWeight = FontWeight.SemiBold), modifier = Modifier.padding(start = 4.dp))
        }
        Column(Modifier.fillMaxWidth().clip(shape).background(c.surface).border(1.dp, c.border, shape), content = content)
    }
}

@Composable
internal fun PreferenceLink(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    value: String? = null,
    showChevron: Boolean = true,
    expanded: Boolean? = null,
) {
    Row(
        modifier.fillMaxWidth().tap(onClick = onClick).defaultMinSize(minHeight = 52.dp).padding(horizontal = 14.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = AppTheme.type.body, modifier = Modifier.weight(1f))
        Row(
            if (value != null) Modifier.weight(0.8f) else Modifier,
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (value != null) Text(value, style = AppTheme.type.secondary, modifier = Modifier.weight(1f, fill = false))
            if (expanded != null) ChevronIcon(AppTheme.colors.secondary, up = expanded)
            else if (showChevron) ForwardIcon(AppTheme.colors.secondary)
        }
    }
}

@Composable
private fun PreferenceSwitch(
    label: String,
    checked: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    hint: String? = null,
) {
    Row(
        modifier.fillMaxWidth().toggleable(checked, enabled = enabled, role = Role.Switch, onValueChange = { onToggle() })
            .defaultMinSize(minHeight = 56.dp).padding(horizontal = 14.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(label, style = AppTheme.type.body)
            if (hint != null) Text(hint, style = AppTheme.type.caption, modifier = Modifier.padding(top = 3.dp).testTag("lock-hint"))
        }
        Switch(checked, onCheckedChange = null, enabled = enabled)
    }
}
