<div align="center">

<img src="site/favicon.svg" width="88" height="88" alt="成绩册 · 个人版 Logo" />

# 成绩册 · 个人版

**面向学生个人的纯单机离线 Android 成绩管理与学情分析客户端**

高透液态玻璃双端界面 · 四大查分平台同步 · Excel / CSV 全班成绩单离线解析 · 69 枚离线成长成就

<p>
  <a href="https://grade.202991001.xyz/">
    <img src="https://img.shields.io/badge/官方网站-grade.202991001.xyz-2d5b94?style=for-the-badge&logo=googlechrome&logoColor=white" alt="官方网站" />
  </a>
  <a href="https://github.com/pengyuyan29/gradebook-personal/releases/latest">
    <img src="https://img.shields.io/github/v/release/pengyuyan29/gradebook-personal?style=for-the-badge&color=16a34a&label=最新正式版" alt="Latest Release" />
  </a>
  <a href="./LICENSE">
    <img src="https://img.shields.io/badge/开源协议-MIT-0f172a?style=for-the-badge" alt="MIT License" />
  </a>
</p>

<p>
  <img src="https://img.shields.io/badge/Android-8.0%2B-3ddc84?style=flat-square&logo=android&logoColor=white" alt="Android 8.0+" />
  <img src="https://img.shields.io/badge/Kotlin-Jetpack%20Compose-7f52ff?style=flat-square&logo=kotlin&logoColor=white" alt="Kotlin Compose" />
  <img src="https://img.shields.io/badge/存储模式-100%25%20本地离线-0284c7?style=flat-square" alt="100% 本地离线" />
  <img src="https://img.shields.io/badge/凭证加密-AndroidKeyStore%20AES--GCM-f59e0b?style=flat-square" alt="AES-GCM 加密" />
  <img src="https://img.shields.io/badge/包名-cn.gradebook.personal-64748b?style=flat-square" alt="Package Name" />
</p>

<p>
  <a href="https://grade.202991001.xyz/"><strong>🌐 访问官网</strong></a>
  &nbsp;·&nbsp;
  <a href="https://github.com/pengyuyan29/gradebook-personal/releases/download/v1.0.2/gradebook-personal-1.0.2.apk"><strong>⬇️ 直接下载 APK</strong></a>
  &nbsp;·&nbsp;
  <a href="#-核心亮点"><strong>✨ 核心亮点</strong></a>
  &nbsp;·&nbsp;
  <a href="#-查分同步与成绩单导入"><strong>📥 同步与导入</strong></a>
  &nbsp;·&nbsp;
  <a href="#-版本选择个人版-vs-班级版"><strong>🔀 版本对比</strong></a>
  &nbsp;·&nbsp;
  <a href="#-源码构建与发布"><strong>🛠️ 本地构建</strong></a>
</p>

</div>

---

> [!TIP]
> **零服务器、开箱即用、隐私完全归你所有**：无需自建后端、无需注册第三方账号，全部历次成绩、小测记录、答题卡原图缓存与成就档案仅存于本机存储，**零遥测、零广告、零云端上传**。独立包名 `cn.gradebook.personal`，可与班级版 [`grade-manager`](https://github.com/pengyuyan29/grade-manager) 同机共存。

---

## ✨ 核心亮点

<table>
  <tr>
    <td width="50%" valign="top">
      <h3>🧊 液态玻璃双端自适应 UI</h3>
      <ul>
        <li>延续纯无色高透液态玻璃与柔和浮起光影，手机端采用单手悬浮胶囊导航，平板端自动展开左右等高 Bento 双栏。</li>
        <li><strong>可调玻璃质感</strong>：支持在「外观与透明度」实时拖动调节玻璃不透明度（5%–90%）与模糊柔焦强度（20%–240%），更新弹窗与指引浮层采用高可读磨砂玻璃。</li>
        <li><strong>长标题横向滚动</strong>：超长考试名与页面标题自动单行 marquee 横向滚动，不换行撑高卡片，并尊重系统「减少动态效果」。</li>
      </ul>
    </td>
    <td width="50%" valign="top">
      <h3>📊 全考横比与多维学情分析</h3>
      <ul>
        <li><strong>≥6 科全考智能横比</strong>：自动识别九科全考、六科理/文、3+1+2 等全科考试，横向趋势、班均基线与跨场成就自动剔除单科/小测干扰（单场视图仍可随时查阅全部小测）。</li>
        <li><strong>总分 / 理科 / 文科一键切换</strong>：首页展示得分率大字、同场班均刻度圆环、班排/年排变化与优劣势学科诊断。</li>
        <li><strong>多维趋势与九科热力图</strong>：按全部、学期、学年或单场筛选，对比个人与班均双线趋势、排名轨迹与学科热力矩阵。</li>
      </ul>
    </td>
  </tr>
  <tr>
    <td width="50%" valign="top">
      <h3>🏆 69 枚离线成就殿堂与闪光小徽章</h3>
      <ul>
        <li>内置 5 档稀有度（普通 / 稀有 / 史诗 / 传说 / 神话）与「星辉纹章」矢量图腾，全离线实时求值。</li>
        <li><strong>移动端 3 列正方形大徽章方阵</strong>：徽章占满方格主体，点击展开大勋章详情、解锁进度与佩戴操作。</li>
        <li><strong>纯图标动态闪光小徽章</strong>：名字后方改用按稀有度雕刻的微型几何纹章 + 全息扫光 + 微星芒闪烁，不再堆砌汉字胶囊。</li>
      </ul>
    </td>
    <td width="50%" valign="top">
      <h3>📖 离线回顾、本地备份与应用内升级</h3>
      <ul>
        <li><strong>考试回顾 & 学年回顾</strong>：无需教师开放，本地即可随时生成成长杂志 / 星空旅程 / 校园手账三种主题的沉浸式复盘卡片。</li>
        <li><strong>原子写盘 + JSON 备份恢复</strong>：内置滚动 <code>.bak</code> 容灾，支持通过系统文件选择器导出或恢复完整 JSON 档案（支持合并导入 / 完全替换）。</li>
        <li><strong>GitHub Releases 自动检测更新</strong>：内置 SHA-256 完整性校验与固定签名覆盖升级，一键直装新版。</li>
      </ul>
    </td>
  </tr>
</table>

---

## 📥 查分同步与成绩单导入

### 1. 四大查分平台统一同步中心

入口收纳于 **「我的 → 设置与账号 → 查分平台账号」**，按需绑定你所在学校使用的平台即可，多平台按 `(source, externalId)` 独立隔离共存，所有会话凭证经 **AndroidKeyStore AES-GCM** 加密存储于本机：

| 平台 | 支持登录方式 | 同步能力 |
| :--- | :--- | :--- |
| **新教育** (`xinjiaoyu.com`) | 账号密码 · 短信验证码 · 扫码登录 | 历年考试、班均 / 排名、赋分与原始分切换、小题得分与答题卡原图缩放 |
| **好分数** (`haofenshu.com`) | 账号密码（自动识别学生/家长）· 官方网页登录 · Cookie | 历次考试总分 / 单科、排名数据与小题扫描原图 |
| **智学网** (`zhixue.com`) | 官方网页登录 · Cookie | 按 `XToken` 签名协议拉取历年考试记录与单科原卷扫描图 |
| **七天网络** (`7net.cc`) | 账号密码 · 官方网页登录 · `7netticket` | 已认领考试成绩、总分 / 学科表现与逐题明细 |

> [!NOTE]
> 所有网页登录均在应用内可见官方页面由用户本人亲自完成，不绕过任何身份校验或人机验证；所有凭证仅保存在设备本地硬件加密区。

### 2. 全班成绩单 & 多格式零依赖离线导入

没有查分平台账号？也可以直接导入学校下发的成绩表，**全流程本地离线解析，绝不上传任何同学数据**：

- **支持格式**：Excel（`.xlsx`，支持多工作表切换）、CSV / TSV（自动识别 UTF-8 / UTF-8 BOM / GB18030 中文编码）、直接粘贴微信 / QQ / Excel 表格文本。
- **全班 / 年级成绩单模式**：自动跳过表头标题与汇总行、识别缺考空值，按竞争排名规则（`1, 2, 2, 4`）自动算出各科与总分的**班均、年均、班排与年排**，点选自己的姓名即可一键入库。
- **个人历次成绩表模式**：每行一场考试，一次批量导入多场历史成绩；亦支持随时手工录入或微调单场记录。

```mermaid
flowchart LR
    A["四大查分平台同步<br/>新教育 / 好分数 / 智学网 / 七天网络"] --> D["本地离线仓库<br/>原子落盘 + .bak 容灾"]
    B["全班 / 个人成绩单导入<br/>.xlsx / .csv / .tsv / 粘贴文本"] --> D
    C["手动录入与编辑<br/>任意科目组合"] --> D
    D --> E["≥6科全考横比分析<br/>趋势 / 排名 / 九科热力图"]
    D --> F["离线成就引擎<br/>69枚勋章 + 闪光微徽章"]
    D --> G["考试与学年回顾<br/>三套沉浸式主题"]
    D --> H["JSON 备份与恢复<br/>合并 / 完全替换"]
```

---

## 🔀 版本选择：个人版 vs 班级版

「成绩册」提供两套独立开源方案，可按使用场景选择，亦可同机共存安装：

| 对比维度 | **成绩册 · 个人版**（本仓库） | **成绩管理系统 · 班级版**（[`grade-manager`](https://github.com/pengyuyan29/grade-manager)） |
| :--- | :--- | :--- |
| **适用对象** | 学生个人 / 家长自用 | 教师、班主任、教研组、全班师生协作 |
| **是否需要服务器** | ❌ **纯单机离线**，装上即用 | ✅ 需自建零依赖 Node.js 服务（支持电脑 / VPS / NAS） |
| **数据来源** | 四大查分平台同步 · Excel/CSV 成绩单离线导入 · 手动录入 | 教师批量导入全班成绩、答题卡扫描件与发布管理 |
| **成就体系** | 69 枚离线个人成就 + 正方形大徽章 + 闪光小徽章 | 76 枚个人与班级集体成就 + 班级成就榜 + Web / App 双端同步 |
| **Android 包名** | `cn.gradebook.personal` | `cn.gradebook.app` |
| **官方展示页** | **[https://grade.202991001.xyz/](https://grade.202991001.xyz/)** | **[https://pengyuyan29.github.io/grade-manager/](https://pengyuyan29.github.io/grade-manager/)** |

---

## ⬇️ 安装与校验

1. **官网下载（推荐）**：访问 **[https://grade.202991001.xyz/](https://grade.202991001.xyz/)** 查看最新版本特性与 SHA-256 校验值。
2. **GitHub Releases 直链**：下载 [`gradebook-personal-1.0.2.apk`](https://github.com/pengyuyan29/gradebook-personal/releases/download/v1.0.2/gradebook-personal-1.0.2.apk)。
3. **固定签名证书指纹（SHA-256）**：
   ```text
   60cf5cb8cf4afd14eb7874748d4737aea6535c52c729d94924fcec7e0a3009cf
   ```
   后续所有正式版本沿用同一固定签名，支持无缝覆盖升级且保留全部本地成绩数据。

---

## 🛠️ 源码构建与发布

> [!IMPORTANT]
> **构建规范**：本仓库日常构建与对外交付**一律仅构建固定签名正式版 Release APK，不再打 Debug 包**。`scripts/build-android.ps1 -Variant Release` 已自动包含全部单元测试（`testDebugUnitTest`）、Android Lint（`lintDebug` / `lintVitalRelease`）及 `apksigner` 证书指纹校验。

<details>
<summary><strong>点击展开：本地环境准备、Release 构建与一键发版命令</strong></summary>

前置环境：**JDK 17/21**、**Android 36 SDK** 与 **PowerShell 5.1+**。可在根目录创建 `.env.android.local`（已被 `.gitignore` 忽略）指定本机 `ANDROID_HOME`、`JAVA_HOME` 与 `GRADLE_USER_HOME`。

```powershell
# 1. 配置固定正式签名（首次构建前执行一次）
Copy-Item android/signing/signing.properties.example android/signing/signing.properties
# 编辑 android/signing/signing.properties 填入密钥库路径与密码（严禁提交到 Git）

# 2. 构建固定签名 Release APK + 单测 + Lint + 证书指纹核验 + 同步版本清单与官网
powershell -ExecutionPolicy Bypass -File .\scripts\build-android.ps1 -Variant Release -UpdateManifest

# 3. 一键全链路发布（构建 Release -> 验签 -> 同步版本 -> 推送代码与 Tag -> 发布 GitHub Release 并上传 APK）
powershell -ExecutionPolicy Bypass -File .\scripts\publish-release.ps1 -Build
```

</details>

<details>
<summary><strong>点击展开：仓库目录结构</strong></summary>

```text
gradebook-personal/
├── README.md                      # 项目说明文档
├── LICENSE                        # MIT 开源许可证
├── android/                       # Kotlin + Jetpack Compose 独立离线 Android 工程
│   ├── version.properties         # 唯一版本源（VERSION_NAME / VERSION_CODE）
│   ├── signing/                   # 签名配置模板与固定证书指纹基准
│   └── app/src/main/java/cn/gradebook/personal/
│       ├── data/                  # 离线仓库、四大平台同步、成绩单解析、69 枚成就引擎、回顾引擎
│       └── ui/                    # 液态玻璃组件、可调透明度、磨砂弹窗、成就殿堂、学情分析
├── release/android-latest.json    # 最新正式版元数据清单（SHA-256 / 体积 / 更新日志）
├── scripts/                       # Release 构建、版本同步与一键发版脚本
└── site/                          # 官方网站源码（部署至 https://grade.202991001.xyz/）
```

</details>

---

## 📄 开源协议

本项目基于 **[MIT License](./LICENSE)** 开源发布。欢迎 Star ⭐、Fork、提交 Issue 反馈问题或发起 Pull Request。
