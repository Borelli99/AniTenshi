package eu.kanade.tachiyomi.data.updater

import dev.zacsweers.metro.Inject
import eu.kanade.domain.base.BasePreferences
import eu.kanade.tachiyomi.BuildConfig
import eu.kanade.tachiyomi.core.common.Constants
import eu.kanade.tachiyomi.util.system.isFossBuildType
import tachiyomi.core.common.util.lang.withIOContext
import tachiyomi.domain.release.interactor.GetApplicationRelease

@Inject
class AppUpdateChecker(
    private val getApplicationRelease: GetApplicationRelease,
    private val basePreferences: BasePreferences,
) {

    suspend fun checkForUpdate(forceCheck: Boolean = false): GetApplicationRelease.Result {
        // Disable app update checks for older Android versions that we're going to drop support for
        // if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
        //    return GetApplicationRelease.Result.OsTooOld
        // }

        return withIOContext {
            val result = getApplicationRelease.await(
                GetApplicationRelease.Arguments(
                    isFossBuildType,
                    // AniTenshi releases are tagged "r<commit count>", so they are compared by commit count
                    // like nightly builds.
                    true,
                    BuildConfig.COMMIT_COUNT.toInt(),
                    BuildConfig.VERSION_NAME,
                    GITHUB_REPO,
                    forceCheck,
                    includeBeta = basePreferences.betaTester.get(),
                ),
            )

            result
        }
    }

    /**
     * AniTenshi: the page with the notes of this version ("What's new"). It used to be the link to the tag
     * "r<number>", which a beta doesn't have (betas are always tagged "beta"), so the page didn't open in a
     * beta. Now the release is looked up, stable or beta; if it can't be found (no network, a build made at
     * home) the list of releases opens.
     */
    suspend fun whatsNewUrl(): String = withIOContext {
        getApplicationRelease.releasePage(GITHUB_REPO, BuildConfig.COMMIT_COUNT.toLong())
            ?: Constants.URL_RELEASES
    }
}

const val GITHUB_REPO: String = Constants.GITHUB_REPO
