# 成绩册 · 个人版（Gradebook Personal）

> 面向学生个人的完全离线单机版 Android 成绩管理与学情分析客户端（MIT 开源）。独立包名 `cn.gradebook.personal`，可与班级版 [`pengyuyan29/grade-manager`](https://github.com/pengyuyan29/grade-manager) 共存安装。

- **开源官网与下载**：https://pengyuyan29.github.io/gradebook-personal/
- **最新安装包下载**：[`gradebook-personal-1.0.1.apk`](https://github.com/pengyuyan29/gradebook-personal/releases/download/v1.0.1/gradebook-personal-1.0.1.apk)

---

## 核心特性

1. **高透液态玻璃手机/平板双端体验**
   - 完整延续纯无色高透液态玻璃视觉，手机端悬浮液态胶囊单手切换，平板端自动展开左右等高对齐 Bento 双栏。
   - 首页得分率大字 + 同场班均刻度圆环 + 优劣势学科诊断 + 总分 / 理科 / 文科三维度切换。
   - 学情分析支持按全部 / 学期 / 学年 / 单场筛选，提供个人 vs 班均双线趋势、排名趋势、九科热力图。
   - 考试回顾与学年回顾全量离线开放（成长杂志 / 星空旅程 / 校园手账三种主题），内置 **69 枚离线个人成长成就与炫彩徽章**。

2. **四大查分平台统一同步中心**
   - **新教育 (`xinjiaoyu.com`)**：账号密码 / 短信验证码 / 扫码登录，支持历年考试、班均/排名、赋分/原始分切换与小题答题卡原图缩放。
   - **好分数 (`haofenshu.com`)**：账号密码（自动识别学生/家长角色）/ 官方网页登录 / Cookie 导入，拉取历次考试与小题扫描图。
   - **智学网 (`zhixue.com`)**：官方网页登录 / Cookie 导入，按 `XToken` 签名协议拉取历年考试与单科原卷扫描图。
   - **七天网络 (`7net.cc`)**：账号密码 / 官方网页登录 / `7netticket` 导入，拉取已认领考试与逐题得分。
   - 所有会话凭证均经 **AndroidKeyStore AES-GCM** 加密保存在本机，多平台按 `(source, externalId)` 独立隔离共存。

3. **全班成绩单与多格式离线导入引擎（零外部依赖）**
   - 支持直接导入 **Excel (`.xlsx`)**（含多工作表选择）、**CSV / TSV**（自动兼容 UTF-8 / UTF-8 BOM / GB18030 中文编码）以及 **直接粘贴微信/QQ/Excel 表格文本**。
   - **全班/年级成绩单模式**：自动跳过标题与汇总行、剔除缺考单元格，按「同分同名次」(1, 2, 2, 4) 精准算出各科与总分的**班均、年均、班排与年排**，搜索或点选自己的姓名即可一键入库（全离线解析，不上传任何同学信息）。
   - **个人历次成绩表模式**：每行为一场考试，一次批量导入多场历史记录。

4. **本地备份与应用内更新**
   - 原子写盘 + 滚动 `.bak` 容灾，支持通过系统文件选择器导出/恢复完整 JSON 备份（合并导入 / 完全替换）。
   - 接入 GitHub Releases 应用内自动检测更新、SHA-256 完整性校验与系统安装器一键升级，后续所有正式版沿用同一固定签名无缝覆盖安装。

---

## 本地构建与发布流程（对齐原版）

> **构建规范**：本仓库日常构建与对外交付**一律仅构建固定签名正式版 Release APK，不再打 Debug 包**（`build-android.ps1` 已自动包含全部单元测试 `testDebugUnitTest`、Android Lint `lintDebug` 及 `apksigner` 证书指纹校验，无需单独打 Debug APK）。

仓库根目录执行：

```powershell
# 1. 配置固定正式签名（首次构建前执行一次）
Copy-Item android/signing/signing.properties.example android/signing/signing.properties
# 编辑 android/signing/signing.properties 填入密钥库路径与密码（已被 .gitignore 忽略）

# 2. 构建固定签名 Release APK + 单测 + Lint + 证书指纹核验 + 同步版本清单与 site/
powershell -ExecutionPolicy Bypass -File .\scripts\build-android.ps1 -Variant Release -UpdateManifest

# 3. 一键全链路发布（构建 Release -> 验签 -> 同步版本 -> 推送代码与 Tag -> 发布 GitHub Release 并上传 APK）
powershell -ExecutionPolicy Bypass -File .\scripts\publish-release.ps1 -Build
```

## 开源协议

基于 [MIT License](LICENSE) 开源。
