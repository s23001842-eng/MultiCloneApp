package com.example.multiclone

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.text.InputType
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.example.multiclone.models.DynamicAppItem
import com.example.multiclone.models.DynamicOfferItem
import com.example.multiclone.models.GlobalAdminConfig
import com.example.multiclone.utils.TotpHelper
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.bottomnavigation.BottomNavigationView
import com.google.android.material.card.MaterialCardView
import com.google.android.material.floatingactionbutton.FloatingActionButton
import com.google.firebase.FirebaseApp
import com.google.firebase.firestore.FirebaseFirestore
import org.json.JSONArray
import org.json.JSONObject

class MainActivity : AppCompatActivity() {

    companion object {
        const val MAX_CLONES_PER_APP = 50
    }

    data class PhoneCatalogApp(
        val id: String,
        val name: String,
        val url: String,
        val packageName: String,
        val showAd: Boolean = true
    )

    data class ClonedInstance(
        val cloneId: String,
        val appId: String,
        val appName: String,
        val url: String,
        val cloneNumber: Int,
        val showAd: Boolean
    )

    private var adminConfig = GlobalAdminConfig()

    // ফোনে থাকা জনপ্রিয় সব অ্যাপের ক্যাটালগ (ডিটেক্ট করে উপরে দেখাবে)
    private val phoneCatalog = mutableListOf(
        PhoneCatalogApp("fb", "Facebook", "https://m.facebook.com", "com.facebook.katana"),
        PhoneCatalogApp("msg", "Messenger", "https://www.messenger.com", "com.facebook.orca"),
        PhoneCatalogApp("ig", "Instagram", "https://www.instagram.com", "com.instagram.android"),
        PhoneCatalogApp("wa", "WhatsApp Web", "https://web.whatsapp.com", "com.whatsapp"),
        PhoneCatalogApp("tg", "Telegram", "https://web.telegram.org", "org.telegram.messenger"),
        PhoneCatalogApp("tt", "TikTok", "https://www.tiktok.com", "com.zhiliaoapp.musically"),
        PhoneCatalogApp("yt", "YouTube", "https://m.youtube.com", "com.google.android.youtube", false),
        PhoneCatalogApp("gm", "Gmail", "https://mail.google.com", "com.google.android.gm", false),
        PhoneCatalogApp("x", "X (Twitter)", "https://x.com", "com.twitter.android"),
        PhoneCatalogApp("li", "LinkedIn", "https://www.linkedin.com", "com.linkedin.android"),
        PhoneCatalogApp("sc", "Snapchat", "https://web.snapchat.com", "com.snapchat.android"),
        PhoneCatalogApp("dc", "Discord", "https://discord.com/app", "com.discord"),
        PhoneCatalogApp("rd", "Reddit", "https://www.reddit.com", "com.reddit.frontpage"),
        PhoneCatalogApp("pt", "Pinterest", "https://www.pinterest.com", "com.pinterest")
    )

    private var clonedList = mutableListOf<ClonedInstance>()
    private var offerList = listOf(
        DynamicOfferItem("off1", "ভিআইপি অফার (ডেমো)", "অ্যাড ফ্রি ও প্রিমিয়াম ফিচার আনলক করুন।", "https://example.com", "দেখুন", true)
    )

    private lateinit var toolbar: MaterialToolbar
    private lateinit var noticeCard: MaterialCardView
    private lateinit var tvNotice: TextView
    private lateinit var recyclerView: RecyclerView
    private lateinit var bottomNav: BottomNavigationView
    private lateinit var fabAdd: FloatingActionButton
    private var currentTab = R.id.nav_apps

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        toolbar = findViewById(R.id.toolbar)
        noticeCard = findViewById(R.id.noticeCard)
        tvNotice = findViewById(R.id.tvNotice)
        recyclerView = findViewById(R.id.recyclerView)
        bottomNav = findViewById(R.id.bottomNav)
        fabAdd = findViewById(R.id.fabAdd)

        recyclerView.layoutManager = LinearLayoutManager(this)
        loadSavedClones()
        renderList()

        fabAdd.setOnClickListener { showPhoneAppsPlusDialog() }

        bottomNav.setOnItemSelectedListener { item ->
            when (item.itemId) {
                R.id.nav_apps, R.id.nav_offers -> {
                    currentTab = item.itemId
                    fabAdd.visibility = if (currentTab == R.id.nav_apps) View.VISIBLE else View.GONE
                    renderList()
                    true
                }
                R.id.nav_2fa -> {
                    if (adminConfig.enable2FATool) show2faDialog()
                    else Toast.makeText(this, "অ্যাডমিন থেকে 2FA টুল বন্ধ আছে", Toast.LENGTH_SHORT).show()
                    false
                }
                else -> false
            }
        }

        if (FirebaseApp.getApps(this).isNotEmpty()) {
            connectFirebaseAdmin()
        }

        handleShortcutIntent(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleShortcutIntent(intent)
    }

    private fun handleShortcutIntent(intent: Intent?) {
        if (intent?.getBooleanExtra("FROM_SHORTCUT", false) == true) {
            val profileId = intent.getStringExtra("PROFILE_ID") ?: return
            val label = intent.getStringExtra("PROFILE_LABEL") ?: "Cloned App"
            val url = intent.getStringExtra("TARGET_URL") ?: return
            val showAd = intent.getBooleanExtra("SHOW_AD", true)
            launchCloneActivity(profileId, label, url, showAd)
        }
    }

    private fun isAppInstalled(packageName: String): Boolean {
        if (packageName.isEmpty()) return false
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                packageManager.getPackageInfo(packageName, PackageManager.PackageInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                packageManager.getPackageInfo(packageName, 0)
            }
            true
        } catch (_: Exception) {
            false
        }
    }

    // লোকাল স্টোরেজ থেকে ইউজারের তৈরি করা সব ক্লোন লোড করা
    private fun loadSavedClones() {
        val prefs = getSharedPreferences("cloner_storage", Context.MODE_PRIVATE)
        val jsonStr = prefs.getString("clones_json", null)
        clonedList.clear()
        if (jsonStr == null) {
            // প্রথমবার ওপেন করলে ডিফল্ট ১টি ক্লোন থাকবে
            clonedList.add(ClonedInstance("fb_clone_1", "fb", "Facebook", "https://m.facebook.com", 1, true))
            saveClones()
            return
        }
        try {
            val arr = JSONArray(jsonStr)
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                clonedList.add(
                    ClonedInstance(
                        cloneId = o.getString("cloneId"),
                        appId = o.getString("appId"),
                        appName = o.getString("appName"),
                        url = o.getString("url"),
                        cloneNumber = o.getInt("cloneNumber"),
                        showAd = o.optBoolean("showAd", true)
                    )
                )
            }
        } catch (_: Exception) {}
    }

    private fun saveClones() {
        val arr = JSONArray()
        for (c in clonedList) {
            arr.put(JSONObject().apply {
                put("cloneId", c.cloneId)
                put("appId", c.appId)
                put("appName", c.appName)
                put("url", c.url)
                put("cloneNumber", c.cloneNumber)
                put("showAd", c.showAd)
            })
        }
        getSharedPreferences("cloner_storage", Context.MODE_PRIVATE)
            .edit().putString("clones_json", arr.toString()).apply()
    }

    // নির্দিষ্ট অ্যাপের জন্য ১ থেকে সর্বোচ্চ ৫০টি পর্যন্ত ক্লোন তৈরি করা
    private fun createClonesForApp(appId: String, appName: String, url: String, showAd: Boolean, countToAdd: Int) {
        var added = 0
        for (i in 1..countToAdd) {
            val usedNumbers = clonedList.filter { it.appId == appId }.map { it.cloneNumber }.toSet()
            val nextNum = (1..MAX_CLONES_PER_APP).firstOrNull { it !in usedNumbers }
            if (nextNum == null) {
                Toast.makeText(this, "$appName সর্বোচ্চ ৫০টি ক্লোন লিমিট পূর্ণ হয়েছে!", Toast.LENGTH_LONG).show()
                break
            }
            val newClone = ClonedInstance(
                cloneId = "${appId}_clone_${nextNum}",
                appId = appId,
                appName = appName,
                url = url,
                cloneNumber = nextNum,
                showAd = showAd
            )
            clonedList.add(newClone)
            added++
        }
        if (added > 0) {
            saveClones()
            renderList()
            val totalNow = clonedList.count { it.appId == appId }
            Toast.makeText(this, "$appName-এর $added টি নতুন ক্লোন তৈরি হয়েছে! (মোট: $totalNow/৫০)", Toast.LENGTH_SHORT).show()
        }
    }

    // প্লাস (+) বাটনে চাপ দিলে ফোনে থাকা অ্যাপগুলো দেখাবে
    private fun showPhoneAppsPlusDialog() {
        val sortedCatalog = phoneCatalog.sortedByDescending { isAppInstalled(it.packageName) }

        val labels = mutableListOf("🌐 কাস্টম অ্যাপ / ওয়েবসাইট যোগ করুন")
        for (app in sortedCatalog) {
            val installedTag = if (isAppInstalled(app.packageName)) "✅ ফোনে আছে" else "🌐 ওয়েব"
            val currentCount = clonedList.count { it.appId == app.id }
            labels.add("${app.name}  [$installedTag • $currentCount/৫০]")
        }

        AlertDialog.Builder(this)
            .setTitle("অ্যাপ বেছে নিন (প্রতিটি সর্বোচ্চ ৫০টি ক্লোন)")
            .setItems(labels.toTypedArray()) { _, idx ->
                if (idx == 0) {
                    showAddCustomAppDialog()
                } else {
                    val chosen = sortedCatalog[idx - 1]
                    showCloneCountDialog(chosen.id, chosen.name, chosen.url, chosen.showAd)
                }
            }
            .setNegativeButton("বন্ধ করুন", null)
            .show()
    }

    // ইউজার কয়টি ক্লোন করতে চায় (১টি, ২টি, ৫টি বা ৫০ পর্যন্ত ইচ্ছামতো)
    private fun showCloneCountDialog(appId: String, appName: String, url: String, showAd: Boolean) {
        val currentCount = clonedList.count { it.appId == appId }
        val remaining = MAX_CLONES_PER_APP - currentCount
        if (remaining <= 0) {
            Toast.makeText(this, "$appName ইতিমধ্যেই ৫০টি ক্লোন করা হয়ে গেছে!", Toast.LENGTH_LONG).show()
            return
        }

        val options = arrayOf(
            "১টি ক্লোন করুন",
            "২টি ক্লোন করুন",
            "৫টি ক্লোন করুন",
            "১০টি ক্লোন করুন",
            "ইচ্ছামতো সংখ্যা লিখুন (বাকি আছে: $remaining টি)"
        )
        AlertDialog.Builder(this)
            .setTitle("$appName ক্লোন ($currentCount/৫০)")
            .setItems(options) { _, which ->
                when (which) {
                    0 -> createClonesForApp(appId, appName, url, showAd, 1)
                    1 -> createClonesForApp(appId, appName, url, showAd, 2)
                    2 -> createClonesForApp(appId, appName, url, showAd, 5)
                    3 -> createClonesForApp(appId, appName, url, showAd, 10)
                    4 -> askCustomCloneNumber(appId, appName, url, showAd, remaining)
                }
            }
            .show()
    }

    private fun askCustomCloneNumber(appId: String, appName: String, url: String, showAd: Boolean, remaining: Int) {
        val et = EditText(this).apply {
            inputType = InputType.TYPE_CLASS_NUMBER
            hint = "১ থেকে $remaining এর মধ্যে লিখুন"
        }
        AlertDialog.Builder(this)
            .setTitle("$appName - কয়টি ক্লোন করবেন?")
            .setView(et)
            .setPositiveButton("ক্লোন করুন") { _, _ ->
                val num = et.text.toString().toIntOrNull() ?: 0
                if (num in 1..remaining) {
                    createClonesForApp(appId, appName, url, showAd, num)
                } else {
                    Toast.makeText(this, "সর্বোচ্চ $remaining টি পর্যন্ত সংখ্যা দিন!", Toast.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton("বাতিল", null)
            .show()
    }

    private fun showAddCustomAppDialog() {
        val view = LayoutInflater.from(this).inflate(R.layout.dialog_add_app, null)
        val etName = view.findViewById<EditText>(R.id.etCustomName)
        val etUrl = view.findViewById<EditText>(R.id.etCustomUrl)

        view.findViewById<Button>(R.id.btnPresetTikTok).setOnClickListener {
            etName.setText("TikTok")
            etUrl.setText("https://www.tiktok.com")
        }
        view.findViewById<Button>(R.id.btnPresetX).setOnClickListener {
            etName.setText("X (Twitter)")
            etUrl.setText("https://x.com")
        }
        view.findViewById<Button>(R.id.btnPresetWA).setOnClickListener {
            etName.setText("YouTube")
            etUrl.setText("https://m.youtube.com")
        }

        AlertDialog.Builder(this)
            .setView(view)
            .setPositiveButton("যোগ ও ক্লোন করুন") { _, _ ->
                val name = etName.text.toString().trim()
                val rawUrl = etUrl.text.toString().trim()
                if (name.isNotEmpty() && rawUrl.isNotEmpty()) {
                    val cleanUrl = if (rawUrl.startsWith("http")) rawUrl else "https://$rawUrl"
                    val customId = "custom_${name.lowercase().replace(" ", "_")}"
                    createClonesForApp(customId, name, cleanUrl, true, 1)
                } else {
                    Toast.makeText(this, "নাম এবং লিংক লিখুন", Toast.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton("বাতিল", null)
            .show()
    }

    // ক্লোন করা অ্যাপের ওপর চাপ দিলে অপশন দেখাবে (ওপেন, কপি, হোম স্ক্রিন, ডিলিট)
    private fun showCloneActionMenu(clone: ClonedInstance) {
        val total = clonedList.count { it.appId == clone.appId }
        val options = arrayOf(
            "🚀 ওপেন করুন",
            "📋 কপি করুন (আরেকটি ক্লোন বানান • $total/৫০)",
            "📱 ফোনের হোম স্ক্রিনে শর্টকাট নিন",
            "🗑️ এই ক্লোনটি ডিলিট করুন"
        )
        AlertDialog.Builder(this)
            .setTitle("${clone.appName} #${clone.cloneNumber}")
            .setItems(options) { _, which ->
                when (which) {
                    0 -> launchCloneActivity(clone.cloneId, "${clone.appName} #${clone.cloneNumber}", clone.url, clone.showAd)
                    1 -> createClonesForApp(clone.appId, clone.appName, clone.url, clone.showAd, 1)
                    2 -> pinShortcutToHomeScreen(clone.cloneId, "${clone.appName} #${clone.cloneNumber}", clone.url, clone.showAd)
                    3 -> {
                        clonedList.remove(clone)
                        saveClones()
                        renderList()
                        Toast.makeText(this, "${clone.appName} #${clone.cloneNumber} ডিলিট হয়েছে", Toast.LENGTH_SHORT).show()
                    }
                }
            }
            .show()
    }

    private fun pinShortcutToHomeScreen(profileId: String, label: String, url: String, showAd: Boolean) {
        if (ShortcutManagerCompat.isRequestPinShortcutSupported(this)) {
            val shortcutIntent = Intent(this, MainActivity::class.java).apply {
                action = Intent.ACTION_VIEW
                putExtra("FROM_SHORTCUT", true)
                putExtra("PROFILE_ID", profileId)
                putExtra("PROFILE_LABEL", label)
                putExtra("TARGET_URL", url)
                putExtra("SHOW_AD", showAd)
            }
            val shortcut = ShortcutInfoCompat.Builder(this, "sc_$profileId")
                .setShortLabel(label)
                .setLongLabel(label)
                .setIcon(IconCompat.createWithResource(this, android.R.drawable.sym_def_app_icon))
                .setIntent(shortcutIntent)
                .build()
            ShortcutManagerCompat.requestPinShortcut(this, shortcut, null)
            Toast.makeText(this, "ফোনের হোম স্ক্রিনে '$label' পাঠানো হয়েছে!", Toast.LENGTH_LONG).show()
        } else {
            Toast.makeText(this, "আপনার ফোনের লঞ্চার শর্টকাট সাপোর্ট করছে না", Toast.LENGTH_SHORT).show()
        }
    }

    private fun connectFirebaseAdmin() {
        val db = FirebaseFirestore.getInstance()
        db.collection("app_config").document("main").addSnapshotListener { snap, _ ->
            snap?.toObject(GlobalAdminConfig::class.java)?.let {
                adminConfig = it
                toolbar.title = it.appTitle
                noticeCard.visibility = if (it.showNoticeBanner) View.VISIBLE else View.GONE
                tvNotice.text = it.noticeBannerText
            }
        }
        db.collection("dynamic_apps").addSnapshotListener { snaps, _ ->
            val remoteApps = snaps?.toObjects(DynamicAppItem::class.java)?.filter { it.isEnabled }
            if (!remoteApps.isNullOrEmpty()) {
                for (r in remoteApps) {
                    if (phoneCatalog.none { it.id == r.id }) {
                        phoneCatalog.add(0, PhoneCatalogApp(r.id, r.name, r.url, "", r.showAdOnClick))
                    }
                }
            }
        }
        db.collection("dynamic_offers").addSnapshotListener { snaps, _ ->
            val remoteOffers = snaps?.toObjects(DynamicOfferItem::class.java)?.filter { it.isEnabled }
            if (!remoteOffers.isNullOrEmpty()) {
                offerList = remoteOffers
                if (currentTab == R.id.nav_offers) renderList()
            }
        }
    }

    private fun renderList() {
        if (currentTab == R.id.nav_apps) {
            recyclerView.adapter = CloneCardAdapter(
                items = clonedList.map { c ->
                    val count = clonedList.count { it.appId == c.appId }
                    CardData("${c.appName} #${c.cloneNumber}", "মোট ক্লোন: $count / ৫০ • কপিতে চাপলে নতুন হবে", "ওপেন", true, c)
                },
                onCardClick = { data -> showCloneActionMenu(data.payload as ClonedInstance) },
                onCopyClick = { data ->
                    val c = data.payload as ClonedInstance
                    createClonesForApp(c.appId, c.appName, c.url, c.showAd, 1)
                },
                onOpenClick = { data ->
                    val c = data.payload as ClonedInstance
                    launchCloneActivity(c.cloneId, "${c.appName} #${c.cloneNumber}", c.url, c.showAd)
                }
            )
        } else {
            recyclerView.adapter = CloneCardAdapter(
                items = offerList.map { CardData(it.title, it.description, it.buttonText, false, it) },
                onCardClick = { data ->
                    val offer = data.payload as DynamicOfferItem
                    startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(offer.actionUrl)))
                },
                onCopyClick = {},
                onOpenClick = { data ->
                    val offer = data.payload as DynamicOfferItem
                    startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(offer.actionUrl)))
                }
            )
        }
    }

    private fun launchCloneActivity(profileId: String, label: String, url: String, showAd: Boolean) {
        val intent = Intent(this, CloneWebActivity::class.java).apply {
            putExtra("PROFILE_ID", profileId)
            putExtra("PROFILE_LABEL", label)
            putExtra("TARGET_URL", url)
            putExtra("SHOW_AD", adminConfig.adsEnabled && adminConfig.showAdBeforeAppOpen && showAd)
            putExtra("ENABLE_COOKIE_TOOL", adminConfig.enableCookieTool)
            putExtra("ENABLE_2FA_TOOL", adminConfig.enable2FATool)
            putExtra("AD_UNIT_ID", adminConfig.admobInterstitialId)
        }
        startActivity(intent)
    }

    private fun show2faDialog() {
        val view = LayoutInflater.from(this).inflate(R.layout.dialog_totp, null)
        val etSecret = view.findViewById<EditText>(R.id.etSecretKey)
        val tvOtp = view.findViewById<TextView>(R.id.tvOtpResult)
        val btnGen = view.findViewById<Button>(R.id.btnGenerateOtp)
        val btnCopy = view.findViewById<Button>(R.id.btnCopyOtp)

        btnGen.setOnClickListener { tvOtp.text = TotpHelper.generateTOTP(etSecret.text.toString()) }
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

    data class CardData(val title: String, val subtitle: String, val openText: String, val showCopy: Boolean, val payload: Any)

    class CloneCardAdapter(
        private val items: List<CardData>,
        private val onCardClick: (CardData) -> Unit,
        private val onCopyClick: (CardData) -> Unit,
        private val onOpenClick: (CardData) -> Unit
    ) : RecyclerView.Adapter<CloneCardAdapter.VH>() {

        class VH(v: View) : RecyclerView.ViewHolder(v) {
            val badge: TextView = v.findViewById(R.id.tvIconBadge)
            val title: TextView = v.findViewById(R.id.tvTitle)
            val subtitle: TextView = v.findViewById(R.id.tvSubtitle)
            val btnCopy: Button = v.findViewById(R.id.btnCopyClone)
            val btnOpen: Button = v.findViewById(R.id.btnOpenClone)
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
            val v = LayoutInflater.from(parent.context).inflate(R.layout.item_app_card, parent, false)
            return VH(v)
        }

        override fun onBindViewHolder(holder: VH, position: Int) {
            val item = items[position]
            holder.badge.text = item.title.firstOrNull()?.uppercase() ?: "A"
            holder.title.text = item.title
            holder.subtitle.text = item.subtitle
            holder.btnOpen.text = item.openText
            holder.btnCopy.visibility = if (item.showCopy) View.VISIBLE else View.GONE

            holder.itemView.setOnClickListener { onCardClick(item) }
            holder.btnCopy.setOnClickListener { onCopyClick(item) }
            holder.btnOpen.setOnClickListener { onOpenClick(item) }
        }

        override fun getItemCount() = items.size
    }
}
