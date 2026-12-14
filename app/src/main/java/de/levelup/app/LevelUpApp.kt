package de.levelup.app

import android.app.Application
import android.content.Context
import de.levelup.app.data.AppDatabase
import de.levelup.app.data.EventRepository
import de.levelup.app.notifications.ReminderNotifier
import de.levelup.app.notifications.ReminderScheduler
import de.levelup.app.notifications.SyncWork
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** Einfacher manueller DI-Container. */
class AppContainer(context: Context) {
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val database: AppDatabase = AppDatabase.create(context)
    val notifier = ReminderNotifier(context)
    val scheduler = ReminderScheduler(context, database, notifier)
    val repository = EventRepository(database, scheduler, appScope)
    val settings = SettingsStore(context)
}

class LevelUpApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        container.notifier.ensureChannels()
        SyncWork.ensurePeriodic(this)
        container.appScope.launch { container.scheduler.sync() }
    }
}
