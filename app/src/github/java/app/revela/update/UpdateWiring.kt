package app.revela.update

import android.app.Application
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

/** The repository the app's releases are published from. */
private const val UPDATE_OWNER = "gnacho"
private const val UPDATE_REPO = "revela"

/**
 * The updater of the build distributed from GitHub Releases, where the app has to be able to
 * update itself. The client talks to GitHub and nowhere else: no credentials, no other API.
 */
fun createUpdater(app: Application): Updater {
    val http = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()
    return Updater(
        repository = GitHubUpdateRepository(
            fetchReleases = {
                withContext(Dispatchers.IO) {
                    GitHubReleases.fetch(http, UPDATE_OWNER, UPDATE_REPO)
                }
            },
            store = DataStoreUpdateStore(app),
        ),
        installer = ApkUpdateInstaller(app, http),
        enabled = true,
    )
}
