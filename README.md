# ReMeta

ReMeta is a Kotlin Multiplatform rewrite of the original Java Mobi Metadata
Editor. The Windows release includes its own runtime, so end users do not need
to install Java.

## Windows development

Requirements:

- JDK 21
- Windows 10 or newer

Local tools, SDKs, signing keys, emulator images, build outputs, sample books,
and release artifacts should stay outside the source tree. By default,
`dev-env.ps1` places local development state under the current user's local app
data directory. Set `ANDROID_DEV_TOOLS_ROOT` first to use a different external
directory.

Run the following in PowerShell to point the current shell at that layout:

```powershell
Set-ExecutionPolicy -Scope Process Bypass
. .\dev-env.ps1
```

If `ANDROID_HOME` is not set, copy `local.properties.example` to
`local.properties` and adjust the SDK path. Set `REMETA_SAMPLE_BOOKS_DIR` to a
local directory containing sample books when running integration tests that need
real MOBI/AZW/AZW3 files.

```powershell
remeta-gradle test
remeta-gradle :desktopApp:run
remeta-gradle :desktopApp:packageWindowsMsi
remeta-gradle :desktopApp:packagePortable
```

The MSI and portable ZIP include:

- `ReMeta.exe`: persistent launcher plus independent book editor windows.
- `ReMetaWhisperPrep.exe`: source-compatible interactive ASIN/CDEType batch tool.
- `.mobi`, `.azw`, and `.azw3` file association support.

## Format support

ReMeta displays and writes metadata in MOBI7, KF8/AZW3, hybrid, and DRM-protected
containers. Hybrid saves update only the first MOBI header, matching the source
software. DRM content is never decrypted. Every output is reparsed and rejected
unless metadata, PDB offsets, and all records after Record 0 validate.

ReMeta was rewritten from the behavior of the original Java Mobi Metadata
Editor. See `THIRD_PARTY_NOTICES.md` for the original MIT license notice.
