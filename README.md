# 口琴练习台 Android APK

- 横屏运行，沉浸式全屏显示
- 触摸演奏 1–7、i 八个按键
- 半音、升调、自然音、降调模式
- 自动演示
- 所有页面资源内置，无需联网权限

## 自动构建 APK（GitHub Actions）
1. 将本项目所有文件上传到一个 GitHub 仓库的 `main` 分支。
2. 打开仓库的 Actions 页面，选择 `Build Harmonica Practice APK`。
3. 点击 `Run workflow`。
4. 构建完成后打开运行记录，在 Artifacts 下载 `HarmonicaPractice-debug-apk`，解压即可得到 `app-debug.apk`。

最低 Android 版本：Android 8.0（API 26）。
