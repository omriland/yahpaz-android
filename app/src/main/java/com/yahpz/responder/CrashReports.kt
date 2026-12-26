package com.yahpz.responder

import android.app.Application
import com.posthog.PostHog
import com.posthog.android.PostHogAndroid
import com.posthog.android.PostHogAndroidConfig

/**
 * Sends crashes, and nothing else: no screens, taps, recordings or personal details.
 * A person is known only by their id, so a crash can be matched to a report they make.
 */
object CrashReports {
    private val enabled = BuildConfig.POSTHOG_PROJECT_TOKEN.isNotBlank()

    fun init(app: Application) {
        if (!enabled) return
        val config = PostHogAndroidConfig(BuildConfig.POSTHOG_PROJECT_TOKEN, BuildConfig.POSTHOG_HOST).apply {
            captureApplicationLifecycleEvents = false
            captureDeepLinks = false
            captureScreenViews = false
            sessionReplay = false
            preloadFeatureFlags = false
            errorTrackingConfig.autoCapture = true
        }
        PostHogAndroid.setup(app, config)
    }

    fun signedIn(userId: String) {
        if (enabled) PostHog.identify(userId)
    }

    fun signedOut() {
        if (enabled) PostHog.reset()
    }
}
