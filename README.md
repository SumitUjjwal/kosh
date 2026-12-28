# Kosh — offline expense tracker for Android

Kosh reads your bank / UPI transaction **SMS** and **email-app notifications** (Gmail, Outlook, and other mail apps),
parses them on-device, auto-categorizes spends, and asks you to tag anything it can't categorize.
It is **Android-only**, **offline-only** (no internet permission) and stores everything in a
**SQLCipher AES-256 encrypted Room database** whose key is protected by the Android Keystore.

- Package: `com.sumitujjwal.kosh`
- minSdk 26 · targetSdk 35 · compileSdk 35
- Kotlin 2.0.21 · Jetpack Compose (Material 3) · Room 2.6.1 · SQLCipher 4.6.1 · WorkManager

## Features

| Area | What it does |
|---|---|
| Capture | `SmsBroadcastReceiver` (SMS_RECEIVED) and `KoshNotificationListenerService` (email notifications: title, text, big text, text lines) |
| Parsing | Shipped templates for HDFC RuPay CC UPI (SMS + email), slice UPI (SMS + email), Bank of Baroda debit/credit, ICICI, SBI, Axis, Kotak + generic heuristic fallback |
| Learning | `TemplateLearner` turns unseen formats into `{AMT}`/`{ACCT}`/`{MERCHANT}`/`{VPA}`/`{REF}`/`{DATE}` skeletons stored as DRAFT templates (promoted to ACTIVE after repeated hits) |
| Dedup | SMS + email duplicates merged by exact UTR/RRN or same (amount, account last4, direction) within ±5 min; richer merchant name wins; MANUAL entries never merged |
| Refunds | Credits are linked to a matching earlier debit (same amount/account, within 30 days) |
| Categorization | Tier 1 learned `merchant_rules` → Tier 2 Indian merchant / local-shop dictionary → Tier 3 PENDING_REVIEW |
| Review | Local notification with Food / Groceries / Travel buttons, inline RemoteInput reply, and Ignore; tagging learns a merchant rule |
| Quiet Hours | Default 23:00–08:00 (toggle in Vault). Capture continues 24/7; review notifications are deferred to one morning summary via WorkManager |
| Backfill | 30-day SMS inbox scan on first launch (once SMS permission is granted) and re-runnable from Vault; idempotent |
| Manual entry | "+ Add" FAB for cash/offline spends (`source = MANUAL`) |
| Export | Local CSV / JSON through the Storage Access Framework |

## Project layout

```
app/src/main/java/com/sumitujjwal/kosh/
├── KoshApp.kt, MainActivity.kt
├── data/            SettingsStore, TransactionRepository (ingest pipeline)
│   ├── db/          Room entities, DAOs, KoshDatabase (SQLCipher + fallback)
│   └── crypto/      DatabaseKeyManager (Keystore-wrapped passphrase)
├── domain/
│   ├── model/       Enums, RawMessage, ParsedTransaction, Category
│   ├── parser/      TransactionParser, ShippedTemplates, GenericHeuristicParser, TemplateLearner, NonTransactionFilter
│   ├── categorize/  Categorizer (3 tiers) + MerchantDictionary
│   ├── dedup/       Deduplicator, RefundMatcher
│   └── quiet/       QuietHours
├── ingest/          SmsBroadcastReceiver, SmsBackfill, ReviewDispatcher, BootReceiver
├── notify/          KoshNotificationListenerService, ReviewNotificationManager, NotificationActionReceiver
├── work/            QuietHoursSummaryWorker (morning summary)
├── export/          CSV / JSON exporter
└── ui/              Compose screens: Pulse, Insights, Review, Vault, manual entry
app/src/test/        JVM + Robolectric tests (Sumit's 6 real samples, dedup, learning, quiet hours, repository, manifest)
```

## Build

Requires JDK 17 and the Android SDK (platform 35, build-tools 35.0.0).

```bash
echo "sdk.dir=$HOME/Library/Android/sdk" > local.properties   # or set ANDROID_HOME
./gradlew testDebugUnitTest
./gradlew assembleDebug
# APK: app/build/outputs/apk/debug/app-debug.apk
```

## Installing on Android 13+

1. Sideload the APK.
2. If the SMS or Notification access toggles are greyed out: **App info → ⋮ → Allow restricted settings**.
3. Open Kosh → **Vault** and grant SMS, Notification access and notifications; set battery to Unrestricted.
4. Tap **Run** on SMS backfill (7–90 days).

## Privacy

The merged manifest contains no internet permission. Verify with:

```bash
$ANDROID_HOME/build-tools/35.0.0/aapt2 dump permissions app/build/outputs/apk/debug/app-debug.apk
```
