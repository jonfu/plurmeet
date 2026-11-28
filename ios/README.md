# Plurmeet

iPhone-first SwiftUI **Crew Kit** for festivals: local GPS, BLE presence, Multipeer foreground sync, and opportunistic encrypted cloud sync — without pretending classic “share my location” works when the uplink is dead.

**GitHub repo:** [jonfu/plurmeet](https://github.com/jonfu/plurmeet)  
**Xcode product:** Plurmeet · iOS 17+ · iPhone · bundle `com.jonfu.plurmeet`  
**Monorepo path:** `ios/` (see root [`README.md`](../README.md) for Android + BLE interop)

## What this is

> Before the festival, lock in your crew and plan B. On site, detect friends when you’re close—even with no bars—and share last-known positions peer-to-peer. When someone briefly gets signal, the crew catches up.

## Honesty: not Find My Offline Finding

**Apps cannot join Apple’s Find My Offline Finding network** for arbitrary phone locations. That requires an **MFi-certified Find My network accessory**. This project uses only public APIs (Core Location, Core Bluetooth, Multipeer Connectivity, CryptoKit, MapKit).

## Open in Xcode

1. On a Mac with Xcode 15+ (iOS 17 SDK):
  ```bash
  cd ios
  open Plurmeet.xcodeproj
  ```
2. Select the **Plurmeet** scheme and an **iPhone** destination (device preferred for BLE/Multipeer).
3. Set your **Team** under Signing & Capabilities.
4. Build & Run.

### Permissions

| Permission | Why |
| --- | --- |
| Location When In Use | Cache local GPS last-known |
| Bluetooth | Dual-role advertise/scan + GATT encrypted last-known |
| Local Network | Multipeer Connectivity foreground sync |
| Camera | QR join (scanner stubbed; purpose string ready) |

## Two-phone test (Airplane Mode + BT on)

1. Create a crew on phone A → note the session code / QR.
2. Join with the same code on phone B (type the code; QR scan is stubbed).
3. Enable **Festival Mode** on both; pick **Normal** or **High**.
4. Airplane Mode, then re-enable **Bluetooth** only.
5. Stay within ~10–30 m line-of-sight; watch BLE / Multipeer when foregrounded.
6. **Publish my last-known now** on each phone.
7. **Staleness:** pins and member rows older than **1 minute** show `(1 minute ago)` / `(12 minutes ago)`. Use **Seed demo stale peer** to verify without waiting.

Multipeer **stops when backgrounded**. Background BLE is best-effort and duty-cycled.

## Stale location labels

If a fix is not live (**≥ 1 minute** old), map pins and member-list age lines show:

- `(1 minute ago)`
- `(x minutes ago)`

Never hide staleness. See `Plurmeet/Utilities/StaleAgeFormatter.swift` (used by `CrewMapView` + `MemberListView`).

## v1 scaffold status

| Area | Status |
| --- | --- |
| Crew create/join + session code | Local; QR **display** works; camera **scan stub** |
| CryptoKit AES-GCM + Keychain keys | Implemented |
| Core Location When In Use | Implemented |
| Core Bluetooth dual-role + GATT | Implemented (needs two devices) |
| Multipeer foreground envelopes | Implemented |
| MapKit self / last-known / meet-ups + age | Implemented |
| Festival Mode Saver/Normal/High | Implemented |
| HTTPS sync client | **Stub** — `SyncClient.baseURL` is `TODO` |
| Find My Offline Finding | **Out of scope** |

## Layout

```
Plurmeet.xcodeproj/
Plurmeet/
  PlurmeetApp.swift
  Info.plist
  Models/
  Services/
  Utilities/StaleAgeFormatter.swift
  Views/
PlurmeetTests/
  StaleAgeFormatterTests.swift
```
