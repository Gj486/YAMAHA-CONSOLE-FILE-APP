# Yamaha Show Tool

An Android app (Jetpack Compose, MVVM, minSdk 26) for live-sound engineers to inspect
Yamaha console data on a phone via USB-OTG using the Storage Access Framework.

## Modules

- **Editor** — open a Yamaha CSVs (CL/QL/DM7), edit channels, patch, +48V, phase, HA gain,
  validate, batch rename, save as CSV (byte-exact round-trip for untouched fields).
- **Inspector** — read-only binary inspector for `.CLF` / `.QLF` / `.M7C` files, with
  chunk walking, string extraction (ASCII + UTF-16LE), whole-file and block-level diff.

**The app never writes binary data.** Only CSV is written, via SAF `CreateDocument("text/csv")`.

## Architecture
