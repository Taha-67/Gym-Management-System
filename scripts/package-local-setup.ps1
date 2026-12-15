[CmdletBinding()]
param([string]$JdkHome = $env:JAVA_HOME)

$ErrorActionPreference = 'Stop'
if ($env:OS -ne 'Windows_NT') { throw 'Build this image on Windows.' }
if (!$JdkHome) { $JdkHome = Split-Path (Split-Path (Get-Command java.exe).Source) }
$JdkHome = (Resolve-Path -LiteralPath $JdkHome).Path
$metadata = Get-Content -Raw -LiteralPath (Join-Path $JdkHome 'release')
if ($metadata -notmatch '(?m)^JAVA_VERSION="21(?:\.|")' -or
    $metadata -notmatch '(?m)^OS_ARCH="(?:x86_64|amd64)"' -or
    $metadata -notmatch '(?m)^IMPLEMENTOR="Eclipse Adoptium"') {
    throw 'Use a Windows x64 Eclipse Temurin JDK 21. Set JAVA_HOME or pass -JdkHome.'
}

function Invoke-Checked {
    param([string]$Executable, [string[]]$Arguments)
    & $Executable @Arguments
    if ($LASTEXITCODE -ne 0) { throw "$Executable failed with exit code $LASTEXITCODE." }
}

$root = Split-Path -Parent $PSScriptRoot
$target = Join-Path $root 'target'
$dist = Join-Path $root 'dist'
$work = Join-Path $target ('local-setup-' + [guid]::NewGuid().ToString('N'))
$appInput = Join-Path $work 'input'
$runtime = Join-Path $work 'runtime'
$payload = Join-Path $work 'payload'
$archive = Join-Path $dist 'GymStack-Local-Setup.zip'
$temporaryZip = Join-Path $work 'GymStack-Local-Setup.zip'
$previousJavaHome = $env:JAVA_HOME

[xml]$pom = Get-Content -Raw -LiteralPath (Join-Path $root 'pom.xml')
$version = $pom.project.version
# jpackage requires a numeric application version on Windows.
$appVersion = $version -replace '-SNAPSHOT$', ''
$javafx = $pom.project.properties.'javafx.version'
$jna = ($pom.project.dependencies.dependency | Where-Object { $_.artifactId -eq 'jna' }).version
$sqlite = ($pom.project.dependencies.dependency | Where-Object { $_.artifactId -eq 'sqlite-jdbc' }).version
$pdfbox = $pom.project.properties.'pdfbox.version'
$jar = "$($pom.project.artifactId)-$version.jar"
$required = @('GymStack.exe', 'runtime/bin/server/jvm.dll', 'runtime/legal/java.base/LICENSE',
    "app/$jar", 'app/GymStack.cfg', 'INSTALL.md', 'Project Source/pom.xml',
    'Project Source/scripts/package-local-setup.ps1', 'licenses/README.md',
    'licenses/Inter-OFL.txt', 'licenses/OpenJFX/LICENSE', 'licenses/GymStack-maven-sbom.json',
    'licenses/Application-jars.sha256', "app/jna-$jna.jar", "app/sqlite-jdbc-$sqlite.jar",
    "app/pdfbox-$pdfbox.jar")
$required += @('base', 'graphics', 'controls') | ForEach-Object { "app/javafx-$_-$javafx-win.jar" }

New-Item -ItemType Directory -Force -Path $appInput, $payload, $dist | Out-Null
Push-Location -LiteralPath $root
try {
    $env:JAVA_HOME = $JdkHome
    Invoke-Checked "$root\mvnw.cmd" @('-B', 'package')
    Invoke-Checked "$root\mvnw.cmd" @('-B', 'org.apache.maven.plugins:maven-dependency-plugin:3.8.1:copy-dependencies',
        '-DincludeScope=runtime', '-DincludeGroupIds=org.openjfx', '-DincludeClassifiers=win', "-DoutputDirectory=$appInput")
    Invoke-Checked "$root\mvnw.cmd" @('-B', 'org.apache.maven.plugins:maven-dependency-plugin:3.8.1:copy-dependencies',
        '-DincludeScope=runtime', '-DincludeGroupIds=net.java.dev.jna,io.github.willena,org.apache.pdfbox,commons-logging', "-DoutputDirectory=$appInput")
    Copy-Item -LiteralPath (Join-Path $target $jar) -Destination $appInput
    foreach ($module in @('base', 'graphics', 'controls')) {
        if (!(Test-Path -LiteralPath (Join-Path $appInput "javafx-$module-$javafx-win.jar") -PathType Leaf)) {
            throw "Missing Windows x64 JavaFX $module dependency."
        }
    }

    Invoke-Checked "$JdkHome\bin\jlink.exe" @('--add-modules', 'java.desktop,java.logging,java.sql,java.xml,jdk.unsupported,jdk.localedata',
        '--include-locales', 'en,hi,de,fr,es,ja,ar', '--strip-debug', '--no-header-files', '--no-man-pages', '--compress=zip-6', '--output', $runtime)
    Invoke-Checked "$JdkHome\bin\jpackage.exe" @('--type', 'app-image', '--name', 'GymStack', '--app-version', $appVersion,
        '--dest', $payload, '--input', $appInput, '--main-jar', $jar, '--main-class', 'in.ironline.ui.PortableLauncher',
        '--runtime-image', $runtime, '--icon', (Join-Path $PSScriptRoot 'gymstack.ico'),
        '--description', 'GymStack Gym Management System')

    $image = Join-Path $payload 'GymStack'
    $sources = Join-Path $image 'Project Source'
    # Deliberately include only project source and documentation. Live data and Git metadata stay local.
    $sourcePaths = @('src/main', 'src/test', '.mvn/wrapper', '.github/workflows',
        'tests/browser/.gitignore', 'tests/browser/package.json', 'tests/browser/package-lock.json',
        'tests/browser/playwright.config.mjs', 'tests/browser/server.mjs', 'tests/browser/showcase.spec.mjs', 'tests/browser/operations.spec.mjs',
        'scripts/package-local-setup.ps1', 'scripts/verify-portable.ps1', 'scripts/gymstack.ico',
        'scripts/package-unix.sh', 'scripts/verify-unix.sh', 'scripts/gymstack.png',
        'docs/gymstack-logo.svg', 'docs/screenshots', 'docs/design-reference', 'docs/releases',
        'docs/CROSS_PLATFORM_AND_COMMERCIAL_READINESS.md', 'docs/SECURITY_AND_PRIVACY.md', 'docs/v2-commercial-readiness.md',
        'docs/final-desktop/interaction.mp4', 'docs/final-desktop/exact-dashboard', 'site', 'licenses',
        'pom.xml', 'mvnw', 'mvnw.cmd', 'launch.cmd', 'launch.sh', '.gitignore', '.gitattributes',
        'README.md', 'DESIGN.md', 'INSTALL.md', 'AGENTS.md')
    foreach ($entry in $sourcePaths) {
        $destination = Join-Path $sources $entry
        New-Item -ItemType Directory -Path (Split-Path -Parent $destination) -Force | Out-Null
        Copy-Item -LiteralPath (Join-Path $root $entry) -Destination $destination -Recurse
    }
    Copy-Item -LiteralPath (Join-Path $root 'INSTALL.md') -Destination $image
    Copy-Item -LiteralPath (Join-Path $root 'licenses') -Destination $image -Recurse
    Copy-Item -LiteralPath (Join-Path $root 'docs/SECURITY_AND_PRIVACY.md') -Destination $image
    Copy-Item -LiteralPath (Join-Path $target 'GymStack-maven-sbom.json') -Destination (Join-Path $image 'licenses')
    $jarHashes = Get-ChildItem -LiteralPath $appInput -File -Filter '*.jar' | Sort-Object Name | ForEach-Object {
        $digest = (Get-FileHash -LiteralPath $_.FullName -Algorithm SHA256).Hash.ToLowerInvariant()
        "$digest  $($_.Name)"
    }
    Set-Content -LiteralPath (Join-Path $image 'licenses/Application-jars.sha256') -Value $jarHashes -Encoding ASCII
    Set-Content -LiteralPath (Join-Path $image 'licenses/Runtime-build.txt') -Value $metadata -Encoding UTF8

    foreach ($relative in $required) {
        if (!(Test-Path -LiteralPath (Join-Path $image $relative) -PathType Leaf)) {
            throw "The staged image is missing $relative."
        }
    }
    Add-Type -AssemblyName System.IO.Compression.FileSystem
    [IO.Compression.ZipFile]::CreateFromDirectory($payload, $temporaryZip, [IO.Compression.CompressionLevel]::Optimal, $false)
    $zip = [IO.Compression.ZipFile]::OpenRead($temporaryZip)
    try {
        $entries = $zip.Entries | ForEach-Object { $_.FullName.Replace([IO.Path]::DirectorySeparatorChar, [char]'/') }
        foreach ($relative in $required) {
            if ($entries -notcontains "GymStack/$relative") { throw "The archive is missing $relative." }
        }
    } finally {
        $zip.Dispose()
    }

    Move-Item -LiteralPath $temporaryZip -Destination $archive -Force
    $hash = (Get-FileHash -LiteralPath $archive -Algorithm SHA256).Hash.ToLowerInvariant()
    Set-Content -LiteralPath "$archive.sha256" -Value "$hash  GymStack-Local-Setup.zip" -Encoding ASCII
    Write-Output "Created $archive"
    Write-Output "SHA-256 $hash"
} finally {
    $env:JAVA_HOME = $previousJavaHome
    Pop-Location
    $resolvedWork = (Resolve-Path -LiteralPath $work).Path
    $resolvedTarget = (Resolve-Path -LiteralPath $target).Path
    if ((Split-Path -Parent $resolvedWork) -eq $resolvedTarget -and
        (Split-Path -Leaf $resolvedWork) -match '^local-setup-[a-f0-9]{32}$') {
        Remove-Item -LiteralPath $resolvedWork -Recurse -Force
    }
}
