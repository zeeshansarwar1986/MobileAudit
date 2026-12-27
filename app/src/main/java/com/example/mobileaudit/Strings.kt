package com.example.mobileaudit

data class UiStrings(
    val isUrdu: Boolean,
    val offlineSecure: String,
    val langToggle: String,
    val about: String,
    val appTitle: String,
    val appSubtitle: String,
    val selectedFmt: (Int, Int) -> String,
    val selectRecordsTitle: String,
    val selectAll: String,
    val removeAll: String,
    val tapHint: String,
    val makePdfFmt: (Int) -> String,
    val selectAtLeastOne: String,
    val share: String,
    val scan: String,
    val detailBtn: String,
    val ready: String,
    val scanning: String,
    val generatingPdf: String,
    val pdfSavedFmt: (String) -> String,
    val pdfFailed: String,
    val noShareApp: String,
    val permRequired: String,
    val searchHint: String,
    val close: String,
    val startAiScan: String,
    val noRecords: String,
    val consentTitle: String,
    val consentBody: String,
    val agencyName: String,
    val agencyPhone: String,
    val agencyVersion: String,
    val aboutClose: String,
    val aiModeLoaded: String,
    val aiModeFallback: String,
    val aiScanRunning: String,
    val aiScanDoneFmt: (Int, Int) -> String,
    val aiNoFlagged: String,
    val restrictedAndroid10: String,
    val unknown: String,
    val incoming: String,
    val outgoing: String,
    val missed: String,
    val otherCall: String,
    val recordsWord: String,
    val numbersWord: String,
    val appsWord: String,
    val imagesWord: String,
    val videosWord: String,
    val shotsWord: String,
    val accountsWord: String,
    val simWord: String,
    val towersWord: String,
    val gpsWord: String,
    val trashWord: String,
    val aiScanWord: String,
    val openInMaps: String,
    val noLocationFound: String,
    val noMapApp: String,
    val titleFor: (RecordType) -> String,
    val pdfSectionTitleFor: (RecordType) -> String,
    val shortDescFor: (RecordType) -> String,
    val permDeniedText: String
)

object AppStrings {
    val EN = UiStrings(
        isUrdu = false,
        offlineSecure = "Fully offline & secure",
        langToggle = "اردو",
        about = "About",
        appTitle = "Mobile Audit",
        appSubtitle = "Local scan & PDF report",
        selectedFmt = { sel, total -> "$sel / $total selected" },
        selectRecordsTitle = "Select records for PDF",
        selectAll = "Select all",
        removeAll = "Remove all",
        tapHint = "Tap tile for detail • Checkbox for PDF",
        makePdfFmt = { count -> "Make PDF ($count)" },
        selectAtLeastOne = "Select at least one record",
        share = "Share",
        scan = "Scan",
        detailBtn = "Detail",
        ready = "Ready — all data stays on this phone",
        scanning = "Scanning device records...",
        generatingPdf = "Generating PDF report...",
        pdfSavedFmt = { name -> "Saved: Downloads/$name" },
        pdfFailed = "Failed to save PDF. Please try again.",
        noShareApp = "No app available to share PDF",
        permRequired = "Please grant the requested permissions",
        searchHint = "Search records...",
        close = "Close",
        startAiScan = "Start Red Alert Scan",
        noRecords = "No records found.",
        consentTitle = "Offline Privacy & Consent",
        consentBody = "Use this app only on your own phone or with the owner's clear permission. All contacts, calls, messages, apps, media, accounts, SIM, and device data stay on this device only. Nothing is uploaded anywhere. Sharing happens only when you tap Share.",
        agencyName = "Zeeshan Software Solution",
        agencyPhone = "00923007487676",
        agencyVersion = "Version 5.0 (TFLite + Map + Cell ID)",
        aboutClose = "OK",
        aiModeLoaded = "TFLite AI Vision model active",
        aiModeFallback = "Metadata keyword scan (add red_alert_model.tflite in assets/ for AI Vision)",
        aiScanRunning = "Scanning gallery images...",
        aiScanDoneFmt = { scanned, flagged -> "Scanned: $scanned • Flagged: $flagged" },
        aiNoFlagged = "No flagged images found.",
        restrictedAndroid10 = "Restricted on Android 10+",
        unknown = "Unknown",
        incoming = "IN",
        outgoing = "OUT",
        missed = "MISSED",
        otherCall = "OTHER",
        recordsWord = "records",
        numbersWord = "numbers",
        appsWord = "apps",
        imagesWord = "images",
        videosWord = "videos",
        shotsWord = "shots",
        accountsWord = "accounts",
        simWord = "SIM",
        towersWord = "towers",
        gpsWord = "GPS",
        trashWord = "deleted",
        aiScanWord = "AI scan",
        openInMaps = "Open in Maps",
        noLocationFound = "No cached GPS/network location yet. Turn on Location & tap Scan.",
        noMapApp = "No map app installed on this device",
        titleFor = { type ->
            when (type) {
                RecordType.CONTACTS -> "Contacts"
                RecordType.CALL_LOGS -> "Call Logs"
                RecordType.CALL_ANALYSIS -> "Call Analysis"
                RecordType.SMS -> "SMS"
                RecordType.APPS -> "Installed Apps"
                RecordType.IMAGES -> "Images"
                RecordType.VIDEOS -> "Videos"
                RecordType.SCREENSHOTS -> "Screenshots"
                RecordType.ACCOUNTS -> "Accounts"
                RecordType.SIM -> "SIM 1 / 2"
                RecordType.CELL_ID -> "Cell ID"
                RecordType.LOCATION_MAP -> "Location"
                RecordType.MEMORY_DELETED -> "Memory / Bin"
                RecordType.RED_ALERT -> "Red Alert"
                RecordType.DEVICE -> "Device"
            }
        },
        pdfSectionTitleFor = { type ->
            when (type) {
                RecordType.CONTACTS -> "CONTACTS"
                RecordType.CALL_LOGS -> "CALL LOGS"
                RecordType.CALL_ANALYSIS -> "CALL ANALYSIS (CDR STYLE)"
                RecordType.SMS -> "SMS MESSAGES"
                RecordType.APPS -> "INSTALLED APPS"
                RecordType.IMAGES -> "IMAGES"
                RecordType.VIDEOS -> "VIDEOS"
                RecordType.SCREENSHOTS -> "SCREENSHOTS"
                RecordType.ACCOUNTS -> "ACCOUNTS / GMAIL"
                RecordType.SIM -> "SIM 1 / SIM 2"
                RecordType.CELL_ID -> "CELL ID & TOWERS"
                RecordType.LOCATION_MAP -> "LOCATION & MAP COORDINATES"
                RecordType.MEMORY_DELETED -> "MEMORY & DELETED (TRASH) DATA"
                RecordType.RED_ALERT -> "RED ALERT SCAN"
                RecordType.DEVICE -> "DEVICE STATUS"
            }
        },
        shortDescFor = { type ->
            when (type) {
                RecordType.CONTACTS -> "Names & numbers"
                RecordType.CALL_LOGS -> "Type, date, time"
                RecordType.CALL_ANALYSIS -> "CDR call ranking"
                RecordType.SMS -> "Full message text"
                RecordType.APPS -> "Package & version"
                RecordType.IMAGES -> "Album, date, size"
                RecordType.VIDEOS -> "Size & duration"
                RecordType.SCREENSHOTS -> "Captured screens"
                RecordType.ACCOUNTS -> "Google & device"
                RecordType.SIM -> "Carrier & slot info"
                RecordType.CELL_ID -> "Tower ID, LAC, dBm"
                RecordType.LOCATION_MAP -> "GPS + Map view"
                RecordType.MEMORY_DELETED -> "RAM, Storage, Trash"
                RecordType.RED_ALERT -> "AI / keyword scan"
                RecordType.DEVICE -> "Battery, WiFi, OS"
            }
        },
        permDeniedText = "Permission not granted"
    )

    val UR = UiStrings(
        isUrdu = true,
        offlineSecure = "مکمل آف لائن اور محفوظ",
        langToggle = "English",
        about = "تعارف",
        appTitle = "موبائل آڈٹ",
        appSubtitle = "مقامی اسکین اور پی ڈی ایف رپورٹ",
        selectedFmt = { sel, total -> "$sel / $total منتخب" },
        selectRecordsTitle = "پی ڈی ایف کے لیے ریکارڈ منتخب کریں",
        selectAll = "سب منتخب",
        removeAll = "سب ہٹائیں",
        tapHint = "تفصیل کے لیے کارڈ • پی ڈی ایف کے لیے چیک باکس",
        makePdfFmt = { count -> "پی ڈی ایف بنائیں ($count)" },
        selectAtLeastOne = "کم از کم ایک ریکارڈ منتخب کریں",
        share = "شیئر",
        scan = "اسکین",
        detailBtn = "تفصیل",
        ready = "تیار — تمام ڈیٹا صرف اسی فون پر رہتا ہے",
        scanning = "فون کا ریکارڈ اسکین ہو رہا ہے...",
        generatingPdf = "پی ڈی ایف رپورٹ بن رہی ہے...",
        pdfSavedFmt = { name -> "محفوظ ہو گئی: ڈاؤنلوڈز/$name" },
        pdfFailed = "پی ڈی ایف محفوظ نہ ہو سکی۔ دوبارہ کوشش کریں۔",
        noShareApp = "شیئر کرنے کے لیے کوئی ایپ دستیاب نہیں",
        permRequired = "براہِ کرم مطلوبہ اجازتیں (پرمیشن) دیں",
        searchHint = "ریکارڈ تلاش کریں...",
        close = "بند کریں",
        startAiScan = "ریڈ الرٹ اسکین شروع کریں",
        noRecords = "کوئی ریکارڈ نہیں ملا۔",
        consentTitle = "آف لائن رازداری اور اجازت نامہ",
        consentBody = "یہ ایپ صرف اپنے فون پر یا مالک کی واضح اجازت سے استعمال کریں۔ تمام رابطے، کالز، پیغامات، ایپس، تصاویر، ویڈیوز، اسکرین شاٹس، اکاؤنٹس، سم اور ڈیوائس معلومات صرف اسی فون پر رہتی ہیں۔ کچھ بھی کسی سرور پر نہیں بھیجا جاتا۔ شیئر صرف آپ کے بٹن دبانے پر ہوتا ہے۔",
        agencyName = "زیشان سافٹ ویئر سلوشن",
        agencyPhone = "00923007487676",
        agencyVersion = "ورژن 5.0 (AI + میپ + سیل آئی ڈی)",
        aboutClose = "ٹھیک ہے",
        aiModeLoaded = "AI وژن ماڈل فعال ہے",
        aiModeFallback = "میٹا ڈیٹا کی ورڈ اسکین (AI وژن کے لیے assets میں red_alert_model.tflite رکھیں)",
        aiScanRunning = "گیلری تصاویر اسکین ہو رہی ہیں...",
        aiScanDoneFmt = { scanned, flagged -> "اسکین شدہ: $scanned • نشان زدہ: $flagged" },
        aiNoFlagged = "کوئی مشکوک تصویر نہیں ملی۔",
        restrictedAndroid10 = "اینڈرائیڈ 10+ پر محدود",
        unknown = "نامعلوم",
        incoming = "موصولہ",
        outgoing = "کی گئی",
        missed = "مسڈ",
        otherCall = "دیگر",
        recordsWord = "ریکارڈ",
        numbersWord = "نمبر",
        appsWord = "ایپس",
        imagesWord = "تصاویر",
        videosWord = "ویڈیوز",
        shotsWord = "شاٹس",
        accountsWord = "اکاؤنٹس",
        simWord = "سم",
        towersWord = "ٹاورز",
        gpsWord = "جی پی ایس",
        trashWord = "حذف شدہ",
        aiScanWord = "AI اسکین",
        openInMaps = "میپ میں کھولیں",
        noLocationFound = "کوئی لوکیشن نہیں ملی۔ فون کی Location آن کر کے اسکین کریں۔",
        noMapApp = "اس فون میں کوئی میپ ایپ موجود نہیں",
        titleFor = { type ->
            when (type) {
                RecordType.CONTACTS -> "رابطے"
                RecordType.CALL_LOGS -> "کال لاگز"
                RecordType.CALL_ANALYSIS -> "کال تجزیہ"
                RecordType.SMS -> "پیغامات"
                RecordType.APPS -> "ایپس"
                RecordType.IMAGES -> "تصاویر"
                RecordType.VIDEOS -> "ویڈیوز"
                RecordType.SCREENSHOTS -> "اسکرین شاٹس"
                RecordType.ACCOUNTS -> "اکاؤنٹس"
                RecordType.SIM -> "سم 1 / 2"
                RecordType.CELL_ID -> "سیل آئی ڈی"
                RecordType.LOCATION_MAP -> "لوکیشن میپ"
                RecordType.MEMORY_DELETED -> "میموری / حذف"
                RecordType.RED_ALERT -> "ریڈ الرٹ"
                RecordType.DEVICE -> "ڈیوائس"
            }
        },
        pdfSectionTitleFor = { type ->
            when (type) {
                RecordType.CONTACTS -> "CONTACTS"
                RecordType.CALL_LOGS -> "CALL LOGS"
                RecordType.CALL_ANALYSIS -> "CALL ANALYSIS (CDR STYLE)"
                RecordType.SMS -> "SMS MESSAGES"
                RecordType.APPS -> "INSTALLED APPS"
                RecordType.IMAGES -> "IMAGES"
                RecordType.VIDEOS -> "VIDEOS"
                RecordType.SCREENSHOTS -> "SCREENSHOTS"
                RecordType.ACCOUNTS -> "ACCOUNTS / GMAIL"
                RecordType.SIM -> "SIM 1 / SIM 2"
                RecordType.CELL_ID -> "CELL ID & TOWERS"
                RecordType.LOCATION_MAP -> "LOCATION & MAP COORDINATES"
                RecordType.MEMORY_DELETED -> "MEMORY & DELETED (TRASH) DATA"
                RecordType.RED_ALERT -> "RED ALERT SCAN"
                RecordType.DEVICE -> "DEVICE STATUS"
            }
        },
        shortDescFor = { type ->
            when (type) {
                RecordType.CONTACTS -> "نام اور نمبر"
                RecordType.CALL_LOGS -> "قسم، تاریخ، دورانیہ"
                RecordType.CALL_ANALYSIS -> "زیادہ کالز کی ترتیب"
                RecordType.SMS -> "مکمل پیغام اور تاریخ"
                RecordType.APPS -> "پیکیج اور ورژن"
                RecordType.IMAGES -> "البم، تاریخ، سائز"
                RecordType.VIDEOS -> "سائز اور دورانیہ"
                RecordType.SCREENSHOTS -> "محفوظ اسکرین شاٹس"
                RecordType.ACCOUNTS -> "گوگل اور دیگر"
                RecordType.SIM -> "نیٹ ورک اور سلاٹ"
                RecordType.CELL_ID -> "ٹاور، LAC، سگنل"
                RecordType.LOCATION_MAP -> "جی پی ایس اور نقشہ"
                RecordType.MEMORY_DELETED -> "ریم، اسٹوریج، ٹریش"
                RecordType.RED_ALERT -> "AI / کی ورڈ اسکین"
                RecordType.DEVICE -> "بیٹری، WiFi، سسٹم"
            }
        },
        permDeniedText = "پرمیشن نہیں دی گئی"
    )
}
