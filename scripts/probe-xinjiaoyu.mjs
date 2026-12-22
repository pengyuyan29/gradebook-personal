#!/usr/bin/env node
/**
 * 新教育智能平台（xinjiaoyu.com）本地脱敏接口探测脚本（零依赖，仅使用 Node.js 内置模块）。
 *
 * 用途：
 *   用你自己的真实学生/家长账号在本地执行一次只读拉取，校验实际返回的字段名与贵校的权限开关，
 *   并在终端打印自动脱敏（隐藏手机号、姓名、学号、具体 URL Token）后的结构摘要，方便微调解析逻辑。
 *
 * 运行示例（PowerShell）：
 *   node scripts/probe-xinjiaoyu.mjs
 *   # 或通过环境变量传入（不会落盘）：
 *   $env:XJY_ACCOUNT="你的账号或手机号"; $env:XJY_PASSWORD="你的密码"; node scripts/probe-xinjiaoyu.mjs
 */

import crypto from 'node:crypto';
import readline from 'node:readline/promises';
import { stdin as input, stdout as output } from 'node:process';

const BASE = 'https://www.xinjiaoyu.com';
const AES_KEY = '6f0c5ba452b24fa28989e9524d77407a';
const CLIENT = 'front';
const UA = 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36';

function md5(str) {
  return crypto.createHash('md5').update(String(str), 'utf8').digest('hex');
}

function aesEncrypt(plain) {
  const cipher = crypto.createCipheriv('aes-256-ecb', Buffer.from(AES_KEY, 'utf8'), null);
  cipher.setAutoPadding(true);
  return Buffer.concat([cipher.update(String(plain), 'utf8'), cipher.final()]).toString('base64');
}

function aesDecrypt(b64) {
  const decipher = crypto.createDecipheriv('aes-256-ecb', Buffer.from(AES_KEY, 'utf8'), null);
  decipher.setAutoPadding(true);
  return Buffer.concat([decipher.update(Buffer.from(String(b64).trim(), 'base64')), decipher.final()]).toString('utf8');
}

function genSessionId() {
  const chars = 'ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789';
  let s = String(Date.now());
  for (let i = 0; i < 10; i++) s += chars[crypto.randomInt(chars.length)];
  return s;
}

function sanitizeValue(key, val) {
  if (val == null) return val;
  if (typeof val === 'string') {
    if (/token|password|secret|mobile|phone|idcard/i.test(key)) return '<REDACTED>';
    if (/name|studentName|realName|schoolName|className/i.test(key) && !/examName|courseName|schoolYearName|gradeName/i.test(key)) {
      return val.length <= 1 ? '*' : val[0] + '*'.repeat(Math.min(3, val.length - 1));
    }
    if (/^https?:\/\//.test(val)) return val.replace(/\?.*$/, '?<query>');
    return val;
  }
  if (Array.isArray(val)) return val.slice(0, 3).map((item) => sanitizeObj(item));
  if (typeof val === 'object') return sanitizeObj(val);
  return val;
}

function sanitizeObj(obj) {
  if (obj == null || typeof obj !== 'object') return obj;
  if (Array.isArray(obj)) return obj.slice(0, 3).map(sanitizeObj);
  const out = {};
  for (const [k, v] of Object.entries(obj)) out[k] = sanitizeValue(k, v);
  return out;
}

async function apiReq(method, path, session, payload) {
  const t = Date.now();
  const headers = {
    Accept: 'application/json',
    'Content-Type': 'application/json',
    platformType: '1',
    'User-Agent': UA,
    Referer: `${BASE}/`,
  };
  if (session.clientSessionId) {
    headers.clientSession = session.clientSessionId;
    headers.client = CLIENT;
    headers.t = String(t);
    if (session.safeCode) headers.encrypt = md5(session.safeCode + t + session.clientSessionId + CLIENT);
  }
  if (session.token) headers.Authorization = `JBY ${session.token}`;
  if (session.accessToken) headers.accessToken = session.accessToken;

  let url = BASE + path;
  const opts = { method, headers };
  if (method === 'GET' && payload) {
    const qs = new URLSearchParams(payload).toString();
    url += (url.includes('?') ? '&' : '?') + qs;
  } else if (method === 'POST') {
    opts.body = JSON.stringify(payload || {});
  }
  const res = await fetch(url, opts);
  const text = await res.text();
  try {
    return JSON.parse(text);
  } catch {
    return { httpStatus: res.status, raw: text.slice(0, 300) };
  }
}

async function main() {
  const rl = readline.createInterface({ input, output });
  try {
    const account = (process.env.XJY_ACCOUNT || (await rl.question('新教育账号/手机号: '))).trim();
    const password = process.env.XJY_PASSWORD || (await rl.question('密码（明文输入，仅发往官方接口不落盘）: '));
    if (!account || !password) {
      console.error('账号或密码为空，已退出。');
      process.exit(1);
    }

    const session = { clientSessionId: genSessionId(), safeCode: '', token: '', accessToken: '' };

    console.log('\n[1/5] 获取 safeCode ...');
    const t0 = Date.now();
    const codeRes = await apiReq('GET', '/api/v3/server_system/system/code', session, {
      clientSessionId: session.clientSessionId,
      t: String(t0),
      client: CLIENT,
      encrypt: md5(CLIENT + session.clientSessionId + t0),
    });
    if (codeRes.code !== 200) throw new Error(`system/code 失败: ${JSON.stringify(codeRes)}`);
    session.safeCode = aesDecrypt(codeRes.data);
    console.log('  OK (safeCode 长度:', session.safeCode.length, ')');

    console.log('\n[2/5] 账号密码登录 ...');
    const loginRes = await apiReq('POST', '/api/v3/server_system/auth/login', session, {
      username: aesEncrypt(account),
      password: aesEncrypt(password),
      t: Date.now(),
    });
    console.log('  登录返回 code:', loginRes.code, 'msg:', loginRes.msg || '');
    if (loginRes.code !== 200) {
      console.log('  脱敏详情:', JSON.stringify(sanitizeObj(loginRes), null, 2));
      process.exit(1);
    }
    session.token = loginRes.data.token;
    session.accessToken = loginRes.data.accessToken;
    const info = loginRes.data.info || {};
    const school = info.school || info.schoolStudent || {};
    const studentId = school.studentId || info.studentId || info.id;
    const schoolId = school.schoolId || info.schoolId || '';
    console.log('  角色 roleTypeId:', info.roleTypeId, 'studentId 存在:', !!studentId, 'schoolId 存在:', !!schoolId);

    console.log('\n[3/5] 获取学年列表 ...');
    const yearsRes = await apiReq('POST', '/api/v3/server_school/school/student/grade/schoolYear', session, { studentId });
    console.log('  脱敏样本:', JSON.stringify(sanitizeObj(yearsRes), null, 2));
    const firstYear = Array.isArray(yearsRes.data) && yearsRes.data[0] ? yearsRes.data[0] : null;

    console.log('\n[4/5] 获取最近一学年考试列表 ...');
    const examsRes = await apiReq('POST', '/api/v3/server_exam_new/exam/situation/student/page', session, {
      keywords: '',
      courseId: '',
      startTime: firstYear?.startTime?.slice(0, 10) || '2025-09-01',
      endTime: firstYear?.endTime?.slice(0, 10) || '2027-07-31',
      schoolYearName: firstYear?.schoolYearName || '',
      current: 1,
      size: 10,
    });
    console.log('  考试总数:', examsRes?.data?.total, '样本:', JSON.stringify(sanitizeObj(examsRes?.data?.records?.[0]), null, 2));

    const firstExam = examsRes?.data?.records?.[0];
    if (!firstExam) {
      console.log('\n未找到考试记录，探测结束。');
      return;
    }

    console.log('\n[5/5] 获取最近一场考试成绩摘要、权限开关与单科小题样本 ...');
    const permRes = await apiReq('POST', '/api/v3/server_exam_new/exam/setting/student/view/object/list', session, {
      examId: firstExam.examId,
      schoolId,
    });
    console.log('  学校可见性开关:', JSON.stringify(permRes?.data || permRes, null, 2));

    const sumRes = await apiReq('POST', '/api/v3/server_exam_report/track/student/course/score/summary', session, {
      isTeacher: false,
      studentId,
      schoolId,
      examId: firstExam.examId,
      assigned: '0',
      courseCombination: 0,
    });
    console.log('  成绩摘要(脱敏):', JSON.stringify(sanitizeObj(sumRes), null, 2));

    const firstCourse = sumRes?.data?.courseScoreList?.[0];
    if (firstCourse?.courseId) {
      const ansRes = await apiReq('POST', '/api/v3/server_exam_new/sheet/question/student/course/answer/list', session, {
        studentId,
        examId: firstExam.examId,
        courseId: firstCourse.courseId,
      });
      console.log('  小题与答题卡(前3题脱敏):', JSON.stringify(sanitizeObj(ansRes), null, 2));
    }
    console.log('\n探测完成！你可以将以上脱敏 JSON 发给开发者用于精确核对贵校字段映射。');
  } finally {
    rl.close();
  }
}

main().catch((err) => {
  console.error('探测出错:', err.message);
  process.exit(1);
});
