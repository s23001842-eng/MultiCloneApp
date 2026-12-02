package com.example.multiclone

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import com.example.multiclone.utils.ProfileCookieStorage
import com.example.multiclone.utils.TotpHelper
import com.google.android.gms.ads.AdError
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.FullScreenContentCallback
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.MobileAds
import com.google.android.gms.ads.interstitial.InterstitialAd
import com.google.android.gms.ads.interstitial.InterstitialAdLoadCallback

class CloneWebActivity : AppCompatActivity() {

    private lateinit var webView: WebView
    private lateinit var btnCopyCookie: Button
    private lateinit var btnOpen2faQuick: Button
    private lateinit var cookieStorage: ProfileCookieStorage
    private var interstitialAd: InterstitialAd? = null

    private var profileId: String = "profile_1"
    private var targetUrl: String = "https://m.facebook.com"
    private var showAdBeforeOpen: Boolean = true
    private var enableCookieTool: Boolean = true
    private var enable2FATool: Boolean = true
    private var adUnitId: String = "ca-app-pub-3940256099942544/1033173712"

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_clone_web)

        webView = findViewById(R.id.webView)
        btnCopyCookie = findViewById(R.id.btnCopyCookie)
        btnOpen2faQuick = findViewById(R.id.btnOpen2faQuick)
        val tvHeader = findViewById<TextView>(R.id.tvProfileHeader)
        val btnBack = findViewById<Button>(R.id.btnBackWeb)
        val btnRefresh = findViewById<Button>(R.id.btnRefreshWeb)

        cookieStorage = ProfileCookieStorage(this)

        profileId = intent.getStringExtra("PROFILE_ID") ?: "profile_1"
        val profileLabel = intent.getStringExtra("PROFILE_LABEL") ?: "প্রোফাইল ১"
        targetUrl = intent.getStringExtra("TARGET_URL") ?: "https://m.facebook.com"
        showAdBeforeOpen = intent.getBooleanExtra("SHOW_AD", true)
        enableCookieTool = intent.getBooleanExtra("ENABLE_COOKIE_TOOL", true)
        enable2FATool = intent.getBooleanExtra("ENABLE_2FA_TOOL", true)
        adUnitId = intent.getStringExtra("AD_UNIT_ID") ?: adUnitId

        tvHeader.text = profileLabel
        btnBack.setOnClickListener {
            if (webView.canGoBack()) webView.goBack() else finish()
        }
        btnRefresh.setOnClickListener { webView.reload() }

        setupWebView()
        setupBottomTools()

        MobileAds.initialize(this) {}
        if (showAdBeforeOpen) loadAndShowAd() else openIsolatedSession()
    }

    private fun setupWebView() {
        webView.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            databaseEnabled = true
        }
        webView.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean = false
            override fun onPageFinished(view: WebView?, url: String?) {
                super.onPageFinished(view, url)
                url?.let { cookieStorage.saveProfileCookies(profileId, it) }
            }
        }
    }

    private fun setupBottomTools() {
        btnCopyCookie.visibility = if (enableCookieTool) View.VISIBLE else View.GONE
        btnOpen2faQuick.visibility = if (enable2FATool) View.VISIBLE else View.GONE

        btnCopyCookie.setOnClickListener {
            val cookies = cookieStorage.getCurrentTabCookies(webView.url ?: targetUrl)
            if (cookies.isNotEmpty()) {
                val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                cm.setPrimaryClip(ClipData.newPlainText("Cookies", cookies))
                Toast.makeText(this, "কুকি কপি হয়েছে!", Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(this, "কোনো কুকি পাওয়া যায়নি", Toast.LENGTH_SHORT).show()
            }
        }

        btnOpen2faQuick.setOnClickListener { show2faDialog() }
    }

    private fun show2faDialog() {
        val view = LayoutInflater.from(this).inflate(R.layout.dialog_totp, null)
        val etSecret = view.findViewById<EditText>(R.id.etSecretKey)
        val tvOtp = view.findViewById<TextView>(R.id.tvOtpResult)
        val btnGen = view.findViewById<Button>(R.id.btnGenerateOtp)
        val btnCopy = view.findViewById<Button>(R.id.btnCopyOtp)

        btnGen.setOnClickListener {
            tvOtp.text = TotpHelper.generateTOTP(etSecret.text.toString())
        }
        btnCopy.setOnClickListener {
            val code = tvOtp.text.toString()
            if (code.length == 6) {
                val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                cm.setPrimaryClip(ClipData.newPlainText("2FA", code))
                Toast.makeText(this, "2FA কোড কপি হয়েছে!", Toast.LENGTH_SHORT).show()
            }
        }
        AlertDialog.Builder(this).setView(view).setPositiveButton("বন্ধ করুন", null).show()
    }

    private fun loadAndShowAd() {
        InterstitialAd.load(this, adUnitId, AdRequest.Builder().build(), object : InterstitialAdLoadCallback() {
            override fun onAdLoaded(ad: InterstitialAd) {
                interstitialAd = ad
                interstitialAd?.fullScreenContentCallback = object : FullScreenContentCallback() {
                    override fun onAdDismissedFullScreenContent() { openIsolatedSession() }
                    override fun onAdFailedToShowFullScreenContent(error: AdError) { openIsolatedSession() }
                }
                interstitialAd?.show(this@CloneWebActivity)
            }
            override fun onAdFailedToLoad(error: LoadAdError) { openIsolatedSession() }
        })
    }

    private fun openIsolatedSession() {
        cookieStorage.loadProfileCookies(profileId, targetUrl) {
            runOnUiThread { webView.loadUrl(targetUrl) }
        }
    }

    override fun onPause() {
        super.onPause()
        webView.url?.let { cookieStorage.saveProfileCookies(profileId, it) }
    }
}
