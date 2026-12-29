#!/usr/bin/env node
/**
 * Agy Mobile — Zero-Dependency ARM64 Local Web Search & Fetch MCP Server
 * Stdio JSON-RPC 2.0 (MCP 2024-11-05) — DuckDuckGo + Bing RSS search & clean HTML fetch.
 */
import readline from 'node:readline';

const UA = 'Mozilla/5.0 (Linux; Android 15; AgyMobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/134.0.0.0 Mobile Safari/537.36';

function decodeEntities(str) {
  return String(str || '')
    .replace(/&amp;/g, '&')
    .replace(/&lt;/g, '<')
    .replace(/&gt;/g, '>')
    .replace(/&quot;/g, '"')
    .replace(/&#39;|&apos;/g, "'")
    .replace(/&#x([0-9a-fA-F]+);/g, (_, hex) => String.fromCodePoint(parseInt(hex, 16)))
    .replace(/&#(\d+);/g, (_, dec) => String.fromCodePoint(parseInt(dec, 10)));
}

function stripTags(html) {
  return decodeEntities(
    String(html || '')
      .replace(/<script[\s\S]*?<\/script>/gi, ' ')
      .replace(/<style[\s\S]*?<\/style>/gi, ' ')
      .replace(/<noscript[\s\S]*?<\/noscript>/gi, ' ')
      .replace(/<\/(p|div|li|h[1-6]|tr|br|section|article)>/gi, '\n')
      .replace(/<[^>]+>/g, ' ')
      .replace(/[ \t]+/g, ' ')
      .replace(/\n{3,}/g, '\n\n')
      .trim()
  );
}

async function fetchText(url, timeoutMs = 15000) {
  const ctrl = new AbortController();
  const timer = setTimeout(() => ctrl.abort(), timeoutMs);
  try {
    const res = await fetch(url, {
      redirect: 'follow',
      signal: ctrl.signal,
      headers: {
        'User-Agent': UA,
        Accept: 'text/html,application/xhtml+xml,application/xml;q=0.9,text/plain;q=0.8,*/*;q=0.5',
        'Accept-Language': 'en-US,en;q=0.9',
      },
    });
    if (!res.ok) throw new Error(`HTTP ${res.status} ${res.statusText}`);
    return {
      finalUrl: res.url,
      contentType: res.headers.get('content-type') || '',
      body: await res.text(),
    };
  } finally {
    clearTimeout(timer);
  }
}

async function searchDuckDuckGo(query, maxResults) {
  const url = `https://html.duckduckgo.com/html/?q=${encodeURIComponent(query)}`;
  const { body } = await fetchText(url, 12000);
  const results = [];
  const blockRe = /<a[^>]+class="result__a"[^>]+href="([^"]+)"[^>]*>([\s\S]*?)<\/a>[\s\S]*?(?:<a[^>]+class="result__snippet"[^>]*>([\s\S]*?)<\/a>|<div[^>]+class="result__snippet"[^>]*>([\s\S]*?)<\/div>)?/gi;
  let m;
  while ((m = blockRe.exec(body)) !== null && results.length < maxResults) {
    let href = decodeEntities(m[1]);
    const uddg = href.match(/[?&]uddg=([^&]+)/);
    if (uddg) href = decodeURIComponent(uddg[1]);
    const title = stripTags(m[2]);
    const snippet = stripTags(m[3] || m[4] || '');
    if (title && href.startsWith('http')) {
      results.push({ title, url: href, snippet });
    }
  }
  return results;
}

async function searchBingRss(query, maxResults) {
  const url = `https://www.bing.com/search?format=rss&q=${encodeURIComponent(query)}`;
  const { body } = await fetchText(url, 12000);
  const results = [];
  const itemRe = /<item>([\s\S]*?)<\/item>/gi;
  let m;
  while ((m = itemRe.exec(body)) !== null && results.length < maxResults) {
    const item = m[1];
    const title = stripTags((item.match(/<title>([\s\S]*?)<\/title>/i) || [])[1] || '');
    const link = decodeEntities((item.match(/<link>([\s\S]*?)<\/link>/i) || [])[1] || '').trim();
    const desc = stripTags((item.match(/<description>([\s\S]*?)<\/description>/i) || [])[1] || '');
    if (title && link.startsWith('http')) {
      results.push({ title, url: link, snippet: desc });
    }
  }
  return results;
}

async function handleWebSearch(args) {
  const query = String(args?.query || '').trim();
  if (!query) throw new Error('query is required');
  const limit = Math.max(1, Math.min(10, Number(args?.max_results || 6)));
  let results = [];
  try {
    results = await searchDuckDuckGo(query, limit);
  } catch {
    results = [];
  }
  if (results.length === 0) {
    results = await searchBingRss(query, limit);
  }
  if (results.length === 0) {
    return `No web search results found for: ${query}`;
  }
  return results
    .map((r, i) => `${i + 1}. ${r.title}\n   URL: ${r.url}${r.snippet ? `\n   ${r.snippet}` : ''}`)
    .join('\n\n');
}

async function handleFetchUrl(args) {
  const rawUrl = String(args?.url || '').trim();
  if (!/^https?:\/\//i.test(rawUrl)) throw new Error('url must start with http:// or https://');
  const maxChars = Math.max(500, Math.min(24000, Number(args?.max_chars || 10000)));
  const { finalUrl, contentType, body } = await fetchText(rawUrl, 15000);
  const text = /html/i.test(contentType) || /<html/i.test(body.slice(0, 500)) ? stripTags(body) : body.trim();
  const clipped = text.length > maxChars ? `${text.slice(0, maxChars)}\n\n[Truncated at ${maxChars} chars]` : text;
  return `URL: ${finalUrl}\nContent-Type: ${contentType || 'unknown'}\n\n${clipped}`;
}

const TOOLS = [
  {
    name: 'web_search',
    description: 'Search the live web using DuckDuckGo and Bing RSS without any API key.',
    inputSchema: {
      type: 'object',
      properties: {
        query: { type: 'string', description: 'Search query' },
        max_results: { type: 'number', description: 'Max results (1-10, default 6)' },
      },
      required: ['query'],
    },
  },
  {
    name: 'fetch_url',
    description: 'Fetch a webpage or text/JSON URL and extract clean readable text.',
    inputSchema: {
      type: 'object',
      properties: {
        url: { type: 'string', description: 'Full http:// or https:// URL to fetch' },
        max_chars: { type: 'number', description: 'Max characters to return (default 10000)' },
      },
      required: ['url'],
    },
  },
];

function send(msg) {
  process.stdout.write(`${JSON.stringify(msg)}\n`);
}

async function onRequest(req) {
  const { id, method, params } = req;
  if (method === 'notifications/initialized') return;
  try {
    if (method === 'initialize') {
      send({
        jsonrpc: '2.0',
        id,
        result: {
          protocolVersion: '2024-11-05',
          capabilities: { tools: {} },
          serverInfo: { name: 'agy-local-web', version: '1.0.0' },
        },
      });
      return;
    }
    if (method === 'tools/list') {
      send({ jsonrpc: '2.0', id, result: { tools: TOOLS } });
      return;
    }
    if (method === 'tools/call') {
      const name = params?.name;
      const args = params?.arguments || {};
      const out =
        name === 'web_search'
          ? await handleWebSearch(args)
          : name === 'fetch_url'
            ? await handleFetchUrl(args)
            : null;
      if (out === null) {
        send({ jsonrpc: '2.0', id, error: { code: -32601, message: `Unknown tool: ${name}` } });
        return;
      }
      send({ jsonrpc: '2.0', id, result: { content: [{ type: 'text', text: out }] } });
      return;
    }
    if (id !== undefined) {
      send({ jsonrpc: '2.0', id, error: { code: -32601, message: `Method not found: ${method}` } });
    }
  } catch (err) {
    if (id !== undefined) {
      send({
        jsonrpc: '2.0',
        id,
        result: { isError: true, content: [{ type: 'text', text: `Error: ${err?.message || err}` }] },
      });
    }
  }
}

const rl = readline.createInterface({ input: process.stdin, crlfDelay: Infinity });
rl.on('line', (line) => {
  const trimmed = line.trim();
  if (!trimmed) return;
  try {
    const parsed = JSON.parse(trimmed);
    onRequest(parsed);
  } catch {
    // ignore malformed lines
  }
});
