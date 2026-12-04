# 昼夜壁纸 · DayNightWallpaper

一个跟随 Android 系统深色模式切换静态壁纸的小工具。选一张白天图、一张夜间图，应用会尝试同时设置桌面和锁屏壁纸。不需要 Root，不联网，图片保存在应用本地。

## 安装与使用

在 [GitHub Releases](https://github.com/alex08666/DayNightWallpaper/releases) 下载 `DayNightWallpaper-0.1.0.apk`（Android 10 及以上）。安装后先导入两张图片，用「测试白天图」「测试夜间图」检查桌面和锁屏，再开启「自动跟随」。回桌面后，可以在系统控制中心手动开关深色模式进行测试，也可以使用系统自带的深色模式定时设置。

## 测试版说明

- 目前尚未在荣耀 WIN / MagicOS 11 真机验证；不同系统对锁屏壁纸和后台运行可能有限制。
- 自动跟随使用前台服务。普通退出界面不等于停止服务；系统清理后台或手动强行停止后，不保证继续运行。必要时在系统设置中允许后台活动。
- 如果锁屏没换，可先关闭「魔法画报」等锁屏轮播功能再试。反馈时，请注明机型、系统版本、桌面和锁屏各自的结果，并附上 App 的「最近操作结果」和「最近一次自动检测」。不用提供账号、设备序列号或壁纸原图。

## 构建

仓库包含 Java 源码、`AndroidManifest.xml` 清单和 `ic_wallpaper.xml` 图标。`build.ps1` 使用 JDK 21、Android SDK Platform 35 和 Build Tools 35.0.1 直接编译 APK。脚本沿用原构建工作区布局：项目目录的上一级需有 `.build/jdk-*`、`.build/android-35/android.jar` 和 `.build/android-15/`（Android Build Tools ZIP 解压目录）。脚本会在工作区 `dist/` 写出本地签名 APK。
