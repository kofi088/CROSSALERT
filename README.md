# CROSSALERT

**Smartphone-Based Crossing Alert System for Two-Wheeler Riders and Pedestrians**

Built by **Team CYBERPUNKS** for the **Road Safety Innovation Challenge and Hackathon 2027**  
Organiser: **Centre of Excellence for Road Safety (CoERS), IIT Madras**  
Selected Theme: **Protecting Two-Wheeler Riders and Pedestrians**

> **Safety Disclaimer:** CrossAlert is a proof-of-concept additional warning system. It never guarantees that a road is safe to cross, never promises that every rider will receive an alert, and does not claim to prevent accidents. Always check traffic and follow road signals before crossing. Activate CrossAlert before riding and never interact with your phone while moving.

---

## 1. Project Introduction
CrossAlert connects pedestrians preparing to cross a road with nearby participating two-wheeler riders in real time using smartphones, GPS, geohash-bounded Firestore queries, voice alerts, vibration, and high-contrast visual warnings.

## 2. Problem Statement
Pedestrians and two-wheeler riders often fail to notice each other early enough on busy roads, especially in low-visibility or congested conditions.

## 3. Selected Hackathon Theme
**Protecting Two-Wheeler Riders and Pedestrians** — CoERS, IIT Madras (2027).

## 4. Project Objectives
- Let pedestrians broadcast a temporary 90-second GPS crossing alert with one tap.
- Notify nearby participating riders (default 150 m prototype radius) using visual, voice, and vibration warnings.
- Keep rider GPS strictly on-device without uploading continuous movement tracks.
- Provide an isolated Demo Mode for safe hackathon presentations and a Testing Dashboard backed only by real Firestore records.

## 5. Proposed Solution
A two-mode Android application built with Jetpack Compose, Firebase Authentication (Google Sign-In), Cloud Firestore real-time listeners, and zero-trust Firestore Security Rules.

## 6. Technology Stack
- **Mobile UI:** Kotlin, Jetpack Compose, Material Design 3, Navigation / adaptive layouts (`NavigationBar` + `NavigationRail`)
- **Typography:** Space Grotesk, Inter, JetBrains Mono (bundled locally in `app/src/main/res/font/`)
- **Backend & Auth:** Firebase Authentication (Google Sign-In via Jetpack Credential Manager), Cloud Firestore Enterprise Edition, Firestore Security Rules
- **Location & Geo:** Google Play Services `FusedLocationProviderClient`, custom pure-Kotlin geohash encoder & prefix range query bounds (`geofire-common` compatible), Haversine distance, experimental bearing/heading evaluation
- **Alerts:** Android `TextToSpeech` voice alert, `Vibrator`/`VibratorManager` haptic pattern, high-contrast full-screen warning UI

## 7. System Architecture
- `data/Models.kt` — Type-safe `@Keep` / `@IgnoreExtraProperties` Firestore models, config constants, Demo Mode state, and performance metrics.
- `data/GeoUtils.kt` — Geohash encoding, range bounds, Haversine distance, bearing calculation, and experimental heading advisory.
- `data/CrossAlertRepository.kt` — Named Firestore instance repository with bounded geohash listeners, document deduplication, `FieldValue.serverTimestamp()`, and `Result<T>` mutations.
- `services/LocationService.kt` — Permission-gated one-shot fix & foreground `watchPosition` Flow with automatic `awaitClose` removal.
- `services/AlertFeedbackManager.kt` — TextToSpeech readiness/playback, vibration pattern, and duplicate alert cooldown.
- `viewmodel/CrossAlertViewModel.kt` — Per-UID scoped MVVM state, 90-second countdown ticker, real-time matching, CSV export, and isolated Demo Mode.
- `ui/screens/*` — Landing & Google Sign-In, Role Selection, Pedestrian Dashboard, Rider Dashboard, Rider Alert Screen, Demo Mode, Alert History, Testing Dashboard, Profile & Settings, and About CrossAlert.

## 8. Database Structure (Cloud Firestore)
### Collection: `users/{userId}`
- `uid` (string, equals auth UID)
- `displayName` (string, 1–100)
- `email` (string, private to owner)
- `role` (`"pedestrian"` | `"rider"`, immutable on update)
- `createdAt` (server timestamp, immutable)
- `updatedAt` (optional server timestamp)

### Collection: `crossingRequests/{requestId}`
- `pedestrianUid` (string)
- `latitude` (number, -90..90), `longitude` (number, -180..180)
- `geohash` (string, precision 7 base32)
- `accuracyMetres` (number, 0..50)
- `status` (`"active"` | `"cancelled"`)
- `createdAt` (server timestamp)
- `expiresAt` (timestamp, 90 seconds after creation)
- `cancelledAt` (optional server timestamp)

> **TTL Policy Setup (Console):** In Firebase Console → Firestore → Time-to-live (TTL), create a TTL policy on collection group `crossingRequests` using field `expiresAt` for eventual automatic cleanup. Active alert filtering always evaluates `expiresAt` client-side so expired requests never trigger new alerts even before cleanup runs.

### Collection: `alertEvents/{eventId}`
- `requestId` (string, verified existing crossing request)
- `riderUid` (string, equals auth UID)
- `pedestrianUid` (string, denormalized for owner ack counts without exposing rider PII)
- `receivedAt` (server timestamp)
- `requestCreatedAt` (optional server timestamp for delivery delay calculation)
- `approximateDistanceMetres` (number, 0..5000)
- `gpsAccuracyMetres` (optional number)
- `headingAvailable` (boolean)
- `alertType` (`"visual"` | `"voice_visual"` | `"vibration_visual"` | `"full"`)
- `falseAlert` (boolean, editable only by owning rider)

## 9. Firebase Setup
Firebase is provisioned automatically for package `com.aistudio.crossalert.kpxmvr` with `app/google-services.json` and the named database resource in `app/src/main/res/values/firebase_applet_config.xml`.

## 10. Authentication Setup
Uses Google Sign-In via Jetpack `CredentialManager` (`GetSignInWithGoogleOption` for interactive sign-in, `GetGoogleIdOption` for silent startup sign-in). Anonymous and email/password auth are intentionally not enabled.

## 11. Firestore Security Rules
Defined in `firestore.rules` and verified locally via `firestore.test.js` (`@firebase/rules-unit-testing` against port `8085`). Enforces:
- Default-deny catch-all
- Unauthenticated access blocked across all collections
- Private user profile isolation and immutable `role`
- Pedestrian-only crossing request creation with coordinate/accuracy bounds
- Rider-role-gated active crossing request queries
- Terminal `cancelled` state and owner-only cancellation/deletion
- Rider-only alert event creation verified against an existing `crossingRequests` document

## 12. Location Configuration
Prototype testing defaults in `CrossAlertConfig`:
- Request TTL: `90 seconds`
- Warning radius: `150 metres` (adjustable 50–500 m in Profile & Settings)
- Max GPS accuracy limit: `50 metres`
- Listener reattach threshold: `45 metres`

## 13. How to Run the Application
1. Build with `./gradlew :app:assembleDebug` (or run inside AI Studio Build preview).
2. Run Firestore rules unit tests:
   ```bash
   FIRESTORE_EMULATOR_HOST="127.0.0.1:8085" node --test firestore.test.js
   ```
3. Run JVM unit tests:
   ```bash
   ./gradlew :app:testDebugUnitTest
   ```

## 14. Two-Smartphone Testing Instructions
1. Install CrossAlert on **two Android smartphones** connected to the internet and the same Firebase project.
2. Sign in with **Google Account A** on Phone 1 and choose **Pedestrian Mode**.
3. Sign in with **Google Account B** on Phone 2 and choose **Two-Wheeler Rider Mode**.
4. Grant location permissions outdoors for reliable GPS (< 50 m accuracy).
5. On Phone 2 (Rider), tap **ENABLE VOICE ALERT** then **START RIDER MODE**.
6. On Phone 1 (Pedestrian), tap **REQUEST CROSSING ALERT**.
7. Verify Phone 2 displays **PEDESTRIAN CROSSING REQUEST NEARBY**, speaks the warning, vibrates (if supported), and logs an `alertEvents` record that increments Phone 1's acknowledgement count.
8. Test cancellation, 90-second expiry, duplicate prevention, and moving beyond 150 m.

## 15. Demo Mode Instructions
Open the **Demo** tab for safe indoor hackathon presentations. A permanent **DEMO MODE – SIMULATED DATA** banner stays visible. Toggle between **Demo Pedestrian** and **Demo Rider**, adjust the simulated distance slider (10–250 m), and trigger sample voice/vibration alerts. Demo data never touches Firestore or Testing Dashboard stats.

## 16. Testing Results Format
The **Testing** tab computes real statistics exclusively from Firestore records and supports **Export CSV Observations** with columns:
`RecordType,ID,StatusOrAlertType,Timestamp,AccuracyMetres,DistanceMetres,DeliveryDelayMs,HeadingAvailable,FalseAlert`

## 17. Known Limitations
- **Foreground-only alerts:** Crossing alerts operate while the app is open in the foreground; suspended/closed background delivery is not claimed.
- **Heading reliability:** GPS bearing is unavailable when stationary and cannot guarantee a vehicle-pedestrian collision path.
- **No road-network snapping:** Distance uses great-circle Haversine metres, not actual lane geometry.
- **Prototype thresholds:** 150 m radius and 50 m accuracy are initial testing defaults, not certified road safety limits.

## 18. Future Improvements
- Firebase Cloud Messaging (FCM) / Web Push VAPID notifications via a secure server-side dispatcher and service worker.
- Map-matching and road-lane heading refinement.
- Automated Firestore TTL monitoring and anonymized aggregated CoERS evaluation dashboards.

## 19. Team Members & Assigned Roles (Team CYBERPUNKS)
1. **Kofi Anand N** — Team Leader and Project Researcher
2. **Sabapathy S S** — Frontend Developer
3. **Pavan Sreeram M** — Backend and Integration Developer
4. **Nandhini K** — Testing and Documentation Lead
