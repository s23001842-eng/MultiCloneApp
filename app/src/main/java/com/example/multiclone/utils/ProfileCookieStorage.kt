package com.example.multiclone.utils

import android.content.Context
import android.webkit.CookieManager
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

class ProfileCookieStorage(context: Context) {

    private val masterKey = MasterKey.Builder(context)
        .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
        .build()

    private val prefs = EncryptedSharedPreferences.create(
        context,
        "isolated_profile_cookies",
        masterKey,
        EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
        EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
    )

    fun saveProfileCookies(profileId: String, url: String) {
        val cookies = CookieManager.getInstance().getCookie(url)
        if (!cookies.isNullOrEmpty()) {
            prefs.edit().putString("${profileId}_$url", cookies).apply()
        }
    }

    fun loadProfileCookies(profileId: String, url: String, onLoaded: () -> Unit) {
        val cookieManager = CookieManager.getInstance()
        cookieManager.setAcceptCookie(true)
        cookieManager.removeAllCookies {
            val savedCookies = prefs.getString("${profileId}_$url", null)
            if (!savedCookies.isNullOrEmpty()) {
                for (cookie in savedCookies.split(";")) {
                    cookieManager.setCookie(url, cookie.trim())
                }
            }
            cookieManager.flush()
            onLoaded()
        }
    }

    fun getCurrentTabCookies(url: String): String {
        return CookieManager.getInstance().getCookie(url) ?: ""
    }
}
