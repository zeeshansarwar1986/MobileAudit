# Mobile Audit (v5.0) — موبائل آڈٹ

**Agency:** Zeeshan Software Solution (زیشان سافٹ ویئر سلوشن)  
**Support / Phone:** `00923007487676`  
**Package ID:** `com.example.mobileaudit` | **Version:** `5.0` (`versionCode = 5`)  
**Min SDK:** Android 7.0 (`API 24`) | **Target SDK:** Android 14 (`API 34`)

> **Fully Offline & User-Consented:** Every scan, preview, and PDF export runs 100% locally on the device after explicit user-granted runtime permissions. Nothing is uploaded to any server; sharing happens only when the user taps **Share**.

---

## Key Highlights (v5.0)

- **15 Compact Tiles on One Screen (`3×5` Grid):** No endless scrolling — Contacts, Call Logs, Call Analysis (CDR), SMS, Installed Apps, Images, Videos, Screenshots, Accounts, SIM 1/2, **Cell ID**, **Location with Map**, **Memory / Deleted (Trash)**, Red Alert, and Device Info.
- **Antigravity-Inspired UI/UX:** Clean slate/indigo palette with instant **Light / Dark** theme toggle (`values/colors.xml` & `values-night/colors.xml`).
- **Strict 100% Bilingual Toggle:** Switch seamlessly between **100% English (LTR)** and **100% Urdu (RTL)** across every header, tile, modal, search bar, and status message.
- **Searchable Detail Modal + Custom Offline Map:** Tap any card for full searchable records; tap **Location** for a custom offline coordinate pin map ([`OfflineMapView`](app/src/main/java/com/example/mobileaudit/OfflineMapView.kt)) and **Open in Maps**.
- **Selective A4 PDF Generator & Share:** Pick exact tiles via checkboxes, generate a paginated A4 PDF in `Downloads/`, and share via `MediaStore` (API 29+) or `FileProvider` (API 24–28).
- **Compact Phone APK (`14 MB`):** Filtered to `arm64-v8a` & `armeabi-v7a` with compressed native TensorFlow Lite libraries.

---

## All 15 Audit Modules

| # | Module (EN) | ماڈیول (UR) | What It Inspects | Required Runtime Permission |
| :-: | :--- | :--- | :--- | :--- |
| 1 | **Contacts** | رابطے | Saved names & phone numbers | `READ_CONTACTS` |
| 2 | **Call Logs** | کال لاگز | Number, type (`IN`/`OUT`/`MISSED`), date, duration | `READ_CALL_LOG` |
| 3 | **Call Analysis (CDR)** | کال تجزیہ | Numbers ranked by call count + IN/OUT/MISSED + total duration | `READ_CALL_LOG` |
| 4 | **SMS** | پیغامات | Sender, timestamp, full message text | `READ_SMS` |
| 5 | **Installed Apps** | ایپس | Launchable apps, package name, version, install date | None (`<queries>`) |
| 6 | **Images** | تصاویر | Image name, album, size, date | `READ_MEDIA_IMAGES` / `READ_EXTERNAL_STORAGE` |
| 7 | **Videos** | ویڈیوز | Video name, album, size, duration, date | `READ_MEDIA_VIDEO` / `READ_EXTERNAL_STORAGE` |
| 8 | **Screenshots** | اسکرین شاٹس | Dedicated filter for captured screenshots | `READ_MEDIA_IMAGES` / `READ_EXTERNAL_STORAGE` |
| 9 | **Accounts** | اکاؤنٹس | Google / Gmail & device accounts | `GET_ACCOUNTS`, `READ_CONTACTS` |
| 10 | **SIM 1 / 2** | سم 1 / 2 | Slot, carrier, country ISO, roaming status | `READ_PHONE_STATE` |
| 11 | **Cell ID** | سیل آئی ڈی | Serving & neighbor towers (LTE/GSM/WCDMA/5G), CI/CID, TAC/LAC, PCI, dBm | `ACCESS_FINE_LOCATION`, `READ_PHONE_STATE` |
| 12 | **Location** | لوکیشن میپ | GPS/Network lat/lng, accuracy, altitude, address, offline map & Maps intent | `ACCESS_FINE_LOCATION`, `ACCESS_COARSE_LOCATION` |
| 13 | **Memory / Bin** | میموری / حذف | RAM usage, Internal Storage, Android 11+ System Trash / Recently Deleted | `READ_MEDIA_IMAGES`, `READ_MEDIA_VIDEO` / `READ_EXTERNAL_STORAGE` |
| 14 | **Red Alert** | ریڈ الرٹ | TFLite AI Vision (`red_alert_model.tflite`) or metadata keyword scan | `READ_MEDIA_IMAGES` / `READ_EXTERNAL_STORAGE` |
| 15 | **Device** | ڈیوائس | Model, brand, Android OS/SDK, battery %, network, boot time, storage | None |

---

## Documentation

- **[User Manual & Guide (یوزر مینول گائیڈ)](docs/USER_GUIDE.md)** — Installation, ADB & Play Protect notes, step-by-step usage of all 15 tiles, PDF export, and FAQ.
- **[Developer Guide & Upgrade Roadmap (ڈیولپر گائیڈ اور نئے فیچرز)](docs/DEVELOPER_GUIDE.md)** — Architecture, file-by-file reference, TFLite model integration, release signing, and 12 prioritized feature upgrade recommendations.

---

## Build from Source

```bash
git clone https://github.com/zeeshansarwar1986/MobileAudit.git
cd MobileAudit
gradle clean assembleDebug lintDebug --no-daemon
```

APK output: `app/build/outputs/apk/debug/app-debug.apk` (or download prebuilt `MobileAudit-v5.0-compact.apk` from **Releases**).
