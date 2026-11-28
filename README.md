# Plurmeet

Cross-platform **Crew Kit** for festivals: local GPS, BLE presence, encrypted last-known peer sync, and opportunistic cloud sync — without pretending classic “share my location” works when the uplink is dead.

> Before the festival, lock in your crew and plan B. On site, detect friends when you’re close—even with no bars—and share last-known positions peer-to-peer. When someone briefly gets signal, the crew catches up.

| Platform | Path | Stack |
| --- | --- | --- |
| **iOS** | [`ios/`](./ios/) | SwiftUI · iOS 17+ · `com.jonfu.plurmeet` |
| **Android** | [`android/`](./android/) | Kotlin · Jetpack Compose · minSdk 26 / targetSdk 35 · `com.jonfu.plurmeet` |

## Honesty

- **Apps cannot join Apple’s Find My Offline Finding network** for arbitrary phone locations (MFi accessory path only).
- **Multipeer Connectivity is iOS-only.** Cross-platform radio is **BLE** (advertise/scan + GATT encrypted envelopes).
- Stale last-known is never hidden: pins and member rows ≥ 1 minute old show `(1 minute ago)` / `(x minutes ago)`.

## Open the projects

### iOS (Xcode 15+)

```bash
cd ios
open Plurmeet.xcodeproj
```

Select the **Plurmeet** scheme, an **iPhone** destination (device preferred for BLE/Multipeer), set your **Team** under Signing & Capabilities, then Build & Run.

Details: [`ios/README.md`](./ios/README.md)

### Android (Android Studio Ladybug+ / JDK 17)

```bash
cd android
# optional: echo 'MAPS_API_KEY=your_key' >> local.properties
./gradlew :app:assembleDebug
# or File → Open the android/ folder in Android Studio
```

Run on a **physical device** for BLE. Grant Location (While using the app) + Nearby devices / Bluetooth.

Details: [`android/README.md`](./android/README.md)

## BLE interop (iOS ↔ Android)

| Topic | Shared? | Notes |
| --- | --- | --- |
| Service UUID | Yes | SHA-256(`plurmeet.ble.v1` \|\| **uppercase** crew UUID string \|\| 16-byte salt), truncated + RFC4122 v4/variant nibbles |
| GATT chars | Yes | lastKnown `A1B2C3D4-E5F6-7890-ABCD-EF1234567890`, ping `…7891` |
| Envelope JSON | Yes* | Shared field names; dates as Apple **reference-date** seconds (Double) |
| AES-GCM | Yes | 12-byte nonce \|\| ciphertext \|\| 16-byte tag |
| Advertise local name | Omitted | Both omit local name |
| Multipeer | iOS only | Android uses BLE GATT for peer envelopes |
| Background | Differs | iOS CB restore vs Android process restart |
| Identity | Differs | iOS peripheral UUID vs Android BD_ADDR (may rotate) |

\*Crew **bootstrap keys** are not yet exchanged over the air in either join stub — share material out-of-band / via future QR payload for true decrypt interop.

## Repo layout

```
README.md
ios/
  Plurmeet.xcodeproj/
  Plurmeet/
  PlurmeetTests/
  README.md
android/
  app/
  gradle/
  gradlew
  README.md
  …
```

## Scaffold status (both)

| Area | Status |
| --- | --- |
| Crew create/join + session code | Local; QR **display** works; camera **scan** stubbed |
| AES-GCM + platform key storage | Implemented |
| Location When In Use | Implemented |
| BLE dual-role + GATT | Implemented (needs devices + shared keys) |
| Map + stale age labels | Implemented |
| Festival Mode Saver/Normal/High | Implemented |
| HTTPS sync client | **Stub** — base URL unset |
| Multipeer | **iOS only** |
| Find My Offline Finding | **Out of scope** |
