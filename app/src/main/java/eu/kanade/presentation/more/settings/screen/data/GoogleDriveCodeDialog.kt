package eu.kanade.presentation.more.settings.screen.data

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import eu.kanade.tachiyomi.data.sync.service.GoogleDeviceAuth
import eu.kanade.tachiyomi.data.sync.service.GoogleDriveSignIn
import tachiyomi.i18n.MR
import tachiyomi.i18n.tail.TLMR
import tachiyomi.presentation.core.i18n.stringResource

/** What the window shows while connecting Google Drive with a code. */
private sealed interface CodeStep {
    /** Asking Google for a code. */
    data object Asking : CodeStep

    /** The address and the code, while waiting for the person on the phone. */
    data class Showing(val code: GoogleDeviceAuth.DeviceCode) : CodeStep

    /** It didn't work: [message] says why, and the person can try again. */
    data class Failed(val message: String) : CodeStep
}

/**
 * AniTenshi: the window of the Google Drive sign-in with a code (devices without Google Play services, like the
 * Fire TV): the address to open on the phone, the code to type there, big enough to read from the sofa, and one line
 * on what to do. It waits for Google meanwhile and closes once Drive is connected. Closing it stops the wait.
 */
@Composable
fun GoogleDriveCodeDialog(onDismissRequest: () -> Unit) {
    val context = LocalContext.current
    var attempt by remember { mutableIntStateOf(0) }
    var step by remember { mutableStateOf<CodeStep>(CodeStep.Asking) }

    LaunchedEffect(attempt) {
        step = CodeStep.Asking
        val failure = GoogleDriveSignIn.signInWithCode(context) { code -> step = CodeStep.Showing(code) }
        if (failure == null) onDismissRequest() else step = CodeStep.Failed(failure)
    }

    val failed = step is CodeStep.Failed
    AlertDialog(
        onDismissRequest = onDismissRequest,
        title = { Text(text = stringResource(TLMR.strings.anitenshi_google_drive_code_title)) },
        text = {
            when (val current = step) {
                CodeStep.Asking -> Waiting(stringResource(TLMR.strings.anitenshi_google_drive_code_asking))
                is CodeStep.Showing -> CodeContent(current.code)
                is CodeStep.Failed -> Text(text = current.message)
            }
        },
        confirmButton = {
            // With the remote control the button is already selected, ready to be pressed
            val focus = remember { FocusRequester() }
            val keyboardMode = LocalInputModeManager.current.inputMode == InputMode.Keyboard
            if (failed) {
                TextButton(onClick = { attempt++ }, modifier = Modifier.focusRequester(focus)) {
                    Text(text = stringResource(MR.strings.action_retry))
                }
            } else {
                TextButton(onClick = onDismissRequest, modifier = Modifier.focusRequester(focus)) {
                    Text(text = stringResource(MR.strings.action_cancel))
                }
            }
            LaunchedEffect(keyboardMode, failed) {
                if (keyboardMode) focus.requestFocus()
            }
        },
        dismissButton = if (failed) {
            {
                TextButton(onClick = onDismissRequest) {
                    Text(text = stringResource(MR.strings.action_cancel))
                }
            }
        } else {
            null
        },
    )
}

@Composable
private fun CodeContent(code: GoogleDeviceAuth.DeviceCode) {
    Column(
        verticalArrangement = Arrangement.spacedBy(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(
            text = stringResource(TLMR.strings.anitenshi_google_drive_code_steps),
            textAlign = TextAlign.Center,
        )
        // The address Google gave, without "https://": shorter to type
        Text(
            text = code.verificationUrl.removePrefix("https://").removePrefix("http://"),
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.secondary,
            textAlign = TextAlign.Center,
        )
        Text(
            text = code.userCode,
            style = MaterialTheme.typography.displaySmall,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace,
            letterSpacing = 4.sp,
            textAlign = TextAlign.Center,
        )
        Waiting(stringResource(TLMR.strings.anitenshi_google_drive_code_waiting))
    }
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
