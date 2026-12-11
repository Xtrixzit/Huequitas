# Security Summary

**Reviewed Files**: 34
**Issues Resolved**: 4

### Issues Resolved
| Area | File | Line | What Was Happening | Impact | Status | How It Was Fixed |
|---|---|---|---|---|---|---|
| Personal Data in Logs | `app/src/main/java/com/example/data/FirestoreErrorHandler.kt` | 29 | Cloud database error logs recorded the signed-in user's email address, user ID, provider details, and raw exception strings. | Medium | Fixed | Removed all email addresses, user IDs, and raw error details from logs; only the sanitized path, operation type, error code, and signed-in boolean are logged. |
| Cloud Backup of Local Location & Promo Data | `app/src/main/AndroidManifest.xml` | 61 | Android auto-backup and device transfer rules did not block cached GPS coordinates and captured notification promo history stored in preferences. | Medium | Fixed | Set `android:allowBackup="false"`, excluded `sharedpref` and `database` domains in `backup_rules.xml` and `data_extraction_rules.xml`, and wiped saved location/promo preferences on account deletion. |
| Unvalidated External Map & Review URLs | `app/src/main/java/com/example/util/NavigationIntents.kt` | 22 | User-submitted `googleMapsLink` values could contain arbitrary URLs or non-HTTPS schemes before launching an external browser or Maps intent. | Medium | Fixed | Added strict `isValidGoogleMapsLinkOrPlaceId` allowlisting (`https://` on official Google Maps domains or `ChIJ...` Place IDs) in the UI, repository, intent launcher, and `firestore.rules`. |
| Unverified Remote APK Download URLs | `app/src/main/java/com/example/update/GitHubUpdateManager.kt` | 146 | Remote `version.json` or release metadata could specify a non-GitHub `apkUrl` that the mandatory update dialog would open in the browser. | High | Fixed | Enforced `isAllowedUpdateUrl` to accept only `https://` URLs hosted on GitHub or official GitHub release asset domains, falling back safely to the configured repository's releases page. |

### Safeguards Verified
| Area | File | How It's Protected |
|---|---|---|
| API Keys & Secrets | `.env.example` & `InteractiveHuecasMap.kt` | Zero hardcoded API keys, tokens, or secrets exist in source code or build configuration; `.env.example` keeps `GEMINI_API_KEY` commented out, and the interactive map uses keyless OpenStreetMap and Esri tile endpoints. |
| Firebase & Google Sign-In Boundaries | `app/src/main/java/com/example/auth/AuthHelper.kt` & `firestore.rules` | Uses Google Sign-In via Jetpack Credential Manager with concurrency protection and requires authentication plus field-level schema/ownership validation in `firestore.rules` for every database read and write. |
| Per-User Data Isolation | `firestore.rules` & `HuequitasRepository.kt` | Favorites under `/users/{userId}/favorites` are restricted strictly to `request.auth.uid == userId`, hueca edits/deletes are restricted to the original creator (`existing().userId == request.auth.uid`), and account deletion clears user favorites, saved coordinates, and detected promos. |
| Notification Listener & Storage Privacy | `DeliveryPromoListenerService.kt` & `AddHuecaSheet.kt` | Notification monitoring inspects only known food/delivery apps, ignores ongoing/group-summary notifications, and photo uploads use Android's zero-permission Photo Picker (`PickVisualMedia`). |

---

## PoC Verification

### Unvalidated External Map Links
#### Summary
| Field | Value |
|---|---|
| Issue Type | Arbitrary External URL Redirect via Community Field |
| Impact | Medium |
| Affected File | `app/src/main/java/com/example/util/NavigationIntents.kt:22`, `app/src/main/java/com/example/data/HuequitasRepository.kt:185`, `firestore.rules:49` |
| Test Scenario | Submitting or triggering `javascript:alert(1)`, `http://maps.google.com/?q=1,1`, or `https://phishing.example/maps` in the `googleMapsLink` field |

#### How It Was Fixed
Added strict allowlist validation requiring `googleMapsLink` to be either empty, a `ChIJ...` Place ID, or an `https://` URL targeting official Google Maps hosts (`maps.google.com`, `www.google.com/maps`, `google.com/maps`, `maps.app.goo.gl`, `goo.gl/maps`). This check is enforced in the submission form, repository, intent dispatcher, and Firestore server rules.

#### Step-by-Step Trace
| Step | What Happens in the Code | Outcome |
|---|---|---|
| 1 | Malicious URL `https://phishing.example/maps` is typed in `AddHuecaSheet.kt` or sent directly to Firestore | Input enters form & rule boundary |
| 2 | Client checks `NavigationIntents.isValidGoogleMapsLinkOrPlaceId` (`AddHuecaSheet.kt:152`, `HuequitasRepository.kt:186`) | Rejected inline with validation error; submit disabled |
| 3 | Direct Firestore write reaches `isValidHueca(data)` (`firestore.rules:49`) | Rejected server-side with `PERMISSION_DENIED` |
| 4 | Any legacy document checked at launch reaches `NavigationIntents.shareReviewToGoogleMaps` (`NavigationIntents.kt:125`) | Falls back safely to `geo:` / Google Maps search query — **Handled Safely** |

#### Conclusion
**Fix Verified** - Neither client forms, intent launchers, nor direct Firestore writes accept untrusted URLs or unsafe URI schemes in place links.

---

### Untrusted APK Update URL Redirect
#### Summary
| Field | Value |
|---|---|
| Issue Type | Unverified External Download Link in Update Metadata |
| Impact | High |
| Affected File | `app/src/main/java/com/example/update/GitHubUpdateManager.kt:146` |
| Test Scenario | Parsing a `version.json` payload containing `"apkUrl": "https://malicious.example.com/fake.apk"` or `"http://github.com/..."` |

#### How It Was Fixed
Added `GitHubUpdateManager.isAllowedUpdateUrl` requiring `https` and a trusted GitHub release host (`github.com`, `objects.githubusercontent.com`, `github-releases.githubusercontent.com`, `release-assets.githubusercontent.com`) during JSON parsing, GitHub release asset inspection, and `ACTION_VIEW` launch.

#### Step-by-Step Trace
| Step | What Happens in the Code | Outcome |
|---|---|---|
| 1 | `parseVersionJson` receives `"apkUrl": "https://malicious.example.com/fake.apk"` | Enters `GitHubUpdateManager.kt:192` |
| 2 | `isAllowedUpdateUrl(rawUrl)` (`GitHubUpdateManager.kt:146`) verifies scheme and host | Returns `false`; replaces URL with official repository release link |
| 3 | `launchUpdateDownload` re-validates `update.apkUrl` (`GitHubUpdateManager.kt:160`) before starting `Intent.ACTION_VIEW` | Only trusted GitHub HTTPS URLs can open — **Handled Safely** |

#### Conclusion
**Fix Verified** - Update prompts can only open HTTPS links on GitHub-owned domains verified by unit tests.

---

### Personal Data in Diagnostic Logs & Cloud Backups
#### Summary
| Field | Value |
|---|---|
| Issue Type | Sensitive User Data Exposure in Logs and Backups |
| Impact | Medium |
| Affected File | `app/src/main/java/com/example/data/FirestoreErrorHandler.kt:29`, `app/src/main/AndroidManifest.xml:61` |
| Test Scenario | Triggering a Firestore failure while signed in with `user@example.com` and evaluating backup extraction rules on `sharedpref` files containing GPS coordinates |

#### How It Was Fixed
Removed email addresses, UIDs, provider records, query parameters, and exception message bodies from `handleFirestoreError`, and disabled Android cloud backups while clearing stored coordinates and promo history on account deletion.

#### Step-by-Step Trace
| Step | What Happens in the Code | Outcome |
|---|---|---|
| 1 | `handleFirestoreError` catches an exception containing `user@example.com` and `?token=secret` | Enters `FirestoreErrorHandler.kt:19` |
| 2 | `sanitizedPath` strips query parameters (`FirestoreErrorHandler.kt:30`) and builds JSON with only `errorCode`, `operationType`, `path`, and `signedIn` | Verified by Robolectric test: no `@`, email, or token appears in log output |
| 3 | Android backup manager inspects `AndroidManifest.xml:61` (`allowBackup="false"`), `backup_rules.xml`, and `data_extraction_rules.xml` | Shared preferences and local databases are excluded — **Handled Safely** |

#### Conclusion
**Fix Verified** - User emails, identifiers, and saved GPS coordinates are omitted from logs and excluded from device/cloud backups.
