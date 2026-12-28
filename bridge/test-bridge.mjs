#!/usr/bin/env node
import assert from 'node:assert/strict';
import http from 'node:http';
import fs from 'node:fs';
import fsp from 'node:fs/promises';
import path from 'node:path';
import os from 'node:os';
import net from 'node:net';
import { fileURLToPath } from 'node:url';
import { spawn, execFile } from 'node:child_process';
import { promisify } from 'node:util';
import { WebSocket } from 'ws';

const execFileAsync = promisify(execFile);
const __filename = fileURLToPath(import.meta.url);
const __dirname = path.dirname(__filename);

function getFreePort() {
  return new Promise((resolve, reject) => {
    const srv = net.createServer();
    srv.unref();
    srv.on('error', reject);
    srv.listen(0, '127.0.0.1', () => {
      const { port } = srv.address();
      srv.close(() => resolve(port));
    });
  });
}

async function waitForHealth(baseUrl, timeoutMs = 8000) {
  const deadline = Date.now() + timeoutMs;
  while (Date.now() < deadline) {
    try {
      const res = await fetch(`${baseUrl}/health`);
      if (res.ok) return await res.json();
    } catch {
      // retry
    }
    await new Promise((r) => setTimeout(r, 150));
  }
  throw new Error(`Timed out waiting for ${baseUrl}/health`);
}

function startBridge({ port, token, tokenFile, dataDir, whisperUrl, mcpUrl, agyBin }) {
  const env = {
    ...process.env,
    HOST: '127.0.0.1',
    PORT: String(port),
    AGY_PHONE_DATA_DIR: dataDir,
    AGY_PHONE_TOKEN_FILE: tokenFile,
    WHISPER_URL: whisperUrl,
    PHONE_MCP_URL: mcpUrl,
  };
  if (token !== undefined) {
    env.AGY_PHONE_TOKEN = token;
  } else {
    delete env.AGY_PHONE_TOKEN;
  }
  if (agyBin) {
    env.AGY_BIN = agyBin;
  }

  const child = spawn(process.execPath, [path.join(__dirname, 'server.mjs')], {
    env,
    stdio: ['ignore', 'pipe', 'pipe'],
  });

  let logs = '';
  child.stdout.on('data', (d) => (logs += d.toString()));
  child.stderr.on('data', (d) => (logs += d.toString()));

  const stop = () =>
    new Promise((resolve) => {
      if (child.exitCode !== null) return resolve();
      child.once('close', () => resolve());
      child.kill('SIGTERM');
      setTimeout(() => {
        if (child.exitCode === null) child.kill('SIGKILL');
      }, 2000).unref();
    });

  return { child, stop, getLogs: () => logs };
}

async function createMockAgyScript(tmpDir) {
  const scriptPath = path.join(tmpDir, 'mock-agy.mjs');
  const code = `#!/usr/bin/env node
import fs from 'node:fs';
import readline from 'node:readline';

const args = process.argv.slice(2);
if (args[0] === '--version') {
  console.log('1.6.4-mock');
  process.exit(0);
}
if (args[0] === 'models') {
  process.stdout.write('\\r⠋ Fetching available models...\\rgemini-4-neon-high            Gemini Neon (High)\\ngemini-4-neon-low             Gemini Neon (Low)\\n');
  process.exit(0);
}
if (args[0] === 'mcp' && args[1] === 'add') {
  console.log('Added MCP server ' + args.join(' '));
  process.exit(0);
}

// Stream-JSON turn emulation
let convId = 'agy-conv-mock-001';
const convIdx = args.indexOf('--conversation');
if (convIdx !== -1 && args[convIdx + 1]) {
  convId = args[convIdx + 1];
}
const modelIdx = args.indexOf('--model');
const model = modelIdx !== -1 ? args[modelIdx + 1] : 'gemini-4-neon-high';

const rl = readline.createInterface({ input: process.stdin, crlfDelay: Infinity });
rl.on('line', (line) => {
  if (!line.trim()) return;
  const msg = JSON.parse(line);
  const content = msg?.message?.content || '';
  console.log(JSON.stringify({ event: 'init', conversation_id: convId, init: { model } }));

  if (content.includes('SLOW_TURN')) {
    console.log(JSON.stringify({
      event: 'step_update',
      step_update: {
        conversation_id: convId,
        step_index: 1,
        state: 'ACTIVE',
        step_type: 'tool',
        tool_name: 'get_screen_tree',
        tool_info: { name: 'get_screen_tree', parameters: { includeInvisible: false } }
      }
    }));
    // Keep alive until SIGTERM kills it
    const keepAlive = setInterval(() => {}, 1000);
    process.on('SIGTERM', () => {
      clearInterval(keepAlive);
      process.exit(143);
    });
    return;
  }

  console.log(JSON.stringify({
    event: 'step_update',
    step_update: {
      conversation_id: convId,
      step_index: 1,
      state: 'ACTIVE',
      step_type: 'tool',
      tool_name: 'get_battery_status',
      tool_info: { name: 'get_battery_status', parameters: {} }
    }
  }));
  console.log(JSON.stringify({
    event: 'step_update',
    step_update: {
      conversation_id: convId,
      step_index: 1,
      state: 'DONE',
      step_type: 'tool',
      tool_name: 'get_battery_status',
      tool_info: { name: 'get_battery_status', parameters: {}, output: '{"level":88}' }
    }
  }));
  const reply = 'Echo(' + convId + '|' + model + '): ' + content;
  console.log(JSON.stringify({
    event: 'step_update',
    step_update: {
      conversation_id: convId,
      step_index: 2,
      state: 'ACTIVE',
      step_type: 'agent_response',
      text_delta: reply
    }
  }));
  console.log(JSON.stringify({
    event: 'result',
    result: {
      conversation_id: convId,
      status: 'SUCCESS',
      response: reply
    }
  }));
  process.exit(0);
});
`;
  await fsp.writeFile(scriptPath, code, { mode: 0o755 });
  await fsp.chmod(scriptPath, 0o755);
  return scriptPath;
}

async function runTests() {
  const tmpDir = await fsp.mkdtemp(path.join(os.tmpdir(), 'agy-phone-test-'));
  console.log(`[test] Using temp dir: ${tmpDir}`);

  // 0. Verify shell script syntax with bash -n
  const scripts = [
    'setup-whisper.sh',
    'start-bridge.sh',
    'stop-bridge.sh',
    'install-termux-boot.sh',
  ];
  for (const s of scripts) {
    const full = path.join(__dirname, s);
    await execFileAsync('bash', ['-n', full]);
    const st = await fsp.stat(full);
    assert.ok((st.mode & 0o111) !== 0, `${s} should be executable`);
  }
  console.log('[test] PASS: bash -n syntax & executable checks for all shell scripts');

  // Start mock Whisper HTTP server and mock Phone MCP health server
  const whisperPort = await getFreePort();
  const mcpPort = await getFreePort();
  let lastWhisperBody = '';

  const mockWhisper = http.createServer((req, res) => {
    if (req.method === 'GET' && req.url === '/health') {
      res.writeHead(200, { 'Content-Type': 'application/json' });
      res.end(JSON.stringify({ status: 'ok' }));
      return;
    }
    if (req.method === 'POST' && req.url === '/inference') {
      const chunks = [];
      req.on('data', (c) => chunks.push(c));
      req.on('end', () => {
        lastWhisperBody = Buffer.concat(chunks).toString('utf8');
        res.writeHead(200, { 'Content-Type': 'application/json' });
        res.end(JSON.stringify({ text: '  hello from whisper  ' }));
      });
      return;
    }
    res.writeHead(404);
    res.end();
  });

  const mockMcp = http.createServer((req, res) => {
    if (req.method === 'GET' && req.url === '/health') {
      res.writeHead(200, { 'Content-Type': 'application/json' });
      res.end(JSON.stringify({ ok: true }));
      return;
    }
    res.writeHead(404);
    res.end();
  });

  await new Promise((r) => mockWhisper.listen(whisperPort, '127.0.0.1', r));
  await new Promise((r) => mockMcp.listen(mcpPort, '127.0.0.1', r));

  // 1. Test real agy integration + auto-generated token persistence (chmod 600)
  const port1 = await getFreePort();
  const tokenFile1 = path.join(tmpDir, 'state1', 'token');
  const dataDir1 = path.join(tmpDir, 'data1');
  const bridge1 = startBridge({
    port: port1,
    token: undefined, // auto-generate & persist
    tokenFile: tokenFile1,
    dataDir: dataDir1,
    whisperUrl: `http://127.0.0.1:${whisperPort}`,
    mcpUrl: `http://127.0.0.1:${mcpPort}`,
  });

  try {
    const baseUrl1 = `http://127.0.0.1:${port1}`;
    const health = await waitForHealth(baseUrl1);
    assert.equal(health.ok, true);
    assert.equal(health.bridge, 'up');
    assert.equal(health.whisper, 'up');
    assert.equal(health.phoneMcp, 'up');
    assert.equal(health.activeSessionId, null);
    assert.ok(typeof health.agy === 'string' && health.agy.length > 0, 'Expected real agy version');
    console.log(`[test] PASS: GET /health (agy=${health.agy}, whisper=${health.whisper}, phoneMcp=${health.phoneMcp})`);

    // Verify token persisted with mode 0600
    const tokenStat = await fsp.stat(tokenFile1);
    assert.equal(tokenStat.mode & 0o777, 0o600, 'Token file must have chmod 600');
    const token = (await fsp.readFile(tokenFile1, 'utf8')).trim();
    assert.equal(token.length, 64, 'Generated token should be 64 hex chars (32 bytes)');
    console.log('[test] PASS: Auto-generated token persisted with chmod 600');

    // Verify 401 auth rejection on protected endpoints
    for (const [method, endpoint] of [
      ['GET', '/models'],
      ['GET', '/conversations'],
      ['POST', '/conversations'],
      ['POST', '/transcribe'],
      ['POST', '/mcp/register'],
    ]) {
      const rNoAuth = await fetch(`${baseUrl1}${endpoint}`, { method });
      assert.equal(rNoAuth.status, 401, `${method} ${endpoint} without token must be 401`);
      const rBadAuth = await fetch(`${baseUrl1}${endpoint}`, {
        method,
        headers: { Authorization: 'Bearer wrong-token' },
      });
      assert.equal(rBadAuth.status, 401, `${method} ${endpoint} with bad token must be 401`);
    }

    // Verify WS auth rejection
    await new Promise((resolve, reject) => {
      const wsBad = new WebSocket(`ws://127.0.0.1:${port1}/ws?token=invalid`);
      wsBad.on('open', () => reject(new Error('Unauthorized WS should not open')));
      wsBad.on('unexpected-response', (_req, res) => {
        assert.equal(res.statusCode, 401);
        resolve();
      });
      wsBad.on('error', () => {
        // handled by unexpected-response
      });
    });
    console.log('[test] PASS: Auth rejection (401) for REST and WebSocket');

    const authHeaders = { Authorization: `Bearer ${token}` };

    // Verify GET /models against real `agy models`
    const modelsRes = await fetch(`${baseUrl1}/models`, { headers: authHeaders });
    assert.equal(modelsRes.status, 200);
    const modelsData = await modelsRes.json();
    assert.ok(Array.isArray(modelsData.models) && modelsData.models.length >= 10, `Expected live agy models (>=10), got ${modelsData.models?.length}`);
    for (const m of modelsData.models) {
      assert.ok(typeof m.id === 'string' && !m.id.includes('\x1b') && !m.id.includes('\t'), 'Model id must be clean');
      assert.ok(typeof m.label === 'string' && !m.label.includes('Fetching'), 'Model label must be clean');
    }
    console.log(`[test] PASS: GET /models (${modelsData.models.length} live models parsed cleanly)`);

    // Verify Conversation CRUD & persistence
    const list0 = await (await fetch(`${baseUrl1}/conversations`, { headers: authHeaders })).json();
    assert.deepEqual(list0.conversations, []);

    const createdRes = await fetch(`${baseUrl1}/conversations`, {
      method: 'POST',
      headers: { ...authHeaders, 'Content-Type': 'application/json' },
      body: JSON.stringify({ title: 'Test Chat', model: 'gemini-4-neon-low' }),
    });
    assert.equal(createdRes.status, 201);
    const { conversation: conv } = await createdRes.json();
    assert.ok(conv.id);
    assert.equal(conv.title, 'Test Chat');
    assert.equal(conv.model, 'gemini-4-neon-low');
    assert.equal(conv.agyConversationId, null);
    assert.equal(conv.messageCount, 0);

    const list1 = await (await fetch(`${baseUrl1}/conversations`, { headers: authHeaders })).json();
    assert.equal(list1.conversations.length, 1);
    assert.equal(list1.conversations[0].id, conv.id);

    const msgsRes = await fetch(`${baseUrl1}/conversations/${conv.id}/messages`, { headers: authHeaders });
    assert.equal(msgsRes.status, 200);
    assert.deepEqual((await msgsRes.json()).messages, []);

    // Wait briefly for async atomic write
    await new Promise((r) => setTimeout(r, 100));
    assert.ok(fs.existsSync(path.join(dataDir1, 'conversations.json')), 'conversations.json should be persisted');

    // Verify POST /transcribe (multipart forwarding to whisper-server + empty 400 check)
    const emptyTranscribe = await fetch(`${baseUrl1}/transcribe`, {
      method: 'POST',
      headers: { ...authHeaders, 'Content-Type': 'audio/wav' },
      body: Buffer.alloc(0),
    });
    assert.equal(emptyTranscribe.status, 400);

    const fakeWav = Buffer.from('RIFF....WAVEfmt dummy-audio-bytes');
    const transcribeRes = await fetch(`${baseUrl1}/transcribe?language=en`, {
      method: 'POST',
      headers: { ...authHeaders, 'Content-Type': 'audio/wav' },
      body: fakeWav,
    });
    assert.equal(transcribeRes.status, 200);
    const transcribed = await transcribeRes.json();
    assert.equal(transcribed.text, 'hello from whisper');
    assert.equal(transcribed.engine, 'whisper-server');
    assert.ok(typeof transcribed.durationMs === 'number');
    assert.ok(lastWhisperBody.includes('name="file"') && lastWhisperBody.includes('name="language"'));
    console.log('[test] PASS: POST /transcribe multipart forwarding');

    const delRes = await fetch(`${baseUrl1}/conversations/${conv.id}`, {
      method: 'DELETE',
      headers: authHeaders,
    });
    assert.equal(delRes.status, 200);
    assert.deepEqual(await delRes.json(), { ok: true });

    const afterDel = await fetch(`${baseUrl1}/conversations/${conv.id}/messages`, { headers: authHeaders });
    assert.equal(afterDel.status, 404);
    console.log('[test] PASS: Conversation CRUD & JSON persistence');
  } finally {
    await bridge1.stop();
  }

  // 2. Test WebSocket streaming, voiceMode, stop, steer, set_model, and /mcp/register with mock agy
  const mockAgyBin = await createMockAgyScript(tmpDir);
  const port2 = await getFreePort();
  const token2 = 'test-token-deterministic-1234567890';
  const bridge2 = startBridge({
    port: port2,
    token: token2,
    tokenFile: path.join(tmpDir, 'state2', 'token'),
    dataDir: path.join(tmpDir, 'data2'),
    whisperUrl: `http://127.0.0.1:${whisperPort}`,
    mcpUrl: `http://127.0.0.1:${mcpPort}`,
    agyBin: mockAgyBin,
  });

  try {
    const baseUrl2 = `http://127.0.0.1:${port2}`;
    await waitForHealth(baseUrl2);
    const authHeaders2 = { Authorization: `Bearer ${token2}` };

    // Test POST /mcp/register
    const mcpReg = await fetch(`${baseUrl2}/mcp/register`, {
      method: 'POST',
      headers: { ...authHeaders2, 'Content-Type': 'application/json' },
      body: JSON.stringify({ mcpUrl: 'http://127.0.0.1:8766/mcp', token: token2 }),
    });
    assert.equal(mcpReg.status, 200);
    const mcpRegData = await mcpReg.json();
    assert.equal(mcpRegData.ok, true);
    assert.equal(mcpRegData.name, 'phone');
    console.log('[test] PASS: POST /mcp/register');

    // Create conversation
    const { conversation: wsConv } = await (
      await fetch(`${baseUrl2}/conversations`, {
        method: 'POST',
        headers: { ...authHeaders2, 'Content-Type': 'application/json' },
        body: JSON.stringify({ model: 'gemini-4-neon-high' }),
      })
    ).json();

    // Connect WebSocket
    const ws = new WebSocket(`ws://127.0.0.1:${port2}/ws?token=${token2}`);
    const queue = [];
    const waiters = [];
    ws.on('message', (raw) => {
      const msg = JSON.parse(raw.toString('utf8'));
      if (waiters.length > 0) {
        waiters.shift()(msg);
      } else {
        queue.push(msg);
      }
    });

    const nextMsg = (timeoutMs = 5000) =>
      new Promise((resolve, reject) => {
        if (queue.length > 0) return resolve(queue.shift());
        const t = setTimeout(() => reject(new Error('WS message timeout')), timeoutMs);
        waiters.push((m) => {
          clearTimeout(t);
          resolve(m);
        });
      });

    const waitForEvent = async (predicate, timeoutMs = 5000) => {
      const collected = [];
      const deadline = Date.now() + timeoutMs;
      while (Date.now() < deadline) {
        const msg = await nextMsg(Math.max(100, deadline - Date.now()));
        collected.push(msg);
        if (predicate(msg)) return { match: msg, collected };
      }
      throw new Error('Timed out waiting for matching WS event');
    };

    await new Promise((resolve, reject) => {
      ws.once('open', resolve);
      ws.once('error', reject);
    });

    // Initial status event
    const initStatus = await nextMsg();
    assert.equal(initStatus.type, 'status');
    assert.equal(initStatus.busy, false);

    // Test set_model
    ws.send(JSON.stringify({ type: 'set_model', conversationId: wsConv.id, model: 'gemini-4-neon-low' }));

    // Test send_message with voiceMode: true
    ws.send(
      JSON.stringify({
        type: 'send_message',
        conversationId: wsConv.id,
        text: 'Check my battery',
        voiceMode: true,
      })
    );

    const { match: done1, collected: events1 } = await waitForEvent((m) => m.type === 'turn_done');
    assert.equal(done1.status, 'SUCCESS');
    assert.equal(done1.agyConversationId, 'agy-conv-mock-001');
    assert.ok(done1.text.includes('[Voice mode:'), 'voiceMode hint should be prepended');
    assert.ok(done1.text.includes('gemini-4-neon-low'), 'set_model should take effect');
    assert.ok(events1.some((e) => e.type === 'turn_start'));
    assert.ok(events1.some((e) => e.type === 'tool_update' && e.toolName === 'get_battery_status' && e.state === 'ACTIVE'));
    assert.ok(events1.some((e) => e.type === 'tool_update' && e.toolName === 'get_battery_status' && e.state === 'DONE'));
    assert.ok(events1.some((e) => e.type === 'text_delta'));
    console.log('[test] PASS: WS send_message, set_model, voiceMode, tool_update, text_delta, turn_done');

    // Verify messages persisted to store
    const storedMsgs = (
      await (await fetch(`${baseUrl2}/conversations/${wsConv.id}/messages`, { headers: authHeaders2 })).json()
    ).messages;
    assert.equal(storedMsgs.length, 2);
    assert.equal(storedMsgs[0].role, 'user');
    assert.equal(storedMsgs[1].role, 'assistant');
    assert.equal(storedMsgs[1].tools.length, 1);
    assert.equal(storedMsgs[1].tools[0].name, 'get_battery_status');

    // Test stop cancels active turn cleanly
    ws.send(JSON.stringify({ type: 'send_message', conversationId: wsConv.id, text: 'SLOW_TURN test stop' }));
    await waitForEvent((m) => m.type === 'tool_update' && m.toolName === 'get_screen_tree');
    ws.send(JSON.stringify({ type: 'stop', conversationId: wsConv.id }));
    const { match: stopDone } = await waitForEvent((m) => m.type === 'turn_done');
    assert.equal(stopDone.status, 'CANCELLED');
    console.log('[test] PASS: WS stop cancels active turn with status=CANCELLED');

    // Test steer cancels active turn and immediately sends steering prompt in same agyConversationId
    ws.send(JSON.stringify({ type: 'send_message', conversationId: wsConv.id, text: 'SLOW_TURN before steer' }));
    await waitForEvent((m) => m.type === 'tool_update' && m.toolName === 'get_screen_tree');
    ws.send(JSON.stringify({ type: 'steer', conversationId: wsConv.id, text: 'Actually check weather instead' }));
    const { match: steerCancel } = await waitForEvent((m) => m.type === 'turn_done');
    assert.equal(steerCancel.status, 'CANCELLED');
    const { match: steerSuccess } = await waitForEvent((m) => m.type === 'turn_done');
    assert.equal(steerSuccess.status, 'SUCCESS');
    assert.equal(steerSuccess.agyConversationId, 'agy-conv-mock-001');
    assert.ok(steerSuccess.text.includes('Actually check weather instead'));
    console.log('[test] PASS: WS steer cancels active turn and resumes same conversation');

    ws.close();
  } finally {
    await bridge2.stop();
  }

  mockWhisper.close();
  mockMcp.close();
  await fsp.rm(tmpDir, { recursive: true, force: true });
  console.log('\n[test] ALL BRIDGE SMOKE TESTS PASSED!');
}

runTests().catch((err) => {
  console.error('[test] FAILED:', err);
  process.exit(1);
});
