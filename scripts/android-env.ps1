$ErrorActionPreference = 'Stop'
$gradeRoot = [IO.Path]::GetFullPath((Join-Path $PSScriptRoot '..'))
$gradeBuildRoot = $gradeRoot

# 支持可选的本机环境覆盖文件（不入库）
$localEnvFile = Join-Path $gradeRoot '.env.android.local'
if (Test-Path -LiteralPath $localEnvFile) {
    foreach ($line in Get-Content -LiteralPath $localEnvFile -Encoding UTF8) {
        if ($line -match '^\s*([A-Za-z_][A-Za-z0-9_]*)\s*=\s*(.+?)\s*$') {
            $k = $Matches[1]; $v = $Matches[2].Trim('"', "'")
            if ($v) { Set-Item -Path "Env:$k" -Value $v }
        }
    }
}

# 若路径包含非 ASCII 字符，自动 SUBST 盘符避免 Gradle Windows 参数文件问题
if ($gradeRoot -match '[^\x00-\x7F]') {
    $mappedDrive = $null
    $workspaceMarker = Join-Path $gradeRoot '.tools/workspace-root.txt'
    New-Item -ItemType Directory -Force -Path (Join-Path $gradeRoot '.tools') | Out-Null
    [IO.File]::WriteAllText($workspaceMarker, $gradeRoot, [Text.UTF8Encoding]::new($false))
    foreach ($letter in @('G','H','I','J','K','L','M','N')) {
        $marker = "${letter}:\.tools\workspace-root.txt"
        if ((Test-Path -LiteralPath $marker) -and [IO.File]::ReadAllText($marker) -eq $gradeRoot) { $mappedDrive = "${letter}:"; break }
    }
    if (-not $mappedDrive) {
        foreach ($letter in @('G','H','I','J','K','L','M','N')) {
            if (-not (Test-Path "${letter}:\")) { & subst.exe "${letter}:" $gradeRoot; if ($LASTEXITCODE -eq 0) { $mappedDrive = "${letter}:"; break } }
        }
    }
    if (-not $mappedDrive) { throw 'No free drive letter available for the Android build path.' }
    $gradeBuildRoot = "$mappedDrive\"
}

$sharedRoot = $env:GRADE_TOOLS_ROOT

# 1. Android 36 SDK
$localPropsSdk = $null
$localPropsFile = Join-Path $gradeRoot 'android/local.properties'
if (Test-Path -LiteralPath $localPropsFile) {
    $sdkLine = Get-Content -LiteralPath $localPropsFile | Where-Object { $_ -like 'sdk.dir=*' } | Select-Object -First 1
    if ($sdkLine) {
        $localPropsSdk = ($sdkLine.Substring('sdk.dir='.Length).Trim() -replace '\\:', ':' -replace '/', '\')
    }
}
$sdkCandidates = @(
    $env:GRADE_ANDROID_SDK,
    $env:ANDROID_HOME,
    $env:ANDROID_SDK_ROOT,
    $(if ($sharedRoot) { Join-Path $sharedRoot '.tools/android-sdk' }),
    $localPropsSdk,
    (Join-Path $env:LOCALAPPDATA 'Android/Sdk')
)
$gradeSdk = $sdkCandidates | Where-Object {
    $_ -and (Test-Path -LiteralPath (Join-Path $_ 'platforms/android-36/android.jar')) `
       -and (Test-Path -LiteralPath (Join-Path $_ 'build-tools/36.0.0/aapt2.exe'))
} | Select-Object -First 1
if (-not $gradeSdk) { throw 'Android 36 SDK missing. Set ANDROID_HOME or GRADE_ANDROID_SDK.' }

# 2. JDK 17/21
if (-not $env:JAVA_HOME -or -not (Test-Path -LiteralPath (Join-Path $env:JAVA_HOME 'bin/java.exe'))) {
    $jdkCandidates = @(
        'C:\Program Files\Java\jdk-21',
        'C:\Program Files\Java\jdk-17',
        'C:\Program Files\Android\Android Studio\jbr',
        $(if ($sharedRoot) { Join-Path $sharedRoot '.tools/jdk' }),
        $(if ($localPropsSdk) { Join-Path (Split-Path -Parent $localPropsSdk) 'jdk' })
    )
    $foundJdk = $jdkCandidates | Where-Object { $_ -and (Test-Path -LiteralPath (Join-Path $_ 'bin/java.exe')) } | Select-Object -First 1
    if ($foundJdk) { $env:JAVA_HOME = $foundJdk }
}

$env:ANDROID_HOME = $gradeSdk
$env:ANDROID_SDK_ROOT = $gradeSdk

if (-not $env:GRADLE_USER_HOME) {
    $env:GRADLE_USER_HOME = Join-Path $env:USERPROFILE '.gradle'
}
if (-not $env:ANDROID_USER_HOME) {
    $env:ANDROID_USER_HOME = Join-Path $env:USERPROFILE '.android'
}

$env:PATH = "$env:JAVA_HOME\bin;$gradeSdk\platform-tools;$env:PATH"

# 3. 优先复用本机已解压好的 Gradle 9.1.0 与依赖缓存
$gradleSearchRoots = @(
    $(if ($env:GRADLE_USER_HOME) { Join-Path $env:GRADLE_USER_HOME 'wrapper/dists/gradle-9.1.0-all' }),
    (Join-Path $env:USERPROFILE '.gradle/wrapper/dists/gradle-9.1.0-all'),
    $(if ($sharedRoot) { Join-Path $sharedRoot 'shared-backend/.build/gradle-home/wrapper/dists/gradle-9.1.0-all' })
)
$parentOfParent = Split-Path -Parent (Split-Path -Parent $gradeRoot)
if ($parentOfParent -and (Test-Path -LiteralPath $parentOfParent)) {
    $siblingGradleHome = Join-Path $parentOfParent 'musicplayer/shared-backend/.build/gradle-home'
    $siblingDist = Join-Path $siblingGradleHome 'wrapper/dists/gradle-9.1.0-all'
    if (Test-Path -LiteralPath $siblingDist) { $gradleSearchRoots += $siblingDist }
    $siblingCache = Join-Path $siblingGradleHome 'caches'
    if (-not $env:GRADLE_RO_DEP_CACHE -and (Test-Path -LiteralPath $siblingCache)) {
        $env:GRADLE_RO_DEP_CACHE = $siblingCache
    }
}
if ($sharedRoot -and -not $env:GRADLE_RO_DEP_CACHE) {
    $sharedCache = Join-Path $sharedRoot 'shared-backend/.build/gradle-home/caches'
    if (Test-Path -LiteralPath $sharedCache) { $env:GRADLE_RO_DEP_CACHE = $sharedCache }
}

$gradeGradle = $null
if ($env:GRADE_GRADLE_BIN -and (Test-Path -LiteralPath $env:GRADE_GRADLE_BIN)) {
    $gradeGradle = $env:GRADE_GRADLE_BIN
} else {
    foreach ($distRoot in ($gradleSearchRoots | Where-Object { $_ -and (Test-Path -LiteralPath $_) } | Select-Object -Unique)) {
        $foundBat = Get-ChildItem -LiteralPath $distRoot -Filter 'gradle.bat' -Recurse -ErrorAction SilentlyContinue | Select-Object -First 1 -ExpandProperty FullName
        if ($foundBat) { $gradeGradle = $foundBat; break }
    }
}

$sdkProperty = 'sdk.dir=' + $gradeSdk.Replace('\','/').Replace(':','\:')
[IO.File]::WriteAllText((Join-Path $gradeRoot 'android/local.properties'), $sdkProperty + "`n", [Text.UTF8Encoding]::new($false))
