package fitness.vibe

import android.app.*
import android.appwidget.*
import android.content.*
import android.content.pm.PackageManager
import android.widget.RemoteViews
import fitness.vibe.app.R
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import java.time.ZonedDateTime

private const val FLAGS = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
private const val CHANNEL = "daily"
private const val ID = 731

internal fun Context.openVibe(gym: Boolean) = PendingIntent.getActivity(this, if (gym) 1 else 0,
    Intent(this, MainActivity::class.java).putExtra("gym", gym).putExtra("home", !gym), FLAGS)

private fun BroadcastReceiver.load(c: Context, use: (State) -> Unit) {
    val pending = goAsync()
    CoroutineScope(Dispatchers.IO).launch {
        try {
            withTimeoutOrNull(7500) { Store.get(c).state.filterNotNull().first() }?.let(use)
        } finally { pending.finish() }
    }
}

class VibeWidget : AppWidgetProvider() {
    override fun onUpdate(c: Context, manager: AppWidgetManager, ids: IntArray) =
        load(c) { refreshWidget(c, it) }
}

fun refreshWidget(context: Context, s: State) {
    val manager = AppWidgetManager.getInstance(context)
    val ids = manager.getAppWidgetIds(ComponentName(context, VibeWidget::class.java))
    if (ids.isEmpty()) return
    val stats = Progress.stats(s, System.currentTimeMillis())
    val card = stats.cards.firstOrNull { !it.active }
    val prompt = when {
        s.profile.name.isBlank() -> "Создать персонажа"
        s.active != null -> "Вернуться к тренировке"
        s.away -> "Отдых · прогресс на паузе"
        card != null -> card.title
        else -> stats.quests.first()
    }
    manager.updateAppWidget(ids, RemoteViews(context.packageName, R.layout.widget).apply {
        setTextViewText(R.id.widget_level, "Ур. ${stats.level}   ·   ${stats.xp} XP")
        setTextViewText(R.id.widget_prompt, "$prompt   →")
        setOnClickPendingIntent(R.id.widget_root, context.openVibe(card == null && !s.away))
    })
}

fun schedule(context: Context, settings: Settings) {
    val alarm = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
    val task = PendingIntent.getBroadcast(context, ID, Intent(context, Reminder::class.java).setAction(CHANNEL), FLAGS)
    if (!settings.reminders) {
        alarm.cancel(task)
        (context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).cancel(ID)
        return
    }
    val now = ZonedDateTime.now()
    val time = now.withHour(settings.hour.coerceIn(0, 23)).withMinute(0).withSecond(0).withNano(0)
    val next = if (time > now) time else time.plusDays(1)
    alarm.set(AlarmManager.RTC_WAKEUP, next.toInstant().toEpochMilli(), task)
}

class Reminder : BroadcastReceiver() {
    override fun onReceive(c: Context, intent: Intent) = load(c) { s ->
        if (intent.action != CHANNEL) android.os.Handler(c.mainLooper).post {
            (c.applicationContext as PhoneApp).refreshAlerts()
        }
        schedule(c, s.settings)
        refreshWidget(c, s)
        if (intent.action != CHANNEL || !s.settings.reminders || s.away || s.active != null ||
            s.profile.name.isBlank() || (android.os.Build.VERSION.SDK_INT >= 33 &&
            c.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)) return@load
        val stats = Progress.stats(s, System.currentTimeMillis())
        val card = stats.cards.firstOrNull { !it.active }
        val text = card?.detail ?: stats.quests.first()
        val manager = c.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.createNotificationChannel(NotificationChannel(CHANNEL, "Напоминания", NotificationManager.IMPORTANCE_DEFAULT))
        val note = Notification.Builder(c, CHANNEL).setSmallIcon(android.R.drawable.ic_popup_reminder)
            .setContentTitle(card?.title ?: "Vibe Fitness · уровень ${stats.level}")
            .setContentText(text).setStyle(Notification.BigTextStyle().bigText(text))
            .setContentIntent(c.openVibe(card == null)).setAutoCancel(true)
            .setVisibility(Notification.VISIBILITY_PRIVATE).setTimeoutAfter(4 * 3_600_000L).build()
        try { manager.notify(ID, note) } catch (_: SecurityException) { /* Permission changed. */ }
    }
}
