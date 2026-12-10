<div align="center">

# Daily Work Todo

**一个前后端分离的个人任务管理系统**

Spring Boot 4 + Vue 3 + MySQL 8，看板式任务管理，支持周期任务、归档、统计与站内通知。

[![Version](https://img.shields.io/badge/version-0.0.1-blue?style=flat-square)](https://github.com/CrzKn/daily_work_todo)
[![Java](https://img.shields.io/badge/Java-17-orange?style=flat-square&logo=openjdk&logoColor=white)](https://openjdk.org/)
[![Spring Boot](https://img.shields.io/badge/Spring%20Boot-4.1.2-6DB33F?style=flat-square&logo=springboot&logoColor=white)](https://spring.io/projects/spring-boot)
[![Vue](https://img.shields.io/badge/Vue-3.5-42B883?style=flat-square&logo=vuedotjs&logoColor=white)](https://vuejs.org/)
[![Vite](https://img.shields.io/badge/Vite-8-646CFF?style=flat-square&logo=vite&logoColor=white)](https://vite.dev/)
[![MySQL](https://img.shields.io/badge/MySQL-8.0-4479A1?style=flat-square&logo=mysql&logoColor=white)](https://www.mysql.com/)

[![Stars](https://img.shields.io/github/stars/CrzKn/daily_work_todo?style=flat-square)](https://github.com/CrzKn/daily_work_todo/stargazers)
[![Forks](https://img.shields.io/github/forks/CrzKn/daily_work_todo?style=flat-square)](https://github.com/CrzKn/daily_work_todo/forks)
[![Last Commit](https://img.shields.io/github/last-commit/CrzKn/daily_work_todo?style=flat-square)](https://github.com/CrzKn/daily_work_todo/commits/master)
[![Issues](https://img.shields.io/github/issues/CrzKn/daily_work_todo?style=flat-square)](https://github.com/CrzKn/daily_work_todo/issues)

</div>

<p align="center">
  <img src="docs/screenshots/intro-cover.png" alt="Daily Work Todo 项目封面" width="620">
</p>

> **注意**：当前系统为**单用户、无登录鉴权**设计，适合在本机或可信内网使用。

---

## 目录

- [功能特性](#功能特性)
- [项目介绍](#项目介绍)
- [技术栈](#技术栈)
- [项目结构](#项目结构)
- [快速开始](#快速开始)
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
| **截止时间** | 新建/编辑时可设置或清除截止时间；逾期标记，支持今日到期、已逾期、未来 7 天筛选 |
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

按状态分列（默认待规划、待办、进行中、已完成），一屏看完所有正在做的事。卡片上直接带优先级、标签、创建时间和截止时间，不用点进去才知道；拖一下卡片就换状态，同一列里也能手动调顺序，每一列还能单独收起、单独分页加载。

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

截止时间有两个约束：新设的时间必须严格晚于当前时间；编辑时如果没有改动原时间，即使它已经过期，也能正常保存其他字段——否则一条过期任务会卡在表单里改都改不了。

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

提醒放在站内，不依赖邮件，也不折腾系统推送：临近截止、已逾期、周期任务生成成功或失败，都会在通知中心留一条记录，每条都带上下文，能直接对上具体是哪件事、什么时候到期。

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

一套很常见的技术组合，自己一个人就能跑起来：Java 17 + Spring Boot 4 + MyBatis-Plus + MySQL 8，前端 Vue 3 + Vite + ECharts。前端不引路由，也不引 UI 组件库，页面切换靠 hash 加动态组件；构建用 Maven Wrapper，不用单独装 Maven。

刷新页面或浏览器前进后退，当前模块和设置里的子页面都能恢复，不会被打回首页。

<p align="center">
  <img src="docs/screenshots/intro-tech-stack.png" alt="技术栈与部署" width="620">
</p>

## 技术栈

| 部分 | 技术 | 版本 / 说明 |
|---|---|---|
| 后端 | Java、Spring Boot、MyBatis-Plus | Java 17；Spring Boot 4.1.2；MyBatis-Plus 3.5.16 |
| 数据库 | MySQL | 已按 MySQL 8.0 验证；使用 `FIND_IN_SET`、`DATE_ADD` 等 MySQL 语法 |
| 前端 | Vue、Vite、ECharts | Vue 3.5；Vite 8；ECharts 6 |
| Node.js | 见 [`daily_work_todo_front/package.json`](daily_work_todo_front/package.json) | `^22.18.0` 或 `>=24.12.0` |
| 构建 | Maven Wrapper、npm | 无需单独安装 Maven 即可使用 `mvnw.cmd` |

后端服务默认端口为 **38080**，前端开发服务器默认使用 Vite 端口；开发环境将 `/api` 代理到 `http://localhost:38080`，并去掉 `/api` 前缀。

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
│   ├── application.yml            # 后端端口、数据源和 MyBatis-Plus 配置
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
├── docs/screenshots/              # README 介绍图与功能界面截图
├── docker/                        # Docker 构建所用 Maven 与 Nginx 配置
├── docker-compose.yml
├── Dockerfile
├── mvnw / mvnw.cmd
└── pom.xml
```

## 快速开始

以下命令均在项目根目录下执行。Windows PowerShell 不支持直接使用 `&&`，请分步执行。

### 1. 准备 MySQL

准备一个可访问的 MySQL 8.0 实例，创建数据库 `daily_work_todo`（字符集 `utf8mb4`），并完成建表与基础字典初始化。初始化完成后应包含：

- 六张表：`tags`、`prioritys`、`pt_status`、`personal_task`、`periodic_task`、`notification`；
- 5 个任务状态和 4 个优先级的基础字典（自动归档依赖固定状态 ID `status_done` 与 `status_archived`，请勿删除）。

建表语句与初始化数据由维护者提供，可通过 [Issue](https://github.com/CrzKn/daily_work_todo/issues) 索取；表结构以实际运行的系统为准。

> **已有数据库注意**：建表语句不会修改旧表结构。如果你的数据库由早期版本创建，请先备份，再检查以下列是否存在：
>
> - `tags`、`prioritys`、`pt_status` 的 `delete_status`；
> - `personal_task` 的 `title`；
> - `pt_status` 的 `is_history`；
> - `personal_task` 的 `archived_time`、`deadline_time`、`sort_order`。
>
> 缺失的列需要手动补齐，否则对应功能会报错。

### 2. 修改后端数据源配置

打开 [`application.yml`](src/main/resources/application.yml)，按本机 MySQL 实际情况修改：

```yaml
spring:
  datasource:
    url: jdbc:mysql://127.0.0.1:3306/daily_work_todo?useUnicode=true&characterEncoding=UTF8&serverTimezone=Asia/Shanghai&useSSL=false
    username: root
    password: 你的MySQL密码
```

也可以通过环境变量覆盖，无需把真实密码写入文件：

```powershell
$env:SPRING_DATASOURCE_URL = "jdbc:mysql://127.0.0.1:3306/daily_work_todo?useUnicode=true&characterEncoding=UTF8&serverTimezone=Asia/Shanghai&useSSL=false"
$env:SPRING_DATASOURCE_USERNAME = "root"
$env:SPRING_DATASOURCE_PASSWORD = "你的MySQL密码"
```

如果使用 Docker 中的 MySQL，请注意 `127.0.0.1:3306` 是否映射到宿主机，以及容器端口是否与本机其他 MySQL 冲突。

### 3. 启动后端

```powershell
.\mvnw.cmd spring-boot:run
```

启动成功后，后端监听 `http://localhost:38080`。可以访问以下接口检查服务与数据库连接：

```powershell
Invoke-RestMethod -Uri "http://localhost:38080/ptStatus/list"
Invoke-RestMethod -Uri "http://localhost:38080/prioritys/list"
```

后端修改后需要重新编译或重启服务。新增接口若返回 `404`/`405`，先确认运行的是否为最新代码。

### 4. 启动前端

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

开发环境下，前端请求 `/api/*`，由 Vite 代理到后端并去掉 `/api`。例如：

```text
前端请求：/api/personalTask/page?page=1&size=20
转发为：  http://localhost:38080/personalTask/page?page=1&size=20
```

### 5. 构建与预览

```powershell
cd daily_work_todo_front
npm.cmd run build
npm.cmd run preview
```

`npm run build` 将静态文件输出到 `daily_work_todo_front/dist/`。预览命令用于检查构建产物，不替代后端服务，也仍需保证 `/api` 能被正确代理或由生产 Web 服务器转发。

后端打包：

```powershell
.\mvnw.cmd clean package
```

当前测试主要是 Spring 上下文加载测试。若数据库连接不可用，`contextLoads` 可能失败；它不等于完整的业务自动化测试。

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

周期类型支持每日、每周、每月和自定义 cron。自定义 cron 按**日期**粒度生效，每天最多生成 1 条任务，支持 5 位（分 时 日 月 周）或 6 位（秒 分 时 日 月 周），月/周字段可用 `JAN`～`DEC`、`MON`～`SUN` 缩写，日字段支持 `L`（当月最后一天）。日字段与周字段不能同时指定，需用 `?` 占位其中一个，例如 `0 9 * * 1-5` 表示工作日各生成一条。

## 数据导入导出

入口：**设置 → 数据导入导出**。

- 导出为 JSON，文件名格式为 `daily-work-todo-backup-YYYY-MM-DD.json`。
- 导出内容包括未删除的标签、优先级、状态，全部任务（含已归档任务）和未删除的周期规则。
- 任务与规则通过名称关联标签、优先级和状态；导入时按名称复用已有字典，不存在则创建。
- **追加导入（append，默认）**：任务按“标题 + 创建时间”去重，周期规则按“标题 + 内容 + 周期类型”去重。
- **覆盖导入（overwrite）**：先物理清空全部任务和周期规则，再导入文件内容；页面会二次确认，操作不可恢复。
- 导入任务会保留创建、更新、归档、截止时间及排序值；周期规则的生成执行记录会重置。

> 覆盖导入前建议先导出当前数据，并另行备份 MySQL。

## 常见问题

<details>
<summary><b>前端页面能打开，但列表加载失败</b></summary>

确认后端已在 38080 端口启动，且 `application.yml` 中的数据库连接、用户名和密码正确。可直接请求 `http://localhost:38080/ptStatus/list` 检查。

</details>

<details>
<summary><b>端口被占用</b></summary>

- 后端端口可通过 `server.port` 或 `SERVER_PORT` 修改；修改后也要同步调整 `daily_work_todo_front/vite.config.js` 中的代理目标。
- 前端端口可通过 `npm.cmd run dev -- --port 3000` 指定，然后访问终端提示的新地址。

</details>

<details>
<summary><b>全新数据库启动后没有状态或优先级</b></summary>

确认已完成数据库初始化，并检查连接的是否为同一个数据库。初始状态和优先级是看板、新建任务和周期任务正常使用的基础数据。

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

## 开发约定

- 任务、标签、状态、优先级等实体主键由 MyBatis-Plus 的 `ASSIGN_UUID` 生成；新增实体时保持一致。
- 标签、状态、优先级和周期规则采用软删除；任务删除为物理删除。
- 列表分页参数 `page` 从 1 开始，`size` 范围为 1～100；分页结果统一为 `total`、`records`、`page`、`size`。
- 任务标签在数据库中以英文逗号分隔的 ID 字符串保存，查询多标签时使用 `FIND_IN_SET`。
- 前端没有引入 Vue Router 和 UI 组件库，页面切换基于 hash 和动态组件。
- 统计页及其图表依赖采用异步加载，ECharts 会形成独立分包。

## 版本信息

| 项目 | 值 |
|---|---|
| 当前版本 | `0.0.1`（对应 [`pom.xml`](pom.xml) 中的 `0.0.1-SNAPSHOT`） |
| 默认分支 | `master` |
| 仓库地址 | <https://github.com/CrzKn/daily_work_todo> |

版本号以 `pom.xml` 为准，前端 `package.json` 中的 `version` 不参与发布流程。

---

<div align="center">

发现 Bug 或有功能建议？欢迎提交 [Issue](https://github.com/CrzKn/daily_work_todo/issues)。

[返回顶部](#daily-work-todo)

</div>
