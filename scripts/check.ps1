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
    & $gradle :core:test :core:exportGuides :app:testDebugUnitTest :wear:testDebugUnitTest :app:lintDebug :wear:lintDebug ":app:assemble$variant" ":wear:assemble$variant" --continue
    if ($LASTEXITCODE) { throw 'Android verification failed' }
    if ($Release) {
        $out = New-Item -ItemType Directory -Force -Path 'dist'
        $screens = New-Item -ItemType Directory -Force -Path 'dist/screens'
        Copy-Item -Path 'app/build/screens/*.png','wear/build/screens/*.png' -Destination $screens.FullName -Force
        Copy-Item -LiteralPath 'docs/preview.html','core/build/guides.html' -Destination $out.FullName -Force
        $identity = $null
        $version = $null
        foreach ($target in 'app','wear') {
            $dir = "$target/build/outputs/apk/release"
            $apk = "$dir/$target-release.apk"
            $metadata = Get-Content -Raw -LiteralPath "$dir/output-metadata.json" | ConvertFrom-Json
            $name = $metadata.elements[0].versionName
            if ($name -notmatch '^\d+\.\d+\.\d+$' -or ($version -and $name -ne $version)) {
                throw 'Expected both APKs to have the same release version'
            }
            $version = $name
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

        $preview = Get-Content -Raw -LiteralPath 'dist/preview.html' -Encoding UTF8
        foreach ($link in [regex]::Matches($preview, '(?:src|href)="([^"]+)"')) {
            if (!(Test-Path -LiteralPath (Join-Path $out.FullName $link.Groups[1].Value) -PathType Leaf)) {
                throw "Missing file in preview: $($link.Value)"
            }
        }
        # The portable guide includes first launch and upgrade instructions only.
        $guide = (Get-Content -Raw -LiteralPath 'README.md' -Encoding UTF8) -split '(?m)(?=^## )'
        ($guide[0..3] -join '').Replace('dist/', '').Trim() |
            Set-Content -LiteralPath 'dist/README.md' -Encoding UTF8
        Compress-Archive -LiteralPath 'dist/Vibe-Fitness-Phone.apk','dist/Vibe-Fitness-Watch.apk',
            'dist/SHA256SUMS.txt','dist/preview.html','dist/guides.html','dist/screens','dist/README.md' `
            -DestinationPath "dist/Vibe-Fitness-$version.zip" -CompressionLevel Fastest -Force
    }
} finally {
    Pop-Location
}
