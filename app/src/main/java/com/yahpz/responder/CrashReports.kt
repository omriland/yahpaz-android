package com.yahpz.responder

import android.app.Application
import com.posthog.PostHog
import com.posthog.PostHogBeforeSend
import com.posthog.PostHogEvent
import com.posthog.android.PostHogAndroid
import com.posthog.android.PostHogAndroidConfig

/**
 * Sends crashes, and nothing else: no screens, taps, recordings or personal details.
 * A person is known only by their id, so a crash can be matched to a report they make.
 */
object CrashReports {
    private const val CRASH_EVENT = "\$exception"

    /** The website keeps names and emails under the plain id. This keeps an Android crash apart from them. */
    private const val ANDROID_PERSON = "android:"

    /** Long enough to put the report on the phone's disk. It is sent now or at the next start. */
    private const val SAVE_REPORT_MS = 700L

    private val enabled = BuildConfig.POSTHOG_PROJECT_TOKEN.isNotBlank()

    fun init(app: Application) {
        if (!enabled) return
        val config = PostHogAndroidConfig(BuildConfig.POSTHOG_PROJECT_TOKEN, BuildConfig.POSTHOG_HOST).apply {
            captureApplicationLifecycleEvents = false
            captureDeepLinks = false
            captureScreenViews = false
            sessionReplay = false
            preloadFeatureFlags = false
            // The library asks the shared project whether to report, and there it is off for the website.
            errorTrackingConfig.autoCapture = false
            errorTrackingConfig.captureNativeCrashes = false
            errorTrackingConfig.captureLowMemoryKills = false
            addBeforeSend(PostHogBeforeSend { event -> event.withoutPersonalDetails() })
        }
        PostHogAndroid.setup(app, config)
        reportUncaught()
    }

    fun signedIn(userId: String) {
        if (enabled) PostHog.identify(ANDROID_PERSON + userId)
    }

    fun signedOut() {
        if (enabled) PostHog.reset()
    }

    private fun reportUncaught() {
        val system = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching {
                PostHog.captureException(error)
                PostHog.flush()
                Thread.sleep(SAVE_REPORT_MS)
            }
            system?.uncaughtException(thread, error)
        }
    }

    private fun PostHogEvent.withoutPersonalDetails(): PostHogEvent? {
        if (event != CRASH_EVENT) return null
        val safe = crashProperties(properties.orEmpty())
        properties?.apply {
            clear()
            putAll(safe)
        }
        return this
    }
}
