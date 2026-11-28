# PayRelay SMS — Android Payment Reader Companion

Forward incoming **bKash** and **Nagad** payment SMS alerts from multiple Android phones directly to your tournament app's `POST /api/payment-webhook` endpoint, with an offline retry queue so no payment is ever lost.

## Option A: Build APK From Your Smartphone (No PC Required)
1. Create a free account on **github.com** and tap **+ -> New repository** (name it `payrelay-sms`).
2. Upload all files from this ZIP into the repository (or extract on your phone and upload).
3. Open the **Actions** tab in your GitHub repository.
4. Select **Build Android APK** and tap **Run workflow** (or wait for the automatic build to finish in ~2 minutes).
5. Tap the completed build and download **PayRelay-SMS-Reader-APK** (unzip once to get `app-debug.apk`).
6. Open `app-debug.apk` on your bKash phone and Nagad phone (allow "Install from unknown sources" if prompted).

## Option B: Build APK on PC with Android Studio
1. Open this folder in **Android Studio**.
2. Wait for Gradle sync to finish.
3. Click **Build -> Build Bundle(s) / APK(s) -> Build APK(s)**.
4. Copy `app/build/outputs/apk/debug/app-debug.apk` to each phone.

## Multi-Phone Configuration
- **Phone 1 (bKash SIM)**: Set Device Label to `bKash Phone`, enter your Tournament App Webhook Base URL and `x-webhook-secret`, then tap **Test Connection / Send Sample Payload**.
- **Phone 2 (Nagad SIM)**: Set Device Label to `Nagad Phone`, enter the same Webhook Base URL and `x-webhook-secret`, then tap **Test Connection / Send Sample Payload**.
- On both phones, open the **Permissions** tab, tap **Allow SMS Reading**, and tap **Disable Battery Saver Restriction** so Android never kills the listener in the background.
