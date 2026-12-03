# TV ADB Helper（安卓电视 ADB 助手）v2.4

免 Root、免电脑的安卓电视工具 App，帮助打开系统里隐藏的【开发者选项 / USB 调试】。支持**覆盖安装**和**自助卸载**。

## v2.4 更新

- **扫描结果精准排序**：识别"设置包的主 Activity"并置顶。小米电视 `MainActivity [com.xiaomi.mitv.settings]` 现在排第 1；夏普 `SETTINGS [com.android.settings]` 同样置顶。Upgrade/Dialog/Debug/Bluetooth/Wifi/About 等子页面降权，候选从 257 降到 243。
- **按钮 1 支持小米直达**：已确认的小米设置入口 `com.xiaomi.mitv.settings.entry.MainActivity` 加入一键打开列表，无需逐条试。

## v2.3 修复

- **修复按钮点击无反应**：v2.2 在 `setItemsCanFocus(true)` 下子 View 消费了点击事件，ListView 的 `onItemClick` 不触发；v2.3 把点击监听直接挂到每一行，遥控器 OK 和触摸均正常。

## v2.2 更新

- **支持覆盖安装**：使用随源码固定的 `helper.jks` 签名，各版本签名一致，可直接覆盖升级，不再需要先卸载。
- **支持自助卸载**：菜单第 6 项【卸载本工具】调起系统卸载确认框；若固件不支持，回退到应用详情页手动卸载。
- 沿用 v2.1 能力：最低 Android 4.4、上下键逐条移动（ListView）、SETTING/SET/SYS 优先扫描、品牌中性适配（夏普 / 小米 / 海信 / TCL / 索尼等）。

## 使用方法

1. U 盘拷贝 `TV_ADB_Helper_v2.2.apk`，用电视文件管理器安装（允许“未知来源”）。已装旧版可直接覆盖。
2. 遥控器上下键逐条移动，选中【★ 1. 打开系统设置】按 OK。
3. 系统设置里翻到最底部 →【开发者选项】→ 打开【USB调试 / ADB调试】。
4. 没有开发者选项：关于本机 → 连按版本号 7 次。
5. 返回工具选【刷新状态】确认。

**卸载**：选【6. 卸载本工具】→ 系统弹窗点确定。也可在电视的系统设置 → 应用管理里卸载。
ADB 卸载命令：`adb uninstall com.sharp.adbhelper`

## 连接 ADB

```bash
adb connect <电视IP>:5555
```

## 自行编译

```bash
export ANDROID_HOME=/path/to/android-sdk
bash build.sh
```

> 注意：`helper.jks` 必须随源码一起保留。**不要删除或重新生成**，否则签名变化会导致无法覆盖安装。
> 产物：`output/TV_ADB_Helper_v2.2.apk`

## 目录结构

- `TV_ADB_Helper_v2.2.apk` — 已签名、可直接安装/覆盖的 APK
- `helper.jks` — 固定签名密钥（覆盖安装的关键，请勿删除）
- `AndroidManifest.xml` — minSdk 19 / targetSdk 23 / versionName 2.2
- `src/com/sharp/adbhelper/MainActivity.java` — 源码
- `build.sh` — 构建脚本

## 免责声明

仅用于用户自己的电视开启调试功能，遵守当地法律法规。
