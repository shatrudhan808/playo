package com.playvo.player.ai

import android.content.Context
import android.util.Log
import com.google.firebase.FirebaseApp
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.recaptcha.RecaptchaAppCheckProviderFactory
import com.playvo.player.BuildConfig

private const val TAG = "AppCheckInit"
private const val RECAPTCHA_SITE_KEY_RES = "recaptcha_site_key"

fun configureAppCheck(context: Context) {
    try {
        if (FirebaseApp.getApps(context).isEmpty()) {
            FirebaseApp.initializeApp(context)
        }
        val buildConfigKey = BuildConfig.RECAPTCHA_SITE_KEY.trim()
        val resSiteKey = if (buildConfigKey.isNotEmpty()) {
            buildConfigKey
        } else {
            val resId = context.resources.getIdentifier(RECAPTCHA_SITE_KEY_RES, "string", context.packageName)
            if (resId != 0) context.getString(resId).trim() else ""
        }
        if (resSiteKey.isNotEmpty()) {
            FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
                RecaptchaAppCheckProviderFactory.getInstance(resSiteKey)
            )
        } else {
            Log.w(TAG, "RECAPTCHA_SITE_KEY not configured; App Check provider skipped.")
        }
    } catch (e: Exception) {
        Log.e(TAG, "Failed to initialize Firebase App Check (${e.javaClass.simpleName})")
    }
}
