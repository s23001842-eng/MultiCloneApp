package com.example.multiclone

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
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

    private var adminConfig = GlobalAdminConfig()
    private var defaultApps = listOf(
        DynamicAppItem("fb", "Facebook", "https://m.facebook.com", true, true, 1),
        DynamicAppItem("ig", "Instagram", "https://www.instagram.com", true, true, 2),
        DynamicAppItem("gm", "Gmail", "https://mail.google.com", true, false, 3),
        DynamicAppItem("tg", "Telegram Web", "https://web.telegram.org", true, true, 4)
    )
    private var offerList = listOf(
        DynamicOfferItem("off1", "ভিআইপি অফার (ডেমো)", "অ্যাড ফ্রি ও আনলিমিটেড ক্লোন স্লট আনলক করুন।", "https://example.com", "দেখুন", true)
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
        renderList()

        fabAdd.setOnClickListener { showPlusMenu() }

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

        // ফোনের হোম স্ক্রিনের শর্টকাট থেকে ওপেন হলে সরাসরি ক্লোন প্রোফাইল চালু করা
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

    private fun getCombinedApps(): List<DynamicAppItem> {
        return defaultApps + loadCustomApps()
    }

    private fun loadCustomApps(): List<DynamicAppItem> {
        val prefs = getSharedPreferences("custom_apps_prefs", Context.MODE_PRIVATE)
        val jsonStr = prefs.getString("apps_json", "[]") ?: "[]"
        val list = mutableListOf<DynamicAppItem>()
        try {
            val arr = JSONArray(jsonStr)
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                list.add(
                    DynamicAppItem(
                        id = obj.getString("id"),
                        name = obj.getString("name"),
                        url = obj.getString("url"),
                        isEnabled = true,
                        showAdOnClick = true,
                        order = 100L + i
                    )
                )
            }
        } catch (_: Exception) {}
        return list
    }

    private fun saveCustomApp(name: String, url: String) {
        val cleanUrl = if (url.startsWith("http")) url else "https://$url"
        val prefs = getSharedPreferences("custom_apps_prefs", Context.MODE_PRIVATE)
        val arr = JSONArray(prefs.getString("apps_json", "[]") ?: "[]")
        val obj = JSONObject().apply {
            put("id", "custom_${System.currentTimeMillis()}")
            put("name", name)
            put("url", cleanUrl)
        }
        arr.put(obj)
        prefs.edit().putString("apps_json", arr.toString()).apply()
        renderList()
    }

    private fun showPlusMenu() {
        val options = arrayOf(
            "➕ নতুন অ্যাপ / ওয়েবসাইট যোগ করুন",
            "📱 যেকোনো অ্যাপ ফোনের স্ক্রিনে নিন (Shortcut)"
        )
        AlertDialog.Builder(this)
            .setTitle("প্লাস মেনু")
            .setItems(options) { _, which ->
                if (which == 0) showAddCustomAppDialog()
                else showShortcutAppPicker()
            }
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
            .setPositiveButton("যোগ করুন") { _, _ ->
                val name = etName.text.toString().trim()
                val url = etUrl.text.toString().trim()
                if (name.isNotEmpty() && url.isNotEmpty()) {
                    saveCustomApp(name, url)
                    Toast.makeText(this, "$name লিস্টে যোগ হয়েছে!", Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(this, "নাম এবং লিংক লিখুন", Toast.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton("বাতিল", null)
            .show()
    }

    private fun showShortcutAppPicker() {
        val apps = getCombinedApps()
        val names = apps.map { it.name }.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle("কোন অ্যাপটি ফোনের স্ক্রিনে নিবেন?")
            .setItems(names) { _, idx ->
                val selectedApp = apps[idx]
                val slots = arrayOf("অ্যাকাউন্ট ১", "অ্যাকাউন্ট ২", "অ্যাকাউন্ট ৩")
                AlertDialog.Builder(this)
                    .setTitle("${selectedApp.name} - কোন প্রোফাইল?")
                    .setItems(slots) { _, slotIdx ->
                        pinShortcutToHomeScreen(
                            profileId = "${selectedApp.id}_slot_${slotIdx + 1}",
                            label = "${selectedApp.name} (${slotIdx + 1})",
                            url = selectedApp.url,
                            showAd = selectedApp.showAdOnClick
                        )
                    }
                    .show()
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
            Toast.makeText(this, "ফোনের হোম স্ক্রিনে '$label' শর্টকাট পাঠানো হয়েছে!", Toast.LENGTH_LONG).show()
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
            val remoteApps = snaps?.toObjects(DynamicAppItem::class.java)
                ?.filter { it.isEnabled }?.sortedBy { it.order }
            if (!remoteApps.isNullOrEmpty()) {
                defaultApps = remoteApps
                if (currentTab == R.id.nav_apps) renderList()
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
            val allApps = getCombinedApps()
            recyclerView.adapter = SimpleCardAdapter(
                items = allApps.map { CardData(it.name, "একাধিক অ্যাকাউন্ট ক্লোন করুন", "ওপেন", it) }
            ) { data ->
                showProfileSelector(data.payload as DynamicAppItem)
            }
        } else {
            recyclerView.adapter = SimpleCardAdapter(
                items = offerList.map { CardData(it.title, it.description, it.buttonText, it) }
            ) { data ->
                val offer = data.payload as DynamicOfferItem
                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(offer.actionUrl)))
            }
        }
    }

    private fun showProfileSelector(app: DynamicAppItem) {
        val options = arrayOf(
            "অ্যাকাউন্ট ১ (Clone 1)",
            "অ্যাকাউন্ট ২ (Clone 2)",
            "অ্যাকাউন্ট ৩ (Clone 3)",
            "📱 ফোনের স্ক্রিনে শর্টকাট নিন (Home Screen)"
        )
        AlertDialog.Builder(this)
            .setTitle("${app.name} - প্রোফাইল বেছে নিন")
            .setItems(options) { _, which ->
                if (which < 3) {
                    launchCloneActivity(
                        profileId = "${app.id}_slot_${which + 1}",
                        label = "${app.name} (${options[which]})",
                        url = app.url,
                        showAd = app.showAdOnClick
                    )
                } else {
                    val slots = arrayOf("অ্যাকাউন্ট ১", "অ্যাকাউন্ট ২", "অ্যাকাউন্ট ৩")
                    AlertDialog.Builder(this)
                        .setTitle("কোন প্রোফাইল ফোনের স্ক্রিনে নিবেন?")
                        .setItems(slots) { _, slotIdx ->
                            pinShortcutToHomeScreen(
                                profileId = "${app.id}_slot_${slotIdx + 1}",
                                label = "${app.name} (${slotIdx + 1})",
                                url = app.url,
                                showAd = app.showAdOnClick
                            )
                        }
                        .show()
                }
            }
            .show()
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

    data class CardData(val title: String, val subtitle: String, val btnText: String, val payload: Any)

    class SimpleCardAdapter(
        private val items: List<CardData>,
        private val onClick: (CardData) -> Unit
    ) : RecyclerView.Adapter<SimpleCardAdapter.VH>() {

        class VH(v: View) : RecyclerView.ViewHolder(v) {
            val badge: TextView = v.findViewById(R.id.tvIconBadge)
            val title: TextView = v.findViewById(R.id.tvTitle)
            val subtitle: TextView = v.findViewById(R.id.tvSubtitle)
            val btn: Button = v.findViewById(R.id.btnAction)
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
            holder.btn.text = item.btnText
            holder.btn.setOnClickListener { onClick(item) }
            holder.itemView.setOnClickListener { onClick(item) }
        }

        override fun getItemCount() = items.size
    }
}
