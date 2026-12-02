package com.example.multiclone.models

data class GlobalAdminConfig(
    val appTitle: String = "Multi Clone Pro",
    val noticeBannerText: String = "স্বাগতম! অ্যাডমিন প্যানেল থেকে সব কিছু কন্ট্রোল করা যাবে।",
    val showNoticeBanner: Boolean = true,
    val adsEnabled: Boolean = true,
    val showAdBeforeAppOpen: Boolean = true,
    val admobInterstitialId: String = "ca-app-pub-3940256099942544/1033173712",
    val enableCookieTool: Boolean = true,
    val cookieToolTitle: String = "কুকি কপি করুন",
    val enable2FATool: Boolean = true,
    val twoFAToolTitle: String = "2FA কোড"
)

data class DynamicAppItem(
    val id: String = "",
    val name: String = "",
    val url: String = "",
    val isEnabled: Boolean = true,
    val showAdOnClick: Boolean = true,
    val order: Long = 0
)

data class DynamicOfferItem(
    val id: String = "",
    val title: String = "",
    val description: String = "",
    val actionUrl: String = "",
    val buttonText: String = "অফার নিন",
    val isEnabled: Boolean = true
)
