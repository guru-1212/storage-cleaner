# CleanSpace: storage cleaner (Android)

Handover notes for Claude. Read this first in every session in this folder.

## What it does
Finds and cleans: duplicate photos (same content, MD5), similar photos (dHash + taken within 15 min, keeps the
sharpest), blurry photos (Laplacian variance on a 512-px copy; relaxed/normal/strict), dark photos, screenshots,
WhatsApp media (Images/Videos/Voice notes/Audio/Documents/Stickers/GIFs/Status, "Sent" copies), large files,
old downloads + APKs, empty folders / empty files / thumbnail cache. Recycle bin (off/3/7/30 days), before/after
result screen, history, protected folders, theme. No INTERNET permission, no ads.

## Code map
- `scan/Models.kt`: categories, CleanItem, `Classify` (file kinds, screenshots, WhatsApp labels). Pure, unit-tested.
- `scan/ImageMath.kt`: sharpness, brightness, dHash, blur labels, `Fmt` (sizes, "x days ago"). Pure, unit-tested.
- `scan/Scanner.kt`: MediaStore photos → analysis (cached in Room table `analysis`) → groups/categories; then a
  file walk (needs All files access) for WhatsApp, large files, downloads, junk. Skips Android/data, Android/obb,
  hidden folders (except .thumbnails/.Statuses) and protected folders.
- `scan/Cleaner.kt`: moves files to `getExternalFilesDir()/bin` (Room table `bin`) or deletes; restore; purge
  expired bin items at app start; history rows. `Storage.stat()` = total/free of internal storage.
- `scan/Breakdown.kt`: Home storage bar from MediaStore Files table.
- `ui/`: Onboarding (3 slides + PermissionScreen), Home, Review (+ full-screen Preview), Success, Bin + History,
  Settings (+ Protected folders), AppRoot (navigation), MainViewModel.

## Access model
- Android 11+: "All files access" (MANAGE_EXTERNAL_STORAGE) = full; READ_MEDIA_IMAGES/VIDEO = photos-only
  (scan photo categories, cannot delete). Android 8–10: READ+WRITE_EXTERNAL_STORAGE (+ requestLegacyExternalStorage).
- Play Store restricts MANAGE_EXTERNAL_STORAGE; fine for sideloaded APKs.

## Status (2026-12-01)
- v1 written and pushed; check the CI result. Not tested on a real phone yet.
- Likely tuning after real tests: blur thresholds (`ImageMath.blurThreshold`), similar-photo bits (6) / window
  (15 min), scan speed on phones with many photos.

## Build / constraints
- Same as PaisaTrack / PhoneGuard: company laptop, **no Java/Android SDK, do not install**. GitHub Actions builds
  the APK; same signing key as the other apps (`C:\intel(1)\paisatrack-signing\`, outside the repo) via 3 repo
  secrets KEYSTORE_BASE64, SIGNING_STORE_PASSWORD, SIGNING_KEY_ALIAS.
- Repo public; CI status via `https://api.github.com/repos/guru-1212/storage-cleaner/actions/runs`.
- Git identity for this repo only: guru-1212 / guru-1212@users.noreply.github.com. Ask Guru before commits/pushes.

## How Guru likes to work
- Plain, simple language (still learning). Short answers with steps.
