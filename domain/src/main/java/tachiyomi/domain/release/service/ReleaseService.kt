package tachiyomi.domain.release.service

import tachiyomi.domain.release.interactor.GetApplicationRelease
import tachiyomi.domain.release.model.Release

interface ReleaseService {

    suspend fun latest(arguments: GetApplicationRelease.Arguments): Release?

    /**
     * AniTenshi: the web page of the release with build number [buildNumber] (stable or beta), or null if it
     * can't be found.
     */
    suspend fun releasePage(repository: String, buildNumber: Long): String? = null
}
