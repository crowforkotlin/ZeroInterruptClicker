# ZeroInterruptClicker v2.5.7 第三轮：剩余缺陷修复、兼容/Root 验证与发布记录

- 日期：2026-12-20
- 版本：v2.5.7（versionCode 28，基于 v2.5.6 / `01aed02`）
- 模拟器环境：
  - Android 15 x86_64 AVD `evilo_api35`（1080x2400 @420dpi，Shizuku v13.6.0 分别以 shell UID 2000 与 root UID 0 启动验证）
  - Android 9 x86_64 AVD `zi_api28`（新建；`wm size/density` 640x1280 @280 紧凑布局验证）
- 证据：`build/ui-audit/screenshots/174–183`、`build/ui-audit/progress-round3.md`
- 前两轮报告：`docs/audit/2026-12-20-ui-functional-audit.md`、`docs/audit/2026-12-20-round2-release.md`

## 1. 本轮修复与补完

| ID | 类型 | 内容 | 落点 |
|---|---|---|---|
| R3-01 | 缺陷修复 | **悬浮胶囊遮挡目标自动避让**（AUD-14）：新增纯几何避让算法；开始运行、切换方案、运行时拖动胶囊结束若胶囊与启用目标（含展开子方案目标）重叠，自动移动到最近的不遮挡位置并持久化；空闲时拖动遮挡则提示「悬浮胶囊遮挡锚点，运行时将自动避让」；自动避让时提示「悬浮胶囊已自动避让目标位置」 | 新增 `overlay/ControlBarLayoutMath.kt`；`OverlayWindowManager.ensureControlBarAvoidsPoints/hasControlBarOverlap`；`MacroPlaybackController.Host.avoidControlBarOverlap`（`startClicking`/`startQuickTriggerPreset` 进入注入前调用）；`OverlayService` 实现、`replaceTargetsWithActivePreset` 与 `onDragEnd` 联动 |
| R3-02 | 提示/能力修正 | **录屏隐身**：实测 Android 15 上无论 Shizuku 以 shell UID 2000 还是 root UID 0 启动，悬浮窗/锚点均能真实从 `screencap` 中消失（窗口仍存在）；移除「需连接 Root 通道生效」的误导提示，统一为「已开启录屏隐身：录屏与截屏将隐藏悬浮窗与锚点」；失败日志改为「当前通道或系统版本可能不支持该能力」 | `ui/MainViewModel.kt`、`overlay/OverlayCapturePrivacyHelper.kt` |
| R3-03 | 功能补齐 | **录制预览倍速范围**：`录宏`/`录制` 预览的播放倍速 chip 由单行 0.5x–2x 扩展为两行 8 档 `0.25x/0.5x/0.75x/1x/1.5x/2x/3x/4x`，与方案页滑杆及 `RawMacroCodec.MIN/MAX_SPEED_MULTIPLIER` 一致 | `overlay/MacroRecordOverlay.kt`（两处预览构建器） |
| R3-04 | 代码健康/Lint | lint 警告 140 → 95：为全部 adaptive-icon 添加 `<monochrome>` 层（复用 `ic_launcher_monochrome`）；删除确认无引用的 25 个资源文件（`colors.xml` 10 个颜色、8 个未用 drawable、6 组未用 `*_themed` mipmap 及 night/v33 变体）；修复 Compose `ModifierParameter` 命名/顺序 4 处；`AnchorPointView` onDraw 颜色常量/虚线/FontMetrics 预分配（消除 DrawAllocation）；`MaxHeightScrollView` 补 `(Context)` 构造；`OverlayService` 移除冗余 `SDK_INT >= O` 判断。尝试合并 `mipmap-anydpi-v26` 到 `mipmap-anydpi` 时 AAPT 无法解析 adaptive-icon 导致资源缺失，已回退（保留 2 条 ObsoleteSdkInt 警告） | 资源目录、`CommonComponents.kt`、`LogDiagnosticsSection.kt`、`PresetsTab.kt`、`AnchorPointView.kt`、`MacroRecordOverlay.kt`、`OverlayService.kt` |
| R3-05 | 无障碍 | 悬浮胶囊按钮补动态 `contentDescription`（开始/停止运行、冻结中状态、切换方案第 x/共 y 个、添加/删除锚点、锁定/解锁、冻结/解冻、展开/收起工具、贴边收起方向、展开悬浮窗）；`AnchorPointView` 补锚点编号/手势类型/启用/锁定/运行中状态描述；`PresetTriggerBubbleView` 补触发键名称与运行状态描述 | `overlay/ControlBarView.kt`、`overlay/AnchorPointView.kt`、`overlay/PresetTriggerOverlay.kt` |
| R3-06 | 单测 | 测试 26 → **45**：新增 `ControlBarLayoutMathTest`（7 个几何用例）、`PresetTreeTest`（4 个树结构用例）；`ClickConfigStoreTest` 新增单/批量 JSON 导入、导入导出往返、脚本（模板与自定义+非法）、删除级联冻结子方案、重命名子方案、快捷触发配置默认值/持久化、坐标跨分辨率 remap 等 8 个用例 | `app/src/test/java/com/zerointerrupt/clicker/**` |

## 2. 深度验证结果

| 项 | 结果 |
|---|---|
| **控制胶囊避让** | Android 15：将胶囊拖到 JT 目标 (100,200) 上方 → 提示「悬浮胶囊遮挡锚点，运行时将自动避让」（截图 176）；通过 RPC `start` 开始运行 → 胶囊从 `[32,15][169,452]` 自动移到 `[242,42][379,479]`，提示「悬浮胶囊已自动避让目标位置」（截图 177b），目标不再被遮挡，原生引擎正常执行并自动完成 |
| **录屏隐身（UID 2000 / UID 0）** | Shizuku 以 shell 启动（UserService UID 2000）：开启后 `screencap` 中悬浮胶囊与锚点不可见（截图 174，窗口数仍为 3），关闭后重新可见（截图 175）；root 启动（UID 0）同样有效 |
| **录制预览倍速 0.25x–4x** | `录宏` 预览显示两行 8 档 chip（截图 178）；选 `4x` 保存后存储 `playbackSpeed=4`，方案页显示「原始录宏 · 406ms · 4x」及「倍速 4x」角标 |
| **快捷设置磁贴全流程** | Lab「状态栏磁贴 → 添加」→ 系统弹窗「添加功能块」→「已添加到下拉快捷设置磁贴」；`cmd statusbar click-tile com.zerointerrupt.clicker/.QuickTileService` 两次切换：`overlayVisible` false→true（2 窗口）→false（0 窗口） |
| **Android 9（API 28）兼容性** | 新建 AVD `zi_api28` 安装 x86_64 debug 包：首页/方案/调校/实验室及首次向导、新增步骤对话框渲染正常；「录屏隐身」开关切换无崩溃（验证 API<29 守卫）；安装 Shizuku v13.6.0 并由 adb 启动 → 授权 →「已连接 (UID 2000)」；5 秒触控校准：API 28 无 `/dev/uinput` → 自动降级 Tier 2 UHID 创建 10 指虚拟设备，抓取 `event1 (qwerty2)`，不确认时 5s 自动回滚、倒计时内确认成功「已通过，零断触引擎就绪」；「立即开启悬浮窗」3 个悬浮窗口出现，全程无 FATAL |
| **Root 模式（Android 15 实验性）** | `-writable-system` + `adb remount` 在当前 AVD 上失败（`No remountable partitions were found` / `Could not allocate backing storage for overlays`）；改用测试性 root-manager 替身：SELinux permissive + bind-mount `/system/xbin` 到可访问目录，放置自编译测试 `su` 客户端连接 root 守护进程（模拟 Magisk `su` 的 stdin 脚本执行语义；AOSP 原生 setuid `su` 因 `untrusted_app` 执行限制与 seccomp SIGSYS 无法启动）。验证：向导 Root 模式「授权连接」→ RootHelper 脚本 UID 校验/权限授予/`pkill`/`setsid app_process64` 全部生效 → `RootMuxServerMain` 以 UID 0 运行（`touchmux_root`）；Path A `systemMain` 握手因 caller 未知失败后自动回退 Path B (`IActivityManager` / `IContentProvider.call` 反射) **握手成功**（日志 `Root TouchMux daemon active (uid=0, pid=2587)`）；界面显示「已连接 (UID 0)」「已就绪 · Root」；重新校准 5s 引擎初始化（backend=1，自检 5000ms）并在倒计时内确认成功；「立即开启悬浮窗」后 RPC `start` 输出 `TouchMux preset run completed automatically`（root 服务进程）；keyWatchLoop 正常监控音量键 |
| **其余回归** | Android 15 上日志删除撤销/导入导出/RPC/目标触发/音量键等上一轮功能在本轮构建中继续工作；45 个 JVM 单测、C++ host 测试、`lintDebug` 全部通过 |

## 3. 已知限制（记录在案）

- Root 模式验证基于模拟器内自建 root-manager 替身（真实 Magisk/KernelSU 的授权弹窗、su 策略差异未覆盖）；`-writable-system` 在 Android 15 模拟器镜像上不可用已记录。
- API 28 只做了 UI 兼容、Shizuku 连接、自检/UHID 引擎与悬浮窗打开；未在 API 28 上做完整的触摸注入/录制/目标触发回归。API 26/27 未单独测试。
- API 28 AVD 的 `wm size 1080x2400` 被系统钳制为 640x1280，使用 640x1280@280 紧凑尺寸验证，未覆盖 API28 平板布局。
- 悬浮胶囊拖拽避让仅在展开状态做运行时验证；收起态避让走同一几何算法并由单测覆盖。
- 无真机/厂商设备验证；仍保留 95 条 lint warning（UseKtx、SetTextI18n、PrivateApi、GradleDependency 等固有或非功能性项）。

## 4. 变更文件

- 新增：`overlay/ControlBarLayoutMath.kt`、`app/src/test/.../ControlBarLayoutMathTest.kt`、`app/src/test/.../PresetTreeTest.kt`、`docs/audit/2026-12-20-round3-release.md`
- 修改：`overlay/OverlayWindowManager.kt`、`overlay/OverlayService.kt`、`overlay/MacroPlaybackController.kt`、`overlay/ControlBarView.kt`、`overlay/AnchorPointView.kt`、`overlay/PresetTriggerOverlay.kt`、`overlay/MacroRecordOverlay.kt`、`overlay/OverlayCapturePrivacyHelper.kt`、`ui/MainViewModel.kt`、`ui/tabs/PresetsTab.kt`、`ui/components/CommonComponents.kt`、`ui/components/LogDiagnosticsSection.kt`、`app/src/test/.../ClickConfigStoreTest.kt`、`README.md`
- 资源：`res/mipmap-*/ic_launcher*.xml` 增加 `<monochrome>`；删除 25 个确认未引用资源文件
- 发布：`app/build.gradle.kts`（versionCode 28 / versionName 2.5.7）

## 5. 发布流程记录

- 产物：`bash scripts/package-release.sh v2.5.7` → `build/release-apks/ZeroInterruptClicker-v2.5.7.apk`、`-arm64-v8a.apk`、`-x86_64.apk`
- 最终验证：`./gradlew :app:testDebugUnitTest :app:assembleDebug :app:assembleRelease :app:lintDebug` 通过；C++ host coord 测试通过；Android 15 模拟器 Release 包冒烟通过
- 提交、tag `v2.5.7`、推送 main 并监控 GitHub Actions 发布 Release，核对三个 APK 资产并补充 Release notes

## 6. 发布后修复（v2.5.8）

- 现象：切换方案后（或解锁/刷新设置重新挂载锚点时），锚点窗口被重新 addView 后位于悬浮胶囊窗口之上；当锚点与胶囊按钮重叠（例如切换方案后目标恰在胶囊下，或把胶囊拖到目标上），点击「启动」会先命中锚点窗口并弹出「手势 #N」微调面板，而不是开始运行。
- 根因：`AnchorManager.attachAllAnchors()/attachSingleAnchor()` 重新挂载锚点窗口后未恢复控制栏置顶（`bringControlBarToFrontIfNeeded()` 仅覆盖少量路径）。
- 修复：`AnchorManager` 记录实际新增窗口并在 `attachAllAnchors`/`attachSingleAnchor` 结束后调用 `windowHelper.bringControlBarToFrontIfNeeded()`，保证控制栏始终位于锚点之上；配合既有运行期点击穿透与胶囊自动避让，重复点击启动可正常开始连点。
- 验证（Android 15 模拟器）：复现路径（打开悬浮窗 → 切换方案 preset_6→preset_3 → 拖胶囊覆盖锚点 → 点击启动）修复前弹出微调面板且 `clickingRunning=false`；修复后窗口顺序为 胶囊 #5 → 锚点 #6 → 销毁层 #7，点击启动后胶囊自动避让（[238,1680]→[32,1680]）、`clickingRunning=true`、播放期间无微调面板窗口；45 个 JVM 单测与 `lintDebug` 通过。

## 7. 发布后二次修复（v2.5.9：点击启动后弹出「手势 #N」面板的真正根因）

- 用户澄清复现：在悬浮窗直接点击「开始/启动」按钮，播放刚开始就会突然弹出（最后一个添加/选中的）手势锚点的微调面板「手势 #N」。不需要切换方案，也不需要胶囊与锚点重叠。
- 复现（Android 15 模拟器 + v2.5.8 构建）：`auto_lock_on_start=false`，悬浮窗显示 3 个锚点（含最后通过 + 添加的 #3）。引擎已预热（上一轮运行时未释放硬件）时点击开始，50ms 内即出现 `672xwrap` 的 AnchorTunePanel 窗口（`isVisible` 由 false→true），面板标题为某个锚点（如「手势 #2 (451, 1146)」），随后后续注入点击还会命中面板 UI 把「手势类型」下拉菜单点开；RPC 停止后锚点恢复可触摸、面板仍残留。
- 根因：`MacroPlaybackController.startClicking()` 在 `enterInjectionClickThrough()` 中调用 `AnchorManager.setRuntimeClickThrough(true)` 给锚点加 `FLAG_NOT_TOUCHABLE`，但 `WindowManager.updateViewLayout()` 只改写 ViewRootImpl 的 LayoutParams，真正 relayout/更新 InputDispatcher 可触摸区域要等下一帧 traversal（实测 logcat 中 WindowManager 的 NOT_TOUCHABLE 告警在点击后 ~5–100ms 才出现）；而 `startClicking()` 紧接着就在 IO 线程调用 `ShizukuController.startClicking()`，预热后的原生 TouchMux 引擎会立即注入第一批点击（CONCURRENT 模式同时点击所有启用目标）。这些注入点击恰好落在锚点坐标上（锚点本来就覆盖在目标位置），此时锚点窗口在 InputDispatcher 中仍可触摸，于是被 AnchorPointView 当作真实点击 → `handleAnchorTap` → `showOrUpdateTunePanel(forceShow=true)` 弹出微调面板。引擎冷启动时需要重新 grab 硬件（约 300–500ms），标志已生效，因此首次启动常不中招，连续启动时几乎必现。第四轮的“锚点窗口 z 序高于控制栏”修复解决的是点击按钮被锚点窗口拦截的另一问题；本次是注入点击命中锚点，与 z 序无关。
- 修复：
  1. `AnchorManager.setRuntimeClickThrough()` / `applyAnchorTouchability()` 返回是否真的改动了窗口标志；`OverlayWindowManager.dismissTunePanel()` 返回是否移除面板；`MacroPlaybackController.enterInjectionClickThrough()` 返回 bar 避让移动 / 面板移除 / 锚点点击穿透标志是否有任一变更。
  2. 新增 `OverlayWindowManager.runAfterOverlayInputConfigCommitted(action)`：有窗口变更时，先通过 `ViewTreeObserver.registerFrameCommitCallback`（API 29+；旧版本用两次 `postOnAnimation`）等待下一帧提交完成，再延时 32ms 让 InputManagerService 的 `setInputWindows` 生效后才启动注入协程；200ms 超时兜底防止挂死；无变更（锁定模式锚点已移除、连续切换方案时锚点创建即为 NOT_TOUCHABLE）则立即启动，不增加额外延迟。`startClicking()` 与 `startQuickTriggerPreset()` 均接入；`stopClicking()` 期间 `runSessionSeq` 校验仍会取消迟到的启动。
  3. 防御性加固：`AnchorManager.handleAnchorTap/handleAnchorDragMove/handleAnchorDragFinish` 在 `runtimeClickThrough || host.isClicking` 时直接忽略，避免任何注入触摸或竞态误开微调面板/误拖锚点；空闲状态下锚点点击/拖拽行为不变。
  4. 停止路径加固：`MacroPlaybackController.stopClicking()` 改为在 IO 线程确认引擎停止（含 `clickEngineMutex` 内二次 stop）后，再回到主线程调用 `exitInjectionClickThrough()` 恢复锚点可触摸。修复「冷启动原生引擎初始化期间用户已点停止，引擎启动完成后仍会短暂注入，而锚点已提前恢复可触摸 → 停止后才弹出微调面板」的竞态（发布冒烟时复现 2 次）。
- 验证（Android 15 模拟器，修复后 debug 包覆盖安装原 v2.5.8）：
  - 预热引擎后连续 8 次点击「开始」（锚点与胶囊重叠在启动位置）：每次都 `clickingRunning=true`、播放期间无 `672xwrap` 面板窗口、锚点保持 NOT_TOUCHABLE、RPC 停止后锚点恢复可触摸且无残留面板；修复前同场景第 1–5 次连续启动均弹面板。
  - 回放开始前先点锚点打开面板，再点「开始」：面板被移除，播放期间及停止后均不再弹出。
  - 空闲状态点击锚点 1/锚点 3 仍能正常打开对应微调面板；通过 + 添加新锚点后立即点击开始也不弹面板。
  - 点击开始后立即 RPC 停止 4 次：无残留面板、状态正确。
  - 冷启动（停止悬浮窗释放引擎后再打开）：点开始后 120ms 内立即停止 4 次，均无残留面板，停止后锚点恢复可触摸；预热状态 3 次快速开始/停止循环正常。
  - `./gradlew :app:testDebugUnitTest :app:lintDebug` 通过（45 单测，0 lint error）。
  - 发布冒烟（v2.5.9 release x86_64 包，Android 15 模拟器）：versionCode 30 / versionName 2.5.9；连续开始/停止无面板、状态正确。
