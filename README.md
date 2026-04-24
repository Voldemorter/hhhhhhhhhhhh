# 短视频字幕悬浮球 (SubtitleFloat)

一个 Android 悬浮球 App：刷抖音/快手/小红书/B站/微信视频号时，复制视频链接 → 点悬浮球 → 后台解析并识别字幕 → 弹窗展示。

## 特性

- 常驻悬浮球，可拖动
- 自动监听剪贴板，检测到视频链接后悬浮球变绿提示
- 一键触发：解析视频直链 → 调用阿里云 DashScope (paraformer-v2) 识别 → 展示字幕
- 字幕可选择、可复制

---

## 快速开始（从零到装上手机，约 30 分钟）

### 1. 准备阿里云 API Key（必需，5 分钟）

1. 打开 https://dashscope.console.aliyun.com/
2. 用支付宝/淘宝账号登录（需实名）
3. 左侧菜单「API-KEY 管理」→「创建新的 API-KEY」
4. 复制生成的 `sk-xxxxxxxxxxxx`
5. 顺便去「模型广场」确认 paraformer-v2 已开通（通常默认已开通，首次有免费额度）

### 2. 安装 Android Studio（一次性，如果还没装）

- 下载：https://developer.android.com/studio
- 安装后首次启动会自动下载 SDK，耐心等

### 3. 编译打包（10 分钟）

1. 解压本项目
2. Android Studio → Open → 选中 SubtitleFloat 文件夹
3. 首次打开会自动下载 Gradle 依赖（需要科学上网会更快）
4. 菜单 Build → Build Bundle(s) / APK(s) → Build APK(s)
5. 完成后右下角会弹出提示，点击 locate，复制 `app-debug.apk` 到手机安装

### 4. 手机上安装和使用

1. 安装 APK（需允许"未知来源"）
2. 打开 App，填入你的 API Key → 保存
3. 点"去授权悬浮窗" → 打开开关 → 返回
4. 点"启动悬浮球"
5. 切到抖音/快手/B站 → 看到喜欢的长视频 → 点分享 → 复制链接
6. 悬浮球变绿 → 点它 → 等待（通常 30-90 秒）→ 字幕弹窗出现

---

## 已知限制 & 你可能需要调整的地方

### 视频解析接口会过期

`VideoParser.kt` 里抖音/快手等的解析逻辑是简化版。各平台的反爬经常变，实际跑起来如果某个平台解析失败：

**方案 A**：去 GitHub 搜持续维护的解析库（关键词：`douyin-parser`、`short-video-parser`），把对应函数替换掉。

**方案 B**：用"分享到其他 App"的方式。改造 AndroidManifest 注册 `ACTION_SEND` 的 IntentFilter，让你的 App 出现在抖音的分享菜单里，从 intent extras 直接拿到视频 URL，比剪贴板方案更稳。

### 通义听悟网页端的免费 10 小时

你提到的网页端每日 10 小时免费额度，是面向终端用户的网页交互，**不直接对应可调用的 API**。
想完全白嫖这部分额度，只能模拟登录 cookie + 调用内部接口，cookie 过期就断、阿里随时可能反爬，长期不可靠。

本项目走的是 DashScope 开放 API（paraformer-v2），需要阿里云账户，但：
- 有一定免费额度（开通即送，具体额度以控制台为准）
- 超出后按量计费，大约几分钱/分钟
- 稳定、正规，不担心断

如果你坚持要接网页版，可以自己在 `TingwuApi.kt` 旁边加一个 `TingwuWebApi.kt`，用 OkHttp 模拟 cookie 登录，思路：
1. 用抓包工具（Charles/Proxyman）抓一次你在网页端提交识别的请求
2. 把 cookie 和请求体复制到代码里
3. 轮询结果接口
这个留给你自己折腾。

### 视频直链能否被通义听悟拉取？

DashScope 的录音文件识别要求 URL 公网可访问。抖音无水印直链通常可以，但有些平台会校验 Referer/UA，如果 DashScope 拉不到，需要：
- 本地先下载到手机 → 上传到临时对象存储 (OSS) → 用 OSS URL 提交
- 或者本地直接跑 Whisper（见下文）

### 想完全离线 + 免费？换成本地 Whisper

把 `TingwuApi.kt` 换成 whisper.cpp 的 JNI 封装：
- 仓库：https://github.com/ggerganov/whisper.cpp
- 下载 `ggml-small.bin` 或 `ggml-medium.bin` 模型
- 手机端识别 8 分钟视频大约 1-3 分钟（取决于手机性能）
- 完全本地，不花钱，不联网

---

## 项目结构

```
SubtitleFloat/
├── build.gradle                    项目根配置
├── settings.gradle
├── gradle.properties
├── app/
│   ├── build.gradle                app模块配置
│   └── src/main/
│       ├── AndroidManifest.xml
│       ├── java/com/example/subtitlefloat/
│       │   ├── MainActivity.kt              主界面
│       │   ├── FloatingService.kt           悬浮球服务 + 剪贴板监听
│       │   ├── VideoParser.kt               各平台视频解析
│       │   ├── TingwuApi.kt                 通义听悟(DashScope)调用
│       │   └── SubtitleDisplayActivity.kt   字幕展示
│       └── res/
│           ├── layout/                      XML布局
│           ├── drawable/                    悬浮球图标
│           └── values/
└── README.md
```

---

## 下一步你可能想加的功能

- 字幕历史记录（SQLite 存起来）
- 字幕翻译（接 DeepL 或 Google Translate API）
- 字幕摘要（接 DashScope 的 qwen 模型，让它总结长视频）
- 视频下载到本地（加个下载按钮）
- 支持从抖音分享菜单直接调起（Intent Filter）

---

## 法律与合规提醒

- 本工具仅供个人学习研究使用
- 请勿批量抓取、传播他人视频内容
- 各平台的视频版权归原作者和平台所有
- 通义听悟 API 的使用请遵守阿里云服务条款
