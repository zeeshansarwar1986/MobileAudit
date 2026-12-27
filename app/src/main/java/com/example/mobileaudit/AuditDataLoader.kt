package com.example.mobileaudit

import android.accounts.AccountManager
import android.annotation.SuppressLint
import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.location.Geocoder
import android.location.Location
import android.location.LocationManager
import android.media.ExifInterface
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.StatFs
import android.os.SystemClock
import android.provider.CallLog
import android.provider.ContactsContract
import android.provider.MediaStore
import android.provider.Telephony
import android.telephony.CellInfoGsm
import android.telephony.CellInfoLte
import android.telephony.CellInfoNr
import android.telephony.CellInfoWcdma
import android.telephony.SubscriptionManager
import android.telephony.TelephonyManager
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.*

class AuditDataLoader(
    private val context: Context,
    private val classifier: RedAlertClassifier
) {
    private val cr = context.contentResolver
    private val pm = context.packageManager
    private val histPrefs by lazy { context.getSharedPreferences("audit_history", Context.MODE_PRIVATE) }

    fun load(
        type: RecordType,
        s: UiStrings,
        maxRows: Int = 500,
        dateRange: DateRangeSpec = DateRangeSpec.ALL
    ): List<DetailRow> {
        return when (type) {
            RecordType.CONTACTS -> loadContacts(s, maxRows)
            RecordType.CALL_LOGS -> loadCallLogs(s, maxRows, dateRange)
            RecordType.CALL_ANALYSIS -> loadCallAnalysis(s, maxRows, dateRange)
            RecordType.SMS -> loadSms(s, maxRows, dateRange)
            RecordType.APPS -> loadApps(s)
            RecordType.IMAGES -> loadImages(s, onlyScreenshots = false, maxRows = maxRows, dateRange = dateRange)
            RecordType.VIDEOS -> loadVideos(s, maxRows, dateRange)
            RecordType.SCREENSHOTS -> loadImages(s, onlyScreenshots = true, maxRows = maxRows, dateRange = dateRange)
            RecordType.ACCOUNTS -> loadAccounts(s)
            RecordType.SIM -> loadSimInfo(s)
            RecordType.CELL_ID -> loadCellId(s)
            RecordType.LOCATION_MAP -> loadLocationInfo(s)
            RecordType.MEMORY_DELETED -> loadMemoryAndDeletedInfo(s, maxRows)
            RecordType.RED_ALERT -> loadRedAlertFallbackInfo(s)
            RecordType.DEVICE -> loadDeviceInfo(s)
        }
    }

    private fun normalizePhoneKey(raw: String): String {
        val digits = raw.filter { it.isDigit() }
        return if (digits.length > 10) digits.takeLast(10) else digits
    }

    private fun buildContactLookupMap(): Map<String, String> {
        val map = HashMap<String, String>()
        try {
            cr.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                arrayOf(
                    ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                    ContactsContract.CommonDataKinds.Phone.NUMBER
                ),
                null, null, null
            )?.use {
                while (it.moveToNext()) {
                    val name = it.getString(0)?.trim() ?: continue
                    val num = it.getString(1) ?: continue
                    val key = normalizePhoneKey(num)
                    if (key.length >= 6 && name.isNotEmpty() && !map.containsKey(key)) {
                        map[key] = name
                    }
                }
            }
        } catch (_: Exception) {}
        return map
    }

    fun getQuickCountLabel(type: RecordType, s: UiStrings): String {
        return when (type) {
            RecordType.CONTACTS -> "${countUri(ContactsContract.CommonDataKinds.Phone.CONTENT_URI)} ${s.recordsWord}"
            RecordType.CALL_LOGS -> "${countUri(CallLog.Calls.CONTENT_URI)} ${s.recordsWord}"
            RecordType.CALL_ANALYSIS -> "${countUniqueCallNumbers()} ${s.numbersWord}"
            RecordType.SMS -> "${countUri(Telephony.Sms.CONTENT_URI)} ${s.recordsWord}"
            RecordType.APPS -> "${getLaunchableAppsRaw().size} ${s.appsWord}"
            RecordType.IMAGES -> "${countUri(MediaStore.Images.Media.EXTERNAL_CONTENT_URI)} ${s.imagesWord}"
            RecordType.VIDEOS -> "${countUri(MediaStore.Video.Media.EXTERNAL_CONTENT_URI)} ${s.videosWord}"
            RecordType.SCREENSHOTS -> "${countScreenshots()} ${s.shotsWord}"
            RecordType.ACCOUNTS -> "${safeGetAccounts().size} ${s.accountsWord}"
            RecordType.SIM -> "${countSims()} ${s.simWord}"
            RecordType.CELL_ID -> "${countCells()} ${s.towersWord}"
            RecordType.LOCATION_MAP -> {
                val loc = getBestLocationSnapshot()
                if (loc != null) String.format(Locale.US, "%.2f, %.2f", loc.lat, loc.lng) else s.gpsWord
            }
            RecordType.MEMORY_DELETED -> "${countTrashedMedia()} ${s.trashWord}"
            RecordType.RED_ALERT -> s.aiScanWord
            RecordType.DEVICE -> "Android ${Build.VERSION.RELEASE}"
        }
    }

    private fun countUri(uri: Uri): Int {
        return try {
            cr.query(uri, arrayOf("_id"), null, null, null)?.use { it.count } ?: 0
        } catch (_: Exception) {
            0
        }
    }

    private fun countUniqueCallNumbers(): Int {
        return try {
            val set = HashSet<String>()
            cr.query(CallLog.Calls.CONTENT_URI, arrayOf(CallLog.Calls.NUMBER), null, null, null)?.use {
                while (it.moveToNext()) {
                    val num = (it.getString(0) ?: "").replace("\\s+".toRegex(), "")
                    if (num.isNotEmpty()) set.add(num)
                }
            }
            set.size
        } catch (_: Exception) {
            0
        }
    }

    private fun isScreenshotRow(name: String, path: String): Boolean {
        val n = name.lowercase(Locale.ROOT)
        val p = path.lowercase(Locale.ROOT)
        return n.contains("screenshot") || p.contains("screenshot") || p.contains("screen_capture")
    }

    private fun countScreenshots(): Int {
        return try {
            var count = 0
            val pathCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                MediaStore.Images.Media.RELATIVE_PATH
            } else {
                MediaStore.Images.Media.BUCKET_DISPLAY_NAME
            }
            cr.query(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                arrayOf(MediaStore.Images.Media.DISPLAY_NAME, pathCol),
                null, null, null
            )?.use {
                while (it.moveToNext()) {
                    val name = it.getString(0) ?: ""
                    val path = it.getString(1) ?: ""
                    if (isScreenshotRow(name, path)) count++
                }
            }
            count
        } catch (_: Exception) {
            0
        }
    }

    private fun safeGetAccounts(): List<Pair<String, String>> {
        return try {
            AccountManager.get(context).accounts.map { it.name to it.type }
        } catch (_: Exception) {
            emptyList()
        }
    }

    @SuppressLint("MissingPermission")
    private fun countSims(): Int {
        return try {
            val sm = context.getSystemService(Context.TELEPHONY_SUBSCRIPTION_SERVICE) as? SubscriptionManager
            sm?.activeSubscriptionInfoList?.size ?: 0
        } catch (_: Exception) {
            0
        }
    }

    private fun loadContacts(s: UiStrings, maxRows: Int): List<DetailRow> {
        val list = mutableListOf<DetailRow>()
        try {
            cr.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                arrayOf(
                    ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                    ContactsContract.CommonDataKinds.Phone.NUMBER
                ),
                null, null,
                ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME + " ASC"
            )?.use {
                var c = 0
                while (it.moveToNext() && c < maxRows) {
                    val name = it.getString(0) ?: s.unknown
                    val number = it.getString(1) ?: ""
                    list.add(DetailRow(name, number, "• $name : $number"))
                    c++
                }
            }
        } catch (_: SecurityException) {
            return listOf(DetailRow(s.permDeniedText, "READ_CONTACTS", s.permDeniedText))
        } catch (e: Exception) {
            return listOf(DetailRow(e.message ?: s.noRecords, "", s.noRecords))
        }
        return if (list.isEmpty()) listOf(DetailRow(s.noRecords, "", s.noRecords)) else list
    }

    private fun loadCallLogs(s: UiStrings, maxRows: Int, dateRange: DateRangeSpec = DateRangeSpec.ALL): List<DetailRow> {
        val list = mutableListOf<DetailRow>()
        val sdf = SimpleDateFormat("dd/MM/yy HH:mm", Locale.getDefault())
        val contactMap = buildContactLookupMap()
        try {
            cr.query(
                CallLog.Calls.CONTENT_URI,
                arrayOf(CallLog.Calls.NUMBER, CallLog.Calls.TYPE, CallLog.Calls.DATE, CallLog.Calls.DURATION),
                null, null,
                CallLog.Calls.DATE + " DESC"
            )?.use {
                var c = 0
                while (it.moveToNext() && c < maxRows) {
                    val timeMs = it.getLong(2)
                    if (!dateRange.matches(timeMs)) continue
                    val number = it.getString(0) ?: s.unknown
                    val savedName = contactMap[normalizePhoneKey(number)]
                    val displayWho = if (savedName != null) "$savedName ($number)" else number
                    val typeLabel = when (it.getInt(1)) {
                        CallLog.Calls.INCOMING_TYPE -> s.incoming
                        CallLog.Calls.OUTGOING_TYPE -> s.outgoing
                        CallLog.Calls.MISSED_TYPE -> s.missed
                        else -> s.otherCall
                    }
                    val typeEn = when (it.getInt(1)) {
                        CallLog.Calls.INCOMING_TYPE -> "IN"
                        CallLog.Calls.OUTGOING_TYPE -> "OUT"
                        CallLog.Calls.MISSED_TYPE -> "MISSED"
                        else -> "OTHER"
                    }
                    val date = sdf.format(Date(timeMs))
                    val dur = it.getString(3) ?: "0"
                    list.add(
                        DetailRow(
                            title = "$displayWho  [$typeLabel]",
                            subtitle = "$date  •  ${dur}s",
                            pdfLine = "• [$typeEn] $displayWho | $date | ${dur}s"
                        )
                    )
                    c++
                }
            }
        } catch (_: SecurityException) {
            return listOf(DetailRow(s.permDeniedText, "READ_CALL_LOG", s.permDeniedText))
        } catch (e: Exception) {
            return listOf(DetailRow(e.message ?: s.noRecords, "", s.noRecords))
        }
        return if (list.isEmpty()) listOf(DetailRow(s.noRecords, "", s.noRecords)) else list
    }

    fun loadCdrBuckets(s: UiStrings, maxRows: Int = 500, dateRange: DateRangeSpec = DateRangeSpec.ALL): List<CdrBucket> {
        val map = LinkedHashMap<String, CdrBucket>()
        val contactMap = buildContactLookupMap()
        try {
            cr.query(
                CallLog.Calls.CONTENT_URI,
                arrayOf(CallLog.Calls.NUMBER, CallLog.Calls.TYPE, CallLog.Calls.DATE, CallLog.Calls.DURATION),
                null, null,
                CallLog.Calls.DATE + " DESC"
            )?.use {
                while (it.moveToNext()) {
                    val dt = it.getLong(2)
                    if (!dateRange.matches(dt)) continue
                    val raw = (it.getString(0) ?: s.unknown).trim()
                    val key = if (raw.isEmpty()) s.unknown else raw.replace("\\s+".toRegex(), "")
                    val b = map.getOrPut(key) {
                        CdrBucket(raw.ifEmpty { s.unknown }, contactName = contactMap[normalizePhoneKey(raw)])
                    }
                    b.total++
                    when (it.getInt(1)) {
                        CallLog.Calls.INCOMING_TYPE -> b.incoming++
                        CallLog.Calls.OUTGOING_TYPE -> b.outgoing++
                        CallLog.Calls.MISSED_TYPE -> b.missed++
                    }
                    if (dt > b.lastDate) b.lastDate = dt
                    b.durationSec += (it.getString(3)?.toLongOrNull() ?: 0L)
                }
            }
        } catch (_: Exception) {
            return emptyList()
        }
        return map.values.sortedByDescending { it.total }.take(maxRows)
    }

    private fun loadCallAnalysis(s: UiStrings, maxRows: Int, dateRange: DateRangeSpec = DateRangeSpec.ALL): List<DetailRow> {
        val sdf = SimpleDateFormat("dd/MM/yy HH:mm", Locale.getDefault())
        val sorted = try {
            loadCdrBuckets(s, maxRows, dateRange)
        } catch (_: SecurityException) {
            return listOf(DetailRow(s.permDeniedText, "READ_CALL_LOG", s.permDeniedText))
        }
        if (sorted.isEmpty()) return listOf(DetailRow(s.noRecords, "", s.noRecords))
        return sorted.mapIndexed { idx, b ->
            val last = if (b.lastDate > 0) sdf.format(Date(b.lastDate)) else "-"
            val durStr = formatDuration(b.durationSec)
            val who = if (b.contactName != null) "${b.contactName} (${b.number})" else b.number
            DetailRow(
                title = "#${idx + 1}  $who  (${b.total})",
                subtitle = "${s.incoming}: ${b.incoming} • ${s.outgoing}: ${b.outgoing} • ${s.missed}: ${b.missed} • $durStr • $last",
                pdfLine = "• #${idx + 1} $who | Total:${b.total} (IN:${b.incoming}/OUT:${b.outgoing}/MISS:${b.missed}) | $durStr"
            )
        }
    }

    private fun loadSms(s: UiStrings, maxRows: Int, dateRange: DateRangeSpec = DateRangeSpec.ALL): List<DetailRow> {
        val list = mutableListOf<DetailRow>()
        val sdf = SimpleDateFormat("dd/MM/yy HH:mm", Locale.getDefault())
        val contactMap = buildContactLookupMap()
        try {
            cr.query(
                Telephony.Sms.CONTENT_URI,
                arrayOf(Telephony.Sms.ADDRESS, Telephony.Sms.BODY, Telephony.Sms.DATE),
                null, null,
                Telephony.Sms.DATE + " DESC"
            )?.use {
                var c = 0
                while (it.moveToNext() && c < maxRows) {
                    val timeMs = it.getLong(2)
                    if (!dateRange.matches(timeMs)) continue
                    val addr = it.getString(0) ?: s.unknown
                    val savedName = contactMap[normalizePhoneKey(addr)]
                    val displayWho = if (savedName != null) "$savedName ($addr)" else addr
                    val body = it.getString(1)?.replace("\n", " ") ?: ""
                    val date = sdf.format(Date(timeMs))
                    list.add(
                        DetailRow(
                            title = "$displayWho  •  $date",
                            subtitle = body,
                            pdfLine = "• $displayWho ($date): ${body.take(70)}"
                        )
                    )
                    c++
                }
            }
        } catch (_: SecurityException) {
            return listOf(DetailRow(s.permDeniedText, "READ_SMS", s.permDeniedText))
        } catch (e: Exception) {
            return listOf(DetailRow(e.message ?: s.noRecords, "", s.noRecords))
        }
        return if (list.isEmpty()) listOf(DetailRow(s.noRecords, "", s.noRecords)) else list
    }

    private fun getLaunchableAppsRaw(): List<Triple<String, String, String>> {
        return try {
            val mainIntent = Intent(Intent.ACTION_MAIN, null).apply {
                addCategory(Intent.CATEGORY_LAUNCHER)
            }
            val resolved = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.queryIntentActivities(mainIntent, PackageManager.ResolveInfoFlags.of(0L))
            } else {
                @Suppress("DEPRECATION")
                pm.queryIntentActivities(mainIntent, 0)
            }
            val sdf = SimpleDateFormat("dd/MM/yy", Locale.getDefault())
            resolved.map { info ->
                val label = info.loadLabel(pm).toString()
                val pkg = info.activityInfo.packageName
                val meta = try {
                    val pi = pm.getPackageInfo(pkg, 0)
                    val ver = pi.versionName ?: "-"
                    val installed = sdf.format(Date(pi.firstInstallTime))
                    "v$ver • $installed"
                } catch (_: Exception) {
                    ""
                }
                Triple(label, pkg, meta)
            }.distinctBy { it.second }.sortedBy { it.first.lowercase(Locale.ROOT) }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun loadApps(s: UiStrings): List<DetailRow> {
        val apps = getLaunchableAppsRaw()
        if (apps.isEmpty()) return listOf(DetailRow(s.noRecords, "", s.noRecords))
        return apps.map { (label, pkg, meta) ->
            DetailRow(
                title = label,
                subtitle = if (meta.isEmpty()) pkg else "$pkg • $meta",
                pdfLine = "• $label ($pkg) $meta"
            )
        }
    }

    private fun loadImages(
        s: UiStrings,
        onlyScreenshots: Boolean,
        maxRows: Int,
        dateRange: DateRangeSpec = DateRangeSpec.ALL
    ): List<DetailRow> {
        val list = mutableListOf<DetailRow>()
        val sdf = SimpleDateFormat("dd/MM/yy HH:mm", Locale.getDefault())
        val pathCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Images.Media.RELATIVE_PATH
        } else {
            MediaStore.Images.Media.BUCKET_DISPLAY_NAME
        }
        try {
            cr.query(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                arrayOf(
                    MediaStore.Images.Media._ID,
                    MediaStore.Images.Media.DISPLAY_NAME,
                    MediaStore.Images.Media.BUCKET_DISPLAY_NAME,
                    MediaStore.Images.Media.SIZE,
                    MediaStore.Images.Media.DATE_ADDED,
                    pathCol
                ),
                null, null,
                MediaStore.Images.Media.DATE_ADDED + " DESC"
            )?.use {
                while (it.moveToNext() && list.size < maxRows) {
                    val timeMs = it.getLong(4) * 1000L
                    if (!dateRange.matches(timeMs)) continue
                    val id = it.getLong(0)
                    val name = it.getString(1) ?: s.unknown
                    val album = it.getString(2) ?: "-"
                    val size = formatSize(it.getLong(3))
                    val date = sdf.format(Date(timeMs))
                    val path = it.getString(5) ?: ""
                    if (onlyScreenshots && !isScreenshotRow(name, path)) continue
                    val uri = Uri.withAppendedPath(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, id.toString()).toString()
                    list.add(
                        DetailRow(
                            title = name,
                            subtitle = "$album • $size • $date",
                            pdfLine = "• $name | $album | $size | $date",
                            mediaUri = uri,
                            isVideo = false
                        )
                    )
                }
            }
        } catch (_: SecurityException) {
            return listOf(DetailRow(s.permDeniedText, "READ_MEDIA_IMAGES", s.permDeniedText))
        } catch (e: Exception) {
            return listOf(DetailRow(e.message ?: s.noRecords, "", s.noRecords))
        }
        return if (list.isEmpty()) listOf(DetailRow(s.noRecords, "", s.noRecords)) else list
    }

    private fun loadVideos(
        s: UiStrings,
        maxRows: Int,
        dateRange: DateRangeSpec = DateRangeSpec.ALL
    ): List<DetailRow> {
        val list = mutableListOf<DetailRow>()
        val sdf = SimpleDateFormat("dd/MM/yy HH:mm", Locale.getDefault())
        try {
            cr.query(
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                arrayOf(
                    MediaStore.Video.Media._ID,
                    MediaStore.Video.Media.DISPLAY_NAME,
                    MediaStore.Video.Media.BUCKET_DISPLAY_NAME,
                    MediaStore.Video.Media.SIZE,
                    MediaStore.Video.Media.DURATION,
                    MediaStore.Video.Media.DATE_ADDED
                ),
                null, null,
                MediaStore.Video.Media.DATE_ADDED + " DESC"
            )?.use {
                while (it.moveToNext() && list.size < maxRows) {
                    val timeMs = it.getLong(5) * 1000L
                    if (!dateRange.matches(timeMs)) continue
                    val id = it.getLong(0)
                    val name = it.getString(1) ?: s.unknown
                    val album = it.getString(2) ?: "-"
                    val size = formatSize(it.getLong(3))
                    val dur = formatDuration(it.getLong(4) / 1000L)
                    val date = sdf.format(Date(timeMs))
                    val uri = Uri.withAppendedPath(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, id.toString()).toString()
                    list.add(
                        DetailRow(
                            title = name,
                            subtitle = "$album • $size • $dur • $date",
                            pdfLine = "• $name | $album | $size | $dur | $date",
                            mediaUri = uri,
                            isVideo = true
                        )
                    )
                }
            }
        } catch (_: SecurityException) {
            return listOf(DetailRow(s.permDeniedText, "READ_MEDIA_VIDEO", s.permDeniedText))
        } catch (e: Exception) {
            return listOf(DetailRow(e.message ?: s.noRecords, "", s.noRecords))
        }
        return if (list.isEmpty()) listOf(DetailRow(s.noRecords, "", s.noRecords)) else list
    }

    private fun loadAccounts(s: UiStrings): List<DetailRow> {
        val accounts = safeGetAccounts()
        if (accounts.isEmpty()) return listOf(DetailRow(s.noRecords, "", s.noRecords))
        return accounts.map { (name, type) ->
            DetailRow(title = name, subtitle = type, pdfLine = "• $name ($type)")
        }
    }

    @SuppressLint("MissingPermission")
    private fun loadSimInfo(s: UiStrings): List<DetailRow> {
        return try {
            val sm = context.getSystemService(Context.TELEPHONY_SUBSCRIPTION_SERVICE) as? SubscriptionManager
            val subs = sm?.activeSubscriptionInfoList
            if (subs.isNullOrEmpty()) {
                listOf(DetailRow(s.noRecords, "", s.noRecords))
            } else {
                subs.map { info ->
                    val slot = info.simSlotIndex + 1
                    val carrier = info.carrierName?.toString() ?: s.unknown
                    val label = info.displayName?.toString() ?: carrier
                    val iso = info.countryIso?.uppercase(Locale.ROOT) ?: "-"
                    val roam = if (info.dataRoaming == SubscriptionManager.DATA_ROAMING_ENABLE) {
                        if (s.isUrdu) "آن" else "ON"
                    } else {
                        if (s.isUrdu) "آف" else "OFF"
                    }
                    val roamLabel = if (s.isUrdu) "رومنگ" else "Roaming"
                    DetailRow(
                        title = "${s.simWord} $slot — $label",
                        subtitle = "$carrier • $iso • $roamLabel: $roam",
                        pdfLine = "• SIM $slot: $label | Carrier: $carrier | Country: $iso | Roaming: $roam"
                    )
                }
            }
        } catch (_: SecurityException) {
            listOf(DetailRow(s.permDeniedText, "READ_PHONE_STATE", s.permDeniedText))
        } catch (e: Exception) {
            listOf(DetailRow(e.message ?: s.noRecords, "", s.noRecords))
        }
    }

    private fun loadRedAlertFallbackInfo(s: UiStrings): List<DetailRow> {
        val mode = if (classifier.isModelLoaded) s.aiModeLoaded else s.aiModeFallback
        return listOf(DetailRow(mode, s.startAiScan, "• Mode: $mode"))
    }

    fun runRedAlertScan(s: UiStrings): Pair<Int, List<DetailRow>> {
        val flagged = mutableListOf<DetailRow>()
        val keywords = listOf("gun", "weapon", "pistol", "rifle", "arms", "nsfw", "xxx", "porn")
        var scanned = 0
        try {
            cr.query(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                arrayOf(MediaStore.Images.Media._ID, MediaStore.Images.Media.DISPLAY_NAME),
                null, null,
                "${MediaStore.Images.Media.DATE_ADDED} DESC"
            )?.use {
                while (it.moveToNext()) {
                    scanned++
                    val id = it.getLong(0)
                    val name = it.getString(1) ?: s.unknown
                    if (classifier.isModelLoaded) {
                        val uri = Uri.withAppendedPath(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, id.toString())
                        try {
                            val bmp = decodeSampledBitmap(uri, 224)
                            if (bmp != null) {
                                val label = classifier.classify(bmp)
                                bmp.recycle()
                                if (label != null) {
                                    flagged.add(DetailRow(name, label, "• $name -> $label"))
                                }
                            }
                        } catch (_: Exception) {
                            // skip unreadable image
                        }
                    } else if (keywords.any { kw -> name.lowercase(Locale.ROOT).contains(kw) }) {
                        val matchLabel = if (s.isUrdu) "کی ورڈ میچ" else "Keyword match"
                        flagged.add(DetailRow(name, matchLabel, "• [KEYWORD] $name"))
                    }
                }
            }
        } catch (_: SecurityException) {
            return 0 to listOf(DetailRow(s.permDeniedText, "READ_MEDIA_IMAGES", s.permDeniedText))
        } catch (e: Exception) {
            return scanned to listOf(DetailRow(e.message ?: s.noRecords, "", s.noRecords))
        }
        return scanned to flagged
    }

    private fun decodeSampledBitmap(uri: Uri, targetSize: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        cr.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        var sample = 1
        while (bounds.outHeight / sample > targetSize * 2 || bounds.outWidth / sample > targetSize * 2) {
            sample *= 2
        }
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        return cr.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
    }

    private fun loadDeviceInfo(s: UiStrings): List<DetailRow> {
        val batIntent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = batIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = batIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val pct = if (level >= 0 && scale > 0) (level * 100) / scale else -1
        val status = batIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val charging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL

        val uptimeSec = SystemClock.elapsedRealtime() / 1000L
        val bootTimeMs = System.currentTimeMillis() - SystemClock.elapsedRealtime()
        val sdf = SimpleDateFormat("dd/MM/yy HH:mm", Locale.getDefault())
        val bootStr = sdf.format(Date(bootTimeMs))

        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        val netCaps = cm?.getNetworkCapabilities(cm.activeNetwork)
        val wifiConnected = netCaps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
        val mobileConnected = netCaps?.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) == true
        val netLabel = when {
            wifiConnected -> if (s.isUrdu) "وائی فائی" else "WiFi"
            mobileConnected -> if (s.isUrdu) "موبائل ڈیٹا" else "Mobile Data"
            else -> if (s.isUrdu) "آف لائن" else "Offline"
        }

        val stat = StatFs(Environment.getDataDirectory().path)
        val freeStorage = formatSize(stat.availableBytes)
        val totalStorage = formatSize(stat.totalBytes)

        val chargeText = if (s.isUrdu) {
            if (charging) "چارج ہو رہا ہے" else "چارج نہیں ہو رہا"
        } else {
            if (charging) "Charging" else "Not charging"
        }

        return listOf(
            DetailRow(if (s.isUrdu) "ماڈل" else "Model", "${Build.MANUFACTURER} ${Build.MODEL}", "• Device: ${Build.MANUFACTURER} ${Build.MODEL}"),
            DetailRow(if (s.isUrdu) "برانڈ / بورڈ" else "Brand / Board", "${Build.BRAND} / ${Build.BOARD}", "• Brand: ${Build.BRAND} (${Build.BOARD})"),
            DetailRow(if (s.isUrdu) "اینڈرائیڈ" else "Android", "${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT})", "• Android: ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT})"),
            DetailRow(if (s.isUrdu) "بیٹری" else "Battery", if (pct >= 0) "$pct% ($chargeText)" else "-", "• Battery: $pct%"),
            DetailRow(if (s.isUrdu) "نیٹ ورک" else "Network", netLabel, "• Network: $netLabel"),
            DetailRow(if (s.isUrdu) "بوٹ ٹائم" else "Boot Time", "$bootStr (${formatDuration(uptimeSec)})", "• Boot Time: $bootStr"),
            DetailRow(if (s.isUrdu) "اسٹوریج" else "Storage", if (s.isUrdu) "$freeStorage خالی / $totalStorage کل" else "$freeStorage free / $totalStorage total", "• Storage: $freeStorage / $totalStorage"),
            DetailRow("IMEI", s.restrictedAndroid10, "• IMEI: ${s.restrictedAndroid10}")
        )
    }

    private fun signalQualityLabel(dbm: Int, s: UiStrings): String {
        return when {
            dbm >= -85 -> if (s.isUrdu) "بہترین" else "Excellent"
            dbm >= -100 -> if (s.isUrdu) "اچھا" else "Good"
            dbm >= -112 -> if (s.isUrdu) "درمیانہ" else "Fair"
            else -> if (s.isUrdu) "کمزور" else "Poor"
        }
    }

    @SuppressLint("MissingPermission")
    private fun countCells(): Int {
        return try {
            val tm = context.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager
            tm?.allCellInfo?.size ?: 0
        } catch (_: Exception) {
            0
        }
    }

    @SuppressLint("MissingPermission")
    private fun loadCellId(s: UiStrings): List<DetailRow> {
        val list = mutableListOf<DetailRow>()
        val sdf = SimpleDateFormat("dd/MM/yy HH:mm", Locale.getDefault())
        try {
            val tm = context.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager
                ?: return listOf(DetailRow(s.noRecords, "", s.noRecords))
            val opName = tm.networkOperatorName.takeIf { !it.isNullOrBlank() } ?: s.unknown
            val opCode = tm.networkOperator.takeIf { !it.isNullOrBlank() } ?: "-"
            list.add(
                DetailRow(
                    title = if (s.isUrdu) "نیٹ ورک آپریٹر: $opName" else "Operator: $opName",
                    subtitle = "MCC+MNC: $opCode",
                    pdfLine = "• Operator: $opName (MCC+MNC: $opCode)"
                )
            )
            val cells = tm.allCellInfo
            val arr = try {
                JSONArray(histPrefs.getString("tower_history", "[]"))
            } catch (_: Exception) {
                JSONArray()
            }
            val now = System.currentTimeMillis()
            val seenNow = HashSet<String>()

            if (!cells.isNullOrEmpty()) {
                cells.forEachIndexed { idx, cell ->
                    val tag = if (cell.isRegistered) {
                        if (s.isUrdu) "فعال" else "Serving"
                    } else {
                        if (s.isUrdu) "قریبی" else "Neighbor"
                    }
                    var rowTitle = ""
                    var rowSub = ""
                    var pdf = ""
                    var uniqueKey = ""
                    when (cell) {
                        is CellInfoLte -> {
                            val id = cell.cellIdentity
                            val ss = cell.cellSignalStrength
                            val mcc = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) id.mccString ?: "-" else "-"
                            val mnc = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) id.mncString ?: "-" else "-"
                            val q = signalQualityLabel(ss.dbm, s)
                            uniqueKey = "LTE:${id.ci}:${id.tac}"
                            rowTitle = "#${idx + 1} LTE [$tag] • CI: ${id.ci}"
                            rowSub = "TAC: ${id.tac} • PCI: ${id.pci} • $mcc/$mnc • ${ss.dbm} dBm (ASU ${ss.asuLevel}, $q)"
                            pdf = "• LTE [$tag] CI:${id.ci} TAC:${id.tac} PCI:${id.pci} ($mcc/$mnc) ${ss.dbm}dBm ($q)"
                        }
                        is CellInfoGsm -> {
                            val id = cell.cellIdentity
                            val ss = cell.cellSignalStrength
                            val q = signalQualityLabel(ss.dbm, s)
                            uniqueKey = "GSM:${id.cid}:${id.lac}"
                            rowTitle = "#${idx + 1} GSM [$tag] • CID: ${id.cid}"
                            rowSub = "LAC: ${id.lac} • ARFCN: ${id.arfcn} • ${ss.dbm} dBm (ASU ${ss.asuLevel}, $q)"
                            pdf = "• GSM [$tag] CID:${id.cid} LAC:${id.lac} ${ss.dbm}dBm ($q)"
                        }
                        is CellInfoWcdma -> {
                            val id = cell.cellIdentity
                            val ss = cell.cellSignalStrength
                            val q = signalQualityLabel(ss.dbm, s)
                            uniqueKey = "WCDMA:${id.cid}:${id.lac}"
                            rowTitle = "#${idx + 1} WCDMA [$tag] • CID: ${id.cid}"
                            rowSub = "LAC: ${id.lac} • PSC: ${id.psc} • ${ss.dbm} dBm (ASU ${ss.asuLevel}, $q)"
                            pdf = "• WCDMA [$tag] CID:${id.cid} LAC:${id.lac} PSC:${id.psc} ${ss.dbm}dBm ($q)"
                        }
                        else -> {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && cell is CellInfoNr) {
                                val id = cell.cellIdentity as? android.telephony.CellIdentityNr
                                val ss = cell.cellSignalStrength as? android.telephony.CellSignalStrengthNr
                                if (id != null) {
                                    val dbm = ss?.dbm ?: -99
                                    val q = signalQualityLabel(dbm, s)
                                    uniqueKey = "5G:${id.nci}:${id.tac}"
                                    rowTitle = "#${idx + 1} 5G NR [$tag] • NCI: ${id.nci}"
                                    rowSub = "TAC: ${id.tac} • PCI: ${id.pci} • $dbm dBm ($q)"
                                    pdf = "• 5G NR [$tag] NCI:${id.nci} TAC:${id.tac} PCI:${id.pci} ${dbm}dBm ($q)"
                                }
                            }
                        }
                    }
                    if (rowTitle.isNotEmpty()) {
                        list.add(DetailRow(rowTitle, rowSub, pdf))
                        if (seenNow.add(uniqueKey)) {
                            val obj = JSONObject().apply {
                                put("k", uniqueKey)
                                put("t", rowTitle.replace("#${idx + 1} ", ""))
                                put("s", rowSub)
                                put("ts", now)
                            }
                            arr.put(obj)
                        }
                    }
                }
                // Keep latest 80 tower history entries
                val trimmed = JSONArray()
                val start = (arr.length() - 80).coerceAtLeast(0)
                for (i in start until arr.length()) trimmed.put(arr.get(i))
                histPrefs.edit().putString("tower_history", trimmed.toString()).apply()
            }

            // Append recorded tower history
            val savedArr = try {
                JSONArray(histPrefs.getString("tower_history", "[]"))
            } catch (_: Exception) {
                JSONArray()
            }
            if (savedArr.length() > 0) {
                list.add(
                    DetailRow(
                        title = if (s.isUrdu) "محفوظ شدہ ٹاور ہسٹری (${savedArr.length()})" else "Recorded Tower History (${savedArr.length()})",
                        subtitle = if (s.isUrdu) "فون جن ٹاورز کی رینج میں رہا" else "Cell towers logged across scans",
                        pdfLine = "--- TOWER HISTORY (${savedArr.length()}) ---"
                    )
                )
                for (i in savedArr.length() - 1 downTo 0) {
                    val o = savedArr.getJSONObject(i)
                    val ts = sdf.format(Date(o.optLong("ts", now)))
                    val t = o.optString("t", "")
                    val sub = o.optString("s", "")
                    list.add(
                        DetailRow(
                            title = "$t  •  $ts",
                            subtitle = sub,
                            pdfLine = "• [$ts] $t | $sub"
                        )
                    )
                }
            }
        } catch (_: SecurityException) {
            return listOf(DetailRow(s.permDeniedText, "ACCESS_FINE_LOCATION / READ_PHONE_STATE", s.permDeniedText))
        } catch (e: Exception) {
            return listOf(DetailRow(e.message ?: s.noRecords, "", s.noRecords))
        }
        return list
    }

    @SuppressLint("MissingPermission")
    fun getBestLocationSnapshot(): LocationSnapshot? {
        return try {
            val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return null
            val providers = listOf(
                LocationManager.GPS_PROVIDER,
                LocationManager.NETWORK_PROVIDER,
                LocationManager.PASSIVE_PROVIDER
            )
            var best: Location? = null
            for (p in providers) {
                val loc = try { lm.getLastKnownLocation(p) } catch (_: Exception) { null }
                if (loc != null && (best == null || loc.accuracy < best.accuracy)) {
                    best = loc
                }
            }
            val found = best ?: return null
            val addr = try {
                @Suppress("DEPRECATION")
                val res = Geocoder(context, Locale.getDefault()).getFromLocation(found.latitude, found.longitude, 1)
                res?.firstOrNull()?.getAddressLine(0)
            } catch (_: Exception) {
                null
            }
            val snap = LocationSnapshot(
                lat = found.latitude,
                lng = found.longitude,
                accuracyM = found.accuracy,
                altitudeM = found.altitude,
                provider = found.provider ?: "gps",
                timeMs = found.time,
                address = addr
            )
            saveLocationSnapshot(snap)
            snap
        } catch (_: SecurityException) {
            null
        } catch (_: Exception) {
            null
        }
    }

    private fun saveLocationSnapshot(snap: LocationSnapshot) {
        try {
            val arr = JSONArray(histPrefs.getString("loc_history", "[]"))
            val last = if (arr.length() > 0) arr.getJSONObject(arr.length() - 1) else null
            val samePlace = last != null &&
                kotlin.math.abs(last.optDouble("lat") - snap.lat) < 0.0002 &&
                kotlin.math.abs(last.optDouble("lng") - snap.lng) < 0.0002
            if (!samePlace) {
                arr.put(JSONObject().apply {
                    put("lat", snap.lat)
                    put("lng", snap.lng)
                    put("acc", snap.accuracyM.toDouble())
                    put("alt", snap.altitudeM)
                    put("prov", snap.provider)
                    put("ts", snap.timeMs)
                    put("addr", snap.address ?: "")
                })
                val trimmed = JSONArray()
                val start = (arr.length() - 60).coerceAtLeast(0)
                for (i in start until arr.length()) trimmed.put(arr.get(i))
                histPrefs.edit().putString("loc_history", trimmed.toString()).apply()
            }
        } catch (_: Exception) {}
    }

    fun getLocationHistory(): List<LocationSnapshot> {
        val list = mutableListOf<LocationSnapshot>()
        val current = getBestLocationSnapshot()
        if (current != null) list.add(current)

        try {
            val arr = JSONArray(histPrefs.getString("loc_history", "[]"))
            for (i in arr.length() - 1 downTo 0) {
                val o = arr.getJSONObject(i)
                val snap = LocationSnapshot(
                    lat = o.optDouble("lat"),
                    lng = o.optDouble("lng"),
                    accuracyM = o.optDouble("acc", 20.0).toFloat(),
                    altitudeM = o.optDouble("alt", 0.0),
                    provider = o.optString("prov", "history"),
                    timeMs = o.optLong("ts", 0L),
                    address = o.optString("addr", "").ifBlank { null }
                )
                if (list.none { kotlin.math.abs(it.lat - snap.lat) < 0.0002 && kotlin.math.abs(it.lng - snap.lng) < 0.0002 }) {
                    list.add(snap)
                }
            }
        } catch (_: Exception) {}

        // Also extract EXIF GPS tags from recent Camera/Gallery photos (where this phone has been)
        try {
            cr.query(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                arrayOf(MediaStore.Images.Media._ID, MediaStore.Images.Media.DATE_ADDED),
                null, null,
                "${MediaStore.Images.Media.DATE_ADDED} DESC"
            )?.use { cursor ->
                var checked = 0
                while (cursor.moveToNext() && checked < 60 && list.size < 40) {
                    checked++
                    val id = cursor.getLong(0)
                    val dateMs = cursor.getLong(1) * 1000L
                    val uri = Uri.withAppendedPath(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, id.toString())
                    try {
                        cr.openInputStream(uri)?.use { stream ->
                            val exif = ExifInterface(stream)
                            val latLong = FloatArray(2)
                            if (exif.getLatLong(latLong)) {
                                val lat = latLong[0].toDouble()
                                val lng = latLong[1].toDouble()
                                if (list.none { kotlin.math.abs(it.lat - lat) < 0.0005 && kotlin.math.abs(it.lng - lng) < 0.0005 }) {
                                    list.add(
                                        LocationSnapshot(
                                            lat = lat,
                                            lng = lng,
                                            accuracyM = 25f,
                                            altitudeM = exif.getAltitude(0.0),
                                            provider = "Photo EXIF",
                                            timeMs = dateMs,
                                            address = null
                                        )
                                    )
                                }
                            }
                        }
                    } catch (_: Exception) {}
                }
            }
        } catch (_: Exception) {}

        return list
    }

    private fun loadLocationInfo(s: UiStrings): List<DetailRow> {
        val history = try {
            getLocationHistory()
        } catch (_: SecurityException) {
            return listOf(DetailRow(s.permDeniedText, "ACCESS_FINE_LOCATION", s.permDeniedText))
        }
        if (history.isEmpty()) {
            return listOf(DetailRow(s.noLocationFound, "GPS / Network", "• ${s.noLocationFound}"))
        }
        val sdf = SimpleDateFormat("dd/MM/yy HH:mm", Locale.getDefault())
        val rows = mutableListOf<DetailRow>()
        val latest = history.first()
        val latStr = String.format(Locale.US, "%.6f", latest.lat)
        val lngStr = String.format(Locale.US, "%.6f", latest.lng)
        val mapUrl = "https://maps.google.com/?q=$latStr,$lngStr"

        rows.add(DetailRow(if (s.isUrdu) "موجودہ / آخری لوکیشن" else "Current / Latest Location", "$latStr, $lngStr", "• Latest: $latStr, $lngStr"))
        if (!latest.address.isNullOrBlank()) {
            rows.add(DetailRow(if (s.isUrdu) "پتہ (Address)" else "Address", latest.address, "• Address: ${latest.address}"))
        }
        rows.add(DetailRow(if (s.isUrdu) "میپ لنک" else "Map Link", mapUrl, "• Map: $mapUrl"))

        rows.add(
            DetailRow(
                title = if (s.isUrdu) "لوکیشن ہسٹری (${history.size} مقامات)" else "Location History (${history.size} points)",
                subtitle = if (s.isUrdu) "فون جن مقامات پر رہا (GPS + تصاویر EXIF)" else "Places visited (GPS + Photo EXIF)",
                pdfLine = "--- LOCATION HISTORY (${history.size}) ---"
            )
        )
        history.forEachIndexed { idx, pt ->
            val pLat = String.format(Locale.US, "%.5f", pt.lat)
            val pLng = String.format(Locale.US, "%.5f", pt.lng)
            val tStr = if (pt.timeMs > 0) sdf.format(Date(pt.timeMs)) else "-"
            val addrPart = if (!pt.address.isNullOrBlank()) " • ${pt.address}" else ""
            rows.add(
                DetailRow(
                    title = "#${idx + 1} $pLat, $pLng (${pt.provider})",
                    subtitle = "$tStr • ±${pt.accuracyM.toInt()}m$addrPart",
                    pdfLine = "• #${idx + 1} [$tStr] $pLat, $pLng (${pt.provider})$addrPart"
                )
            )
        }
        return rows
    }

    private fun countTrashedMedia(): Int {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return 0
        return try {
            val bundle = Bundle().apply {
                putInt(MediaStore.QUERY_ARG_MATCH_TRASHED, MediaStore.MATCH_ONLY)
            }
            cr.query(
                MediaStore.Files.getContentUri("external"),
                arrayOf("_id"),
                bundle,
                null
            )?.use { it.count } ?: 0
        } catch (_: Exception) {
            0
        }
    }

    private fun loadMemoryAndDeletedInfo(s: UiStrings, maxRows: Int): List<DetailRow> {
        val list = mutableListOf<DetailRow>()

        // 1. RAM Info
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        if (am != null) {
            am.getMemoryInfo(memInfo)
            val totalRam = formatSize(memInfo.totalMem)
            val availRam = formatSize(memInfo.availMem)
            val usedPct = if (memInfo.totalMem > 0) (((memInfo.totalMem - memInfo.availMem) * 100) / memInfo.totalMem).toInt() else 0
            list.add(
                DetailRow(
                    title = if (s.isUrdu) "ریم میموری (RAM)" else "RAM Memory",
                    subtitle = if (s.isUrdu) "$availRam دستیاب / $totalRam کل ($usedPct% استعمال)" else "$availRam free / $totalRam total ($usedPct% used)",
                    pdfLine = "• RAM: $availRam free / $totalRam total ($usedPct% used)"
                )
            )
        }

        // 2. Internal Storage Info
        val stat = StatFs(Environment.getDataDirectory().path)
        val totalDisk = stat.totalBytes
        val freeDisk = stat.availableBytes
        val usedDisk = (totalDisk - freeDisk).coerceAtLeast(0L)
        val diskPct = if (totalDisk > 0) ((usedDisk * 100) / totalDisk).toInt() else 0
        list.add(
            DetailRow(
                title = if (s.isUrdu) "اندرونی اسٹوریج" else "Internal Storage",
                subtitle = if (s.isUrdu) "${formatSize(freeDisk)} خالی / ${formatSize(totalDisk)} کل ($diskPct% بھرا)" else "${formatSize(freeDisk)} free / ${formatSize(totalDisk)} total ($diskPct% used)",
                pdfLine = "• Storage: ${formatSize(freeDisk)} free / ${formatSize(totalDisk)} total ($diskPct% used)"
            )
        )

        // 3. Recently Deleted / Trash (Android 11+ MediaStore)
        val sdf = SimpleDateFormat("dd/MM/yy HH:mm", Locale.getDefault())
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            var trashedCount = 0
            try {
                val bundle = Bundle().apply {
                    putInt(MediaStore.QUERY_ARG_MATCH_TRASHED, MediaStore.MATCH_ONLY)
                    putStringArray(
                        android.content.ContentResolver.QUERY_ARG_SORT_COLUMNS,
                        arrayOf(MediaStore.MediaColumns.DATE_MODIFIED)
                    )
                    putInt(
                        android.content.ContentResolver.QUERY_ARG_SORT_DIRECTION,
                        android.content.ContentResolver.QUERY_SORT_DIRECTION_DESCENDING
                    )
                }
                cr.query(
                    MediaStore.Files.getContentUri("external"),
                    arrayOf(
                        MediaStore.MediaColumns.DISPLAY_NAME,
                        MediaStore.MediaColumns.SIZE,
                        MediaStore.MediaColumns.MIME_TYPE,
                        MediaStore.MediaColumns.DATE_MODIFIED
                    ),
                    bundle,
                    null
                )?.use {
                    while (it.moveToNext() && trashedCount < maxRows) {
                        val name = it.getString(0) ?: s.unknown
                        val size = formatSize(it.getLong(1))
                        val mime = it.getString(2) ?: "-"
                        val date = sdf.format(Date(it.getLong(3) * 1000L))
                        list.add(
                            DetailRow(
                                title = if (s.isUrdu) "[حذف شدہ] $name" else "[TRASHED] $name",
                                subtitle = "$mime • $size • $date",
                                pdfLine = "• [TRASHED] $name | $mime | $size | $date"
                            )
                        )
                        trashedCount++
                    }
                }
                if (trashedCount == 0) {
                    list.add(
                        DetailRow(
                            title = if (s.isUrdu) "ٹریش / حالیہ حذف شدہ فائلیں: 0" else "Trash / Recently Deleted: 0",
                            subtitle = if (s.isUrdu) "کوئی حالیہ حذف شدہ میڈیا فائل نہیں ملی۔" else "No recently deleted media files in system Trash.",
                            pdfLine = "• Trash / Recently Deleted: 0 files"
                        )
                    )
                }
            } catch (_: SecurityException) {
                list.add(DetailRow(s.permDeniedText, "READ_MEDIA_IMAGES / VIDEO", s.permDeniedText))
            } catch (e: Exception) {
                list.add(DetailRow(e.message ?: s.noRecords, "", s.noRecords))
            }
        } else {
            list.add(
                DetailRow(
                    title = if (s.isUrdu) "سسٹم ٹریش (Android 11+)" else "System Trash (Android 11+)",
                    subtitle = if (s.isUrdu) "اینڈرائیڈ 10 یا کم پر سسٹم ٹریش دستیاب نہیں۔" else "System media Trash requires Android 11+.",
                    pdfLine = "• System Trash: requires Android 11+"
                )
            )
        }

        // 4. Non-root transparency note
        list.add(
            DetailRow(
                title = if (s.isUrdu) "مستقل حذف شدہ ڈیٹا نوٹ" else "Permanent Deleted Data Note",
                subtitle = if (s.isUrdu) "بغیر Root کے Android سیکیورٹی مستقل مٹائے گئے بلاکس تک رسائی نہیں دیتی۔" else "Without root, Android OS blocks raw recovery of permanently erased storage blocks.",
                pdfLine = "• Note: Non-rooted Android restricts raw block recovery of permanently erased data."
            )
        )
        return list
    }

    private fun formatSize(bytes: Long): String {
        if (bytes < 1024) return "$bytes B"
        val kb = bytes / 1024.0
        if (kb < 1024) return String.format(Locale.US, "%.1f KB", kb)
        val mb = kb / 1024.0
        if (mb < 1024) return String.format(Locale.US, "%.1f MB", mb)
        return String.format(Locale.US, "%.2f GB", mb / 1024.0)
    }

    private fun formatDuration(totalSec: Long): String {
        val h = totalSec / 3600
        val m = (totalSec % 3600) / 60
        val s = totalSec % 60
        return when {
            h > 0 -> "${h}h ${m}m"
            m > 0 -> "${m}m ${s}s"
            else -> "${s}s"
        }
    }
}
