# Captura Studio — Google Play Console Declarations & Legal Documents (Copy/Paste Ready)

---

## 1. Privacy Policy (Full Copy/Paste Text)

**Privacy Policy — Captura Studio**  
**Effective Date:** December 16, 2026  
**Developer Contact:** support@captura.studio  

### 1. Overview & Zero Data Collection Pledge
Captura Studio ("Captura", "we", "us") is a paid, offline-first mobile screen recording application. We respect your privacy by design: **Captura collects, stores, transmits, sells, or shares zero personal data, zero user-identifying analytics, zero advertising identifiers, and zero media files.**

### 2. Data Processed Exclusively On-Device
All recording, mixing, rendering, and editing operations execute locally on your device hardware:
- **Screen Capture (`MediaProjection`):** Activated strictly when you grant per-session Android system consent. Captured frames are encoded locally into video files using on-device hardware codecs (`MediaCodec`) and saved to your chosen folder. Captura never uploads or inspects screen contents.
- **Audio & Microphone (`RECORD_AUDIO`):** Internal playback audio (`AudioPlaybackCapture`) and microphone input are mixed locally in memory and written solely into your recording file. Audio buffers are discarded immediately after encoding.
- **Optional Facecam (`CAMERA`):** Used only when you explicitly enable Facecam. Front-camera frames are composited locally onto your recorded video via OpenGL ES and are never stored separately, analyzed, or transmitted.
- **Scoped Storage (`MediaStore`):** Recordings and screenshots are saved exclusively to Android's scoped `Movies/Captura` and `Pictures/Captura` collections. Captura does not request broad storage access (`READ_EXTERNAL_STORAGE` / `READ_MEDIA_*`).
- **App Preferences & Backups:** Theme, encoder, and capture profile settings reside in private on-device DataStore/Room databases. Optional JSON settings backups are created and exported solely on user command via Android's Storage Access Framework or Share sheet.

### 3. No Ads, No Tracking, No Accounts
- Captura contains **no advertising SDKs**, **no cross-app tracking**, **no Crashlytics/telemetry SDKs**, and **no user account sign-in**.
- Distribution through Google Play relies solely on standard Google Play store infrastructure.

### 4. Children's Privacy
Because Captura collects no personal information from any user, it does not knowingly collect personal information from children under 13 or any applicable statutory age.

### 5. Changes & Contact
Updates to this Privacy Policy will be posted with a revised effective date. For support or privacy inquiries, email **support@captura.studio**.

---

## 2. Terms of Use & Legal Disclaimer (Copy/Paste Text)

### Terms of Use
1. **Paid License:** Purchasing Captura Studio on Google Play grants a personal, non-exclusive, non-transferable license to use all unlocked features on supported Android devices owned or controlled by you, with no subscriptions, in-app purchases, or ads.
2. **User Consent & Lawful Capture:** All screen, audio, and camera recordings are strictly user-initiated. You are solely responsible for complying with local recording, privacy, wiretapping, and copyright laws, and for obtaining consent from other participants before recording voice chats, calls, or private communications.
3. **Prohibited Conduct:** You may not use Captura to circumvent Digital Rights Management (DRM), capture restricted/confidential content without authorization, or infringe third-party intellectual property rights.
4. **Local Data Responsibility:** Captured media is stored locally on your device. You are responsible for backing up important recordings prior to uninstalling the app or deleting clips.

### Technical Disclaimer
- **DRM & Protected Windows:** Android's `MediaProjection` enforces OS-level `FLAG_SECURE` and hardware DRM rules. Protected video apps, banking screens, and secure windows appear black by system design. Captura does not bypass or alter DRM protections.
- **Internal Audio Opt-Out:** Android allows third-party apps to opt out of `AudioPlaybackCapture`. If a target app blocks internal audio capture, Captura will display an in-app notice (`"This app blocks internal audio capture."`) and offer Mic Mode as an alternative.
- **Display Refresh Rate vs. Encoder FPS:** While hardware encoders on many devices support 90 FPS or 120 FPS profiles, real screen capture frame delivery cannot exceed your display panel's active refresh rate (for example, a 60 Hz display delivers up to 60 unique frames per second).

---

## 3. Google Play Data Safety Form Answers

| Play Console Question | Exact Answer to Select |
|---|---|
| Does your app collect or share any of the required user data types? | **No** |
| Are all user data types collected encrypted in transit? | **Not applicable** (No data is transmitted off-device) |
| Do you provide a way for users to request that their data is deleted? | **Not applicable** (All files/settings stay 100% on user's device and can be deleted anytime inside Library or Android App Info) |
| Ephemeral / In-memory processing note (for reviewer context) | Audio, video, and optional camera frames are processed strictly in device memory and written only to local user-owned `MediaStore` files (`Movies/Captura`). Zero SDKs transmit data externally. |

---

## 4. Content Rating, Target Audience & App Category

- **App Category:** **Video Players & Editors** *(Primary recommendation; alternative: **Tools** — `Video Players & Editors` matches creator search intent for screen recorders and highlights Media3 editing/trimming features).*
- **Target Audience:** **13–15, 16–17, and 18+** (Exclude Under-13 to avoid unnecessary Designed for Families / Kids compliance overhead while remaining family-safe).
- **Content Rating (IARC) Questionnaire Answers:**
  - Violence, Sexual Content, Profanity, Controlled Substances, Gambling: **No** to all.
  - Does the app allow users to interact or exchange content with other users? **No** (exports use standard Android share sheet only).
  - Does the app share user physical location or allow purchasing digital goods? **No**.
  - Expected IARC Rating: **Everyone / PEGI 3 / USK 0**.

---

## 5. Foreground Service (`mediaProjection`) Declaration & Demo Video Script

### Play Console Justification (Copy/Paste into `mediaProjection` Declaration)
> **Core App Functionality:** Captura Studio is a dedicated user-initiated screen recorder with integrated video trimming and editing. Recording the device display and playback audio in real time while the user navigates or switches between apps is the primary purpose of the application and cannot be deferred or performed in the foreground UI alone.
>
> **Why `mediaProjection` Foreground Service Is Required:** Once the user taps "Start Capture" (via the in-app Record button, Quick Settings Tile, or Standby notification action) and explicitly approves the Android system `MediaProjection` consent dialog every session, `ScreenRecordService` starts with `foregroundServiceType="mediaProjection"` (plus `microphone` / `camera` only when enabled and granted) to sustain hardware `MediaCodec` encoding while the user uses another app. A persistent high-visibility notification displays elapsed recording time alongside instant **Pause/Resume**, **Stop**, and **Close** actions. Recording stops immediately when the user taps Stop or Close, uses the optional Shake-to-Stop gesture, or triggers system projection revocation.

### Required Reviewer Demo Video Script (25–35 Seconds, Unedited Screen Capture)
1. **0:00–0:06 — App Launch & Intent:** Open Captura Studio showing the Home Capture Cockpit (`1080p @ 60 fps`, manual settings, zero ads). Tap the animated **REC** button.
2. **0:06–0:13 — Per-Session Consent Dialog:** System Android *"Start recording or casting with Captura?"* dialog appears clearly. Tap **Entire screen** → **Start**. Countdown finishes (`3..2..1`).
3. **0:13–0:21 — Ongoing Foreground Notification & Background Capture:** Switch to another app or home screen; swipe down the notification shade to clearly show the persistent **"REC • Screen"** foreground notification with live timer subtitle, **Pause**, **Stop**, and **Close** buttons.
4. **0:21–0:29 — Pause, Resume & Stop:** Tap **Pause** on the notification (state changes to `PAUSED`), tap **Resume**, then tap **Stop** (or open Captura Library) to show the saved MP4 clip under `Movies/Captura` and notification dismissal.

---

## 6. Paid-App Setup & Policy Compliance Notes

### Paid-App Distribution Rules (Play Console → Monetize → App Pricing)
- Set app status to **Paid** before publishing the first production or testing track release (recommended launch tier: **$2.99 – $4.99 USD** or localized Play Console pricing across all supported countries).
- **Critical Google Play Rule:** Once an app is published as **Paid**, Google Play allows changing the price or running temporary sales, **but you can NEVER permanently convert it to Free** with the same package name (`com.brand.screenrec`).
- Verify **Contains Ads** is marked **No** in Play Console App Content, and zero Play Billing / subscription SKUs exist.

### Policy Safe-Harbor Checklist
- **No Misleading Performance Claims:** Always qualify 4K / 120 FPS in store text as *"subject to device hardware encoder & display refresh rate support"*.
- **No DRM Bypass Claims:** Explicitly state compatibility with standard apps and note that Android blocks protected/DRM content automatically.
- **Explicit Consent Language:** Store description and UI clearly inform users that screen & audio capture starts only after system confirmation.
- **Optional `SYSTEM_ALERT_WINDOW`:** Floating HUD is 100% optional and never mandatory; devices without overlay permission smoothly run in **No-Overlay Mode**.
