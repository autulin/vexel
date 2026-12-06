# Vexel

> 一款基于 Material Design 3 与极简编辑阅读美学打造的 Android 原生 V2EX 客户端。

Vexel 旨在提供专注、流畅且克制的移动端 V2EX 社区阅读体验，完整覆盖原生及网页兜底两步验证登录、全分区与节点浏览、主题发布与快捷回复、Sov2ex 全文搜索、每日自动签到以及多项沉浸式阅读增强功能。

---

## 界面预览

| 探索首页（浅色） | 帖子详情与热评（暗黑） | 成员个人主页 | 节点广场（暗黑） |
| :---: | :---: | :---: | :---: |
| <img src="docs/screenshots/01_explore_light.png" alt="探索首页" width="210" /> | <img src="docs/screenshots/02_topic_detail_dark.png" alt="帖子详情与热评" width="210" /> | <img src="docs/screenshots/03_member_profile_light.png" alt="成员个人主页" width="210" /> | <img src="docs/screenshots/04_nodes_dark.png" alt="节点广场" width="210" /> |

---

## 核心特性

### 视觉与沉浸式阅读
- **Material Design 3 & 动态取色**：Android 12+ 自动融合系统壁纸色调（Material You），低版本及关闭动态取色时提供定制「温润米白 + 深石板青 + 陶土红」高雅阅读色板。
- **暗黑模式与护眼排版**：支持跟随系统 / 浅色阅读 / 深色护眼切换，内置 **纯黑 AMOLED** 开关与正文阅读字号自由缩放（85% – 125%）。
- **滑动自动隐藏栏位**：向下滑动列表或阅读长贴时，自动平滑收起顶部标题/分区 Tab、底部导航栏、发帖按钮与底部回复栏，扩大阅读视野；轻向上滑即可柔和恢复。
- **多屏自适应布局**：全面屏 Edge-to-Edge 安全区适配，手机端使用底部 `NavigationBar`，平板/大屏自动切换为侧边 `NavigationRail`。

### 登录与安全
- **原生登录 + 两步验证（2FA）**：自动解析动态登录表单与图形验证码（支持点击刷新），无缝衔接 6 位 TOTP 动态验证码校验与剪贴板一键粘贴。
- **网页登录兜底**：遇到 Cloudflare 人机验证或第三方登录时，可一键切换至应用内安全网页登录并自动将 `A2` 会话 Cookie 同步至客户端网络层。

### 浏览、互动与阅读增强
- **全分区与节点索引**：支持横向滑动切换 V2EX 全部经典分区，支持全量节点搜索、分类筛选、常用节点星标收藏与节点内分页浏览。
- **深度回复体验**：
  - **楼层高亮与 OP 标识**：清晰标注楼层号（`#1`、`#2`…）、楼主徽章及高赞感谢高亮。
  - **@提及对话追踪**：点击回复中的 `@用户名` 芯片，立即弹出时间线对话追踪面板并支持一键定位跳转对应楼层。
  - **仅看楼主与多维排序**：支持一键开启「仅看楼主」，并在「顺序 / 倒序 / 热门（按感谢数）」之间即时切换。
  - **图片全屏缩放预览**：帖子正文、附言及回复中的图片均支持点击打开全屏灯箱，支持双指缩放、双击放大与多图左右滑动。
- **发帖与快捷互动**：支持选择节点、Markdown / 纯文本切换与发帖前排版预览；详情页支持快捷引用回复、感谢主题/回复、收藏主题与系统分享。

### 搜索、自动签到与本地缓存
- **Sov2ex 全文搜索**：支持毫秒级全文检索、相关性/发布时间排序、指定节点/作者高级筛选、节点直达联想及本地搜索历史记录。
- **双通道每日自动签到**：支持启动时静默检测签到、手动一键签到，以及基于 `WorkManager` 的每日联网后台自动续签（可选轻量通知提醒）。
- **浏览历史与离线缓存**：基于 Room 数据库自动记录阅读轨迹并缓存已读主题正文与回复，断网或弱网环境下仍可顺畅回看。

---

## 技术栈

- **语言与并发**：Kotlin、Coroutines、StateFlow / Flow
- **UI 框架**：Jetpack Compose、Material 3、Type-safe Navigation Compose
- **网络与解析**：OkHttp（持久化 `CookieJar`）、Retrofit + Moshi、Jsoup（HTML 结构与动态 `once` 令牌解析）
- **本地持久化**：Room（KSP 编译，用于缓存与历史记录）、Preferences DataStore（主题、偏好与会话持久化）
- **后台任务与图片**：WorkManager（每日自动签到）、Coil（头像与帖子图片加载）
- **字体**：本地打包 `Plus Jakarta Sans` 与 `JetBrains Mono`

---

## 构建与运行

### 环境要求
- Android Studio Ladybug 或更高版本
- JDK 11+
- Android SDK 36（`minSdk = 24`，`targetSdk = 36`）

### 本地编译
```bash
git clone https://github.com/<你的用户名>/Vexel.git
cd Vexel
./gradlew :app:assembleDebug
```
或在 Android Studio 中直接打开项目根目录并运行 `app` 配置。

### GitHub Actions 自动打包正式 Release APK

仓库已内置 `.github/workflows/android-release.yml`，推送到 `main` 分支、打 `v*` 标签或手动触发工作流时，将自动运行单元测试、编译 R8 混淆瘦身后的签名正式包，并发布到 **GitHub Releases** 与 **Actions Artifacts**。

首次使用前需在 GitHub 仓库的 **Settings → Secrets and variables → Actions** 中添加以下 3 个 Secret（签名别名需为 `upload`）：

1. 生成签名证书（若已有 `.jks` 且别名为 `upload` 可跳过）：
   ```bash
   keytool -genkeypair -v -keystore my-upload-key.jks -alias upload -keyalg RSA -keysize 2048 -validity 10000
   ```
2. 将证书转为单行 Base64：
   ```bash
   base64 -w 0 my-upload-key.jks   # Linux
   base64 -i my-upload-key.jks | tr -d '\n'   # macOS
   ```
3. 在 GitHub Repository Secrets 中配置：
   - `KEYSTORE_BASE64`：上一步生成的 Base64 字符串
   - `STORE_PASSWORD`：Keystore 密码
   - `KEY_PASSWORD`：`upload` 密钥密码

---

## 免责声明

Vexel 为开源第三方 V2EX 客户端，与 V2EX 官方无隶属关系。所有帖子、回复及账号数据均直接与 [v2ex.com](https://www.v2ex.com) 及 [sov2ex.com](https://www.sov2ex.com) 交互，客户端不会向任何第三方服务器上传您的登录凭证或 Cookie。
