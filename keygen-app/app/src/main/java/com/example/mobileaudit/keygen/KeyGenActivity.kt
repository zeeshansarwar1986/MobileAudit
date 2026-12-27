package com.example.mobileaudit.keygen

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.RadioButton
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView
import com.google.android.material.textfield.TextInputEditText
import java.text.SimpleDateFormat
import java.util.*
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

class KeyGenActivity : AppCompatActivity() {

    private val prefs by lazy { getSharedPreferences("keygen_prefs", Context.MODE_PRIVATE) }
    private var isUrdu = false
    private var lastKey = ""

    private lateinit var kgRoot: View
    private lateinit var tvKgTitle: TextView
    private lateinit var tvKgSub: TextView
    private lateinit var btnKgLang: MaterialButton
    private lateinit var tvHwLabel: TextView
    private lateinit var etHardwareId: TextInputEditText
    private lateinit var rbPro: RadioButton
    private lateinit var rbStd: RadioButton
    private lateinit var btnGenerateKey: MaterialButton
    private lateinit var cardOutput: MaterialCardView
    private lateinit var tvOutLabel: TextView
    private lateinit var tvGeneratedKey: TextView
    private lateinit var btnCopyKey: MaterialButton
    private lateinit var btnShareKey: MaterialButton
    private lateinit var tvHistTitle: TextView
    private lateinit var tvHistory: TextView

    companion object {
        private const val HMAC_SECRET = "ZSS-MOBILE-AUDIT-FORENSIC-2026-KEYGEN-V6"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_keygen)

        isUrdu = prefs.getBoolean("ur", false)

        kgRoot = findViewById(R.id.kgRoot)
        tvKgTitle = findViewById(R.id.tvKgTitle)
        tvKgSub = findViewById(R.id.tvKgSub)
        btnKgLang = findViewById(R.id.btnKgLang)
        tvHwLabel = findViewById(R.id.tvHwLabel)
        etHardwareId = findViewById(R.id.etHardwareId)
        rbPro = findViewById(R.id.rbPro)
        rbStd = findViewById(R.id.rbStd)
        btnGenerateKey = findViewById(R.id.btnGenerateKey)
        cardOutput = findViewById(R.id.cardOutput)
        tvOutLabel = findViewById(R.id.tvOutLabel)
        tvGeneratedKey = findViewById(R.id.tvGeneratedKey)
        btnCopyKey = findViewById(R.id.btnCopyKey)
        btnShareKey = findViewById(R.id.btnShareKey)
        tvHistTitle = findViewById(R.id.tvHistTitle)
        tvHistory = findViewById(R.id.tvHistory)

        btnKgLang.setOnClickListener {
            isUrdu = !isUrdu
            prefs.edit().putBoolean("ur", isUrdu).apply()
            applyLang()
        }

        btnGenerateKey.setOnClickListener {
            val rawHw = (etHardwareId.text?.toString() ?: "").trim().uppercase(Locale.ROOT)
            if (rawHw.length < 6) {
                Toast.makeText(
                    this,
                    if (isUrdu) "درست موبائل ہارڈویئر آئی ڈی درج کریں" else "Enter valid Mobile Hardware ID",
                    Toast.LENGTH_SHORT
                ).show()
                return@setOnClickListener
            }
            val tier = if (rbPro.isChecked) "PRO" else "STD"
            val key = generateActivationKey(rawHw, tier)
            lastKey = key
            tvGeneratedKey.text = key
            cardOutput.visibility = View.VISIBLE
            appendHistory(rawHw, key)
        }

        btnCopyKey.setOnClickListener {
            if (lastKey.isNotEmpty()) {
                val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                cm.setPrimaryClip(ClipData.newPlainText("Activation Key", lastKey))
                Toast.makeText(
                    this,
                    if (isUrdu) "کی کاپی ہو گئی!" else "Key copied!",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }

        btnShareKey.setOnClickListener {
            if (lastKey.isNotEmpty()) {
                val intent = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_TEXT, "Mobile Audit Activation Key: $lastKey")
                }
                startActivity(Intent.createChooser(intent, if (isUrdu) "کی شیئر کریں" else "Share Key"))
            }
        }

        applyLang()
        renderHistory()
    }

    private fun generateActivationKey(hardwareId: String, tier: String): String {
        val cleanId = hardwareId.replace("\\s+".toRegex(), "")
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(HMAC_SECRET.toByteArray(Charsets.UTF_8), "HmacSHA256"))
        val digest = mac.doFinal("$cleanId|$tier".toByteArray(Charsets.UTF_8))
        val hex = digest.joinToString("") { "%02X".format(it) }.take(12)
        return "ZSS-$tier-${hex.substring(0, 4)}-${hex.substring(4, 8)}-${hex.substring(8, 12)}"
    }

    private fun appendHistory(hwId: String, key: String) {
        val sdf = SimpleDateFormat("dd/MM HH:mm", Locale.getDefault())
        val entry = "${sdf.format(Date())} | $hwId -> $key"
        val prev = prefs.getString("hist", "") ?: ""
        val lines = (listOf(entry) + prev.lines().filter { it.isNotBlank() }).take(20)
        prefs.edit().putString("hist", lines.joinToString("\n")).apply()
        renderHistory()
    }

    private fun renderHistory() {
        val h = prefs.getString("hist", "") ?: ""
        tvHistory.text = if (h.isBlank()) {
            if (isUrdu) "ابھی تک کوئی کی جنریٹ نہیں ہوئی۔" else "No keys generated yet."
        } else {
            h
        }
    }

    private fun applyLang() {
        kgRoot.layoutDirection = if (isUrdu) View.LAYOUT_DIRECTION_RTL else View.LAYOUT_DIRECTION_LTR
        btnKgLang.text = if (isUrdu) "English" else "اردو"
        tvKgTitle.text = if (isUrdu) "موبائل آڈٹ کی جنریٹر" else "MobileAudit KeyGen"
        tvKgSub.text = if (isUrdu) "ڈیولپر لائسنس کی جنریٹر • زیشان سافٹ ویئر سلوشن" else "Developer License Key Generator • ZSS"
        tvHwLabel.text = if (isUrdu) "صارف کی موبائل ہارڈویئر آئی ڈی" else "Client Mobile Hardware ID"
        rbPro.text = if (isUrdu) "PRO (مکمل)" else "PRO (Full)"
        rbStd.text = if (isUrdu) "STANDARD" else "STANDARD"
        btnGenerateKey.text = if (isUrdu) "ایکٹیویشن کی بنائیں" else "Generate Activation Key"
        tvOutLabel.text = if (isUrdu) "تیار شدہ ایکٹیویشن کی" else "Generated Activation Key"
        btnCopyKey.text = if (isUrdu) "کاپی کریں" else "Copy Key"
        btnShareKey.text = if (isUrdu) "شیئر کریں" else "Share Key"
        tvHistTitle.text = if (isUrdu) "حالیہ تیار شدہ کیز" else "Recent Generated Keys"
        renderHistory()
    }
}
