package eu.kanade.domain.ui.model

import androidx.appcompat.app.AppCompatDelegate

enum class ThemeMode {
    LIGHT,
    DARK,
    SYSTEM,
}

fun setAppCompatDelegateThemeMode(themeMode: ThemeMode, isTelevision: Boolean) {
    AppCompatDelegate.setDefaultNightMode(
        when (themeMode) {
            ThemeMode.LIGHT -> AppCompatDelegate.MODE_NIGHT_NO

            ThemeMode.DARK -> AppCompatDelegate.MODE_NIGHT_YES

            // AniTenshi: a TV gives no real choice of its own (Fire OS always says light), and a light screen
            // glares in a dark room: there "System" is dark. "Light" stays light.
            ThemeMode.SYSTEM -> if (isTelevision) {
                AppCompatDelegate.MODE_NIGHT_YES
            } else {
                AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
            }
        },
    )
}
