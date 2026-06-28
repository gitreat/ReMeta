$ErrorActionPreference = 'Stop'

$exe = Join-Path $PSScriptRoot 'ReMeta.exe'
if (-not (Test-Path -LiteralPath $exe)) {
    throw "ReMeta.exe was not found next to this script."
}

$classes = 'HKCU:\Software\Classes'
$progId = 'ReMeta.Book'
New-Item -Path "$classes\$progId\shell\open\command" -Force | Out-Null
Set-ItemProperty -Path "$classes\$progId" -Name '(Default)' -Value 'ReMeta book' -Force
Set-ItemProperty -Path "$classes\$progId\shell\open\command" -Name '(Default)' -Value "`"$exe`" `"%1`"" -Force

foreach ($extension in @('.mobi', '.azw', '.azw3')) {
    New-Item -Path "$classes\$extension" -Force | Out-Null
    Set-ItemProperty -Path "$classes\$extension" -Name '(Default)' -Value $progId -Force
}

Write-Host 'Per-user file associations registered.'
