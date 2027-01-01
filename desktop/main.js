const { app, BrowserWindow, Tray, Menu, nativeImage, session } = require('electron')
const path = require('path')
const net = require('net')
const http = require('http')
const fs = require('fs')
const { spawn, exec } = require('child_process')

// ─── 常量 ────────────────────────────────────────────────────────
const BACKEND_PORTS = [38080, 38081, 18080]    // 依次尝试
const READY_TIMEOUT_MS = 60_000                // 等待后端就绪上限
const READY_POLL_INTERVAL_MS = 200             // 轮询间隔
const READY_PATH = '/api/ptStatus/list'        // 就绪探测接口
const APP_NAME = 'DailyWorkTodo'

// ─── 全局状态 ────────────────────────────────────────────────────
let mainWindow = null
let tray = null
let backendProcess = null
let backendPort = null

// Electron 打包后，资源在 process.resourcesPath
// 开发态直接用 desktop/runtime 和 jar
const IS_PACKAGED = app.isPackaged

function getBackendJarPath() {
  if (IS_PACKAGED) {
    return path.join(process.resourcesPath, 'app', 'dwt.jar')
  }
  return path.join(__dirname, '..', 'target', 'back.jar')
}

function getJavaExePath() {
  if (IS_PACKAGED) {
    return path.join(process.resourcesPath, 'runtime', 'bin', 'java.exe')
  }
  return path.join(__dirname, 'runtime', 'bin', 'java.exe')
}

function getIconPath() {
  return path.join(__dirname, 'icons', 'icon.ico')
}

function getDataDir() {
  const dir = path.join(app.getPath('userData'), 'data')
  if (!fs.existsSync(dir)) fs.mkdirSync(dir, { recursive: true })
  return dir
}

function getLogsDir() {
  const dir = path.join(app.getPath('userData'), 'logs')
  if (!fs.existsSync(dir)) fs.mkdirSync(dir, { recursive: true })
  return dir
}

// ─── 选空闲端口 ─────────────────────────────────────────────────
function findFreePort() {
  return new Promise((resolve) => {
    const tryNext = (index) => {
      if (index >= BACKEND_PORTS.length) {
        // 兜底：让系统分配
        const srv = net.createServer()
        srv.listen(0, () => {
          const port = srv.address().port
          srv.close(() => resolve(port))
        })
        return
      }
      const port = BACKEND_PORTS[index]
      const srv = net.createServer()
      srv.once('error', () => tryNext(index + 1))
      srv.once('listening', () => {
        srv.close(() => resolve(port))
      })
      srv.listen(port, '127.0.0.1')
    }
    tryNext(0)
  })
}

// ─── 拉起后端 ───────────────────────────────────────────────────
function startBackend(port) {
  const java = getJavaExePath()
  const jar = getBackendJarPath()
  const dataDir = getDataDir()
  const logsDir = getLogsDir()

  if (!fs.existsSync(java)) {
    showErrorDialog('找不到 Java 运行时', `请确认以下路径存在：\n${java}`)
    return null
  }
  if (!fs.existsSync(jar)) {
    showErrorDialog('找不到后端 jar', `请确认以下路径存在：\n${jar}`)
    return null
  }

  const args = [
    `-Dfile.encoding=UTF-8`,
    `-Duser.timezone=Asia/Shanghai`,
    `-Duser.home=${app.getPath('userData')}`,
    `-DDWT_DATA_DIR=${dataDir}`,
    `-Dlogging.file.path=${logsDir}`,
    `-jar`, jar,
    `--server.port=${port}`,
    `--server.address=127.0.0.1`,
    // Spring 程序参数必须放在 -jar 之后，放到 -jar 之前会被 JVM 当成非法 VM 选项直接启动失败
    `--dwt.shutdown.watch-stdin=true`
  ]

  // stdin 必须为 pipe：退出时关闭 stdin 让后端读到 EOF，触发 Spring 上下文优雅关闭
  backendProcess = spawn(java, args, {
    windowsHide: true,
    stdio: ['pipe', 'pipe', 'pipe']
  })

  // stdin 仅作停机信号通道，后端不会回写，吞掉 EPIPE 避免未捕获异常
  backendProcess.stdin.on('error', () => {})

  backendProcess.stdout.on('data', (buf) => {
    const line = buf.toString().trim()
    if (line) console.log('[backend]', line)
  })
  backendProcess.stderr.on('data', (buf) => {
    const line = buf.toString().trim()
    if (line) console.error('[backend]', line)
  })
  backendProcess.on('exit', (code) => {
    console.log(`backend exited with code ${code}`)
    backendProcess = null
  })

  return backendProcess
}

// ─── 等待后端就绪 ────────────────────────────────────────────────
function waitForBackend(port) {
  return new Promise((resolve, reject) => {
    const deadline = Date.now() + READY_TIMEOUT_MS
    const tryOnce = () => {
      const req = http.get({
        hostname: '127.0.0.1',
        port,
        path: READY_PATH,
        method: 'GET',
        timeout: 2000
      }, (res) => {
        req.destroy()
        if (res.statusCode === 200) {
          resolve()
        } else {
          schedule()
        }
      })
      req.on('error', () => schedule())
      req.on('timeout', () => { req.destroy(); schedule() })
    }
    const schedule = () => {
      if (Date.now() > deadline) {
        reject(new Error(`后端启动超时（${READY_TIMEOUT_MS / 1000}s）`))
        return
      }
      setTimeout(tryOnce, READY_POLL_INTERVAL_MS)
    }
    tryOnce()
  })
}

// ─── 关闭后端进程（优雅优先，强制兜底） ─────────────────────────
// Windows 没有 SIGTERM，process.kill() 与 taskkill 都是 TerminateProcess 硬杀，
// 无法触发 Spring shutdown hook 与 H2 checkpoint，因此优雅路径走 stdin EOF
const GRACEFUL_WAIT_MS = 12_000   // 必须大于后端 spring.lifecycle.timeout-per-shutdown-phase(8s)

function killBackend() {
  return new Promise((resolve) => {
    const proc = backendProcess
    if (!proc || proc.exitCode !== null) {
      backendProcess = null
      return resolve()
    }

    const pid = proc.pid
    let settled = false
    let timer = null

    const finish = (reason) => {
      if (settled) return
      settled = true
      if (timer) clearTimeout(timer)
      console.log(`[backend] shutdown done (${reason}) pid=${pid}`)
      backendProcess = null
      resolve()
    }

    // 1) 优雅停机：关闭 stdin → 后端读到 EOF → 关闭 Spring 上下文（H2 checkpoint 落盘）
    proc.once('exit', () => finish('graceful'))
    try { proc.stdin.end() } catch (e) { console.warn('close stdin failed:', e.message) }

    // 2) 兜底：超时强制树杀
    timer = setTimeout(() => {
      console.warn(`[backend] graceful shutdown timeout ${GRACEFUL_WAIT_MS}ms, force kill pid=${pid}`)
      exec(`taskkill /PID ${pid} /T /F`, { windowsHide: true }, (err) => {
        if (err) console.warn('taskkill failed:', err.message)
        finish('forced')
      })
    }, GRACEFUL_WAIT_MS)
  })
}

// ─── 错误弹窗 ────────────────────────────────────────────────────
function showErrorDialog(title, message) {
  const { dialog } = require('electron')
  dialog.showErrorBox(title, message)
}

// ─── 主窗口 ─────────────────────────────────────────────────────
function createMainWindow() {
  mainWindow = new BrowserWindow({
    width: 1280,
    height: 800,
    minWidth: 800,
    minHeight: 500,
    show: false,
    autoHideMenuBar: true,
    icon: getIconPath(),
    webPreferences: {
      contextIsolation: true,
      nodeIntegration: false
    }
  })

  const url = `http://127.0.0.1:${backendPort}/`
  mainWindow.loadURL(url)

  // 禁止外部链接跳转（默认新窗口，这里强制忽略）
  mainWindow.webContents.setWindowOpenHandler(() => ({ action: 'ignore' }))

  mainWindow.once('ready-to-show', () => mainWindow.show())

  mainWindow.on('close', (e) => {
    // 关闭按钮 → 最小化到托盘，不退出
    if (!app.isQuitting) {
      e.preventDefault()
      mainWindow.hide()
    }
  })
}

// ─── 托盘 ────────────────────────────────────────────────────────
function createTray() {
  const icon = nativeImage.createFromPath(getIconPath())

  tray = new Tray(icon)
  tray.setToolTip(APP_NAME)

  const menu = Menu.buildFromTemplate([
    { label: '打开窗口', click: () => { if (mainWindow) mainWindow.show() } },
    { label: '打开数据目录', click: () => { require('electron').shell.openPath(app.getPath('userData')) } },
    {
      label: '打开备份目录',
      click: () => {
        const dir = path.join(getDataDir(), 'backup')
        if (!fs.existsSync(dir)) fs.mkdirSync(dir, { recursive: true })
        require('electron').shell.openPath(dir)
      }
    },
    { type: 'separator' },
    { label: '退出', click: () => { app.isQuitting = true; app.quit() } }
  ])
  tray.setContextMenu(menu)
  tray.on('double-click', () => { if (mainWindow) mainWindow.show() })
}

// ─── 启动流程 ───────────────────────────────────────────────────
async function start() {
  // 单实例锁
  const gotLock = app.requestSingleInstanceLock()
  if (!gotLock) {
    app.quit()
    return
  }

  app.on('second-instance', () => {
    if (mainWindow) {
      if (mainWindow.isMinimized()) mainWindow.restore()
      mainWindow.focus()
    }
  })

  await app.whenReady()

  // 清除 HTTP 磁盘缓存：jar 内资源的 Last-Modified 固定为 1980-02-01，
  // Chromium 启发式缓存（(now - Last-Modified) × 10%）会认为页面数年不过期，
  // 导致重新打包后仍从磁盘缓存加载旧 UI，必须每次启动清一次
  await session.defaultSession.clearCache()

  try {
    // 1) 选端口
    backendPort = await findFreePort()
    console.log(`Using backend port ${backendPort}`)

    // 2) 拉起后端
    startBackend(backendPort)

    // 3) 等待就绪
    await waitForBackend(backendPort)
    console.log('Backend ready')

    // 4) 创建主窗口
    createMainWindow()

    // 5) 创建托盘
    createTray()
  } catch (err) {
    console.error('Start failed:', err)
    showErrorDialog('启动失败', String(err))
    await killBackend()
    app.quit()
  }
}

// ─── 退出清理 ───────────────────────────────────────────────────
// Electron 不会等待 async 的 before-quit 处理器执行完就退出进程，
// 必须 preventDefault 暂停退出，等杀后端完成后再重新 app.quit()，
// 否则后端 java.exe 会被遗留。
// 数据备份由后端每日 00:20 的定时任务负责（写入 data/backup），退出流程不再做任何 IO
let quitCleanupStarted = false
let quitCleanupDone = false

app.on('before-quit', async (event) => {
  app.isQuitting = true

  if (quitCleanupDone) return          // 清理已完成：放行退出
  event.preventDefault()               // 暂停退出流程
  if (quitCleanupStarted) return       // 清理进行中：忽略重复触发的退出请求
  quitCleanupStarted = true

  // 1) 杀后端进程
  await killBackend()

  // 2) 清理完成，重新触发退出（再次进入 before-quit 时直接放行）
  quitCleanupDone = true
  app.quit()
})

app.on('window-all-closed', (e) => {
  // 不退出，托盘常驻
})

start()
