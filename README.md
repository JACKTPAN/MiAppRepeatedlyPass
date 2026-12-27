# MiApp XSpace（本地定制 9 分身版）

一款基于 Xposed 框架开发的小米 / HyperOS 应用多分身模块，本仓库为本地定制版。

## 简介

- **多开数量：系统最多支持 9 个应用分身**（系统自带 999 + 本模块额外提供 8 个分身位置：998 / 997 / 996 / 995 / 994 / 993 / 992 / 991），连同主应用共 **10 份**。
- 使用系统原生分身空间，保留应用原包名和签名，各分身使用独立的用户空间与数据。
- 可在系统「应用双开」页面创建和管理分身。
- 已适配澎湃 OS 1.0/2.0/3.0/4.0（SDK 34/35/36/37）。OS1/OS2 为新增适配，未真机验证，框架形状不符时走直连反射兜底、可选钩子降级，native 库匹配不上会在安装时报错中止。

## 上游与出处

- **上游仓库：[isxlan0/MiAppRepeatedlyPass](https://github.com/isxlan0/MiAppRepeatedlyPass)**，作者 Xiao Lan。
- 上游正式版最多支持 3 个分身（系统自带 1 个 + 模块提供 2 个），连同主应用共 4 份。
- 本仓库是基于上游的本地定制版，将分身数量扩展到 9 个，**非官方、非上游正式版**；使用问题请先确认是上游问题还是本定制版的问题，再决定去上游 Issues 反馈。

## 版本

- 模块版本：1.3.0（versionCode 10030）
- 模块 ID：`miapp_xspace`
- 本版更新（1.3.0 小大版本）：新增澎湃 OS 1.0/2.0 适配（SDK 34-37，分身数量仍 9 个）；修复分身内登录/支付串主空间、反复弹窗与回跳超时。应用风控、硬件 Keystore/指纹支付绑定主空间等模块层修不了，下个版本计划适配 MIUI（本版不含）。详见 [CHANGELOG.md](CHANGELOG.md)。

## 安装要求

- 在 KernelSU 或 Magisk 管理器中安装；
- 仅支持 arm64，适配 SDK 34 / 35 / 36 / 37（澎湃 OS 1.0 / 2.0 / 3.0 / 4.0）；
- 需先安装并启用 LSPosed（libxposed API 102）。

## 从源码构建（Linux / Windows）

构建脚本已 Linux 化并保留 Windows 兼容（替代下方上游 README 中「仅 Windows x64」的说法）：

- 需要 Python 3、JDK 21、Android SDK（build-tools 36.0.0、platform android-36）与 NDK r27d；依赖 AAR 由 `prepare_dependencies.py` 用 curl 从 Maven Central 下载并校验 SHA-256。
- 工具链路径由环境变量 `ANDROID_HOME`（或 `ANDROID_SDK_ROOT`）、`JAVA_HOME`、`NDK_HOME`（或 `ANDROID_NDK_HOME`）指定；未设置时 Linux 默认取 `~/workspace/tools/android-sdk`、`~/workspace/tools/jdk-21*` 及其 `ndk/27.3.13750724`。可选覆盖：`ANDROID_BUILD_TOOLS_VERSION`、`ANDROID_PLATFORM`。
- 注意：以 platform android-36 的 `android.jar` 编译时，源码不能使用 SDK 37 新增 API（`targetSdkVersion` 可保持 37）。
- 干跑检查工具链（不构建）：`python3 build.py --dry-run`、`python3 build_native.py --dry-run`、`python3 prepare_dependencies.py --dry-run`。
- 完整构建：`python3 build.py`，产物为 `dist/MiAppXSpace-<版本>.zip`（版本号取 CHANGELOG.md 顶部版本段）。
- **签名注意**：本地无 keystore 时首次构建自动生成 `.local/signing.p12` 并复用；若与手机上已装 `bridge.apk` 的签名不一致，覆盖安装（`pm install -r`）会失败（`INSTALL_FAILED_UPDATE_INCOMPATIBLE`），需先卸载旧包再装，或用 `MIAPP_SIGNING_KEYSTORE` / `MIAPP_SIGNING_PASSWORD` 指定与已装包相同的 keystore 重新构建。请保留 `.local/signing.p12` 以便后续版本可直接覆盖升级。

## 说明

9 分身源码（Java / native / 模块脚本）已同步进本仓库；构建产物（`bin/prepare-system`、`bridge.apk`、系统库 `.so`）由构建脚本生成，不随仓库上传，完整刷机包见 Release / 本地备份。

---

# 上游 README（原文保留）

<div align="center">
<h1>MiApp XSpace</h1>

![Version](https://img.shields.io/github/v/release/isxlan0/MiAppRepeatedlyPass?style=flat-square)
![Java](https://img.shields.io/badge/Java-17-ED8B00?style=flat-square&logo=openjdk&logoColor=white)
![C++](https://img.shields.io/badge/Native-C%2B%2B17-00599C?style=flat-square&logo=cplusplus&logoColor=white)
![Platform](https://img.shields.io/badge/Platform-Android-3DDC84?style=flat-square&logo=android&logoColor=white)
![GitHub Stars](https://img.shields.io/github/stars/isxlan0/MiAppRepeatedlyPass?style=social)

模块开源地址：[https://github.com/isxlan0/MiAppRepeatedlyPass](https://github.com/isxlan0/MiAppRepeatedlyPass)

</div>

# 简介

一款基于 Xposed 框架开发的小米 / HyperOS4 应用多分身模块。
模块额外增加系统分身数量，使系统最多支持 **3 个分身**（系统自带一个，模块提供两个位置），连同主应用共 **4 份**。

使用系统原生分身空间，保留应用原包名和签名，各分身使用独立的用户空间与数据。

# 功能列表

### 模块功能

- [x] 在系统自带分身之外，额外提供两个分身位置
- [x] 可在系统「应用双开」页面创建和管理分身

> 💡 如有功能建议或使用问题，欢迎通过 [GitHub Issues](https://github.com/isxlan0/MiAppRepeatedlyPass/issues) 反馈。

### 模块内页面

* **关于模块**：查看版本、作者、GitHub 源码、致谢、卸载说明和免责声明。
* **运行状态**：查看激活状态、系统 Hook 状态和失败原因。
* **使用方式**：从桌面、LSPosed 模块设置或模块操作入口打开，查看关于信息不需要 root。

# 技术栈

### 💻 核心语言与架构

* **Java**：系统 Hook、分身管理和关于界面，按 Java 17 字节码编译。
* **C++17 / ARM64 汇编**：原生桌面角标、名称和 ABI 适配。

### 🎨 界面与交互

* **Android 原生 View**：提供关于页面，支持浅色和深色模式。
* **系统应用双开界面**：在原系统页面中接入额外分身的创建与管理。

### 🛠 Hook 与系统适配

* **libxposed API 102**：通过 modern 入口、生命周期与 Chain 拦截器接入系统框架、桌面、安全核心组件、手机管家、SystemUI 和设置。此版本不再提供 legacy 入口。
* **LSPosed**：负责 Hook 模块加载与作用域管理。
* **Android 原生 CLONE profile**：为分身提供独立空间与数据，保留应用原包名和签名。

### 📦 构建与运行

* **Python / Android SDK / NDK**：编译 Java、原生代码、签名 APK，并打包安装 ZIP。
* **Magisk / KernelSU 模块结构**：安装 Hook APK、挂载原生库并运行后台服务。

# 适配与运行环境

### Android 系统

* **Hook 与模块安装要求**：当前代码使用 SDK 37 系统接口。
* **模块 APK 最低版本**：Android 8.0（API 26），测试和使用均为OS4系统，其他系统不保证。
* **原生架构**：`arm64-v8a`。
* **系统原生库适配**：ZIP 安装时从当前 ROM 提取；每次开机在模块挂载前校验内容，变化后自动重新提取和检查。
* **应用 Java 自动适配**：Xposed 在目标进程加载时识别实际 APK 的方法、字段和资源；缓存随 APK 内容、拆分包、系统指纹和模块识别规则变化失效。
* **桌面原生自动适配**：在桌面原生进程中识别当前实际映射的 Dart / Rust 库，不依赖固定 APK 路径或安装时保存的地址。

### 已测试设备

本人使用以下设备进行测试，其他版本或设备不保证可用：

| 型号 | 系统版本 | 备注 |
| :--- | :--- | :--- |
| 小米 Pad 8 Pro | `OS4.0.6.0` | 环境：SukiSu V4.3.0 + LSP V2.2.1实测可用 |
| 小米 17 Pro | `OS4.0.6.0` | 环境：KernelSU V3.3.1 + LSP V2.2.1实测可用 |


### 框架支持

| 环境类型 | 所需组件 | 说明 |
| :--- | :--- | :--- |
| **Root 环境** | Magisk / KernelSU | 安装模块并运行 root 后台服务 |
| **Hook 框架** | 支持 libxposed API 102 的 LSPosed + Zygisk | 加载模块并配置系统作用域；legacy 或 API 100/101 的框架无法使用此模块 |
| **系统文件映射** | Magisk 内置挂载或支持系统文件映射的 KernelSU 元模块 | 重启后，桌面需能从 `/system_ext/lib64` 加载模块 `system/system_ext/lib64` 中替换和新增的库。Hybrid Mount 已实测。 |

# 从源码构建

当前构建脚本使用 **Windows x64**，需要准备：

1. **Python 3 与 JDK**：已在 JDK 21 环境构建，确保 `python`、`javac`、`keytool` 可从命令行调用。
2. **Android SDK**：默认路径为 `%LOCALAPPDATA%\Android\Sdk`，包含 Build Tools `37.0.0`、平台 `platforms/android-37.0/android.jar` 和 NDK `30.0.16248370`。
3. **libxposed 102.0.0**：构建通过 `prepare_dependencies.py` 下载 Maven Central 的 API、service 和 interface AAR，校验固定 SHA-256。API 只参与编译，服务库打入 APK。

在项目根目录运行：

```powershell
python build.py
```

* **Hook APK**：`dist/bridge.apk`
* **模块安装包**：`dist/MiAppXSpace-<版本号>.zip`
* **本地签名**：首次构建自动生成 `.local/signing.p12`，后续构建请保留以复用签名。

> 💡 SDK 不在默认位置时可设置 `ANDROID_SDK_ROOT` 或 `ANDROID_HOME`。`ci` 目录保存构建检查与回归测试，不会打入模块 ZIP。

开发回归：构建后运行 `python -m unittest discover -s ci -p 'test_*.py' -v` 和 `python ci/verify_package.py`。具备三版已提取 ROM 样本与 root 测试设备时，可运行 `python ci/check_dynamic_device.py --serial <设备序列号> --fixtures <ROM样本目录> --archive dist/MiAppXSpace-1.0.5.zip`。后者自动编译测试工具，在独立临时目录验证缓存失效、原生识别、私有映射补丁和挂载前准备，不安装模块或重启设备。

API 102 回归依次运行 `python ci/check_modern.py` 和 `python ci/check_modern_device.py --serial <设备序列号>`，覆盖状态判定、拦截器语义及 `process=system` 的真实 ROM 方法注册；设备测试仅记录注册请求，不安装 Hook。`python ci/check_runtime_live.py --serial <设备序列号>` 可只读检查正在运行的桌面文件映射与目标指令，不注入代码或重启桌面。

# 安装与使用

### 安装步骤

1. 在 Magisk / KernelSU 中安装模块 ZIP。
2. 在 LSPosed 中启用 **MiApp XSpace**，作用域勾选系统框架、系统桌面、安全核心组件、手机管家、SystemUI、设置。
3. 手动重启设备，在系统「应用设置 → 应用双开」中创建与管理分身。

| 项目 | 标识 |
| :--- | :--- |
| **模块版本** | 见 [更新日志](CHANGELOG.md)；已发布版本见 [Releases](https://github.com/isxlan0/MiAppRepeatedlyPass/releases) |
| **模块 ID** | `miapp_xspace` |
| **LSP 包名** | `io.github.isxlan0.miappxspace` |

### 应用与 OTA 更新

应用内连接 LSPosed 后即显示“✓ 正常运行中”；未连接时提示启用模块。KSU / Magisk 模块简介默认显示“✓ 正常运行中”，仅在收到实际错误时显示原因，不再等待系统 Hook 或桌面进程完成检查。

识别规则更新，更新安全核心、手机管家或桌面后，下次目标进程启动会自动识别新文件，无需重新刷 ZIP。普通应用的更新不需要扫描其 APK。

OTA 后，`post-fs-data.sh` 在系统库挂载前检查当前 ROM 的三个原始库；内容变化时，用独立原生工具重新验证 ABI 并生成转发库。系统框架的 Java 规则由 Xposed 在 `system_server` 安装 Hook 前检查。

动态识别可以应对地址、混淆名、资源 ID 和文件路径变化；若关键实现、ABI 或 Android API 超出现有规则，仍需要更新模块适配。原生系统库准备失败或超过时限时，当次启动会跳过模块的原生库挂载，并在下一次开机重试。

### 分身编号

默认每个应用最多三个分身，连同主应用共四份：

| 显示名称（以 X 信为例） | 用户 ID | 类型 |
| :--- | :--- | :--- |
| X 信 | `0` | 主应用 |
| X 信 2 | `999` | 系统自带分身 |
| X 信 3 | `998` | 模块提供的额外分身 |
| X 信 4 | `997` | 模块提供的额外分身 |

### 卸载顺序

1. **先备份**需要保留的分身应用数据。
2. 在「**应用设置 → 应用双开 → 设置**」中选择「**删除双开账户**」。
3. 卸载 **LSP 模块 APK**。
4. 最后卸载 **Magisk / KernelSU 模块**。

> ⚠️ 未按上述顺序操作可能导致系统异常。删除双开账户会删除分身数据；模块卸载脚本不会自动清理分身、删除注册表或卸载 APK，请自行完成上述步骤。

# 反馈与日志

反馈时请注明：

1. **设备型号与完整系统版本**
2. **模块版本与当前系统 Hook 版本**
3. **Magisk / KernelSU、LSPosed 版本**
4. **复现步骤与涉及的分身编号**

* **问题反馈**：[GitHub Issues](https://github.com/isxlan0/MiAppRepeatedlyPass/issues)
* **模块日志**：`/data/adb/modules/miapp_xspace/` 下的 `status.log`、`boot-spaces.log`、`titles.log`、`launcher-repair.log`。
* **开机系统库适配**：同目录下的 `system-prepare.log`。出现 `skip_mount` 表示本次校验未通过，原生库挂载已跳过；修复原因或更新识别规则后下次开机会重试。
* **安装环境与日志**：安装开始时输出 ZIP 版本、已安装模块版本、设备型号/代号、完整 ROM 版本、Android/SDK、内核、Root 安装器变量、`su` 版本及 LSPosed/Zygisk Next 的已安装版本和启用标记。无法读取的项目标记为 `unknown`，模块启用标记不代表已经成功注入。成功安装后查看模块目录的 `install.log`。
* **安装失败**：环境检查或扫描等步骤失败时，完整安装日志另存到 `/data/adb/miapp_xspace-prepare.log`，避免安装器删除暂存目录时一起丢失。该文件记录最近一次失败，包含安装环境、具体失败原因以及扫描退出码（如有）。
* **Hook 日志**：提供 LSPosed 中与 `MiAppXSpace` 有关的完整日志，其中会记录当前 Hook APK 版本、实际 Xposed API、ROM 指纹，以及校验失败的框架 JAR、预期/实际同名方法签名和方法指纹。安装器仅能读取 LSPosed 模块元数据，实际运行 API 以 Hook 日志为准。分享前请自行移除个人信息。

### 从完整卡刷包按需提取框架文件

开发调试可使用仓库根目录的 `extract_ota_file.py`。需要 Python 3.10+、`curl` 和 erofs-utils 的 `dump.erofs`（Windows 为 `dump.erofs.exe`）。工具通过 HTTP Range 读取 ZIP/payload 索引，再下载目标文件和文件系统元数据对应的操作块；不会连接设备或刷写分区。

```powershell
python extract_ota_file.py '完整卡刷ZIP链接' --dump-erofs 'D:\Tools\erofs\dump.erofs.exe' --output 'build\services.jar'
```

默认提取 `system` 分区内的 `/system/framework/services.jar`，可通过 `--partition`、`--path` 指定其他文件。下载数据会缓存，默认每次最多下载 512 MiB（`--max-download-mib` 可调整）；结果旁的 JSON 报告记录 ROM 来源、操作块数量、文件大小及 SHA-256。已取到的操作块会按 payload 中的 SHA-256 校验，JAR/APK 还会检查 ZIP CRC；这不等于验证完整 OTA 的签名。

当前支持未压缩存储 `payload.bin` 的完整 OTA ZIP、EROFS 文件系统，以及 REPLACE/BZ/XZ/ZERO 操作。不支持增量包、线刷 TGZ 或非 EROFS 分区；服务器不支持分段读取时直接报错。工作目录中的 `*.INCOMPLETE.img` 是只填入所需数据的临时稀疏镜像，不能刷入设备。

可使用以下命令批量核对多个 ROM。列表每行填写“标识 HTTPS链接”，标识不得重复。提取器按分区目录定位四个框架 JAR、三个系统原生库、安全核心、手机管家、桌面、设置及系统属性；默认每份 ROM 的本次下载上限为 1024 MiB，可通过 `--max-download-mib` 调整。

```powershell
python ci/audit_ota_matrix.py --list 'OS卡刷机包列表.md' --output 'build/ota-audit'
python ci/check_ota_matrix.py --fixtures 'build/ota-audit'
```

具备 Android ARM64 测试设备、ADB 和 NDK 时，可运行 `python ci/check_ota_native_device.py --serial <设备序列号> --fixtures 'build/ota-audit'`。该工具在设备独立临时目录运行生产用 C++ 系统库校验器和桌面扫描回归，分别报告安装阶段与桌面阶段的拒绝原因；不安装 APK、不修改现有模块、不重启设备，结束后删除本次临时目录。测试只映射 ROM 文件并修改测试进程自身的内存，不调用映射的 ROM 函数；结果不能视为该 ROM 已经完成实机刷入验证。

完成上述两项检查且本地具备 `build/rom-audit/{4.0.0.44,4.0.4.0,4.0.6.0}` 旧样本时，可运行 `python ci/check_ota_adaptation.py --serial <设备序列号> --fixtures 'build/ota-audit'`。它验证辅助方法迁移的反例、错误调用目标、三版旧样本，并执行四种合成 Rust ABI 函数的真实跳板，检查 40 字节返回值、用户映射、跨页入口和不安全指令拒绝。该测试不会执行 OTA 原件中的函数。

OS4 指令宽度和方法变体的电脑端回归使用 `python ci/check_os4_rules.py --annibale 'build/ota-annibale-20261128' --matrix 'build/ota-matrix-20261127' --legacy 'build/rom-audit'`。它在 256 MiB Java 堆限制下验证真实固件的编码变化、三版旧样本，以及分支、字段、监听器选择值等错误变体的拒绝，不需要 ADB。完整十份固件矩阵另外分别对两个 OTA 目录运行 `ci/check_ota_matrix.py`。

### 调试命令

以下为 root 调试命令，普通用户无需执行；`repair-launcher` 会修复并重新加载桌面，`create` 会创建对应分身。

```sh
M=/data/adb/modules/miapp_xspace/bin/miapp
$M status
$M launcher-plan      # 只检查失效分身图标
$M repair-launcher    # 修复并重新加载桌面
$M create mark.via 999
$M create mark.via 998
$M create mark.via 997
```

<br/>

<div align="center">

### 致谢

感谢以下开源项目提供的接口支持、运行框架与实现参考：

| Open Source Project | Role & Description |
| :--- | :--- |
| [![libxposed](https://img.shields.io/badge/libxposed-API_102-green?style=flat-square&logo=android)](https://github.com/libxposed/api) | **Hook 接口**
使用 libxposed API 102 接入系统与应用进程，并获取框架状态。 |
| [![LSPosed](https://img.shields.io/badge/LSPosed-Framework-blue?style=flat-square&logo=android)](https://github.com/LSPosed/LSPosed) | **Xposed 运行框架**
提供模块加载与作用域管理。 |
| [![KernelSU](https://img.shields.io/badge/KernelSU-Module-orange?style=flat-square&logo=github)](https://github.com/tiann/KernelSU) | **模块运行环境**
模块安装、启动脚本与挂载机制参考。 |
| [![Magisk](https://img.shields.io/badge/Magisk-Module-00AF9C?style=flat-square&logo=github)](https://github.com/topjohnwu/Magisk) | **模块规范参考**
模块结构及安装、卸载脚本规范。 |
| [![AOSP](https://img.shields.io/badge/AOSP-Android-3DDC84?style=flat-square&logo=android)](https://android.googlesource.com/platform/frameworks/base/) | **系统实现参考**
用户与 profile 管理、启动可见性和 Binder 调用。 |

</div>

安装和 OTA 后开机生成的三个 `libmiapp_*` 原始转发库来自设备自身的 HyperOS ROM，不是本项目原创代码，权利归相应权利人；本项目安装包不附带这些 ROM 原件。原创代码采用 [MIT License](LICENSE)。

<br/>

# 免责声明

> **重要提示：请在下载、安装、复制、编译、链接、引用、测试、部署或使用本模块前，完整阅读并理解本免责声明。您一旦进行上述任一行为，即视为已阅读、理解并不可撤销地同意本声明全部内容。如您无法完全接受本声明任何条款，请立即停止使用、删除本模块及相关文件，并且不要以任何方式获取、传播或使用本项目。**

## 1. 项目性质与目的

1.1 本项目仅用于 Android 系统分身机制、Xposed 技术及相关系统行为的学习、交流、研究和实验。

1.2 本项目不构成任何形式的授权、许可、承诺、保证、技术支持、法律意见或合规意见，也不构成对任何特定用途适用性的认可。

1.3 本项目与小米、Google、Android 官方及任何参考项目、第三方应用、设备厂商、系统开发者之间不存在官方合作、关联、授权、背书或认可关系。任何第三方名称、商标、项目名称仅用于描述、引用或说明目的。

1.4 本项目不是为非法用途、黑灰产、恶意目的或任何违反法律法规、公序良俗、平台规则、第三方协议的使用场景而设计、开发、发布或提供。任何此类使用均严重违背本项目目的，且由使用者自行承担全部责任。

## 2. 禁止用途

2.1 严禁将本项目及相关代码、文档、工具、模块、衍生作品、修改版本、编译产物、教程或任何关联材料用于任何非法、违法、犯罪、黑灰产、灰产、恶意、欺诈、误导、骚扰、侵权、破坏、规避、滥用或不当用途。

2.2 禁止的用途包括但不限于：

- 未经授权访问、控制、干扰、破坏他人设备、系统、应用、账号、数据、网络或服务；
- 开发、传播、部署、使用恶意软件、木马、病毒、勒索软件、间谍软件、后门、Rootkit、自动化攻击工具或其他有害程序；
- 绕过安全机制、访问控制、风控系统、付费机制、授权验证、设备锁、账号限制、内容保护或其他技术保护措施；
- 窃取、抓取、泄露、买卖、滥用他人个人信息、隐私数据、账号凭证、通信内容、生物识别信息或其他敏感数据；
- 实施诈骗、钓鱼、身份冒用、虚假注册、刷量、刷单、作弊、赌博、洗钱、非法交易、账号买卖、流量造假、恶意营销或其他黑灰产活动；
- 制作、传播、使用用于规避监管、规避检测、规避审计、隐藏恶意行为、批量控制、远程控制、持久化驻留或其他高风险用途的工具；
- 侵犯他人知识产权、商业秘密、专利权、商标权、著作权、肖像权、名誉权、隐私权或其他合法权益；
- 传播、生成、协助生成或访问色情、暴力、恐怖、极端主义、仇恨、歧视、骚扰、诽谤、违法赌博、毒品、武器或其他违法或有害内容；
- 对任何设备、系统、应用、网络、服务、数据或第三方环境进行未授权测试、渗透、攻击、压力测试、破坏或干扰；
- 将本项目用于商业欺诈、非法竞争、规避平台规则、规避应用商店审核、规避安全检测或其他不正当商业目的；
- 其他违反适用法律法规、监管规定、平台规则、行业规范、公序良俗或第三方协议的行为。

2.3 本项目维护者、贡献者、分发者及关联人员不授权、不支持、不协助、不参与、不提供任何形式的服务、咨询、定制、调试、部署、培训、技术支持或问题解决以用于上述禁止用途。

2.4 一经发现或合理怀疑存在非法、黑灰产、恶意或高风险使用，相关维护者、贡献者或分发者有权拒绝提供服务、拒绝支持、拒绝回复、停止分发、删除相关内容、限制访问、终止合作，并在适用法律允许的范围内保留举报、取证及追究法律责任的权利。

## 3. 风险自担

3.1 使用本模块可能造成分身数据丢失、应用异常、账号异常、系统不稳定、系统无法启动、设备变砖、数据损坏、隐私泄露、安全风险、兼容性问题或其他直接或间接损失。

3.2 使用者应自行评估设备环境、系统版本、应用兼容性、数据重要性、法律合规性及安全风险，并自行决定是否使用本项目。

3.3 在适用法律允许的最大范围内，开发者、维护者、贡献者、分发者及关联人员不对因下载、安装、升级、使用、修改、编译、分发、卸载或无法使用本项目所导致的任何数据丢失、系统异常、设备损坏、账号损失、业务中断、利润损失、商誉损失、隐私泄露、安全事件或其他直接、间接、附带、特殊、惩罚性或后果性损失承担责任。

3.4 本免责声明不构成对任何违法行为的许可、纵容或鼓励。使用者不得以“已阅读本声明”为由主张开发者、维护者、贡献者或分发者对其违法行为承担责任。

## 4. 自行备份与恢复责任

4.1 在安装、升级、使用、修改、测试和卸载本项目前，使用者必须自行备份重要数据，并确认可用的恢复方法与回滚方案。

4.2 删除双开账户、分身账户、系统数据、应用数据或相关配置可能删除分身数据。卸载模块、停止维护、删除文件或恢复系统均不能恢复已删除的数据。

4.3 开发者、维护者、贡献者及分发者无义务提供数据恢复、系统修复、设备救援、账号找回、兼容性适配或故障排除服务。

## 5. 不作保证

5.1 本项目按“现状”和“现有可用”状态提供，不附带任何明示或默示的保证，包括但不限于适销性、特定用途适用性、非侵权、安全性、稳定性、连续性、准确性、完整性、无错误、无病毒、无恶意代码、兼容性或可恢复性保证。

5.2 不保证本项目适配所有设备、系统版本、ROM、应用、Xposed 框架版本、分身机制或使用环境，也不保证未来持续维护、更新、修复或提供支持。

5.3 不保证本项目不存在缺陷、漏洞、错误、兼容性问题或安全风险。使用者应自行采取隔离、测试、备份、权限最小化等安全措施。

5.4 本项目文档、说明、示例、链接或引用内容可能发生变化、失效或存在错误，使用者应自行核实其准确性、合法性和适用性。

## 6. 用户责任与赔偿

6.1 使用者应自行确保其下载、安装、使用、修改、编译、分发或引用本项目的行为符合所有适用法律法规、监管规定、平台规则、行业规范及第三方协议。

6.2 使用者应自行取得使用本项目所需的一切授权、许可、同意和资质。因使用者未取得授权或超越授权使用本项目而产生的全部责任，由使用者自行承担。

6.3 因使用者违反本免责声明、法律法规或第三方权利而导致任何第三方索赔、投诉、调查、处罚、诉讼、损失、损害、费用或支出，使用者应自行承担全部责任，并在适用法律允许的最大范围内使开发者、维护者、贡献者、分发者及关联人员免受损害。

6.4 使用者不得将本项目用于任何非法用途、黑灰产、恶意目的或高风险场景。因使用者此类行为引发的全部法律责任、行政责任、刑事责任、民事责任及第三方责任，均由使用者自行承担。

## 7. 不提供支持与服务

7.1 本项目不承诺提供任何形式的技术支持、安装指导、故障排查、兼容性适配、定制开发、部署协助、咨询服务、培训服务或问题解决服务。

7.2 对于涉及非法用途、黑灰产、恶意目的、规避安全机制、侵犯隐私、破坏系统、未授权访问、规避平台规则或其他高风险用途的请求，维护者、贡献者及分发者有权直接拒绝提供服务、拒绝回复、删除内容、限制访问或终止相关交流。

7.3 任何非官方渠道获取的版本、修改版、捆绑版、二次打包版、收费版或来源不明版本均与本项目维护者无关，使用者应自行承担全部风险。

## 8. 第三方组件与外部链接

8.1 本项目可能引用、链接、依赖或提及第三方组件、框架、项目、文档、工具、服务或资源。其版权、许可、责任和风险由相应第三方及其使用者自行承担。

8.2 本项目不对任何第三方组件、外部链接、第三方服务、第三方应用或第三方平台的合法性、安全性、准确性、可用性、兼容性或持续性作出保证。

8.3 使用者应自行遵守相关第三方许可协议、平台规则和服务条款。

## 9. 法律合规与出口限制

9.1 使用者应自行遵守其所在国家或地区的法律法规，包括但不限于网络安全、数据保护、隐私保护、知识产权、计算机犯罪、出口管制、制裁、反欺诈、反洗钱、未成年人保护等相关规定。

9.2 禁止将本项目用于或出口、再出口、转移至适用法律、法规或制裁措施禁止的国家、地区、实体、组织或个人。

9.3 本免责声明不构成法律意见。使用者如对合规性存在疑问，应自行咨询具备资质的专业法律人士。

## 10. 未成年人保护

10.1 未成年人应在监护人知情、同意和指导下使用本声明涉及的任何技术、工具或材料。

10.2 禁止未成年人将本项目用于任何违法、有害、欺诈、骚扰、侵犯隐私或其他不当用途。

## 11. 声明变更与解释

11.1 维护者、贡献者或分发者有权随时更新、修改、补充或删除本免责声明的任何内容，无需另行单独通知。

11.2 更新后的免责声明自发布或展示之日起生效。使用者应自行定期查阅最新版本。继续使用本项目即视为接受更新后的声明。

11.3 本免责声明任何条款被认定为无效、非法或不可执行的，不影响其余条款的效力；相关条款应在适用法律允许的最大范围内被解释为最接近原意的有效条款。

11.4 本免责声明以中文版本为准。如存在翻译、转述、摘要或非正式解释，均不得替代或改变中文版本的含义。

## 12. 接受条款

**您确认：**

- 您已完整阅读、理解并同意本免责声明全部内容；
- 您不会将本项目用于任何非法用途、黑灰产、恶意目的、侵权、破坏、规避、欺诈、滥用或其他不当场景；
- 您自行承担使用本项目及相关材料产生的一切风险、责任和后果；
- 您不会要求开发者、维护者、贡献者或分发者为您的前述行为提供任何服务、支持、协助或背书；
- 如您无法完全接受本声明，请立即停止使用、删除本项目及相关文件，并且不要下载、安装、复制、传播或以任何方式使用本项目。

**再次提示：非法用途、黑灰产、恶意用途及任何违法违规场景，一律不提供服务、不支持、不授权、不协助、不背书。请勿使用。**

<br/>

<div align="center">

Made with ❤️ by [isxlan0](https://github.com/isxlan0)

</div>

```

```
