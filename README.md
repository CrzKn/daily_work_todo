<div align="center">

# Daily Work Todo

**一个打包成 Windows 桌面应用（exe）的个人任务管理系统**

Spring Boot 4 + Vue 3 + H2 文件数据库，看板式任务管理，支持周期任务、归档、统计与站内通知；Electron 外壳 + 内嵌 JRE，双击 exe 即可使用，无需安装 JDK、Node 或数据库；开发时也可切换 MySQL 8。

[![Version](https://img.shields.io/badge/version-0.1.0-blue?style=flat-square)](https://github.com/CrzKn/daily_work_todo)
[![Release](https://img.shields.io/github/v/release/CrzKn/daily_work_todo?style=flat-square\&label=release)](https://github.com/CrzKn/daily_work_todo/releases)
[![Java](https://img.shields.io/badge/Java-17-orange?style=flat-square\&logo=openjdk\&logoColor=white)](https://openjdk.org/)
[![Spring Boot](https://img.shields.io/badge/Spring%20Boot-4.1.2-6DB33F?style=flat-square\&logo=springboot\&logoColor=white)](https://spring.io/projects/spring-boot)
[![Vue](https://img.shields.io/badge/Vue-3.5-42B883?style=flat-square\&logo=vuedotjs\&logoColor=white)](https://vuejs.org/)
[![Vite](https://img.shields.io/badge/Vite-8-646CFF?style=flat-square\&logo=vite\&logoColor=white)](https://vite.dev/)
[![Electron](https://img.shields.io/badge/Electron-33-47848F?style=flat-square\&logo=electron\&logoColor=white)](https://www.electronjs.org/)
[![H2](https://img.shields.io/badge/H2-2.4.240-007396?style=flat-square)](https://www.h2database.com/)

[![Stars](https://img.shields.io/github/stars/CrzKn/daily_work_todo?style=flat-square)](https://github.com/CrzKn/daily_work_todo/stargazers)
[![Forks](https://img.shields.io/github/forks/CrzKn/daily_work_todo?style=flat-square)](https://github.com/CrzKn/daily_work_todo/forks)
[![Last Commit](https://img.shields.io/github/last-commit/CrzKn/daily_work_todo?style=flat-square)](https://github.com/CrzKn/daily_work_todo/commits/master)
[![Issues](https://img.shields.io/github/issues/CrzKn/daily_work_todo?style=flat-square)](https://github.com/CrzKn/daily_work_todo/issues)

</div>

<p align="center">
  <img src="docs/screenshots/intro-cover.png" alt="Daily Work Todo 项目封面" width="620">
</p>

> **注意**：当前系统为**单用户、无登录鉴权**设计，服务只监听本机回环地址 `127.0.0.1`，适合在本机或可信内网使用。

***

## 目录

- [功能特性](#功能特性)
- [项目介绍](#项目介绍)
- [技术栈](#技术栈)
- [项目结构](#项目结构)
- [快速开始](#快速开始)
- [构建桌面版（exe）](#构建桌面版exe)
- [定时任务与配置](#定时任务与配置)
- [数据导入导出](#数据导入导出)
- [常见问题](#常见问题)
- [开发约定](#开发约定)
- [版本信息](#版本信息)

***

## 功能特性

| 模块 | 能力 |
| --- | --- |
| **任务看板** | 按状态分列展示；新建、编辑、删除、拖拽流转、同列手动排序、列分页加载与列收起 |
| **任务筛选** | 关键字、优先级、多标签、截止日期组合筛选；筛选、分页和排序全部在后端 SQL 完成 |
| **截止时间** | 可设置与清除；未完成任务按当前时间判断逾期，已完成/已归档任务按完成时间判断 |
| **批量操作** | 看板支持批量改状态、优先级、标签和删除；归档页支持批量恢复、改标签和删除 |
| **周期任务** | 每日/每周/每月/自定义 cron 规则，启用停用、软删除、待补生成、手动补生成与失败重试 |
| **已归档任务** | 已完成任务自动归档，按归档时间倒序查看，支持筛选、分页、只读详情与恢复 |
| **统计** | 近 7 天 / 近 30 天 / 本月 / 自定义范围，统计新增、完成、状态分布、逾期、标签分布与周期最近生成成功率（仅统计启用且已生成过的规则） |
| **站内通知** | 临近截止、已逾期、周期生成成功或失败的通知；未读角标、单条已读与全部已读；周期成功通知每规则只留最新一条，历史通知按保留期自动清理 |
| **设置** | 标签（服务端分页）、优先级与任务状态维护，JSON 导入导出，浅色/深色主题；删除状态前会展示影响范围并二次确认，该状态下仍有任务时先迁移到目标状态（默认按语义推导，也可显式指定）再软删 |
| **页面状态保持** | 通过 URL hash 保留当前模块与设置子页面，刷新或前进/后退可恢复 |

## 项目介绍

一个自己用的任务管理工具：看板推进日常、周期任务处理重复事项、完成后自动归档、提醒留在站内。做成 Windows 桌面应用，双击图标就开工，不需要数据库、浏览器或额外运行时。

<p align="center">
  <img src="docs/screenshots/intro-why.png" alt="从 txt 清单到状态分列的任务看板" width="620">
</p>

### 打开就知道今天干什么

**状态分列，一屏看清。** 待规划、待办、进行中、已完成各占一列，卡片上直接写着优先级、标签、创建时间和截止时间——不用点进详情才能判断先干哪件。

<p align="center">
  <img src="docs/screenshots/task-board.png" alt="任务看板：按状态分列，卡片直接带优先级、标签和截止时间" width="900">
</p>

**该红的会红。** 到期未完成的任务标红并显示「已逾期」，配合「今日到期 / 已逾期 / 未来 7 天」三种快筛，欠了哪些事一眼就看到。逾期判断区分状态：未完成按当前时间算，已完成和已归档按完成时间算，按时做完的事不会因为时间流逝被追认成逾期。

**筛选、排序、分页都在后端算。** 关键字、优先级、多标签、截止日期可任意组合，翻页与总数始终对得上，不会出现前端只拿到半截数据的情况。

### 拖一下，就安排好了

**拖拽即流转。** 卡片拖到另一列就完成状态变更；同列内上下拖动调整先后。跨列移入时按优先级插入到合适位置并保留其他任务的相对顺序，不会一拖就沉到列底。

**成堆的小事批量处理。** 勾选后批量改状态、改优先级、加删标签或直接删除；归档页也同样支持批量恢复。

**新建是一张表单。** 标题、内容、优先级（可排序字典，也可「不设置」）、标签（多选、搜索、就地新增）、截止时间（精确到时分，可设可清）一次填完。新设时间必须晚于当前时间；编辑一条已过期的任务时，不改时间照样能保存其他字段。

<table>
  <tr>
    <td align="center"><img src="docs/screenshots/task-create-priority.png" alt="新建任务：优先级选择" width="260"><br><sub>优先级：可排序字典，可选「不设置」</sub></td>
    <td align="center"><img src="docs/screenshots/task-create-tags.png" alt="新建任务：标签多选" width="260"><br><sub>标签：多选、搜索、就地新增</sub></td>
    <td align="center"><img src="docs/screenshots/task-create-deadline.png" alt="新建任务：截止时间选择" width="260"><br><sub>截止时间：日期 + 时分，可清除</sub></td>
  </tr>
</table>

### 重复的事，写一次就够

**每天、每周、每月，规则说话。** 也支持自定义 cron（5 位或 6 位）。规则一行一条，下次计划、待补生成、启用状态都摆在表里，不用自己掰着手指算日子。

**漏了会补，错了能重试。** 每天 `00:05` 自动生成，进页面或新建、修改规则时也会触发；没生成的标记「待补生成」，可以手动补生成，也可以只重试失败的那一期（单条单次上限 1000 期）。

**规则和任务互不牵连。** 改规则不会回头改已生成的任务；停用或删除规则只是停止后续生成，已经生成的任务照旧留在看板上。

<p align="center">
  <img src="docs/screenshots/periodic-tasks.png" alt="周期任务：下次计划与待补生成状态都在表内" width="880">
</p>

### 做完的事不会消失

**完成即归档。** 已完成的任务自动进入归档列表，按归档时间倒序排列，状态、优先级、标签、截止时间、创建时间全部保留；列表只读，不会被误改。

**要接着做，随时取回。** 单条或批量恢复到看板（只能回到非历史状态），也可以批量补标签、批量删除。

<p align="center">
  <img src="docs/screenshots/archived-tasks.png" alt="已归档任务：按归档时间倒序，信息完整保留" width="880">
</p>

### 提醒留在站内，精力看得见

**该知道的都留一条记录。** 临近截止、已逾期、周期生成成功或失败都会进通知中心，未读有角标，支持单条与全部已读；截止时间改了或清空后，旧的截止提醒会被清掉按新时间重算；任务被删除或标记完成时，它的截止提醒也一并回收，不会留下点开找不到任务的红色角标。

**统计只回答一个问题：这段时间的精力花在哪。** 近 7 天 / 近 30 天 / 本月 / 自定义，四张指标卡加两条完成曲线（含仅按归档时间的一条，避免漏算跨月完成的任务），再看状态分布、标签分布与周期生成成功率。分布只认当前有效的状态与标签：标签被删除后，引用它的任务归入「未分类」，不会出现已删除的条目；删除状态时任务会先迁移到目标状态，因此正常不会残留引用已删状态的任务。

<table>
  <tr>
    <td align="center" width="42%"><img src="docs/screenshots/notifications.png" alt="通知中心" width="400"><br><sub>通知中心：逾期与周期生成都留痕</sub></td>
    <td align="center"><img src="docs/screenshots/statistics.png" alt="统计看板" width="560"><br><sub>统计：指标卡 + 趋势 + 分布 + 周期成功率</sub></td>
  </tr>
</table>

### 字典自己定，数据自己拿

**状态、优先级、标签都由你改。** 标签列表服务端分页，优先级是「名称 + 排序」，顺序完全自定义。任务状态可以改名、调顺序、增删，但删除状态或切换「视为已完成」前会弹窗说明影响范围（涉及多少任务、任务会去哪里），确认后才生效；「待办」「已完成」「已归档」三个系统预置状态禁止删除、禁止改「视为已完成」，排序最小的状态也不能开启它（它就是新建任务的默认落点）；调整排序或删除状态若让「排序最小 + 已开启视为已完成」的组合出现，同样会被拒绝。「视为已完成」表示该状态与「已完成」完全等价：进入即记录完成时间、计入完成率、停止逾期提醒，并在完成次日自动转入「已归档」。

**一键备份，一键搬走。** 导出是一份带日期的 JSON，含字典、全部任务（包括已归档）与周期规则；追加导入按「标题 + 创建时间」指纹按条数匹配去重（同名同毫秒的不同任务不会被吞掉），覆盖导入会先自动备份再清空写入，失败整体回滚，页面会二次确认。

**两套外观，页面记得你。** 纯白与墨黑随时切换并自动保存；刷新或浏览器前进后退，仍停在原来的页面。

<table>
  <tr>
    <td align="center"><img src="docs/screenshots/tag-management.png" alt="标签管理" width="460"><br><sub>标签管理：服务端分页</sub></td>
    <td align="center"><img src="docs/screenshots/priority-management.png" alt="任务优先级管理" width="460"><br><sub>优先级：名称 + 排序</sub></td>
  </tr>
  <tr>
    <td align="center"><img src="docs/screenshots/data-import-export.png" alt="数据导入导出" width="460"><br><sub>导入导出：JSON 备份</sub></td>
    <td align="center"><img src="docs/screenshots/theme-settings.png" alt="外观设置" width="460"><br><sub>外观设置：纯白 / 墨黑</sub></td>
  </tr>
</table>

## 技术栈

| 部分 | 技术 | 版本 / 说明 |
| --- | --- | --- |
| 后端 | Java、Spring Boot、MyBatis-Plus | Java 17；Spring Boot 4.1.2；MyBatis-Plus 3.5.16 |
| 数据库 | H2、MySQL（可选） | 默认 H2 2.4.240 文件库，启动自动建表；`dev` profile 可切换 MySQL 8.0 |
| 前端 | Vue、Vite、ECharts | Vue 3.5；Vite 8；ECharts 6；无 Vue Router、无 UI 组件库 |
| Node.js | 见 [`daily_work_todo_front/package.json`](daily_work_todo_front/package.json) | `^22.18.0` 或 `>=24.12.0` |
| 构建 | Maven Wrapper、npm | 无需单独安装 Maven，使用 `mvnw.cmd` |
| 桌面端 | Electron、electron-builder、NSIS、jlink | Electron 33；electron-builder 25；内嵌裁剪 JRE 17；产物为 Windows x64 安装包与便携包 |

后端默认端口 `38080`，仅监听 `127.0.0.1`；桌面版由 Electron 自动探测空闲端口（`38080` → `38081` → `18080` → 系统分配）。所有 REST 接口由 [`WebMvcConfig`](src/main/java/com/daily_work_todo/config/WebMvcConfig.java) 统一追加 `/api` 前缀；开发环境由 Vite 代理 `/api/*`，生产环境由 Spring Boot 同源提供前端静态资源与接口。

## 项目结构

```text
Daily_Work_Todo/
├── src/main/java/com/daily_work_todo/
│   ├── BackApplication.java   # 启动类，开启定时任务
│   ├── common/                # 全局异常处理
│   ├── controller/            # 任务、周期规则、统计、通知、导入导出等接口
│   ├── dto/ entity/ mapper/   # 传输对象、数据库实体、MyBatis-Plus Mapper
│   ├── schedule/              # 周期生成、自动归档、通知扫描定时任务
│   └── service/               # 业务接口与实现
├── src/main/resources/
│   ├── application.yml        # 默认 H2 数据源、端口与 MyBatis-Plus 配置
│   ├── application-dev.yml    # 可选 MySQL 开发数据源
│   ├── db/                    # H2 幂等建表与字典种子脚本
│   └── mapper/                # 看板、历史、周期规则、统计等 SQL
├── daily_work_todo_front/     # Vue 3 + Vite 前端（api / components / views）
├── sql/schema.sql             # MySQL 8.0 建表与种子脚本
├── docs/screenshots/          # README 介绍图与界面截图
├── desktop/                   # Electron 外壳、图标、JRE 裁剪脚本、打包产物
├── build/package.ps1          # 一键构建：前端 → 后端 → jlink → Electron
├── mvnw / mvnw.cmd
└── pom.xml
```

## 快速开始

以下命令均在项目根目录执行。Windows PowerShell 不支持 `&&`，请分步执行。

### 1. 直接使用 Windows 桌面版（推荐）

无需安装 JDK、Node 或数据库，安装包与便携包可从 [Releases](https://github.com/CrzKn/daily_work_todo/releases) 下载：

1. 运行 `desktop/dist/DailyWorkTodo Setup 0.1.0.exe`，按向导完成用户级安装（无需管理员权限）。
2. 或解压 `desktop/dist/DailyWorkTodo-0.1.0-win.zip`，直接运行其中的 `DailyWorkTodo.exe`。

- 数据文件：`%APPDATA%\DailyWorkTodo\data\dwt.mv.db`；日志：`%APPDATA%\DailyWorkTodo\logs\`
- 关闭窗口只是最小化到托盘（后端继续运行），右键托盘图标「退出」才会结束后端进程；托盘菜单可「打开数据目录」。

### 2. 本地开发：启动后端（默认 H2）

```powershell
.\mvnw.cmd spring-boot:run
```

首次启动自动创建 `./data/dwt.mv.db`，初始化六张表、5 个任务状态和 4 个优先级；可用 `DWT_DATA_DIR` 修改数据目录。服务地址为 `http://127.0.0.1:38080`，可用以下接口自检：

```powershell
$env:DWT_DATA_DIR = "D:\DailyWorkTodoData"   # 可选
Invoke-RestMethod -Uri "http://127.0.0.1:38080/api/ptStatus/list"
Invoke-RestMethod -Uri "http://127.0.0.1:38080/api/prioritys/list"
```

### 3. 可选：使用已有 MySQL 8

`application-dev.yml` 不保存任何口令，用户名与密码必须通过环境变量传入（未设置密码时连接会因认证失败而报错）：

```powershell
$env:DB_USERNAME = "root"
$env:DB_PASSWORD = "你的MySQL密码"
$env:DB_NAME = "daily_work_todo"            # 可选，默认 daily_work_todo
$env:SPRING_PROFILES_ACTIVE = "dev"
.\mvnw.cmd spring-boot:run
```

也可用 `SPRING_DATASOURCE_URL`、`SPRING_DATASOURCE_USERNAME`、`SPRING_DATASOURCE_PASSWORD` 整体覆盖数据源配置。

`dev` profile 不执行 H2 初始化脚本，需先执行 [`sql/schema.sql`](sql/schema.sql) 建表并初始化字典。

### 4. 本地开发：启动前端

```powershell
cd daily_work_todo_front
npm.cmd install
npm.cmd run dev
```

按终端输出地址访问（通常 `http://localhost:5173`）。端口被占用或落在 Hyper-V 保留段时：

```powershell
npm.cmd run dev -- --port 3000
```

开发环境前端请求 `/api/*` 由 Vite 代理到 `http://localhost:38080`（后端已统一追加 `/api` 前缀，代理不再去前缀）。

### 5. 构建全栈 jar（不含桌面外壳）

```powershell
cd daily_work_todo_front
npm.cmd install
npm.cmd run build      # 产物自动输出到后端 src/main/resources/static/
cd ..
.\mvnw.cmd clean package -DskipTests
```

得到 `target/back.jar`，执行 `java -jar target/back.jar` 后访问 `http://127.0.0.1:38080/` 即可：一个进程、一个端口同时提供 SPA 与 `/api`，无需前端服务器或 Nginx。

## 构建桌面版（exe）

前提：Windows x64、JDK 17+（含 `jlink`，脚本自动探测，可用 `-JdkHome` 显式指定）、Node 22+。一键构建：

```powershell
.\build\package.ps1                # 前端 build → 后端 package → jlink → Electron 打包
.\build\package.ps1 -SkipFrontend  # 已完成步骤可跳过（-SkipBackend / -SkipJRE / -SkipElectron）
.\build\package.ps1 -SkipFrontend -SkipBackend -SkipElectron -JdkHome "D:\jdk-21"  # 指定裁剪 JRE 用的 JDK
```

分步执行：

```powershell
cd daily_work_todo_front
npm.cmd install
npm.cmd run build
cd ..
.\mvnw.cmd clean package -DskipTests
cd desktop
.\build-jre.ps1                    # 裁剪内嵌 JRE，自动探测 JDK 17+（可用 -JdkHome 指定）
$env:ELECTRON_MIRROR = "https://npmmirror.com/mirrors/electron/"
$env:ELECTRON_BUILDER_BINARIES_MIRROR = "https://npmmirror.com/mirrors/electron-builder-binaries/"
npm.cmd install --registry=https://registry.npmmirror.com
npx.cmd electron-builder --win --x64
```

产物位于 `desktop/dist/`：`DailyWorkTodo Setup 0.1.0.exe`（NSIS 安装包，用户级）、`DailyWorkTodo-0.1.0-win.zip`（便携包）、`win-unpacked/DailyWorkTodo.exe`（免安装目录）。安装包内 `resources/app/dwt.jar` 为后端 fat jar，`resources/runtime/` 为裁剪 JRE；卸载不删除 `%APPDATA%\DailyWorkTodo` 下的数据。

注意事项：

- `jlink` 输出参数是 `--output`（不是 `--dest`）；`java.beans` 在 JDK 17 已并入 `java.base`，不要单独列出。
- JDK 探测顺序：`-JdkHome` → `JAVA_HOME` → PATH 中的 `jlink` → 常见安装目录（`Program Files\Java`、Eclipse Adoptium、Microsoft、Zulu、Amazon Corretto、`%LOCALAPPDATA%\Programs\Eclipse Adoptium`）；候选必须含 `bin\jlink.exe` 且 `release` 中 `JAVA_VERSION >= 17`，全不命中时脚本列出已尝试路径与三种解决方式并以退出码 1 结束。JDK 21+ 自动改用 `--compress zip-6`。
- Electron zip 若未完整解压（`node_modules\electron\dist` 下无 `electron.exe`），用 PowerShell `Expand-Archive` 从 `%LOCALAPPDATA%\electron\Cache` 手动解压；`electron-builder.yml` 已配置 `electronDownload.mirror`，缺失会从 GitHub 下载超时。

## 定时任务与配置

定时任务使用 `Asia/Shanghai` 时区，可在 `application.yml` 中覆盖；该时区也是全项目的业务时区（「今天」判定、自动归档边界、统计区间、界面时间展示），进程启动时会锚定 JVM 默认时区，桌面版在非东八区系统上运行时口径仍保持不变：

```yaml
periodic-task:
  generate-cron: "0 5 0 * * ?"     # 周期任务到期生成与补生成，默认每天 00:05

auto-archive:
  cron: "0 10 0 * * ?"             # 往日已完成任务自动归档，启动后一次，之后每天 00:10
  throttle-seconds: 60             # 看板/历史读接口兜底触发归档的最小间隔

notification:
  scan-cron: "0 */10 * * * ?"      # 截止日期通知扫描，启动后一次，之后每 10 分钟
  cleanup-cron: "0 30 0 * * ?"     # 过期通知清理，启动后一次，之后每天 00:30
  read-retain-days: 30             # 已读通知保留天数，超期自动删除
  unread-retain-days: 90           # 未读通知保留天数，不得小于已读保留天数
```

自动归档以定时任务为主：应用启动后立即归档一次，之后每天 00:10 执行；看板与已归档页的读取只做节流兜底（默认 60 秒内最多一次），因此多列同时加载不会重复扫描。归档时只按「排序 + 状态 + 日期」条件取待归档任务 ID，再分批集合更新，并在归档后清理这些任务的截止类通知。

周期生成也会在访问相关页面、新建/修改/启用规则时由前端触发。应用停止期间不执行定时任务，重启或访问页面后在规则允许范围内补生成；单条规则单次最多 1000 期，且不回补规则创建日期之前的任务。

自定义 cron 按**日期**粒度生效，每天最多生成 1 条，支持 5 位（分 时 日 月 周）或 6 位（秒 分 时 日 月 周）；日字段与周字段不能同时指定，需用 `?` 占位其中一个，例如 `0 9 * * 1-5` 表示工作日各生成一条。

## 数据导入导出

入口：**设置 → 数据导入导出**。

- 导出为 JSON，文件名 `daily-work-todo-backup-YYYY-MM-DD.json`，包含未删除的标签、优先级、状态，全部任务（含已归档）和未删除的周期规则。
- 任务与规则通过名称关联字典；导入时按名称复用已有记录，不存在则新建；任务的创建/更新/归档/截止时间与排序值保留，周期规则的生成记录重置。
- **追加导入（append，默认）**：任务按「标题 + 创建时间」指纹、周期规则按「标题 + 内容 + 周期类型」指纹按条数匹配去重——库里同指纹已有 N 条时，文件内前 N 条跳过、多余的部分照常导入；跳过的明细会在结果面板的「提示」里列出（最多 20 条），单条失败只记入错误列表，不影响其他记录。
- **覆盖导入（overwrite）**：先把文件内容全部构建并校验完，再把当前数据自动备份到数据目录下的 `backup/pre-import-YYYYMMDD-HHmmss.json`，然后清空全部任务与周期规则并写入。整个过程在一个事务内完成，任何一条失败都会**整体回滚**（旧数据原样保留），接口返回 400 与失败原因、备份文件路径。

> 覆盖导入前仍建议手动导出一份当前数据；自动备份只保留在数据目录（开发模式 `./data/backup/`，桌面版 `%APPDATA%\DailyWorkTodo\data\backup\`），不会随卸载清除。

### 自动备份与恢复

- 后端每天 **00:20** 自动把全量数据写成 `auto-YYYY-MM-DD.json` 存到数据目录的 `backup` 子目录，保留最近 **7** 份，同一天重复执行直接覆盖同名文件。
- 另外**每月留存一份** `monthly-YYYY-MM.json`，共保留 12 份，所以即使每日备份已轮转掉，近一年的数据仍可回溯。
- 当天没打开过应用（关机、休眠跨天）时，下次启动会补一份当天备份；每次覆盖导入、每次从备份恢复前还会各自写 `pre-import-*.json` / `pre-restore-*.json`，各保留最近 10 份。
- **设置 → 数据导入导出**新增「自动备份」区块：显示备份目录、文件名、时间、大小、任务条数，每行可一键「恢复」；卡片可「收起/展开」，备份目录右侧的「打开文件夹」按钮可直接在资源管理器中打开该目录（桌面版也可用托盘菜单「打开备份目录」）。
- 恢复等价于覆盖导入：先自动把当前数据备份为 `pre-restore-*.json`，再清空任务与周期规则并按该备份重建，中途失败整体回滚。
- 恢复的边界：任务与周期规则会分配**新 ID**；标签/优先级/状态只按名称**合并**，不会被删除或回滚；通知表会被清空，由截止扫描（每 10 分钟）与周期生成按新任务重建提醒——因此恢复后已读状态不保留，这是「通知属于派生数据」的取舍。
- 可在 `application.yml` 用 `backup.enabled`、`backup.cron`、`backup.retain-count`、`backup.retain-pre-import` 调整开关、时机与保留份数。

## 常见问题

<details>
<summary><b>前端能打开，但列表加载失败或端口冲突</b></summary>

确认后端已在 38080 端口启动；H2 模式需数据目录可写，MySQL `dev` 模式需检查连接配置。端口可用 `DWT_PORT` / `SERVER_PORT` 修改（改后需同步 `vite.config.js` 的代理目标），前端可用 `npm.cmd run dev -- --port 3000`；桌面版会自动避让端口。

</details>

<details>
<summary><b>没有状态或优先级、改状态名称后行为不一致、已完成任务不归档</b></summary>

H2 模式启动时自动初始化，确认多次启动使用同一 `DWT_DATA_DIR`；MySQL `dev` 模式需执行 `sql/schema.sql`。自动归档与归档列表依赖固定 ID `status_done` → `status_archived`，周期任务默认状态依赖 `status_todo`：状态**名称**可改，这些固定 ID 不要删除或修改。

</details>

<details>
<summary><b>截止时间保存报错</b></summary>

新设截止时间必须严格晚于当前时间；编辑时未改动原截止时间可保存其他字段，改成新的非空时间仍需晚于当前时间。清除截止时间不受限制。

</details>

<details>
<summary><b>桌面版关闭后仍在运行 / 找不到数据文件</b></summary>

关闭只是最小化到托盘，后端仍在跑；彻底退出请右键托盘图标选择「退出」。托盘「退出」由桌面壳关闭后端 stdin 触发优雅停机（实测 0.1～0.2 秒完成，8 秒收尾超时后才强制终止），数据库会正常 checkpoint 落盘；若桌面进程被任务管理器强杀，后端会被系统连带结束，不走优雅停机。数据在 `%APPDATA%\DailyWorkTodo\data\dwt.mv.db`（不在安装目录，卸载不删除），日志在同级 `logs\`；60 秒内后端未就绪会提示「启动失败」，常见原因是数据目录不可写或内嵌 `java.exe` 被安全软件拦截。

</details>

## 开发约定

- 实体主键由 MyBatis-Plus `ASSIGN_UUID` 生成；标签、状态、优先级和周期规则为软删除，任务为物理删除。
- 分页参数 `page` 从 1 开始，`size` 为 1～100，返回 `total`、`records`、`page`、`size`。
- 任务标签在库中以英文逗号分隔的 ID 字符串保存，多标签查询用 `LOCATE` 配合逗号边界，兼容 H2 与 MySQL。
- 前端无 Vue Router 与 UI 组件库，页面切换基于 hash 与动态组件；统计页与 ECharts 异步分包加载。
- 桌面版打包配置集中在 `desktop/electron-builder.yml`，新增随包资源需同步 `extraResources`。

## 版本信息

| 项目 | 值 |
| --- | --- |
| 当前版本 | `0.1.0`（`pom.xml`、`desktop/package.json`、前端 `package.json` 一致） |
| 桌面版产物 | `DailyWorkTodo Setup 0.1.0.exe`、`DailyWorkTodo-0.1.0-win.zip` |
| 默认分支 | `master` |
| 仓库地址 | <https://github.com/CrzKn/daily_work_todo> |
| 发布页面 | <https://github.com/CrzKn/daily_work_todo/releases> |

版本号以 `pom.xml` 为准，桌面版版本号取自 `desktop/package.json`，三者需保持一致。后端产物名由 `<finalName>back</finalName>` 固定为 `target/back.jar`，升级版本号无需修改打包脚本中的 jar 路径。

***

<div align="center">

发现 Bug 或有功能建议？欢迎提交 [Issue](https://github.com/CrzKn/daily_work_todo/issues)。

[返回顶部](#daily-work-todo)

</div>
