package app.revela

import android.app.Application
import app.revela.update.ApkUpdateInstaller
import app.revela.update.DataStoreUpdateStore
import app.revela.update.GitHubReleases
import app.revela.update.GitHubUpdateRepository
import app.revela.update.UpdateInstaller
import app.revela.update.UpdateRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

/** Application de revela: crea el actualizador in-app y nada más. */
class RevelaApp : Application() {
    lateinit var updateRepository: UpdateRepository
        private set
    lateinit var updateInstaller: UpdateInstaller
        private set

    override fun onCreate() {
        super.onCreate()
        val http = updateHttpClient()
        updateRepository = GitHubUpdateRepository(
            fetchReleases = {
                withContext(Dispatchers.IO) {
                    GitHubReleases.fetch(http, UPDATE_OWNER, UPDATE_REPO)
                }
            },
            store = DataStoreUpdateStore(this),
        )
        updateInstaller = ApkUpdateInstaller(this, http)
    }

    private companion object {
        /** The repository the app's releases are published from. */
        const val UPDATE_OWNER = "gnacho"
        const val UPDATE_REPO = "revela"
    }

    // The updater talks to GitHub only: no credentials, no other API.
    private fun updateHttpClient(): OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()
}
