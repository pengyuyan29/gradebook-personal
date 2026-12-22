# 成绩册 · 个人版（独立单机 Android 客户端）

面向学生个人的完全离线单机版成绩管理与学情分析 App，独立包名 `cn.gradebook.personal`，可与教师/班级版 `cn.gradebook.app` 共存安装。

## 核心能力

1. **完整复用高透液态玻璃 UI 与分析体系**：
   - 手机悬浮胶囊 / 平板双栏 Bento 布局，跟随系统 / 浅色 / 深色主题与减弱透明/动效开关。
   - 首页得分率大字 + 同场班均圆环对比 + 优劣势学科诊断 + 总成绩/文科/理科三维度切换。
   - 学情分析页：按全部 / 学期 / 学年 / 单场筛选，个人 vs 班均双线趋势、排名趋势、九科热力图。
   - 考试回顾与学年回顾：离线全量开放，支持成长杂志 / 星空旅程 / 校园手账三种主题。
   - 69 项离线个人成长成就与炫彩徽章佩戴（含单科与总分限时称号连续保持统计）。

2. **多平台成绩同步中心（四大查分平台独立共存、本地加密保存凭证）**：
   - **新教育 (`xinjiaoyu.com`)**：支持 **账号密码 / 短信验证码 / 扫码登录**，拉取历年考试、各科与总分成绩/班均/排名（尊重学校可见性开关）、赋分/原始分口径切换，以及小题明细与答题卡原图/批阅图。
   - **好分数 (`haofenshu.com` / `hfs-be.yunxiao.com`)**：支持 **账号密码（自动识别学生/家长角色）/ 官方网页登录 / Cookie (`hfs-session-id`) 导入**，拉取历次考试总分、单科班均/年均/排名与小题得分/答题卡扫描图。
   - **智学网 (`zhixue.com` · 科大讯飞)**：支持 **内置官方网页登录（由用户本人完成登录与验证）/ Cookie 导入**，按智学网 `XToken` 签名协议拉取历年考试、各科成绩/等级与单科小题得分/原卷扫描图。
   - **七天网络 (`7net.cc`)**：支持 **账号密码 / 官方网页登录 / `7netticket` 凭证导入**，拉取已认领考试、各科与逐题得分。
   - 所有平台登录凭证均使用 AndroidKeyStore AES-GCM 加密保存在本机，多平台按 `(source, externalId)` 隔离存储互不覆盖，并支持顶部一键同步全部已连接平台。

3. **完全离线手动管理与本地备份**：
   - 支持离线新建、编辑、删除考试与各科成绩，可自定义科目与满分，支持手动补录班排/年排/班均（重新同步任意平台时默认保留手动修订）。
   - 支持通过系统文件选择器导出/恢复完整 JSON 备份（含合并导入与完全替换两种模式）。

## 本地构建与发布规范

> **重要规范**：日常构建与交付**一律仅构建固定签名正式版 Release APK，不要再打 Debug 包**。`build-android.ps1` 在构建 Release 的同时会自动运行全部单元测试、Lint 检查与 `apksigner` 证书指纹核验。

在仓库根目录执行：

```powershell
# 构建固定签名 Release APK + 全部单元测试 + Lint + 证书指纹核验 + 同步版本清单
powershell -ExecutionPolicy Bypass -File .\scripts\build-android.ps1 -Variant Release -UpdateManifest

# 一键发布 GitHub Release 并更新 GitHub Pages 官网
powershell -ExecutionPolicy Bypass -File .\scripts\publish-release.ps1 -Build

# 真实新教育账号脱敏探测（核对贵校接口字段）
node scripts/probe-xinjiaoyu.mjs
```
