'use strict';
/**
 * 成绩册·个人版 GitHub Pages 展示页：
 * - 实时拉取 GitHub Releases API 展示最新版本号、APK 体积、更新日志与 SHA-256；
 * - 提供手机/平板、浅色/深色、文理科实时交互预览；
 * - 提供全班成绩单导入示例与开源本地构建/发布命令。
 */
(function initGithubPages() {
  const REPO = 'pengyuyan29/gradebook-personal';
  const API_URL = `https://api.github.com/repos/${REPO}/releases/latest`;

  const PREVIEW_DATA = {
    total: {
      sub: '第二次月考 · 全部九科',
      label: '本场总分',
      score: '886.5',
      full: '/ 1050',
      pct: 84,
      rank: '第 3 名',
      delta: '↑ 较上次 +4',
      trendTag: '连续 3 场上升',
      line: 'M8 50 C 52 46, 78 36, 120 28 C 162 20, 194 22, 232 10',
      area: 'M8 50 C 52 46, 78 36, 120 28 C 162 20, 194 22, 232 10 L 232 62 L 8 62 Z',
      subjects: [
        { name: '语文', score: 126, full: 150, avg: 74, color: '#5B8FF9' },
        { name: '数学', score: 138, full: 150, avg: 76, color: '#5AD8A6' },
        { name: '英语', score: 132, full: 150, avg: 78, color: '#9B86F7' },
        { name: '物理', score: 89, full: 100, avg: 72, color: '#F6A95F' },
        { name: '化学', score: 86, full: 100, avg: 75, color: '#EC79A6' },
        { name: '历史', score: 84, full: 100, avg: 73, color: '#56C2D6' },
      ],
    },
    science: {
      sub: '第二次月考 · 理科六科',
      label: '理科总分',
      score: '653.5',
      full: '/ 750',
      pct: 87,
      rank: '第 2 名',
      delta: '↑ 较上次 +3',
      trendTag: '理科优势显著',
      line: 'M8 46 C 54 40, 80 30, 120 22 C 162 18, 194 16, 232 8',
      area: 'M8 46 C 54 40, 80 30, 120 22 C 162 18, 194 16, 232 8 L 232 62 L 8 62 Z',
      subjects: [
        { name: '语文', score: 126, full: 150, avg: 74, color: '#5B8FF9' },
        { name: '数学', score: 138, full: 150, avg: 76, color: '#5AD8A6' },
        { name: '英语', score: 132, full: 150, avg: 78, color: '#9B86F7' },
        { name: '物理', score: 89, full: 100, avg: 72, color: '#F6A95F' },
        { name: '化学', score: 86, full: 100, avg: 75, color: '#EC79A6' },
        { name: '生物', score: 82.5, full: 100, avg: 74, color: '#7AC97E' },
      ],
    },
    arts: {
      sub: '第二次月考 · 文科六科',
      label: '文科总分',
      score: '629.0',
      full: '/ 750',
      pct: 84,
      rank: '第 5 名',
      delta: '↑ 较上次 +2',
      trendTag: '稳步提升中',
      line: 'M8 52 C 52 48, 82 42, 120 32 C 162 28, 194 24, 232 16',
      area: 'M8 52 C 52 48, 82 42, 120 32 C 162 28, 194 24, 232 16 L 232 62 L 8 62 Z',
      subjects: [
        { name: '语文', score: 126, full: 150, avg: 74, color: '#5B8FF9' },
        { name: '数学', score: 138, full: 150, avg: 76, color: '#5AD8A6' },
        { name: '英语', score: 132, full: 150, avg: 78, color: '#9B86F7' },
        { name: '政治', score: 78, full: 100, avg: 71, color: '#6FB3F2' },
        { name: '历史', score: 84, full: 100, avg: 73, color: '#56C2D6' },
        { name: '地理', score: 71, full: 100, avg: 69, color: '#F3C65F' },
      ],
    },
  };

  const GUIDES = {
    class_sheet: {
      badge: '全班 / 年级成绩单导入',
      title: '支持 Excel (.xlsx) / CSV / TSV 或直接粘贴群成绩表',
      desc: '完全离线解析整班或整年级表格：自动识别表头与满分、剔除「平均分/缺考」等干扰行，按同分同名次 (1,2,2,4) 计算各科与总分的班均、年均、班排与年排，选中你的姓名一键入库。',
      code: `班级,学号,姓名,语文(150),数学(150),英语(150),物理(100),化学(100),生物(100)
高二(1)班,101,林同学,122,138,135,91,90,92
高二(1)班,102,陈同学,118,132,131,86,88,90
高二(1)班,103,周同学,114,121,126,78,82,85`,
      tips: [
        '支持多工作表（Sheet）切换，自动兼容 Windows Excel 导出的 GBK/GB18030 与 UTF-8 编码',
        '单班表格自动计算班均与班排，若表格自带「年级排名/联考排名」列会自动保留',
        '多班/全年级表格同时精确计算班均、年均、单科与总分班排/年排',
        '所有同学数据仅在内存实时计算，最终只保存你的个人记录与统计均分/名次',
      ],
    },
    history_sheet: {
      badge: '个人历次成绩表批量导入',
      title: '每行为一场考试，一次导入整学期历史记录',
      desc: '如果你平时用 Excel 或备忘录记录自己的历次考试成绩，直接选择文件或复制粘贴即可一次性批量导入多场考试。',
      code: `考试名称\t日期\t语文\t数学\t英语\t物理\t化学\t生物\t班排\t年排
高二第一次月考\t2026-09-26\t114\t121\t126.5\t78\t82\t85\t6\t72
高二期中联考\t2026-11-08\t118\t132\t131\t86\t88\t90\t3\t38
高二第二次月考\t2026-12-12\t122\t138\t135.5\t91\t90\t92\t1\t16`,
      tips: [
        '自动根据表头识别模式（含「考试名称」无「姓名」自动切到历次表模式，也可手动切换）',
        '自动从日期推算学年与上/下学期，也可导入后随时编辑修改',
        '按「考试名称 + 日期」自动去重，不会产生重复场次',
      ],
    },
    powershell: {
      badge: '开源源码构建与一键发布',
      title: '对齐原版签名门禁与 GitHub Releases 全链路发版',
      desc: '克隆仓库后配置好本地固定签名密钥库（android/signing/signing.properties），即可一条命令完成签名构建、指纹验签、单测/Lint、版本同步与 GitHub Release 发布。',
      code: `# 1. 克隆仓库
git clone https://github.com/pengyuyan29/gradebook-personal.git
cd gradebook-personal

# 2. 正式固定签名 Release 构建（含全部单测、Lint、指纹验签与清单同步；不打 Debug 包）
powershell -ExecutionPolicy Bypass -File .\\scripts\\build-android.ps1 -Variant Release -UpdateManifest

# 3. 一键提交代码、打 Tag、发布 GitHub Release 并触发 Pages 部署
powershell -ExecutionPolicy Bypass -File .\\scripts\\publish-release.ps1 -Build`,
      tips: [
        'android/signing/signing.properties 与 *.jks 已被 .gitignore 严格排除，发版脚本会二次拦检防止私钥泄漏',
        'build-android.ps1 自动使用 apksigner 核验固定证书 SHA-256 指纹，杜绝签名漂移导致无法覆盖安装',
        '每次推送 main 分支会自动通过 GitHub Actions 重新部署本官网下载页',
      ],
    },
  };

  let currentGuideKey = 'class_sheet';
  let currentSha = document.getElementById('sha256Text')?.textContent?.trim() || '';

  function formatBytes(bytes) {
    if (!bytes || bytes <= 0) return '—';
    if (bytes >= 1024 * 1024) return `${(bytes / (1024 * 1024)).toFixed(1)} MB`;
    return `${Math.round(bytes / 1024)} KB`;
  }

  function showToast(msg) {
    const el = document.getElementById('pageToast');
    if (!el) return;
    el.textContent = msg;
    el.classList.add('is-show');
    clearTimeout(showToast._t);
    showToast._t = setTimeout(() => el.classList.remove('is-show'), 2200);
  }

  function renderPreviewGroup(groupKey) {
    const data = PREVIEW_DATA[groupKey] || PREVIEW_DATA.total;
    const set = (id, text) => {
      const node = document.getElementById(id);
      if (node) node.textContent = text;
    };
    set('mockExamSub', data.sub);
    set('mockScoreLabel', data.label);
    set('mockScoreVal', data.score);
    set('mockScoreFull', data.full);
    set('mockRingPct', `${data.pct}%`);
    set('mockRankVal', data.rank);
    set('mockDeltaVal', data.delta);
    set('mockTrendTag', data.trendTag);

    const ring = document.getElementById('mockRingCircle');
    if (ring) {
      const c = 2 * Math.PI * 22;
      ring.style.strokeDasharray = `${c}`;
      ring.style.strokeDashoffset = `${c * (1 - data.pct / 100)}`;
    }
    const line = document.getElementById('mockTrendLine');
    const area = document.getElementById('mockTrendArea');
    if (line) line.setAttribute('d', data.line);
    if (area) area.setAttribute('d', data.area);

    const list = document.getElementById('mockSubjectList');
    if (list) {
      list.textContent = '';
      data.subjects.forEach((s) => {
        const pct = Math.min(100, Math.round((s.score / s.full) * 100));
        const row = document.createElement('div');
        row.className = 'mock-sub-row';
        row.innerHTML = `
          <div class="mock-sub-top">
            <span>${s.name}</span>
            <strong>${s.score}<small>/${s.full}</small></strong>
          </div>
          <div class="mock-bar-track">
            <span class="mock-bar-fill" style="width:${pct}%;background:${s.color}"></span>
            <i class="mock-bar-avg" style="left:${s.avg}%"></i>
          </div>
        `;
        list.appendChild(row);
      });
    }
  }

  function renderGuide() {
    const info = GUIDES[currentGuideKey] || GUIDES.class_sheet;
    const set = (id, text) => {
      const node = document.getElementById(id);
      if (node) node.textContent = text;
    };
    set('deployBadge', info.badge);
    set('deployTitle', info.title);
    set('deployDesc', info.desc);
    set('deployCode', info.code);
    const tips = document.getElementById('deployTips');
    if (tips) {
      tips.textContent = '';
      info.tips.forEach((t) => {
        const li = document.createElement('li');
        li.textContent = t;
        tips.appendChild(li);
      });
    }
  }

  function bindControls() {
    const stage = document.getElementById('deviceStage');
    document.querySelectorAll('button[data-device]').forEach((btn) => {
      btn.addEventListener('click', () => {
        if (stage) stage.dataset.device = btn.dataset.device;
        document.querySelectorAll('button[data-device]').forEach((b) => {
          b.classList.toggle('is-active', b === btn);
          b.setAttribute('aria-selected', String(b === btn));
        });
      });
    });

    document.querySelectorAll('button[data-theme]').forEach((btn) => {
      btn.addEventListener('click', () => {
        if (stage) stage.dataset.theme = btn.dataset.theme;
        document.querySelectorAll('button[data-theme]').forEach((b) => {
          b.classList.toggle('is-active', b === btn);
          b.setAttribute('aria-selected', String(b === btn));
        });
      });
    });

    document.querySelectorAll('.mock-tab').forEach((btn) => {
      btn.addEventListener('click', () => {
        document.querySelectorAll('.mock-tab').forEach((b) => b.classList.toggle('is-active', b === btn));
        renderPreviewGroup(btn.dataset.group);
      });
    });

    document.querySelectorAll('button[data-scene]').forEach((btn) => {
      btn.addEventListener('click', () => {
        const scene = btn.dataset.scene;
        document.querySelectorAll('button[data-scene]').forEach((b) => {
          b.classList.toggle('is-active', b === btn);
          b.setAttribute('aria-selected', String(b === btn));
        });
        currentGuideKey = scene === 'build' ? 'powershell' : 'class_sheet';
        document.querySelectorAll('button[data-os]').forEach((b) => {
          const active = b.dataset.os === currentGuideKey;
          b.classList.toggle('is-active', active);
          b.setAttribute('aria-selected', String(active));
        });
        renderGuide();
      });
    });

    document.querySelectorAll('button[data-os]').forEach((btn) => {
      btn.addEventListener('click', () => {
        currentGuideKey = btn.dataset.os;
        document.querySelectorAll('button[data-os]').forEach((b) => {
          b.classList.toggle('is-active', b === btn);
          b.setAttribute('aria-selected', String(b === btn));
        });
        const scene = currentGuideKey === 'powershell' ? 'build' : 'import';
        document.querySelectorAll('button[data-scene]').forEach((b) => {
          const active = b.dataset.scene === scene;
          b.classList.toggle('is-active', active);
          b.setAttribute('aria-selected', String(active));
        });
        renderGuide();
      });
    });

    const copyDeployBtn = document.getElementById('copyDeployBtn');
    if (copyDeployBtn) {
      copyDeployBtn.addEventListener('click', async () => {
        const code = document.getElementById('deployCode')?.textContent || '';
        try {
          await navigator.clipboard.writeText(code);
          showToast('已复制内容');
        } catch (e) {
          showToast('复制失败，请手动选中复制');
        }
      });
    }

    const copyShaBtn = document.getElementById('copyShaBtn');
    if (copyShaBtn) {
      copyShaBtn.addEventListener('click', async () => {
        try {
          await navigator.clipboard.writeText(currentSha);
          showToast('已复制安装包 SHA-256 校验码');
        } catch (e) {
          showToast('复制失败，请手动选中复制');
        }
      });
    }
  }

  async function syncLatestFromGithub() {
    try {
      const res = await fetch(API_URL, { headers: { Accept: 'application/vnd.github+json' } });
      if (!res.ok) return;
      const rel = await res.json();
      const tag = String(rel.tag_name || 'v1.0.2').trim();
      const body = String(rel.body || '');
      const apk = (rel.assets || []).find((a) => a && /\.apk$/i.test(a.name || ''));
      const codeMatch = body.match(/versionCode\s*[:：=]\s*(\d+)/i);
      const shaMatch = body.match(/sha-?256\s*[:：]\s*([0-9a-fA-F]{64})/i);
      const buildCode = codeMatch ? codeMatch[1] : '102';
      const sizeText = apk ? formatBytes(apk.size) : '1.6 MB';
      const published = String(rel.published_at || '').slice(0, 10);

      const set = (id, text) => {
        const node = document.getElementById(id);
        if (node) node.textContent = text;
      };
      set('navVer', tag);
      set('heroVersionTag', `${tag} 正式版`);
      if (published) set('heroDateTag', published);
      set('heroDownloadMeta', `${tag} (Build ${buildCode}) · ${sizeText} · 纯单机离线 · 固定签名`);
      set('specVersion', `${tag} (${buildCode})`);
      set('specSize', sizeText);
      set('changelogVersion', tag);

      if (apk && apk.browser_download_url) {
        set('installFileName', apk.name);
        ['navDownloadBtn', 'heroDownloadBtn'].forEach((id) => {
          const a = document.getElementById(id);
          if (a) a.setAttribute('href', apk.browser_download_url);
        });
      }

      if (shaMatch) {
        currentSha = shaMatch[1].toUpperCase();
        set('sha256Text', currentSha);
      }

      const lines = body
        .split(/\r?\n/)
        .map((l) => l.trim())
        .filter((l) => /^[-*•]\s+/.test(l))
        .map((l) => l.replace(/^[-*•]\s+/, '').trim())
        .filter((l) => l && !/^sha-?256\s*[:：]/i.test(l) && !/^versioncode\s*[:：]/i.test(l) && !/^文件名/.test(l) && !/^正式签名/.test(l))
        .slice(0, 8);
      if (lines.length) {
        const ul = document.getElementById('changelogList');
        if (ul) {
          ul.textContent = '';
          lines.forEach((line) => {
            const li = document.createElement('li');
            li.textContent = line;
            ul.appendChild(li);
          });
        }
      }
    } catch (e) { /* 静态默认值已完整兜底 */ }
  }

  renderPreviewGroup('total');
  renderGuide();
  bindControls();
  syncLatestFromGithub();
})();
