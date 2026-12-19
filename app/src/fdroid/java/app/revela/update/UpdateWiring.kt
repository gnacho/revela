package app.revela.update

import android.app.Application
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow

/**
 * The F-Droid build has no updater: F-Droid is the one that updates the app, and the policy is
 * right that a second channel inside the app only walks users around its checks. This build has
 * no HTTP client compiled in and no INTERNET permission, so there is nothing to disable at
 * runtime; these stubs exist only so the shared screens compile against one set of types.
 */
fun createUpdater(app: Application): Updater =
    Updater(repository = NoUpdates, installer = NoInstaller, enabled = false)

private object NoUpdates : UpdateRepository {
    override suspend fun availableUpdate(installedVersion: String): AppUpdate? = null

    override suspend fun checkNow(installedVersion: String): Result<AppUpdate?> =
        Result.success(null)

    override suspend fun skip(release: AppRelease) = Unit
}

private object NoInstaller : UpdateInstaller {
    override fun canInstall(): Boolean = false

    override fun openInstallSettings() = Unit

    override fun download(release: AppRelease): Flow<UpdateDownloadProgress> = emptyFlow()

    override fun install(version: String) = Unit

    override fun downloaded(): DownloadedUpdate? = null

    override fun deleteDownloaded() = Unit
}
