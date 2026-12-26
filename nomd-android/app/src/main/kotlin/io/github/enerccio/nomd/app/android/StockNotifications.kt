package io.github.enerccio.nomd.app.android

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import io.github.enerccio.nomd.app.R
import io.github.enerccio.nomd.app.core.Settings
import io.github.enerccio.nomd.client.StockReminder
import io.github.enerccio.nomd.client.StockReminders
import io.github.enerccio.nomd.protocol.Inventory
import java.time.Instant
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

/**
 * The local notifications of the inventory: food whose date comes, chilled food that still waits to be put away. Off until the user turns
 * them on; asked once, when there is something to be reminded of.
 */
class StockNotifications(private val context: Context, private val settings: Settings) {
    /** The user wants them. */
    var on by mutableStateOf(settings["stock.reminders"] == "true")
        private set

    /** The user was asked once (or said no): not asked again, the switch stays in the inventory's settings. */
    var asked by mutableStateOf(settings["stock.reminders.asked"] == "true")
        private set

    /** The system does not let the app notify. */
    var denied by mutableStateOf(false)
        private set
    private var last: Inventory? = null

    /** A reminder as it is kept for a restart of the device. */
    @Serializable
    internal data class Planned(val id: String, val cold: Boolean, val at: Long, val names: List<String>)

    /** Whether to offer them now: never asked, and something at home has a date or waits in the warmth. */
    fun offer(inventory: Inventory): Boolean = !asked && !on && inventory.items.any { it.until != null || it.waiting && it.coldPlace != null }

    fun notNow() {
        asked = true
        settings["stock.reminders.asked"] = "true"
    }

    /** Whether the system must be asked before the app may notify. */
    val needsPermission: Boolean
        get() = Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED

    /** Turns them on (the system was asked before, see [needsPermission]) or off. */
    fun turn(on: Boolean) {
        notNow()
        denied = on && (needsPermission || !NotificationManagerCompat.from(context).areNotificationsEnabled())
        this.on = on && !denied
        settings["stock.reminders"] = this.on.toString()
        val inventory = last
        if (this.on && inventory != null) plan(inventory) else if (!this.on) replace(emptyList())
    }

    /** Hands the reminders of the inventory to the system, in place of the ones before. */
    fun plan(inventory: Inventory) {
        last = inventory
        if (on) replace(StockReminders.plan(inventory, Instant.now()).map { Planned(it.id, it.kind == StockReminder.Kind.COLD, it.at.toEpochMilli(), it.names) })
    }

    /** Forgets the inventory's reminders (the user logged out). */
    fun forget() {
        last = null
        replace(emptyList())
    }

    /** Plans the kept ones again: the device was restarted, or the app updated. */
    internal fun again() {
        if (on) kept().filter { it.at > System.currentTimeMillis() }.forEach(::set)
    }

    private fun kept(): List<Planned> = try {
        settings[KEPT]?.let { Json.decodeFromString(ListSerializer(Planned.serializer()), it) }.orEmpty()
    } catch (_: SerializationException) {
        emptyList()
    }

    private fun replace(planned: List<Planned>) {
        val before = kept()
        if (before == planned) return
        val alarms = context.getSystemService(AlarmManager::class.java)
        before.forEach { alarms.cancel(intent(it)) }
        settings[KEPT] = if (planned.isEmpty()) null else Json.encodeToString(ListSerializer(Planned.serializer()), planned)
        planned.forEach(::set)
    }

    /** Not to the minute: that spares the battery and needs no permission. */
    private fun set(one: Planned) = context.getSystemService(AlarmManager::class.java).setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, one.at, intent(one))

    private fun intent(one: Planned): PendingIntent {
        val intent = Intent(context, StockReminderReceiver::class.java).setAction(StockReminderReceiver.REMIND)
            // the reminder's own address: each has an alarm of its own
            .setData(Uri.fromParts("nomd-reminder", one.id, null))
            .putExtra(StockReminderReceiver.COLD, one.cold).putExtra(StockReminderReceiver.NAMES, one.names.toTypedArray())
        return PendingIntent.getBroadcast(context, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    private companion object {
        const val KEPT = "stock.reminders.planned"
    }
}

/** Shows a reminder when its time comes, and plans them again after a restart. */
class StockReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != REMIND) return (context.applicationContext as NomdApplication).reminders.again()
        val names = intent.getStringArrayExtra(NAMES).orEmpty().joinToString(", ")
        val cold = intent.getBooleanExtra(COLD, false)
        val notifications = NotificationManagerCompat.from(context)
        if (!notifications.areNotificationsEnabled()) return
        notifications.createNotificationChannel(NotificationChannel(CHANNEL, context.getString(R.string.inventory), NotificationManager.IMPORTANCE_DEFAULT))
        val open = PendingIntent.getActivity(context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val text = if (cold) context.getString(R.string.it_belongs_in_the_cold, names) else names
        val shown = NotificationCompat.Builder(context, CHANNEL).setSmallIcon(R.drawable.ic_launcher_monochrome)
            .setContentTitle(context.getString(if (cold) R.string.still_to_put_away else R.string.eat_soon))
            .setContentText(text).setStyle(NotificationCompat.BigTextStyle().bigText(text)).setContentIntent(open).setAutoCancel(true).build()
        try {
            notifications.notify(intent.data?.schemeSpecificPart, 1, shown)
        } catch (_: SecurityException) {
            // taken back in the system's settings meanwhile
        }
    }

    companion object {
        const val REMIND = "io.github.enerccio.nomd.REMIND"
        const val COLD = "cold"
        const val NAMES = "names"
        private const val CHANNEL = "inventory"
    }
}

/** Sends the scans and photos of the shopping and the receipts when the network is there, also after the app was closed. */
class BasketJob : JobService() {
    private var work: Job? = null

    override fun onStartJob(parameters: JobParameters): Boolean {
        val app = application as NomdApplication
        work = app.model.scope.launch {
            var done = false
            try {
                done = app.model.sendBasketNow() and app.model.sendReceiptsNow()
            } finally {
                // not all sent: the system tries again later
                jobFinished(parameters, !done)
            }
        }
        return true
    }

    override fun onStopJob(parameters: JobParameters): Boolean {
        work?.cancel()
        return true
    }

    companion object {
        private const val ID = 2

        fun schedule(context: Context) {
            val scheduler = context.getSystemService(JobScheduler::class.java)
            if (scheduler.getPendingJob(ID) != null) return
            scheduler.schedule(
                JobInfo.Builder(ID, ComponentName(context, BasketJob::class.java)).setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                    .setMinimumLatency(60_000).setPersisted(true).build(),
            )
        }
    }
}
