# Daily Work Todo 桌面版一键构建脚本
# 流程：前端 build → 后端 package → jlink 裁剪 JRE → Electron 打包
# 前提：JDK 17、Node 22+、jlink 可用
# 用法：.\build\package.ps1 [-SkipFrontend] [-SkipBackend] [-SkipJRE] [-SkipElectron] [-JdkHome "D:\jdk-17"]

# ========== 可选跳过开关 ==========
param(
    [switch]$SkipFrontend,
    [switch]$SkipBackend,
    [switch]$SkipJRE,
    [switch]$SkipElectron,
    [string]$JdkHome
)

$ErrorActionPreference = "Stop"
$ProjectRoot = Split-Path -Parent $PSScriptRoot

function Step([string]$name) {
    Write-Host ""
    Write-Host "========================================" -ForegroundColor Cyan
    Write-Host "  $name" -ForegroundColor Cyan
    Write-Host "========================================" -ForegroundColor Cyan
}

function CheckFile([string]$path, [string]$label) {
    if (-not (Test-Path $path)) {
        Write-Error "$label 未找到: $path"
        exit 1
    }
    Write-Host "  ✓ ${label}: $path" -ForegroundColor Green
}

# ========== 1. 前端 build ==========
if (-not $SkipFrontend) {
    Step "第 1 步：前端 build"
    Push-Location "$ProjectRoot\daily_work_todo_front"
    try {
        & npm.cmd install --registry=https://registry.npmmirror.com
        if ($LASTEXITCODE -ne 0) { throw "npm install 失败" }

        & npm.cmd run build
        if ($LASTEXITCODE -ne 0) { throw "vite build 失败" }
    } finally {
        Pop-Location
    }
    CheckFile "$ProjectRoot\src\main\resources\static\index.html" "前端产物"
} else {
    Step "第 1 步：前端 build（已跳过）"
}

# ========== 2. 后端 package ==========
if (-not $SkipBackend) {
    Step "第 2 步：后端 package"
    Push-Location $ProjectRoot
    try {
        & .\mvnw.cmd clean package -DskipTests
        if ($LASTEXITCODE -ne 0) { throw "mvn package 失败" }
    } finally {
        Pop-Location
    }
    CheckFile "$ProjectRoot\target\back.jar" "后端 fat jar"
} else {
    Step "第 2 步：后端 package（已跳过）"
}

# ========== 3. jlink 裁剪 JRE ==========
if (-not $SkipJRE) {
    Step "第 3 步：jlink 裁剪内嵌 JRE"
    Push-Location "$ProjectRoot\desktop"
    try {
        # 直接调用已有的 build-jre.ps1，避免重复维护 jlink 模块列表
        # JDK 定位：-JdkHome → JAVA_HOME → PATH 中的 jlink → 常见安装目录（见 desktop/build-jre.ps1）
        & "$PSScriptRoot\..\desktop\build-jre.ps1" -JdkHome $JdkHome
        if ($LASTEXITCODE -ne 0) { throw "jlink 失败（请检查 desktop/build-jre.ps1 输出的 JDK 提示）" }
    } finally {
        Pop-Location
    }
    CheckFile "$ProjectRoot\desktop\runtime\bin\java.exe" "裁剪 JRE"
} else {
    Step "第 3 步：jlink（已跳过）"
}

# ========== 4. Electron 打包 ==========
if (-not $SkipElectron) {
    Step "第 4 步：Electron 依赖安装 + 打包"
    Push-Location "$ProjectRoot\desktop"
    try {
        $env:ELECTRON_MIRROR = "https://npmmirror.com/mirrors/electron/"
        $env:ELECTRON_BUILDER_BINARIES_MIRROR = "https://npmmirror.com/mirrors/electron-builder-binaries/"

        & npm.cmd install --registry=https://registry.npmmirror.com
        if ($LASTEXITCODE -ne 0) { throw "npm install 失败" }

        # 如果 electron.exe 没解压出来（extract-zip 在 Windows 受限），手动补
        $electronZip = Get-ChildItem -Path "$env:LOCALAPPDATA\electron\Cache" -Filter "electron-v*-win32-x64.zip" -ErrorAction SilentlyContinue |
                       Sort-Object LastWriteTime -Descending | Select-Object -First 1
        if ($electronZip -and -not (Test-Path "node_modules\electron\dist\electron.exe")) {
            Write-Host "  手动解压 Electron..." -ForegroundColor Yellow
            Expand-Archive -Path $electronZip.FullName -DestinationPath "node_modules\electron\dist" -Force
        }

        & npx.cmd electron-builder --win --x64
        if ($LASTEXITCODE -ne 0) { throw "electron-builder 失败" }
    } finally {
        Pop-Location
    }

    Write-Host ""
    Write-Host "========================================" -ForegroundColor Green
    Write-Host "  构建完成！" -ForegroundColor Green
    Write-Host "========================================" -ForegroundColor Green
    $dist = "$ProjectRoot\desktop\dist"
    Get-ChildItem $dist -File | ForEach-Object {
        $size = [math]::Round($_.Length / 1MB, 1)
        Write-Host "  $($_.Name)  ($size MB)" -ForegroundColor White
    }
    Write-Host "  win-unpacked\  (可直接运行目录)" -ForegroundColor White
    Write-Host ""
    Write-Host "产物路径: $dist"
} else {
    Step "第 4 步：Electron 打包（已跳过）"
}
