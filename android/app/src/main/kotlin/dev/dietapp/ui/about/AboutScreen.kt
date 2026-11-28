package dev.dietapp.ui.about

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.dietapp.R
import dev.dietapp.Texts
import dev.dietapp.coreui.AppTheme
import dev.dietapp.coreui.Hairline
import dev.dietapp.coreui.TextAction
import dev.dietapp.ui.settings.PreferenceGroup
import dev.dietapp.ui.settings.PreferenceLink
import dev.dietapp.ui.settings.PreferencesHeader
import dev.dietapp.ui.update.RELEASES_URL
import dev.dietapp.ui.update.UpdateBlock
import dev.dietapp.ui.update.UpdateState

const val GITHUB_URL = "https://github.com/MAppleDm/FatCodex"
const val LICENSE_URL = "https://github.com/MAppleDm/FatCodex/blob/main/LICENSE"

@Composable
fun AboutScreen(
    local: Boolean,
    version: String,
    onBack: () -> Unit,
    onOpenUrl: (String) -> Unit,
    modifier: Modifier = Modifier,
    eraseArmed: Boolean = false,
    onErase: () -> Unit = {},
    update: UpdateState = UpdateState(),
    onCheckUpdates: () -> Unit = {},
    onDownloadUpdate: () -> Unit = {},
    onCancelUpdate: () -> Unit = {},
    onInstallUpdate: () -> Unit = {},
) {
    var privacyOpen by rememberSaveable { mutableStateOf(false) }
    val c = AppTheme.colors

    Column(modifier.fillMaxSize().background(c.background).statusBarsPadding().navigationBarsPadding()) {
        PreferencesHeader(Texts.ABOUT, onBack)
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 16.dp).testTag("about-page"),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            PreferenceGroup {
                Row(
                    Modifier.fillMaxWidth().padding(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        Modifier.size(56.dp).clip(RoundedCornerShape(14.dp)).background(c.pressed),
                        contentAlignment = Alignment.Center,
                    ) {
                        Image(
                            painterResource(R.drawable.ic_launcher_foreground), contentDescription = null,
                            modifier = Modifier.requiredSize(92.dp), contentScale = ContentScale.Inside,
                        )
                    }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("FatCodex", style = AppTheme.type.body.copy(fontSize = 22.sp, lineHeight = 28.sp, fontWeight = FontWeight.SemiBold))
                        Text(Texts.ABOUT_TAGLINE, style = AppTheme.type.secondary)
                        Text("${Texts.ABOUT_VERSION} $version", style = AppTheme.type.caption, modifier = Modifier.testTag("about-version"))
                    }
                }
            }

            PreferenceGroup(Texts.UPDATES) {
                UpdateBlock(update, onCheckUpdates, onDownloadUpdate, onCancelUpdate, onInstallUpdate, { onOpenUrl(RELEASES_URL) })
            }

            PreferenceGroup {
                PreferenceLink(
                    Texts.ABOUT_DATA, { privacyOpen = !privacyOpen }, Modifier.testTag("about-privacy"),
                    value = if (local) Texts.ABOUT_ON_DEVICE else Texts.ABOUT_ON_SERVER,
                    expanded = privacyOpen,
                )
                if (privacyOpen) {
                    Column(
                        Modifier.padding(start = 14.dp, end = 14.dp, bottom = 14.dp).testTag("about-data"),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(if (local) Texts.ABOUT_LOCAL_COPY else Texts.ABOUT_SERVER_COPY, style = AppTheme.type.secondary)
                        Text(if (local) Texts.ABOUT_LOCAL_SENT else Texts.ABOUT_SERVER_SENT, style = AppTheme.type.secondary)
                    }
                }
                Hairline()
                PreferenceLink(Texts.ABOUT_GITHUB, { onOpenUrl(GITHUB_URL) }, Modifier.testTag("about-github"))
                Hairline()
                PreferenceLink(Texts.ABOUT_LICENSE, { onOpenUrl(LICENSE_URL) }, Modifier.testTag("about-license"), value = Texts.ABOUT_LICENSE_NAME)
            }

            if (local) {
                Column(Modifier.fillMaxWidth().padding(horizontal = 6.dp).testTag("about-erase-block")) {
                    TextAction(
                        if (eraseArmed) Texts.ERASE_CONFIRM else Texts.ERASE, onErase,
                        Modifier.testTag("about-erase"), color = c.error,
                    )
                    if (eraseArmed) {
                        Text(Texts.ABOUT_ERASE_DETAILS, style = AppTheme.type.caption, modifier = Modifier.padding(horizontal = 8.dp))
                    }
                }
            }
        }
    }
}
