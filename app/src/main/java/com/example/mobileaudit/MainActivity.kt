package com.example.mobileaudit

import android.Manifest
import android.app.Dialog
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.MediaStore
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.GridLayout
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView
import com.google.android.material.checkbox.MaterialCheckBox
import com.google.android.material.progressindicator.LinearProgressIndicator
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.*

class MainActivity : AppCompatActivity() {

    private lateinit var rootLayout: View
    private lateinit var tvOfflineBadge: TextView
    private lateinit var btnTheme: ImageButton
    private lateinit var btnLang: TextView
    private lateinit var btnAbout: TextView
    private lateinit var tvAppTitle: TextView
    private lateinit var tvAppSubtitle: TextView
    private lateinit var tvSelectedBadge: TextView
    private lateinit var tvSectionTitle: TextView
    private lateinit var btnToggleAll: TextView
    private lateinit var tvTapHint: TextView
    private lateinit var gridTiles: GridLayout
    private lateinit var cardStatus: MaterialCardView
    private lateinit var tvStatus: TextView
    private lateinit var progressBar: LinearProgressIndicator
    private lateinit var btnGeneratePdf: MaterialButton
    private lateinit var btnRefresh: MaterialButton
    private lateinit var btnSharePdf: MaterialButton

    private lateinit var classifier: RedAlertClassifier
    private lateinit var loader: AuditDataLoader

    private val prefs by lazy { getSharedPreferences("mobile_audit_prefs", Context.MODE_PRIVATE) }
    private var isUrdu = false
    private var isDark = false
    private var lastPdfUri: Uri? = null

    private val selectedTypes = LinkedHashSet(RecordType.values().toList())
    private val tileViews = EnumMap<RecordType, TileHolder>(RecordType::class.java)
    private var cachedCounts = EnumMap<RecordType, String>(RecordType::class.java)

    private var pendingAction: PendingAction? = null

    private enum class PendingAction {
        SCAN_ALL,
        GENERATE_PDF,
        OPEN_DETAIL_CONTACTS,
        OPEN_DETAIL_CALLS,
        OPEN_DETAIL_CDR,
        OPEN_DETAIL_SMS,
        OPEN_DETAIL_IMAGES,
        OPEN_DETAIL_VIDEOS,
        OPEN_DETAIL_SCREENSHOTS,
        OPEN_DETAIL_ACCOUNTS,
        OPEN_DETAIL_SIM,
        OPEN_DETAIL_CELL,
        OPEN_DETAIL_LOCATION,
        OPEN_DETAIL_MEMORY,
        OPEN_DETAIL_RED_ALERT
    }

    private companion object {
        const val REQ_PERMS = 401
        const val KEY_URDU = "lang_urdu"
        const val KEY_DARK = "theme_dark"
    }

    private data class TileHolder(
        val card: MaterialCardView,
        val iconBg: FrameLayout,
        val icon: ImageView,
        val title: TextView,
        val count: TextView,
        val desc: TextView,
        val check: MaterialCheckBox
    )

    private fun strings(): UiStrings = if (isUrdu) AppStrings.UR else AppStrings.EN

    override fun onCreate(savedInstanceState: Bundle?) {
        isDark = prefs.getBoolean(KEY_DARK, false)
        AppCompatDelegate.setDefaultNightMode(
            if (isDark) AppCompatDelegate.MODE_NIGHT_YES else AppCompatDelegate.MODE_NIGHT_NO
        )
        super.onCreate(savedInstanceState)
        isUrdu = prefs.getBoolean(KEY_URDU, false)

        setContentView(R.layout.activity_main)
        classifier = RedAlertClassifier(this)
        loader = AuditDataLoader(this, classifier)

        bindViews()
        buildCompactGrid()
        setupActions()
        applyLanguageAndTheme()
        refreshCountsAsync()
    }

    private fun bindViews() {
        rootLayout = findViewById(R.id.rootLayout)
        tvOfflineBadge = findViewById(R.id.tvOfflineBadge)
        btnTheme = findViewById(R.id.btnTheme)
        btnLang = findViewById(R.id.btnLang)
        btnAbout = findViewById(R.id.btnAbout)
        tvAppTitle = findViewById(R.id.tvAppTitle)
        tvAppSubtitle = findViewById(R.id.tvAppSubtitle)
        tvSelectedBadge = findViewById(R.id.tvSelectedBadge)
        tvSectionTitle = findViewById(R.id.tvSectionTitle)
        btnToggleAll = findViewById(R.id.btnToggleAll)
        tvTapHint = findViewById(R.id.tvTapHint)
        gridTiles = findViewById(R.id.gridTiles)
        cardStatus = findViewById(R.id.cardStatus)
        tvStatus = findViewById(R.id.tvStatus)
        progressBar = findViewById(R.id.progressBar)
        btnGeneratePdf = findViewById(R.id.btnGeneratePdf)
        btnRefresh = findViewById(R.id.btnRefresh)
        btnSharePdf = findViewById(R.id.btnSharePdf)
    }

    private fun buildCompactGrid() {
        gridTiles.removeAllViews()
        tileViews.clear()
        val inflater = LayoutInflater.from(this)
        val density = resources.displayMetrics.density
        val marginPx = (2.5f * density).toInt()

        RecordType.values().forEachIndexed { index, type ->
            val v = inflater.inflate(R.layout.item_audit_tile, gridTiles, false)
            val card = v.findViewById<MaterialCardView>(R.id.tileCard)
            val iconBg = v.findViewById<FrameLayout>(R.id.tileIconBg)
            val icon = v.findViewById<ImageView>(R.id.tileIcon)
            val title = v.findViewById<TextView>(R.id.tileTitle)
            val count = v.findViewById<TextView>(R.id.tileCount)
            val desc = v.findViewById<TextView>(R.id.tileDesc)
            val check = v.findViewById<MaterialCheckBox>(R.id.tileCheck)

            val accent = ContextCompat.getColor(this, type.accentColorRes)
            val accentBg = ContextCompat.getColor(this, type.accentBgRes)

            icon.setImageResource(type.iconRes)
            icon.imageTintList = ColorStateList.valueOf(accent)
            iconBg.backgroundTintList = ColorStateList.valueOf(accentBg)
            count.setTextColor(accent)
            check.buttonTintList = ColorStateList.valueOf(accent)

            val params = GridLayout.LayoutParams(
                GridLayout.spec(index / 3),
                GridLayout.spec(index % 3, 1f)
            ).apply {
                width = 0
                height = ViewGroup.LayoutParams.WRAP_CONTENT
                setMargins(marginPx, marginPx, marginPx, marginPx)
            }
            card.layoutParams = params

            card.setOnClickListener { onTileTapped(type) }
            check.setOnClickListener {
                if (check.isChecked) selectedTypes.add(type) else selectedTypes.remove(type)
                styleTile(type)
                updateSelectionSummary()
            }

            tileViews[type] = TileHolder(card, iconBg, icon, title, count, desc, check)
            gridTiles.addView(card)
        }
    }

    private fun setupActions() {
        btnTheme.setOnClickListener {
            isDark = !isDark
            prefs.edit().putBoolean(KEY_DARK, isDark).apply()
            AppCompatDelegate.setDefaultNightMode(
                if (isDark) AppCompatDelegate.MODE_NIGHT_YES else AppCompatDelegate.MODE_NIGHT_NO
            )
        }

        btnLang.setOnClickListener {
            isUrdu = !isUrdu
            prefs.edit().putBoolean(KEY_URDU, isUrdu).apply()
            applyLanguageAndTheme()
            refreshCountsAsync()
        }

        btnAbout.setOnClickListener { showAboutDialog() }

        btnToggleAll.setOnClickListener {
            val total = RecordType.values().size
            if (selectedTypes.size == total) {
                selectedTypes.clear()
            } else {
                selectedTypes.addAll(RecordType.values())
            }
            RecordType.values().forEach { styleTile(it) }
            updateSelectionSummary()
        }

        btnRefresh.setOnClickListener {
            val perms = getAllScanPermissions()
            if (requestMissingPermissions(perms, PendingAction.SCAN_ALL)) {
                refreshCountsAsync()
            }
        }

        btnGeneratePdf.setOnClickListener {
            if (selectedTypes.isEmpty()) {
                Toast.makeText(this, strings().selectAtLeastOne, Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            val perms = getPermissionsForTypes(selectedTypes)
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
                perms.add(Manifest.permission.WRITE_EXTERNAL_STORAGE)
            }
            if (requestMissingPermissions(perms, PendingAction.GENERATE_PDF)) {
                generatePdfReport()
            }
        }

        btnSharePdf.setOnClickListener {
            val uri = lastPdfUri ?: return@setOnClickListener
            try {
                val intent = Intent(Intent.ACTION_SEND).apply {
                    type = "application/pdf"
                    putExtra(Intent.EXTRA_STREAM, uri)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                startActivity(Intent.createChooser(intent, strings().share))
            } catch (_: Exception) {
                Toast.makeText(this, strings().noShareApp, Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun applyLanguageAndTheme() {
        val s = strings()
        rootLayout.layoutDirection = if (s.isUrdu) View.LAYOUT_DIRECTION_RTL else View.LAYOUT_DIRECTION_LTR
        btnTheme.setImageResource(if (isDark) R.drawable.ic_sun else R.drawable.ic_moon)

        tvOfflineBadge.text = s.offlineSecure
        btnLang.text = s.langToggle
        btnAbout.text = s.about
        tvAppTitle.text = s.appTitle
        tvAppSubtitle.text = s.appSubtitle
        tvSectionTitle.text = s.selectRecordsTitle
        tvTapHint.text = s.tapHint
        btnRefresh.text = s.scan
        btnSharePdf.text = s.share
        tvStatus.text = s.ready

        RecordType.values().forEach { type ->
            val h = tileViews[type] ?: return@forEach
            h.title.text = s.titleFor(type)
            h.desc.text = s.shortDescFor(type)
            h.count.text = cachedCounts[type] ?: "—"
            styleTile(type)
        }
        updateSelectionSummary()
    }

    private fun styleTile(type: RecordType) {
        val h = tileViews[type] ?: return
        val selected = selectedTypes.contains(type)
        val density = resources.displayMetrics.density
        h.check.isChecked = selected
        if (selected) {
            h.card.setCardBackgroundColor(ContextCompat.getColor(this, R.color.card_selected_bg))
            h.card.strokeColor = ContextCompat.getColor(this, type.accentColorRes)
            h.card.strokeWidth = (1.25f * density).toInt()
        } else {
            h.card.setCardBackgroundColor(ContextCompat.getColor(this, R.color.card_surface))
            h.card.strokeColor = ContextCompat.getColor(this, R.color.card_stroke)
            h.card.strokeWidth = (1f * density).toInt()
        }
    }

    private fun updateSelectionSummary() {
        val s = strings()
        val count = selectedTypes.size
        val total = RecordType.values().size
        tvSelectedBadge.text = s.selectedFmt(count, total)
        btnToggleAll.text = if (count == total) s.removeAll else s.selectAll
        btnGeneratePdf.text = s.makePdfFmt(count)
        btnGeneratePdf.isEnabled = count > 0
        btnGeneratePdf.alpha = if (count > 0) 1f else 0.5f
    }

    private fun onTileTapped(type: RecordType) {
        val perms = getPermissionsForTypes(listOf(type))
        val action = when (type) {
            RecordType.CONTACTS -> PendingAction.OPEN_DETAIL_CONTACTS
            RecordType.CALL_LOGS -> PendingAction.OPEN_DETAIL_CALLS
            RecordType.CALL_ANALYSIS -> PendingAction.OPEN_DETAIL_CDR
            RecordType.SMS -> PendingAction.OPEN_DETAIL_SMS
            RecordType.IMAGES -> PendingAction.OPEN_DETAIL_IMAGES
            RecordType.VIDEOS -> PendingAction.OPEN_DETAIL_VIDEOS
            RecordType.SCREENSHOTS -> PendingAction.OPEN_DETAIL_SCREENSHOTS
            RecordType.ACCOUNTS -> PendingAction.OPEN_DETAIL_ACCOUNTS
            RecordType.SIM -> PendingAction.OPEN_DETAIL_SIM
            RecordType.CELL_ID -> PendingAction.OPEN_DETAIL_CELL
            RecordType.LOCATION_MAP -> PendingAction.OPEN_DETAIL_LOCATION
            RecordType.MEMORY_DELETED -> PendingAction.OPEN_DETAIL_MEMORY
            RecordType.RED_ALERT -> PendingAction.OPEN_DETAIL_RED_ALERT
            else -> null
        }
        if (action == null || requestMissingPermissions(perms, action)) {
            showDetailDialog(type)
        }
    }

    private fun getAllScanPermissions(): MutableList<String> {
        return getPermissionsForTypes(RecordType.values().toList())
    }

    private fun getPermissionsForTypes(types: Collection<RecordType>): MutableList<String> {
        val set = LinkedHashSet<String>()
        types.forEach { t ->
            when (t) {
                RecordType.CONTACTS -> set.add(Manifest.permission.READ_CONTACTS)
                RecordType.CALL_LOGS, RecordType.CALL_ANALYSIS -> set.add(Manifest.permission.READ_CALL_LOG)
                RecordType.SMS -> set.add(Manifest.permission.READ_SMS)
                RecordType.IMAGES, RecordType.SCREENSHOTS, RecordType.RED_ALERT -> {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        set.add(Manifest.permission.READ_MEDIA_IMAGES)
                    } else {
                        set.add(Manifest.permission.READ_EXTERNAL_STORAGE)
                    }
                }
                RecordType.VIDEOS -> {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        set.add(Manifest.permission.READ_MEDIA_VIDEO)
                    } else {
                        set.add(Manifest.permission.READ_EXTERNAL_STORAGE)
                    }
                }
                RecordType.MEMORY_DELETED -> {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        set.add(Manifest.permission.READ_MEDIA_IMAGES)
                        set.add(Manifest.permission.READ_MEDIA_VIDEO)
                    } else {
                        set.add(Manifest.permission.READ_EXTERNAL_STORAGE)
                    }
                }
                RecordType.ACCOUNTS -> {
                    set.add(Manifest.permission.GET_ACCOUNTS)
                    set.add(Manifest.permission.READ_CONTACTS)
                }
                RecordType.SIM -> set.add(Manifest.permission.READ_PHONE_STATE)
                RecordType.CELL_ID -> {
                    set.add(Manifest.permission.READ_PHONE_STATE)
                    set.add(Manifest.permission.ACCESS_FINE_LOCATION)
                }
                RecordType.LOCATION_MAP -> {
                    set.add(Manifest.permission.ACCESS_FINE_LOCATION)
                    set.add(Manifest.permission.ACCESS_COARSE_LOCATION)
                }
                RecordType.APPS, RecordType.DEVICE -> Unit
            }
        }
        return set.toMutableList()
    }

    private fun requestMissingPermissions(perms: List<String>, action: PendingAction): Boolean {
        val missing = perms.filter {
            ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED
        }
        if (missing.isEmpty()) return true
        pendingAction = action
        ActivityCompat.requestPermissions(this, missing.toTypedArray(), REQ_PERMS)
        return false
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode != REQ_PERMS) return
        val act = pendingAction
        pendingAction = null

        val anyGranted = grantResults.any { it == PackageManager.PERMISSION_GRANTED }
        if (!anyGranted && grantResults.isNotEmpty()) {
            Toast.makeText(this, strings().permRequired, Toast.LENGTH_SHORT).show()
        }
        refreshCountsAsync()
        when (act) {
            PendingAction.SCAN_ALL -> Unit
            PendingAction.GENERATE_PDF -> generatePdfReport()
            PendingAction.OPEN_DETAIL_CONTACTS -> showDetailDialog(RecordType.CONTACTS)
            PendingAction.OPEN_DETAIL_CALLS -> showDetailDialog(RecordType.CALL_LOGS)
            PendingAction.OPEN_DETAIL_CDR -> showDetailDialog(RecordType.CALL_ANALYSIS)
            PendingAction.OPEN_DETAIL_SMS -> showDetailDialog(RecordType.SMS)
            PendingAction.OPEN_DETAIL_IMAGES -> showDetailDialog(RecordType.IMAGES)
            PendingAction.OPEN_DETAIL_VIDEOS -> showDetailDialog(RecordType.VIDEOS)
            PendingAction.OPEN_DETAIL_SCREENSHOTS -> showDetailDialog(RecordType.SCREENSHOTS)
            PendingAction.OPEN_DETAIL_ACCOUNTS -> showDetailDialog(RecordType.ACCOUNTS)
            PendingAction.OPEN_DETAIL_SIM -> showDetailDialog(RecordType.SIM)
            PendingAction.OPEN_DETAIL_CELL -> showDetailDialog(RecordType.CELL_ID)
            PendingAction.OPEN_DETAIL_LOCATION -> showDetailDialog(RecordType.LOCATION_MAP)
            PendingAction.OPEN_DETAIL_MEMORY -> showDetailDialog(RecordType.MEMORY_DELETED)
            PendingAction.OPEN_DETAIL_RED_ALERT -> showDetailDialog(RecordType.RED_ALERT)
            null -> Unit
        }
    }

    private fun refreshCountsAsync() {
        val s = strings()
        Thread {
            val map = EnumMap<RecordType, String>(RecordType::class.java)
            RecordType.values().forEach { type ->
                map[type] = loader.getQuickCountLabel(type, s)
            }
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                cachedCounts = map
                RecordType.values().forEach { type ->
                    tileViews[type]?.count?.text = map[type] ?: "—"
                }
            }
        }.start()
    }

    private fun showAboutDialog() {
        val s = strings()
        val msg = "${s.agencyName}\n${s.agencyPhone}\n${s.agencyVersion}\n\n${s.consentTitle}\n${s.consentBody}"
        AlertDialog.Builder(this)
            .setTitle(s.appTitle)
            .setMessage(msg)
            .setPositiveButton(s.aboutClose, null)
            .show()
    }

    private fun showDetailDialog(type: RecordType) {
        val s = strings()
        val dialog = Dialog(this, R.style.Theme_MobileAudit)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        val view = layoutInflater.inflate(R.layout.dialog_detail, null)
        view.layoutDirection = if (s.isUrdu) View.LAYOUT_DIRECTION_RTL else View.LAYOUT_DIRECTION_LTR
        dialog.setContentView(view)

        val icon = view.findViewById<ImageView>(R.id.detailIcon)
        val title = view.findViewById<TextView>(R.id.detailTitle)
        val subtitle = view.findViewById<TextView>(R.id.detailSubtitle)
        val btnClose = view.findViewById<ImageButton>(R.id.btnCloseDetail)
        val etSearch = view.findViewById<EditText>(R.id.etSearch)
        val offlineMapView = view.findViewById<OfflineMapView>(R.id.offlineMapView)
        val btnAction = view.findViewById<MaterialButton>(R.id.btnDetailAction)
        val progress = view.findViewById<LinearProgressIndicator>(R.id.detailProgress)
        val rv = view.findViewById<RecyclerView>(R.id.rvDetail)

        icon.setImageResource(type.iconRes)
        title.text = s.titleFor(type)
        subtitle.text = s.shortDescFor(type)
        etSearch.hint = s.searchHint
        btnClose.contentDescription = s.close
        btnClose.setOnClickListener { dialog.dismiss() }

        val allRows = mutableListOf<DetailRow>()
        val adapter = DetailAdapter(emptyList())
        rv.layoutManager = LinearLayoutManager(this)
        rv.adapter = adapter

        fun applyFilter(q: String) {
            val query = q.trim().lowercase(Locale.ROOT)
            val filtered = if (query.isEmpty()) {
                allRows
            } else {
                allRows.filter {
                    it.title.lowercase(Locale.ROOT).contains(query) ||
                        it.subtitle.lowercase(Locale.ROOT).contains(query)
                }
            }
            adapter.submit(filtered)
        }

        etSearch.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(c: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(c: CharSequence?, start: Int, before: Int, count: Int) {
                applyFilter(c?.toString() ?: "")
            }
            override fun afterTextChanged(e: Editable?) {}
        })

        if (type == RecordType.LOCATION_MAP) {
            val snap = loader.getBestLocationSnapshot()
            if (snap != null) {
                offlineMapView.visibility = View.VISIBLE
                offlineMapView.setLocation(snap)
                btnAction.visibility = View.VISIBLE
                btnAction.backgroundTintList = ColorStateList.valueOf(ContextCompat.getColor(this, R.color.accent_location))
                btnAction.text = s.openInMaps
                btnAction.setOnClickListener {
                    val geoUri = Uri.parse("geo:${snap.lat},${snap.lng}?q=${snap.lat},${snap.lng}(MobileAudit)")
                    try {
                        startActivity(Intent(Intent.ACTION_VIEW, geoUri))
                    } catch (_: Exception) {
                        Toast.makeText(this, s.noMapApp, Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }

        if (type == RecordType.RED_ALERT) {
            btnAction.visibility = View.VISIBLE
            btnAction.text = s.startAiScan
            btnAction.setOnClickListener {
                btnAction.isEnabled = false
                progress.visibility = View.VISIBLE
                subtitle.text = s.aiScanRunning
                Thread {
                    val (scanned, flagged) = loader.runRedAlertScan(s)
                    runOnUiThread {
                        if (!dialog.isShowing || isFinishing || isDestroyed) return@runOnUiThread
                        btnAction.isEnabled = true
                        progress.visibility = View.GONE
                        subtitle.text = s.aiScanDoneFmt(scanned, flagged.size)
                        allRows.clear()
                        if (flagged.isEmpty()) {
                            allRows.add(DetailRow(s.aiNoFlagged, if (classifier.isModelLoaded) s.aiModeLoaded else s.aiModeFallback, s.aiNoFlagged))
                        } else {
                            allRows.addAll(flagged)
                        }
                        applyFilter(etSearch.text?.toString() ?: "")
                    }
                }.start()
            }
        }

        progress.visibility = View.VISIBLE
        Thread {
            val loaded = loader.load(type, s, maxRows = 500)
            runOnUiThread {
                if (!dialog.isShowing || isFinishing || isDestroyed) return@runOnUiThread
                progress.visibility = View.GONE
                allRows.clear()
                allRows.addAll(loaded)
                subtitle.text = if (type == RecordType.RED_ALERT) {
                    if (classifier.isModelLoaded) s.aiModeLoaded else s.aiModeFallback
                } else {
                    "${loaded.size} ${s.recordsWord}"
                }
                applyFilter("")
            }
        }.start()

        dialog.show()
    }

    private fun setBusy(busy: Boolean, msg: String? = null) {
        btnGeneratePdf.isEnabled = !busy && selectedTypes.isNotEmpty()
        btnGeneratePdf.alpha = if (btnGeneratePdf.isEnabled) 1f else 0.55f
        btnRefresh.isEnabled = !busy
        progressBar.visibility = if (busy) View.VISIBLE else View.GONE
        if (msg != null) tvStatus.text = msg
    }

    private fun generatePdfReport() {
        val s = strings()
        val chosen = RecordType.values().filter { selectedTypes.contains(it) }
        setBusy(true, s.generatingPdf)
        cardStatus.setCardBackgroundColor(ContextCompat.getColor(this, R.color.primary_soft))
        cardStatus.strokeColor = ContextCompat.getColor(this, R.color.primary_border)
        tvStatus.setTextColor(ContextCompat.getColor(this, R.color.primary))

        Thread {
            val lines = mutableListOf(
                "=== MOBILE AUDIT REPORT (v5.0) ===",
                "${AppStrings.EN.agencyName} | ${AppStrings.EN.agencyPhone}",
                "Device: ${Build.MANUFACTURER} ${Build.MODEL} (Android ${Build.VERSION.RELEASE})",
                "Generated: ${SimpleDateFormat("dd-MM-yyyy HH:mm:ss", Locale.getDefault()).format(Date())}",
                "--------------------------------------------------"
            )
            chosen.forEachIndexed { idx, type ->
                lines.add("")
                lines.add("[${idx + 1}] ${s.pdfSectionTitleFor(type)}:")
                val rows = loader.load(type, AppStrings.EN, maxRows = 300)
                rows.forEach { lines.add(it.pdfLine) }
            }

            val fileName = "Mobile_Audit_${System.currentTimeMillis()}.pdf"
            val savedUri = savePdf(lines, fileName)

            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                setBusy(false)
                if (savedUri != null) {
                    lastPdfUri = savedUri
                    btnSharePdf.isEnabled = true
                    tvStatus.text = s.pdfSavedFmt(fileName)
                    tvStatus.setTextColor(ContextCompat.getColor(this, R.color.status_success))
                    cardStatus.setCardBackgroundColor(ContextCompat.getColor(this, R.color.status_success_bg))
                    cardStatus.strokeColor = ContextCompat.getColor(this, R.color.status_success)
                    Toast.makeText(this, s.pdfSavedFmt(fileName), Toast.LENGTH_LONG).show()
                } else {
                    tvStatus.text = s.pdfFailed
                    tvStatus.setTextColor(ContextCompat.getColor(this, R.color.status_error))
                    cardStatus.setCardBackgroundColor(ContextCompat.getColor(this, R.color.status_error_bg))
                    cardStatus.strokeColor = ContextCompat.getColor(this, R.color.status_error)
                }
            }
        }.start()
    }

    private fun savePdf(lines: List<String>, fileName: String): Uri? {
        val pdfDocument = PdfDocument()
        val bodyPaint = Paint().apply {
            textSize = 9.5f
            isAntiAlias = true
            color = 0xFF0F172A.toInt()
        }
        val headingPaint = Paint().apply {
            textSize = 10.5f
            isAntiAlias = true
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            color = 0xFF312E81.toInt()
        }
        val footerPaint = Paint().apply {
            textSize = 8f
            isAntiAlias = true
            color = 0xFF64748B.toInt()
        }

        var pageNumber = 1
        var y = 44f
        var page = pdfDocument.startPage(PdfDocument.PageInfo.Builder(595, 842, pageNumber).create())

        fun finishCurrentPage() {
            page.canvas.drawText("Mobile Audit • Zeeshan Software Solution • Page $pageNumber", 40f, 820f, footerPaint)
            pdfDocument.finishPage(page)
        }

        for (line in lines) {
            if (line.isEmpty()) {
                y += 8f
                continue
            }
            if (y > 792f) {
                finishCurrentPage()
                pageNumber++
                page = pdfDocument.startPage(PdfDocument.PageInfo.Builder(595, 842, pageNumber).create())
                y = 44f
            }
            val safe = line.take(92)
            val isHeading = safe.startsWith("===") || safe.startsWith("[")
            page.canvas.drawText(safe, 36f, y, if (isHeading) headingPaint else bodyPaint)
            y += 14f
        }
        finishCurrentPage()

        var insertedUri: Uri? = null
        return try {
            val resultUri: Uri?
            val out: OutputStream?
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
                    put(MediaStore.MediaColumns.MIME_TYPE, "application/pdf")
                    put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
                }
                resultUri = contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                insertedUri = resultUri
                out = resultUri?.let { contentResolver.openOutputStream(it) }
            } else {
                val dir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
                if (!dir.exists()) dir.mkdirs()
                val file = File(dir, fileName)
                out = FileOutputStream(file)
                resultUri = FileProvider.getUriForFile(this, "$packageName.fileprovider", file)
            }
            if (out == null || resultUri == null) {
                insertedUri?.let { contentResolver.delete(it, null, null) }
                null
            } else {
                out.use { pdfDocument.writeTo(it) }
                resultUri
            }
        } catch (_: Exception) {
            insertedUri?.let { try { contentResolver.delete(it, null, null) } catch (_: Exception) {} }
            null
        } finally {
            pdfDocument.close()
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        classifier.close()
    }

    private class DetailAdapter(private var items: List<DetailRow>) :
        RecyclerView.Adapter<DetailAdapter.VH>() {

        class VH(v: View) : RecyclerView.ViewHolder(v) {
            val title: TextView = v.findViewById(R.id.rowTitle)
            val subtitle: TextView = v.findViewById(R.id.rowSubtitle)
        }

        fun submit(newItems: List<DetailRow>) {
            items = newItems
            notifyDataSetChanged()
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
            val v = LayoutInflater.from(parent.context).inflate(R.layout.item_detail_row, parent, false)
            return VH(v)
        }

        override fun onBindViewHolder(holder: VH, position: Int) {
            val item = items[position]
            holder.title.text = item.title
            holder.subtitle.text = item.subtitle
            holder.subtitle.visibility = if (item.subtitle.isBlank()) View.GONE else View.VISIBLE
        }

        override fun getItemCount(): Int = items.size
    }
}
