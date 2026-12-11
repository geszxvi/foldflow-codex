'use strict';
/*
 * Fold Flow — сервер ИИ-генерации (Google Cloud Run).
 *
 *  GET  /v1/status?uid=…            → { region_ok, credits, packs }
 *  POST /v1/generate                → картинка (image/jpeg|png), заголовок X-Credits = остаток
 *       { uid, prompt, aspect?, size? }
 *  POST /v1/purchase                → { credits }  — проверка покупки Google Play и начисление
 *       { uid, productId, purchaseToken }
 *  POST /v1/admin/grant             → { credits }  — ручное начисление (заголовок X-Admin-Key)
 *  POST /v1/admin/balance           → { balance } — сверка: остаток кредита AI Studio сейчас { eur }
 *  POST /v1/admin/owner             → { owner }    — режим владельца: без списаний, видит траты месяца
 *       { uid, credits }
 *
 * Настройки — переменные окружения (см. README.md). Ключи в коде не хранятся.
 */

const http = require('http');
const crypto = require('crypto');

// ---------------------------------------------------------------- настройки

const env = (k, d) => (process.env[k] === undefined || process.env[k] === '' ? d : process.env[k]);

const CFG = {
  port: Number(env('PORT', 8080)),
  geminiKey: env('GEMINI_API_KEY', ''),
  model: env('MODEL', 'gemini-nano-banana-2.1'),
  apiRevision: env('API_REVISION', '2026-05-20'),
  pkg: env('PACKAGE_NAME', 'com.george.w27wall'),
  adminKey: env('ADMIN_KEY', ''),
  // Страны, где Gemini API недоступен (по официальному списку регионов Google).
  deny: env('DENY_COUNTRIES', 'RU,BY,CN,HK,MO,IR,KP,CU,AF,MM').split(',').map(s => s.trim().toUpperCase()).filter(Boolean),
  // Дневной потолок генераций на всё приложение (защита от неожиданного счёта).
  dailyCap: Number(env('DAILY_CAP_IMAGES', 125)),
  // Пакеты: id товара в Google Play → сколько генераций он даёт.
  packs: JSON.parse(env('PACKS', '{"gen10":10,"gen30":30,"gen75":75}')),
  minGapMs: Number(env('MIN_GAP_MS', 3000)),
  store: env('STORE', 'firestore'),
  // Цены Google в евро за 1 млн токенов — из отчёта Billing → Reports (SKU Nano Banana 2.1, декабрь 2026):
  // картинка 8 960 ток. = €0.24, «размышления» (текст) 9 905 ток. = €0.07, ввод почти бесплатный.
  eurImageM: Number(env('EUR_IMAGE_PER_M', 26.786)),
  eurTextM: Number(env('EUR_TEXT_PER_M', 7.07)),
  eurInM: Number(env('EUR_INPUT_PER_M', 0.45)),
  // Месячный лимит трат, выставленный в AI Studio (только для показа владельцу).
  capEur: Number(env('CAP_EUR', 5)),
};

/** Сколько токенов ушло (из ответа Google). Если Google не прислал — типичные значения из отчёта. */
function usageOf(j) {
  const u = { img: 0, txt: 0, inp: 0, exact: false };
  const m = j && (j.usageMetadata || j.usage_metadata);
  if (m) {
    const det = m.candidatesTokensDetails || m.candidates_tokens_details || [];
    for (const d of det) if (/IMAGE/i.test(d.modality || '')) u.img += d.tokenCount || d.token_count || 0;
    const cand = m.candidatesTokenCount || m.candidates_token_count || 0;
    u.txt = Math.max(0, cand - u.img) + (m.thoughtsTokenCount || m.thoughts_token_count || 0);
    u.inp = m.promptTokenCount || m.prompt_token_count || 0;
    u.exact = u.img > 0;
  } else if (j && j.usage) {
    // Interactions API: разбор по названиям полей
    const x = j.usage;
    const byMod = x.output_tokens_by_modality || x.outputTokensByModality || [];
    for (const d of byMod) if (/image/i.test(d.modality || '')) u.img += d.tokens || d.token_count || 0;
    const out = x.total_output_tokens || x.output_tokens || x.outputTokens || 0;
    u.txt = Math.max(0, out - u.img) + (x.total_thought_tokens || x.thought_tokens || x.reasoning_tokens || 0);
    u.inp = x.total_input_tokens || x.input_tokens || x.inputTokens || 0;
    u.exact = u.img > 0;
  }
  if (!u.exact) { u.img = 1120; u.txt = u.txt || 1240; u.inp = u.inp || 60; }
  return u;
}

function costEur(u) {
  return (u.img * CFG.eurImageM + u.txt * CFG.eurTextM + u.inp * CFG.eurInM) / 1e6;
}

const ASPECTS = new Set(['1:1', '2:3', '3:2', '3:4', '4:3', '4:5', '5:4', '9:16', '16:9', '21:9', '1:4', '4:1']);
const SIZES = new Set(['1K', '2K']);

// ---------------------------------------------------------------- хранилище

/** Firestore: users/{uid} {credits, spent}, purchases/{hash}, days/{YYYY-MM-DD} {images}. */
function firestoreStore() {
  const { Firestore, FieldValue } = require('@google-cloud/firestore');
  const db = new Firestore();
  const users = db.collection('users'), days = db.collection('days'), buys = db.collection('purchases'), months = db.collection('months');
  return {
    async credits(uid) {
      const s = await users.doc(uid).get();
      return s.exists ? (s.get('credits') || 0) : 0;
    },
    /** Списать 1 генерацию. Возвращает {ok, reason, credits}. */
    async owner(uid) {
      const s = await users.doc(uid).get();
      return s.exists && s.get('owner') === true;
    },
    async setOwner(uid, on) { await users.doc(uid).set({ owner: !!on }, { merge: true }); },
    /** Списать 1 генерацию. Владельцу — без списания (только общий дневной потолок). */
    async take(uid, day, cap) {
      return db.runTransaction(async t => {
        const u = await t.get(users.doc(uid)), d = await t.get(days.doc(day));
        const c = u.exists ? (u.get('credits') || 0) : 0, n = d.exists ? (d.get('images') || 0) : 0;
        const own = u.exists && u.get('owner') === true;
        if (!own && c < 1) return { ok: false, reason: 'no_credits', credits: c };
        if (n >= cap) return { ok: false, reason: 'daily_cap', credits: c };
        t.set(users.doc(uid), { credits: own ? c : c - 1, spent: FieldValue.increment(1), last: Date.now() }, { merge: true });
        t.set(days.doc(day), { images: n + 1 }, { merge: true });
        return { ok: true, credits: own ? c : c - 1, owner: own };
      });
    },
    /** Учесть стоимость одной картинки в счёте месяца. */
    async addSpend(month, eur, u) {
      await months.doc(month).set({
        images: FieldValue.increment(1), eur: FieldValue.increment(eur),
        imgTok: FieldValue.increment(u.img), txtTok: FieldValue.increment(u.txt), inTok: FieldValue.increment(u.inp),
        lastEur: eur, lastAt: Date.now(),
      }, { merge: true });
      // остаток на счёте Google: расходы после последней сверки
      await db.collection('meta').doc('balance').set({ since: FieldValue.increment(eur), sinceImages: FieldValue.increment(1) }, { merge: true });
    },
    async spend(month) {
      const s = await months.doc(month).get();
      return s.exists ? s.data() : { images: 0, eur: 0 };
    },
    /** Сверка с Google: остаток кредита в AI Studio на этот момент; расходы после него считаем сами. */
    async setBalance(eur) { await db.collection('meta').doc('balance').set({ eur, at: Date.now(), since: 0, sinceImages: 0 }); },
    async balance() { const s = await db.collection('meta').doc('balance').get(); return s.exists ? s.data() : null; },
    async refund(uid, day, own) {
      await users.doc(uid).set(own ? { spent: FieldValue.increment(-1) } : { credits: FieldValue.increment(1), spent: FieldValue.increment(-1) }, { merge: true });
      await days.doc(day).set({ images: FieldValue.increment(-1) }, { merge: true });
      return this.credits(uid);
    },
    async grant(uid, n) {
      await users.doc(uid).set({ credits: FieldValue.increment(n) }, { merge: true });
      return this.credits(uid);
    },
    /** Начислить по покупке один раз. false — эта покупка уже засчитана. */
    async grantPurchase(hash, uid, productId, n) {
      return db.runTransaction(async t => {
        const p = await t.get(buys.doc(hash));
        if (p.exists) return false;
        t.set(buys.doc(hash), { uid, productId, credits: n, at: Date.now() });
        t.set(users.doc(uid), { credits: FieldValue.increment(n) }, { merge: true });
        return true;
      });
    },
  };
}

/** Хранилище в памяти — для локальной проверки (STORE=memory). */
function memoryStore() {
  const users = new Map(), days = new Map(), buys = new Set(), owners = new Set(), months = new Map();
  return {
    async credits(uid) { return users.get(uid) || 0; },
    async owner(uid) { return owners.has(uid); },
    async setOwner(uid, on) { if (on) owners.add(uid); else owners.delete(uid); },
    async take(uid, day, cap) {
      const c = users.get(uid) || 0, n = days.get(day) || 0, own = owners.has(uid);
      if (!own && c < 1) return { ok: false, reason: 'no_credits', credits: c };
      if (n >= cap) return { ok: false, reason: 'daily_cap', credits: c };
      if (!own) users.set(uid, c - 1);
      days.set(day, n + 1);
      return { ok: true, credits: own ? c : c - 1, owner: own };
    },
    async addSpend(month, eur, u) {
      const m = months.get(month) || { images: 0, eur: 0, imgTok: 0, txtTok: 0, inTok: 0 };
      m.images++; m.eur += eur; m.imgTok += u.img; m.txtTok += u.txt; m.inTok += u.inp; m.lastEur = eur; m.lastAt = Date.now();
      months.set(month, m);
      if (this._bal) { this._bal.since += eur; this._bal.sinceImages++; }
    },
    async spend(month) { return months.get(month) || { images: 0, eur: 0 }; },
    async setBalance(eur) { this._bal = { eur, at: Date.now(), since: 0, sinceImages: 0 }; },
    async balance() { return this._bal || null; },
    async refund(uid, day, own) { if (!own) users.set(uid, (users.get(uid) || 0) + 1); days.set(day, (days.get(day) || 1) - 1); return users.get(uid) || 0; },
    async grant(uid, n) { users.set(uid, (users.get(uid) || 0) + n); return users.get(uid); },
    async grantPurchase(hash, uid, productId, n) {
      if (buys.has(hash)) return false;
      buys.add(hash); users.set(uid, (users.get(uid) || 0) + n); return true;
    },
  };
}

// ---------------------------------------------------------------- страна

let geoip = null;
function countryOf(ip) {
  if (!ip) return null;
  try {
    if (!geoip) geoip = require('geoip-lite');
    const g = geoip.lookup(ip);
    return g && g.country ? g.country.toUpperCase() : null;
  } catch (e) {
    console.error('geoip', e.message);
    return null;
  }
}

function clientIp(req) {
  const xf = req.headers['x-forwarded-for'];
  const ip = xf ? String(xf).split(',')[0].trim() : req.socket.remoteAddress;
  return ip ? ip.replace(/^::ffff:/, '') : null;
}

function regionOk(req) {
  const forced = req.headers['x-test-country'];             // только для локальной проверки
  const c = forced && CFG.store === 'memory' ? String(forced).toUpperCase() : countryOf(clientIp(req));
  return { ok: !c || !CFG.deny.includes(c), country: c };
}

// ---------------------------------------------------------------- Nano Banana

function editPrompt(user) {
  return 'Edit the attached photo: ' + user.trim() +
    '\n\nKeep the main subject and composition recognisable. Return one full-bleed phone wallpaper. ' +
    'No text, no letters, no logos, no watermark, no frame.';
}

function pairPrompt(user) {
  return 'The attached image is a phone wallpaper. Create its companion for a different screen shape: ' +
    'the same scene, subject, style, colour palette and lighting, recomposed to fit the new proportions naturally ' +
    '(not a crop, not stretched). Original description: ' + user.trim() +
    '\nNo text, no letters, no logos, no watermark, no frame.';
}

function wallpaperPrompt(user) {
  return user.trim() +
    '\n\nCreate this as a phone wallpaper: one cohesive full-bleed image, rich detail, ' +
    'balanced composition with the main subject away from the very edges. ' +
    'No text, no letters, no logos, no watermark, no frame, no UI elements.';
}

/** Найти картинку в ответе любого вида (Interactions API или generateContent). */
function findImage(o, depth = 0) {
  if (!o || typeof o !== 'object' || depth > 12) return null;
  if (o.type === 'image' && typeof o.data === 'string') return { data: o.data, mime: o.mime_type || o.mimeType || 'image/jpeg' };
  const inl = o.inlineData || o.inline_data;
  if (inl && typeof inl.data === 'string') return { data: inl.data, mime: inl.mimeType || inl.mime_type || 'image/png' };
  for (const v of Array.isArray(o) ? o : Object.values(o)) {
    const r = findImage(v, depth + 1);
    if (r) return r;
  }
  return null;
}

function blockedReason(j) {
  const s = JSON.stringify(j || {});
  return /SAFETY|PROHIBITED|BLOCK|IMAGE_SAFETY|RECITATION/i.test(s) ? 'blocked' : null;
}

/**
 * Запрос к Nano Banana. image — необязательная картинка (base64 JPEG): своё фото для «Изменить фото»
 * или первая половина пары, по которой рисуется вторая в том же стиле.
 */
async function callGemini(prompt, aspect, size, image) {
  const base = 'https://generativelanguage.googleapis.com/v1beta';
  const headers = { 'Content-Type': 'application/json', 'x-goog-api-key': CFG.geminiKey };
  const ctl = AbortSignal.timeout(150000);
  const gc = () => fetch(`${base}/models/${encodeURIComponent(CFG.model)}:generateContent`, {
    method: 'POST', signal: ctl, headers,
    body: JSON.stringify({
      contents: [{ parts: image ? [{ text: prompt }, { inline_data: { mime_type: 'image/jpeg', data: image } }] : [{ text: prompt }] }],
      generationConfig: { responseModalities: ['IMAGE'], imageConfig: { aspectRatio: aspect, imageSize: size } },
    }),
  });
  const ia = () => fetch(base + '/interactions', {
    method: 'POST', signal: ctl,
    headers: { ...headers, 'Api-Revision': CFG.apiRevision },
    body: JSON.stringify({
      model: CFG.model,
      input: image ? [{ type: 'text', text: prompt }, { type: 'image', data: image, mime_type: 'image/jpeg' }] : prompt,
      response_format: { type: 'image', mime_type: 'image/jpeg', aspect_ratio: aspect, image_size: size },
    }),
  });
  // С картинкой надёжнее generateContent, без неё — Interactions API; второй способ — запасной.
  const order = image ? [gc, ia] : [ia, gc];
  let r = await order[0]();
  if (r.status === 404 || r.status === 400) {
    const first = await r.text();
    r = await order[1]();
    if (!r.ok) console.error('first api failed:', first.slice(0, 400));
  }
  const text = await r.text();
  let j = null;
  try { j = JSON.parse(text); } catch (_) { }
  if (!r.ok) {
    const e = new Error('gemini ' + r.status + ': ' + text.slice(0, 400));
    e.reason = blockedReason(j) || (r.status === 429 ? 'busy' : 'gen_failed');
    throw e;
  }
  const img = findImage(j);
  if (!img) {
    const e = new Error('no image in response: ' + text.slice(0, 400));
    e.reason = blockedReason(j) || 'gen_failed';
    throw e;
  }
  return { buf: Buffer.from(img.data, 'base64'), mime: img.mime, usage: usageOf(j) };
}

// ---------------------------------------------------------------- Google Play

let auth = null;
async function playToken() {
  if (!auth) {
    const { GoogleAuth } = require('google-auth-library');
    auth = new GoogleAuth({ scopes: ['https://www.googleapis.com/auth/androidpublisher'] });
  }
  const client = await auth.getClient();
  const t = await client.getAccessToken();
  return t.token || t;
}

async function verifyPurchase(productId, token) {
  const url = `https://androidpublisher.googleapis.com/androidpublisher/v3/applications/${encodeURIComponent(CFG.pkg)}` +
    `/purchases/products/${encodeURIComponent(productId)}/tokens/${encodeURIComponent(token)}`;
  const at = await playToken();
  const r = await fetch(url, { headers: { Authorization: 'Bearer ' + at }, signal: AbortSignal.timeout(20000) });
  const j = await r.json().catch(() => ({}));
  if (!r.ok) throw Object.assign(new Error('play ' + r.status + ': ' + JSON.stringify(j).slice(0, 300)), { reason: 'bad_purchase' });
  return j;
}

async function consumePurchase(productId, token) {
  const url = `https://androidpublisher.googleapis.com/androidpublisher/v3/applications/${encodeURIComponent(CFG.pkg)}` +
    `/purchases/products/${encodeURIComponent(productId)}/tokens/${encodeURIComponent(token)}:consume`;
  const at = await playToken();
  const r = await fetch(url, { method: 'POST', headers: { Authorization: 'Bearer ' + at }, signal: AbortSignal.timeout(20000) });
  if (!r.ok) console.error('consume', r.status, (await r.text()).slice(0, 300));
}

// ---------------------------------------------------------------- HTTP

const UID_RE = /^[A-Za-z0-9_-]{16,64}$/;
const lastCall = new Map();

function send(res, code, obj, extra) {
  const body = JSON.stringify(obj);
  res.writeHead(code, { 'Content-Type': 'application/json; charset=utf-8', 'Cache-Control': 'no-store', ...(extra || {}) });
  res.end(body);
}

function readJson(req, limit = 16 * 1024) {
  return new Promise((resolve, reject) => {
    let size = 0; const parts = [];
    req.on('data', c => { size += c.length; if (size > limit) { reject(Object.assign(new Error('too big'), { code: 413 })); req.destroy(); } else parts.push(c); });
    req.on('end', () => { try { resolve(parts.length ? JSON.parse(Buffer.concat(parts).toString('utf8')) : {}); } catch (e) { reject(Object.assign(e, { code: 400 })); } });
    req.on('error', reject);
  });
}

const today = () => new Date().toISOString().slice(0, 10);
const round4 = x => Math.round(x * 10000) / 10000;

function safeEq(a, b) {
  const x = Buffer.from(String(a)), y = Buffer.from(String(b));
  return x.length === y.length && crypto.timingSafeEqual(x, y);
}

function makeHandler(store, gen = callGemini, play = { verify: verifyPurchase, consume: consumePurchase }) {
  return async (req, res) => {
    const url = new URL(req.url, 'http://x');
    try {
      if (req.method === 'GET' && url.pathname === '/') return send(res, 200, { ok: true });

      if (req.method === 'GET' && url.pathname === '/v1/status') {
        const uid = url.searchParams.get('uid') || '';
        const reg = regionOk(req);
        const credits = UID_RE.test(uid) ? await store.credits(uid) : 0;
        const own = UID_RE.test(uid) && await store.owner(uid);
        const out = { region_ok: reg.ok, credits, packs: CFG.packs };
        if (own) {
          const month = today().slice(0, 7), sp = await store.spend(month);
          out.owner = true;
          out.spend = { month, images: sp.images || 0, eur: round4(sp.eur || 0), last: round4(sp.lastEur || 0),
            cap: CFG.capEur, per_image: round4(costEur({ img: 1120, txt: 1240, inp: 60 })) };
          const bal = await store.balance();
          if (bal && typeof bal.eur === 'number')
            out.spend.balance = { eur: round4(bal.eur), at: bal.at || 0, since: round4(bal.since || 0), since_images: bal.sinceImages || 0 };
        }
        return send(res, 200, out);
      }

      if (req.method === 'POST' && url.pathname === '/v1/generate') {
        const b = await readJson(req, 12 * 1024 * 1024);
        const uid = String(b.uid || ''), prompt = String(b.prompt || '');
        const mode = ['edit', 'pair'].includes(b.mode) ? b.mode : 'text';
        const image = typeof b.image === 'string' && b.image.length > 100 ? b.image : null;
        if (mode !== 'text' && !image) return send(res, 400, { error: 'no_image' });
        const aspect = ASPECTS.has(b.aspect) ? b.aspect : '9:16', size = SIZES.has(b.size) ? b.size : '2K';
        if (!UID_RE.test(uid)) return send(res, 400, { error: 'bad_uid' });
        if (!prompt.trim() || prompt.length > 5000) return send(res, 400, { error: 'bad_prompt' });
        if (!regionOk(req).ok) return send(res, 451, { error: 'region' });
        const now = Date.now();
        if (now - (lastCall.get(uid) || 0) < CFG.minGapMs) return send(res, 429, { error: 'too_fast' });
        lastCall.set(uid, now);
        if (!CFG.geminiKey && gen === callGemini) return send(res, 503, { error: 'not_configured' });

        const day = today();
        const t = await store.take(uid, day, CFG.dailyCap);
        if (!t.ok) return send(res, t.reason === 'daily_cap' ? 503 : 402, { error: t.reason, credits: t.credits });
        try {
          const full = mode === 'edit' ? editPrompt(prompt) : mode === 'pair' ? pairPrompt(prompt) : wallpaperPrompt(prompt);
          const img = await gen(full, aspect, size, mode === 'text' ? null : image);
          const u = img.usage || usageOf(null), eur = costEur(u);
          try { await store.addSpend(today().slice(0, 7), eur, u); } catch (e) { console.error('spend', e.message); }
          console.log('generated', uid, 'tokens img/txt/in', u.img, u.txt, u.inp, u.exact ? 'exact' : 'typical', 'eur', eur.toFixed(4));
          res.writeHead(200, { 'Content-Type': img.mime, 'Content-Length': img.buf.length, 'X-Credits': String(t.credits),
            'X-Cost-Eur': eur.toFixed(4), 'X-Owner': t.owner ? '1' : '0', 'Cache-Control': 'no-store' });
          return res.end(img.buf);
        } catch (e) {
          console.error('generate', uid, e.message);
          const credits = await store.refund(uid, day, t.owner);
          return send(res, e.reason === 'blocked' ? 422 : 502, { error: e.reason || 'gen_failed', credits });
        }
      }

      if (req.method === 'POST' && url.pathname === '/v1/purchase') {
        const b = await readJson(req);
        const uid = String(b.uid || ''), productId = String(b.productId || ''), token = String(b.purchaseToken || '');
        if (!UID_RE.test(uid) || !token || token.length > 4096) return send(res, 400, { error: 'bad_request' });
        const n = CFG.packs[productId];
        if (!n) return send(res, 400, { error: 'unknown_product' });
        const p = await play.verify(productId, token);
        if (p.purchaseState !== 0 && p.purchaseState !== undefined) return send(res, 402, { error: 'not_paid' });
        if (p.obfuscatedExternalAccountId && p.obfuscatedExternalAccountId !== uid) return send(res, 403, { error: 'other_account' });
        const hash = crypto.createHash('sha256').update(token).digest('hex');
        const fresh = await store.grantPurchase(hash, uid, productId, n);
        if (fresh || p.consumptionState === 0) await play.consume(productId, token).catch(e => console.error(e.message));
        return send(res, 200, { credits: await store.credits(uid), added: fresh ? n : 0 });
      }

      if (req.method === 'POST' && url.pathname === '/v1/admin/grant') {
        if (!CFG.adminKey || !safeEq(req.headers['x-admin-key'] || '', CFG.adminKey)) return send(res, 403, { error: 'forbidden' });
        const b = await readJson(req);
        const uid = String(b.uid || ''), n = Math.trunc(Number(b.credits));
        if (!UID_RE.test(uid) || !Number.isFinite(n) || Math.abs(n) > 10000) return send(res, 400, { error: 'bad_request' });
        return send(res, 200, { credits: await store.grant(uid, n) });
      }

      if (req.method === 'POST' && url.pathname === '/v1/admin/balance') {
        if (!CFG.adminKey || !safeEq(req.headers['x-admin-key'] || '', CFG.adminKey)) return send(res, 403, { error: 'forbidden' });
        const b = await readJson(req);
        const eur = Number(b.eur);
        if (!Number.isFinite(eur) || eur < 0 || eur > 100000) return send(res, 400, { error: 'bad_request' });
        await store.setBalance(eur);
        return send(res, 200, { balance: eur });
      }

      if (req.method === 'POST' && url.pathname === '/v1/admin/owner') {
        if (!CFG.adminKey || !safeEq(req.headers['x-admin-key'] || '', CFG.adminKey)) return send(res, 403, { error: 'forbidden' });
        const b = await readJson(req);
        const uid = String(b.uid || '');
        if (!UID_RE.test(uid)) return send(res, 400, { error: 'bad_request' });
        await store.setOwner(uid, b.owner !== false);
        return send(res, 200, { owner: await store.owner(uid) });
      }

      return send(res, 404, { error: 'not_found' });
    } catch (e) {
      console.error('request', url.pathname, e.message);
      if (!res.headersSent) send(res, e.code === 413 || e.code === 400 ? e.code : (e.reason === 'bad_purchase' ? 402 : 500), { error: e.reason || 'server_error' });
    }
  };
}

if (require.main === module) {
  const store = CFG.store === 'memory' ? memoryStore() : firestoreStore();
  http.createServer(makeHandler(store)).listen(CFG.port, () => console.log('Fold Flow server on', CFG.port, 'model', CFG.model));
}

module.exports = { makeHandler, memoryStore, findImage, wallpaperPrompt, usageOf, costEur, CFG };
