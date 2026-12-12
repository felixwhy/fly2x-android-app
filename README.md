# Fly2x 指标同步（Android）

个人专用的手机指标同步 App：每天把「昨天」的屏幕使用时长同步到 [fly2x.com](https://fly2x.com) 的生活指标看板；健康指标仅支持手动补录。

- 机型目标：Redmi K80 / HyperOS / Android 16（minSdk 26，targetSdk 36）
- 技术栈：Kotlin + Jetpack Compose（Material 3）、DataStore、OkHttp
- **没有任何后台定时任务**：不引入 WorkManager / AlarmManager / 前台服务

---

## 一、同步规则（重要）

| 场景 | 行为 |
| --- | --- |
| 每天 08:00 后第一次打开 App | 先读服务器「昨天」已有的指标，**只补传缺失的 key**；已有数值与备注一律不覆盖 |
| 同一天再次打开 | 不再自动检查（当天成功检查后会记录标记） |
| 检查失败（网络 / 权限 / 未配置） | 不记录标记，下次打开自动重试 |
| 本机时间早于 08:00 | 不做任何自动动作，仪表盘提示「8:00 后自动检查」 |
| 手动点「同步所选日期数据」（08:00 后） | **全量覆盖上传**仪表盘当前选中日期的数据，同步后保留所选日期，可与自动补传互补 |
| 手动补录 / 保存并同步 | 按仪表盘所选日期读取、保存和上传，不自动切换日期 |
| 切换日期 / 刷新 / 同步完成 | 查询服务器该日的屏幕时间记录数，并在「同步状态」显示；未配置或查询失败时显示提示，不当作 0 条 |
| 手动点同步（早于 08:00） | 弹窗说明本机日期与服务器（UTC）日期的差异，**直接取消，不提供强制同步** |
| 只同步哪一天 | 自动补传只同步本机时区的「昨天」；手动同步支持仪表盘所选日期（昨天及之前 6 天），不提供同步当天 |

> 为什么有 8 点门槛：网站接口校验 `date <= 服务器今天`，而服务器时区是 UTC。北京时间 00:00–08:00 时服务器还是「前一天」，这时上传昨天的数据可能被拒绝。8 点后本机与服务器日期一定一致。

---

## 二、环境与构建

本工程在以下环境验证过工具链匹配（本机已安装）：

| 组件 | 版本 | 说明 |
| --- | --- | --- |
| Android Studio | 2026.2.1（Rabbit 1） | 支持 AGP 7.1–9.4 |
| 内置 JDK | JBR 25.0.3 | Gradle 9.x 支持在 JDK 25 上运行 |
| Android SDK Platform | API 37.0 | `compileSdk = 37` |
| SDK Build Tools | 36.0.0 | AGP 9.4 默认版本 |
| Gradle | 9.6.0 | 由 `gradle/wrapper/gradle-wrapper.properties` 指定 |

构建步骤：

1. Android Studio 打开本目录（`d:\github\fly2x-android-app`）。如果提示找不到 SDK，Project Structure → SDK Location 选择 `C:\Users\<你>\AppData\Local\Android\Sdk`（Studio 会自动写入 `local.properties`）。
2. 首次 Sync 会下载 Gradle 9.6.0 与依赖（约几百 MB），需能访问 `services.gradle.org`、`dl.google.com`、`repo.maven.apache.org`。
3. `Build → Build Bundle(s) / APK(s) → Build APK(s)`，产物在 `app/build/outputs/apk/debug/app-debug.apk`。
4. 把 APK 传到手机安装（或开 USB 调试后 `adb install`）。
5. 打 release 包（`Generate Signed Bundle(s) / APK(s)` 或 `gradlew assembleRelease`）：根目录存在 `keystore.properties` 且配置了正式密钥时用正式签名；没有时自动回退 debug 签名。产物始终是 `app/build/outputs/apk/release/app-release.apk`（约 1.7 MB，已开 R8 裁剪）。

> **签名密钥必须备份**：`keystore/fly2x-release.p12` 与 `keystore.properties` 都不入库，请一起离线备份。丢失后无法再给已安装版本升级，只能卸载重装；从 debug 签名包切换到正式签名包时也需要先卸载一次（会清空本地配置与补录数据）。

**Gradle wrapper**：仓库已包含 `gradlew`、`gradlew.bat`、`gradle/wrapper/gradle-wrapper.jar` 与 `gradle-wrapper.properties`（Gradle 9.6.0）。如果本地 wrapper 文件缺失，可在项目根目录执行 `powershell -ExecutionPolicy Bypass -File .\tools\init-wrapper.ps1` 自动重新生成。

### GitHub Actions 自动构建

推送到 `main`、提交 PR 或手动触发 workflow_dispatch 时，`.github/workflows/build-apk.yml` 会执行 `:app:assembleRelease`，并把 APK 作为 Artifact 上传。默认不配置签名 Secrets 时使用 debug 签名，方便直接安装测试。

打 `v*` tag（例如 `v1.0.0`）时，工作流会先校验 tag 与 `app/build.gradle.kts` 中的 `versionName` 一致，再把 APK 上传到同名的 GitHub Release。普通 push 到 `main` 只更新 Artifact，不会创建 Release。每次发版还要递增 `versionCode`，否则 Android 不允许覆盖安装升级：

```bash
git tag -a v1.0.0 -m "Release v1.0.0"
git push origin v1.0.0
```

如需 CI 产出正式签名包，在 GitHub 仓库 `Settings → Secrets and variables → Actions → New repository secret` 添加两个 Secret：

| Secret 名称 | 内容 |
| --- | --- |
| `KEYSTORE_BASE64` | `keystore/fly2x-release.p12` 的 Base64 文本 |
| `KEYSTORE_PROPERTIES_BASE64` | `keystore.properties` 的 Base64 文本 |

在项目根目录用 PowerShell 生成并复制：

```powershell
[Convert]::ToBase64String([IO.File]::ReadAllBytes("keystore\fly2x-release.p12")) | Set-Clipboard
[Convert]::ToBase64String([IO.File]::ReadAllBytes("keystore.properties")) | Set-Clipboard
```

`keystore.properties` 中的 `storeFile` 保持为 `keystore/fly2x-release.p12`；这两个 Secret 一旦配置，后续 CI 构建会自动使用正式签名。

**如果提示缺少 SDK Platform 36/37**：本工程用 API 37 编译、target 36；在 `SDK Manager → SDK Platforms` 勾选 Android 16 (API 36) 与 Android 17 (API 37) 安装即可。

---

## 三、首次配置

### 1. 在网站创建 API Token

1. 登录 fly2x.com → 用户面板 →「个人资料 → API 令牌」。
2. 名称填 `redmi-k80-sync`。
3. **作用域必须同时勾选 `life:read` 与 `life:write`**（自动补传需要读服务器已有数据）。
4. 过期时间建议选「永不过期」。
5. 创建后复制明文 Token（只展示一次）。

### 2. 在 App 里填写

设置页 → 服务连接：

- 服务地址：`https://fly2x.com`（可省略 `https://`，App 会自动补全）
- API Token：粘贴上一步的 Token
- 点「测试连接」：成功会显示可用指标数量与昨日已有记录数

### 3. 包名 → 指标映射

默认预置（与网站种子数据一致）：

| 名称 | 包名 | 指标 key |
| --- | --- | --- |
| 屏幕总时长 | `__screen_total__`（伪包名） | `screen_time_total` |
| 知乎 | `com.zhihu.android` | `screen_zhihu` |
| 哔哩哔哩 | `tv.danmaku.bili` | `screen_bilibili` |
| 小红书 | `com.xingin.xhs` | `screen_xiaohongshu` |
| Twitter | `com.twitter.android` | `screen_twitter` |

要统计微信、抖音等，需要先在网站后台「指标」里新建私有指标（例如 key `screen_wechat`、单位 `min`），再回到 App 新增一行「包名 → key」。

新增映射时两列都提供下拉菜单：

- **应用**：列出本机有桌面图标、且当前没有被其它映射使用的应用（点选后自动填名称）；「屏幕总时长」作为伪包名单列。
- **网站指标**：列出服务器指标里当前没有被其它映射使用的数值型指标（屏幕类排在最前），显示「名称 / key · 单位」。
- 两列仍可手动输入（例如通过 `adb shell pm list packages` 查到没有桌面图标的包名）。
- 指标列表来自 `/api/v1/metrics` 缓存；如果下拉是空的，先点「测试连接」刷新一次。

> 映射里填了服务器上不存在的 key，App 会在本地跳过并提示，不会导致整批上传失败。

### 4. 权限

- **使用情况访问权限**：设置页「去授权」跳转系统列表，找到本 App 打开。
- **电池优化**：设置为「无限制」可减少系统回收；本 App 没有定时任务，只影响「打开即同步」的可靠性。

---

## 四、数据口径

| 指标 | 来源 | 说明 |
| --- | --- | --- |
| `screen_time_total` | UsageStatsManager | 所选日期各应用前台区间之和（分钟），跨零点区间截断到查询区间 |
| `screen_*` | UsageStatsManager | 指定包名的前台时长（整分钟） |
| `steps` | 手动补录 | 步数 |
| `sleep_hours` | 手动补录 | 睡眠时长（小时，两位小数） |
| `sleep_quality` | 手动补录 | 睡眠质量评分 |
| `exercise_minutes` | 手动补录 | 运动时长（分钟） |
| `calories_burn` | 手动补录 | 消耗热量（千卡） |
| `resting_heart_rate` | 手动补录 | 静息心率（bpm） |
| `squats` | 锻炼页 | 深蹲次数 |
| `push_ups` | 锻炼页 | 俯卧撑次数 |

> 服务器上的字段可在设置页「包名 → 指标映射」卡片里的「锻炼指标字段」处修改，默认深蹲 `squats`、俯卧撑 `push_ups`；自定义 key 也会参与白名单校验，服务器上不存在时会被跳过。

锻炼页有独立的日期显示与前后切换，可向前选到 7 天前，向后可选到今天（默认仍是昨天）。数值一改动就保存到所选日期；切换日期后会按配置的锻炼指标 key 从服务器读取该日数值并显示。若当天有尚未同步的本地改动，页面会优先保留本地值并标注「本地数据 · 未确认已同步」；点「刷新」可强制用服务器值覆盖显示（本地记录本身不会被删除）。选择今天时，数值先保存到本地，上传仍受既有同步规则约束。

- **没有数据就不写**：某项采集不到（无权限、无记录、手环还没同步）时直接跳过，不会写入 0 污染看板。
- **手动值优先**：同一指标既手动填过、又有自动数据时，使用手动值，界面上标注「手动补录」。
- 上传的 `source` 固定为 `redmi-k80-sync`。
- **不写 `note` 字段**：网站写入是整行覆盖，不传 note 会清空网站已有备注，所以 App 默认不碰备注。

---

## 五、后端 API 契约（本 App 的实现依据）

- 认证：`Authorization: Bearer <token>`
- 读取指标：`GET /api/v1/metrics`（`life:read`）
- 读取记录：`GET /api/v1/life-entries?from=YYYY-MM-DD&to=YYYY-MM-DD&per_page=500`（`life:read`）
- 写入：`POST /api/v1/life-entries`（`life:write`）

**写入请求体必须是裸数组**（最多 100 条，App 自动分片）：

```json
[
  { "date": "2026-10-18", "metric": "screen_time_total", "value": 385, "source": "redmi-k80-sync" },
  { "date": "2026-10-18", "metric": "steps", "value": 9820, "source": "redmi-k80-sync" }
]
```

不要写成 `{"records": [...]}`：网站 `StoreLifeEntriesRequest::prepareForValidation()` 会把非 list 载荷当成单条记录再包一层，导致 `records.0.date` 校验失败（422）。

同一天重复提交同一指标是 **upsert 整行覆盖**；自动补传因此只提交服务器缺失的 key。

---

## 六、常见问题

| 现象 | 原因与处理 |
| --- | --- |
| 提示「令牌缺少 life:read 作用域」 | 到网站重新创建 Token，勾上 `life:read` + `life:write` |
| 422 校验失败 | 指标 key 在服务器不存在/被停用，或数值超范围；检查映射与网站指标列表 |
| 本地数据全是「未获取」 | 使用情况权限未授权；先授权，健康指标请用手动补录 |
| 08:00 前点同步被拦截 | 这是预期行为：服务器按 UTC 判定日期，8 点后本机与服务器日期才必然一致 |
| 自动补传没有发生 | 检查设置里开关、服务连接是否配置、是否早于 8:00、当天是否已检查成功 |
| 网站已有数值被改动 | 手动同步是全量覆盖；自动补传不会覆盖已有 key |

仪表盘：只展示屏幕使用表格；健康指标不再自动采集，只由手动补录提供。服务器屏幕时间条数统计所选日期的 `screen_*` 指标及已启用应用映射中的自定义指标。

日志：仪表盘底部保留最近 20 条记录（操作时间、数据日期、自动/手动、新建/更新/跳过、错误详情），点击可展开。旧日志未记录数据日期时会明确标注，不推测日期。

---

## 七、目录结构

```
app/src/main/java/com/fly2x/metrics/
├── Fly2xApp.kt / MainActivity.kt      # 入口；onResume 触发自动补传闸门
├── di/AppContainer.kt                 # 手写依赖容器
├── data/
│   ├── settings/                      # DataStore 配置、映射、指标白名单缓存
│   ├── manual/                        # 按日期的手动补录
│   ├── log/                           # 最近 20 条同步日志
│   ├── remote/                        # OkHttp API 客户端与错误映射
│   └── usage/                         # UsageStatsManager 采集
├── domain/                            # 记录组装、同步用例、8 点闸门
├── ui/                                # Compose 界面（仪表盘 / 锻炼 / 设置 / 手动补录）
└── util/                              # 日期、格式化、权限工具
```

---

## 八、已知限制

- 没有后台定时同步，必须「打开 App」才会自动补传（这是刻意设计）。
- 自动补传只同步昨天；手动同步可上传仪表盘所选日期的数据，日期范围限于昨天及之前 6 天。
- 屏幕总时长是「前台应用时长之和」，不是屏幕点亮时长；息屏、桌面无前台应用的时间不计入。
