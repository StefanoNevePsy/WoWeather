package app.sereno.weather.ui

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import app.sereno.weather.design.Glyph
import app.sereno.weather.design.SGlyph
import app.sereno.weather.design.SText
import app.sereno.weather.design.Sereno
import app.sereno.weather.i18n.Copy
import app.sereno.weather.ui.components.ActionButton
import app.sereno.weather.ui.components.ProgressTrack
import app.sereno.weather.ui.components.TextButton
import app.sereno.weather.update.UpdateState

/** Everything the updater has to say, in one block. Used in Settings and on Today. */
@Composable
fun UpdatePanel(
    state: UpdateState,
    installed: String,
    copy: Copy,
    onCheck: () -> Unit,
    onInstall: () -> Unit,
    onSkip: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val release = state.pending
    Column(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            SGlyph(if (release != null) Glyph.Update else Glyph.Check, size = 26.dp, tint = Sereno.atmosphere.accent, emphasis = 1f)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                SText(
                    when {
                        release != null -> copy.updateAvailable(release.version)
                        state == UpdateState.Checking -> copy.t("Controllo in corso", "Checking")
                        state == UpdateState.UpToDate -> copy.upToDate
                        state is UpdateState.Failed -> copy.t("Non riesco a raggiungere GitHub", "GitHub cannot be reached")
                        else -> "Sereno $installed"
                    },
                    style = Sereno.type.bodyStrong,
                )
                if (release != null) SText(copy.t("Hai la $installed", "You have $installed"), style = Sereno.type.caption, emphasis = 0.6f)
            }
        }
        if (release != null && release.notes.isNotBlank()) {
            Spacer(Modifier.height(10.dp))
            // Release notes are Markdown; the marks mean nothing on this page.
            SText(release.notes.lines().joinToString("\n") { it.trimStart('#', ' ').replace("**", "").replace("`", "") }.trim(), style = Sereno.type.body, maxLines = 14)
        }
        val line = when (state) {
            is UpdateState.Downloading -> copy.downloading((state.fraction * 100).toInt())
            is UpdateState.Verifying -> copy.verifying
            is UpdateState.Installing -> copy.installing
            is UpdateState.NeedsPermission -> "${copy.allowInstall}. ${copy.allowInstallBody}"
            is UpdateState.Failed -> when (state.reason) {
                UpdateState.Reason.Network -> if (release != null) copy.t("Il download si è interrotto.", "The download was interrupted.") else null
                UpdateState.Reason.Corrupt -> copy.t("Il file scaricato non corrisponde a quello pubblicato, quindi non l'ho installato.", "The downloaded file does not match the published one, so it was not installed.")
                UpdateState.Reason.WrongSignature -> copy.t("Il file è firmato con una chiave diversa da questa app, quindi non l'ho installato.", "The file is signed with a different key from this app, so it was not installed.")
                UpdateState.Reason.Install -> copy.t("Android non ha completato l'installazione.", "Android did not complete the installation.")
            }
            else -> null
        }
        if (line != null) { Spacer(Modifier.height(12.dp)); SText(line, style = Sereno.type.body) }
        if (state is UpdateState.Downloading) { Spacer(Modifier.height(8.dp)); ProgressTrack(state.fraction) }
        Spacer(Modifier.height(14.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            when (state) {
                is UpdateState.Available -> ActionButton(copy.updateInstall, onInstall, glyph = Glyph.Download)
                is UpdateState.Ready -> ActionButton(copy.updateReady, onInstall, glyph = Glyph.Update)
                is UpdateState.NeedsPermission -> ActionButton(copy.openSettings, {
                    runCatching {
                        context.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}")))
                    }
                }, glyph = Glyph.Gear)
                is UpdateState.Failed -> ActionButton(copy.retry, if (release != null) onInstall else onCheck, glyph = Glyph.Refresh)
                is UpdateState.Downloading, is UpdateState.Verifying, is UpdateState.Installing, UpdateState.Checking -> Unit
                else -> ActionButton(copy.checkNow, onCheck, glyph = Glyph.Refresh, primary = false)
            }
            if (onSkip != null && (state is UpdateState.Available || state is UpdateState.Ready)) {
                Spacer(Modifier.width(18.dp)); TextButton(copy.updateSkip, onSkip)
            }
        }
    }
}
