# ZeroInterruptClicker v2.5.6 第二轮补完 / 深度验证与发布记录

- 日期：2026-12-20
- 版本：v2.5.6（versionCode 27，基于 v2.5.5 / `a4b837f`）
- 验证设备：本地 AVD `evilo_api35`（Android 15 / x86_64 / 1080x2400 @420dpi，KVM，无窗口）
- 特权环境：模拟器内官方 Shizuku v13.6.0，以 root 启动并授权（部分用例切换为「降级」后端验证无原生引擎路径）
- 证据：`build/ui-audit/`（截图 140–172、UI dump、日志）、`scripts/audit/ui_audit.py`、`build/ui-audit/progress*.md`
- 第一轮报告：`docs/audit/2026-12-20-ui-functional-audit.md`

## 1. 本轮补完与修复

| ID | 类型 | 内容 | 落点 |
|---|---|---|---|
| R2-01 | 功能补完 | **日志单条侧滑删除 + 撤销**：`LogSegmentedRow` 原有侧滑删除能力与 `AppLogStore.deleteEntry/restoreEntry` 此前无 UI 接线；现已接入日志列表，删除后弹出「已删除一条日志 / 撤销」snackbar | `LogsTab.kt`、`MainUiState.kt`、`MainViewModel.kt`（`ShowUndoDeleteLog`、`undoDeleteLog`）、`MainActivity.kt` |
| R2-02 | 功能补完 | **RPC 注入真实结果反馈**：`ITouchMuxService.injectRpcTap/injectRpcSwipe/setRpcHold` 改为返回 `boolean`；原生未运行且降级注入器不可用时返回 `false`；`ShizukuController.rpc*` 返回 AIDL 结果；JSON-RPC 失败时区分 `shizuku_not_connected` / `inject_unavailable` | `ITouchMuxService.aidl`、`TouchMuxUserService.kt`、`ShizukuController.kt`、`LocalRpcServer.kt` |
| R2-03 | 体验修复 | **快捷触发键默认位置**从 `normX=0.82, normY=0.42`（在方案页正好压住「+ 添加」）调整到 `0.84 / 0.78`（右下方安全区，不压卡片与 FAB；已保存旧配置不受影响） | `ClickTarget.kt`（`PresetQuickTriggerConfig` 与 `loadQuickTriggerConfig` 缺省值） |
| R2-04 | 清理 | 废弃 API 清理：`KeyboardArrowRight` → `AutoMirrored`（3 处）、CPS 格式化显式 `Locale.US`、`MacroRecordOverlay` 两处 `SOFT_INPUT_ADJUST_RESIZE` 加 `@Suppress("DEPRECATION")` | `CommonComponents.kt`、`TuningTab.kt`、`MacroRecordOverlay.kt` |
| R2-05 | 单测 | 新增 `GitHubUpdateCheckerTest`（版本号规范化与数值比较边界）及 `tuningTierSwitch_preservesCustomValues`；测试总数 21 → **26** | `app/src/test/...` |

## 2. 本轮实测并确认正常的功能

| 项 | 结果与证据 |
|---|---|
| 音量键双敲启停 | root `sendevent` 到 `KEY_VOLUMEDOWN` 节点（event1）：420ms 内双击 → `clickingRunning=true`、engineMode=1，且注入点击打开桌面图库；再次双击 → 停止；关闭「双敲音量减键」开关后双击无效 |
| 长按音量减 3s 紧急释放 | 连点过程中按住 3.4s：日志 `Emergency rollback triggered: KEY_VOLUMEDOWN held >= 3.0s! Releasing EVIOCGRAB.` → `TouchMux engineLoop exited cleanly and released EVIOCGRAB.`，状态复位（engineMode=0、clickingRunning=false、悬浮窗保留） |
| 目标区域触发（点击） | 被动 watcher 路径（降级后端）：锁定后点目标区域 → 启动/再点 → 停止；原生预武装引擎路径（Auto 后端 + EVIOCGRAB，经模拟器控制台注入真实硬件路径触摸）：同样正确启停 |
| 目标区域触发（长按） | 按住目标区域（不松开）→ 运行；松开 → 停止；降级 watcher 与原生引擎两条路径均验证 |
| 录屏隐身 | 开启后悬浮窗/锚点窗口仍存在（`dumpsys window` 3 个窗口），但 `screencap` 截图中完全不可见；关闭后截图重新出现悬浮窗与锚点（截图 148/149）。注：本轮以 root 启动的 Shizuku 使其生效；普通 UID 2000 Shizuku 仍按界面提示需 Root 通道 |
| 多指录制 → 树形方案 | evdev 注入双指并发手势 → 预览「2 笔原操作 · 共 5 步 · 生成 3 个并发子方案」；保存后主方案 `方案 8`（顺序，含 3 个 SUB_PRESET 步骤）与冻结子方案 `方案 8.1/8.2/8.3`（parent=preset_8）；冻结树弹窗正确显示并展开子方案（已冻结）；主方案回放时 `getevent` 在虚拟设备捕获 612 行/231 个位移事件/4 个 tracking id，并自动完成 |
| 原始录宏（录宏） | 录制条 → `Touch recording started` → 注入 1 笔滑动 → 预览「耗时 383ms · 1 笔原操作 · 4 个采样点 · 原始录宏 · 1080×2400」→ 保存为 `preset_7`（`isRawMacro=true`，raw 数据写入 `files/presets/raw_macros/`）→ 回放完成并触发实际注入（其坐标命中首页环形按钮并关闭了悬浮窗，侧面证实注入生效） |
| 脚本导入 / 非法脚本 | 「填入脚本示例」→ 创建 `脚本方案`（顺序，tap/hold/swipe 3 步，持久化正确）；输入 `badcmd 1 2` → snackbar「脚本语法或 JSON 格式无效，请检查后重试」 |
| JSON 导入 / 非法 JSON | 输入单方案 JSON（顺序、循环 2、倍速 1.5x、目标 (100,200)）→ 创建 `JT`，循环/倍速角标正确显示；`notjson` → 「批量 JSON 解析失败，请检查内容格式」 |
| 悬浮窗交互 | 拖动胶囊移动（窗口 frame 改变并持久化，重启后仍在原位置）；`<` 收起为贴边胶囊（按中线自动停靠右/左边）并可点击展开；拖入底部销毁区退出；启动后贴边收起在 4.5s 后收起；全局锚点与轨迹显示关闭后窗口 11→2、开启后恢复；加/删锚点、冻结、锁定、解锁、快速切换方案（运行时 `(N)` 切换 → 新方案无缝继续并完成）均正常 |
| 通知栏动作 | 通知含「停止连点」「退出悬浮窗」：停止连点 → `clickingRunning=false`（低速预设下干净验证）；退出悬浮窗 → 服务/窗口/引擎全部清理 |
| 生命周期清理 | 息屏（KEYCODE_SLEEP）→ 自动停止连点（`clickingRunning=false`）；最近任务划掉 App → 悬浮窗窗口清零、`TouchMux engineLoop exited cleanly and released EVIOCGRAB`、进程缓存冻结 |
| 拖拽胶囊位置持久化 | 拖动后关闭/重启悬浮窗与模拟器重启后，控制条恢复到上次位置 |
| 调校档位保留自定义 | 新增单测：自定义 100/30 → 切疾速 20/10 → 切回自定义仍为 100/30；模拟器 UI 恢复正常默认 80/25 |
| 动态取色 | 关闭后配色由动态紫切换为固定青蓝主题（截图 172），再开启恢复，无崩溃 |
| 状态栏磁贴 | 实验室「状态栏磁贴 → 添加」弹出系统确认框「“零断触连点器”希望将以下功能块添加到“快捷设置”」（选择不添加） |
| RPC JSON 协议 | `ping/status/tap/swipe/hold_down/hold_up/start/switch_preset/stop` 全部返回预期；`start` → overlayVisible/clickingRunning true；运行中 `switch_preset` → activePresetId 变更且继续运行后自动完成；`stop` 停止但保留悬浮窗 |
| ADB 广播 | `SWITCH_PRESET/START/STOP/TAP/SWIPE` 均生效；错误 token 仍被拒绝 |

## 3. 已知限制与未覆盖项（记录在案）

- 模拟器 EVIOCGRAB 生效时 `sendevent`/控制台注入的坐标会被内核去重或丢弃（同值 MT 轴事件不重发）；因此物理触摸类测试需使用变化后的坐标或通过降级 watcher 路径完成，不影响真机行为。
- 未在 Android 8/9 真机、厂商设备（联想/华为）验证；无真机屏幕录制/无线调试配对测试。
- 单方案删除仍为「立即删除 + 撤销」设计（未改为确认弹窗）；倍速预览仍限制 0.5x–2x（方案页滑杆支持 0.25x–4x）；控制胶囊压在目标坐标上时仍可能拦截注入（README 已提示）。
- 锁定不透明度 / 锚点大小滑杆的视觉变化未做逐像素对比，仅代码走查与常规 UI 切换验证。

## 4. 发布流程记录

- 版本：`versionCode 27` / `versionName 2.5.6`（`app/build.gradle.kts`）。
- 发布产物：`bash scripts/package-release.sh v2.5.6` → `build/release-apks/ZeroInterruptClicker-v2.5.6.apk`、`-arm64-v8a.apk`、`-x86_64.apk`。
- 提交：`fix: ...`（本轮 + 第一轮修复/审计产物）与 `release: v2.5.6`（版本号）；标签 `v2.5.6` 推送 `origin main --tags`，由 `.github/workflows/release.yml` 自动构建并发布 GitHub Release。
- 最终验证命令：`./gradlew :app:testDebugUnitTest :app:assembleDebug :app:assembleRelease :app:lintDebug`、C++ host 测试、模拟器 Debug/Release 冒烟。
