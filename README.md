# 蜚 · FEI 系统悬浮桌宠（Android Studio 项目）

目标设备：小米 Pad 8 Pro / Android 8.0+（项目 targetSdk 35）。

## 本次修复
- GitHub Actions 不再执行 `chmod +x gradlew`。
- 项目没有 Gradle Wrapper，因此工作流通过 `gradle/actions/setup-gradle@v4` 安装 Gradle 8.9，再直接运行 `gradle assembleDebug`。
- 工作流会先检查 `settings.gradle.kts`、`build.gradle.kts` 和 `app/build.gradle.kts` 是否位于仓库根目录，避免项目目录层级放错。

## 2.0 视觉与动画升级
- 五张 WebP 角色图已去除与画面边缘连通的白色背景，改为透明背景（保留角色内部白色毛发）。
- 新增持续呼吸、轻微左右重心摆动和上下浮动的待机动画。
- 新增柔和金蓝色光晕与漂浮星点粒子。
- 点击、跳跃、睡觉、变身动作结束后平滑回到待机动画。

说明：当前素材仍是整张角色立绘，因此这版实现的是连续整体动作与氛围特效；真正独立的眨眼、耳朵、四肢和尾巴骨骼动画，需要分层角色素材或专门绘制的动作帧，不能仅靠现有整张图无损拆出。

## 当前实现
- 五张角色图已转换为 WebP 并内嵌在 `app/src/main/assets/`。
- 使用 Android `TYPE_APPLICATION_OVERLAY` 系统悬浮窗。
- 拖动角色移动位置。
- 单击互动、双击开心、上滑跳跃、长按切换普通/变身形态。
- 悬浮控制条可切换形态或关闭桌宠。
- 前台服务通知显示运行状态。
- 变身只使用原始变身图，不叠加穿过角色的线条。

## GitHub Actions 云端构建（推荐）
1. 下载并解压本项目 ZIP。
2. 打开解压后的 `FeiDesktopPet` 文件夹。
3. 将该文件夹**里面的所有内容**上传到 GitHub 仓库根目录。注意：不要把整个 `FeiDesktopPet` 文件夹再套一层上传；`.github` 是隐藏文件夹，必须一并上传。
4. 检查仓库首页能直接看到 `settings.gradle.kts`、`build.gradle.kts`、`app/` 和 `.github/`。
5. 进入 Actions，选择 `Build Fei Desktop Pet APK`，点击 `Run workflow`。
6. 成功后打开本次运行页面，在 Artifacts 下载 `FeiDesktopPet-debug-apk`，解压得到 `app-debug.apk`。

## Android Studio 本地构建
1. 用 Android Studio 打开 `FeiDesktopPet` 文件夹（不是外层目录）。
2. 等待 Gradle Sync 完成。
3. 选择 Build > Build Bundle(s) / APK(s) > Build APK(s)。
4. APK 输出位置：`app/build/outputs/apk/debug/app-debug.apk`。

## 平板安装
1. 将 `app-debug.apk` 传到小米 Pad 8 Pro。
2. 安装并打开“蜚桌宠”。
3. 按提示授予“显示在其他应用上层/悬浮窗”权限。
4. 返回应用，点击启动桌宠。

注意：这是调试版 APK。首次启动悬浮窗需要用户主动授予权限。小米系统可能需要允许后台运行/自启动。
