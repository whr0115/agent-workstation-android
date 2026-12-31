# 星枢 · Android 本地 Agent 工作站

运行在 Android 手机上的独立 AI Agent 应用：用自然语言下达任务，Agent 调用大模型生成工具调用序列，在**本机**完成文件处理、命令执行、应用管理与界面操控，所有中高风险操作默认需人工审批，全程可审计。

> 设计理念参考 DeepSeek Harness（MIT）的「一切皆插件 / 工具 + 审批」，但为独立实现的 Kotlin 原生 App，与 DeepSeek 官方无关联。

## 权限模型

| 能力 | 通道 | 说明 |
|---|---|---|
| 多目录工作区文件读写 | SAF（Storage Access Framework） | 无需高权限，持久化目录授权 |
| shell 命令、应用管理 | Shizuku（ADB shell，UID 2000） | 需安装并启动 Shizuku 后授权；不是 root，无法访问其他 App 私有目录 |
| 界面读取与操控 | 无障碍服务 | 可选开启；支持读取控件树、点击、滑动、输入、系统按键 |
| root | 不支持 | 本版本不提供 root 能力 |

## 功能

- **多模型**：支持 DeepSeek 与任意 OpenAI 兼容端点（Base URL / API Key / 模型名可配），流式输出
- **多目录工作区**：SAF 授权多个目录，Agent 可跨目录浏览、读写
- **工具集**：列目录、读文件、写文件、执行 shell 命令、列出/启动应用、设备信息、界面 dump/点击/滑动/输入/系统按键
- **审批与审计**：中高风险工具调用弹窗确认（允许本次 / 拒绝）；黑名单与命令拼接检测；审计日志
- **定时任务**：每天固定时间后台执行（后台模式仅放行中低风险操作）
- **附件**：拍照、相册多选、文件选择、语音输入
- **界面**：WorkBuddy 风格布局 —— 左抽屉（新建任务 / 定时任务 / 发现 / 置顶 / 最近）、聊天流（工具调用卡片、产物、思考折叠）、底部输入栏与快捷面板、任务/定时任务/发现/我的四个页签

## 构建

要求：JDK 17、Android SDK（platform 35、build-tools 35.0.0）

```bash
echo "sdk.dir=/path/to/android-sdk" > local.properties
./gradlew :app:assembleRelease
```

APK 输出：`app/build/outputs/apk/release/app-release.apk`

## 使用提示

1. 首次启动到「我的 → 模型与连接器」填写 API Key
2. 「我的 → 多目录工作区」添加授权目录
3. 需要 shell / 应用管理：安装 [Shizuku](https://shizuku.rikka.app/)，通过无线调试或 ADB 启动后回到「我的 → 权限与能力」授权
4. 需要界面操控：在「我的 → 权限与能力」开启无障碍服务「星枢界面操作」

## 已知限制

- Shizuku 未 root 时重启设备后需重新启动服务并授权
- 部分厂商 ROM 需额外打开 ADB 相关开关（MIUI「USB 调试（安全设置）」、ColorOS 关闭「权限监控」等）
- 无障碍自动化依赖目标应用界面结构，应用改版后可能失效
- 图片附件以 `image_url` 形式发送，需模型本身支持视觉输入
- 定时任务使用 WorkManager，触发时间不保证精确到分钟
