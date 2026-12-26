# Stage locally signed binaries. Only the tag workflow can promote this draft.
[CmdletBinding()]
param()
$ErrorActionPreference = 'Stop'
Push-Location (Split-Path -Parent $PSScriptRoot)
try {
    $repo = 'MelDxKviel/vibe-fitness'
    $head = git rev-parse HEAD
    if (!$head -or (git status --porcelain) -or $head -ne (git rev-parse origin/main)) {
        throw 'Push the clean release commit to origin/main first.'
    }
    & "$PSScriptRoot/check.ps1" -Release
    $metadata = Get-Content -Raw -LiteralPath 'app/build/outputs/apk/release/output-metadata.json' | ConvertFrom-Json
    $version = $metadata.elements[0].versionName
    $tag = "v$version"
    if ($head -ne (git rev-parse HEAD) -or (git status --porcelain)) { throw 'Checkout changed while building.' }
    $notes = @('--generate-notes')
    if (Test-Path -LiteralPath "docs/releases/$version.md") {
        $notes = @('--notes-file', "docs/releases/$version.md")
    }
    gh release create $tag --repo $repo --draft --target $head --title "Vibe Fitness $version" @notes `
        dist/Vibe-Fitness-Phone.apk dist/Vibe-Fitness-Watch.apk dist/SHA256SUMS.txt "dist/Vibe-Fitness-$version.zip"
    if ($LASTEXITCODE) { throw 'Could not stage release.' }
    git tag $tag $head
    if ($LASTEXITCODE) { throw 'Could not create tag.' }
    git push origin "refs/tags/$tag"
    if ($LASTEXITCODE) { throw 'Tag push failed.' }
} finally {
    Pop-Location
}
