package com.example.multiclone

import android.app.Dialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.ImageButton
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.example.multiclone.models.DynamicAppItem
import com.example.multiclone.models.DynamicOfferItem
import com.example.multiclone.models.GlobalAdminConfig
import com.example.multiclone.utils.TotpHelper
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
        val colorHex: String,
        val showAd: Boolean = true
    )

    data class ClonedInstance(
        val cloneId: String,
        val appId: String,
        val appName: String,
        val url: String,
        val colorHex: String,
        val cloneNumber: Int,
        val showAd: Boolean
    )

    private var adminConfig = GlobalAdminConfig()

    private val phoneCatalog = mutableListOf(
        PhoneCatalogApp("fb", "Facebook", "https://m.facebook.com", "com.facebook.katana", "#1877F2"),
        PhoneCatalogApp("msg", "Messenger", "https://www.messenger.com", "com.facebook.orca", "#0084FF"),
        PhoneCatalogApp("ig", "Instagram", "https://www.instagram.com", "com.instagram.android", "#E1306C"),
        PhoneCatalogApp("wa", "WhatsApp", "https://web.whatsapp.com", "com.whatsapp", "#25D366"),
        PhoneCatalogApp("tg", "Telegram", "https://web.telegram.org", "org.telegram.messenger", "#0088CC"),
        PhoneCatalogApp("tt", "TikTok", "https://www.tiktok.com", "com.zhiliaoapp.musically", "#111827"),
        PhoneCatalogApp("yt", "YouTube", "https://m.youtube.com", "com.google.android.youtube", "#FF0000", false),
        PhoneCatalogApp("gm", "Gmail", "https://mail.google.com", "com.google.android.gm", "#EA4335", false),
        PhoneCatalogApp("x", "X", "https://x.com", "com.twitter.android", "#000000"),
        PhoneCatalogApp("sc", "Snapchat", "https://web.snapchat.com", "com.snapchat.android", "#EAB308"),
        PhoneCatalogApp("gpt", "ChatGPT", "https://chatgpt.com", "com.openai.chatgpt", "#10A37F"),
        PhoneCatalogApp("bn", "Binance", "https://www.binance.com", "com.binance.dev", "#F3BA2F"),
        PhoneCatalogApp("li", "LinkedIn", "https://www.linkedin.com", "com.linkedin.android", "#0A66C2"),
        PhoneCatalogApp("dc", "Discord", "https://discord.com/app", "com.discord", "#5865F2"),
        PhoneCatalogApp("rd", "Reddit", "https://www.reddit.com", "com.reddit.frontpage", "#FF4500"),
        PhoneCatalogApp("pt", "Pinterest", "https://www.pinterest.com", "com.pinterest", "#E60023")
    )

    private var clonedList = mutableListOf<ClonedInstance>()
    private var offerList = listOf(
        DynamicOfferItem("off1", "ভিআইপি অফার (ডেমো)", "অ্যাড ফ্রি ও প্রিমিয়াম ফিচার আনলক করুন।", "https://example.com", "দেখুন", true)
    )

    private lateinit var tvHeaderTitle: TextView
    private lateinit var noticeCard: View
    private lateinit var tvNotice: TextView
    private lateinit var recyclerView: RecyclerView
    private lateinit var fabAdd: View
    private var searchFilter: String = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        tvHeaderTitle = findViewById(R.id.tvHeaderTitle)
        noticeCard = findViewById(R.id.noticeCard)
        tvNotice = findViewById(R.id.tvNotice)
        recyclerView = findViewById(R.id.recyclerView)
        fabAdd = findViewById(R.id.fabAdd)

        recyclerView.layoutManager = GridLayoutManager(this, 4)
        loadSavedClones()
        renderClonesGrid()

        fabAdd.setOnClickListener { showAppPickerGridDialog() }
        findViewById<ImageButton>(R.id.btnTopSearch).setOnClickListener { showHomeSearchDialog() }
        findViewById<ImageButton>(R.id.btnTop2fa).setOnClickListener {
            if (adminConfig.enable2FATool) show2faDialog()
            else Toast.makeText(this, "অ্যাডমিন থেকে 2FA টুল বন্ধ আছে", Toast.LENGTH_SHORT).show()
        }
        findViewById<ImageButton>(R.id.btnTopOffers).setOnClickListener { showOffersDialog() }
        noticeCard.setOnClickListener { showOffersDialog() }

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

    private fun makeBadgeDrawable(colorHex: String): GradientDrawable {
        return GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = 26f
            try {
                setColor(Color.parseColor(colorHex))
            } catch (_: Exception) {
                setColor(Color.parseColor("#1A73E8"))
            }
        }
    }

    private fun loadSavedClones() {
        val prefs = getSharedPreferences("cloner_storage", Context.MODE_PRIVATE)
        val jsonStr = prefs.getString("clones_json", null)
        clonedList.clear()
        if (jsonStr == null) {
            clonedList.add(ClonedInstance("x_clone_1", "x", "X", "https://x.com", "#000000", 1, true))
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
                        colorHex = o.optString("colorHex", "#1A73E8"),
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
                put("colorHex", c.colorHex)
                put("cloneNumber", c.cloneNumber)
                put("showAd", c.showAd)
            })
        }
        getSharedPreferences("cloner_storage", Context.MODE_PRIVATE)
            .edit().putString("clones_json", arr.toString()).apply()
    }

    private fun createClonesForApp(appId: String, appName: String, url: String, colorHex: String, showAd: Boolean, countToAdd: Int) {
        var added = 0
        for (i in 1..countToAdd) {
            val usedNumbers = clonedList.filter { it.appId == appId }.map { it.cloneNumber }.toSet()
            val nextNum = (1..MAX_CLONES_PER_APP).firstOrNull { it !in usedNumbers }
            if (nextNum == null) {
                Toast.makeText(this, "$appName সর্বোচ্চ ৫০টি ক্লোন লিমিট পূর্ণ হয়েছে!", Toast.LENGTH_LONG).show()
                break
            }
            clonedList.add(
                ClonedInstance(
                    cloneId = "${appId}_clone_${nextNum}",
                    appId = appId,
                    appName = appName,
                    url = url,
                    colorHex = colorHex,
                    cloneNumber = nextNum,
                    showAd = showAd
                )
            )
            added++
        }
        if (added > 0) {
            saveClones()
            renderClonesGrid()
            val totalNow = clonedList.count { it.appId == appId }
            Toast.makeText(this, "$appName-এর $added টি ক্লোন হয়েছে! ($totalNow/৫০)", Toast.LENGTH_SHORT).show()
        }
    }

    private fun renderClonesGrid() {
        val filtered = if (searchFilter.isBlank()) clonedList
        else clonedList.filter { it.appName.contains(searchFilter, ignoreCase = true) }

        recyclerView.adapter = HomeGridAdapter(filtered) { clone ->
            showCloneActionMenu(clone)
        }
    }

    private fun showCloneActionMenu(clone: ClonedInstance) {
        val total = clonedList.count { it.appId == clone.appId }
        val options = arrayOf(
            "🚀 ওপেন করুন",
            "📋 কপি করুন (সাথে সাথে আরেকটি ক্লোন • $total/৫০)",
            "📱 ফোনের হোম স্ক্রিনে নিন",
            "🗑️ ডিলিট করুন"
        )
        AlertDialog.Builder(this)
            .setTitle("${clone.appName} #${clone.cloneNumber}")
            .setItems(options) { _, which ->
                when (which) {
                    0 -> launchCloneActivity(clone.cloneId, "${clone.appName} #${clone.cloneNumber}", clone.url, clone.showAd)
                    1 -> createClonesForApp(clone.appId, clone.appName, clone.url, clone.colorHex, clone.showAd, 1)
                    2 -> pinShortcutToHomeScreen(clone.cloneId, "${clone.appName} #${clone.cloneNumber}", clone.url, clone.showAd)
                    3 -> {
                        clonedList.remove(clone)
                        saveClones()
                        renderClonesGrid()
                        Toast.makeText(this, "${clone.appName} #${clone.cloneNumber} ডিলিট হয়েছে", Toast.LENGTH_SHORT).show()
                    }
                }
            }
            .show()
    }

    // স্ক্রিনশট ২-এর মতো ৪-কলামের গ্রিড অ্যাপ পিকার + সার্চ বার
    private fun showAppPickerGridDialog() {
        val dialog = Dialog(this, com.google.android.material.R.style.Theme_Material3_DayNight_NoActionBar)
        val view = LayoutInflater.from(this).inflate(R.layout.dialog_app_picker, null)
        dialog.setContentView(view)

        val btnBack = view.findViewById<ImageButton>(R.id.btnPickerBack)
        val etSearch = view.findViewById<EditText>(R.id.etSearchApps)
        val rvGrid = view.findViewById<RecyclerView>(R.id.rvPickerGrid)

        btnBack.setOnClickListener { dialog.dismiss() }
        rvGrid.layoutManager = GridLayoutManager(this, 4)

        val customEntry = PhoneCatalogApp("custom_btn", "+ কাস্টম", "", "", "#0D689F", true)
        val sortedBase = phoneCatalog.sortedByDescending { isAppInstalled(it.packageName) } + customEntry

        fun updatePicker(query: String) {
            val filtered = if (query.isBlank()) sortedBase
            else sortedBase.filter { it.name.contains(query, ignoreCase = true) || it.id == "custom_btn" }

            rvGrid.adapter = PickerGridAdapter(filtered) { selected ->
                if (selected.id == "custom_btn") {
                    showAddCustomAppDialog { dialog.dismiss() }
                } else {
                    showCloneCountDialog(selected) { dialog.dismiss() }
                }
            }
        }

        updatePicker("")
        etSearch.addTextChangedListener(object : TextWatcher {
            override fun afterTextChanged(s: Editable?) = updatePicker(s?.toString() ?: "")
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
        })

        dialog.show()
    }

    private fun showCloneCountDialog(app: PhoneCatalogApp, onDone: () -> Unit) {
        val currentCount = clonedList.count { it.appId == app.id }
        val remaining = MAX_CLONES_PER_APP - currentCount
        if (remaining <= 0) {
            Toast.makeText(this, "${app.name} সর্বোচ্চ ৫০টি ক্লোন পূর্ণ হয়েছে!", Toast.LENGTH_LONG).show()
            return
        }

        val options = arrayOf(
            "১টি ক্লোন করুন",
            "২টি ক্লোন করুন",
            "৫টি ক্লোন করুন",
            "১০টি ক্লোন করুন",
            "ইচ্ছামতো সংখ্যা লিখুন (বাকি: $remaining টি)"
        )
        AlertDialog.Builder(this)
            .setTitle("${app.name} ক্লোন ($currentCount/৫০)")
            .setItems(options) { _, which ->
                when (which) {
                    0 -> { createClonesForApp(app.id, app.name, app.url, app.colorHex, app.showAd, 1); onDone() }
                    1 -> { createClonesForApp(app.id, app.name, app.url, app.colorHex, app.showAd, 2); onDone() }
                    2 -> { createClonesForApp(app.id, app.name, app.url, app.colorHex, app.showAd, 5); onDone() }
                    3 -> { createClonesForApp(app.id, app.name, app.url, app.colorHex, app.showAd, 10); onDone() }
                    4 -> askCustomCloneNumber(app, remaining, onDone)
                }
            }
            .show()
    }

    private fun askCustomCloneNumber(app: PhoneCatalogApp, remaining: Int, onDone: () -> Unit) {
        val et = EditText(this).apply {
            inputType = InputType.TYPE_CLASS_NUMBER
            hint = "১ থেকে $remaining এর মধ্যে লিখুন"
        }
        AlertDialog.Builder(this)
            .setTitle("${app.name} - কয়টি ক্লোন?")
            .setView(et)
            .setPositiveButton("ক্লোন করুন") { _, _ ->
                val num = et.text.toString().toIntOrNull() ?: 0
                if (num in 1..remaining) {
                    createClonesForApp(app.id, app.name, app.url, app.colorHex, app.showAd, num)
                    onDone()
                } else {
                    Toast.makeText(this, "সর্বোচ্চ $remaining টি পর্যন্ত সংখ্যা দিন!", Toast.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton("বাতিল", null)
            .show()
    }

    private fun showAddCustomAppDialog(onDone: () -> Unit) {
        val view = LayoutInflater.from(this).inflate(R.layout.dialog_add_app, null)
        val etName = view.findViewById<EditText>(R.id.etCustomName)
        val etUrl = view.findViewById<EditText>(R.id.etCustomUrl)

        view.findViewById<Button>(R.id.btnPresetTikTok).setOnClickListener {
            etName.setText("TikTok")
            etUrl.setText("https://www.tiktok.com")
        }
        view.findViewById<Button>(R.id.btnPresetX).setOnClickListener {
            etName.setText("X")
            etUrl.setText("https://x.com")
        }
        view.findViewById<Button>(R.id.btnPresetWA).setOnClickListener {
            etName.setText("YouTube")
            etUrl.setText("https://m.youtube.com")
        }

        AlertDialog.Builder(this)
            .setView(view)
            .setPositiveButton("ক্লোন করুন") { _, _ ->
                val name = etName.text.toString().trim()
                val rawUrl = etUrl.text.toString().trim()
                if (name.isNotEmpty() && rawUrl.isNotEmpty()) {
                    val cleanUrl = if (rawUrl.startsWith("http")) rawUrl else "https://$rawUrl"
                    val customId = "custom_${name.lowercase().replace(" ", "_")}"
                    createClonesForApp(customId, name, cleanUrl, "#0D689F", true, 1)
                    onDone()
                } else {
                    Toast.makeText(this, "নাম এবং লিংক লিখুন", Toast.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton("বাতিল", null)
            .show()
    }

    private fun showHomeSearchDialog() {
        val et = EditText(this).apply {
            setText(searchFilter)
            hint = "ক্লোন করা অ্যাপের নাম লিখুন (খালি রাখলে সব দেখাবে)"
        }
        AlertDialog.Builder(this)
            .setTitle("অ্যাপ খুঁজুন")
            .setView(et)
            .setPositiveButton("খুঁজুন") { _, _ ->
                searchFilter = et.text.toString().trim()
                renderClonesGrid()
            }
            .setNeutralButton("সব দেখুন") { _, _ ->
                searchFilter = ""
                renderClonesGrid()
            }
            .show()
    }

    private fun showOffersDialog() {
        if (offerList.isEmpty()) {
            Toast.makeText(this, "বর্তমানে কোনো অফার নেই", Toast.LENGTH_SHORT).show()
            return
        }
        val titles = offerList.map { "${it.title} — ${it.description}" }.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle("অ্যাডমিন অফারসমূহ")
            .setItems(titles) { _, idx ->
                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(offerList[idx].actionUrl)))
            }
            .setPositiveButton("বন্ধ করুন", null)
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
                tvHeaderTitle.text = it.appTitle
                noticeCard.visibility = if (it.showNoticeBanner) View.VISIBLE else View.GONE
                tvNotice.text = it.noticeBannerText
            }
        }
        db.collection("dynamic_apps").addSnapshotListener { snaps, _ ->
            val remoteApps = snaps?.toObjects(DynamicAppItem::class.java)?.filter { it.isEnabled }
            if (!remoteApps.isNullOrEmpty()) {
                for (r in remoteApps) {
                    if (phoneCatalog.none { it.id == r.id }) {
                        phoneCatalog.add(0, PhoneCatalogApp(r.id, r.name, r.url, "", "#0D689F", r.showAdOnClick))
                    }
                }
            }
        }
        db.collection("dynamic_offers").addSnapshotListener { snaps, _ ->
            val remoteOffers = snaps?.toObjects(DynamicOfferItem::class.java)?.filter { it.isEnabled }
            if (!remoteOffers.isNullOrEmpty()) {
                offerList = remoteOffers
            }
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

    inner class HomeGridAdapter(
        private val items: List<ClonedInstance>,
        private val onClick: (ClonedInstance) -> Unit
    ) : RecyclerView.Adapter<HomeGridAdapter.VH>() {

        inner class VH(v: View) : RecyclerView.ViewHolder(v) {
            val num: TextView = v.findViewById(R.id.tvCloneNum)
            val badge: TextView = v.findViewById(R.id.tvGridBadge)
            val name: TextView = v.findViewById(R.id.tvGridName)
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
            val v = LayoutInflater.from(parent.context).inflate(R.layout.item_grid_clone, parent, false)
            return VH(v)
        }

        override fun onBindViewHolder(holder: VH, position: Int) {
            val item = items[position]
            holder.num.text = "#${item.cloneNumber}"
            holder.badge.text = item.appName.firstOrNull()?.uppercase() ?: "A"
            holder.badge.background = makeBadgeDrawable(item.colorHex)
            holder.name.text = item.appName
            holder.itemView.setOnClickListener { onClick(item) }
        }

        override fun getItemCount() = items.size
    }

    inner class PickerGridAdapter(
        private val items: List<PhoneCatalogApp>,
        private val onClick: (PhoneCatalogApp) -> Unit
    ) : RecyclerView.Adapter<PickerGridAdapter.VH>() {

        inner class VH(v: View) : RecyclerView.ViewHolder(v) {
            val count: TextView = v.findViewById(R.id.tvPickerCount)
            val badge: TextView = v.findViewById(R.id.tvPickerBadge)
            val name: TextView = v.findViewById(R.id.tvPickerName)
            val status: TextView = v.findViewById(R.id.tvPickerStatus)
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
            val v = LayoutInflater.from(parent.context).inflate(R.layout.item_grid_picker, parent, false)
            return VH(v)
        }

        override fun onBindViewHolder(holder: VH, position: Int) {
            val app = items[position]
            if (app.id == "custom_btn") {
                holder.count.text = ""
                holder.badge.text = "+"
                holder.badge.background = makeBadgeDrawable("#0D689F")
                holder.name.text = "কাস্টম"
                holder.status.text = "যেকোনো লিংক"
            } else {
                val cnt = clonedList.count { it.appId == app.id }
                holder.count.text = "$cnt/50"
                holder.badge.text = app.name.firstOrNull()?.uppercase() ?: "A"
                holder.badge.background = makeBadgeDrawable(app.colorHex)
                holder.name.text = app.name
                val installed = isAppInstalled(app.packageName)
                holder.status.visibility = if (installed) View.VISIBLE else View.INVISIBLE
            }
            holder.itemView.setOnClickListener { onClick(app) }
        }

        override fun getItemCount() = items.size
    }
}
