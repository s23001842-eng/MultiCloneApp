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
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.example.multiclone.models.DynamicAppItem
import com.example.multiclone.models.DynamicOfferItem
import com.example.multiclone.models.GlobalAdminConfig
import com.example.multiclone.utils.TotpHelper
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.bottomnavigation.BottomNavigationView
import com.google.android.material.card.MaterialCardView
import com.google.firebase.FirebaseApp
import com.google.firebase.firestore.FirebaseFirestore

class MainActivity : AppCompatActivity() {

    private var adminConfig = GlobalAdminConfig()
    private var appList = listOf(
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
    private var currentTab = R.id.nav_apps

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        toolbar = findViewById(R.id.toolbar)
        noticeCard = findViewById(R.id.noticeCard)
        tvNotice = findViewById(R.id.tvNotice)
        recyclerView = findViewById(R.id.recyclerView)
        bottomNav = findViewById(R.id.bottomNav)

        recyclerView.layoutManager = LinearLayoutManager(this)
        renderList()

        bottomNav.setOnItemSelectedListener { item ->
            when (item.itemId) {
                R.id.nav_apps, R.id.nav_offers -> {
                    currentTab = item.itemId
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

        // Firebase কনফিগার করা থাকলে রিয়েল-টাইম অ্যাডমিন কন্ট্রোল চালু হবে
        if (FirebaseApp.getApps(this).isNotEmpty()) {
            connectFirebaseAdmin()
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
                appList = remoteApps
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
            recyclerView.adapter = SimpleCardAdapter(
                items = appList.map { CardData(it.name, "একাধিক অ্যাকাউন্ট ক্লোন করুন", "ওপেন", it) }
            ) { data ->
                val app = data.payload as DynamicAppItem
                showProfileSelector(app)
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
        val profiles = arrayOf("অ্যাকাউন্ট ১ (Clone 1)", "অ্যাকাউন্ট ২ (Clone 2)", "অ্যাকাউন্ট ৩ (Clone 3)")
        AlertDialog.Builder(this)
            .setTitle("${app.name} - প্রোফাইল বেছে নিন")
            .setItems(profiles) { _, which ->
                val intent = Intent(this, CloneWebActivity::class.java).apply {
                    putExtra("PROFILE_ID", "${app.id}_slot_${which + 1}")
                    putExtra("PROFILE_LABEL", "${app.name} (${profiles[which]})")
                    putExtra("TARGET_URL", app.url)
                    putExtra("SHOW_AD", adminConfig.adsEnabled && adminConfig.showAdBeforeAppOpen && app.showAdOnClick)
                    putExtra("ENABLE_COOKIE_TOOL", adminConfig.enableCookieTool)
                    putExtra("ENABLE_2FA_TOOL", adminConfig.enable2FATool)
                    putExtra("AD_UNIT_ID", adminConfig.admobInterstitialId)
                }
                startActivity(intent)
            }
            .show()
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
