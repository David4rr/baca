package com.baca.nativeapp.data

import android.content.Context
import uniffi.baca_core.NativeReleaseInfo

class BacaPrefs(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    var dynamicColorEnabled: Boolean
        get() = prefs.getBoolean(KEY_DYNAMIC_COLOR, false)
        set(value) {
            prefs.edit().putBoolean(KEY_DYNAMIC_COLOR, value).apply()
        }

    fun shouldCheckUpdate(nowMs: Long = System.currentTimeMillis()): Boolean {
        val last = prefs.getLong(KEY_LAST_UPDATE_CHECK, 0L)
        return (nowMs - last) >= UPDATE_INTERVAL_MS
    }

    fun markUpdateChecked(nowMs: Long = System.currentTimeMillis(), release: NativeReleaseInfo?) {
        prefs.edit().apply {
            putLong(KEY_LAST_UPDATE_CHECK, nowMs)
            if (release == null) {
                remove(KEY_CACHED_TAG)
                remove(KEY_CACHED_NAME)
                remove(KEY_CACHED_BODY)
                remove(KEY_CACHED_URL)
                remove(KEY_CACHED_APK)
            } else {
                putString(KEY_CACHED_TAG, release.tagName)
                putString(KEY_CACHED_NAME, release.name)
                putString(KEY_CACHED_BODY, release.body)
                putString(KEY_CACHED_URL, release.htmlUrl)
                putString(KEY_CACHED_APK, release.apkUrl)
            }
            apply()
        }
    }

    fun cachedRelease(currentVersion: String): NativeReleaseInfo? {
        val tag = prefs.getString(KEY_CACHED_TAG, null) ?: return null
        val cleanTag = tag.trimStart('v', 'V')
        if (cleanTag == currentVersion.trimStart('v', 'V')) return null
        return NativeReleaseInfo(
            tagName = tag,
            version = cleanTag,
            name = prefs.getString(KEY_CACHED_NAME, tag) ?: tag,
            body = prefs.getString(KEY_CACHED_BODY, "") ?: "",
            htmlUrl = prefs.getString(KEY_CACHED_URL, "") ?: "",
            apkUrl = prefs.getString(KEY_CACHED_APK, null),
        )
    }

    private companion object {
        const val PREFS_NAME = "baca_prefs"
        const val KEY_DYNAMIC_COLOR = "dynamic_color_enabled"
        const val KEY_LAST_UPDATE_CHECK = "last_update_check_ms"
        const val KEY_CACHED_TAG = "cached_release_tag"
        const val KEY_CACHED_NAME = "cached_release_name"
        const val KEY_CACHED_BODY = "cached_release_body"
        const val KEY_CACHED_URL = "cached_release_url"
        const val KEY_CACHED_APK = "cached_release_apk"
        const val UPDATE_INTERVAL_MS = 24L * 60L * 60L * 1000L
    }
}
