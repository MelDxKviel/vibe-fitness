package fitness.vibe

import android.Manifest
import android.app.*
import android.content.*
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.edit
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

class PhoneApp : Application() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var alerts: WorkoutNotifications

    override fun onCreate() {
        super.onCreate()
        val store = Store.get(this)
        alerts = WorkoutNotifications(this, store, scope)
        scope.launch {
            combine(store.state.filterNotNull(), store.clockOffset) { s, _ -> s }
                .collect { alerts.render() }
        }
        scope.launch(Dispatchers.IO) {
            store.state.filterNotNull().collect { CloudFiles.update(this@PhoneApp, it) }
        }
    }

    fun refreshAlerts() = alerts.render()
}

internal fun Context.notificationsAllowed() =
    (Build.VERSION.SDK_INT < 33 || checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) ==
        PackageManager.PERMISSION_GRANTED) && getSystemService(NotificationManager::class.java).areNotificationsEnabled()

internal fun Context.exactTimersAllowed() =
    Build.VERSION.SDK_INT < 31 || getSystemService(AlarmManager::class.java).canScheduleExactAlarms()

private const val WAKE = "fitness.vibe.TIMER"

class TimerReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != WAKE && (Build.VERSION.SDK_INT < 31 ||
                intent.action != AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED)) return
        val token = goAsync()
        val app = context.applicationContext as PhoneApp
        CoroutineScope(Dispatchers.Main.immediate).launch {
            try {
                withTimeoutOrNull(7500) { Store.get(app).state.filterNotNull().first() } ?: return@launch
                app.refreshAlerts()
            } finally { token.finish() }
        }
    }
}

internal class WorkoutNotifications(
    private val app: Context, private val store: Store, private val scope: CoroutineScope
) {
    private val manager = app.getSystemService(NotificationManager::class.java)
    private val alarms = app.getSystemService(AlarmManager::class.java)
    private val prefs = app.getSharedPreferences("workout_alert", Context.MODE_PRIVATE)
    private val alarm = PendingIntent.getBroadcast(app, LIVE, Intent(app, TimerReceiver::class.java).setAction(WAKE),
        PendingIntent.FLAG_IMMUTABLE)
    private var wakeup: Job? = null

    // Only on the main thread. The OS alarm outlives the process. Both paths consume
    // the same persisted deadline once, and always look up the latest Room snapshot.
    fun render() {
        val s = store.state.value ?: return
        val a = s.active
        wakeup?.cancel()
        alarms.cancel(alarm)
        val armed = prefs.getString("armed", null)
        if (!s.settings.workoutNotifications || a == null || !app.notificationsAllowed()) {
            manager.cancel(LIVE)
            manager.cancel(END)
            if (armed != null) prefs.edit { remove("armed") }
            return
        }
        val now = System.currentTimeMillis()
        val ownerNow = store.sessionNow(a, now)
        val notice = a.notice(now, ownerNow)
        val remaining = notice.deadline?.takeIf { it > now }
        if (remaining != null || notice.token == null) manager.cancel(END)
        if (remaining != null) {
            prefs.edit { putString("armed", notice.token) }
            val exact = runCatching {
                if (app.exactTimersAllowed()) {
                    alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, remaining, alarm)
                    true
                } else false
            }.getOrDefault(false)
            if (!exact) alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, remaining, alarm)
            wakeup = scope.launch { delay(remaining - now); render() }
        } else if (armed != null) prefs.edit { remove("armed") }

        manager.createNotificationChannel(NotificationChannel("workout", "Таймер тренировки",
            NotificationManager.IMPORTANCE_LOW))
        val label = when {
            notice.paused -> "Пауза · " + a.duration(ownerNow).clock()
            remaining != null && notice.rest -> "Отдых"
            remaining != null -> "Таймер упражнения"
            else -> "Тренировка"
        }
        val live = builder("workout", label).setOngoing(true).setOnlyAlertOnce(true)
            .setWhen(remaining ?: notice.start).setShowWhen(!notice.paused)
            .setUsesChronometer(!notice.paused).setChronometerCountDown(remaining != null)
            .setTimeoutAfter(remaining?.let { it - now + 1000 } ?: 12 * 3_600_000L)
        try {
            manager.notify(LIVE, live.build())
            if (notice.shouldAlert(armed, now)) {
                val channel = "timer_end"
                manager.createNotificationChannel(NotificationChannel(channel, "Конец отдыха и упражнения",
                    NotificationManager.IMPORTANCE_HIGH))
                val title = if (notice.rest) "Отдых завершён" else "Время упражнения вышло"
                manager.notify(END, builder(channel, title).setAutoCancel(true).setTimeoutAfter(60_000).build())
            }
        } catch (_: SecurityException) { /* Permission changed while building. */ }
    }

    private fun builder(channel: String, title: String) = Notification.Builder(app, channel)
        .setSmallIcon(android.R.drawable.ic_lock_idle_alarm).setContentTitle(title)
        .setContentText("Открыть тренировку").setContentIntent(app.openVibe(false))
        .setLocalOnly(true).setVisibility(Notification.VISIBILITY_PUBLIC)

    private companion object {
        const val LIVE = 732
        const val END = 733
    }
}
