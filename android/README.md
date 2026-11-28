# Plurmeet (Android)

Android **Crew Kit** companion for festivals: local GPS, BLE presence + GATT encrypted last-known, meet-up points, and opportunistic HTTPS sync — matching the iOS Plurmeet scaffold over a shared BLE wire format.

**Package:** `com.jonfu.plurmeet`  
**minSdk 26** (BLE advertise/scan) · **targetSdk / compileSdk 35** · Kotlin + Jetpack Compose  
**GitHub repo:** [jonfu/plurmeet](https://github.com/jonfu/plurmeet)  
**Monorepo path:** `android/` (see root [`README.md`](../README.md) for iOS + BLE interop)

## What this is

> Before the festival, lock in your crew and plan B. On site, detect friends when you’re close—even with no bars—and share last-known positions peer-to-peer. When someone briefly gets signal, the crew catches up.

## Honesty

- **No Find My Offline Finding** (Apple MFi accessory path — not available to third-party apps).
- **No Multipeer Connectivity** on Android (iOS-only). **BLE is the cross-platform radio path.**
- Stale last-known is never hidden: map pins + member list show `(1 minute ago)` / `(x minutes ago)` when ≥ 1 minute old.

## Open in Android Studio

1. Android Studio Ladybug+ (AGP 8.7 / JDK 17):
  ```bash
  cd android
  # optional: echo 'MAPS_API_KEY=your_key' >> local.properties
  ./gradlew :app:assembleDebug   # or open the android/ folder in Android Studio
  ```
2. Run on a **physical device** for BLE (emulators lack useful dual-role BLE).
3. Grant **Location (While using the app)** + **Nearby devices / Bluetooth**.

### Permissions

| Permission | Why |
| --- | --- |
| Location When In Use | Cache local GPS last-known (Fused Location) |
| Bluetooth Scan / Connect / Advertise | Dual-role advertise/scan + GATT encrypted last-known |
| Internet | Opportunistic encrypted cloud sync (stub URL) |

## Two-phone / cross-platform test

1. Create a crew on device A → note the session code / QR.
2. Join with the same code on device B (type the code; QR scan is stubbed).
   - **Note:** local join stub generates **independent** key material until QR/key exchange lands — for real AES interop, both devices must share the same `CrewKeyMaterial` (export/import TODO).
3. Enable **Festival Mode** on both; pick **Normal** or **High**.
4. Airplane Mode / Wi‑Fi off, Bluetooth on.
5. Stay within ~10–30 m line-of-sight; watch BLE sightings.
6. **Publish my last-known now** on each phone.
7. **Staleness:** use **Seed demo stale peer** to verify `(12 minutes ago)` without waiting.

## Stale location labels

If a fix is not live (**≥ 1 minute** old), map pins and member-list age lines show:

- `(1 minute ago)`
- `(x minutes ago)`

See `app/src/main/java/com/jonfu/plurmeet/util/StaleAgeFormatter.kt`.

## BLE interop with iOS (practical)

| Concern | Shared? | Notes |
| --- | --- | --- |
| Service UUID derivation | Yes | SHA-256(`plurmeet.ble.v1` \|\| **uppercase** crew UUID string \|\| 16-byte salt), truncated + RFC4122 v4/variant nibbles |
| GATT characteristic UUIDs | Yes | lastKnown `A1B2C3D4-E5F6-7890-ABCD-EF1234567890`, ping `…7891` |
| Envelope JSON | Yes* | `SyncEnvelope` field names; `sentAt` / payload `recordedAt` as **Apple reference-date seconds** (Double) |
| AES-GCM combined | Yes | 12-byte nonce \|\| ciphertext \|\| 16-byte tag, base64 in `ciphertextBase64` |
| Advertise local name | Omitted | Both omit local name |
| Background restore | Differs | iOS CB restore IDs; Android must re-start Festival Mode after process death |
| Multipeer | iOS only | Android uses BLE GATT only for peer envelopes |
| Peripheral ID → member | Stub both | iOS CBPeripheral UUID vs Android (rotating) BD_ADDR |

\*Crew **bootstrap keys** are not yet exchanged over the air in either scaffold’s join stub — share material out-of-band / via future QR payload for true decrypt interop.

## v1 scaffold status

| Area | Status |
| --- | --- |
| Crew create/join + session code | Local; QR **display** works; camera **scan stub** |
| AES-GCM + Keystore EncryptedSharedPreferences | Implemented |
| Fused Location When In Use | Implemented |
| BLE dual-role + GATT | Implemented (needs two devices + shared keys) |
| Google Map self / last-known / meet-ups + age | Implemented (needs Maps API key for tiles) |
| Festival Mode Saver/Normal/High | Implemented |
| HTTPS sync client | **Stub** — `SyncClient.baseUrl` is `TODO` |
| Multipeer / Find My | **Out of scope** on Android |

## Layout

```
plurmeet-android/
  app/src/main/java/com/jonfu/plurmeet/
    MainActivity.kt
    PlurmeetApp.kt
    model/
    service/   # crypto, keystore, location, BLE, sync, session
    util/StaleAgeFormatter.kt
    ui/
  app/src/test/.../StaleAgeFormatterTest.kt
  README.md
```
