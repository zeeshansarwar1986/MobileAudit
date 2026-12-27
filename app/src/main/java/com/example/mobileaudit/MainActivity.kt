package com.example.mobileaudit

import android.Manifest
import android.app.Dialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.MediaStore
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.util.TypedValue
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.GridLayout
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import coil.ImageLoader
import coil.decode.VideoFrameDecoder
import coil.load
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView
import com.google.android.material.checkbox.MaterialCheckBox
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup
import com.google.android.material.datepicker.MaterialDatePicker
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
    private lateinit var btnUiSize: TextView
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
    private var uiSize = 0 // 0=Small(3col), 1=Medium(2col), 2=Large(2col Accessibility)
    private var lastPdfUri: Uri? = null
    private var lockVerified = false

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
        const val REQ_LOCK = 402
        const val KEY_URDU = "lang_urdu"
        const val KEY_DARK = "theme_dark"
        const val KEY_UI_SIZE = "ui_size"
        const val KEY_APP_LOCK = "app_lock"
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
        uiSize = prefs.getInt(KEY_UI_SIZE, 0).coerceIn(0, 2)

        setContentView(R.layout.activity_main)
        classifier = RedAlertClassifier(this)
        loader = AuditDataLoader(this, classifier)

        bindViews()
        buildCompactGrid()
        setupActions()
        applyLanguageAndTheme()
        refreshCountsAsync()

        if (!LicenseManager.isActivated(this)) {
            showActivationDialog()
        } else if (prefs.getBoolean(KEY_APP_LOCK, false) && !lockVerified) {
            promptDeviceLock()
        }
    }

    private fun promptDeviceLock() {
        val authenticators = BiometricManager.Authenticators.BIOMETRIC_STRONG or
            BiometricManager.Authenticators.BIOMETRIC_WEAK or
            BiometricManager.Authenticators.DEVICE_CREDENTIAL
        val bm = BiometricManager.from(this)
        if (bm.canAuthenticate(authenticators) != BiometricManager.BIOMETRIC_SUCCESS) return

        val executor = ContextCompat.getMainExecutor(this)
        val prompt = BiometricPrompt(this, executor, object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                super.onAuthenticationSucceeded(result)
                lockVerified = true
            }

            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                super.onAuthenticationError(errorCode, errString)
                finish()
            }
        })
        val info = BiometricPrompt.PromptInfo.Builder()
            .setTitle(strings().appTitle)
            .setSubtitle(strings().unlockPrompt)
            .setAllowedAuthenticators(authenticators)
            .build()
        prompt.authenticate(info)
    }

    private fun showActivationDialog() {
        val s = strings()
        val hwId = LicenseManager.getHardwareId(this)
        val density = resources.displayMetrics.density
        val pad = (16 * density).toInt()

        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad / 2, pad, pad / 2)
            layoutDirection = if (s.isUrdu) View.LAYOUT_DIRECTION_RTL else View.LAYOUT_DIRECTION_LTR
        }
        val tvDesc = TextView(this).apply {
            text = "${s.actDesc}\n\n${s.actHwLabel}:\n$hwId"
            textSize = 13f
            setTextIsSelectable(true)
        }
        val etKey = EditText(this).apply {
            hint = s.actKeyHint
            setSingleLine(true)
        }
        container.addView(tvDesc)
        container.addView(etKey)

        val dlg = AlertDialog.Builder(this)
            .setTitle(s.actTitle)
            .setView(container)
            .setCancelable(false)
            .setPositiveButton(s.actActivate, null)
            .setNeutralButton(s.actCopyId, null)
            .setNegativeButton(s.actShareId, null)
            .create()

        dlg.setOnShowListener {
            dlg.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val entered = etKey.text?.toString() ?: ""
                if (LicenseManager.verifyAndActivate(this, entered)) {
                    Toast.makeText(this, s.actSuccess, Toast.LENGTH_LONG).show()
                    dlg.dismiss()
                } else {
                    etKey.error = s.actInvalid
                }
            }
            dlg.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener {
                val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                cm.setPrimaryClip(ClipData.newPlainText("Hardware ID", hwId))
                Toast.makeText(this, hwId, Toast.LENGTH_SHORT).show()
            }
            dlg.getButton(AlertDialog.BUTTON_NEGATIVE).setOnClickListener {
                val share = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_TEXT, "Mobile Audit Hardware ID: $hwId")
                }
                startActivity(Intent.createChooser(share, s.actShareId))
            }
        }
        dlg.show()
    }

    private fun bindViews() {
        rootLayout = findViewById(R.id.rootLayout)
        tvOfflineBadge = findViewById(R.id.tvOfflineBadge)
        btnTheme = findViewById(R.id.btnTheme)
        btnUiSize = findViewById(R.id.btnUiSize)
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
        val cols = if (uiSize == 0) 3 else 2
        gridTiles.removeAllViews()
        gridTiles.columnCount = cols
        tileViews.clear()

        val inflater = LayoutInflater.from(this)
        val density = resources.displayMetrics.density
        val marginPx = ((if (uiSize == 0) 2.5f else 4f) * density).toInt()

        val iconBoxDp = when (uiSize) { 0 -> 24; 1 -> 32; else -> 42 }
        val iconDp = when (uiSize) { 0 -> 13; 1 -> 18; else -> 24 }
        val titleSp = when (uiSize) { 0 -> 10.5f; 1 -> 13f; else -> 15.5f }
        val countSp = when (uiSize) { 0 -> 9f; 1 -> 10.5f; else -> 12f }
        val descSp = when (uiSize) { 0 -> 8.5f; 1 -> 10f; else -> 11.5f }

        RecordType.values().forEachIndexed { index, type ->
            val v = inflater.inflate(R.layout.item_audit_tile, gridTiles, false)
            val card = v.findViewById<MaterialCardView>(R.id.tileCard)
            val iconBg = v.findViewById<FrameLayout>(R.id.tileIconBg)
            val icon = v.findViewById<ImageView>(R.id.tileIcon)
            val title = v.findViewById<TextView>(R.id.tileTitle)
            val count = v.findViewById<TextView>(R.id.tileCount)
            val desc = v.findViewById<TextView>(R.id.tileDesc)
            val check = v.findViewById<MaterialCheckBox>(R.id.tileCheck)

            iconBg.layoutParams = iconBg.layoutParams.apply {
                width = (iconBoxDp * density).toInt()
                height = (iconBoxDp * density).toInt()
            }
            icon.layoutParams = icon.layoutParams.apply {
                width = (iconDp * density).toInt()
                height = (iconDp * density).toInt()
            }
            title.setTextSize(TypedValue.COMPLEX_UNIT_SP, titleSp)
            count.setTextSize(TypedValue.COMPLEX_UNIT_SP, countSp)
            desc.setTextSize(TypedValue.COMPLEX_UNIT_SP, descSp)

            val accent = ContextCompat.getColor(this, type.accentColorRes)
            val accentBg = ContextCompat.getColor(this, type.accentBgRes)

            icon.setImageResource(type.iconRes)
            icon.imageTintList = ColorStateList.valueOf(accent)
            iconBg.backgroundTintList = ColorStateList.valueOf(accentBg)
            count.setTextColor(accent)
            check.buttonTintList = ColorStateList.valueOf(accent)

            val params = GridLayout.LayoutParams(
                GridLayout.spec(index / cols),
                GridLayout.spec(index % cols, 1f)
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

        btnUiSize.setOnClickListener {
            uiSize = (uiSize + 1) % 3
            prefs.edit().putInt(KEY_UI_SIZE, uiSize).apply()
            buildCompactGrid()
            applyLanguageAndTheme()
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
        btnUiSize.text = s.uiSizeLabel(uiSize)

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
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        set.add(Manifest.permission.READ_MEDIA_IMAGES)
                    } else {
                        set.add(Manifest.permission.READ_EXTERNAL_STORAGE)
                    }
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
            PendingAction.GENERATE_PDF -> showPdfOptionsDialog()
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
        val hwId = LicenseManager.getHardwareId(this)
        val tier = LicenseManager.getTier(this)
        val lockOn = prefs.getBoolean(KEY_APP_LOCK, false)
        val lockStatus = if (lockOn) "ON" else "OFF"
        val msg = "${s.agencyName}\n${s.agencyPhone}\nVersion 6.0 ($tier)\nHardware ID: $hwId\n${s.lockApp}: $lockStatus\n\n${s.consentTitle}\n${s.consentBody}"
        AlertDialog.Builder(this)
            .setTitle(s.appTitle)
            .setMessage(msg)
            .setPositiveButton(s.aboutClose, null)
            .setNeutralButton("${s.lockApp}: $lockStatus") { _, _ ->
                prefs.edit().putBoolean(KEY_APP_LOCK, !lockOn).apply()
                Toast.makeText(this, "${s.lockApp}: ${if (!lockOn) "ON" else "OFF"}", Toast.LENGTH_SHORT).show()
            }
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
        val btnExportCsv = view.findViewById<TextView>(R.id.btnExportCsv)
        val btnClose = view.findViewById<ImageButton>(R.id.btnCloseDetail)
        val etSearch = view.findViewById<EditText>(R.id.etSearch)
        val dateFilterRow = view.findViewById<View>(R.id.dateFilterRow)
        val chipGroupDate = view.findViewById<ChipGroup>(R.id.chipGroupDate)
        val chipAll = view.findViewById<Chip>(R.id.chipAll)
        val chipToday = view.findViewById<Chip>(R.id.chipToday)
        val chip7d = view.findViewById<Chip>(R.id.chip7d)
        val chip30d = view.findViewById<Chip>(R.id.chip30d)
        val chipCustom = view.findViewById<Chip>(R.id.chipCustom)
        val offlineMapView = view.findViewById<OfflineMapView>(R.id.offlineMapView)
        val cdrDiagramView = view.findViewById<CdrDiagramView>(R.id.cdrDiagramView)
        val btnAction = view.findViewById<MaterialButton>(R.id.btnDetailAction)
        val progress = view.findViewById<LinearProgressIndicator>(R.id.detailProgress)
        val rv = view.findViewById<RecyclerView>(R.id.rvDetail)

        icon.setImageResource(type.iconRes)
        title.text = s.titleFor(type)
        subtitle.text = s.shortDescFor(type)
        etSearch.hint = s.searchHint
        btnExportCsv.text = s.exportCsv
        btnClose.contentDescription = s.close
        btnClose.setOnClickListener { dialog.dismiss() }

        chipAll.text = s.dateFilterLabels[0]
        chipToday.text = s.dateFilterLabels[1]
        chip7d.text = s.dateFilterLabels[2]
        chip30d.text = s.dateFilterLabels[3]
        chipCustom.text = s.customDate

        val supportsDateFilter = type in setOf(
            RecordType.CALL_LOGS, RecordType.CALL_ANALYSIS, RecordType.SMS,
            RecordType.IMAGES, RecordType.VIDEOS, RecordType.SCREENSHOTS
        )
        dateFilterRow.visibility = if (supportsDateFilter) View.VISIBLE else View.GONE

        val isMediaGrid = type in setOf(RecordType.IMAGES, RecordType.VIDEOS, RecordType.SCREENSHOTS)
        val coilLoader = ImageLoader.Builder(this)
            .components { add(VideoFrameDecoder.Factory()) }
            .build()

        val allRows = mutableListOf<DetailRow>()
        val listAdapter = DetailAdapter(emptyList())
        val mediaAdapter = MediaGridAdapter(emptyList(), coilLoader) { row ->
            showFullscreenMedia(row, coilLoader)
        }
        if (isMediaGrid) {
            rv.layoutManager = GridLayoutManager(this, 3)
            rv.adapter = mediaAdapter
        } else {
            rv.layoutManager = LinearLayoutManager(this)
            rv.adapter = listAdapter
        }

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
            if (isMediaGrid) mediaAdapter.submit(filtered) else listAdapter.submit(filtered)
        }

        fun loadForFilter(df: DateRangeSpec) {
            progress.visibility = View.VISIBLE
            Thread {
                val loaded = loader.load(type, s, maxRows = 500, dateRange = df)
                val cdrBuckets = if (type == RecordType.CALL_ANALYSIS) {
                    loader.loadCdrBuckets(s, maxRows = 8, dateRange = df)
                } else emptyList()
                val locHist = if (type == RecordType.LOCATION_MAP) {
                    loader.getLocationHistory()
                } else emptyList()

                runOnUiThread {
                    if (!dialog.isShowing || isFinishing || isDestroyed) return@runOnUiThread
                    progress.visibility = View.GONE
                    allRows.clear()
                    allRows.addAll(loaded)
                    if (type == RecordType.CALL_ANALYSIS && cdrBuckets.isNotEmpty()) {
                        cdrDiagramView.visibility = View.VISIBLE
                        cdrDiagramView.setData(cdrBuckets, s.thisPhone)
                    }
                    if (type == RecordType.LOCATION_MAP && locHist.isNotEmpty()) {
                        offlineMapView.visibility = View.VISIBLE
                        offlineMapView.setLocations(locHist)
                        val latest = locHist.first()
                        btnAction.visibility = View.VISIBLE
                        btnAction.backgroundTintList = ColorStateList.valueOf(ContextCompat.getColor(this, R.color.accent_location))
                        btnAction.text = s.openInMaps
                        btnAction.setOnClickListener {
                            val geoUri = Uri.parse("geo:${latest.lat},${latest.lng}?q=${latest.lat},${latest.lng}(MobileAudit)")
                            try {
                                startActivity(Intent(Intent.ACTION_VIEW, geoUri))
                            } catch (_: Exception) {
                                Toast.makeText(this, s.noMapApp, Toast.LENGTH_SHORT).show()
                            }
                        }
                    }
                    subtitle.text = if (type == RecordType.RED_ALERT) {
                        if (classifier.isModelLoaded) s.aiModeLoaded else s.aiModeFallback
                    } else {
                        "${loaded.size} ${s.recordsWord}"
                    }
                    applyFilter(etSearch.text?.toString() ?: "")
                }
            }.start()
        }

        chipGroupDate.setOnCheckedStateChangeListener { _, checkedIds ->
            when (checkedIds.firstOrNull()) {
                R.id.chipToday -> loadForFilter(DateRangeSpec.today())
                R.id.chip7d -> loadForFilter(DateRangeSpec.days(7))
                R.id.chip30d -> loadForFilter(DateRangeSpec.days(30))
                R.id.chipCustom -> {
                    val picker = MaterialDatePicker.Builder.dateRangePicker()
                        .setTitleText(s.customDate)
                        .build()
                    picker.addOnPositiveButtonClickListener { pair ->
                        val start = pair.first ?: 0L
                        val end = (pair.second ?: System.currentTimeMillis()) + 86399999L
                        loadForFilter(DateRangeSpec(start, end, s.customDate))
                    }
                    picker.show(supportFragmentManager, "date_range")
                }
                else -> loadForFilter(DateRangeSpec.ALL)
            }
        }

        etSearch.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(c: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(c: CharSequence?, start: Int, before: Int, count: Int) {
                applyFilter(c?.toString() ?: "")
            }
            override fun afterTextChanged(e: Editable?) {}
        })

        btnExportCsv.setOnClickListener {
            if (allRows.isEmpty()) return@setOnClickListener
            val fn = "MobileAudit_${type.name}_${System.currentTimeMillis()}.csv"
            val csv = buildString {
                appendLine("Title,Details")
                allRows.forEach { r ->
                    val t = r.title.replace("\"", "\"\"")
                    val sub = r.subtitle.replace("\"", "\"\"")
                    appendLine("\"$t\",\"$sub\"")
                }
            }
            if (saveCsv(csv, fn)) {
                Toast.makeText(this, s.csvSavedFmt(fn), Toast.LENGTH_LONG).show()
            } else {
                Toast.makeText(this, s.pdfFailed, Toast.LENGTH_SHORT).show()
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

        loadForFilter(DateRangeSpec.ALL)
        dialog.show()
    }

    private fun showFullscreenMedia(row: DetailRow, coilLoader: ImageLoader) {
        val uriStr = row.mediaUri ?: return
        if (row.isVideo) {
            try {
                val intent = Intent(Intent.ACTION_VIEW).apply {
                    setDataAndType(Uri.parse(uriStr), "video/*")
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                startActivity(intent)
            } catch (_: Exception) {
                Toast.makeText(this, row.title, Toast.LENGTH_SHORT).show()
            }
            return
        }
        val dlg = Dialog(this, android.R.style.Theme_Black_NoTitleBar_Fullscreen)
        val iv = ImageView(this).apply {
            scaleType = ImageView.ScaleType.FIT_CENTER
            setBackgroundColor(0xFF000000.toInt())
            load(Uri.parse(uriStr), coilLoader)
            setOnClickListener { dlg.dismiss() }
        }
        dlg.setContentView(iv)
        dlg.show()
    }

    private fun showPdfOptionsDialog() {
        val s = strings()
        val density = resources.displayMetrics.density
        val pad = (16 * density).toInt()
        var chosenRange = DateRangeSpec.ALL

        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad / 2, pad, pad / 2)
            layoutDirection = if (s.isUrdu) View.LAYOUT_DIRECTION_RTL else View.LAYOUT_DIRECTION_LTR
        }
        val tvRange = TextView(this).apply {
            text = "${s.dateFilterLabels[0]} (All)"
            textSize = 13f
            setTextColor(ContextCompat.getColor(this@MainActivity, R.color.primary))
        }
        val btnPickRange = MaterialButton(this).apply {
            text = s.customDate
            setOnClickListener {
                val picker = MaterialDatePicker.Builder.dateRangePicker()
                    .setTitleText(s.customDate)
                    .build()
                picker.addOnPositiveButtonClickListener { pair ->
                    val start = pair.first ?: 0L
                    val end = (pair.second ?: System.currentTimeMillis()) + 86399999L
                    val sdf = SimpleDateFormat("dd/MM/yy", Locale.getDefault())
                    val label = "${sdf.format(Date(start))} - ${sdf.format(Date(end))}"
                    chosenRange = DateRangeSpec(start, end, label)
                    tvRange.text = label
                }
                picker.show(supportFragmentManager, "pdf_date_range")
            }
        }
        val etPass = EditText(this).apply {
            hint = s.pdfPassHint
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            setSingleLine(true)
        }
        container.addView(tvRange)
        container.addView(btnPickRange)
        container.addView(etPass)

        AlertDialog.Builder(this)
            .setTitle(s.pdfPassTitle)
            .setView(container)
            .setPositiveButton(s.pdfSaveBtn) { _, _ ->
                val pwd = etPass.text?.toString()?.trim()
                generatePdfReport(chosenRange, pwd)
            }
            .setNegativeButton(s.close, null)
            .show()
    }

    private fun saveCsv(csvContent: String, fileName: String): Boolean {
        return try {
            val out: OutputStream? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
                    put(MediaStore.MediaColumns.MIME_TYPE, "text/csv")
                    put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
                }
                val uri = contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                uri?.let { contentResolver.openOutputStream(it) }
            } else {
                val dir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
                if (!dir.exists()) dir.mkdirs()
                FileOutputStream(File(dir, fileName))
            }
            out?.use { it.write(csvContent.toByteArray(Charsets.UTF_8)) } != null
        } catch (_: Exception) {
            false
        }
    }

    private fun setBusy(busy: Boolean, msg: String? = null) {
        btnGeneratePdf.isEnabled = !busy && selectedTypes.isNotEmpty()
        btnGeneratePdf.alpha = if (btnGeneratePdf.isEnabled) 1f else 0.55f
        btnRefresh.isEnabled = !busy
        progressBar.visibility = if (busy) View.VISIBLE else View.GONE
        if (msg != null) tvStatus.text = msg
    }

    private fun generatePdfReport(dateRange: DateRangeSpec = DateRangeSpec.ALL, password: String? = null) {
        val s = strings()
        val chosen = RecordType.values().filter { selectedTypes.contains(it) }
        setBusy(true, s.generatingPdf)
        cardStatus.setCardBackgroundColor(ContextCompat.getColor(this, R.color.primary_soft))
        cardStatus.strokeColor = ContextCompat.getColor(this, R.color.primary_border)
        tvStatus.setTextColor(ContextCompat.getColor(this, R.color.primary))

        Thread {
            val sections = chosen.map { type ->
                val rows = loader.load(type, s, maxRows = 400, dateRange = dateRange)
                PdfReportBuilder.SectionData(type, s.pdfSectionTitleFor(type), rows)
            }

            val fileName = "Mobile_Audit_${System.currentTimeMillis()}.pdf"
            val savedUri = PdfReportBuilder.buildAndSave(this, s, sections, dateRange, password, fileName)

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

    private class MediaGridAdapter(
        private var items: List<DetailRow>,
        private val imageLoader: ImageLoader,
        private val onClick: (DetailRow) -> Unit
    ) : RecyclerView.Adapter<MediaGridAdapter.VH>() {

        class VH(v: View) : RecyclerView.ViewHolder(v) {
            val thumb: ImageView = v.findViewById(R.id.mediaThumb)
            val badge: TextView = v.findViewById(R.id.mediaBadge)
            val title: TextView = v.findViewById(R.id.mediaTitle)
            val sub: TextView = v.findViewById(R.id.mediaSub)
        }

        fun submit(newItems: List<DetailRow>) {
            items = newItems
            notifyDataSetChanged()
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
            val v = LayoutInflater.from(parent.context).inflate(R.layout.item_media_grid, parent, false)
            return VH(v)
        }

        override fun onBindViewHolder(holder: VH, position: Int) {
            val item = items[position]
            holder.title.text = item.title
            holder.sub.text = item.subtitle
            holder.badge.visibility = if (item.isVideo) View.VISIBLE else View.GONE
            val uri = item.mediaUri
            if (uri != null) {
                holder.thumb.load(Uri.parse(uri), imageLoader) {
                    crossfade(true)
                }
            } else {
                holder.thumb.setImageResource(R.drawable.ic_image)
            }
            holder.itemView.setOnClickListener { onClick(item) }
        }

        override fun getItemCount(): Int = items.size
    }
}
