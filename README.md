# Yamaha Show Tool (Android, Kotlin + Compose, MVVM)

## Architecture / البنية
Open in Android Studio (Koala+), let it generate the Gradle wrapper, run on a device with USB-OTG.
USB drives appear automatically in the system file picker; no storage permission is required.

## Read this first / مهم
1. Yamaha CSV columns are NOT officially documented. Matching is by header name via `Field.aliases` in
   `YamahaCsv.kt`. Export a CSV from your CL/QL/DM7 Editor, open it in a text editor, and adjust aliases
   (and `PatchPort.parse` syntax) to match. Unknown columns/lines are preserved on export.
2. Colour palette, name length (8) and HA gain range (-6..66) are in `Models.kt` – verify for your console.
3. Code was written without a compile in this environment: expect minor fixes on first build.
   Run `CsvRoundTripTest` first (`./gradlew test`).
4. Module 2 is read-only analysis. Never write binary files back to the console.

## Reverse-engineering workflow / طريقة العمل
Save scene A, change ONE thing (e.g. fader of CH1 by 1 dB), save scene B, load both in Inspector > Diff.
Tap a red row to see the bytes as u16/i16/i32/float (LE/BE). Same-offset diff only: if the file shifts
(inserted data) offsets drift; change values, not names/lengths, for clean diffs.
