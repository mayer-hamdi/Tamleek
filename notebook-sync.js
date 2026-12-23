/* Notebook sync client — unified Meyer app, phase 2 prototype.
   Talks to the existing notebook API on https://meyer-app.pages.dev
   (endpoints reverse-engineered from the 23 Dec 2026 backup; see NOTEBOOK-API.md).
   No token is embedded: the user pairs once with the 6-character one-time code
   shown on an already-paired device, and the returned device token is kept in
   localStorage under the same key the original notebook uses ('meyer.nb.device'),
   so on the same origin both apps share the pairing. */
(function (global) {
  'use strict';

  var BASE = 'https://meyer-app.pages.dev';
  var DEV_KEY = 'meyer.nb.device';   // { id, token } — same key as apps/tasks + nb-tick.js
  var QUEUE_KEY = 'meyer.nb.queue';  // offline ticks, same key/shape as nb-tick.js

  function dev() {
    try { return JSON.parse(localStorage.getItem(DEV_KEY) || 'null'); } catch (e) { return null; }
  }
  function setDev(d) {
    try {
      if (d) localStorage.setItem(DEV_KEY, JSON.stringify(d));
      else localStorage.removeItem(DEV_KEY);
    } catch (e) { /* storage full/blocked: pairing just won't persist */ }
  }
  function queue() {
    try { return JSON.parse(localStorage.getItem(QUEUE_KEY) || '[]'); } catch (e) { return []; }
  }
  function setQueue(q) {
    try { localStorage.setItem(QUEUE_KEY, JSON.stringify(q.slice(-200))); } catch (e) {}
  }

  /* Cairo calendar date, YYYY-MM-DD — the API's day boundary. */
  function todayIso() {
    var o = {};
    new Intl.DateTimeFormat('en-CA', { timeZone: 'Africa/Cairo', year: 'numeric', month: '2-digit', day: '2-digit' })
      .formatToParts(new Date()).forEach(function (p) { o[p.type] = p.value; });
    return o.year + '-' + o.month + '-' + o.day;
  }

  function call(path, body, auth) {
    var d = dev();
    if (auth !== false && (!d || !d.token)) return Promise.reject(new Error('not paired'));
    var headers = { 'content-type': 'application/json' };
    if (auth !== false) headers['x-notebook-token'] = d.token;
    var opt = body !== undefined
      ? { method: 'POST', headers: headers, body: JSON.stringify(body) }
      : { headers: headers, cache: 'no-store' };
    return fetch(BASE + '/api/notebook/' + path, opt).then(function (r) {
      return r.json().catch(function () { return {}; }).then(function (j) {
        if (!r.ok) {
          var err = new Error((j && j.error) || ('http ' + r.status));
          err.status = r.status;
          throw err;
        }
        return j;
      });
    });
  }

  /* Pair this device: user types the one-time code shown on a paired device
     (Notebook → Devices → «ضيف جهاز»). Codes are 6 characters, single use,
     ~10 minutes validity. Returns { id } once the token is stored. */
  function pairWithCode(code, deviceName) {
    var c = String(code || '').trim().toUpperCase();
    if (!/^[0-9A-Z]{6}$/.test(c)) {
      return Promise.reject(new Error('اكتب كود الربط المكوّن من 6 خانات زي ما هو ظاهر على الجهاز المربوط.'));
    }
    return call('bootstrap', { code: c, name: deviceName || 'الموبايل' }, false)
      .then(function (j) {
        if (!j.device_token) throw new Error('الرد من السيرفر ناقص، جرّب كود جديد.');
        setDev({ id: j.device_id, token: j.device_token });
        return { id: j.device_id };
      });
  }

  /* Ask the server for a fresh pairing code to type on another device.
     Requires this device to already be paired. -> { code, expires_at } */
  function requestPairCode() { return call('pair', {}); }

  function isPaired() { var d = dev(); return !!(d && d.token); }
  function unpair() { setDev(null); }  // local only; use revokeDevice() to kill it server-side

  /* Today's rows (or a given YYYY-MM-DD): { date, plan_day, counts:{done,total},
     rows:[{ id, title, section, source, counter:{got,total}|null, done, ticked_at }] } */
  function fetchToday(date) {
    return call('today' + (date ? '?date=' + encodeURIComponent(date) : ''));
  }

  /* Whole notebook document (ideas/year/quarter/month/week/goal items). */
  function fetchItems() { return call('items'); }

  function listDevices() { return call('devices'); }
  function revokeDevice(deviceId) { return call('revoke', { device_id: deviceId }); }

  /* Tick / untick one row id (e.g. 'item:<id>', 'khalwa:<key>:<date>').
     Offline or on failure the tick is queued and drained via /push, exactly
     like the original nb-tick.js. Resolves { queued: true|false }. */
  function tick(id, done, date) {
    var rec = { date: date || todayIso(), id: id, done: !!done, ts: Date.now() };
    if (!isPaired() || !navigator.onLine) {
      setQueue(queue().concat([rec]));
      return Promise.resolve({ queued: true });
    }
    return call('tick', rec)
      .then(function () { drainQueue(); return { queued: false }; })
      .catch(function () { setQueue(queue().concat([rec])); return { queued: true }; });
  }

  function drainQueue() {
    var q = queue();
    if (!q.length || !isPaired() || !navigator.onLine) return Promise.resolve();
    var first = q[0];
    var same = q.filter(function (t) { return t.date === first.date; });
    return call('push', { date: first.date, ticks: same }).then(function () {
      setQueue(queue().filter(function (t) { return t.date !== first.date; }));
      if (queue().length) return drainQueue();
    }).catch(function () { /* stay queued; next online/drain retries */ });
  }

  global.addEventListener('online', drainQueue);

  global.NotebookSync = {
    pairWithCode: pairWithCode,
    requestPairCode: requestPairCode,
    isPaired: isPaired,
    unpair: unpair,
    fetchToday: fetchToday,
    fetchItems: fetchItems,
    listDevices: listDevices,
    revokeDevice: revokeDevice,
    tick: tick,
    drainQueue: drainQueue,
    todayIso: todayIso
  };
})(window);
