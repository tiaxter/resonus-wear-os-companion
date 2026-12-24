package com.juananzzz.resonus.wear.e2e

import android.app.Activity
import android.app.Application
import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.net.Uri
import android.os.Bundle
import com.juananzzz.resonus.wear.ResonusWearApp
import com.juananzzz.resonus.wear.sync.ServerAuth
import com.juananzzz.resonus.wear.sync.SettingsStore
import com.juananzzz.resonus.wear.sync.ThemeSettings
import kotlin.concurrent.thread

/**
 * Not a provider of anything: it is how code runs before the app without the
 * app knowing. It starts [FakeSubsonic] and, when a flow opens the app with a
 * `scenario` argument, hands that server over as the phone would. Without the
 * argument the app is as just installed.
 */
class E2eProvider : ContentProvider() {
    private val server = FakeSubsonic()

    override fun onCreate(): Boolean {
        // The flows look for texts in Italian, whatever the watch is set to.
        SettingsStore(context!!).setTheme(ThemeSettings(language = "it"))
        // Opening a socket is not allowed on the main thread, waiting for it is.
        thread { server.start() }.join()
        (context!!.applicationContext as Application).registerActivityLifecycleCallbacks(
            object : Application.ActivityLifecycleCallbacks {
                override fun onActivityPreCreated(activity: Activity, savedInstanceState: Bundle?) {
                    val app = activity.application as ResonusWearApp
                    val settings = app.settings
                    // For the README's screenshots, which are in English.
                    activity.intent?.getStringExtra("language")?.let { settings.setTheme(ThemeSettings(language = it)) }
                    // Once: the activity is made again when the language changes.
                    if (activity.intent?.hasExtra("phone") == true && app.phoneLink !is FakePhone) app.phoneLink = server.phone()
                    val name = activity.intent?.getStringExtra("scenario") ?: return
                    server.scenario = FakeSubsonic.Scenario.valueOf(name)
                    settings.setServer(
                        ServerAuth(serverUrl = server.url, username = "e2e", token = "token", salt = "salt"),
                    )
                }

                override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit
                override fun onActivityStarted(activity: Activity) = Unit
                override fun onActivityResumed(activity: Activity) = Unit
                override fun onActivityPaused(activity: Activity) = Unit
                override fun onActivityStopped(activity: Activity) = Unit
                override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
                override fun onActivityDestroyed(activity: Activity) = Unit
            },
        )
        return true
    }

    override fun query(uri: Uri, projection: Array<String>?, selection: String?, args: Array<String>?, order: String?): Cursor? = null
    override fun getType(uri: Uri): String? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, args: Array<String>?): Int = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, args: Array<String>?): Int = 0
}
