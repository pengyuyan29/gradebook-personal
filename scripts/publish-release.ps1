<#
.SYNOPSIS
成绩册 · 个人版（独立单机 Android 客户端）「一键全链路自动发布」脚本（对齐原版发版流水线）：
  1. 可选构建正式固定签名 Release APK（含证书指纹防呆校验 + 单元测试 + Lint）
  2. 自动同步全仓库版本、GitHub Pages (site/)、README 与 release/android-latest.json
  3. 严检工作区杜绝签名密钥库或本机环境文件误提交
  4. 自动提交并推送代码与 v<ver> Tag 至 GitHub（触发 GitHub Pages 自动部署）
  5. 自动创建/更新 GitHub Release 并上传签名 APK（含 SHA-256、versionCode 与更新日志）
#>
param(
    [switch]$Build,
    [switch]$SkipGitPush,
    [switch]$SkipGitHubRelease,
    [string]$GithubRepo = 'pengyuyan29/gradebook-personal',
    [string]$CommitMessage = ''
)

$ErrorActionPreference = 'Stop'
$root = [IO.Path]::GetFullPath((Join-Path $PSScriptRoot '..'))

Push-Location $root
try {
    # 1. 可选先执行正式签名构建 + 单测 + Lint
    if ($Build) {
        Write-Host "`n[1/5] 构建正式固定签名 Release APK 并运行测试与 Lint..." -ForegroundColor Cyan
        & (Join-Path $PSScriptRoot 'build-android.ps1') -Variant Release -GithubRepo $GithubRepo -UpdateManifest
        if ($LASTEXITCODE -ne 0) { throw 'Android Release build failed' }
    }

    # 读取唯一版本源
    $versionPropsPath = Join-Path $root 'android/version.properties'
    $versionName = ''
    $versionCode = 0
    foreach ($line in Get-Content -LiteralPath $versionPropsPath -Encoding UTF8) {
        if ($line -match '^\s*VERSION_NAME\s*=\s*(.+)\s*$') { $versionName = $Matches[1].Trim() }
        if ($line -match '^\s*VERSION_CODE\s*=\s*(\d+)\s*$') { $versionCode = [int]$Matches[1] }
    }
    if (-not $versionName -or $versionCode -le 0) { throw 'Invalid android/version.properties' }
    $tag = "v$versionName"
    $fileName = "gradebook-personal-$versionName.apk"
    $apkPath = Join-Path $root "dist/android/$fileName"
    if (-not (Test-Path -LiteralPath $apkPath)) {
        throw "找不到目标安装包 $apkPath。请加 -Build 参数重新构建，或先执行 .\scripts\build-android.ps1 -Variant Release -UpdateManifest"
    }

    # 2. 校验固定证书指纹（永不发错签名包）
    Write-Host "`n[2/5] 校验正式签名与证书 SHA-256 指纹..." -ForegroundColor Cyan
    . (Join-Path $PSScriptRoot 'android-env.ps1')
    $apksigner = Join-Path $env:ANDROID_HOME 'build-tools/36.0.0/apksigner.bat'
    $certSha = ''
    if (Test-Path -LiteralPath $apksigner) {
        $verifyOut = & $apksigner verify --print-certs $apkPath
        if ($LASTEXITCODE -ne 0) { throw 'APK signature verification failed!' }
        $shaMatch = ($verifyOut | Select-String 'Signer #1 certificate SHA-256 digest:\s*([0-9a-fA-F]{64})' | Select-Object -First 1)
        if ($shaMatch) { $certSha = $shaMatch.Matches[0].Groups[1].Value.ToLower() }
        $expectedPath = Join-Path $root 'android/signing/expected-cert-sha256.txt'
        if (Test-Path -LiteralPath $expectedPath) {
            $expectedSha = ([IO.File]::ReadAllText($expectedPath) -replace '[^0-9a-fA-F]', '').ToLower()
            if ($expectedSha -and $certSha -ne $expectedSha) {
                throw "证书指纹不匹配！预期 [$expectedSha]，实际 [$certSha]，中止发布。"
            }
        }
    }

    # 3. 全仓库版本与 GitHub Pages (site/) 同步
    Write-Host "`n[3/5] 同步全仓库版本元数据与官网下载页至 $tag..." -ForegroundColor Cyan
    & (Join-Path $PSScriptRoot 'sync-version.ps1') -GithubRepo $GithubRepo
    if ($LASTEXITCODE -ne 0) { throw 'sync-version.ps1 failed' }

    $manifestPath = Join-Path $root 'release/android-latest.json'
    $manifest = Get-Content -LiteralPath $manifestPath -Raw -Encoding UTF8 | ConvertFrom-Json
    $apkSha256 = [string]$manifest.sha256
    $sizeBytes = [long]$manifest.sizeBytes
    $sizeMb = "{0:F2} MB" -f ($sizeBytes / 1MB)

    # 4. 提交并推送代码 + Tag 到 GitHub（自动触发 GitHub Pages 部署）
    if (-not $SkipGitPush) {
        Write-Host "`n[4/5] 提交并推送代码与标签 $tag 至 GitHub..." -ForegroundColor Cyan
        $stagedCheck = & git status --porcelain
        if ($stagedCheck -match '\.jks|\.keystore|signing\.properties(?!\.example)|\.env\.android\.local') {
            throw '检测到敏感签名或本机环境文件在 Git 追踪列表中，中止提交！'
        }
        if ($stagedCheck) {
            & git add -A
            $msg = if ($CommitMessage) { $CommitMessage } else { "release: $tag" }
            & git commit -m $msg
            if ($LASTEXITCODE -ne 0) { throw 'git commit failed' }
        } else {
            Write-Host '工作区无新增变更，跳过 git commit。'
        }
        & git tag -f -a $tag -m "Release $tag (versionCode=$versionCode)"
        if ($LASTEXITCODE -ne 0) { throw 'git tag failed' }
        & git push -u origin main
        if ($LASTEXITCODE -ne 0) { throw 'git push origin main failed' }
        & git push origin $tag --force
        if ($LASTEXITCODE -ne 0) { throw "git push origin $tag failed" }
    }

    # 5. 创建或更新 GitHub Release 并上传正式签名 APK
    if (-not $SkipGitHubRelease) {
        Write-Host "`n[5/5] 发布 GitHub Release $tag 并上传 $fileName..." -ForegroundColor Cyan
        $notesLines = @(
            "## 成绩册 · 个人版（独立单机 Android 客户端）$tag",
            "",
            "### 更新内容"
        )
        foreach ($line in @($manifest.changelog | Where-Object { $_ })) {
            $notesLines += "- $line"
        }
        $notesLines += @(
            "",
            "### 安装包校验信息",
            "- 文件名：``$fileName``（$sizeMb）",
            "- versionCode: $versionCode",
            "- SHA-256: $apkSha256",
            $(if ($certSha) { "- 正式签名证书 SHA-256: ``$certSha``（后续所有正式版沿用同一固定签名，支持无缝覆盖升级）" } else { "" })
        )
        $notesFile = Join-Path ([IO.Path]::GetTempPath()) "gradebook-personal-release-notes-$versionName.md"
        [IO.File]::WriteAllText($notesFile, ($notesLines -join "`n") + "`n", [Text.UTF8Encoding]::new($false))
        try {
            $exists = $false
            $prevEap = $ErrorActionPreference
            $ErrorActionPreference = 'Continue'
            & gh release view $tag --repo $GithubRepo 2>&1 | Out-Null
            $viewCode = $LASTEXITCODE
            $ErrorActionPreference = $prevEap
            if ($viewCode -eq 0) { $exists = $true }

            if ($exists) {
                & gh release edit $tag --repo $GithubRepo --title "成绩册·个人版 $tag" --notes-file $notesFile
                if ($LASTEXITCODE -ne 0) { throw 'gh release edit failed' }
                & gh release upload $tag $apkPath --repo $GithubRepo --clobber
                if ($LASTEXITCODE -ne 0) { throw 'gh release upload failed' }
            } else {
                & gh release create $tag $apkPath --repo $GithubRepo --title "成绩册·个人版 $tag" --notes-file $notesFile --latest
                if ($LASTEXITCODE -ne 0) { throw 'gh release create failed' }
            }
        } finally {
            Remove-Item -LiteralPath $notesFile -Force -ErrorAction SilentlyContinue
        }
    }

    $owner = $GithubRepo.Split('/')[0]
    $repoName = $GithubRepo.Split('/')[1]
    $cnamePath = Join-Path $root 'site/CNAME'
    $pagesUrl = if (Test-Path -LiteralPath $cnamePath) {
        $cname = (Get-Content -LiteralPath $cnamePath -Raw -Encoding UTF8).Trim()
        if ($cname) { "https://$cname/" } else { "https://$owner.github.io/$repoName/" }
    } else {
        "https://$owner.github.io/$repoName/"
    }
    Write-Host "`n=== 全链路发布完成：$tag (Build $versionCode) ===" -ForegroundColor Green
    Write-Host "GitHub Release : https://github.com/$GithubRepo/releases/tag/$tag"
    Write-Host "Official Site  : $pagesUrl"
    Write-Host "APK SHA-256    : $apkSha256"
    if ($certSha) { Write-Host "Cert SHA-256   : $certSha" }
} finally { Pop-Location }
