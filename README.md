<div align="center">

<img src="docs/screenshots/ic_launcher_audit.png" width="76" alt="Mobile Audit Icon" /> &nbsp;&nbsp;&nbsp; <img src="docs/screenshots/ic_launcher_keygen.png" width="76" alt="MobileAudit KeyGen Icon" />

# Mobile Audit Suite (`v7.0`) + KeyGen (`v1.0`)

**Offline, User-Consented Android Device Inspection, CDR Relationship Graph, AI Vision Scan, Location/Tower History & Encrypted PDF/CSV Reporting**

[![Platform](https://img.shields.io/badge/Platform-Android%207.0%2B%20(API%2024--34)-3DDC84?style=flat-square&logo=android&logoColor=white)](https://developer.android.com)
[![Kotlin](https://img.shields.io/badge/Kotlin-1.9.22-7F52FF?style=flat-square&logo=kotlin&logoColor=white)](https://kotlinlang.org)
[![Material 3](https://img.shields.io/badge/UI-Material%203%20(Antigravity)-4F46E5?style=flat-square)](https://m3.material.io)
[![TFLite](https://img.shields.io/badge/AI-TensorFlow%20Lite%200.4.4-FF6F00?style=flat-square&logo=tensorflow&logoColor=white)](https://www.tensorflow.org/lite)
[![Lint](https://img.shields.io/badge/Android%20Lint-0%20Errors-10B981?style=flat-square)]()

**Agency:** Zeeshan Software Solution (زیشان سافٹ ویئر سلوشن) &nbsp;|&nbsp; **Support:** `00923007487676`

</div>

---

> **Offline Privacy & Explicit Consent Notice:**  
> Mobile Audit processes all data **100% locally on the device** after explicit runtime permissions granted by the phone owner. Zero data is transmitted to any external server; exporting or sharing happens solely when the user explicitly taps **Make PDF**, **CSV**, or **Share**.

---

## Screenshots

| 15-Tile Antigravity Dashboard & Developer KeyGen | CDR Call Relationship Diagram | Location History & Offline Map |
| :---: | :---: | :---: |
| ![Dashboard and KeyGen](docs/screenshots/dashboard_and_keygen.png) | ![CDR Call Diagram](docs/screenshots/cdr_diagram_view.png) | ![Location History Map](docs/screenshots/location_history_map.png) |

---

## Suite Overview

1. **Mobile Audit (`v7.0`):** [`releases/MobileAudit-v7.0-compact.apk`](releases/MobileAudit-v7.0-compact.apk)  
   - **15 Compact Modules on One Screen (`3×5` / `2×8` Accessible Grid):** Contacts, Call Logs, Call Analysis (CDR + Network Diagram), SMS, Installed Apps, Images, Videos, Screenshots, Accounts, SIM 1/2, Cell ID + Tower History, Location + Map History, Memory / Recently Deleted (Trash), Red Alert AI Scan, and Device Info.
   - **Bundled TFLite AI Model (`red_alert_model.tflite`):** Detects weapons/hazardous objects + on-device YCbCr exposure heuristic for adult/indecent flagging.
   - **Modern A4 PDF Engine (`PdfReportBuilder`):** Styled Antigravity banner, `NotoSansArabic` TrueType Urdu RTL rendering, **2-Column A4 Phonebook with center divider line** (saves pages!), per-section summary footers, Contact Name resolution in Calls/CDR/SMS, SHA-256 footer, and optional **AES-256 PDF Password Encryption** (`pdfbox-android`).
   - **Media Grid Thumbnails & Fullscreen Preview:** 3-column `Coil` image/video thumbnail grid with tap-to-zoom fullscreen viewer.
   - **Material `DateRangePicker` + Biometric App Lock (`androidx.biometric`) + Accessibility UI Scale (`S` / `M` / `L`)**.
2. **MobileAudit KeyGen (`v1.0`, `5.5 MB` APK):** [`releases/MobileAuditKeyGen-v1.0.apk`](releases/MobileAuditKeyGen-v1.0.apk)  
   - Companion developer utility (`keygen-app/`) installed on the developer's phone.
   - Accepts a client's **Hardware ID** (`MA-XXXX-XXXX-XXXX`) and generates an offline **HMAC-SHA256 Activation Key** (`ZSS-PRO-XXXX-XXXX-XXXX` or `ZSS-STD-XXXX-XXXX-XXXX`) with copy, share, and local generation history.

---

## Architecture

```mermaid
flowchart LR
    DEV["Developer Phone (MobileAudit KeyGen)"] -- "HMAC-SHA256 Key" --> ACT["Client Phone (LicenseManager Gate)"]
    ACT --> UI["MainActivity (S/M/L Grid + EN/UR + Light/Dark)"]
    UI --> DL["AuditDataLoader (Date Filters + History Logs)"]
    DL --> CDR["CdrDiagramView (Call Graph)"]
    DL --> MAP["OfflineMapView (GPS + Photo EXIF Trail)"]
    DL --> TFL["RedAlertClassifier (TFLite / Keyword Fallback)"]
    UI --> OUT["StaticLayout A4 PDF (SHA-256) & CSV"]
```

---

## All 15 Audit Modules

| # | Module | ماڈیول | Capabilities | Runtime Permissions |
| :-: | :--- | :--- | :--- | :--- |
| 1 | **Contacts** | رابطے | Alphabetical names & phone numbers | `READ_CONTACTS` |
| 2 | **Call Logs** | کال لاگز | Number, type (`IN`/`OUT`/`MISSED`), date, duration + Date Filter | `READ_CALL_LOG` |
| 3 | **Call Analysis (CDR)** | کال تجزیہ | **Radial Call Relationship Diagram** + ranked call totals & durations | `READ_CALL_LOG` |
| 4 | **SMS** | پیغامات | Sender, timestamp, full message text + Date Filter | `READ_SMS` |
| 5 | **Installed Apps** | ایپس | Launchable apps, package ID, version, install date | None (`<queries>`) |
| 6 | **Images** | تصاویر | Name, album, size, date + Date Filter | `READ_MEDIA_IMAGES` / `READ_EXTERNAL_STORAGE` |
| 7 | **Videos** | ویڈیوز | Name, album, size, duration, date + Date Filter | `READ_MEDIA_VIDEO` / `READ_EXTERNAL_STORAGE` |
| 8 | **Screenshots** | اسکرین شاٹس | Dedicated screenshot detection & listing | `READ_MEDIA_IMAGES` / `READ_EXTERNAL_STORAGE` |
| 9 | **Accounts** | اکاؤنٹس | Google / Gmail & device accounts | `GET_ACCOUNTS`, `READ_CONTACTS` |
| 10 | **SIM 1 / 2** | سم 1 / 2 | Slot, carrier, country ISO, roaming status | `READ_PHONE_STATE` |
| 11 | **Cell ID** | سیل آئی ڈی | Serving/neighbor towers (LTE/GSM/WCDMA/5G), `dBm`, `ASU`, Quality & **Tower History** | `ACCESS_FINE_LOCATION`, `READ_PHONE_STATE` |
| 12 | **Location** | لوکیشن میپ | GPS/Network fixes, **Multi-Point Location History + Photo EXIF GPS**, **Offline Map** & *Open in Maps* | `ACCESS_FINE_LOCATION`, `ACCESS_COARSE_LOCATION` |
| 13 | **Memory / Bin** | میموری / حذف | RAM usage, Internal Storage & Android 11+ **System Trash / Recently Deleted** | `READ_MEDIA_IMAGES`, `READ_MEDIA_VIDEO` |
| 14 | **Red Alert** | ریڈ الرٹ | TFLite AI Vision (`red_alert_model.tflite`) or metadata keyword scan | `READ_MEDIA_IMAGES` / `READ_EXTERNAL_STORAGE` |
| 15 | **Device** | ڈیوائس | Model, brand, OS/SDK, battery %, network, boot time, storage | None |

---

## Quick Start (Build & Install)

```bash
# Clone repository
git clone https://github.com/zeeshansarwar1986/MobileAudit.git
cd MobileAudit

# Build & lint main app (v6.0)
gradle clean assembleDebug lintDebug --no-daemon

# Build developer KeyGen app (v1.0)
cd keygen-app
gradle assembleDebug --no-daemon
```

Install prebuilt APKs via ADB:
```bash
adb install releases/MobileAudit-v6.0-compact.apk
adb install releases/MobileAuditKeyGen-v1.0.apk
```

---

## Documentation

- **[User Manual & Guide (مینول اور یوزر گائیڈ)](docs/USER_GUIDE.md)**
- **[Developer Guide & Upgrade Roadmap (ڈیولپر گائیڈ)](docs/DEVELOPER_GUIDE.md)**
