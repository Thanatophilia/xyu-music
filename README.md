# XYU Music

一款面向个人使用的安卓音乐播放器，目标是兼容洛雪音乐移动端的可导入音源脚本。

## 当前进度

当前仓库包含可云端构建的 Android 项目骨架。播放器界面、洛雪音源脚本运行环境、歌曲搜索与播放、队列、收藏和歌词仍在开发计划中；本版本尚不能导入音源或播放音乐。

## 云端构建

GitHub Actions 会在推送到 main、创建或更新 Pull Request，以及手动触发时构建 Debug APK。成功后可在对应 Actions 运行页的 Artifacts 中下载 xyu-music-debug-apk。

## 本地构建

需要 JDK 17、Android SDK 36 和 Gradle 8.13。执行 gradle assembleDebug 后，APK 位于 app/build/outputs/apk/debug/app-debug.apk。

## 计划

1. 建立播放器界面与后台播放服务，支持锁屏和通知栏控制。
2. 实现洛雪移动端音源脚本导入、管理和兼容层。
3. 接入搜索、播放队列、收藏与歌词，并完善错误提示。

项目不会内置第三方音源脚本或音乐资源。请只导入你有权使用的音源，并遵守其提供方的条款。

## 许可证

本项目采用 Apache-2.0 许可证，详见 LICENSE。
