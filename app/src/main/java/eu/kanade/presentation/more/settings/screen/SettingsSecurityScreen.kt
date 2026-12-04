package eu.kanade.presentation.more.settings.screen

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.fragment.app.FragmentActivity
import eu.kanade.presentation.more.settings.Preference
import eu.kanade.tachiyomi.core.security.SecurityPreferences
import eu.kanade.tachiyomi.util.system.AuthenticatorUtil.authenticate
import eu.kanade.tachiyomi.util.system.AuthenticatorUtil.isAuthenticationSupported
import kotlinx.serialization.Serializable
import mihon.app.di.appGraph
import tachiyomi.core.common.i18n.stringResource
import tachiyomi.i18n.MR
import tachiyomi.i18n.tail.TLMR
import tachiyomi.presentation.core.i18n.pluralStringResource
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.util.collectAsState

@Serializable
data object SettingsSecurityScreen : SearchableSettings {

    @ReadOnlyComposable
    @Composable
    override fun getTitleRes() = MR.strings.pref_category_security

    @Composable
    override fun getPreferences(): List<Preference> {
        val context = LocalContext.current
        val securityPreferences = remember { context.appGraph.securityPreferences }
        val authSupported = remember { context.isAuthenticationSupported() }

        val useAuthPref = securityPreferences.useAuthenticator
        val useAuth by useAuthPref.collectAsState()

        // AniTenshi: clearer texts (round 7 of the settings texts). Without a screen lock on the phone the
        // app lock can't work: it stays in sight, grayed out, with the reason (it used to disappear).
        return listOf(
            Preference.PreferenceItem.SwitchPreference(
                preference = useAuthPref,
                title = stringResource(TLMR.strings.anitenshi_settings_security_lock),
                subtitle = stringResource(TLMR.strings.anitenshi_settings_security_lock_summary),
                enabled = authSupported,
                disabledReason = stringResource(TLMR.strings.anitenshi_settings_security_lock_no_screen_lock)
                    .takeUnless { authSupported },
                onValueChanged = {
                    (context as FragmentActivity).authenticate(
                        title = context.stringResource(TLMR.strings.anitenshi_settings_security_lock),
                    )
                },
            ),
            Preference.PreferenceItem.ListPreference(
                preference = securityPreferences.lockAppAfter(),
                entries = LockAfterValues
                    .associateWith {
                        when (it) {
                            // -1: locks again only when the app starts from scratch (SecureActivityDelegate)
                            -1 -> stringResource(TLMR.strings.anitenshi_settings_security_relock_never)

                            0 -> stringResource(TLMR.strings.anitenshi_settings_security_relock_always)

                            else -> pluralStringResource(
                                TLMR.plurals.anitenshi_settings_security_relock_after,
                                count = it,
                                it,
                            )
                        }
                    }
                    .toMap(),
                title = stringResource(TLMR.strings.anitenshi_settings_security_relock),
                enabled = authSupported && useAuth,
                onValueChanged = {
                    (context as FragmentActivity).authenticate(
                        title = context.stringResource(TLMR.strings.anitenshi_settings_security_relock),
                    )
                },
            ),
            Preference.PreferenceItem.SwitchPreference(
                preference = securityPreferences.hideNotificationContent(),
                title = stringResource(TLMR.strings.anitenshi_settings_security_hide_notifications),
            ),
            Preference.PreferenceItem.ListPreference(
                preference = securityPreferences.secureScreen(),
                entries = SecurityPreferences.SecureScreenMode.entries
                    .associateWith {
                        when (it) {
                            SecurityPreferences.SecureScreenMode.INCOGNITO ->
                                stringResource(TLMR.strings.anitenshi_settings_security_secure_screen_incognito)
                            else -> stringResource(it.titleRes)
                        }
                    }
                    .toMap(),
                title = stringResource(TLMR.strings.anitenshi_settings_security_secure_screen),
            ),
            Preference.PreferenceItem.InfoPreference(
                stringResource(TLMR.strings.anitenshi_settings_security_secure_screen_info),
            ),
        )
    }
}

private val LockAfterValues = listOf(
    0, // Always
    1,
    2,
    5,
    10,
    -1, // Never
)
