[CmdletBinding()]
param([string]$Archive = '')

$ErrorActionPreference = 'Stop'
if ($env:OS -ne 'Windows_NT') { throw 'Run this check on Windows.' }
if ([string]::IsNullOrWhiteSpace($Archive)) {
    $Archive = Join-Path $PSScriptRoot '../dist/GymStack-Local-Setup.zip'
}
$Archive = (Resolve-Path -LiteralPath $Archive).Path
$expectedHash = (Get-Content -LiteralPath "$Archive.sha256" -Raw).Trim() -split '\s+', 2
if ($expectedHash[0] -ne (Get-FileHash -LiteralPath $Archive -Algorithm SHA256).Hash) {
    throw 'The ZIP does not match its SHA-256 checksum.'
}

$scratch = Join-Path ([IO.Path]::GetTempPath()) ('GymStack portable check ' + [guid]::NewGuid().ToString('N'))
$profilePath = Join-Path $scratch 'Local profile'
$process = $null
$windowProcess = $null
$previousPath = $env:Path
$previousJavaHome = $env:JAVA_HOME
$previousLocalAppData = $env:LOCALAPPDATA
try {
    Expand-Archive -LiteralPath $Archive -DestinationPath $scratch
    $image = Join-Path $scratch 'GymStack'
    $launcher = Join-Path $image 'GymStack.exe'
    New-Item -ItemType Directory -Path $profilePath | Out-Null
    $env:LOCALAPPDATA = $profilePath
    $env:JAVA_HOME = $null
    $env:Path = "$env:SystemRoot\System32;$env:SystemRoot"
    $process = Start-Process -FilePath $launcher -WorkingDirectory $image -PassThru
    $demo = Join-Path $profilePath 'GymStack/data/demo.ser'
    $deadline = [DateTime]::UtcNow.AddSeconds(60)
    while ([DateTime]::UtcNow -lt $deadline) {
        $process.Refresh()
        if ($process.HasExited) { throw "GymStack stopped during startup with exit code $($process.ExitCode)." }
        # The Windows jpackage launcher starts a second instance to host the JVM.
        $windowProcess = Get-Process -Name 'GymStack' -ErrorAction SilentlyContinue |
            Where-Object { $_.Path -eq $launcher -and $_.MainWindowTitle -like 'GymStack*' } |
            Select-Object -First 1
        if ($windowProcess -and (Test-Path -LiteralPath $demo -PathType Leaf)) {
            Write-Output 'The extracted launcher opened GymStack and initialized the isolated Demo workspace.'
            return
        }
        Start-Sleep -Milliseconds 500
    }
    throw "GymStack startup timed out. Window detected: $([bool]$windowProcess). Demo initialized: $(Test-Path -LiteralPath $demo -PathType Leaf)."
} finally {
    $env:Path = $previousPath
    $env:JAVA_HOME = $previousJavaHome
    $env:LOCALAPPDATA = $previousLocalAppData
    if ($windowProcess -and !$windowProcess.HasExited) { $windowProcess.CloseMainWindow() | Out-Null }
    if ($process -and !$process.HasExited) {
        if (!$process.WaitForExit(5000)) {
            Get-Process -Name 'GymStack' -ErrorAction SilentlyContinue |
                Where-Object { $_.Path -eq $launcher } | Stop-Process
            $process.WaitForExit()
        }
    }
    if (Test-Path -LiteralPath $scratch) { Remove-Item -LiteralPath $scratch -Recurse -Force }
}
