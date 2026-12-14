# jlink 裁剪最小 JRE 脚本
$ErrorActionPreference = "Stop"

$JDK_HOME = "C:/Program Files/Java/jdk-17.0.3.1"
$JLINK = Join-Path $JDK_HOME "bin/jlink.exe"
$OUT_DIR = Join-Path $PSScriptRoot "runtime"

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
    "java.beans",
    "java.rmi",
    "java.scripting",
    "java.transaction.xa",
    "jdk.crypto.ec",
    "jdk.unsupported"
) -join ","

Write-Host "Running jlink..."
& $JLINK --add-modules $modules `
         --dest $OUT_DIR `
         --compress 2 `
         --no-header-files `
         --no-man-pages `
         --vm server

if ($LASTEXITCODE -ne 0) {
    Write-Error "jlink failed with exit code $LASTEXITCODE"
    exit 1
}

Write-Host "JRE 裁剪完成"
$size = (Get-ChildItem $OUT_DIR -Recurse | Measure-Object -Property Length -Sum).Sum
Write-Host "  路径: $OUT_DIR"
Write-Host "  大小: $([math]::Round($size / 1MB, 1)) MB"

# 验证 java.exe 能跑
$java = "$OUT_DIR/bin/java.exe"
& $java -version
