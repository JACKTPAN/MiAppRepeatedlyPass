# 更新日志

最新版本放在最前面。发布新版本时，在顶部增加版本段落，同时提高版本号和 versionCode；更新内容使用 Markdown 编写，小节标题使用三级标题。

## 1.2.8
versionCode: 10028

本地定制 9 分身版（上游 isxlan0/MiAppRepeatedlyPass，作者 Xiao Lan；本版非上游正式版）。

- 修复应用 4（user 997）起分身闪退、改名不生效的问题（999 / 998 原本正常，997 及之后的 996–991 一并修复）。
- 适配澎湃 OS 3.0（HyperOS 3.0，SDK 36），同时保留 SDK 37 支持。
- 9 分身（999 + 998–991，共 9 个分身，连同主应用 10 份）源码同步进仓库；此前 9 分身逻辑仅存在于已发布 ZIP 的二进制中，仓库源码仍为上游 3 分身版。
- 构建脚本支持 Linux（JDK 21 / Android SDK build-tools 36.0.0 / platform android-36 / NDK r27d，路径可由 ANDROID_HOME、JAVA_HOME、NDK_HOME 指定），保留 Windows 兼容。

## 1.0.8
versionCode: 10008

- 修复了分身APP部分权限无法给予的bug
- 修复了授权登录回调异常的bug

## 1.0.7
versionCode: 10007

- 再次尝试优化规则，尝试适配更多机型

## 1.0.6
versionCode: 10006

- 尝试优化规则，尝试适配更多机型

## 1.0.5
versionCode: 10005

- 修复桌面动态扫描BUG。
- 修复打开时显示未激活BUG。
- 新增状态提示
- 移除 LSP 模块页面中过时的“已知问题”说明。

## 1.0.4
versionCode: 10004

- 新增Magisk模块与XP模块的动态扫描支持
- 新增挂载前的系统库检查
- 修复 Xiaomi 15 Ultra OS4.0.4.0.XOACNXM 安装失败的问题。
- 安装日志增加设备、系统、Root、LSPosed 和模块版本完整诊断。
- 迁移至 libxposed API 102，不再支持 legacy，升级后需重启。
- 应用内显示激活状态、框架版本和 API；模块简介动态显示运行状态或失败原因。

- 该版本存在非常多BUG，请不要使用

## 1.0.3
versionCode: 10003

- 移除安装器对 Hybrid Mount 的强制检查，可自由使用其他元模块。

## 1.0.2
versionCode: 10002

- 修复分身通知管理，并接入系统设置作用域。
- 修复分身搜索、权限管理及相关页面的跳转。

## 1.0.1
versionCode: 10001

- 安装时扫描当前 ROM，自动生成 Java 方法、资源和原生库的适配配置。
- 完善自动适配、安装步骤和设备反馈说明。

## 1.0.0
versionCode: 10000

- 发布 MiApp XSpace，统一模块 ID 与 Hook APK 包名。
- 在系统自带分身之外提供两个分身位置。
- 增加独立的模块关于页面。
