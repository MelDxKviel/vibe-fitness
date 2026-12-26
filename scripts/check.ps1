# Run in a checkout with either the local toolchain or JAVA_HOME and ANDROID_HOME.
[CmdletBinding()]
param([switch]$Release)
$ErrorActionPreference = 'Stop'
Push-Location (Split-Path -Parent $PSScriptRoot)
try {
    $gradle = '.\gradlew.bat'
    if (Test-Path '.tools/gradle-8.11.1/bin/gradle.bat') {
        $env:JAVA_HOME = (Get-ChildItem -LiteralPath '.tools' -Filter 'jdk-17*' -Directory | Select-Object -First 1).FullName
        $env:ANDROID_HOME = (Resolve-Path '.tools/sdk').Path
        $env:ANDROID_USER_HOME = "$pwd\.tools\android"
        $env:GRADLE_USER_HOME = "$pwd\.tools\cache"
        $gradle = '.\.tools\gradle-8.11.1\bin\gradle.bat'
    }
    $variant = 'Debug'
    if ($Release) {
        if (!(Test-Path '.signing/vibe.p12') -or !(Test-Path '.signing/password.txt')) {
            throw 'Missing local signing identity. See README.'
        }
        $variant = 'Release'
    }
    & $gradle :core:test :app:testDebugUnitTest :wear:testDebugUnitTest :app:lintDebug :wear:lintDebug ":app:assemble$variant" ":wear:assemble$variant" --continue
    if ($LASTEXITCODE) { throw 'Android verification failed' }
    if ($Release) {
        $out = New-Item -ItemType Directory -Force -Path 'dist'
        $screens = New-Item -ItemType Directory -Force -Path 'dist/screens'
        Copy-Item -Path 'app/build/screens/*.png','wear/build/screens/*.png' -Destination $screens.FullName -Force
        Copy-Item -LiteralPath 'docs/preview.html' -Destination $out.FullName -Force
        $identity = $null
        foreach ($target in 'app','wear') {
            $apk = "$target/build/outputs/apk/release/$target-release.apk"
            $certs = & "$env:ANDROID_HOME\build-tools\35.0.0\apksigner.bat" verify --print-certs $apk
            if ($LASTEXITCODE) { throw "Invalid signature on $apk" }
            $cert = $certs | Select-String 'certificate SHA-256 digest' | Select-Object -First 1 -ExpandProperty Line
            if (!$cert -or ($identity -and $identity -ne $cert)) { throw 'Signing certificates differ' }
            $identity = $cert
            $label = if ($target -eq 'wear') { 'Watch' } else { 'Phone' }
            Copy-Item -LiteralPath $apk -Destination (Join-Path $out.FullName "Vibe-Fitness-$label.apk") -Force
        }
        Get-FileHash -Algorithm SHA256 -Path 'dist/Vibe-Fitness-*.apk' |
            ForEach-Object { $_.Hash + '  ' + (Split-Path -Leaf $_.Path) } |
            Set-Content -LiteralPath 'dist/SHA256SUMS.txt' -Encoding ascii
    }
} finally {
    Pop-Location
}
