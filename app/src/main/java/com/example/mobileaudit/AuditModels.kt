package com.example.mobileaudit

enum class RecordType(
    val iconRes: Int,
    val accentColorRes: Int,
    val accentBgRes: Int
) {
    CONTACTS(R.drawable.ic_contacts, R.color.accent_contacts, R.color.accent_contacts_bg),
    CALL_LOGS(R.drawable.ic_call_log, R.color.accent_calls, R.color.accent_calls_bg),
    CALL_ANALYSIS(R.drawable.ic_cdr, R.color.accent_cdr, R.color.accent_cdr_bg),
    SMS(R.drawable.ic_sms, R.color.accent_sms, R.color.accent_sms_bg),
    APPS(R.drawable.ic_apps, R.color.accent_apps, R.color.accent_apps_bg),
    IMAGES(R.drawable.ic_image, R.color.accent_images, R.color.accent_images_bg),
    VIDEOS(R.drawable.ic_video, R.color.accent_videos, R.color.accent_videos_bg),
    SCREENSHOTS(R.drawable.ic_screenshot, R.color.accent_screenshots, R.color.accent_screenshots_bg),
    ACCOUNTS(R.drawable.ic_account, R.color.accent_accounts, R.color.accent_accounts_bg),
    SIM(R.drawable.ic_sim, R.color.accent_sim, R.color.accent_sim_bg),
    CELL_ID(R.drawable.ic_cell_tower, R.color.accent_cell, R.color.accent_cell_bg),
    LOCATION_MAP(R.drawable.ic_location, R.color.accent_location, R.color.accent_location_bg),
    MEMORY_DELETED(R.drawable.ic_memory, R.color.accent_memory, R.color.accent_memory_bg),
    RED_ALERT(R.drawable.ic_warning, R.color.accent_red_alert, R.color.accent_red_alert_bg),
    DEVICE(R.drawable.ic_device, R.color.accent_device, R.color.accent_device_bg)
}

data class DetailRow(
    val title: String,
    val subtitle: String,
    val pdfLine: String,
    val mediaUri: String? = null,
    val isVideo: Boolean = false
)

data class CdrBucket(
    val number: String,
    var contactName: String? = null,
    var total: Int = 0,
    var incoming: Int = 0,
    var outgoing: Int = 0,
    var missed: Int = 0,
    var durationSec: Long = 0L,
    var lastDate: Long = 0L
)

data class LocationSnapshot(
    val lat: Double,
    val lng: Double,
    val accuracyM: Float,
    val altitudeM: Double,
    val provider: String,
    val timeMs: Long,
    val address: String?
)

data class DateRangeSpec(
    val startMs: Long = 0L,
    val endMs: Long = Long.MAX_VALUE,
    val label: String = "All"
) {
    fun matches(timeMs: Long): Boolean {
        if (startMs <= 0L && endMs == Long.MAX_VALUE) return true
        return timeMs in startMs..endMs
    }

    companion object {
        val ALL = DateRangeSpec(0L, Long.MAX_VALUE, "All")

        fun today(): DateRangeSpec {
            val cal = java.util.Calendar.getInstance()
            cal.set(java.util.Calendar.HOUR_OF_DAY, 0)
            cal.set(java.util.Calendar.MINUTE, 0)
            cal.set(java.util.Calendar.SECOND, 0)
            cal.set(java.util.Calendar.MILLISECOND, 0)
            return DateRangeSpec(cal.timeInMillis, Long.MAX_VALUE, "Today")
        }

        fun days(n: Int): DateRangeSpec {
            val now = System.currentTimeMillis()
            return DateRangeSpec(now - n.toLong() * 24 * 3600 * 1000, now, "${n}d")
        }
    }
}
