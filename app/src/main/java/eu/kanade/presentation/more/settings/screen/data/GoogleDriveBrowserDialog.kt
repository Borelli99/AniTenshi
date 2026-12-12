package eu.kanade.presentation.more.settings.screen.data

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.unit.dp
import eu.kanade.tachiyomi.data.sync.service.GoogleDriveBrowserSignIn
import eu.kanade.tachiyomi.data.sync.service.GoogleDriveBrowserSignIn.Step
import eu.kanade.tachiyomi.util.system.isFireTv
import tachiyomi.i18n.MR
import tachiyomi.i18n.tail.TLMR
import tachiyomi.presentation.core.i18n.stringResource

/**
 * AniTenshi: the window of the Google Drive sign-in through the browser (devices without Google Play services, like
 * the Fire TV). First one line on what happens (on a Fire TV, also the tip on typing with the phone), then, while the
 * browser is open, a wait; it closes once Drive is connected. Cancel stops the sign-in.
 */
@Composable
fun GoogleDriveBrowserDialog(onDismissRequest: () -> Unit) {
    val context = LocalContext.current
    val step by GoogleDriveBrowserSignIn.step.collectAsState()
    val fireTv = remember(context) { context.isFireTv() }

    // A new window starts from the explanation, not from how the last sign-in went
    LaunchedEffect(Unit) {
        if (step !is Step.Waiting && step !is Step.Connecting) GoogleDriveBrowserSignIn.reset()
    }
    LaunchedEffect(step) {
        if (step is Step.Done) {
            GoogleDriveBrowserSignIn.reset()
            onDismissRequest()
        }
    }

    val cancel = {
        GoogleDriveBrowserSignIn.reset()
        onDismissRequest()
    }
    val canStart = step is Step.Idle || step is Step.Failed
    AlertDialog(
        onDismissRequest = cancel,
        title = { Text(text = stringResource(TLMR.strings.anitenshi_google_drive_browser_title)) },
        text = {
            when (val current = step) {
                Step.Idle, Step.Done -> Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(text = stringResource(TLMR.strings.anitenshi_google_drive_browser_steps))
                    if (fireTv) {
                        Text(
                            text = stringResource(TLMR.strings.anitenshi_google_drive_browser_keyboard),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                Step.Waiting -> Waiting(stringResource(TLMR.strings.anitenshi_google_drive_browser_waiting))

                Step.Connecting -> Waiting(stringResource(TLMR.strings.anitenshi_google_drive_browser_connecting))

                is Step.Failed -> Text(text = current.message)
            }
        },
        confirmButton = {
            // With the remote control the button is already selected, ready to be pressed
            val focus = remember { FocusRequester() }
            val keyboardMode = LocalInputModeManager.current.inputMode == InputMode.Keyboard
            if (canStart) {
                TextButton(
                    onClick = { GoogleDriveBrowserSignIn.start(context) },
                    modifier = Modifier.focusRequester(focus),
                ) {
                    Text(
                        text = stringResource(
                            if (step is Step.Failed) {
                                MR.strings.action_retry
                            } else {
                                TLMR.strings.anitenshi_google_drive_browser_open
                            },
                        ),
                    )
                }
            } else {
                TextButton(onClick = cancel, modifier = Modifier.focusRequester(focus)) {
                    Text(text = stringResource(MR.strings.action_cancel))
                }
            }
            LaunchedEffect(keyboardMode, canStart) {
                if (keyboardMode) focus.requestFocus()
            }
        },
        dismissButton = if (canStart) {
            {
                TextButton(onClick = cancel) {
                    Text(text = stringResource(MR.strings.action_cancel))
                }
            }
        } else {
            null
        },
    )
}

@Composable
private fun Waiting(text: String) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
