param(
    [ValidateSet('Release', 'Debug')]
    [string]$Variant = 'Release',
    [string[]]$Tasks = @(),
    [string]$GithubRepo = 'pengyuyan29/gradebook-personal',
    [switch]$UpdateManifest,
    [switch]$SkipCertCheck
)

. (Join-Path $PSScriptRoot 'android-env.ps1')

# 读取唯一版本源 android/version.properties
$versionPropsPath = Join-Path $gradeRoot 'android/version.properties'
$versionName = '1.0.0'
$versionCode = 100
if (Test-Path -LiteralPath $versionPropsPath) {
    foreach ($line in Get-Content -LiteralPath $versionPropsPath) {
        if ($line -match '^\s*VERSION_NAME\s*=\s*(.+)\s*$') { $versionName = $Matches[1].Trim() }
        if ($line -match '^\s*VERSION_CODE\s*=\s*(\d+)\s*$') { $versionCode = [int]$Matches[1] }
    }
}

if (-not $Tasks -or $Tasks.Count -eq 0) {
    if ($Variant -eq 'Release') {
        $Tasks = @('assembleRelease', 'testDebugUnitTest', 'lintDebug')
    } else {
        $Tasks = @('assembleDebug', 'testDebugUnitTest', 'lintDebug')
    }
}

Push-Location (Join-Path $gradeBuildRoot 'android')
try {
    $aapt2 = Join-Path $env:ANDROID_HOME 'build-tools/36.0.0/aapt2.exe'
    $extra = @(
        "-Pgradebook.githubRepo=$GithubRepo",
        '--console=plain',
        '--no-daemon'
    )
    if (Test-Path -LiteralPath $aapt2) { $extra += "-Pandroid.aapt2FromMavenOverride=$aapt2" }
    if ($gradeGradle) { & $gradeGradle @Tasks @extra }
    else { & .\gradlew.bat @Tasks @extra }
    if ($LASTEXITCODE -ne 0) { throw "Android build failed ($LASTEXITCODE)" }

    $apk = if ($Variant -eq 'Release') {
        Join-Path $gradeRoot 'android/app/build/outputs/apk/release/app-release.apk'
    } else {
        Join-Path $gradeRoot 'android/app/build/outputs/apk/debug/app-debug.apk'
    }

    if (Test-Path -LiteralPath $apk) {
        # 校验 APK 签名完整性与固定证书 SHA-256 指纹，杜绝签名意外漂移
        $apksigner = Join-Path $env:ANDROID_HOME 'build-tools/36.0.0/apksigner.bat'
        $certSha = ''
        if (Test-Path -LiteralPath $apksigner) {
            $verifyOut = & $apksigner verify --print-certs $apk
            if ($LASTEXITCODE -ne 0) { throw "APK signature verification failed!" }
            $shaMatch = ($verifyOut | Select-String 'Signer #1 certificate SHA-256 digest:\s*([0-9a-fA-F]{64})' | Select-Object -First 1)
            if ($shaMatch) { $certSha = $shaMatch.Matches[0].Groups[1].Value.ToLower() }
            $expectedPath = Join-Path $gradeRoot 'android/signing/expected-cert-sha256.txt'
            if (-not $SkipCertCheck -and (Test-Path -LiteralPath $expectedPath)) {
                $expectedSha = ([IO.File]::ReadAllText($expectedPath) -replace '[^0-9a-fA-F]', '').ToLower()
                if ($expectedSha -and $certSha -ne $expectedSha) {
                    throw "SIGNATURE MISMATCH! Expected cert SHA-256 [$expectedSha] but got [$certSha]. Refusing to publish APK."
                }
            }
        }

        $delivery = Join-Path $gradeRoot 'dist/android'
        New-Item -ItemType Directory -Force -Path $delivery | Out-Null
        $suffix = if ($Variant -eq 'Debug') { '-debug' } else { '' }
        $fileName = "gradebook-personal-$versionName$suffix.apk"
        $outApk = Join-Path $delivery $fileName
        Copy-Item -LiteralPath $apk -Destination $outApk -Force
        $hashObj = Get-FileHash -LiteralPath $outApk -Algorithm SHA256
        $sizeBytes = (Get-Item -LiteralPath $outApk).Length

        Write-Host ""
        Write-Host "=== Android Build Artifact ===" -ForegroundColor Cyan
        Write-Host "Variant       : $Variant"
        Write-Host "Version       : v$versionName (versionCode=$versionCode)"
        Write-Host "Output APK    : $outApk"
        Write-Host "Size (Bytes)  : $sizeBytes ($([math]::Round($sizeBytes / 1MB, 2)) MB)"
        Write-Host "APK SHA-256   : $($hashObj.Hash)"
        if ($certSha) { Write-Host "Cert SHA-256  : $certSha (VERIFIED)" -ForegroundColor Green }

        if ($UpdateManifest -and $Variant -eq 'Release') {
            $manifestPath = Join-Path $gradeRoot 'release/android-latest.json'
            if (Test-Path -LiteralPath $manifestPath) {
                $json = Get-Content -LiteralPath $manifestPath -Raw -Encoding UTF8 | ConvertFrom-Json
                $json.versionName = $versionName
                $json.versionCode = $versionCode
                $json.releasedAt = (Get-Date).ToString('yyyy-MM-dd')
                $json.fileName = $fileName
                $json.downloadUrl = "https://github.com/$GithubRepo/releases/download/v$versionName/$fileName"
                $json.githubReleaseUrl = "https://github.com/$GithubRepo/releases/tag/v$versionName"
                $json.sha256 = $hashObj.Hash.ToUpper()
                $json.sizeBytes = $sizeBytes
                $rendered = $json | ConvertTo-Json -Depth 6
                [IO.File]::WriteAllText($manifestPath, $rendered + "`n", [Text.UTF8Encoding]::new($false))
                Write-Host "Manifest Sync : Updated $manifestPath" -ForegroundColor Green
                $syncScript = Join-Path $PSScriptRoot 'sync-version.ps1'
                if (Test-Path -LiteralPath $syncScript) {
                    & $syncScript -GithubRepo $GithubRepo
                }
            }
        }
    }
} finally { Pop-Location }
