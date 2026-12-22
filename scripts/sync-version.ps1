<#
.SYNOPSIS
从唯一版本源（android/version.properties 与 release/android-latest.json）
自动同步全仓库所有版本号、APK 文件名、体积、SHA-256 与更新日志展示（site/、README.md）。
#>
param(
    [string]$GithubRepo = 'pengyuyan29/gradebook-personal'
)

$ErrorActionPreference = 'Stop'
$root = [IO.Path]::GetFullPath((Join-Path $PSScriptRoot '..'))
$utf8NoBom = [Text.UTF8Encoding]::new($false)

function Read-Utf8([string]$path) {
    return [IO.File]::ReadAllText($path, [Text.UTF8Encoding]::new($false))
}
function Write-Utf8([string]$path, [string]$content) {
    if ((Test-Path -LiteralPath $path) -and ((Read-Utf8 $path) -eq $content)) { return }
    [IO.File]::WriteAllText($path, $content, $utf8NoBom)
}
function Escape-Html([string]$text) {
    return $text.Replace('&', '&amp;').Replace('<', '&lt;').Replace('>', '&gt;').Replace('"', '&quot;')
}
function Format-SizeMb([long]$bytes) {
    if ($bytes -le 0) { return '读取中…' }
    if ($bytes -ge 1MB) { return ("{0:F1} MB" -f ($bytes / 1MB)) }
    return ("{0} KB" -f [math]::Round($bytes / 1KB))
}

# 1. 读取唯一版本源
$versionPropsPath = Join-Path $root 'android/version.properties'
$manifestPath = Join-Path $root 'release/android-latest.json'
if (-not (Test-Path -LiteralPath $versionPropsPath)) { throw "Missing $versionPropsPath" }
if (-not (Test-Path -LiteralPath $manifestPath)) { throw "Missing $manifestPath" }

$versionName = ''
$versionCode = 0
foreach ($line in Get-Content -LiteralPath $versionPropsPath -Encoding UTF8) {
    if ($line -match '^\s*VERSION_NAME\s*=\s*(.+)\s*$') { $versionName = $Matches[1].Trim() }
    if ($line -match '^\s*VERSION_CODE\s*=\s*(\d+)\s*$') { $versionCode = [int]$Matches[1] }
}
if (-not $versionName -or $versionCode -le 0) { throw 'Invalid android/version.properties' }

$manifest = Get-Content -LiteralPath $manifestPath -Raw -Encoding UTF8 | ConvertFrom-Json
$fileName = "gradebook-personal-$versionName.apk"
$releasedAt = if ($manifest.releasedAt) { [string]$manifest.releasedAt } else { (Get-Date).ToString('yyyy-MM-dd') }
$sha256 = [string]$manifest.sha256
$sizeBytes = [long]$manifest.sizeBytes
$sizeText = Format-SizeMb $sizeBytes
$changelog = @($manifest.changelog | Where-Object { $_ })

# 若本机 dist/android/gradebook-personal-<ver>.apk 存在，校验并与 manifest 保持一致
$apkPath = Join-Path $root "dist/android/$fileName"
if (Test-Path -LiteralPath $apkPath) {
    $actualSha = (Get-FileHash -LiteralPath $apkPath -Algorithm SHA256).Hash.ToUpper()
    $actualSize = (Get-Item -LiteralPath $apkPath).Length
    if ($sha256 -ne $actualSha -or $sizeBytes -ne $actualSize -or $manifest.versionName -ne $versionName -or [int]$manifest.versionCode -ne $versionCode) {
        $manifest.versionName = $versionName
        $manifest.versionCode = $versionCode
        $manifest.fileName = $fileName
        $manifest.downloadUrl = "https://github.com/$GithubRepo/releases/download/v$versionName/$fileName"
        $manifest.githubReleaseUrl = "https://github.com/$GithubRepo/releases/tag/v$versionName"
        $manifest.sha256 = $actualSha
        $manifest.sizeBytes = $actualSize
        $manifest.releasedAt = $releasedAt
        Write-Utf8 $manifestPath (($manifest | ConvertTo-Json -Depth 6) + "`n")
        $sha256 = $actualSha
        $sizeBytes = $actualSize
        $sizeText = Format-SizeMb $sizeBytes
    }
}

$ghDownloadUrl = "https://github.com/$GithubRepo/releases/download/v$versionName/$fileName"
$changelogLis = ($changelog | ForEach-Object { "            <li>$(Escape-Html $_)</li>" }) -join "`n"

# 2. 同步 GitHub Pages 展示下载页 site/index.html 与 site/app.js
$siteHtmlPath = Join-Path $root 'site/index.html'
if (Test-Path -LiteralPath $siteHtmlPath) {
    $siteHtml = Read-Utf8 $siteHtmlPath
    $siteHtml = [regex]::Replace($siteHtml, "https://github\.com/$([regex]::Escape($GithubRepo))/releases/download/v[0-9]+\.[0-9]+\.[0-9]+/gradebook-personal-[0-9]+\.[0-9]+\.[0-9]+\.apk", $ghDownloadUrl)
    $siteHtml = [regex]::Replace($siteHtml, '(<em id="navVer">)v[0-9]+\.[0-9]+\.[0-9]+(</em>)', "`${1}v$versionName`${2}")
    $siteHtml = [regex]::Replace($siteHtml, '(<span id="heroVersionTag">)v[0-9]+\.[0-9]+\.[0-9]+ 正式版(</span>)', "`${1}v$versionName 正式版`${2}")
    $siteHtml = [regex]::Replace($siteHtml, '(<span id="heroDateTag">)[0-9-]+(</span>)', "`${1}$releasedAt`${2}")
    $siteHtml = [regex]::Replace($siteHtml, '(<small id="heroDownloadMeta">)[^<]+(</small>)', "`${1}v$versionName (Build $versionCode) · $sizeText · 纯单机离线 · 固定签名`${2}")
    $siteHtml = [regex]::Replace($siteHtml, '(<dd id="specVersion">)[^<]+(</dd>)', "`${1}v$versionName ($versionCode)`${2}")
    $siteHtml = [regex]::Replace($siteHtml, '(<dd id="specSize">)[^<]+(</dd>)', "`${1}$sizeText`${2}")
    $siteHtml = [regex]::Replace($siteHtml, '(<span id="changelogVersion">)v[0-9]+\.[0-9]+\.[0-9]+(</span>)', "`${1}v$versionName`${2}")
    if ($changelogLis) {
        $siteHtml = [regex]::Replace($siteHtml, '(<ul class="changelog-list" id="changelogList">)[\s\S]*?(</ul>)', "`${1}`n$changelogLis`n          `${2}")
    }
    if ($sha256) {
        $siteHtml = [regex]::Replace($siteHtml, '(<code id="sha256Text">)[^<]+(</code>)', "`${1}$sha256`${2}")
    }
    $siteHtml = [regex]::Replace($siteHtml, '(<code id="installFileName">)gradebook-personal-[0-9]+\.[0-9]+\.[0-9]+\.apk(</code>)', "`${1}$fileName`${2}")
    Write-Utf8 $siteHtmlPath $siteHtml
}

$siteJsPath = Join-Path $root 'site/app.js'
if (Test-Path -LiteralPath $siteJsPath) {
    $siteJs = Read-Utf8 $siteJsPath
    $siteJs = [regex]::Replace($siteJs, "(const tag = String\(rel\.tag_name \|\| ')v[0-9]+\.[0-9]+\.[0-9]+('\)\.trim\(\);)", "`${1}v$versionName`${2}")
    $siteJs = [regex]::Replace($siteJs, "(const buildCode = codeMatch \? codeMatch\[1\] : ')[0-9]+(';)", "`${1}$versionCode`${2}")
    $siteJs = [regex]::Replace($siteJs, "(const sizeText = apk \? formatBytes\(apk\.size\) : ')[^']+(';)", "`${1}$sizeText`${2}")
    Write-Utf8 $siteJsPath $siteJs
}

# 3. 同步 README.md
$readmePath = Join-Path $root 'README.md'
if (Test-Path -LiteralPath $readmePath) {
    $readme = Read-Utf8 $readmePath
    $readme = [regex]::Replace($readme, 'gradebook-personal-[0-9]+\.[0-9]+\.[0-9]+\.apk', $fileName)
    $readme = [regex]::Replace($readme, 'releases/download/v[0-9]+\.[0-9]+\.[0-9]+/', "releases/download/v$versionName/")
    Write-Utf8 $readmePath $readme
}

Write-Host "Synced all pages & metadata to v$versionName (versionCode=$versionCode, size=$sizeText)." -ForegroundColor Green
