<div align="center">

# Daily Work Todo

**一个打包成 Windows 桌面应用（exe）的个人任务管理系统**

Spring Boot 4 + Vue 3 + H2 文件数据库，看板式任务管理，支持周期任务、归档、统计与站内通知；Electron 外壳 + 内嵌 JRE，双击 exe 即可使用，无需安装 JDK、Node 或数据库；开发时也可切换 MySQL 8。

[![Version](https://img.shields.io/badge/version-0.1.0-blue?style=flat-square)](https://github.com/CrzKn/daily_work_todo)
[![Release](https://img.shields.io/github/v/release/CrzKn/daily_work_todo?style=flat-square&label=release)](https://github.com/CrzKn/daily_work_todo/releases)
[![Java](https://img.shields.io/badge/Java-17-orange?style=flat-square&logo=openjdk&logoColor=white)](https://openjdk.org/)
[![Spring Boot](https://img.shields.io/badge/Spring%20Boot-4.1.2-6DB33F?style=flat-square&logo=springboot&logoColor=white)](https://spring.io/projects/spring-boot)
[![Vue](https://img.shields.io/badge/Vue-3.5-42B883?style=flat-square&logo=vuedotjs&logoColor=white)](https://vuejs.org/)
[![Vite](https://img.shields.io/badge/Vite-8-646CFF?style=flat-square&logo=vite&logoColor=white)](https://vite.dev/)
[![Electron](https://img.shields.io/badge/Electron-33-47848F?style=flat-square&logo=electron&logoColor=white)](https://www.electronjs.org/)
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

---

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

---

## 功能特性

| 模块 | 能力 |
|---|---|
| **任务看板** | 按状态分列展示；新建、查看、编辑、删除、拖拽流转、同列手动排序、列分页加载和列收起 |
| **任务筛选** | 关键字、优先级、多标签、截止日期筛选；筛选、分页和排序在后端 SQL 中完成 |
| **截止时间** | 新建/编辑时可设置或清除截止时间；逾期标记（未完成任务按当前时间判断，已完成/已归档任务按完成时间判断，按时完成不会再被标记逾期），支持今日到期、已逾期、未来 7 天筛选 |
| **批量操作** | 看板支持批量改状态、优先级、标签和批量删除；已归档任务支持单条或批量恢复、批量改标签和批量删除 |
| **周期任务** | 每日/每周/每月/自定义 cron 规则，标题必填、内容选填；支持启用与停用、软删除、待补生成、手动补生成和失败重试；生成后的任务与规则相互独立 |
| **已归档任务** | 按归档时间倒序查看，支持筛选、分页、只读详情和恢复到非历史状态 |
| **统计** | 近 7 天、近 30 天、本月或自定义范围，统计新增、完成、状态分布、逾期、标签分布和周期规则生成成功率 |
| **站内通知** | 临近截止、已逾期、周期任务生成成功或失败时生成通知；未读角标、单条已读和全部已读 |
| **设置** | 标签、优先级维护（标签列表服务端分页），以及 JSON 数据导入导出；任务状态管理默认隐藏，在设置页左下角输入密码（默认 `admin`）后显示 |
| **页面状态保持** | 通过 URL hash 保留当前模块及设置子页面，刷新或浏览器前进/后退时可恢复 |

## 项目介绍

以下按「项目由来 → 任务看板 → 新建任务 → 周期任务 → 已归档任务 → 站内通知 → 统计看板 → 设置与数据 → 技术栈与部署」的顺序介绍系统，截图统一放在 `docs/screenshots/`。

### 从一个 txt 清单开始

以前待办记在 txt 里，一条一行，用横线分隔已完成和待办：事情混在一起，优先级靠记忆，做完的没处放，找一条要翻半天。现在改成交给系统管理——进度看得见、信息挂在任务上、重复的事不用再写一遍。

<p align="center">
  <img src="docs/screenshots/intro-why.png" alt="从 txt 清单到状态分列的任务看板" width="620">
</p>

### 任务看板

按状态分列（默认待规划、待办、进行中、已完成），一屏看完所有正在做的事。卡片上直接带优先级、标签、创建时间和截止时间，不用点进去才知道；拖一下卡片就换状态，同一列里也能手动调顺序，每一列还能单独收起、单独分页加载。跨列移入时，目标列没有手动顺序就按优先级和时间归位；已有手动顺序则按优先级插入，并保留其他任务的相对顺序，不会再统一沉底。

关键字、优先级、多标签和截止日期可以组合筛选，并且**筛选、分页和排序全部下推到后端 SQL**——前端只拿当页数据，翻页和总数不会对不上。到期未完成的卡片直接标红，配合「今日到期 / 已逾期 / 未来 7 天」快速筛选，今天先干哪件一眼就有答案；多选之后还能批量改状态、优先级、标签或批量删除。

<p align="center">
  <img src="docs/screenshots/task-board.png" alt="任务看板：按状态分列，卡片直接带优先级、标签和截止时间" width="900">
</p>

### 新建任务

新建和编辑共用一个表单：标题、内容之外，优先级、标签、截止时间一次设好。优先级是可排序的字典（默认紧急 / 高 / 中 / 低），也可以选择「不设置」——不是所有事都值得分级；标签支持多选、搜索，还能在弹窗里直接新增；截止时间精确到时分，可设可清。

<table>
  <tr>
    <td align="center"><img src="docs/screenshots/task-create-priority.png" alt="新建任务：优先级选择" width="260"><br><sub>优先级：可排序字典，可选「不设置」</sub></td>
    <td align="center"><img src="docs/screenshots/task-create-tags.png" alt="新建任务：标签多选" width="260"><br><sub>标签：多选、搜索、就地新增</sub></td>
    <td align="center"><img src="docs/screenshots/task-create-deadline.png" alt="新建任务：截止时间选择" width="260"><br><sub>截止时间：日期 + 时分，可清除</sub></td>
  </tr>
</table>

截止时间有两个约束：新设的时间必须严格晚于当前时间；编辑时如果没有改动原时间，即使它已经过期，也能正常保存其他字段——否则一条过期任务会卡在表单里改都改不了。选择器里的时、分默认为空，只点日期时不带出当前时刻，按「当天 23:59」计算；手动选了时或分即按所选值生效，另有「今天 18:00 / 明天 09:00 / 下周一 09:00」快捷时间一键填好。日期为当天时，时、分下拉只列出当前时间之后的选项，已过去的时间不再显示；「今天 18:00」这类已过期的快捷时间也会隐藏。

### 周期任务

每天要做的、每周要盘的、每月要交的，规则写一次就够：支持每日、每周、每月和自定义 cron（5 位或 6 位，认 `L`、`MON`～`SUN` 等写法）。规则一行一条，下次计划、待补生成、启用状态和创建时间都在表内，可按关键字和启用状态筛选。

每天 `00:05` 自动生成一次，进入相关页面、新建或修改规则时也会触发。没按时生成的会标为「待补生成」，支持手动补生成和失败重试，单条规则单次最多补 1000 期；规则可启用、停用和软删除，停用只影响后续生成。生成出来的任务就是普通任务，改规则不会回头改历史任务，任务单独归档也不影响规则。

<p align="center">
  <img src="docs/screenshots/periodic-tasks.png" alt="周期任务：一条规则一行，下次计划与待补生成状态都在表内" width="900">
</p>

### 已归档任务

做完的任务不会消失，会自己走进归档列表：已完成的任务自动归档，按归档时间倒序排列，状态、优先级、标签、截止时间、归档时间和创建时间全部保留。

列表是只读的，支持关键字、优先级、多标签、截止日期和归档时间区间组合筛选与服务端分页；想接着做就恢复到看板，也支持单条或批量恢复、批量改标签和批量删除。

<p align="center">
  <img src="docs/screenshots/archived-tasks.png" alt="已归档任务：按归档时间倒序，状态、优先级、标签、截止时间全部保留" width="900">
</p>

### 站内通知

提醒放在站内，不依赖邮件，也不折腾系统推送：临近截止、已逾期、周期任务生成成功或失败，都会在通知中心留一条记录，每条都带上下文，能直接对上具体是哪件事、什么时候到期。截止时间改了或清空后，该任务旧的「临近截止 / 已逾期」提醒会被清掉，按新时间重新判断。

未读有角标计数，支持单条已读和全部已读。生成失败也会单独通知——定时任务最怕的就是静默失败，没人知道它没跑。

<p align="center">
  <img src="docs/screenshots/notifications.png" alt="通知中心：逾期与周期生成都会留痕，未读有角标" width="420">
</p>

### 统计看板

统计只回答一个问题：这段时间的精力到底花在哪了。范围可切近 7 天、近 30 天、本月或自定义起止日期，顶部四张指标卡给出任务总量、已完成、完成率和逾期任务数。

趋势图上同时有两条完成曲线：一条按「本期创建且本期完成」，一条只按归档时间——只算前者会漏掉上月创建、本月才做完的任务。下方依次是各状态任务数、标签分布（前 10）和单独的周期规则生成成功率，切范围后重新统计。

<p align="center">
  <img src="docs/screenshots/statistics.png" alt="统计看板：指标卡 + 趋势 + 状态分布 + 标签分布 + 周期生成成功率" width="900">
</p>

### 设置与数据

看板上的字典项没有写死，全部由自己维护：标签列表服务端分页，可新增、改名、删除；优先级是「名称 + 排序」的字典，顺序完全自定义；任务状态管理默认隐藏，需要在设置页左下角输入密码后才显示——状态体系一旦改坏，整个看板的语义就乱了。

数据导入导出把标签、优先级、状态、任务（含已归档）和周期规则打成一份 JSON，文件名带日期。导入分两种：**追加导入**按「标题 + 创建时间」去重，可以反复导；**覆盖导入**先清空再写入，界面上明确标注不可恢复。导入时同名标签自动匹配，不存在的字典按名称补建，所有任务和周期规则都会生成新 ID。外观提供纯白与墨黑两套主题，选择后立即生效并自动保存。

<table>
  <tr>
    <td align="center"><img src="docs/screenshots/tag-management.png" alt="标签管理" width="460"><br><sub>标签管理：服务端分页，可新增、改名、删除</sub></td>
    <td align="center"><img src="docs/screenshots/priority-management.png" alt="任务优先级管理" width="460"><br><sub>任务优先级管理：名称 + 排序，顺序自定义</sub></td>
  </tr>
  <tr>
    <td align="center"><img src="docs/screenshots/data-import-export.png" alt="数据导入导出" width="460"><br><sub>数据导入导出：JSON 备份，支持追加 / 覆盖</sub></td>
    <td align="center"><img src="docs/screenshots/theme-settings.png" alt="外观设置" width="460"><br><sub>外观设置：纯白、墨黑两套主题</sub></td>
  </tr>
</table>

### 技术栈与部署

一套很常见的技术组合，自己一个人就能跑起来：Java 17 + Spring Boot 4 + MyBatis-Plus + H2 文件数据库，前端 Vue 3 + Vite + ECharts。默认启动会自动建库建表，无需安装数据库；需要沿用已有 MySQL 8 数据时可启用 `dev` 配置。前端不引路由，也不引 UI 组件库，页面切换靠 hash 加动态组件；构建用 Maven Wrapper，不用单独装 Maven。

交付形态是 **Windows 桌面应用**：Electron 做外壳，`jlink` 裁剪出一份最小 JRE，和后端 fat jar 一起打进 NSIS 安装包。装好的机器不需要 JDK、Node、MySQL，也不用开浏览器——双击图标，Electron 负责挑空闲端口、拉起后端、等接口就绪后再显示窗口；点关闭按钮只是缩到托盘，后端继续在后台跑定时任务。

刷新页面或浏览器前进后退，当前模块和设置里的子页面都能恢复，不会被打回首页。

<p align="center">
  <img src="docs/screenshots/intro-tech-stack.png" alt="技术栈与部署" width="620">
</p>

## 技术栈

| 部分 | 技术 | 版本 / 说明 |
|---|---|---|
| 后端 | Java、Spring Boot、MyBatis-Plus | Java 17；Spring Boot 4.1.2；MyBatis-Plus 3.5.16 |
| 数据库 | H2、MySQL（可选） | 默认 H2 2.4.240 文件库，启动自动建表；`dev` profile 可切换 MySQL 8.0 |
| 前端 | Vue、Vite、ECharts | Vue 3.5；Vite 8；ECharts 6 |
| Node.js | 见 [`daily_work_todo_front/package.json`](daily_work_todo_front/package.json) | `^22.18.0` 或 `>=24.12.0` |
| 构建 | Maven Wrapper、npm | 无需单独安装 Maven 即可使用 `mvnw.cmd` |
| 桌面端 | Electron、electron-builder、NSIS、jlink | Electron 33；electron-builder 25；内嵌 jlink 裁剪的 JRE 17；产物为 Windows x64 安装包与便携包 |

后端服务默认端口为 **38080**，默认仅监听 `127.0.0.1`；桌面版由 Electron 自动探测空闲端口（`38080` → `38081` → `18080` → 系统分配）。所有 REST 接口由 [`WebMvcConfig`](src/main/java/com/daily_work_todo/config/WebMvcConfig.java) 统一追加 `/api` 前缀；前端请求 `/api/*` 在开发环境由 Vite 代理到后端（不再去前缀），在生产环境由 Spring Boot 同源直接提供。前端静态资源构建后内嵌到 jar，打包产物包含前后端；桌面版再把 jar 与裁剪 JRE 一起打进安装包。

## 项目结构

```text
Daily_Work_Todo/
├── src/main/java/com/daily_work_todo/
│   ├── BackApplication.java       # 启动类，开启定时任务
│   ├── common/                    # 全局异常处理
│   ├── controller/                # 任务、周期规则、统计、通知、导入导出等接口
│   ├── dto/                       # 分页、查询、批量操作和统计传输对象
│   ├── entity/                    # 数据库实体
│   ├── mapper/                    # MyBatis-Plus Mapper
│   ├── schedule/                  # 周期生成、通知扫描定时任务
│   └── service/                   # 业务接口与实现
├── src/main/resources/
│   ├── application.yml            # 默认 H2 数据源、端口和 MyBatis-Plus 配置
│   ├── application-dev.yml        # 可选 MySQL 开发数据源
│   ├── db/                        # H2 幂等建表与字典种子脚本
│   └── mapper/                    # 看板、历史、周期规则、统计等 SQL
├── daily_work_todo_front/
│   ├── src/
│   │   ├── api/                   # 前端接口封装
│   │   ├── components/            # 通用组件、通知中心、图表等
│   │   ├── views/                 # 看板、周期任务、归档、统计和设置页面
│   │   ├── App.vue
│   │   └── main.js
│   ├── vite.config.js             # 开发服务器及 /api 代理
│   └── package.json
├── sql/schema.sql                 # MySQL 8.0 完整建表与种子脚本（dev profile 使用）
├── docs/screenshots/              # README 介绍图与功能界面截图
├── desktop/                      # Electron 桌面外壳：main.js、electron-builder.yml、icons/、build-jre.ps1、runtime/（裁剪 JRE）、dist/（打包产物）
├── build/package.ps1             # 一键构建：前端 build → 后端 package → jlink → Electron 打包
├── mvnw / mvnw.cmd
└── pom.xml
```

## 快速开始

以下命令均在项目根目录下执行。Windows PowerShell 不支持直接使用 `&&`，请分步执行。

### 1. 直接使用 Windows 桌面版（推荐）

不需要安装 JDK、Node 或任何数据库，双击安装包即可。安装包与便携包可直接从 [Releases](https://github.com/CrzKn/daily_work_todo/releases) 页面下载：

1. 运行 `desktop/dist/DailyWorkTodo Setup 0.1.0.exe`，按向导完成用户级安装（无需管理员权限），桌面和开始菜单会生成 `DailyWorkTodo` 快捷方式。
2. 或解压便携包 `desktop/dist/DailyWorkTodo-0.1.0-win.zip`，直接运行其中的 `DailyWorkTodo.exe`。

启动后由 Electron 自动探测空闲端口（依次尝试 `38080`、`38081`、`18080`，最后由系统分配）、拉起内嵌 JRE 里的后端 jar，接口就绪后打开主窗口。

- 数据文件：`%APPDATA%\DailyWorkTodo\data\dwt.mv.db`
- 运行日志：`%APPDATA%\DailyWorkTodo\logs\`
- 窗口关闭按钮只是最小化到托盘（后端继续运行，定时任务照常执行），右键托盘图标选择「退出」才会结束后端进程；托盘菜单还可直接「打开数据目录」。

### 2. 本地开发：启动后端（默认 H2）

无需安装 MySQL，直接执行：

```powershell
.\mvnw.cmd spring-boot:run
```

首次启动会自动创建 `./data/dwt.mv.db`，初始化六张表、5 个任务状态和 4 个优先级；重复启动会复用同一文件库。可通过 `DWT_DATA_DIR` 修改数据目录，例如：

```powershell
$env:DWT_DATA_DIR = "D:\DailyWorkTodoData"
.\mvnw.cmd spring-boot:run
```

后端默认仅监听 `http://127.0.0.1:38080`。可以访问以下接口检查服务与数据库（注意所有 REST 接口统一追加了 `/api` 前缀）：

```powershell
Invoke-RestMethod -Uri "http://127.0.0.1:38080/api/ptStatus/list"
Invoke-RestMethod -Uri "http://127.0.0.1:38080/api/prioritys/list"
```

后端修改后需要重新编译或重启服务。新增接口若返回 `404`/`405`，先确认运行的是否为最新代码。

### 3. 可选：使用已有 MySQL 8

准备好已建表并初始化的 MySQL 数据库后，修改 [`application-dev.yml`](src/main/resources/application-dev.yml) 的数据源，或在当前终端设置环境变量：

```powershell
$env:SPRING_DATASOURCE_URL = "jdbc:mysql://127.0.0.1:3306/daily_work_todo?useUnicode=true&characterEncoding=UTF8&serverTimezone=Asia/Shanghai&useSSL=false"
$env:SPRING_DATASOURCE_USERNAME = "root"
$env:SPRING_DATASOURCE_PASSWORD = "你的MySQL密码"
$env:SPRING_PROFILES_ACTIVE = "dev"
.\mvnw.cmd spring-boot:run
```

`dev` profile 不会执行 H2 初始化脚本。已有 MySQL 旧库仍需先核对并补齐 `is_history`、`archived_time`、`deadline_time`、`sort_order`、`cron_expression` 等历史增量字段。

### 4. 本地开发：启动前端

另开一个终端，进入前端目录：

```powershell
cd daily_work_todo_front
npm.cmd install
npm.cmd run dev
```

按终端输出的地址打开页面，通常为 `http://localhost:5173`。如果 5173 被占用，Vite 会尝试使用后续端口；请以实际输出为准。在 Windows 上，如果 5173 落在 Hyper-V 保留端口范围内，可显式指定其他端口：

```powershell
npm.cmd run dev -- --port 3000
```

开发环境下，前端请求 `/api/*`，由 Vite 代理到后端（不再去前缀，后端已由 WebMvcConfig 统一追加 `/api`）。例如：

```text
前端请求：/api/personalTask/page?page=1&size=20
转发为：  http://localhost:38080/api/personalTask/page?page=1&size=20
```

### 5. 构建：一键全栈 jar（不含桌面外壳）

前端构建产物直接输出到后端的 `src/main/resources/static/`，随后打包后端即可得到一个包含前端的 fat jar：

```powershell
# 第一步：前端 build（产物自动输出到后端 static 目录）
cd daily_work_todo_front
npm.cmd install          # 首次执行
npm.cmd run build
cd ..

# 第二步：后端 package（包含前端静态资源）
.\mvnw.cmd clean package -DskipTests
```

得到 `target/back.jar`，双击即可启动全栈应用：

```powershell
java -jar target/back.jar
```

启动后直接访问 **`http://127.0.0.1:38080/`** 即可，Spring Boot 自动识别内嵌的 `static/index.html` 作为欢迎页，所有 REST 接口路径为 `/api/xxx`。整个应用只需要一个 JVM 进程、一个端口，不需要额外的前端开发服务器、代理层或 Nginx。

后端测试主要是 Spring 上下文加载测试，默认使用 H2，不依赖外部 MySQL；它不等于完整的业务自动化测试。

## 构建桌面版（exe）

前提：Windows x64、JDK 17（含 `jlink`）、Node 22+。

一键构建（前端 build → 后端 package → jlink 裁剪 JRE → Electron 打包）：

```powershell
.\build\package.ps1
```

已完成的步骤可跳过：`.\build\package.ps1 -SkipFrontend -SkipBackend -SkipJRE -SkipElectron`。

分步执行：

```powershell
# 1. 前端 build（产物输出到 src/main/resources/static/）
cd daily_work_todo_front
npm.cmd install
npm.cmd run build
cd ..

# 2. 后端 package（含前端静态资源）
.\mvnw.cmd clean package -DskipTests

# 3. 裁剪内嵌 JRE（JDK 17，JDK 路径写在 build-jre.ps1 顶部）
cd desktop
.\build-jre.ps1

# 4. Electron 依赖 + 打包（走国内镜像）
$env:ELECTRON_MIRROR = "https://npmmirror.com/mirrors/electron/"
$env:ELECTRON_BUILDER_BINARIES_MIRROR = "https://npmmirror.com/mirrors/electron-builder-binaries/"
npm.cmd install --registry=https://registry.npmmirror.com
npx.cmd electron-builder --win --x64
cd ..
```

产物位于 `desktop/dist/`：

| 产物 | 说明 |
|---|---|
| `DailyWorkTodo Setup 0.1.0.exe` | NSIS 安装包，用户级安装，无需管理员权限 |
| `DailyWorkTodo-0.1.0-win.zip` | 便携包，解压即用 |
| `win-unpacked/DailyWorkTodo.exe` | 未压缩的可运行目录 |

安装包内 `resources/app/dwt.jar` 是后端 fat jar，`resources/runtime/` 是裁剪后的 JRE；卸载不会删除 `%APPDATA%\DailyWorkTodo` 下的数据。

构建注意事项：

- `jlink` 的输出参数是 `--output`（不是 `--dest`）；`java.beans` 在 JDK 17 已并入 `java.base`，不要单独列出。
- `desktop/build-jre.ps1` 顶部的 `$JDK_HOME` 是硬编码路径，升级或换装 JDK 时需要同步修改。
- Electron zip 若没被 `extract-zip` 完整解压（`node_modules\electron\dist` 下没有 `electron.exe`），用 PowerShell `Expand-Archive` 从 `%LOCALAPPDATA%\electron\Cache` 手动解压。
- `electron-builder.yml` 已配置 `electronDownload.mirror`；不配会从 GitHub 下载超时。

## 定时任务与配置

定时任务均使用 `Asia/Shanghai` 时区：

| 任务 | 默认频率 | 配置项 |
|---|---|---|
| 周期任务到期生成与补生成 | 每天 00:05 | `periodic-task.generate-cron` |
| 截止日期通知扫描 | 应用启动后执行一次，之后每 10 分钟 | `notification.scan-cron` |

可在 `application.yml` 中覆盖，例如：

```yaml
periodic-task:
  generate-cron: "0 5 0 * * ?"

notification:
  scan-cron: "0 */10 * * * ?"
```

周期生成也会在特定页面访问、新建或修改规则、启用规则时由前端触发。应用停止期间不会执行定时任务；重新启动或访问相关页面后，可在规则允许范围内补生成到期任务。单条规则单次最多补生成 1000 期，且不会回补规则创建日期之前的任务。

桌面版把窗口关闭到托盘时后端仍在运行，定时任务照常执行；只有从托盘「退出」或关机后才会停止，下次启动时补生成。

周期类型支持每日、每周、每月和自定义 cron。自定义 cron 按**日期**粒度生效，每天最多生成 1 条任务，支持 5 位（分 时 日 月 周）或 6 位（秒 分 时 日 月 周），月/周字段可用 `JAN`～`DEC`、`MON`～`SUN` 缩写，日字段支持 `L`（当月最后一天）。日字段与周字段不能同时指定，需用 `?` 占位其中一个，例如 `0 9 * * 1-5` 表示工作日各生成一条。

## 数据导入导出

入口：**设置 → 数据导入导出**。

- 导出为 JSON，文件名格式为 `daily-work-todo-backup-YYYY-MM-DD.json`。
- 导出内容包括未删除的标签、优先级、状态，全部任务（含已归档任务）和未删除的周期规则。
- 任务与规则通过名称关联标签、优先级和状态；导入时按名称复用已有字典，不存在则创建。
- **追加导入（append，默认）**：任务按“标题 + 创建时间”去重，周期规则按“标题 + 内容 + 周期类型”去重。
- **覆盖导入（overwrite）**：先物理清空全部任务和周期规则，再导入文件内容；页面会二次确认，操作不可恢复。
- 导入任务会保留创建、更新、归档、截止时间及排序值；周期规则的生成执行记录会重置。

> 覆盖导入前建议先导出当前数据，并另行备份 H2 数据目录（开发模式默认 `./data/`，桌面版为 `%APPDATA%\DailyWorkTodo\data\`）或 MySQL 数据库。

## 常见问题

<details>
<summary><b>前端页面能打开，但列表加载失败</b></summary>

确认后端已在 38080 端口启动。默认 H2 模式需确保数据目录可写；MySQL `dev` 模式需检查 `application-dev.yml` 或环境变量中的连接、用户名和密码。可直接请求 `http://127.0.0.1:38080/ptStatus/list` 检查。

</details>

<details>
<summary><b>端口被占用</b></summary>

- 后端端口可通过 `DWT_PORT` 或 `SERVER_PORT` 修改；修改后也要同步调整 `daily_work_todo_front/vite.config.js` 中的代理目标。
- 前端端口可通过 `npm.cmd run dev -- --port 3000` 指定，然后访问终端提示的新地址。
- 桌面版无需手动处理：Electron 会自动避开被占用的端口（`38080` → `38081` → `18080` → 系统分配）。

</details>

<details>
<summary><b>全新数据库启动后没有状态或优先级</b></summary>

默认 H2 模式会自动初始化，检查启动日志并确认多次启动使用的是同一个 `DWT_DATA_DIR`。MySQL `dev` 模式需自行完成建表与字典初始化。初始状态和优先级是看板、新建任务和周期任务正常使用的基础数据。

</details>

<details>
<summary><b>已完成任务没有自动进入归档列表</b></summary>

当前自动归档逻辑只处理固定 ID `status_done`，并将其转为固定 ID `status_archived`；归档列表也只查询 `status_archived`。请保留这两个状态 ID，或同时调整后端固定逻辑。

</details>

<details>
<summary><b>修改了状态名称后，部分行为不一致</b></summary>

状态名称可在设置页面修改，但上述自动归档、归档列表和周期任务默认状态依赖固定状态 ID，而不是状态名称。删除这些固定状态可能导致相关功能不符合预期。

</details>

<details>
<summary><b>截止时间保存报错</b></summary>

新建任务的截止时间必须严格晚于当前时间。编辑已有任务时，如果未修改原截止时间，即使它已经过期，也可以保存其他字段；如果改成非空的新截止时间，则新时间仍必须晚于当前时间。清除截止时间不受此限制。

</details>

<details>
<summary><b>桌面版点关闭按钮后程序没退出</b></summary>

关闭按钮只是把窗口最小化到托盘，后端仍在运行。需要彻底退出时，右键托盘图标选择「退出」；托盘菜单里的「打开数据目录」可直接定位到数据文件夹。

</details>

<details>
<summary><b>桌面版启动失败或一直停在启动阶段</b></summary>

先看 `%APPDATA%\DailyWorkTodo\logs\` 下的后端日志。后端 60 秒内没有就绪会弹出「启动失败」，常见原因是数据目录不可写，或内嵌的 `java.exe` 被安全软件拦截。

</details>

<details>
<summary><b>找不到桌面版的数据文件</b></summary>

桌面版数据在 `%APPDATA%\DailyWorkTodo\data\dwt.mv.db`，不在安装目录。卸载程序不会删除该目录，重装后数据仍在；备份建议同时使用「设置 → 数据导入导出」导出 JSON。

</details>

## 开发约定

- 任务、标签、状态、优先级等实体主键由 MyBatis-Plus 的 `ASSIGN_UUID` 生成；新增实体时保持一致。
- 标签、状态、优先级和周期规则采用软删除；任务删除为物理删除。
- 列表分页参数 `page` 从 1 开始，`size` 范围为 1～100；分页结果统一为 `total`、`records`、`page`、`size`。
- 任务标签在数据库中以英文逗号分隔的 ID 字符串保存，查询多标签时使用 `LOCATE` 配合逗号边界完整匹配，同时兼容 H2 与 MySQL。
- 前端没有引入 Vue Router 和 UI 组件库，页面切换基于 hash 和动态组件。
- 统计页及其图表依赖采用异步加载，ECharts 会形成独立分包。
- 桌面版打包配置集中在 `desktop/electron-builder.yml`：后端 fat jar 与裁剪 JRE 通过 `extraResources` 打入 `resources/`，新增随包资源需同步该配置。

## 版本信息

| 项目 | 值 |
|---|---|
| 当前版本 | `0.1.0`（`pom.xml`、`desktop/package.json`、前端 `package.json` 已统一为 `0.1.0`；后端产物名由 `pom.xml` 的 `finalName` 固定为 `back.jar`，不随版本变化） |
| 桌面版产物 | `DailyWorkTodo Setup 0.1.0.exe`、`DailyWorkTodo-0.1.0-win.zip`（`desktop/dist/`） |
| 默认分支 | `master` |
| 仓库地址 | <https://github.com/CrzKn/daily_work_todo> |
| 发布页面 | <https://github.com/CrzKn/daily_work_todo/releases>（安装包与便携包下载） |

版本号以 `pom.xml` 为准，前端 `package.json` 中的 `version` 不参与发布流程；桌面版版本号取自 `desktop/package.json`。三者需保持一致。后端产物名由 `pom.xml` 的 `<finalName>back</finalName>` 固定为 `target/back.jar`，因此升级版本号时**无需**再改 `desktop/main.js`、`desktop/electron-builder.yml`、`build/package.ps1` 中的 jar 路径。

---

<div align="center">

发现 Bug 或有功能建议？欢迎提交 [Issue](https://github.com/CrzKn/daily_work_todo/issues)。

[返回顶部](#daily-work-todo)

</div>
