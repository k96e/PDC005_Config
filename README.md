# PDC005 配置工具（Android）

网页版 `pdc005-config.html` 的安卓原生实现：Kotlin + Jetpack Compose（Material 3），
通过 Android USB Host API 直接与 PDC005（VID `0x0716`，PID `0x5105`）的 HID 接口通信，不依赖第三方 USB 库。

## 功能（与网页版一致）

- 连接设备，读取固件版本、序列号
- 读取 / 写入诱骗设置：4 种模式（自定义电压、自定义电压 + 电流、固定档位、固定档位 + 电流）、E-Mark、EPR
  - 校验规则相同：3.3–28 V、20 mV 步进、0.05–5 A；高于 20 V 强制开启 EPR 和 E-Mark，高于 3 A 强制开启 E-Mark
  - 写入前弹窗确认；写入后回读比对
- 读取充电器 PD 能力（固定 / 电池 / 可变 / PPS / SPR AVS / EPR AVS），用电压刻度条显示，并判断当前设置能否由充电器提供
- 通信日志：逐帧显示收发内容，可复制全部（最多 1000 帧）或清空
- 拔出设备时自动断开

## 代码结构

| 文件 | 作用 |
|---|---|
| `Protocol.kt` | 帧格式与校验、配置 / PD 能力编解码、PDO 解析、表单校验（从网页版 JS 逐行移植） |
| `UsbHidTransport.kt` | USB Host：占用 HID 接口，后台线程读中断 IN 端点；输出走中断 OUT 端点，没有 OUT 端点时改用 SET_REPORT 控制传输 |
| `Pdc005Client.kt` | 请求 / 应答等待、READ_MEM、READ_BLOCK，读写流程（命令顺序与网页版相同） |
| `MainViewModel.kt` | 连接与权限、页面状态、日志 |
| `ui/MainScreen.kt` | Compose 界面 |

## 构建

需要 JDK 17 及以上和 Android SDK 36。用 Android Studio 打开本目录，或执行：

```bash
./gradlew assembleDebug
```

生成的 APK 位于 `app/build/outputs/apk/debug/app-debug.apk`。

### Release 包

Release 包会启用 R8 压缩，签名信息从项目根目录的 `keystore.properties` 读取。这个文件和密钥库已在 `.gitignore` 中排除，不会提交：

```properties
storeFile=release.jks
storePassword=******
keyAlias=pdc005
keyPassword=******
```

生成密钥库：

```bash
keytool -genkeypair -keystore release.jks -alias pdc005 -keyalg RSA -keysize 4096 -validity 10000
```

```bash
./gradlew assembleRelease
```

输出文件为 `app/build/outputs/apk/release/app-release.apk`。没有 `keystore.properties` 时，生成的 release 包未签名。

## 使用

1. 手机需要支持 USB OTG。用 OTG 线把 PDC005 接到手机上。
2. 系统会询问是否用本应用打开设备；选择后即自动连接。也可以先打开应用，再点「连接设备」并允许 USB 访问。

## 测试

`app/src/test/resources/vectors.json` 中的测试向量由网页版的 JS 代码生成，覆盖帧、配置、PDO、覆盖判断、表单校验和数字格式。`ProtocolTest` 用这些向量逐项比对 Kotlin 实现：

```bash
./gradlew testDebugUnitTest
```
