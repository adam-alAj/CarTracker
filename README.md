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
1. Install your privately signed `CarTracker.apk`, kept with its signing key (allow "install unknown apps").
   `CarTracker.apk` on the **Releases** page also works, but is signed with a one-off key unless the signing
   secrets below are set, so switching between builds needs an uninstall.
2. Open CarTracker, paste the **setup code**, then tap buttons 1 to 5 in order. In step 3 choose **Allow all the time**.
3. Xiaomi / HyperOS settings (menu names vary by version):
   - Settings → Apps → Manage apps → CarTracker → **Autostart: on**
   - Same page → Battery saver → **No restrictions**
   - Open recent apps, long-press CarTracker → **Lock**
   - Keep **Location** on and Battery Saver mode off.
4. Reboot once and check that the CarTracker notification returns by itself.

The notification shows GPS state, send result and time of the last successful send.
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
- Secrets are never in the APK or this repository. The database keeps only the latest position.
- Supabase's linter warns that the two `SECURITY DEFINER` functions are publicly callable. This is intended.

## Set up from scratch / rotate keys
1. Create a free Supabase project and run `supabase/migrations/*.sql` in order.
2. Run `python3 supabase/register_device.py` (pass the existing device ID to rotate), then run the printed SQL.
3. Put the project URL and publishable key in `android/app/build.gradle.kts`, `web/config.js`
   and the CSP line of `web/index.html`.

No environment variables are needed. Optional GitHub Actions secrets keep one signing key across builds
(without them, uninstall the old app before installing a new build):

```
keytool -genkeypair -keystore ct.p12 -storetype PKCS12 -alias cartracker -keyalg RSA -keysize 3072 -validity 10000 -dname CN=CarTracker
base64 -w0 ct.p12        # secret KEYSTORE_B64
                         # secret KEYSTORE_PASSWORD = the password you typed
```

## Build, test, deploy
Pushing to `main` runs the tests, builds the APK into a Release and publishes `web/` to the `gh-pages` branch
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
| "setup code rejected" | Paste the code again (the app retries every 5 minutes until fixed) |
| "Waiting for GPS" | Give the phone a view of the sky; the first fix can take minutes |
| "no internet, will retry" | SIM data on; it sends again as soon as the connection is validated |
| Stops with screen off | Redo the Xiaomi settings above |
| Nothing after reboot | Location must be "Allow all the time" and Autostart on |
| Dashboard cannot reach server | Project may be paused: restore it in Supabase |
| Grey map | Ad or privacy blocker removing the Referer header |
