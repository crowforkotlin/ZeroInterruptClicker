# ZeroInterruptClicker v2.5.5 UI / 功能审计与修复报告

- 日期：2026-12-20
- 基线提交：`a4b837f`（main，versionName 2.5.5 / versionCode 26）
- 验证设备：本地 AVD `evilo_api35`（Android 15 / x86_64 / 1080x2400 @420dpi，KVM，无窗口启动）
- 特权环境：模拟器内安装官方 Shizuku v13.6.0 并由 adb 启动（先 shell UID 2000，后 root 模式各验证一轮）；未触碰局域网 Pixel 5 真机
- 证据目录：`build/ui-audit/`（134 张截图、UI dump、模拟器日志）；驱动脚本 `scripts/audit/ui_audit.py`
- 代码状态：工作区已含本次修复（未提交 git）

## 1. 结论摘要

- 基线构建、单测、Release APK、C++ host 测试均通过；`lintDebug` 基线失败（2 个 NewApi Error），修复后通过。
- 完成 5 个 Tab、首启向导、14+ 弹窗、悬浮胶囊三态、锚点、微调面板、连招录制/回放、快捷触发、RPC 接口、深/浅色、手机/平板/小屏/字体 1.3 的逐项截图与交互验证。
- 发现 1 个 **P0/P1 级功能回归**（v2.5.5 默认关闭自动上锁后，运行期间未锁定锚点会拦截并改写注入点击，导致点击无法穿透、方案坐标/开关被误改）并修复；同时修复 7 个中低级别缺陷，新增 1 项功能（清空日志），清理 1 个死设置，更新 README。
- 修复包含 2 个新增 JVM 单测（共 23 个），全部通过；修复后 Debug/Release 包均重新在模拟器复验。

## 2. 基线（修复前）

| 检查项 | 命令 | 结果 |
|---|---|---|
| JVM 单测 | `./gradlew :app:testDebugUnitTest` | 21/21 通过 |
| Debug / Release | `./gradlew :app:assembleDebug :app:assembleRelease` | 成功（debug 3 包，release 3 包） |
| Lint | `./gradlew :app:lintDebug` | **失败**：`OverlayCapturePrivacyHelper.kt:179`、`TouchMuxUserService.kt:1664` NewApi Error |
| C++ host 测试 | `g++ -std=c++17 -Iapp/src/main/cpp app/src/main/cpp/tests/coord_transform_test.cpp && ./a.out` | 通过 |

## 3. 缺陷台账

| ID | 级别 | 模块 | 问题与根因 | 修复 | 回归证据 |
|---|---|---|---|---|---|
| AUD-01 | **P0/P1** | 悬浮窗 / 注入 | v2.5.5（`c63cf38`）把「运行后自动上锁」默认改为关闭，并把注入前锁定改为仅 `autoLockOnStart=true` 才执行。默认配置下点运行，未锁定的 `AnchorPointView` 窗口（`touchable=true`）与微调面板会拦截注入点击：实测 1 秒内自动弹出「手势 #1/#3」微调面板，点击不穿透；注入的滑动/长按被当成拖拽，直接改写方案坐标与开关（方案 2 的坐标被改到 778,1200、步骤 1 被关闭）。原代码注释已写明未锁定时高频点击会 spam WindowManager 直至 UI 卡死 | `AnchorManager` 增加 `setRuntimeClickThrough`：运行期间对未锁定锚点动态加 `FLAG_NOT_TOUCHABLE`（不改锁状态、不改可见性），停止后恢复触摸；`MacroPlaybackController` 在 `startClicking` / `startQuickTriggerPreset` 进入点击穿透并关闭微调面板，在 `stopClicking` / 失败回滚 / `onClickingCompleted` / `onEmergencyUngrab` 恢复；`OverlayService` 实现 Host 新方法；调校页说明文案同步更新 | 修复前截图 `66-overlay-running.png`、`72-launcher-after-play.png`；修复后同条件运行：`dumpsys window` 显示锚点窗口 `fl=NOT_FOCUSABLE NOT_TOUCHABLE …`，停止后 `NOT_TOUCHABLE` 移除、点击锚点可再次弹出微调面板；桌面启动器场景下目标点击成功打开「图库」（`topResumedActivity=gallery3d`），无微调面板窗口；Release（R8）包复验同样通过，并成功跑完顺序 3 遍自动停止 |
| AUD-02 | P2 | 日志页 UI | 540dp 默认宽度下日志级别过滤 chip 行右侧被裁切（「debug」显示为「de」且被搜索按钮压住） | 减少 chip 横向内边距 12→10dp、间距 6→4dp、行间距 8→6dp | 截图 `129-logs-chips-fixed.png`，节点 `debug [795,281][888,323]` 完整可见 |
| AUD-03 | P2 | 调校 / 默认值 | 「恢复默认参数」得到「标准 60/24（12 CPS）」，而首次安装默认是「自定义 80/25（9.5 CPS）」，同一“默认”两套值，且重置内部把自定义值写成 80/25 却选中标准档 | `SettingsRepository.resetTuningDefaults` 改为 `TIER_CUSTOM` + `ClickTarget.DEFAULT_INTERVAL_MS/PRESS_DURATION_MS`（80/25），与首次安装一致 | 新增单测 `loadSettings_freshInstallUsesCustomDefaultsAndAutoLockOff`、`resetTuningDefaults_matchesFreshInstallDefaults`；模拟器复测重置后显示「自定义 80 ms / 25 ms / ≈9.5 CPS」 |
| AUD-04 | P2 a11y | 首页 | 主播放/关闭悬浮窗环形按钮为自绘 `Canvas + clickable`，无 contentDescription/role，TalkBack 与 uiautomator 只能读到下方文本 | `HeroWavyRingButton` 增加 `semantics { role=Button; contentDescription=… }`（按状态给出 初始化向导/停止连点/关闭悬浮窗/开启悬浮窗） | uiautomator 节点出现 `desc='开启悬浮窗' [262,783][819,1340] C Button` |
| AUD-05 | P3 UX | 方案页 | 顺序模式下已设置的「整套遍数」「倍速」在模式条无任何指示，只能重新点开弹窗确认 | `GrayActionPill` 支持角标；`循环`/`倍速` 在非默认值时显示角标（如 `循环 3`、`倍速 1.5x`；0 遍显示 `∞`；1 遍/1x 不显示） | 截图 `128-preset-badges.png`，节点出现独立 `循环`+`3`、`倍速`+`1.5x` |
| AUD-06 | P3 | 方案数据 | 滑动目标 UI 隐藏「设为触发目标区域」开关，但新步骤默认 `triggerTargetZone=true` 并写入导出 JSON；触发过滤只认 TAP/HOLD，数据与 UI 不一致 | `TargetEditDialog` 保存时仅 TAP/HOLD 保留该开关值，SWIPE/SUB_PRESET 归一为 false | 代码审查；编译与既有导出/导入单测通过 |
| AUD-07 | P3 构建 | Lint | `lintDebug` 基线 2 个 NewApi Error：`syncViewSurface` 的 `SurfaceControl.isValid` 与 `resolveSkipScreenshotFlag` 的 `SurfaceControl` 引用缺少显式 API 29 守卫（实际调用链已有守卫） | 两处补 `Build.VERSION.SDK_INT < Q` 早退守卫 | `./gradlew :app:lintDebug` 现为 BUILD SUCCESSFUL |
| AUD-08 | P3 代码清理 | 设置 | `proModeEnabled` 在 v2.4.4 重构后成为死字段（仅持久化与状态同步，无 UI 入口、无消费方） | 从 `ClickGlobalSettings`、存档读写、`MainUiState`、`MainViewModel` 移除（忽略旧 pref 键，兼容已有数据） | 编译通过、单测通过、模拟器启动正常 |
| AUD-09 | P3 诊断 | 日志 | 「抓诊断快照」混入大量 `EGL_emulation` / `BestClock` / JIT 编译行，淹没有效信息 | `AppLogStore.collectRecentLogcatTail` 过滤这三类噪声行 | 代码审查；诊断快照功能已在修复前验证可用 |
| AUD-10 | P3 文档 | README | 悬浮工具键描述为 `⚙微调 / ●录制 / ✕退出`，与实际 `+ / − / 🔒 / ❄ / ∧` 不符；实验室路径写成「实验室>版本号>硬件监控」；未说明自动上锁新行为 | 更新 README 悬浮窗交互、自动上锁/点击穿透说明、硬件监控路径、循环/倍速角标 | 文档修改 |
| NEW-01 | 功能 | 日志页 | 缺少一键清空日志（仅有抓快照、复制导出；`AppLogStore.clearAll()` 已存在但无入口） | Logs 右上角菜单新增「清空日志」（危险色，有日志时可点），调用 `AppLogStore.clearAll()` 并提示 | 截图/节点：清空后显示空态说明「暂无日志记录；…」 |
| AUD-11 | P3 未改 | 方案页 | 单方案删除为「立即删除 + snackbar 撤销」，无确认弹窗（批量删除有确认）；属现有交互设计 | 保留，记录在案 | 截图 `41`/`42` 已验证撤销可完整恢复 |
| AUD-12 | P3 未改 | 倍速弹窗 | 模型允许 0.25x–4x（`ClickTarget.MIN/MAX_SPEED_MULTIPLIER`），UI 仅提供 0.5x–2x | 保留（可能是刻意限制），列入 backlog | 截图 `27-preset-speed-dialog.png` |
| AUD-13 | P3 未改 | 悬浮窗 | 快捷触发键默认位置（normX 0.82, normY 0.42）在方案页会压住卡片「+ 添加」按钮；拖动后位置会持久化 | 保留，列入 backlog | 截图 `110-quicktrigger-enabled.png` |
| AUD-14 | P3 未改 | 悬浮窗 | 锚点/点击坐标若位于悬浮胶囊窗口正下方，注入点击会被胶囊窗口接收；当前仅靠用户移开胶囊规避（README 已加提示） | 保留，列入 backlog（可做自动避让/警告） | 代码分析（`getControlBarExcludeRect` 仅用于触发区，不用于回放） |
| AUD-15 | P3 未改 | RPC | `injectRpcTap/Swipe` 在原生引擎未运行且降级注入器未就绪时静默丢弃，但 AIDL 无返回，RPC 仍回 `ok:true` | 保留，列入 backlog | 代码审查（`TouchMuxUserService.kt:1157`） |

## 4. 已验证正常的行为

- **构建与包**：Debug/Release 三 ABI 包生成；Release 经 R8/资源压缩后在模拟器安装启动、RPC、Shizuku、原生触摸注入均正常。
- **首页**：`待初始化` → 点击环形按钮自动打开初始化向导；向导 Shizuku/Root 双页、逐项权限状态（悬浮窗/通知/省电策略）实时刷新；「去设置」触发系统忽略电池优化弹窗，允许后向导同步「已忽略电池优化」；Shizuku 未安装时内联提示；安装并启动 Shizuku 后授权弹窗、连接显示「已连接 (UID 2000)」。
- **5 秒触控校准**：真实 `EVIOCGRAB /dev/input/event2`，创建 `ZeroInterrupt_TouchMux` uinput 设备（backend=1），5.000s 超时自动回滚并释放；倒计时内确认 →「已通过，零断触引擎就绪」；可在向导内立即开启悬浮窗。
- **注入链路**：`getevent` 在 `/dev/input/event14` 观测到连点/滑动/抬起事件；顺序 3 遍 + 1.5x 倍速可自动跑完停止；锁定锚点后点击穿透到桌面图标（成功打开图库）。
- **悬浮窗**：胶囊三态（精简/工具展开/贴边收起）、锚点与滑动轨迹、微调面板（手势类型、节拍、循环次数、抖动、启用、完成）、加/删锚点按钮、播放/停止、触摸反馈与高亮；紧急释放日志（`已释放底层硬件独占并关闭引擎`）。
- **快捷触发**：启用「悬浮触发键」→ 悬浮胶囊；点按开始/停止点击（engineMode=1、clickingRunning 正确切换）；拖到底部销毁区可移除并更新状态；配置仅保留位置/样式。
- **连招录制**：FAB「录制」→ 录制就绪条 → 就绪 →「等待首次触屏」→ 通过 evdev 注入原始触摸后「录制中 1.7s / 已采 1 笔触控」→ 结束生成 4 步滑动、自动合并 3 处不断触；可改方案名/遍数/倍速/裁剪空白；保存生成方案 4；「录宏」入口共用同一覆盖层。
- **方案页**：新建（手动，键盘弹出时对话框上移不遮挡）、连点/滑动/长按三类步骤、坐标越界裁剪（5000→1079）、顺序/循环/倍速弹窗、步骤编辑、删除 + 撤销完整恢复、分组 G1 创建/卡片标记、冻结方案雪花 + snackbar、批量导入（自动带入剪贴板 JSON）/导出、搜索与空态、长按/点击等。
- **调校页**：档位切换与 CPS 计算（80+25→9.5，60+24→12）、滑杆/开关/禁用态、恢复默认、持久化；自动上锁开启路径（运行时锚点窗口移除、无微调面板拦截）。
- **实验室**：主题（跟随/深/浅，深浅色各 Tab 截图正常）、动态取色、桌面图标模式切换（`LauncherDarkAlias` 启用、`resolve-activity` 返回正确别名，已还原系统模式）、状态栏磁贴、检查更新（真实请求 GitHub Releases：当前已是最新 v2.5.5）、日志捕获开关使底部导航动态出现「日志」Tab、日志等级、RPC 接口桥（127.0.0.1:27183）、硬件监控刷新/槽位矩阵。
- **RPC**：非法 JSON、缺 token、错误 token、未知指令、缺坐标、70KB 超长行、二进制乱码均正确拒绝；ping/status/tap 正常；单连接多请求；`am broadcast` 错误 token 记录 `Rejected RPC broadcast: invalid token.`，正确 token TAP 生效。
- **持久化**：强制停止/重启（含模拟器重启）后方案、冻结、分组、步骤、模式、循环、倍速、主题、活跃方案、日志捕获开关全部保留。
- **响应式**：720x1280@320 小屏、2560x1600@320 平板横屏（NavigationRail 与方案页双栏/调校页双栏）、字体缩放 1.3 下布局无溢出崩溃；坐标按归一化值随分辨率重映射（356,1901 ↔ 237,1013）。
- **无崩溃**：上述全流程 logcat 未出现 `FATAL EXCEPTION`/ANR。

## 5. 环境限制与未验证项

- **Android 8/9 真机**：AUD-07 仅通过静态守卫与 lint 验证，未在 API 26–28 设备实测 `SurfaceControl` 相关分支。
- **Root 鉴权模式（`RootMuxServerMain`）**：模拟器为 userdebug，`su` 二进制仅 root/shell 组可执行，应用进程无法调用 `su`，未能通过 UI 验证「Root 模式 → 授权连接」完整链路；但把 Shizuku 服务端以 root 启动后，UserService 以 UID 0 运行、原生引擎与注入均验证通过。
- **真机 / 物理触屏**：未操作 `192.168.10.4:5555`（Pixel 5）。联想/华为等厂商的 `EVIOCGRAB`/uinput/uhid 兼容性、真实多指并发手感、录屏隐身（`SKIP_SCREENSHOT`）与通知栏/磁贴交互未在真机验证。
- **Shizuku 无线调试配对流程**：未测（直接用 adb 启动脚本）。
- **辅助功能**：仅修正首页主按钮语义；其余自绘 View（悬浮锚点/胶囊）未做 TalkBack 全量验证。

## 6. 建议后续（backlog）

1. 为悬浮窗回放增加「控制胶囊避让」：目标坐标落入胶囊矩形时提示或跳过（AUD-14）。
2. 倍速弹窗补齐 0.25x / 3x / 4x 或收紧模型常量（AUD-12）。
3. 调整快捷触发键默认位置到右侧中上空白区，避免压住「添加」（AUD-13）。
4. `injectRpcTap/Swipe` 返回实际投递结果（AUD-15）。
5. 引入 Compose 仪器测试（回归方案增删、模式切换、日志过滤），目前仅 JVM 单测 23 个。
6. 删除单方案可考虑二次确认或统一批量确认策略（AUD-11）。

## 7. 复现与验证命令

```bash
# 构建 / 单测 / lint / C++ host 测试
./gradlew :app:testDebugUnitTest :app:assembleDebug :app:assembleRelease :app:lintDebug
g++ -std=c++17 -Wall -Wextra -Iapp/src/main/cpp \
  app/src/main/cpp/tests/coord_transform_test.cpp -o build/ui-audit/coord_transform_test \
  && ./build/ui-audit/coord_transform_test

# 模拟器（headless）
$ANDROID_HOME/emulator/emulator -avd evilo_api35 -no-window -no-audio -no-boot-anim \
  -gpu swiftshader_indirect -no-snapshot -memory 2048

# 安装 + 授权 + 启动 Shizuku（模拟器）
adb install -r app/build/outputs/apk/debug/app-x86_64-debug.apk
adb shell appops set com.zerointerrupt.clicker SYSTEM_ALERT_WINDOW allow
adb shell pm grant com.zerointerrupt.clicker android.permission.POST_NOTIFICATIONS
D=$(dirname $(adb shell pm path moe.shizuku.privileged.api | sed 's/package://'))
adb shell "$D/lib/x86_64/libshizuku.so"

# 审计驱动脚本（截图 / 节点 / 点击 / logcat 检查）
python3 scripts/audit/ui_audit.py shot 127-fix-run-launcher
python3 scripts/audit/ui_audit.py nodes
python3 scripts/audit/ui_audit.py tap 方案
python3 scripts/audit/ui_audit.py logcat-check
```

## 8. 本次变更清单

- `overlay/AnchorManager.kt`：运行时点击穿透开关与窗口触摸标志切换。
- `overlay/MacroPlaybackController.kt`：开始/停止/失败/完成/紧急释放时进入/退出点击穿透，关闭微调面板。
- `overlay/OverlayService.kt`：Host 新增 `setAnchorsRuntimeClickThrough` / `dismissTunePanel`。
- `overlay/OverlayCapturePrivacyHelper.kt`、`shizuku/TouchMuxUserService.kt`：API 29 守卫，消除 lint Error。
- `data/SettingsRepository.kt`：恢复默认参数与首次安装对齐。
- `model/ClickTarget.kt`、`ui/MainUiState.kt`、`ui/MainViewModel.kt`：移除死设置 `proModeEnabled`。
- `ui/tabs/TuningTab.kt`：自动上锁说明文案。
- `ui/tabs/LogsTab.kt`：过滤 chip 尺寸、清空日志菜单。
- `ui/tabs/PresetsTab.kt`：循环/倍速角标。
- `ui/tabs/HomeTab.kt`：主按钮无障碍语义。
- `ui/components/CommonComponents.kt`：滑动/子方案步骤的 `triggerTargetZone` 归一。
- `logging/AppLogStore.kt`：诊断快照过滤噪声。
- `README.md`：文档与实现对齐。
- `app/src/test/java/com/zerointerrupt/clicker/model/ClickConfigStoreTest.kt`：新增默认值与恢复默认测试。
- 新增 `scripts/audit/ui_audit.py`：ADB 审计辅助脚本。
