# CarTracker

Personal, single-vehicle GPS tracker that runs entirely on free tiers.

```
Android phone ──HTTPS every 30 s──▶ Supabase (2 RPC functions, 1 row) ◀── dashboard (GitHub Pages, Leaflet)
```

| Folder | Contents |
|---|---|
| `android/` | Kotlin foreground service, no third-party runtime libraries |
| `supabase/` | Migrations and `register_device.py` |
| `web/` | Static dashboard |
| `tests/` | Dashboard unit and browser tests |

## Install on the vehicle phone
The app has no UI. Its setup code is inside the APK, so keep that APK private.

```
./tools/embed_setup.sh CarTracker-unsigned.apk setup.txt cartracker-signing.p12 password.txt CarTracker.apk

adb connect <phone-ip>:5555
adb install -r CarTracker.apk
adb shell pm grant com.cartracker android.permission.ACCESS_FINE_LOCATION
adb shell pm grant com.cartracker android.permission.ACCESS_COARSE_LOCATION
adb shell pm grant com.cartracker android.permission.ACCESS_BACKGROUND_LOCATION
adb shell dumpsys deviceidle whitelist +com.cartracker
adb shell cmd location set-location-enabled true
adb shell am start -n com.cartracker/.StartActivity
adb logcat -s CarTracker
```

On Xiaomi also enable **Autostart** and set battery saver to **No restrictions** for CarTracker.
The status notification stays hidden unless `android.permission.POST_NOTIFICATIONS` is granted.
Android and Xiaomi can still stop background apps; uninterrupted operation is not guaranteed.

## Dashboard
Open `https://adam-alaj.github.io/CarTracker/` and enter the dashboard access key, or open
`…/CarTracker/#k=<key>` once. The key is remembered in that browser; "Forget access key" removes it.

| Badge | Meaning |
|---|---|
| Live | Phone reported and had a GPS fix within 90 s |
| Phone online, no GPS fix | Internet works, satellites do not; old position shown |
| STALE | No report for over 90 s (no signal, power off, or app stopped) |

## Security model
- Tables have RLS enabled, no policies and no grants: the public API cannot read or write them.
- `report_location` requires the device ID and device secret; `get_location` requires the dashboard key.
  Both secrets are random and stored only as SHA-256 hashes.
- The Supabase publishable key and URL in the code are public by design. No service-role key is used anywhere.
- Secrets are never in this repository. The installed APK holds the device secret (not the dashboard key). The database keeps only the latest position.
- Supabase's linter warns that the two `SECURITY DEFINER` functions are publicly callable. This is intended.

## Set up from scratch / rotate keys
1. Create a free Supabase project and run `supabase/migrations/*.sql` in order.
2. Run `python3 supabase/register_device.py` (pass the existing device ID to rotate), then run the printed SQL.
3. Put the project URL and publishable key in `android/app/build.gradle.kts`, `web/config.js`
   and the CSP line of `web/index.html`.

No environment variables are needed. Signing key (create once, keep private):

```
keytool -genkeypair -keystore cartracker-signing.p12 -storetype PKCS12 -alias cartracker -keyalg RSA -keysize 3072 -validity 10000 -dname CN=CarTracker
```

`setup.txt` holds the setup code on one line; `password.txt` holds the keystore password.

## Build, test, deploy
Pushing to `main` runs the tests, builds an unsigned APK into a Release and publishes `web/` to the `gh-pages` branch
(first time only: Settings → Pages → Deploy from a branch → `gh-pages` → `/ (root)`).
Locally: `gradle -p android testReleaseUnitTest assembleRelease` (JDK 17, Android SDK 35),
`node --test tests/status.test.js`, `node tests/dashboard.e2e.js` (needs Playwright).

## Free-tier limits
- **Supabase Free:** 500 MB database, 5 GB egress/month, 2 active projects, no backups, pauses after
  a week of low activity (restore it from the Supabase dashboard).
- **GitHub Pages:** public repository, 1 GB site, 100 GB/month soft bandwidth limit.
- **GitHub Actions:** free for public repositories on standard runners.
- **OpenStreetMap tiles:** light personal use under the [tile usage policy](https://operations.osmfoundation.org/policies/tiles/); no availability guarantee.
- **Mobile data:** the phone's SIM plan is not covered. Expect a few MB to a few tens of MB per day.

## Troubleshooting
| Symptom | Check |
|---|---|
| "setup code rejected" | Rebuild the APK with the right `setup.txt` |
| "Waiting for GPS" | Give the phone a view of the sky; the first fix can take minutes |
| "no internet, will retry" | SIM data on; it sends again as soon as the connection is validated |
| Stops with screen off | Redo the Xiaomi settings above |
| Nothing after reboot | Background location granted and Autostart on |
| Dashboard cannot reach server | Project may be paused: restore it in Supabase |
| Grey map | Ad or privacy blocker removing the Referer header |
