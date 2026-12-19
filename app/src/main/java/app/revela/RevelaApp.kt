package app.revela

import android.app.Application
import app.revela.update.Updater
import app.revela.update.createUpdater

/** Application de revela: crea el actualizador del sabor que se esta compilando y nada mas. */
class RevelaApp : Application() {
    lateinit var updater: Updater
        private set

    override fun onCreate() {
        super.onCreate()
        updater = createUpdater(this)
    }
}
