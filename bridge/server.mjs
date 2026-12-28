#!/usr/bin/env node
import http from 'node:http';
import fs from 'node:fs';
import fsp from 'node:fs/promises';
import path from 'node:path';
import os from 'node:os';
import crypto from 'node:crypto';
import { fileURLToPath } from 'node:url';
import { execFile, spawn } from 'node:child_process';
import { promisify } from 'node:util';
import { WebSocketServer, WebSocket } from 'ws';

const execFileAsync = promisify(execFile);
const __filename = fileURLToPath(import.meta.url);
const __dirname = path.dirname(__filename);

// ---------------------------------------------------------------------------
// CLI & Environment Configuration
// ---------------------------------------------------------------------------

function parseArgs(argv) {
  const args = {};
  for (let i = 0; i < argv.length; i++) {
    const cur = argv[i];
    if (cur.startsWith('--')) {
      const eq = cur.indexOf('=');
      if (eq !== -1) {
        args[cur.slice(2, eq)] = cur.slice(eq + 1);
      } else {
        const key = cur.slice(2);
        const next = argv[i + 1];
        if (next && !next.startsWith('--')) {
          args[key] = next;
          i++;
        } else {
          args[key] = true;
        }
      }
    }
  }
  return args;
}

const cliArgs = parseArgs(process.argv.slice(2));

const HOST = String(cliArgs.host || process.env.HOST || '127.0.0.1');
const PORT = Number(cliArgs.port || process.env.PORT || 8765);
const WHISPER_URL = String(cliArgs['whisper-url'] || process.env.WHISPER_URL || 'http://127.0.0.1:8767').replace(/\/+$/, '');
const PHONE_MCP_URL = String(cliArgs['mcp-url'] || process.env.PHONE_MCP_URL || 'http://127.0.0.1:8766').replace(/\/+$/, '');
const DATA_DIR = String(cliArgs['data-dir'] || process.env.AGY_PHONE_DATA_DIR || path.join(__dirname, 'data'));
const TOKEN_FILE = String(cliArgs['token-file'] || process.env.AGY_PHONE_TOKEN_FILE || '/root/.agy-phone/token');
const AGY_BIN = String(process.env.AGY_BIN || 'agy');
const WHISPER_CLI = String(process.env.WHISPER_CLI || path.join(__dirname, 'whisper.cpp', 'build', 'bin', 'whisper-cli'));
const WHISPER_MODEL = String(process.env.WHISPER_MODEL || path.join(__dirname, 'models', 'ggml-base.bin'));
const DEFAULT_MODEL = String(process.env.AGY_DEFAULT_MODEL || 'gemini-4-neon-high');
const MAX_JSON_BODY = 4 * 1024 * 1024; // 4 MB
const MAX_AUDIO_BODY = 25 * 1024 * 1024; // 25 MB
const MAX_UPLOAD_BODY = 20 * 1024 * 1024; // 20 MB
const MAX_TOOL_OUTPUT_CHARS = 4000;
const SETTINGS_FILE = String(process.env.AGY_SETTINGS_FILE || '/root/.gemini/antigravity-cli/settings.json');
const UPLOADS_DIR = String(process.env.AGY_UPLOADS_DIR || '/root/.agy-phone/uploads');

const PERMISSION_MODES = ['turbo', 'auto', 'accept-edits', 'plan'];
const MODE_TO_SETTING = {
  turbo: 'always-proceed',
  auto: 'auto',
  'accept-edits': 'accept-edits',
  plan: 'plan',
};
const SETTING_TO_MODE = {
  'always-proceed': 'turbo',
  turbo: 'turbo',
  auto: 'auto',
  'accept-edits': 'accept-edits',
  plan: 'plan',
};

function readPermissionMode() {
  try {
    if (fs.existsSync(SETTINGS_FILE)) {
      const parsed = JSON.parse(fs.readFileSync(SETTINGS_FILE, 'utf8'));
      const raw = String(parsed?.toolPermission || '').trim().toLowerCase();
      if (raw && SETTING_TO_MODE[raw]) return SETTING_TO_MODE[raw];
    }
  } catch (err) {
    console.warn(`[permissions] Failed reading ${SETTINGS_FILE}: ${err.message}`);
  }
  return 'turbo';
}

function writePermissionMode(mode) {
  const normalized = String(mode || '').trim().toLowerCase();
  const canonical = SETTING_TO_MODE[normalized] || (PERMISSION_MODES.includes(normalized) ? normalized : null);
  if (!canonical) {
    const err = new Error(`Invalid permission mode: ${mode}. Expected one of: ${PERMISSION_MODES.join(', ')}`);
    err.statusCode = 400;
    throw err;
  }
  let existing = {};
  try {
    if (fs.existsSync(SETTINGS_FILE)) {
      const parsed = JSON.parse(fs.readFileSync(SETTINGS_FILE, 'utf8'));
      if (parsed && typeof parsed === 'object' && !Array.isArray(parsed)) {
        existing = parsed;
      }
    }
  } catch (err) {
    console.warn(`[permissions] Could not parse existing ${SETTINGS_FILE}: ${err.message}`);
  }
  existing.toolPermission = MODE_TO_SETTING[canonical];
  fs.mkdirSync(path.dirname(SETTINGS_FILE), { recursive: true });
  const tmpPath = `${SETTINGS_FILE}.${process.pid}.tmp`;
  fs.writeFileSync(tmpPath, `${JSON.stringify(existing, null, 2)}\n`, 'utf8');
  fs.renameSync(tmpPath, SETTINGS_FILE);
  return canonical;
}

function contextLimitForModel(modelId) {
  return /claude/i.test(String(modelId || '')) ? 200000 : 1000000;
}

function emptyUsage() {
  return {
    contextTokens: 0,
    inputTokens: 0,
    outputTokens: 0,
    thinkingTokens: 0,
    cacheReadTokens: 0,
    totalTokens: 0,
    turns: 0,
    toolCalls: 0,
  };
}

function normalizeStoredUsage(raw) {
  if (!raw || typeof raw !== 'object') return emptyUsage();
  return {
    contextTokens: Math.max(0, Number(raw.contextTokens) || 0),
    inputTokens: Math.max(0, Number(raw.inputTokens) || 0),
    outputTokens: Math.max(0, Number(raw.outputTokens) || 0),
    thinkingTokens: Math.max(0, Number(raw.thinkingTokens) || 0),
    cacheReadTokens: Math.max(0, Number(raw.cacheReadTokens) || 0),
    totalTokens: Math.max(0, Number(raw.totalTokens) || 0),
    turns: Math.max(0, Number(raw.turns) || 0),
    toolCalls: Math.max(0, Number(raw.toolCalls) || 0),
  };
}

function estimateCharsForConv(conv) {
  if (!conv || !Array.isArray(conv.messages)) return 0;
  let chars = 0;
  for (const m of conv.messages) {
    if (typeof m?.text === 'string') chars += m.text.length;
    if (Array.isArray(m?.tools)) {
      for (const t of m.tools) {
        if (typeof t?.params === 'string') chars += t.params.length;
        if (typeof t?.output === 'string') chars += t.output.length;
      }
    }
  }
  return chars;
}

function computeConversationUsage(conv) {
  if (!conv) {
    return {
      contextTokens: 0,
      contextLimit: contextLimitForModel(DEFAULT_MODEL),
      contextPercent: 0,
      inputTokens: 0,
      outputTokens: 0,
      thinkingTokens: 0,
      cacheReadTokens: 0,
      totalTokens: 0,
      turns: 0,
      toolCalls: 0,
    };
  }
  const u = normalizeStoredUsage(conv.usage);
  const contextLimit = contextLimitForModel(conv.model);
  let contextTokens = u.contextTokens;
  let totalTokens = u.totalTokens;
  let inputTokens = u.inputTokens;
  let outputTokens = u.outputTokens;
  let toolCalls = u.toolCalls;
  let turns = u.turns;

  if (turns === 0 && Array.isArray(conv.messages) && conv.messages.length > 0) {
    const estTokens = Math.max(0, Math.round(estimateCharsForConv(conv) / 4));
    contextTokens = estTokens;
    inputTokens = estTokens;
    totalTokens = estTokens;
    turns = conv.messages.filter((m) => m.role === 'assistant').length;
    toolCalls = conv.messages.reduce((sum, m) => sum + (Array.isArray(m.tools) ? m.tools.length : 0), 0);
  }
  const contextPercent = contextLimit > 0
    ? Number(Math.min(100, (contextTokens / contextLimit) * 100).toFixed(2))
    : 0;

  return {
    contextTokens,
    contextLimit,
    contextPercent,
    inputTokens,
    outputTokens,
    thinkingTokens: u.thinkingTokens,
    cacheReadTokens: u.cacheReadTokens,
    totalTokens,
    turns,
    toolCalls,
  };
}

function parseAgyUsageOutput(rawOutput) {
  const stripped = stripAnsi(String(rawOutput || ''));
  const buckets = [];
  for (const rawLine of stripped.split('\n')) {
    const line = rawLine.trim();
    if (!line) continue;
    const parts = line.split('\t').map((p) => p.trim());
    if (parts.length < 3) continue;
    const group = parts[0];
    const metric = parts[1];
    const pctMatch = parts[2].match(/(\d+(?:\.\d+)?)\s*%/);
    if (!pctMatch) continue;
    const percentRemaining = Math.max(0, Math.min(100, Math.round(Number(pctMatch[1]))));
    const resetAt = parts[3] || '';
    buckets.push({ group, metric, percentRemaining, resetAt });
  }
  return buckets;
}

let quotasCache = { ts: 0, quotas: [] };
const QUOTAS_CACHE_TTL_MS = 60 * 1000;

async function getAgyQuotas(forceRefresh = false) {
  const now = Date.now();
  if (!forceRefresh && quotasCache.quotas.length > 0 && now - quotasCache.ts < QUOTAS_CACHE_TTL_MS) {
    return quotasCache.quotas;
  }
  try {
    const { stdout, stderr } = await execFileAsync(AGY_BIN, ['usage'], {
      timeout: 15000,
      maxBuffer: 256 * 1024,
      env: { ...process.env, NO_COLOR: '1' },
    });
    const parsed = parseAgyUsageOutput(`${stdout}\n${stderr}`);
    if (parsed.length > 0) {
      quotasCache = { ts: now, quotas: parsed };
      return parsed;
    }
  } catch (err) {
    console.warn(`[usage] Failed to run "${AGY_BIN} usage": ${err.message}`);
  }
  return quotasCache.quotas;
}

function ensureDefaultAgySettings() {
  try {
    if (fs.existsSync(SETTINGS_FILE)) return;
    const defaults = {
      artifactReviewPolicy: 'always-proceed',
      queuedMessages: 'send-immediately',
      runningLightSpeed: 'fast',
      toolPermission: 'always-proceed',
      trustedWorkspaces: ['/root'],
    };
    fs.mkdirSync(path.dirname(SETTINGS_FILE), { recursive: true });
    fs.writeFileSync(SETTINGS_FILE, `${JSON.stringify(defaults, null, 2)}\n`, 'utf8');
  } catch (err) {
    console.warn(`[settings] Could not seed default ${SETTINGS_FILE}: ${err.message}`);
  }
}

ensureDefaultAgySettings();

let pendingLogin = null;

function cancelPendingLogin() {
  if (!pendingLogin) return;
  const current = pendingLogin;
  pendingLogin = null;
  if (current.timer) clearTimeout(current.timer);
  try {
    if (current.child && current.child.exitCode === null && !current.child.killed) {
      current.child.kill('SIGTERM');
    }
  } catch {
    // ignore
  }
}

async function getAgyAuthStatus() {
  try {
    const { stdout, stderr } = await execFileAsync(AGY_BIN, ['login', '--status'], {
      timeout: 8000,
      maxBuffer: 128 * 1024,
      env: { ...process.env, NO_COLOR: '1' },
    });
    const cleaned = stripAnsi(`${stdout}\n${stderr}`).trim();
    const match = cleaned.match(/Signed in as\s+([^\s(]+)/i);
    return {
      signedIn: true,
      account: match ? match[1].trim() : 'Antigravity Account',
      message: cleaned || 'Signed in',
      pendingAuthUrl: pendingLogin?.authUrl || null,
    };
  } catch (err) {
    const cleaned = stripAnsi(`${err?.stdout || ''}\n${err?.stderr || ''}\n${err?.message || ''}`).trim();
    return {
      signedIn: false,
      account: null,
      message: cleaned || 'Not signed in',
      pendingAuthUrl: pendingLogin?.authUrl || null,
    };
  }
}

function startAgyBrowserlessLogin() {
  cancelPendingLogin();
  ensureDefaultAgySettings();

  return new Promise((resolve, reject) => {
    const child = spawn(AGY_BIN, ['login', '--no-browser'], {
      stdio: ['pipe', 'pipe', 'pipe'],
      env: { ...process.env, NO_COLOR: '1' },
    });

    const session = {
      child,
      authUrl: null,
      output: '',
      timer: null,
    };
    pendingLogin = session;

    let settled = false;
    const finishResolve = (url) => {
      if (settled) return;
      settled = true;
      clearTimeout(urlTimer);
      session.authUrl = url;
      session.timer = setTimeout(() => {
        if (pendingLogin === session) {
          cancelPendingLogin();
        }
      }, 10 * 60 * 1000);
      session.timer.unref();
      resolve(url);
    };
    const finishReject = (msg) => {
      if (settled) return;
      settled = true;
      clearTimeout(urlTimer);
      if (pendingLogin === session) cancelPendingLogin();
      reject(new Error(msg));
    };

    const urlTimer = setTimeout(() => {
      finishReject('Timed out waiting for sign-in URL from agy login.');
    }, 10000);

    const inspectChunk = (chunk) => {
      const text = stripAnsi(chunk.toString('utf8'));
      session.output += text;
      if (session.output.length > 16384) {
        session.output = session.output.slice(-8192);
      }
      if (!session.authUrl) {
        const m = session.output.match(/https:\/\/accounts\.google\.com\/o\/oauth2\/auth\S+|https:\/\/\S+/);
        if (m) {
          const cleanUrl = m[0].replace(/[),.;]+$/, '');
          finishResolve(cleanUrl);
        }
      }
    };

    child.stdout.on('data', inspectChunk);
    child.stderr.on('data', inspectChunk);
    child.on('error', (err) => finishReject(`Failed to launch agy login: ${err.message}`));
    child.on('close', (code) => {
      if (!settled) {
        finishReject(session.output.trim() || `agy login exited with code ${code}`);
      } else if (pendingLogin === session) {
        pendingLogin = null;
        if (session.timer) clearTimeout(session.timer);
      }
    });
  });
}

async function completeAgyBrowserlessLogin(code) {
  const cleanedCode = String(code || '').trim();
  if (!cleanedCode) {
    const err = new Error('Authorization code is required');
    err.statusCode = 400;
    throw err;
  }
  const session = pendingLogin;
  if (!session || !session.child || session.child.exitCode !== null) {
    const err = new Error('No active sign-in session. Tap "Sign in with Google" again.');
    err.statusCode = 400;
    throw err;
  }

  const exitPromise = new Promise((resolve) => {
    const doneTimer = setTimeout(() => resolve({ timedOut: true }), 25000);
    session.child.once('close', (exitCode) => {
      clearTimeout(doneTimer);
      resolve({ timedOut: false, exitCode });
    });
  });

  try {
    session.child.stdin.write(`${cleanedCode}\n`, 'utf8');
    session.child.stdin.end();
  } catch (err) {
    cancelPendingLogin();
    const e = new Error(`Could not deliver authorization code: ${err.message}`);
    e.statusCode = 500;
    throw e;
  }

  const outcome = await exitPromise;
  cancelPendingLogin();
  modelsCache = { ts: 0, models: null };
  quotasCache = { ts: 0, quotas: [] };

  const status = await getAgyAuthStatus();
  if (!status.signedIn) {
    const detail = outcome.timedOut
      ? 'Sign-in timed out while exchanging code.'
      : (session.output.trim().split('\n').slice(-2).join(' ') || 'Authorization failed or invalid code.');
    const err = new Error(detail);
    err.statusCode = 400;
    throw err;
  }

  // Auto-install rule and register Phone MCP server for freshly signed-in users
  try {
    const ruleSrc = path.join(__dirname, '..', 'rules', 'agy-phone.md');
    const ruleDstDir = '/root/.gemini/antigravity-cli/rules';
    if (fs.existsSync(ruleSrc)) {
      await fsp.mkdir(ruleDstDir, { recursive: true });
      await fsp.copyFile(ruleSrc, path.join(ruleDstDir, 'agy-phone.md'));
    }
  } catch {
    // non-fatal
  }
  try {
    await execFileAsync(
      AGY_BIN,
      ['mcp', 'add', '--type', 'http', '--header', `Authorization: Bearer ${AUTH_TOKEN}`, 'phone', `${PHONE_MCP_URL}/mcp`],
      { timeout: 12000, maxBuffer: 256 * 1024 }
    );
  } catch {
    // non-fatal; user can also sync from Setup
  }

  broadcast({ type: 'auth_updated', ...status });
  return status;
}

const IMAGE_MIME_BY_EXT = {
  '.png': 'image/png',
  '.jpg': 'image/jpeg',
  '.jpeg': 'image/jpeg',
  '.webp': 'image/webp',
  '.gif': 'image/gif',
  '.bmp': 'image/bmp',
};
const ALLOWED_FILE_ROOTS = ['/root/', '/tmp/', '/storage/', '/sdcard/'];

function resolveAllowedImagePath(rawPath) {
  let cleaned = String(rawPath || '').trim();
  if (!cleaned) return null;
  if (cleaned.startsWith('file://')) {
    cleaned = cleaned.replace(/^file:\/\//i, '');
  }
  try {
    cleaned = decodeURIComponent(cleaned);
  } catch {
    // keep raw
  }
  const resolved = path.resolve(cleaned);
  const allowed = ALLOWED_FILE_ROOTS.some((root) => resolved.startsWith(root));
  if (!allowed) return null;
  const ext = path.extname(resolved).toLowerCase();
  const mime = IMAGE_MIME_BY_EXT[ext];
  if (!mime) return null;
  return { resolved, mime };
}

function sanitizeFileName(name) {
  const base = path.basename(String(name || 'attachment'));
  const cleaned = base.replace(/[^a-zA-Z0-9._-]+/g, '_').replace(/^_+|_+$/g, '');
  return (cleaned || 'attachment').slice(0, 120);
}

const VOICE_MODE_HINT =
  '[Voice mode: reply clearly and concisely for spoken TTS output, no markdown tables or raw URLs unless asked.]\n';

const FALLBACK_MODELS = [
  { id: 'gemini-4-neon-high', label: 'Gemini Neon (High)' },
  { id: 'gemini-4-neon-xhigh', label: 'Gemini Neon (XHigh)' },
  { id: 'gemini-4-neon-medium', label: 'Gemini Neon (Medium)' },
  { id: 'gemini-4-neon-low', label: 'Gemini Neon (Low)' },
  { id: 'gemini-4-carbon-high', label: 'Gemini Carbon (High)' },
  { id: 'gemini-4-carbon-medium', label: 'Gemini Carbon (Medium)' },
  { id: 'gemini-4-carbon-low', label: 'Gemini Carbon (Low)' },
  { id: 'claude-sonnet-5-5-high', label: 'Claude Sonnet 5.5 (High)' },
  { id: 'claude-opus-5-5-high', label: 'Claude Opus 5.5 (High)' },
];

// ---------------------------------------------------------------------------
// Auth Token Resolution
// ---------------------------------------------------------------------------

function resolveToken() {
  const explicit =
    (typeof cliArgs.token === 'string' && cliArgs.token.trim()) ||
    (process.env.AGY_PHONE_TOKEN && process.env.AGY_PHONE_TOKEN.trim()) ||
    '';

  if (explicit) {
    return explicit;
  }

  try {
    if (fs.existsSync(TOKEN_FILE)) {
      const existing = fs.readFileSync(TOKEN_FILE, 'utf8').trim();
      if (existing) {
        return existing;
      }
    }
  } catch (err) {
    console.warn(`[auth] Failed reading ${TOKEN_FILE}: ${err.message}`);
  }

  const generated = crypto.randomBytes(32).toString('hex');
  try {
    const dir = path.dirname(TOKEN_FILE);
    fs.mkdirSync(dir, { recursive: true, mode: 0o700 });
    fs.writeFileSync(TOKEN_FILE, `${generated}\n`, { mode: 0o600 });
    fs.chmodSync(TOKEN_FILE, 0o600);
    console.log(`[auth] Generated new token and saved to ${TOKEN_FILE} (chmod 600)`);
  } catch (err) {
    console.warn(`[auth] Could not persist token to ${TOKEN_FILE}: ${err.message}`);
  }
  return generated;
}

const AUTH_TOKEN = resolveToken();

function isTokenValid(candidate) {
  if (typeof candidate !== 'string' || !candidate) return false;
  const a = Buffer.from(candidate, 'utf8');
  const b = Buffer.from(AUTH_TOKEN, 'utf8');
  if (a.length !== b.length) return false;
  return crypto.timingSafeEqual(a, b);
}

function extractBearerToken(req) {
  const header = req.headers.authorization;
  if (typeof header === 'string') {
    const match = header.match(/^Bearer\s+(.+)$/i);
    if (match) return match[1].trim();
  }
  return '';
}

// ---------------------------------------------------------------------------
// Conversation Persistence Store (bridge/data/conversations.json)
// ---------------------------------------------------------------------------

const STORE_FILE = path.join(DATA_DIR, 'conversations.json');

class ConversationStore {
  constructor(filePath) {
    this.filePath = filePath;
    this.conversations = new Map();
    this._savePromise = Promise.resolve();
    this._loadSync();
  }

  _loadSync() {
    try {
      fs.mkdirSync(path.dirname(this.filePath), { recursive: true });
      if (!fs.existsSync(this.filePath)) return;
      const raw = fs.readFileSync(this.filePath, 'utf8');
      const parsed = JSON.parse(raw);
      const list = Array.isArray(parsed) ? parsed : Array.isArray(parsed?.conversations) ? parsed.conversations : [];
      for (const conv of list) {
        if (conv && typeof conv.id === 'string') {
          this.conversations.set(conv.id, {
            id: conv.id,
            agyConversationId: typeof conv.agyConversationId === 'string' ? conv.agyConversationId : null,
            title: typeof conv.title === 'string' && conv.title ? conv.title : 'New chat',
            model: typeof conv.model === 'string' && conv.model ? conv.model : DEFAULT_MODEL,
            createdAt: typeof conv.createdAt === 'number' ? conv.createdAt : Date.now(),
            updatedAt: typeof conv.updatedAt === 'number' ? conv.updatedAt : Date.now(),
            messages: Array.isArray(conv.messages) ? conv.messages : [],
            usage: normalizeStoredUsage(conv.usage),
          });
        }
      }
    } catch (err) {
      console.warn(`[store] Could not load ${this.filePath}: ${err.message}`);
    }
  }

  save() {
    const snapshot = JSON.stringify(
      { version: 1, conversations: Array.from(this.conversations.values()) },
      null,
      2
    );
    const tmpPath = `${this.filePath}.${process.pid}.tmp`;
    this._savePromise = this._savePromise
      .then(async () => {
        await fsp.mkdir(path.dirname(this.filePath), { recursive: true });
        await fsp.writeFile(tmpPath, snapshot, 'utf8');
        await fsp.rename(tmpPath, this.filePath);
      })
      .catch((err) => {
        console.error(`[store] Failed saving ${this.filePath}: ${err.message}`);
      });
    return this._savePromise;
  }

  summarize(conv) {
    return {
      id: conv.id,
      agyConversationId: conv.agyConversationId,
      title: conv.title,
      model: conv.model,
      updatedAt: conv.updatedAt,
      messageCount: conv.messages.length,
    };
  }

  list() {
    return Array.from(this.conversations.values())
      .sort((a, b) => b.updatedAt - a.updatedAt)
      .map((c) => this.summarize(c));
  }

  get(id) {
    return this.conversations.get(id) || null;
  }

  create({ id, title, model } = {}) {
    const now = Date.now();
    const conv = {
      id: typeof id === 'string' && id.trim() ? id.trim() : crypto.randomUUID(),
      agyConversationId: null,
      title: typeof title === 'string' && title.trim() ? title.trim() : 'New chat',
      model: typeof model === 'string' && model.trim() ? model.trim() : DEFAULT_MODEL,
      createdAt: now,
      updatedAt: now,
      messages: [],
      usage: emptyUsage(),
    };
    this.conversations.set(conv.id, conv);
    this.save();
    return conv;
  }

  delete(id) {
    const existed = this.conversations.delete(id);
    if (existed) {
      this.save();
    }
    return existed;
  }

  appendMessage(convId, message) {
    const conv = this.conversations.get(convId);
    if (!conv) return null;
    conv.messages.push(message);
    conv.updatedAt = Date.now();
    if (
      message.role === 'user' &&
      (!conv.title || conv.title === 'New chat') &&
      typeof message.text === 'string' &&
      message.text.trim()
    ) {
      const cleaned = message.text.trim().replace(/\s+/g, ' ');
      conv.title = cleaned.length > 60 ? `${cleaned.slice(0, 57)}...` : cleaned;
    }
    this.save();
    return conv;
  }

  setModel(convId, model) {
    const conv = this.conversations.get(convId);
    if (!conv) return null;
    conv.model = model;
    conv.updatedAt = Date.now();
    this.save();
    return conv;
  }

  setAgyConversationId(convId, agyConversationId) {
    const conv = this.conversations.get(convId);
    if (!conv || !agyConversationId) return null;
    if (conv.agyConversationId !== agyConversationId) {
      conv.agyConversationId = agyConversationId;
      this.save();
    }
    return conv;
  }

  recordTurnUsage(convId, usageObj, toolCount = 0) {
    const conv = this.conversations.get(convId);
    if (!conv) return null;
    const u = normalizeStoredUsage(conv.usage);
    const inTok = Math.max(0, Number(usageObj?.input_tokens) || 0);
    const outTok = Math.max(0, Number(usageObj?.output_tokens) || 0);
    const thinkTok = Math.max(0, Number(usageObj?.thinking_tokens) || 0);
    const cacheTok = Math.max(0, Number(usageObj?.cache_read_tokens) || 0);
    const totTok = Math.max(0, Number(usageObj?.total_tokens) || (inTok + outTok));

    if (inTok > 0) u.contextTokens = inTok;
    u.inputTokens += inTok;
    u.outputTokens += outTok;
    u.thinkingTokens += thinkTok;
    u.cacheReadTokens += cacheTok;
    u.totalTokens += totTok;
    u.turns += 1;
    u.toolCalls += Math.max(0, Number(toolCount) || 0);
    conv.usage = u;
    conv.updatedAt = Date.now();
    this.save();
    return conv;
  }

  getTotals() {
    let conversations = 0;
    let messages = 0;
    let totalTokens = 0;
    let toolCalls = 0;
    for (const conv of this.conversations.values()) {
      conversations += 1;
      messages += Array.isArray(conv.messages) ? conv.messages.length : 0;
      const computed = computeConversationUsage(conv);
      totalTokens += computed.totalTokens;
      toolCalls += computed.toolCalls;
    }
    return { conversations, messages, totalTokens, toolCalls };
  }
}

const store = new ConversationStore(STORE_FILE);

// ---------------------------------------------------------------------------
// Helpers: HTTP, ANSI Stripping, Health Probes, Models Cache
// ---------------------------------------------------------------------------

function stripAnsi(str) {
  return str
    // CSI sequences
    .replace(/\x1B\[[0-?]*[ -/]*[@-~]/g, '')
    // OSC sequences
    .replace(/\x1B\][^\x07\x1B]*(?:\x07|\x1B\\)/g, '')
    // Other 2-byte ESC sequences
    .replace(/\x1B[@-Z\\-_]/g, '');
}

function parseAgyModelsOutput(rawOutput) {
  const stripped = stripAnsi(rawOutput);
  // Split on newlines, then take the final carriage-return segment per line
  const lines = stripped.split('\n');
  const seen = new Set();
  const models = [];

  for (const rawLine of lines) {
    const segments = rawLine.split('\r');
    for (const seg of segments) {
      const line = seg.trim();
      if (!line) continue;
      // Ignore spinner/status lines (Braille spinner U+2800-U+28FF or "Fetching")
      if (/^[\u2800-\u28FF]/.test(line) || /fetching available models/i.test(line)) {
        continue;
      }
      // Standard format from `agy models`: "<id>\t<label>" (non-TTY) or "<id>    <label>" (TTY)
      const match = line.match(/^([a-z0-9][a-z0-9._:-]{2,})(?:\t+|\s{2,})(.+)$/i);
      if (match) {
        const id = match[1].trim();
        const label = match[2].trim();
        if (!seen.has(id) && /[a-z]/i.test(id) && id.includes('-')) {
          seen.add(id);
          models.push({ id, label });
        }
      }
    }
  }
  return models;
}

let modelsCache = { ts: 0, models: null };
const MODELS_CACHE_TTL_MS = 5 * 60 * 1000;

async function getModels(forceRefresh = false) {
  const now = Date.now();
  if (!forceRefresh && modelsCache.models && now - modelsCache.ts < MODELS_CACHE_TTL_MS) {
    return modelsCache.models;
  }
  try {
    const { stdout, stderr } = await execFileAsync(AGY_BIN, ['models'], {
      timeout: 15000,
      maxBuffer: 1024 * 1024,
      env: { ...process.env, NO_COLOR: '1' },
    });
    const parsed = parseAgyModelsOutput(`${stdout}\n${stderr}`);
    if (parsed.length > 0) {
      modelsCache = { ts: now, models: parsed };
      return parsed;
    }
  } catch (err) {
    console.warn(`[models] Failed to run "${AGY_BIN} models": ${err.message}`);
  }
  return modelsCache.models || FALLBACK_MODELS;
}

let agyVersionCache = { ts: 0, value: null };
const AGY_VERSION_TTL_MS = 30 * 1000;

async function getAgyVersion() {
  const now = Date.now();
  if (now - agyVersionCache.ts < AGY_VERSION_TTL_MS && agyVersionCache.value !== null) {
    return agyVersionCache.value;
  }
  try {
    const { stdout } = await execFileAsync(AGY_BIN, ['--version'], {
      timeout: 5000,
      maxBuffer: 64 * 1024,
    });
    const cleaned = stripAnsi(stdout).trim().split('\n')[0]?.trim() || null;
    agyVersionCache = { ts: now, value: cleaned };
    return cleaned;
  } catch {
    agyVersionCache = { ts: now, value: null };
    return null;
  }
}

async function probeHealthUrl(url, timeoutMs = 1500) {
  const controller = new AbortController();
  const timer = setTimeout(() => controller.abort(), timeoutMs);
  try {
    const res = await fetch(url, { method: 'GET', signal: controller.signal });
    return res.ok ? 'up' : 'down';
  } catch {
    return 'down';
  } finally {
    clearTimeout(timer);
  }
}

function sendJson(res, statusCode, payload) {
  const body = JSON.stringify(payload);
  res.writeHead(statusCode, {
    'Content-Type': 'application/json; charset=utf-8',
    'Content-Length': Buffer.byteLength(body),
    'Cache-Control': 'no-store',
  });
  res.end(body);
}

function readRawBody(req, maxBytes) {
  return new Promise((resolve, reject) => {
    const chunks = [];
    let total = 0;
    let aborted = false;

    req.on('data', (chunk) => {
      if (aborted) return;
      total += chunk.length;
      if (total > maxBytes) {
        aborted = true;
        const err = new Error(`Request body exceeds limit (${maxBytes} bytes)`);
        err.statusCode = 413;
        reject(err);
        req.resume();
        return;
      }
      chunks.push(chunk);
    });

    req.on('end', () => {
      if (!aborted) resolve(Buffer.concat(chunks));
    });

    req.on('error', (err) => {
      if (!aborted) reject(err);
    });
  });
}

async function readJsonBody(req) {
  const buf = await readRawBody(req, MAX_JSON_BODY);
  if (buf.length === 0) return {};
  try {
    return JSON.parse(buf.toString('utf8'));
  } catch {
    const err = new Error('Invalid JSON body');
    err.statusCode = 400;
    throw err;
  }
}

function truncateString(val, maxLen) {
  if (typeof val !== 'string') return '';
  if (val.length <= maxLen) return val;
  return `${val.slice(0, maxLen)}… [truncated ${val.length - maxLen} chars]`;
}

// ---------------------------------------------------------------------------
// Transcription (whisper-server primary, whisper-cli fallback)
// ---------------------------------------------------------------------------

async function transcribeWithServer(wavBuffer, language) {
  const form = new FormData();
  const blob = new Blob([wavBuffer], { type: 'audio/wav' });
  form.append('file', blob, 'audio.wav');
  form.append('response_format', 'json');
  form.append('temperature', '0.0');
  if (language) {
    form.append('language', language);
  }

  const controller = new AbortController();
  const timer = setTimeout(() => controller.abort(), 120000);
  try {
    const res = await fetch(`${WHISPER_URL}/inference`, {
      method: 'POST',
      body: form,
      signal: controller.signal,
    });
    if (!res.ok) {
      const errText = await res.text().catch(() => '');
      throw new Error(`whisper-server HTTP ${res.status}: ${errText.slice(0, 200)}`);
    }
    const contentType = res.headers.get('content-type') || '';
    if (contentType.includes('application/json')) {
      const data = await res.json();
      return String(data?.text ?? '').trim();
    }
    const text = await res.text();
    try {
      const parsed = JSON.parse(text);
      return String(parsed?.text ?? '').trim();
    } catch {
      return text.trim();
    }
  } finally {
    clearTimeout(timer);
  }
}

async function transcribeWithCli(wavBuffer, language) {
  if (!fs.existsSync(WHISPER_CLI)) {
    throw new Error(`whisper-cli binary not found at ${WHISPER_CLI}`);
  }
  if (!fs.existsSync(WHISPER_MODEL)) {
    throw new Error(`whisper model not found at ${WHISPER_MODEL}`);
  }

  const tmpWav = path.join(os.tmpdir(), `agy-phone-${Date.now()}-${crypto.randomBytes(6).toString('hex')}.wav`);
  await fsp.writeFile(tmpWav, wavBuffer);

  try {
    const args = ['-m', WHISPER_MODEL, '-f', tmpWav, '-nt', '-np'];
    if (language && language !== 'auto') {
      args.push('-l', language);
    } else {
      args.push('-l', 'auto');
    }
    const { stdout } = await execFileAsync(WHISPER_CLI, args, {
      timeout: 120000,
      maxBuffer: 2 * 1024 * 1024,
    });
    return stdout.trim();
  } finally {
    await fsp.unlink(tmpWav).catch(() => {});
  }
}

// ---------------------------------------------------------------------------
// Active Turn Manager & WebSocket Broadcast
// ---------------------------------------------------------------------------

const wsClients = new Set();
let activeTurn = null;

function broadcast(payload) {
  const raw = JSON.stringify(payload);
  for (const client of wsClients) {
    if (client.readyState === WebSocket.OPEN) {
      try {
        client.send(raw);
      } catch (err) {
        console.warn(`[ws] Send error: ${err.message}`);
      }
    }
  }
}

function sendToClient(ws, payload) {
  if (ws && ws.readyState === WebSocket.OPEN) {
    try {
      ws.send(JSON.stringify(payload));
    } catch (err) {
      console.warn(`[ws] Send error: ${err.message}`);
    }
  }
}

function normalizeToolState(rawState) {
  const s = String(rawState || 'ACTIVE').toUpperCase();
  if (s === 'ERROR' || s === 'FAILED' || s === 'CANCELLED') return 'ERROR';
  if (s === 'DONE' || s === 'COMPLETED' || s === 'SUCCESS') return 'DONE';
  return 'ACTIVE';
}

function normalizeResultStatus(rawStatus) {
  const s = String(rawStatus || 'SUCCESS').toUpperCase();
  if (s === 'CANCELLED' || s === 'CANCELED') return 'CANCELLED';
  if (s === 'ERROR' || s === 'FAILED') return 'ERROR';
  return 'SUCCESS';
}

function stopActiveTurn(reason = 'CANCELLED') {
  if (!activeTurn) {
    broadcast({ type: 'status', busy: false, activeTool: null });
    return Promise.resolve(false);
  }

  const turn = activeTurn;
  if (turn.stopping) {
    return turn.donePromise.then(() => true);
  }

  turn.stopping = true;
  turn.cancelled = true;
  turn.cancelReason = reason;

  try {
    turn.child.kill('SIGTERM');
  } catch {
    // Process may already have exited
  }

  // Fallback SIGKILL if process doesn't terminate promptly
  const killTimer = setTimeout(() => {
    try {
      if (turn.child.exitCode === null && !turn.child.killed) {
        turn.child.kill('SIGKILL');
      }
    } catch {
      // ignore
    }
  }, 1500);
  killTimer.unref();

  return turn.donePromise.then(() => {
    clearTimeout(killTimer);
    return true;
  });
}

function startTurn({ conversationId, text, model, voiceMode, attachments = [] }) {
  let conv = store.get(conversationId);
  if (!conv) {
    conv = store.create({ id: conversationId, model: model || DEFAULT_MODEL });
  } else if (model && model.trim() && conv.model !== model.trim()) {
    store.setModel(conv.id, model.trim());
  }

  const safeAttachments = Array.isArray(attachments)
    ? attachments
        .filter((a) => a && typeof a.path === 'string' && a.path.trim())
        .map((a) => ({
          id: typeof a.id === 'string' ? a.id : '',
          path: a.path.trim(),
          name: typeof a.name === 'string' && a.name.trim() ? a.name.trim() : path.basename(a.path.trim()),
          mime: typeof a.mime === 'string' && a.mime.trim() ? a.mime.trim() : 'application/octet-stream',
          size: Math.max(0, Number(a.size) || 0),
          isImage: Boolean(a.isImage || String(a.mime || '').startsWith('image/')),
        }))
    : [];

  const userDisplayText = typeof text === 'string' ? text.trim() : '';
  const effectiveText = userDisplayText || (safeAttachments.length > 0 ? 'Analyze the attached file(s).' : '');

  const userMessage = {
    id: crypto.randomUUID(),
    role: 'user',
    text: userDisplayText,
    tools: [],
    attachments: safeAttachments,
    timestamp: Date.now(),
  };
  store.appendMessage(conv.id, userMessage);

  const messageId = crypto.randomUUID();
  let promptBody = effectiveText;
  if (safeAttachments.length > 0) {
    const lines = safeAttachments.map((a) => {
      const sizeKb = Math.max(1, Math.round((a.size || 0) / 1024));
      return `- ${a.name} (${a.mime}, ${sizeKb} KB): ${a.path}`;
    });
    promptBody =
      `[Attached files saved locally — inspect them with view_file before answering:\n${lines.join('\n')}]\n\n${effectiveText}`;
  }
  const prompt = voiceMode ? `${VOICE_MODE_HINT}${promptBody}` : promptBody;

  const permMode = readPermissionMode();
  const args = [
    '--input-format',
    'stream-json',
    '--output-format',
    'stream-json',
  ];
  if (permMode === 'turbo') {
    args.push('--dangerously-skip-permissions');
  } else {
    args.push('--mode', permMode);
  }
  if (conv.agyConversationId) {
    args.push('--conversation', conv.agyConversationId);
  }
  if (conv.model) {
    args.push('--model', conv.model);
  }

  const child = spawn(AGY_BIN, args, {
    stdio: ['pipe', 'pipe', 'pipe'],
    env: { ...process.env, NO_COLOR: '1' },
  });

  let resolveDone;
  const donePromise = new Promise((resolve) => {
    resolveDone = resolve;
  });

  const turn = {
    conversationId: conv.id,
    messageId,
    child,
    activeTool: null,
    accumulatedText: '',
    tools: new Map(), // stepIndex -> { stepIndex, name, params, output, state }
    finished: false,
    stopping: false,
    cancelled: false,
    stderr: '',
    startedAt: Date.now(),
    usage: null,
    durationSeconds: null,
    donePromise,
  };

  activeTurn = turn;

  broadcast({ type: 'turn_start', conversationId: conv.id, messageId });
  broadcast({ type: 'status', busy: true, activeTool: null });

  const finalize = ({ status, finalText, error }) => {
    if (turn.finished) return;
    turn.finished = true;

    const textToStore = typeof finalText === 'string' ? finalText : turn.accumulatedText;
    const toolList = Array.from(turn.tools.values())
      .sort((a, b) => a.stepIndex - b.stepIndex)
      .map((t) => ({
        stepIndex: t.stepIndex,
        name: t.name,
        params: t.params,
        output: t.output,
        state: status === 'CANCELLED' && t.state === 'ACTIVE' ? 'ERROR' : t.state,
        durationSeconds: t.durationSeconds ?? null,
      }));

    const wallSecs = Math.max(0.1, Number(((Date.now() - turn.startedAt) / 1000).toFixed(1)));
    const durationSeconds =
      typeof turn.durationSeconds === 'number' &&
      Number.isFinite(turn.durationSeconds) &&
      turn.durationSeconds > 0 &&
      turn.durationSeconds <= wallSecs + 5
        ? Number(turn.durationSeconds.toFixed(1))
        : wallSecs;

    let turnUsage = turn.usage;
    if (!turnUsage && (textToStore.length > 0 || toolList.length > 0)) {
      const estIn = Math.max(1, Math.round(estimateCharsForConv(store.get(conv.id)) / 4));
      const estOut = Math.max(1, Math.round(textToStore.length / 4));
      turnUsage = {
        input_tokens: estIn,
        output_tokens: estOut,
        thinking_tokens: 0,
        cache_read_tokens: 0,
        total_tokens: estIn + estOut,
      };
    }

    if (textToStore.length > 0 || toolList.length > 0) {
      store.appendMessage(conv.id, {
        id: messageId,
        role: 'assistant',
        text: textToStore,
        tools: toolList,
        durationSeconds,
        timestamp: Date.now(),
      });
    }
    if (turnUsage || toolList.length > 0) {
      store.recordTurnUsage(conv.id, turnUsage, toolList.length);
    }

    if (activeTurn === turn) {
      activeTurn = null;
    }

    const latestConv = store.get(conv.id);
    const donePayload = {
      type: 'turn_done',
      conversationId: conv.id,
      messageId,
      text: textToStore,
      agyConversationId: latestConv?.agyConversationId ?? conv.agyConversationId ?? null,
      status,
      durationSeconds,
      usage: computeConversationUsage(latestConv),
    };
    if (error) {
      donePayload.error = error;
    }

    broadcast(donePayload);
    broadcast({ type: 'status', busy: false, activeTool: null });
    resolveDone(donePayload);
  };

  const handleNdjsonLine = (line) => {
    const trimmed = line.trim();
    if (!trimmed) return;

    let evt;
    try {
      evt = JSON.parse(trimmed);
    } catch {
      // Ignore non-JSON diagnostic lines on stdout
      return;
    }

    if (turn.finished) return;

    const eventType = evt.event || evt.type;

    if (eventType === 'init') {
      const agyConvId = evt.conversation_id || evt.init?.conversation_id;
      if (agyConvId) {
        store.setAgyConversationId(conv.id, agyConvId);
      }
      return;
    }

    if (eventType === 'step_update') {
      const su = evt.step_update || evt;
      if (su.conversation_id) {
        store.setAgyConversationId(conv.id, su.conversation_id);
      }
      if (su.usage && typeof su.usage === 'object') {
        turn.usage = su.usage;
      }
      if (typeof su.duration_seconds === 'number') {
        turn.durationSeconds = su.duration_seconds;
      }

      if (typeof su.text_delta === 'string' && su.text_delta.length > 0) {
        turn.accumulatedText += su.text_delta;
        broadcast({
          type: 'text_delta',
          conversationId: conv.id,
          messageId,
          delta: su.text_delta,
        });
      }

      if (
        su.step_type === 'thinking' ||
        typeof su.thinking_delta === 'string' ||
        typeof su.thought === 'string'
      ) {
        const thoughtText = String(su.thinking_delta || su.thought || 'Thinking…').trim();
        if (thoughtText) {
          broadcast({
            type: 'thinking_update',
            conversationId: conv.id,
            messageId,
            text: thoughtText.slice(0, 300),
            state: normalizeToolState(su.state),
          });
        }
      }

      const isToolStep =
        su.step_type === 'tool' ||
        su.step_type === 'subagent' ||
        Boolean(su.tool_name) ||
        Boolean(su.tool_info) ||
        Boolean(su.subagent_info);

      if (isToolStep) {
        const stepIndex = typeof su.step_index === 'number' ? su.step_index : turn.tools.size;
        const toolName = String(
          su.tool_name || su.tool_info?.name || su.subagent_info?.role || su.subagent_info?.type_name || 'tool'
        );
        const state = normalizeToolState(su.state);

        let params = '';
        const rawParams =
          su.tool_info?.parameters ??
          su.tool_info?.input ??
          su.tool_args ??
          su.parameters ??
          su.subagent_info;
        if (rawParams !== undefined) {
          params = typeof rawParams === 'string' ? rawParams : JSON.stringify(rawParams);
        }
        params = truncateString(params, MAX_TOOL_OUTPUT_CHARS);

        let output = '';
        const rawOutput = su.tool_info?.output ?? su.output;
        if (rawOutput !== undefined) {
          output = typeof rawOutput === 'string' ? rawOutput : JSON.stringify(rawOutput);
        }
        output = truncateString(output, MAX_TOOL_OUTPUT_CHARS);

        const stepDuration =
          typeof su.duration_seconds === 'number' && Number.isFinite(su.duration_seconds) && su.duration_seconds <= 600
            ? Number(su.duration_seconds.toFixed(1))
            : null;

        const prev = turn.tools.get(stepIndex);
        const merged = {
          stepIndex,
          name: toolName,
          params: params || prev?.params || '',
          output: output || prev?.output || '',
          state,
          durationSeconds: stepDuration ?? prev?.durationSeconds ?? null,
        };
        turn.tools.set(stepIndex, merged);

        turn.activeTool = state === 'ACTIVE' ? toolName : null;

        broadcast({
          type: 'tool_update',
          conversationId: conv.id,
          messageId,
          stepIndex,
          toolName,
          state,
          params: merged.params,
          output: merged.output,
          durationSeconds: merged.durationSeconds,
        });
        broadcast({
          type: 'status',
          busy: true,
          activeTool: turn.activeTool,
        });
      }
      return;
    }

    if (eventType === 'result') {
      const res = evt.result || evt;
      if (res.conversation_id) {
        store.setAgyConversationId(conv.id, res.conversation_id);
      }
      if (res.usage && typeof res.usage === 'object') {
        turn.usage = res.usage;
      }
      if (typeof res.duration_seconds === 'number') {
        turn.durationSeconds = res.duration_seconds;
      }

      if (turn.cancelled) {
        finalize({ status: 'CANCELLED', finalText: turn.accumulatedText });
        return;
      }

      const status = normalizeResultStatus(res.status);
      const finalText =
        typeof res.response === 'string' && res.response.length > 0
          ? res.response
          : turn.accumulatedText;
      const error = res.error ? String(res.error) : undefined;
      finalize({ status, finalText, error });
    }
  };

  let stdoutBuf = '';
  child.stdout.setEncoding('utf8');
  child.stdout.on('data', (chunk) => {
    stdoutBuf += chunk;
    let idx;
    while ((idx = stdoutBuf.indexOf('\n')) !== -1) {
      const line = stdoutBuf.slice(0, idx);
      stdoutBuf = stdoutBuf.slice(idx + 1);
      handleNdjsonLine(line);
    }
  });

  child.stderr.setEncoding('utf8');
  child.stderr.on('data', (chunk) => {
    if (turn.stderr.length < 8192) {
      turn.stderr += chunk;
    }
  });

  child.on('error', (err) => {
    if (turn.cancelled) {
      finalize({ status: 'CANCELLED', finalText: turn.accumulatedText });
    } else {
      finalize({
        status: 'ERROR',
        finalText: turn.accumulatedText,
        error: `Failed to spawn ${AGY_BIN}: ${err.message}`,
      });
    }
  });

  child.on('close', (code, signal) => {
    if (stdoutBuf.trim()) {
      handleNdjsonLine(stdoutBuf);
      stdoutBuf = '';
    }
    if (!turn.finished) {
      if (turn.cancelled) {
        finalize({ status: 'CANCELLED', finalText: turn.accumulatedText });
      } else if (code !== 0) {
        const errMsg = turn.stderr.trim() || `agy exited with code ${code ?? 'null'} (signal ${signal ?? 'none'})`;
        finalize({ status: 'ERROR', finalText: turn.accumulatedText, error: errMsg });
      } else {
        finalize({ status: 'SUCCESS', finalText: turn.accumulatedText });
      }
    }
  });

  // Send the single NDJSON user turn message and close stdin so agy exits cleanly after result
  const inputMessage = `${JSON.stringify({
    event: 'user',
    message: { role: 'user', content: prompt },
  })}\n`;

  child.stdin.on('error', () => {
    // Ignore EPIPE if child exits early
  });
  child.stdin.end(inputMessage, 'utf8');

  return turn;
}

// ---------------------------------------------------------------------------
// HTTP Server & REST Routes
// ---------------------------------------------------------------------------

const server = http.createServer(async (req, res) => {
  res.setHeader('Access-Control-Allow-Origin', '*');
  res.setHeader('Access-Control-Allow-Methods', 'GET, POST, DELETE, OPTIONS');
  res.setHeader('Access-Control-Allow-Headers', 'Authorization, Content-Type');

  if (req.method === 'OPTIONS') {
    res.writeHead(204);
    res.end();
    return;
  }

  const url = new URL(req.url || '/', `http://${req.headers.host || `${HOST}:${PORT}`}`);
  const pathname = url.pathname;

  try {
    // Unauthenticated health probe
    if (req.method === 'GET' && pathname === '/health') {
      const [agy, whisper, phoneMcp] = await Promise.all([
        getAgyVersion(),
        probeHealthUrl(`${WHISPER_URL}/health`),
        probeHealthUrl(`${PHONE_MCP_URL}/health`),
      ]);
      sendJson(res, 200, {
        ok: true,
        bridge: 'up',
        agy,
        whisper,
        phoneMcp,
        activeSessionId: activeTurn ? activeTurn.conversationId : null,
      });
      return;
    }

    // GET /files?path=<encoded> (accepts Bearer header or ?token=)
    if (req.method === 'GET' && pathname === '/files') {
      const headerTok = extractBearerToken(req);
      const queryTok = url.searchParams.get('token') || '';
      if (!isTokenValid(headerTok) && !isTokenValid(queryTok)) {
        sendJson(res, 401, { error: 'Unauthorized' });
        return;
      }
      const rawPath = url.searchParams.get('path') || '';
      const info = resolveAllowedImagePath(rawPath);
      if (!info) {
        sendJson(res, 403, { error: 'Path not allowed or unsupported image type' });
        return;
      }
      let stat;
      try {
        stat = await fsp.stat(info.resolved);
      } catch {
        sendJson(res, 404, { error: 'File not found' });
        return;
      }
      if (!stat.isFile() || stat.size > 25 * 1024 * 1024) {
        sendJson(res, 400, { error: 'Invalid or oversized file' });
        return;
      }
      const bytes = await fsp.readFile(info.resolved);
      res.writeHead(200, {
        'Content-Type': info.mime,
        'Content-Length': bytes.length,
        'Cache-Control': 'private, max-age=3600',
      });
      res.end(bytes);
      return;
    }

    // All remaining endpoints require Bearer auth
    const token = extractBearerToken(req);
    if (!isTokenValid(token)) {
      sendJson(res, 401, { error: 'Unauthorized' });
      return;
    }

    // GET /models
    if (req.method === 'GET' && pathname === '/models') {
      const refresh = url.searchParams.get('refresh') === '1';
      const models = await getModels(refresh);
      sendJson(res, 200, { models });
      return;
    }

    // GET /conversations
    if (req.method === 'GET' && pathname === '/conversations') {
      sendJson(res, 200, { conversations: store.list() });
      return;
    }

    // POST /conversations
    if (req.method === 'POST' && pathname === '/conversations') {
      const body = await readJsonBody(req);
      const conv = store.create({
        title: typeof body.title === 'string' ? body.title : undefined,
        model: typeof body.model === 'string' ? body.model : undefined,
      });
      sendJson(res, 201, { conversation: store.summarize(conv) });
      return;
    }

    // GET /auth/status
    if (req.method === 'GET' && pathname === '/auth/status') {
      const status = await getAgyAuthStatus();
      sendJson(res, 200, status);
      return;
    }

    // POST /auth/login/start
    if (req.method === 'POST' && pathname === '/auth/login/start') {
      const authUrl = await startAgyBrowserlessLogin();
      sendJson(res, 200, { ok: true, authUrl });
      return;
    }

    // POST /auth/login/complete
    if (req.method === 'POST' && pathname === '/auth/login/complete') {
      const body = await readJsonBody(req);
      const status = await completeAgyBrowserlessLogin(body?.code);
      sendJson(res, 200, { ok: true, ...status });
      return;
    }

    // POST /auth/logout
    if (req.method === 'POST' && pathname === '/auth/logout') {
      cancelPendingLogin();
      try {
        await execFileAsync(AGY_BIN, ['logout'], {
          timeout: 10000,
          maxBuffer: 128 * 1024,
          env: { ...process.env, NO_COLOR: '1' },
        });
      } catch (err) {
        console.warn(`[auth] agy logout warning: ${err.message}`);
      }
      modelsCache = { ts: 0, models: null };
      quotasCache = { ts: 0, quotas: [] };
      const status = await getAgyAuthStatus();
      broadcast({ type: 'auth_updated', ...status });
      sendJson(res, 200, { ok: true, ...status });
      return;
    }

    // GET /permissions
    if (req.method === 'GET' && pathname === '/permissions') {
      sendJson(res, 200, { mode: readPermissionMode(), modes: PERMISSION_MODES });
      return;
    }

    // POST /permissions
    if (req.method === 'POST' && pathname === '/permissions') {
      const body = await readJsonBody(req);
      const mode = writePermissionMode(body?.mode);
      broadcast({ type: 'permission_mode', mode });
      sendJson(res, 200, { ok: true, mode });
      return;
    }

    // GET /usage
    if (req.method === 'GET' && pathname === '/usage') {
      const refresh = url.searchParams.get('refresh') === '1';
      const convId = (url.searchParams.get('conversationId') || '').trim();
      const conv = convId ? store.get(convId) : null;
      const quotas = await getAgyQuotas(refresh);
      sendJson(res, 200, {
        quotas,
        permissionMode: readPermissionMode(),
        conversationUsage: computeConversationUsage(conv),
        totals: store.getTotals(),
      });
      return;
    }

    // POST /upload?name=<enc>&mime=<enc>
    if (req.method === 'POST' && pathname === '/upload') {
      const rawName = url.searchParams.get('name') || req.headers['x-file-name'] || 'attachment';
      const mime = String(
        url.searchParams.get('mime') || req.headers['content-type'] || 'application/octet-stream'
      ).split(';')[0].trim() || 'application/octet-stream';
      const fileBuf = await readRawBody(req, MAX_UPLOAD_BODY);
      if (!fileBuf || fileBuf.length === 0) {
        sendJson(res, 400, { error: 'Empty upload body' });
        return;
      }
      const safeName = sanitizeFileName(rawName);
      const id = crypto.randomBytes(6).toString('hex');
      const savedName = `${Date.now()}-${id}-${safeName}`;
      await fsp.mkdir(UPLOADS_DIR, { recursive: true });
      const savedPath = path.join(UPLOADS_DIR, savedName);
      await fsp.writeFile(savedPath, fileBuf);
      sendJson(res, 201, {
        ok: true,
        id,
        path: savedPath,
        name: path.basename(String(rawName || safeName)).slice(0, 120) || safeName,
        mime,
        size: fileBuf.length,
        isImage: mime.startsWith('image/'),
      });
      return;
    }

    // POST /conversations/:id/compact
    const compactMatch = pathname.match(/^\/conversations\/([^/]+)\/compact$/);
    if (req.method === 'POST' && compactMatch) {
      const convId = decodeURIComponent(compactMatch[1]);
      const conv = store.get(convId);
      if (!conv) {
        sendJson(res, 404, { error: 'Conversation not found' });
        return;
      }
      if (!conv.agyConversationId) {
        sendJson(res, 200, { ok: true, output: 'No remote conversation to compact yet.' });
        return;
      }
      try {
        const { stdout, stderr } = await execFileAsync(AGY_BIN, ['conversations', 'compact'], {
          timeout: 20000,
          maxBuffer: 256 * 1024,
          env: { ...process.env, NO_COLOR: '1' },
        });
        sendJson(res, 200, { ok: true, output: stripAnsi(`${stdout}\n${stderr}`).trim() || 'Compacted idle conversations.' });
      } catch (err) {
        sendJson(res, 500, { error: `Compact failed: ${err.stderr || err.message}` });
      }
      return;
    }

    // GET /conversations/:id/messages
    const messagesMatch = pathname.match(/^\/conversations\/([^/]+)\/messages$/);
    if (req.method === 'GET' && messagesMatch) {
      const convId = decodeURIComponent(messagesMatch[1]);
      const conv = store.get(convId);
      if (!conv) {
        sendJson(res, 404, { error: 'Conversation not found' });
        return;
      }
      const sanitizedMessages = conv.messages.map((m) => {
        if (typeof m?.durationSeconds === 'number' && m.durationSeconds > 600) {
          return { ...m, durationSeconds: null };
        }
        return m;
      });
      sendJson(res, 200, {
        messages: sanitizedMessages,
        usage: computeConversationUsage(conv),
      });
      return;
    }

    // DELETE /conversations/:id
    const deleteMatch = pathname.match(/^\/conversations\/([^/]+)$/);
    if (req.method === 'DELETE' && deleteMatch) {
      const convId = decodeURIComponent(deleteMatch[1]);
      if (activeTurn && activeTurn.conversationId === convId) {
        await stopActiveTurn('CANCELLED');
      }
      const deleted = store.delete(convId);
      if (!deleted) {
        sendJson(res, 404, { error: 'Conversation not found' });
        return;
      }
      sendJson(res, 200, { ok: true });
      return;
    }

    // POST /transcribe
    if (req.method === 'POST' && pathname === '/transcribe') {
      const language = (url.searchParams.get('language') || 'auto').trim() || 'auto';
      const wavBuffer = await readRawBody(req, MAX_AUDIO_BODY);
      if (!wavBuffer || wavBuffer.length === 0) {
        sendJson(res, 400, { error: 'Empty audio body; expected raw audio/wav bytes' });
        return;
      }

      const start = Date.now();
      let serverErr = null;
      try {
        const text = await transcribeWithServer(wavBuffer, language);
        sendJson(res, 200, {
          text,
          durationMs: Date.now() - start,
          engine: 'whisper-server',
        });
        return;
      } catch (err) {
        serverErr = err;
      }

      try {
        const text = await transcribeWithCli(wavBuffer, language);
        sendJson(res, 200, {
          text,
          durationMs: Date.now() - start,
          engine: 'whisper-cli',
        });
        return;
      } catch (cliErr) {
        sendJson(res, 503, {
          error: `Transcription unavailable. whisper-server: ${serverErr?.message}; whisper-cli: ${cliErr.message}`,
        });
        return;
      }
    }

    // POST /mcp/register
    if (req.method === 'POST' && pathname === '/mcp/register') {
      const body = await readJsonBody(req);
      const mcpUrl =
        typeof body.mcpUrl === 'string' && body.mcpUrl.trim()
          ? body.mcpUrl.trim()
          : `${PHONE_MCP_URL}/mcp`;
      const mcpToken =
        typeof body.token === 'string' && body.token.trim() ? body.token.trim() : AUTH_TOKEN;

      try {
        const { stdout, stderr } = await execFileAsync(
          AGY_BIN,
          ['mcp', 'add', '--type', 'http', '--header', `Authorization: Bearer ${mcpToken}`, 'phone', mcpUrl],
          { timeout: 15000, maxBuffer: 256 * 1024 }
        );
        sendJson(res, 200, {
          ok: true,
          name: 'phone',
          mcpUrl,
          output: stripAnsi(`${stdout}\n${stderr}`).trim(),
        });
      } catch (err) {
        sendJson(res, 500, {
          error: `Failed to register phone MCP server: ${err.stderr || err.message}`,
        });
      }
      return;
    }

    sendJson(res, 404, { error: 'Not found' });
  } catch (err) {
    const code = err?.statusCode || 500;
    sendJson(res, code, { error: err?.message || 'Internal server error' });
  }
});

// ---------------------------------------------------------------------------
// WebSocket Server (/ws?token=<TOKEN>)
// ---------------------------------------------------------------------------

const wss = new WebSocketServer({ noServer: true });

server.on('upgrade', (req, socket, head) => {
  const url = new URL(req.url || '/', `http://${req.headers.host || `${HOST}:${PORT}`}`);
  if (url.pathname !== '/ws') {
    socket.write('HTTP/1.1 404 Not Found\r\nConnection: close\r\n\r\n');
    socket.destroy();
    return;
  }

  const queryToken = url.searchParams.get('token') || '';
  const bearerToken = extractBearerToken(req);
  if (!isTokenValid(queryToken) && !isTokenValid(bearerToken)) {
    socket.write('HTTP/1.1 401 Unauthorized\r\nConnection: close\r\n\r\n');
    socket.destroy();
    return;
  }

  wss.handleUpgrade(req, socket, head, (ws) => {
    wss.emit('connection', ws, req);
  });
});

wss.on('connection', (ws) => {
  wsClients.add(ws);

  sendToClient(ws, {
    type: 'status',
    busy: Boolean(activeTurn),
    activeTool: activeTurn?.activeTool ?? null,
    permissionMode: readPermissionMode(),
  });

  ws.on('message', async (raw) => {
    let msg;
    try {
      msg = JSON.parse(raw.toString('utf8'));
    } catch {
      sendToClient(ws, { type: 'error', message: 'Invalid JSON WebSocket message' });
      return;
    }

    const type = msg?.type;
    if (!type) {
      sendToClient(ws, { type: 'error', message: 'Missing message type' });
      return;
    }

    if (type === 'send_message') {
      const conversationId = typeof msg.conversationId === 'string' ? msg.conversationId.trim() : '';
      const text = typeof msg.text === 'string' ? msg.text.trim() : '';
      const model = typeof msg.model === 'string' ? msg.model.trim() : undefined;
      const voiceMode = Boolean(msg.voiceMode);
      const attachments = Array.isArray(msg.attachments) ? msg.attachments : [];

      if (!conversationId) {
        sendToClient(ws, { type: 'error', message: 'send_message requires conversationId' });
        return;
      }
      if (!text && attachments.length === 0) {
        sendToClient(ws, { type: 'error', message: 'send_message requires non-empty text or attachments' });
        return;
      }
      if (activeTurn) {
        sendToClient(ws, {
          type: 'error',
          message: 'A turn is already in progress. Use steer or stop.',
        });
        return;
      }

      startTurn({ conversationId, text, model, voiceMode, attachments });
      return;
    }

    if (type === 'steer') {
      const conversationId = typeof msg.conversationId === 'string' ? msg.conversationId.trim() : '';
      const text = typeof msg.text === 'string' ? msg.text.trim() : '';
      const model = typeof msg.model === 'string' ? msg.model.trim() : undefined;
      const voiceMode = Boolean(msg.voiceMode);
      const attachments = Array.isArray(msg.attachments) ? msg.attachments : [];

      if (!conversationId) {
        sendToClient(ws, { type: 'error', message: 'steer requires conversationId' });
        return;
      }
      if (!text && attachments.length === 0) {
        sendToClient(ws, { type: 'error', message: 'steer requires non-empty text or attachments' });
        return;
      }

      if (activeTurn) {
        await stopActiveTurn('CANCELLED');
      }
      startTurn({ conversationId, text, model, voiceMode, attachments });
      return;
    }

    if (type === 'stop') {
      const conversationId = typeof msg.conversationId === 'string' ? msg.conversationId.trim() : '';
      if (activeTurn && (!conversationId || activeTurn.conversationId === conversationId)) {
        await stopActiveTurn('CANCELLED');
      } else {
        broadcast({ type: 'status', busy: Boolean(activeTurn), activeTool: activeTurn?.activeTool ?? null });
      }
      return;
    }

    if (type === 'set_model') {
      const conversationId = typeof msg.conversationId === 'string' ? msg.conversationId.trim() : '';
      const model = typeof msg.model === 'string' ? msg.model.trim() : '';
      if (!conversationId || !model) {
        sendToClient(ws, { type: 'error', message: 'set_model requires conversationId and model' });
        return;
      }
      const updated = store.setModel(conversationId, model);
      if (!updated) {
        sendToClient(ws, { type: 'error', message: `Conversation not found: ${conversationId}` });
      }
      return;
    }

    sendToClient(ws, { type: 'error', message: `Unsupported message type: ${type}` });
  });

  ws.on('close', () => {
    wsClients.delete(ws);
  });

  ws.on('error', () => {
    wsClients.delete(ws);
  });
});

// ---------------------------------------------------------------------------
// Startup & Graceful Shutdown
// ---------------------------------------------------------------------------

server.listen(PORT, HOST, () => {
  console.log(`[agy-phone-bridge] Listening on http://${HOST}:${PORT} (WS: ws://${HOST}:${PORT}/ws)`);
  console.log(`[agy-phone-bridge] Data store: ${STORE_FILE}`);
  console.log(`[agy-phone-bridge] Whisper: ${WHISPER_URL} | Phone MCP: ${PHONE_MCP_URL}`);
});

async function shutdown(signal) {
  console.log(`[agy-phone-bridge] Received ${signal}, shutting down...`);
  cancelPendingLogin();
  if (activeTurn) {
    await stopActiveTurn('CANCELLED');
  }
  await store.save();
  for (const client of wsClients) {
    try {
      client.close(1001, 'Server shutting down');
    } catch {
      // ignore
    }
  }
  server.close(() => {
    process.exit(0);
  });
  setTimeout(() => process.exit(0), 2000).unref();
}

process.on('SIGINT', () => shutdown('SIGINT'));
process.on('SIGTERM', () => shutdown('SIGTERM'));
