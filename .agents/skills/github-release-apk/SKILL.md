---
name: github-release-apk
description: >-
  End-to-end Android GitHub Release workflow. Use whenever the user asks to
  push or release a new version to GitHub (e.g. "推送GitHub 2.5.3", "发布 v2.5.4",
  "发版"). Covers version bump, multi-ABI release APK build, git commit/tag/push,
  and GitHub Release creation with renamed APK assets.
---

# Android GitHub Release 发布流程

## 执行步骤

1. **更新版本号**
   - 编辑 `app/build.gradle.kts`，将 `versionCode` 加 1，`versionName` 改为目标版本号（如 `"2.5.5"`）。
2. **编译 Release APK**
   - `splits.abi` 同时生成多架构通用包与单架构包，在项目根目录执行：
     ```bash
     ./gradlew :app:assembleRelease
     ```
   - 预期产物位于 `app/build/outputs/apk/release/`：
     - `app-universal-release.apk`
     - `app-arm64-v8a-release.apk`
     - `app-x86_64-release.apk`
3. **重命名产物**
   - 执行：
     ```bash
     bash scripts/package-release.sh v<version>
     ```
   - 输出到 `build/release-apks/`：
     - `ZeroInterruptClicker-v<version>.apk`（多架构通用包）
     - `ZeroInterruptClicker-v<version>-arm64-v8a.apk`
     - `ZeroInterruptClicker-v<version>-x86_64.apk`
4. **提交代码、打 Tag 并推送**
   - 确认当前主分支并执行：
     ```bash
     git add -A
     git commit -m "release: v<version>"
     git tag -a v<version> -m "v<version>"
     git push origin main --tags
     ```
   - 推送 `v*` Tag 会触发 `.github/workflows/release.yml` 自动构建并发布 Release。
5. **结果校验**
   - 执行 `gh release view v<version> --json assets` 确认上述三个 APK 已上传，且无架构后缀的通用包位于首个 APK 资源。
   - 如需补充更新日志：
     ```bash
     gh release edit v<version> --notes "<简洁更新日志>"
     ```
