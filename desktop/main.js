const { app, BrowserWindow, Tray, Menu, nativeImage } = require('electron')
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
  return path.join(__dirname, '..', 'target', 'back-0.0.1-SNAPSHOT.jar')
}

function getJavaExePath() {
  if (IS_PACKAGED) {
    return path.join(process.resourcesPath, 'runtime', 'bin', 'java.exe')
  }
  return path.join(__dirname, 'runtime', 'bin', 'java.exe')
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
    `-Duser.home=${app.getPath('userData')}`,
    `-DDWT_DATA_DIR=${dataDir}`,
    `-Dlogging.file.path=${logsDir}`,
    `-jar`, jar,
    `--server.port=${port}`,
    `--server.address=127.0.0.1`
  ]

  backendProcess = spawn(java, args, {
    windowsHide: true,
    stdio: ['ignore', 'pipe', 'pipe']
  })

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

// ─── 杀后端进程 ──────────────────────────────────────────────────
function killBackend() {
  return new Promise((resolve) => {
    if (!backendProcess) return resolve()

    const pid = backendProcess.pid
    // 先温和 kill
    try { backendProcess.kill() } catch (e) {}

    // 兜底：taskkill /T /F 树杀
    exec(`taskkill /PID ${pid} /T /F`, (err) => {
      if (err) console.warn('taskkill failed:', err.message)
      backendProcess = null
      resolve()
    })

    // 超时兜底
    setTimeout(() => { backendProcess = null; resolve() }, 3000)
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
  // 16x16 纯色图标（打包后换真实图标）
  const icon = nativeImage.createFromDataURL(
    'data:image/png;base64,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'
  )

  tray = new Tray(icon)
  tray.setToolTip(APP_NAME)

  const menu = Menu.buildFromTemplate([
    { label: '打开窗口', click: () => { if (mainWindow) mainWindow.show() } },
    { label: '打开数据目录', click: () => { require('electron').shell.openPath(app.getPath('userData')) } },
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
app.on('before-quit', async () => {
  app.isQuitting = true

  // 1) 退出前尝试备份
  if (backendPort) {
    try {
      await new Promise((resolve) => {
        http.get({
          hostname: '127.0.0.1', port: backendPort, path: '/api/data/export',
          timeout: 3000
        }, () => resolve()).on('error', () => resolve())
      })
    } catch (e) { /* 备份失败不阻塞退出 */ }
  }

  // 2) 杀后端进程
  await killBackend()
})

app.on('window-all-closed', (e) => {
  // 不退出，托盘常驻
})

start()
