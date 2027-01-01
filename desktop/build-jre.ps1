# jlink 裁剪最小 JRE 脚本
# 用法：.\desktop\build-jre.ps1 [-JdkHome "D:\jdk-17"]
# JDK 定位顺序：-JdkHome 参数 → 环境变量 JAVA_HOME → PATH 中的 jlink → 常见安装目录
# 要求：JDK 17+，且包含 bin\jlink.exe
param(
    [string]$JdkHome
)

$ErrorActionPreference = "Stop"

$MinJavaVersion = 17
$OUT_DIR = Join-Path $PSScriptRoot "runtime"

# ========== 1. 收集 JDK 候选路径 ==========
$candidates = @()
if ($JdkHome) {
    # 显式指定时只认该路径，不再回退，避免用错 JDK 却静默构建成功
    $candidates += $JdkHome
} else {
    if ($env:JAVA_HOME) { $candidates += $env:JAVA_HOME }

    $onPathJlink = Get-Command jlink.exe -ErrorAction SilentlyContinue
    if ($onPathJlink) {
        $candidates += (Split-Path -Parent (Split-Path -Parent $onPathJlink.Source))
    }

    $installRoots = @(
        "C:\Program Files\Java",
        "C:\Program Files\Eclipse Adoptium",
        "C:\Program Files\Microsoft",
        "C:\Program Files\Zulu",
        "C:\Program Files\Amazon Corretto",
        (Join-Path $env:LOCALAPPDATA "Programs\Eclipse Adoptium")
    )
    foreach ($root in $installRoots) {
        if (-not $root) { continue }
        if (-not (Test-Path $root)) { continue }
        Get-ChildItem $root -Directory -ErrorAction SilentlyContinue | ForEach-Object {
            $candidates += $_.FullName
        }
    }
}

$candidates = $candidates |
    Where-Object { $_ } |
    ForEach-Object { $_.TrimEnd('\', '/') } |
    Select-Object -Unique

# ========== 2. 逐个校验：jlink 存在 + Java 主版本 >= 17 ==========
$jdkRoot = $null
$jdkVersion = 0
$tried = @()

foreach ($candidate in $candidates) {
    if (-not (Test-Path (Join-Path $candidate "bin\jlink.exe"))) {
        $tried += "$($candidate)  (缺少 bin\jlink.exe)"
        continue
    }

    $releaseFile = Join-Path $candidate "release"
    if (-not (Test-Path $releaseFile)) {
        $tried += "$($candidate)  (缺少 release 文件，无法识别版本)"
        continue
    }

    $matched = Select-String -Path $releaseFile -Pattern '^JAVA_VERSION="?(\d+)' | Select-Object -First 1
    if (-not $matched) {
        $tried += "$($candidate)  (release 文件缺少 JAVA_VERSION)"
        continue
    }

    $major = [int]$matched.Matches[0].Groups[1].Value
    if ($major -lt $MinJavaVersion) {
        $tried += "$($candidate)  (Java $($major) 低于 $($MinJavaVersion))"
        continue
    }

    $jdkRoot = $candidate
    $jdkVersion = $major
    break
}

# ========== 3. 找不到可用 JDK 时给出可执行的解决方案 ==========
if (-not $jdkRoot) {
    Write-Host ""
    Write-Host "未找到可用的 JDK $($MinJavaVersion)+（必须包含 bin\jlink.exe）" -ForegroundColor Red
    Write-Host ""
    Write-Host "已尝试以下位置：" -ForegroundColor Yellow
    if ($tried.Count -eq 0) {
        Write-Host "  （没有可用的候选路径）"
    } else {
        $tried | ForEach-Object { Write-Host "  - $_" }
    }
    Write-Host ""
    Write-Host "解决方式（任选其一）：" -ForegroundColor Yellow
    Write-Host "  1) 安装 JDK $($MinJavaVersion)+（如 https://adoptium.net），装到默认目录即可自动识别"
    Write-Host "  2) 设置环境变量 JAVA_HOME 指向 JDK $($MinJavaVersion)+ 根目录"
    Write-Host '  3) 构建时显式指定：.\build\package.ps1 -JdkHome "D:\jdk-17"'
    if ($JdkHome) {
        Write-Host ""
        Write-Host "注意：已通过 -JdkHome 显式指定，脚本不会回退到其它 JDK。" -ForegroundColor Yellow
    }
    Write-Host ""
    exit 1
}

Write-Host "使用 JDK: $jdkRoot (Java $jdkVersion)" -ForegroundColor Green
$JLINK = Join-Path $jdkRoot "bin\jlink.exe"

# 先清理旧的
if (Test-Path $OUT_DIR) { Remove-Item -Recurse -Force $OUT_DIR }

# Spring Boot 4 + MyBatis-Plus + H2 所需的模块
$modules = @(
    "java.base",
    "java.sql",
    "java.naming",
    "java.logging",
    "java.management",
    "java.instrument",
    "java.desktop",
    "java.net.http",
    "java.security.jgss",
    "java.xml",
    "java.rmi",
    "java.scripting",
    "java.transaction.xa",
    "jdk.crypto.ec",
    "jdk.unsupported"
) -join ","

$jlinkArgs = @(
    "--add-modules", $modules,
    "--output", $OUT_DIR,
    "--no-header-files",
    "--no-man-pages",
    "--vm", "server"
)

# JDK 21+ 已弃用 --compress 2，改用 zip-6
if ($jdkVersion -ge 21) {
    $jlinkArgs += @("--compress", "zip-6")
} else {
    $jlinkArgs += @("--compress", "2")
}

Write-Host "Running jlink..."
& $JLINK @jlinkArgs

if ($LASTEXITCODE -ne 0) {
    Write-Host "jlink 执行失败（退出码 $LASTEXITCODE），使用的 JDK: $jdkRoot" -ForegroundColor Red
    exit 1
}

$javaExe = Join-Path $OUT_DIR "bin\java.exe"
if (-not (Test-Path $javaExe)) {
    Write-Host "jlink 已完成但没有产出 $javaExe，请检查 JDK 完整性" -ForegroundColor Red
    exit 1
}

Write-Host "JRE 裁剪完成"
$size = (Get-ChildItem $OUT_DIR -Recurse | Measure-Object -Property Length -Sum).Sum
Write-Host "  路径: $OUT_DIR"
Write-Host "  大小: $([math]::Round($size / 1MB, 1)) MB"

# 验证 java.exe 能跑
& $javaExe -version
