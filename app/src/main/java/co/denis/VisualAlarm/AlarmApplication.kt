package co.denis.VisualAlarm

import android.app.Application
import co.denis.VisualAlarm.NotificationHelper

class AlarmApplication : Application() {
    @Volatile
    private var _alarmStore: AlarmStore? = null
    val alarmStore: AlarmStore
        get() = _alarmStore ?: synchronized(this) {
            _alarmStore ?: AlarmStore(this).also { _alarmStore = it }
        }

    override fun onCreate() {
        super.onCreate()
        NotificationHelper.createNotificationChannel(this)
    }

    override fun onTerminate() {
        super.onTerminate()
        alarmStore.shutdown()
    }
}
