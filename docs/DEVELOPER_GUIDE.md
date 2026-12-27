# Mobile Audit v6.0 + KeyGen — Developer Guide & Upgrade Roadmap

**Agency:** Zeeshan Software Solution (`00923007487676`)  
**Packages:** `com.example.mobileaudit` (`v6.0`, `versionCode = 6`) & `com.example.mobileaudit.keygen` (`keygen-app/`, `v1.0`)  
**Build Target:** `minSdk = 24`, `compileSdk = 34`, `targetSdk = 34`

---

## 1. Tech Stack

- **Language:** Kotlin (`jvmTarget = 1.8`)
- **Gradle / AGP:** Gradle `8.8` / AGP `8.5.2` / Kotlin `1.9.22`
- **UI:** Material Components `1.12.0` (`Theme.Material3.DayNight.NoActionBar`), `GridLayout` (3×5), `RecyclerView`, custom [`OfflineMapView`](../app/src/main/java/com/example/mobileaudit/OfflineMapView.kt)
- **ML / AI:** `org.tensorflow:tensorflow-lite-task-vision:0.4.4`, `org.tensorflow:tensorflow-lite-support:0.4.4`
- **Packaging:** `abiFilters += listOf("arm64-v8a", "armeabi-v7a")` + `jniLibs.useLegacyPackaging = true` (keeps APK at `14 MB`)

---

## 2. Architecture

```mermaid
flowchart TD
    MA["MainActivity (3x5 Grid + Modals + PDF)"] --> STR["Strings.kt (100% EN / 100% UR)"]
    MA --> MAP["OfflineMapView.kt (Canvas Pin + geo: Intent)"]
    MA --> DL["AuditDataLoader.kt"]
    DL --> MOD["AuditModels.kt (15 RecordTypes)"]
    DL --> TFL["RedAlertClassifier.kt (TFLite / Fallback)"]
    DL --> SYS["Android ContentProviders, Telephony, Location, ActivityManager, StatFs"]
```

### Key Source Files
- [`MainActivity.kt`](../app/src/main/java/com/example/mobileaudit/MainActivity.kt) — 3×5 grid, theme/language persistence, permission dispatcher, searchable detail `Dialog`, `OfflineMapView` + `geo:` intent, A4 `PdfDocument` generator, `FileProvider` / `MediaStore` sharing.
- [`AuditDataLoader.kt`](../app/src/main/java/com/example/mobileaudit/AuditDataLoader.kt) — Thread-safe & `SecurityException`-safe loaders for all 15 categories (`loadCellId`, `getBestLocationSnapshot`, `loadLocationInfo`, `loadMemoryAndDeletedInfo`, `loadCallAnalysis`, `loadImages`, `runRedAlertScan`, etc.).
- [`OfflineMapView.kt`](../app/src/main/java/com/example/mobileaudit/OfflineMapView.kt) — Zero-dependency offline Canvas map pin preview with grid, accuracy ring, and coordinates.
- [`AuditModels.kt`](../app/src/main/java/com/example/mobileaudit/AuditModels.kt) — `RecordType` (15 modules), `DetailRow`, `CdrBucket`, `LocationSnapshot`.
- [`Strings.kt`](../app/src/main/java/com/example/mobileaudit/Strings.kt) — Complete English (`AppStrings.EN`) & Urdu (`AppStrings.UR`) string tables.
- [`RedAlertClassifier.kt`](../app/src/main/java/com/example/mobileaudit/RedAlertClassifier.kt) — TFLite image classifier (`224×224`, threshold `0.6f`, safe bitmap recycling).

---

## 3. Adding the TFLite AI Model

1. Place your `.tflite` image classification model (`224×224` RGB input + TFLite metadata/labels) at:
   ```text
   app/src/main/assets/red_alert_model.tflite
   ```
2. `noCompress += "tflite"` is already enabled in [`app/build.gradle.kts`](../app/build.gradle.kts).
3. Rebuild — `RedAlertClassifier.isModelLoaded` automatically switches from keyword fallback to **TFLite AI Vision**.

---

## 4. Building & Release Signing

```bash
# Debug APK + Lint
gradle clean assembleDebug lintDebug --no-daemon

# Generate Release Keystore (keep passwords out of git!)
keytool -genkey -v -keystore mobileaudit-release.jks \
  -keyalg RSA -keysize 2048 -validity 10000 -alias mobileaudit
```

---

## 5. Developer Upgrade Suggestions (تجزیہ اور نئے فیچرز کی تجاویز)

To take **Mobile Audit** to a commercial/enterprise level, consider implementing these upgrades in priority order:

| Priority | Feature | Why & How to Implement |
| :---: | :--- | :--- |
| **P1** | **Interactive Map Tiles (OpenStreetMap / `osmdroid`)** | Upgrade [`OfflineMapView`](../app/src/main/java/com/example/mobileaudit/OfflineMapView.kt) with `osmdroid` (cached offline map tiles + zoom/pan) alongside the current `Open in Maps` button, without needing a Google Maps API key. |
| **P1** | **Date Range Filter (تاریخ کا فلٹر)** | Add Material `DateRangePicker` for Call Logs, CDR, SMS, Images, Videos, and Screenshots so users can audit a specific day, week, or custom range. |
| **P1** | **Biometric / PIN App Lock** | Protect sensitive audit data on launch using `androidx.biometric:biometric` (fingerprint/face/PIN). |
| **P1** | **True Urdu RTL PDF Rendering** | Android's `Canvas.drawText()` does not shape/join Urdu glyphs properly. Use `StaticLayout` with a bundled `NotoSansArabic` / `NotoNastaliqUrdu` `.ttf` inside `PdfDocument` for crisp Urdu PDFs. |
| **P1** | **Password-Protected / Encrypted PDF** | Encrypt exported PDFs with AES-256 (`pdfbox-android` or `itext7`) before sharing. |
| **P2** | **Media Thumbnail Grid & Fullscreen Viewer** | Show actual image/video/screenshot/trashed thumbnails using `Coil` or `Glide` inside the detail modal with tap-to-zoom. |
| **P2** | **Live GPS Location Listener (`requestLocationUpdates`)** | Currently `LocationManager.getLastKnownLocation()` reads cached GPS/Network fixes. Add an active 5-second GPS refresh button inside the Location modal for fresh live coordinates. |
| **P2** | **Cell Tower Geolocation Lookup (OpenCellID / Offline DB)** | Optionally map `MCC/MNC/LAC/CID` to approximate tower coordinates using an offline SQLite cell database. |
| **P2** | **CSV / Excel / Interactive HTML Export** | Export CDR Call Analysis and Contacts to `.csv` and `.html` alongside PDF. |
| **P2** | **SHA-256 Integrity Hash in PDF Footer** | Compute and print a SHA-256 hash of the report payload in the PDF footer for tamper-evident audit trails. |
| **P3** | **Coroutines (`lifecycleScope` + `Dispatchers.IO`)** | Replace raw `Thread {}` blocks in `MainActivity` and `AuditDataLoader` with structured Kotlin Coroutines & `ViewModel` to survive screen rotations cleanly. |
| **P3** | **Play-Store-Friendly Lite Flavor** | Add Gradle `productFlavors` (`full` vs `lite`) where `lite` omits `READ_SMS` & `READ_CALL_LOG` so it passes Google Play Protect & Play Store review without blocks. |
