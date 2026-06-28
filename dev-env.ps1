$ErrorActionPreference = "Stop"

$defaultRoot = if ($env:LOCALAPPDATA) {
    Join-Path $env:LOCALAPPDATA "ReMetaDev"
} else {
    Join-Path $HOME ".remeta-dev"
}

$root = if ($env:ANDROID_DEV_TOOLS_ROOT) {
    $env:ANDROID_DEV_TOOLS_ROOT
} else {
    $defaultRoot
}

$tools = Join-Path $root "Tools"
$projectLocal = Join-Path $root "project"

$env:JAVA_HOME = Join-Path $tools "jdk21\jdk-21.0.11"
$env:ANDROID_HOME = Join-Path $tools "android-sdk"
$env:ANDROID_SDK_ROOT = $env:ANDROID_HOME
$env:ANDROID_USER_HOME = Join-Path $tools "android-user-home"
$env:ANDROID_EMULATOR_HOME = $env:ANDROID_USER_HOME
$env:ANDROID_AVD_HOME = Join-Path $env:ANDROID_USER_HOME "avd"
$env:GRADLE_USER_HOME = Join-Path $tools "gradle-user-home"
$env:REMETA_BUILD_DIR = Join-Path $projectLocal "build-cache"
$env:REMETA_DIST_DIR = Join-Path $projectLocal "dist"
$env:REMETA_SIGNING_DIR = Join-Path $projectLocal "local-signing"
$env:REMETA_GRADLE_PROJECT_CACHE = Join-Path $projectLocal "gradle-project-cache"
$env:REMETA_KOTLIN_PROJECT_DIR = Join-Path $projectLocal "kotlin-project"

$sampleBooksDirectory = Get-ChildItem -LiteralPath $projectLocal -Directory -ErrorAction SilentlyContinue |
    Where-Object {
        Get-ChildItem -LiteralPath $_.FullName -Filter "*.azw3" -File -ErrorAction SilentlyContinue |
            Select-Object -First 1
    } |
    Select-Object -First 1
if ($sampleBooksDirectory) {
    $env:REMETA_SAMPLE_BOOKS_DIR = $sampleBooksDirectory.FullName
}

$pathEntries = @(
    (Join-Path $env:JAVA_HOME "bin"),
    (Join-Path $env:ANDROID_HOME "platform-tools"),
    (Join-Path $env:ANDROID_HOME "cmdline-tools\latest\bin")
)

$reversedPathEntries = $pathEntries.Clone()
[array]::Reverse($reversedPathEntries)

foreach ($entry in $reversedPathEntries) {
    if ((Test-Path -LiteralPath $entry) -and ($env:PATH -notlike "*$entry*")) {
        $env:PATH = "$entry;$env:PATH"
    }
}

function Invoke-ReMetaGradle {
    & (Join-Path $PSScriptRoot "gradlew.bat") `
        --gradle-user-home $env:GRADLE_USER_HOME `
        --project-cache-dir $env:REMETA_GRADLE_PROJECT_CACHE `
        "-Dkotlin.project.persistent.dir=$($env:REMETA_KOTLIN_PROJECT_DIR)" `
        @args
}
Set-Alias -Name remeta-gradle -Value Invoke-ReMetaGradle -Scope Global

Write-Output "ReMeta development environment is active for this PowerShell session."
