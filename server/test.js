'use strict';
// Локальная проверка логики сервера без Google: node test.js
process.env.STORE = 'memory';
process.env.ADMIN_KEY = 'test-admin';
process.env.DAILY_CAP_IMAGES = '3';
process.env.MIN_GAP_MS = '0';
const http = require('http');
const assert = require('assert');
const { makeHandler, memoryStore, findImage } = require('./index');

const UID = 'test_device_000000001';
let genMode = 'ok';
const fakeGen = async () => {
  if (genMode === 'fail') throw Object.assign(new Error('boom'), { reason: 'gen_failed' });
  if (genMode === 'blocked') throw Object.assign(new Error('safety'), { reason: 'blocked' });
  return { buf: Buffer.from('JPEGDATA'), mime: 'image/jpeg' };
};
const fakePlay = {
  verify: async (pid, tok) => tok === 'bad' ? Promise.reject(Object.assign(new Error('x'), { reason: 'bad_purchase' }))
    : { purchaseState: tok === 'pending' ? 2 : 0, consumptionState: 0, obfuscatedExternalAccountId: tok === 'other' ? 'someone_else_00000000' : UID },
  consume: async () => { },
};

function req(port, method, path, body, headers = {}) {
  return new Promise((resolve, reject) => {
    const r = http.request({ port, method, path, headers: { 'Content-Type': 'application/json', ...headers } }, res => {
      const parts = []; res.on('data', c => parts.push(c));
      res.on('end', () => { const b = Buffer.concat(parts); let j = null; try { j = JSON.parse(b); } catch (_) { } resolve({ code: res.statusCode, headers: res.headers, body: b, json: j }); });
    });
    r.on('error', reject);
    if (body) r.write(JSON.stringify(body));
    r.end();
  });
}

(async () => {
  const srv = http.createServer(makeHandler(memoryStore(), fakeGen, fakePlay)).listen(0);
  const port = srv.address().port;
  const gen = (h = {}) => req(port, 'POST', '/v1/generate', { uid: UID, prompt: 'sunset over sea', aspect: '9:16' }, h);

  let r = await req(port, 'GET', '/v1/status?uid=' + UID);
  assert.deepStrictEqual([r.code, r.json.credits, r.json.region_ok], [200, 0, true]);

  r = await gen(); assert.strictEqual(r.code, 402, 'no credits');
  r = await gen({ 'x-test-country': 'RU' }); assert.deepStrictEqual([r.code, r.json.error], [451, 'region']);
  r = await req(port, 'GET', '/v1/status?uid=' + UID, null, { 'x-test-country': 'RU' }); assert.strictEqual(r.json.region_ok, false);

  r = await req(port, 'POST', '/v1/admin/grant', { uid: UID, credits: 5 }, { 'x-admin-key': 'nope' }); assert.strictEqual(r.code, 403);
  r = await req(port, 'POST', '/v1/admin/grant', { uid: UID, credits: 2 }, { 'x-admin-key': 'test-admin' }); assert.strictEqual(r.json.credits, 2);

  r = await gen(); assert.deepStrictEqual([r.code, r.headers['x-credits'], r.body.toString()], [200, '1', 'JPEGDATA']);
  genMode = 'fail'; r = await gen(); assert.deepStrictEqual([r.code, r.json.credits], [502, 1], 'refund on failure');
  genMode = 'blocked'; r = await gen(); assert.deepStrictEqual([r.code, r.json.error, r.json.credits], [422, 'blocked', 1]);
  genMode = 'ok';

  r = await req(port, 'POST', '/v1/purchase', { uid: UID, productId: 'gen10', purchaseToken: 'tok1' }); assert.deepStrictEqual([r.json.added, r.json.credits], [10, 11]);
  r = await req(port, 'POST', '/v1/purchase', { uid: UID, productId: 'gen10', purchaseToken: 'tok1' }); assert.deepStrictEqual([r.json.added, r.json.credits], [0, 11], 'no double credit');
  r = await req(port, 'POST', '/v1/purchase', { uid: UID, productId: 'gen10', purchaseToken: 'pending' }); assert.strictEqual(r.code, 402);
  r = await req(port, 'POST', '/v1/purchase', { uid: UID, productId: 'gen10', purchaseToken: 'other' }); assert.strictEqual(r.code, 403);
  r = await req(port, 'POST', '/v1/purchase', { uid: UID, productId: 'gen10', purchaseToken: 'bad' }); assert.strictEqual(r.code, 402);
  r = await req(port, 'POST', '/v1/purchase', { uid: UID, productId: 'hack', purchaseToken: 'tok2' }); assert.strictEqual(r.code, 400);

  // дневной потолок 3: уже 1 успешная; ещё 2 — и стоп
  r = await gen(); assert.strictEqual(r.code, 200);
  r = await gen(); assert.strictEqual(r.code, 200);
  r = await gen(); assert.deepStrictEqual([r.code, r.json.error], [503, 'daily_cap']);

  r = await req(port, 'POST', '/v1/generate', { uid: 'short', prompt: 'x' }); assert.strictEqual(r.code, 400);
  r = await req(port, 'POST', '/v1/generate', { uid: UID, prompt: 'x', mode: 'edit' }); assert.deepStrictEqual([r.code, r.json.error], [400, 'no_image']);

  // разбор ответа Google в обоих форматах
  assert.strictEqual(findImage({ steps: [{ type: 'model_output', content: [{ type: 'text', text: 'hi' }, { type: 'image', data: 'QUJD', mime_type: 'image/jpeg' }] }] }).data, 'QUJD');
  assert.strictEqual(findImage({ candidates: [{ content: { parts: [{ inlineData: { mimeType: 'image/png', data: 'WFla' } }] } }] }).data, 'WFla');

  srv.close();
  console.log('ALL OK');
})().catch(e => { console.error('FAIL', e); process.exit(1); });
