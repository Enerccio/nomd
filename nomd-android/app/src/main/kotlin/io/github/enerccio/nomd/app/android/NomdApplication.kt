package io.github.enerccio.nomd.app.android

import android.app.Application
import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.os.Build
import io.github.enerccio.nomd.app.core.AppModel
import io.github.enerccio.nomd.app.core.Settings
import io.github.enerccio.nomd.app.core.Texts
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** Owns the session, so that it outlives the window. */
class NomdApplication : Application() {
    lateinit var model: AppModel
        private set
    lateinit var health: HealthConnect
        private set
    lateinit var reminders: StockNotifications
        private set

    override fun onCreate() {
        super.onCreate()
        Texts.source = { id, args -> getString(id, *args) }
        val errors = CoroutineExceptionHandler { _, error -> if (error is Exception) model.report(error) else throw error }
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate + errors)
        val device = listOf(Build.MANUFACTURER, Build.MODEL).filter { !it.isNullOrEmpty() }.distinct()
            .joinToString(" ") { part -> part.replaceFirstChar { it.uppercase() } }
        model = AppModel(KeystoreCredentialStore(this), PreferenceSettings(this), filesDir, scope, deviceName = device.ifEmpty { "Android" })
        health = HealthConnect(this, model)
        reminders = StockNotifications(this, model.settings)
        model.onInventory = reminders::plan
        model.onBasketWaits = { BasketJob.schedule(this) }
        val signedOut = model.onSignOut
        model.onSignOut = {
            signedOut()
            reminders.forget()
        }
        // the network is back: the changes waiting go
        getSystemService(ConnectivityManager::class.java).registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                scope.launch {
                    model.sendWaiting()
                    model.sendBasket()
                    model.sendReceipts()
                }
            }
        })
    }
}

/** The settings in the app's preferences. */
private class PreferenceSettings(context: Context) : Settings {
    private val preferences = context.getSharedPreferences("nomd", Context.MODE_PRIVATE)

    override fun get(key: String): String? = preferences.getString(key, null)

    override fun set(key: String, value: String?) = preferences.edit().putString(key, value).apply()
}
