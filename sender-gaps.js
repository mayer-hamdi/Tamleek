/* Meyer Life — sender gaps UI module (manual desk, type/section filters,
 * blocked list, images up to 5, Excel/CSV export-import, reply log).
 *
 * Hooks the EXISTING bridge (window.MeyerSender: state/tiers/query/report/
 * manual/markSent/...) and the new gaps bridge (window.MeyerSenderGaps,
 * SenderGaps.Bridge in SenderGaps.java). With no native gaps bridge (plain
 * browser preview) it degrades to localStorage + client-side filtering so
 * the UI still works; image attach + reply tracking need the native side.
 *
 * Invariants kept: a queue is built for the ONE tier selected in #stier
 * (native setQueue re-validates and drops other tiers / duplicates /
 * sent_before / blocked), and the daily cap in #scap is honoured by the
 * manual desk exactly like the batch sender. No lead data is baked in.
 *
 * Usage (coordinator): <div id="sender-gaps-root"></div> inside #sender,
 * then <script src="sender-gaps.js"></script> after the main inline script.
 * Auto-mounts on #sender-gaps-root; or call SenderGaps.mount(elOrId).
 */
(function () {
  'use strict';

  var MAX_IMAGES = 5;
  var root = null;
  var cache = { gaps: null, facets: null, facetsTier: null, manual: null,
                blocked: [], replies: [], importPreview: null, importKind: 'queue' };
  var localManual = { list: [], idx: 0, tier: '' };   // browser fallback only
  var localImages = [];                                 // browser fallback previews

  function $(id) { return document.getElementById(id); }
  function esc(x) {
    return String(x == null ? '' : x).replace(/[&<>"]/g, function (c) {
      return { '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;' }[c];
    });
  }
  function msg(t) {
    if (window.showMsg) window.showMsg(t);
    var el = $('sg-msg'); if (el) el.textContent = t;
  }
  function parseJson(s, fallback) {
    try { var v = typeof s === 'string' ? JSON.parse(s) : s; return v == null ? fallback : v; }
    catch (e) { return fallback; }
  }
  function gaps() { return window.MeyerSenderGaps || null; }
  function sender() { return window.MeyerSender || null; }
  function selectedTier() { var el = $('stier'); return el ? el.value : ''; }
  function selectedCap() { var el = $('scap'); return el ? (+el.value || 50) : 50; }
  function messageText() { var el = $('smsg'); return el ? el.value : ''; }
  function todayStr() {
    var d = new Date(Date.now() - 6 * 3600e3), p = function (n) { return (n < 10 ? '0' : '') + n; };
    return d.getFullYear() + '-' + p(d.getMonth() + 1) + '-' + p(d.getDate());
  }
  function normalizePhone(s) {
    var n = String(s == null ? '' : s).replace(/[^0-9]/g, '');
    if (n.indexOf('0020') === 0) n = n.slice(2);
    if (n.length === 11 && n.charAt(0) === '0') n = '20' + n.slice(1);
    return n;
  }
  function leadLine(l) {
    if (!l) return '—';
    var bits = [l.tier, l.section || l.area, l.type || l.project].filter(Boolean);
    return '<b>' + esc(l.name || '—') + '</b> · <span dir="ltr">' + esc(l.number) + '</span>' +
      (bits.length ? '<br><span class="sg-dim">' + esc(bits.join(' · ')) + '</span>' : '');
  }

  /* ================= CSV / TSV ================= */
  function toCsv(rows, headers) {
    var q = function (v) { return '"' + String(v == null ? '' : v).replace(/"/g, '""') + '"'; };
    var lines = [headers.map(function (h) { return q(h.label); }).join(',')];
    rows.forEach(function (r) {
      lines.push(headers.map(function (h) { return q(r[h.key]); }).join(','));
    });
    return '\ufeff' + lines.join('\n') + '\n';
  }
  function detectDelimiter(firstLine) {
    var counts = { '\t': 0, ';': 0, ',': 0 }, inQ = false;
    for (var i = 0; i < firstLine.length; i++) {
      var ch = firstLine.charAt(i);
      if (ch === '"') inQ = !inQ;
      else if (!inQ && counts.hasOwnProperty(ch)) counts[ch]++;
    }
    var best = ',', bestN = -1;
    Object.keys(counts).forEach(function (k) { if (counts[k] > bestN) { bestN = counts[k]; best = k; } });
    return best;
  }
  /* RFC-4180-ish delimited parser: quotes, escaped quotes, CRLF, BOM. */
  function parseDelimited(text) {
    var s = String(text || '').replace(/^\ufeff/, '');
    var firstLine = s.split(/\r?\n/)[0] || '';
    var delim = detectDelimiter(firstLine);
    var rows = [], row = [], field = '', inQ = false, i, ch;
    for (i = 0; i < s.length; i++) {
      ch = s.charAt(i);
      if (inQ) {
        if (ch === '"') {
          if (s.charAt(i + 1) === '"') { field += '"'; i++; }
          else inQ = false;
        } else field += ch;
      } else if (ch === '"') inQ = true;
      else if (ch === delim) { row.push(field); field = ''; }
      else if (ch === '\n' || ch === '\r') {
        if (ch === '\r' && s.charAt(i + 1) === '\n') i++;
        row.push(field); field = '';
        if (row.length > 1 || row[0].trim() !== '') rows.push(row);
        row = [];
      } else field += ch;
    }
    row.push(field);
    if (row.length > 1 || row[0].trim() !== '') rows.push(row);
    if (!rows.length) return { headers: [], rows: [] };
    var headers = rows[0].map(function (h) { return h.trim(); });
    var out = rows.slice(1).map(function (r) {
      var o = {};
      headers.forEach(function (h, idx) { o[h] = (r[idx] == null ? '' : String(r[idx]).trim()); });
      return o;
    }).filter(function (o) {
      return Object.keys(o).some(function (k) { return o[k] !== ''; });
    });
    return { headers: headers, rows: out };
  }

  /* Header aliases (Arabic + English) for queue/report import. */
  var ALIASES = {
    number: ['number', 'phone', 'mobile', 'whatsapp', 'الرقم', 'رقم', 'التليفون', 'تليفون', 'الموبايل', 'موبايل', 'الهاتف'],
    name: ['name', 'الاسم', 'اسم', 'اسم العميل', 'العميل'],
    tier: ['tier', 'grade', 'التير', 'تير', 'الدرجة', 'درجة'],
    area: ['area', 'المنطقة', 'منطقة', 'المناطق'],
    project: ['project', 'المشروع', 'مشروع', 'المشروعات'],
    type: ['type', 'النوع', 'نوع'],
    section: ['section', 'القسم', 'قسم', 'السكشن'],
    time: ['time', 'الوقت', 'وقت'],
    date: ['date', 'التاريخ', 'تاريخ'],
    status: ['status', 'الحالة', 'حالة'],
    note: ['note', 'notes', 'ملاحظة', 'ملاحظات'],
    source: ['source', 'مصدر الداتا', 'المصدر', 'مصدر'],
    wa: ['wa', 'whatsapp account', 'واتساب']
  };
  function normHeader(h) {
    return String(h || '').trim().toLowerCase().replace(/[\s_\-]+/g, ' ');
  }
  function mapRows(rows) {
    var lookup = {};
    Object.keys(ALIASES).forEach(function (field) {
      ALIASES[field].forEach(function (a) { lookup[normHeader(a)] = field; });
    });
    return rows.map(function (r) {
      var o = {};
      Object.keys(r).forEach(function (h) {
        var f = lookup[normHeader(h)];
        if (f && (o[f] == null || o[f] === '')) o[f] = String(r[h]).trim();
      });
      // headerless fallback: a lone phone-looking column
      if (!o.number) {
        Object.keys(r).forEach(function (h) {
          if (!o.number && normalizePhone(r[h]).length >= 10) o.number = r[h];
        });
      }
      o.number = normalizePhone(o.number);
      if (!o.area && o.section) o.area = o.section;
      if (!o.project && o.type) o.project = o.type;
      return o;
    });
  }

  /* ================= minimal XLSX writer (stored zip, inline strings) ================= */
  var CRC_TABLE = null;
  function crc32(bytes) {
    if (!CRC_TABLE) {
      CRC_TABLE = [];
      for (var n = 0; n < 256; n++) {
        var c = n;
        for (var k = 0; k < 8; k++) c = (c & 1) ? (0xEDB88320 ^ (c >>> 1)) : (c >>> 1);
        CRC_TABLE[n] = c >>> 0;
      }
    }
    var crc = 0xFFFFFFFF;
    for (var i = 0; i < bytes.length; i++)
      crc = CRC_TABLE[(crc ^ bytes[i]) & 0xFF] ^ (crc >>> 8);
    return (crc ^ 0xFFFFFFFF) >>> 0;
  }
  function utf8(s) { return new TextEncoder().encode(s); }
  function zipStore(entries) { // entries: [{name, data:Uint8Array}]
    var chunks = [], central = [], offset = 0;
    var u16 = function (v) { return [v & 0xFF, (v >>> 8) & 0xFF]; };
    var u32 = function (v) { return [v & 0xFF, (v >>> 8) & 0xFF, (v >>> 16) & 0xFF, (v >>> 24) & 0xFF]; };
    entries.forEach(function (e) {
      var nameBytes = utf8(e.name), crc = crc32(e.data), size = e.data.length;
      var local = [].concat(u32(0x04034b50), u16(20), u16(0x0800), u16(0), u16(0), u16(0),
        u32(crc), u32(size), u32(size), u16(nameBytes.length), u16(0));
      chunks.push(new Uint8Array(local), nameBytes, e.data);
      var cen = [].concat(u32(0x02014b50), u16(20), u16(20), u16(0x0800), u16(0), u16(0), u16(0),
        u32(crc), u32(size), u32(size), u16(nameBytes.length), u16(0), u16(0), u16(0), u16(0),
        u32(0), u32(offset));
      central.push(new Uint8Array(cen), nameBytes);
      offset += local.length + nameBytes.length + size;
    });
    var centralSize = central.reduce(function (a, c) { return a + c.length; }, 0);
    var end = new Uint8Array([].concat(u32(0x06054b50), u16(0), u16(0),
      u16(entries.length), u16(entries.length), u32(centralSize), u32(offset), u16(0)));
    var total = offset + centralSize + end.length;
    var out = new Uint8Array(total), pos = 0;
    chunks.concat(central, [end]).forEach(function (c) { out.set(c, pos); pos += c.length; });
    return out;
  }
  function xmlEsc(s) {
    return String(s == null ? '' : s).replace(/&/g, '&amp;').replace(/</g, '&lt;')
      .replace(/>/g, '&gt;').replace(/"/g, '&quot;');
  }
  function colRef(idx) { // 0 -> A
    var s = '', n = idx + 1;
    while (n > 0) { var m = (n - 1) % 26; s = String.fromCharCode(65 + m) + s; n = Math.floor((n - 1) / 26); }
    return s;
  }
  /* rows: array of objects; headers: [{key,label,width?}]. Phone stays text. */
  function buildXlsx(rows, headers, sheetName) {
    var sheetRows = [];
    var all = [headers.map(function (h) { return h.label; })].concat(
      rows.map(function (r) { return headers.map(function (h) { return r[h.key]; }); }));
    all.forEach(function (vals, ri) {
      var cells = vals.map(function (v, ci) {
        var ref = colRef(ci) + (ri + 1);
        if (v == null || v === '') return '<c r="' + ref + '"/>';
        if (typeof v === 'number' && isFinite(v))
          return '<c r="' + ref + '"><v>' + v + '</v></c>';
        return '<c r="' + ref + '" t="inlineStr"><is><t xml:space="preserve">' +
          xmlEsc(v) + '</t></is></c>';
      }).join('');
      sheetRows.push('<row r="' + (ri + 1) + '">' + cells + '</row>');
    });
    var cols = headers.map(function (h, i) {
      return '<col min="' + (i + 1) + '" max="' + (i + 1) + '" width="' +
        (h.width || 18) + '" customWidth="1"/>';
    }).join('');
    var sheet = '<?xml version="1.0" encoding="UTF-8" standalone="yes"?>' +
      '<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">' +
      '<sheetViews><sheetView workbookViewId="0" rightToLeft="1">' +
      '<pane ySplit="1" topLeftCell="A2" activePane="bottomLeft" state="frozen"/>' +
      '</sheetView></sheetViews><cols>' + cols + '</cols>' +
      '<sheetData>' + sheetRows.join('') + '</sheetData></worksheet>';
    var name = xmlEsc(sheetName || 'Sheet1').slice(0, 31) || 'Sheet1';
    return zipStore([
      { name: '[Content_Types].xml', data: utf8('<?xml version="1.0" encoding="UTF-8" standalone="yes"?>' +
        '<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">' +
        '<Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>' +
        '<Default Extension="xml" ContentType="application/xml"/>' +
        '<Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>' +
        '<Override PartName="/xl/worksheets/sheet1.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/></Types>') },
      { name: '_rels/.rels', data: utf8('<?xml version="1.0" encoding="UTF-8" standalone="yes"?>' +
        '<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">' +
        '<Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/></Relationships>') },
      { name: 'xl/workbook.xml', data: utf8('<?xml version="1.0" encoding="UTF-8" standalone="yes"?>' +
        '<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" ' +
        'xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">' +
        '<sheets><sheet name="' + name + '" sheetId="1" r:id="rId1"/></sheets></workbook>') },
      { name: 'xl/_rels/workbook.xml.rels', data: utf8('<?xml version="1.0" encoding="UTF-8" standalone="yes"?>' +
        '<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">' +
        '<Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet1.xml"/></Relationships>') },
      { name: 'xl/worksheets/sheet1.xml', data: utf8(sheet) }
    ]);
  }
  function bytesToBase64(bytes) {
    var s = '', CH = 0x8000;
    for (var i = 0; i < bytes.length; i += CH)
      s += String.fromCharCode.apply(null, bytes.subarray(i, i + CH));
    return btoa(s);
  }
  function base64ToBytes(b64) {
    var bin = atob(String(b64 || '').replace(/\s/g, ''));
    var out = new Uint8Array(bin.length);
    for (var i = 0; i < bin.length; i++) out[i] = bin.charCodeAt(i);
    return out;
  }

  /* ================= minimal XLSX reader (import) ================= */
  function unzipEntries(bytes) { // -> {name: {method, data:Uint8Array(compressed)}}
    var dv = new DataView(bytes.buffer, bytes.byteOffset, bytes.byteLength);
    var eocd = -1;
    for (var i = bytes.length - 22; i >= 0 && i > bytes.length - 66000; i--) {
      if (dv.getUint32(i, true) === 0x06054b50) { eocd = i; break; }
    }
    if (eocd < 0) throw new Error('مش ملف xlsx سليم');
    var count = dv.getUint16(eocd + 10, true);
    var pos = dv.getUint32(eocd + 16, true);
    var out = {};
    for (var n = 0; n < count; n++) {
      if (dv.getUint32(pos, true) !== 0x02014b50) break;
      var method = dv.getUint16(pos + 10, true);
      var compSize = dv.getUint32(pos + 20, true);
      var nameLen = dv.getUint16(pos + 28, true);
      var extraLen = dv.getUint16(pos + 30, true);
      var commentLen = dv.getUint16(pos + 32, true);
      var localOff = dv.getUint32(pos + 42, true);
      var name = new TextDecoder().decode(bytes.subarray(pos + 46, pos + 46 + nameLen));
      var lNameLen = dv.getUint16(localOff + 26, true);
      var lExtraLen = dv.getUint16(localOff + 28, true);
      var dataStart = localOff + 30 + lNameLen + lExtraLen;
      out[name] = { method: method, data: bytes.subarray(dataStart, dataStart + compSize) };
      pos += 46 + nameLen + extraLen + commentLen;
    }
    return out;
  }
  function inflateRaw(bytes) {
    if (typeof DecompressionStream === 'undefined')
      return Promise.reject(new Error('المتصفح ده مش بيدعم فك xlsx — صدّر CSV واستورده'));
    var stream = new Blob([bytes]).stream()
      .pipeThrough(new DecompressionStream('deflate-raw'));
    return new Response(stream).arrayBuffer().then(function (buf) {
      return new Uint8Array(buf);
    });
  }
  function entryText(entry) {
    if (!entry) return Promise.resolve('');
    var p = entry.method === 0 ? Promise.resolve(entry.data) : inflateRaw(entry.data);
    return p.then(function (b) { return new TextDecoder().decode(b); });
  }
  function parseXlsx(bytes) { // -> Promise<{headers, rows}> like parseDelimited
    var entries = unzipEntries(bytes);
    var sheetName = Object.keys(entries).filter(function (k) {
      return /^xl\/worksheets\/sheet\d+\.xml$/.test(k);
    }).sort()[0];
    if (!sheetName) return Promise.reject(new Error('مفيش شيت في الملف'));
    return Promise.all([
      entryText(entries['xl/sharedStrings.xml']),
      entryText(entries[sheetName])
    ]).then(function (texts) {
      var shared = [];
      if (texts[0]) {
        var sdoc = new DOMParser().parseFromString(texts[0], 'text/xml');
        var sis = sdoc.getElementsByTagName('si');
        for (var i = 0; i < sis.length; i++) shared.push(sis[i].textContent);
      }
      var doc = new DOMParser().parseFromString(texts[1], 'text/xml');
      var rowEls = doc.getElementsByTagName('row');
      var grid = [];
      for (var r = 0; r < rowEls.length; r++) {
        var cells = rowEls[r].getElementsByTagName('c'), vals = [];
        for (var ci = 0; ci < cells.length; ci++) {
          var cell = cells[ci];
          var ref = (cell.getAttribute('r') || '').replace(/[0-9]/g, '');
          var idx = 0;
          for (var k = 0; k < ref.length; k++) idx = idx * 26 + (ref.charCodeAt(k) - 64);
          idx = Math.max(0, idx - 1);
          while (vals.length <= idx) vals.push('');
          var t = cell.getAttribute('t'), v = '';
          var vEl = cell.getElementsByTagName('v')[0];
          var isEl = cell.getElementsByTagName('is')[0];
          if (vEl) v = vEl.textContent;
          else if (isEl) v = isEl.textContent;
          if (t === 's' && v !== '') v = shared[parseInt(v, 10)] || '';
          vals[idx] = String(v).trim();
        }
        if (vals.some(function (x) { return x !== ''; })) grid.push(vals);
      }
      if (!grid.length) return { headers: [], rows: [] };
      var headers = grid[0];
      var rows = grid.slice(1).map(function (vals) {
        var o = {};
        headers.forEach(function (h, idx) { o[h] = vals[idx] || ''; });
        return o;
      });
      return { headers: headers, rows: rows };
    });
  }

  /* ================= export / import ================= */
  var QUEUE_HEADERS = [
    { key: 'name', label: 'الاسم', width: 26 }, { key: 'number', label: 'الرقم', width: 18 },
    { key: 'tier', label: 'التير', width: 18 }, { key: 'area', label: 'المنطقة', width: 20 },
    { key: 'project', label: 'المشروع', width: 24 }
  ];
  var REPORT_HEADERS = [ // same columns/order as SenderEngine.reportCsv
    { key: 'time', label: 'الوقت', width: 12 }, { key: 'name', label: 'الاسم', width: 26 },
    { key: 'number', label: 'الرقم', width: 18 }, { key: 'tier', label: 'التير', width: 18 },
    { key: 'area', label: 'المنطقة', width: 20 }, { key: 'project', label: 'المشروع', width: 24 },
    { key: 'source', label: 'مصدر الداتا', width: 22 }, { key: 'status', label: 'الحالة', width: 14 },
    { key: 'wa', label: 'واتساب', width: 14 }, { key: 'note', label: 'ملاحظة', width: 24 }
  ];
  var REPLY_HEADERS = [
    { key: 'date', label: 'التاريخ', width: 12 }, { key: 'time', label: 'الوقت', width: 12 },
    { key: 'name', label: 'الاسم', width: 26 }, { key: 'number', label: 'الرقم', width: 18 },
    { key: 'tier', label: 'التير', width: 18 }, { key: 'text', label: 'الرد', width: 50 },
    { key: 'wa', label: 'واتساب', width: 14 }
  ];
  var XLSX_MIME = 'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet';

  function deliverFile(fileName, mime, textContent, xlsxBytes) {
    var g = gaps();
    if (g && xlsxBytes && g.shareBase64) { g.shareBase64(fileName, mime, bytesToBase64(xlsxBytes)); msg('بيجهّز ملف ' + fileName + '…'); return; }
    if (g && !xlsxBytes && g.shareText) { g.shareText(fileName, mime, textContent); msg('بيجهّز ملف ' + fileName + '…'); return; }
    var blob = xlsxBytes ? new Blob([xlsxBytes], { type: mime })
                         : new Blob([textContent], { type: mime + ';charset=utf-8' });
    var a = document.createElement('a');
    a.href = URL.createObjectURL(blob);
    a.download = fileName;
    document.body.appendChild(a); a.click(); a.remove();
    setTimeout(function () { URL.revokeObjectURL(a.href); }, 4000);
  }
  function exportRows(kind, format) {
    var rows, headers, base, sheet;
    if (kind === 'queue') {
      var q = gaps() && gaps().queueJson ? parseJson(gaps().queueJson(), {}) : {};
      rows = q.queue || [];
      headers = QUEUE_HEADERS; base = 'meyer-life-queue-' + todayStr(); sheet = 'الطابور';
      if (!rows.length) { msg('الطابور فاضي — جهّزه من التير الأول'); return; }
    } else if (kind === 'replies') {
      rows = cache.replies;
      headers = REPLY_HEADERS; base = 'meyer-life-replies-' + todayStr(); sheet = 'الردود';
      if (!rows.length) { msg('لسه مفيش ردود متسجلة'); return; }
    } else {
      rows = sender() && sender().report ? parseJson(sender().report('', ''), []) : [];
      headers = REPORT_HEADERS; base = 'meyer-life-report-' + todayStr(); sheet = 'التقرير';
      if (!rows.length) { msg('تقرير النهاردة فاضي'); return; }
    }
    if (format === 'xlsx')
      deliverFile(base + '.xlsx', XLSX_MIME, null, buildXlsx(rows, headers, sheet));
    else
      deliverFile(base + '.csv', 'text/csv', toCsv(rows, headers), null);
  }

  function previewImport(kind, parsed, fileName) {
    var tier = selectedTier();
    var mapped = mapRows(parsed.rows);
    var seen = {}, valid = [], dup = 0, bad = 0, otherTier = 0, noTier = 0;
    mapped.forEach(function (r) {
      if (r.number.length < 10) { bad++; return; }
      if (seen[r.number]) { dup++; return; }
      seen[r.number] = 1;
      if (kind === 'queue') {
        if (!r.tier) { r.tier = tier; noTier++; }
        else if (tier && r.tier !== tier) otherTier++;
      }
      valid.push(r);
    });
    cache.importKind = kind;
    cache.importPreview = { rows: valid, fileName: fileName || '' };
    var el = $('sg-import-preview');
    if (el) {
      el.style.display = 'block';
      el.innerHTML =
        '<b>' + esc(fileName || 'ملف') + '</b> — ' + (kind === 'queue' ? 'استيراد طابور' : 'استيراد تقرير') + '<br>' +
        'صفوف سليمة: ' + valid.length + ' · مكرر في الملف: ' + dup + ' · من غير رقم سليم: ' + bad +
        (kind === 'queue'
          ? '<br>من غير تير (هيتاخد التير المختار «' + esc(tier || '—') + '»): ' + noTier +
            ' · من تير تاني (هيتشالوا، الطابور من تير واحد بس): ' + otherTier +
            '<br><span class="sg-dim">اللي اتبعت قبل كده والمحظورين هيتشالوا تلقائياً وقت التأكيد.</span>'
          : '<br><span class="sg-dim">هيتدمج في تقرير النهاردة من غير تكرار (نفس الرقم والحالة والوقت).</span>') +
        '<div style="margin-top:8px"><button class="sg-btn" id="sg-import-confirm">أكّد الاستيراد</button>' +
        '<button class="sg-btn ghost" id="sg-import-cancel">إلغاء</button></div>';
      $('sg-import-confirm').addEventListener('click', confirmImport);
      $('sg-import-cancel').addEventListener('click', function () {
        cache.importPreview = null; el.style.display = 'none';
      });
    }
  }
  function confirmImport() {
    var p = cache.importPreview;
    if (!p) return;
    var g = gaps();
    if (cache.importKind === 'queue') {
      var tier = selectedTier();
      if (!tier) { msg('اختار التير الأول قبل استيراد الطابور'); return; }
      if (!g || !g.importQueue) { msg('استيراد الطابور بيشتغل من جوه تطبيق Meyer Life'); return; }
      var st = parseJson(g.importQueue(JSON.stringify(p.rows), tier), {});
      if (st.error) { msg(st.error); return; }
      if (st.queueTier && st.queueTier !== tier) {
        msg('غلطة: تير الطابور ' + st.queueTier + ' مش ' + tier + ' — ما اتستوردش'); return;
      }
      msg('اتستورد الطابور من ' + tier + ': ' + st.queue + ' رقم جاهز' +
          (st.skipped ? ' (اتشال ' + st.skipped + ' مكرر/متبعت/محظور/تير تاني)' : ''));
      if (window.refreshSender) window.refreshSender();
    } else {
      if (!g || !g.importReport) { msg('استيراد التقرير بيشتغل من جوه تطبيق Meyer Life'); return; }
      var r = parseJson(g.importReport(JSON.stringify(p.rows), ''), {});
      if (r.error) { msg(r.error); return; }
      msg('اتستورد التقرير: اتضاف ' + r.added + ' · اتشال ' + r.skipped + ' · الإجمالي ' + r.total);
      if (window.loadReport) window.loadReport();
    }
    cache.importPreview = null;
    var el = $('sg-import-preview'); if (el) el.style.display = 'none';
    refresh();
  }
  function handleImportPayload(kind, fileName, payloadKind, payload) {
    if (payloadKind === 'cancel') return;
    if (payloadKind === 'error') { msg(payload || 'مش قادر أفتح الملف'); return; }
    if (payloadKind === 'base64' || /\.xlsx$/i.test(fileName || '')) {
      var bytes = payloadKind === 'base64' ? base64ToBytes(payload) : payload;
      parseXlsx(bytes).then(function (parsed) {
        previewImport(kind, parsed, fileName);
      }).catch(function (e) { msg('غلطة قراءة xlsx: ' + e.message); });
    } else {
      previewImport(kind, parseDelimited(payload), fileName);
    }
  }
  function startImport(kind) {
    cache.importKind = kind;
    var g = gaps();
    if (g && g.pickImportFile) { g.pickImportFile(); return; }
    var input = $('sg-file');
    if (input) { input.value = ''; input.click(); }
  }
  /* Native picker callback (SenderGaps.activityResultJs). */
  window.onSenderImportFile = function (fileName, payloadKind, payload) {
    handleImportPayload(cache.importKind, fileName, payloadKind, payload);
  };
  /* Native image-picker callback. */
  window.onSenderImages = function (json) {
    var st = parseJson(json, {});
    if (st.error) msg(st.error);
    else msg(st.count ? 'اتجهزت ' + st.count + ' صورة للإرسال مع الرسالة' : 'مفيش صور متجهزة');
    refresh();
  };

  /* ================= data ops (native first, local fallback) ================= */
  function localList(key, fallback) {
    try { return JSON.parse(localStorage.getItem(key) || 'null') || fallback; }
    catch (e) { return fallback; }
  }
  function localSave(key, v) { try { localStorage.setItem(key, JSON.stringify(v)); } catch (e) {} }

  function loadFacets(force) {
    var tier = selectedTier();
    if (!force && cache.facets && cache.facetsTier === tier) return;
    cache.facetsTier = tier;
    var g = gaps();
    if (g && g.facets) {
      cache.facets = parseJson(g.facets(tier), { types: [], sections: [] });
    } else if (sender() && sender().query && tier) {
      var sample = parseJson(sender().query(tier, '', 500, 0), []);
      var tally = function (field) {
        var m = {};
        sample.forEach(function (l) { if (l[field]) m[l[field]] = (m[l[field]] || 0) + 1; });
        return Object.keys(m).map(function (k) { return { value: k, count: m[k] }; })
          .sort(function (a, b) { return b.count - a.count; });
      };
      cache.facets = { types: tally('project'), sections: tally('area'),
                       typeColumn: 'project', sectionColumn: 'area', sampled: true };
    } else {
      cache.facets = { types: [], sections: [] };
    }
    renderFacets();
  }
  function filterValues() {
    return {
      tier: selectedTier(),
      type: $('sg-type') ? $('sg-type').value : '',
      section: $('sg-section') ? $('sg-section').value : '',
      limit: $('sg-limit') ? (+$('sg-limit').value || 50) : 50
    };
  }
  function queueFiltered() {
    var f = filterValues();
    if (!f.tier) { msg('اختار التير الأول — الطابور لازم يكون من تير واحد'); return; }
    var g = gaps();
    if (!g || !g.queueFiltered) {
      msg('تجهيز الطابور بالفلاتر بيشتغل من جوه تطبيق Meyer Life (المكتب اليدوي شغال هنا)'); return;
    }
    var st = parseJson(g.queueFiltered(f.tier, f.type, f.section, f.limit), {});
    if (st.error) { msg(st.error); return; }
    if (st.queueTier && st.queueTier !== f.tier) {
      msg('غلطة: تير الطابور ' + st.queueTier + ' مش ' + f.tier + ' — ما اتجهزش'); return;
    }
    msg(st.queue ? 'الطابور جاهز من ' + f.tier + ': ' + st.queue + ' رقم لسه ما اتبعتش'
                 : 'مفيش أرقام جديدة بالفلاتر دي في ' + f.tier);
    if (window.refreshSender) window.refreshSender();
    refresh();
  }

  function manualLoad() {
    var f = filterValues();
    if (!f.tier) { msg('اختار التير الأول للمكتب اليدوي'); return; }
    var g = gaps();
    if (g && g.manualLoad) {
      var st = parseJson(g.manualLoad(f.tier, f.type, f.section, f.limit), {});
      if (st.error) { msg(st.error); return; }
      cache.manual = st;
      msg(st.queue ? 'المكتب اليدوي: ' + st.queue + ' رقم من ' + f.tier
                   : 'مفيش أرقام جديدة بالفلاتر دي في ' + f.tier);
    } else if (sender() && sender().query) {
      var blocked = {};
      cache.blocked.forEach(function (b) { blocked[b.number] = 1; });
      var rows = parseJson(sender().query(f.tier, '', 500, 0), []).filter(function (l) {
        return l.tier === f.tier && !blocked[normalizePhone(l.number)] &&
          (!f.type || l.project === f.type) && (!f.section || l.area === f.section);
      }).slice(0, f.limit);
      localManual = { list: rows, idx: 0, tier: f.tier };
      cache.manual = localManualState();
      msg('المكتب اليدوي: ' + rows.length + ' رقم من ' + f.tier);
    }
    renderManual();
  }
  function localManualState() {
    var st = sender() && sender().state ? parseJson(sender().state(), {}) : {};
    return { queue: localManual.list.length, idx: localManual.idx, tier: localManual.tier,
             remaining: Math.max(0, localManual.list.length - localManual.idx),
             current: localManual.list[localManual.idx] || null,
             next: localManual.list[localManual.idx + 1] || null,
             prev: localManual.list[localManual.idx - 1] || null,
             sentToday: st.sentToday || 0, cap: selectedCap(),
             images: localImages.length };
  }
  function manualAction(action) {
    var g = gaps();
    if (action === 'open') {
      if (g && g.manualOpen) { msg(g.manualOpen(messageText())); return; }
      var cur = cache.manual && cache.manual.current;
      if (!cur) { msg('المكتب اليدوي فاضي — حمّل قائمة الأول'); return; }
      if (sender() && sender().manual) sender().manual(cur.number, messageText());
      if (localImages.length)
        msg('فاتح الشات — إرفاق الصور تلقائياً بيشتغل من جوه التطبيق');
      return;
    }
    if (g && g.manualState) {
      var st = null;
      if (action === 'prev') st = parseJson(g.manualMove(-1), {});
      else if (action === 'next') st = parseJson(g.manualMove(1), {});
      else if (action === 'sent') st = parseJson(g.manualMarkSent(), {});
      else if (action === 'skip') st = parseJson(g.manualSkip(), {});
      else if (action === 'block') st = parseJson(g.manualBlock(), {});
      if (st) {
        if (st.error) msg(st.error);
        cache.manual = st;
      }
    } else {
      var lead = localManual.list[localManual.idx];
      if (action === 'prev') localManual.idx = Math.max(0, localManual.idx - 1);
      else if (action === 'next')
        localManual.idx = Math.min(localManual.list.length, localManual.idx + 1);
      else if (action === 'sent' && lead) {
        var s = sender() && sender().state ? parseJson(sender().state(), {}) : {};
        if ((s.sentToday || 0) >= selectedCap()) {
          msg('وصلت حد النهاردة: اتبعت ' + (s.sentToday || 0) + ' من ' + selectedCap() +
              ' — زوّد «حد النهاردة» الأول لو عايز تكمل');
          return;
        }
        if (sender() && sender().markSent) sender().markSent(lead.number);
        localManual.idx++;
      } else if (action === 'skip' && lead) localManual.idx++;
      else if (action === 'block' && lead) { blockNumber(lead.number, lead.name, 'اتحظر من المكتب اليدوي'); localManual.idx++; }
      cache.manual = localManualState();
    }
    renderManual();
    if (action === 'block') refresh();
  }

  function blockNumber(number, name, reason) {
    var n = normalizePhone(number);
    if (n.length < 10) { msg('اكتب رقم سليم للحظر'); return; }
    var g = gaps();
    if (g && g.block) cache.blocked = parseJson(g.block(n, name || '', reason || ''), []);
    else {
      cache.blocked = localList('mu_sg_blocked', []);
      if (!cache.blocked.some(function (b) { return b.number === n; }))
        cache.blocked.push({ number: n, name: name || '', reason: reason || '', ts: Date.now() });
      localSave('mu_sg_blocked', cache.blocked);
    }
    msg('اتحظر ' + n + ' — مش هيدخل أي طابور تاني');
    renderBlocked();
  }
  function unblockNumber(number) {
    var g = gaps();
    if (g && g.unblock) cache.blocked = parseJson(g.unblock(number), []);
    else {
      cache.blocked = localList('mu_sg_blocked', []).filter(function (b) {
        return b.number !== number;
      });
      localSave('mu_sg_blocked', cache.blocked);
    }
    renderBlocked();
  }

  /* ================= rendering ================= */
  var STYLE = '<style>' +
    '.sg-card{background:#111820;border:1px solid #1A2634;border-radius:16px;padding:12px;margin:9px 0;line-height:1.65;overflow-wrap:break-word}' +
    '.sg-card h2{margin:0 0 8px;font-size:19px;color:#8EB4F0}' +
    '.sg-dim{color:#9AAABB;font-size:13px;line-height:1.7}.sg-card p{margin:6px 0;line-height:1.75}' +
    '.sg-btn{background:#8EB4F0;color:#070B0E;border:0;border-radius:12px;padding:11px 16px;' +
    'font-family:inherit;font-weight:800;cursor:pointer;margin:6px 0 6px 8px}' +
    '.sg-btn.ghost{background:#111820;color:#8EB4F0;border:1px solid #8EB4F0}' +
    '.sg-btn:disabled{opacity:.45;cursor:default}' +
    '.sg-badge{line-height:1.65;vertical-align:middle;display:inline-block;background:#1F2A36;color:#8EB4F0;border-radius:999px;' +
    'padding:2px 10px;font-size:12px;font-weight:700;margin:2px 0}' +
    '.sg-row{display:flex;justify-content:space-between;gap:10px;padding:10px 0;' +
    'border-bottom:1px solid #1A2634;align-items:center}' +
    '.sg-row b{font-size:14px;min-width:0;overflow-wrap:break-word;line-height:1.6}.sg-row>*{min-width:0}.sg-card input[type=checkbox]{width:20px;height:20px;accent-color:#8EB4F0}' +
    '.sg-card input,.sg-card select,.sg-card textarea{width:100%;background:#070B0E;color:#F0F4F8;' +
    'border:1px solid #1A2634;border-radius:12px;padding:10px;font-family:inherit;font-size:15px;margin:5px 0}' +
    '.sg-grid{display:grid;grid-template-columns:1fr 1fr;gap:8px}.sg-grid>*{min-width:0}@media(max-width:380px){.sg-grid{grid-template-columns:1fr}}' +
    '.sg-thumbs{display:flex;gap:8px;flex-wrap:wrap;margin:8px 0}' +
    '.sg-thumbs img{width:64px;height:64px;object-fit:cover;border-radius:12px;border:1px solid #8EB4F0}' +
    '.sg-current{background:#070B0E;border:1px solid #8EB4F0;border-radius:14px;padding:14px;margin:10px 0}' +
    '#sg-msg{color:#8EB4F0;font-weight:700;min-height:20px;margin:6px 0}' +
    '</style>';

  function skeleton() {
    return STYLE +
    '<div id="sg-msg" role="status"></div>' +

    '<div class="sg-card"><h2>صور الإرسال (لحد 5)</h2>' +
    '<p class="sg-dim">الصور بتتبعت مع الرسالة المكتوبة فوق ككابشن، لكل ليد في الدفعة أو المكتب اليدوي. ' +
    'من غير صور الإرسال نص بس زي ما هو.</p>' +
    '<div id="sg-images"></div>' +
    '<button class="sg-btn" id="sg-pick-images">اختار صور</button>' +
    '<button class="sg-btn ghost" id="sg-clear-images">شيل الصور</button>' +
    '<input type="file" id="sg-image-file" accept="image/*" multiple style="display:none"></div>' +

    '<div class="sg-card"><h2>فلاتر التير</h2>' +
    '<p class="sg-dim">الفلاتر بتضيّق التير المختار فوق بس، عمرها ما تدخّل ليد من تير تاني. ' +
    '<span id="sg-facet-note"></span></p>' +
    '<div class="sg-grid"><div><label class="sg-dim" id="sg-type-label">النوع</label>' +
    '<select id="sg-type"><option value="">الكل</option></select></div>' +
    '<div><label class="sg-dim" id="sg-section-label">القسم</label>' +
    '<select id="sg-section"><option value="">الكل</option></select></div></div>' +
    '<label class="sg-dim">عدد الأرقام</label><input id="sg-limit" type="number" value="50">' +
    '<button class="sg-btn" id="sg-queue-filtered">جهّز الطابور بالفلاتر</button>' +
    '<button class="sg-btn ghost" id="sg-manual-load">حمّل المكتب اليدوي</button>' +
    '<button class="sg-btn ghost" id="sg-facets-refresh">⟳ حدّث الفلاتر</button></div>' +

    '<div class="sg-card"><h2>المكتب اليدوي</h2>' +
    '<p class="sg-dim">ليد ليد بإيدك: افتح الشات، ابعت، علّم اتبعت. التعليمة بتتحسب من حد النهاردة زي الدفعة بالظبط.</p>' +
    '<div id="sg-manual"></div>' +
    '<div><button class="sg-btn" id="sg-m-open">افتح واتساب</button>' +
    '<button class="sg-btn" id="sg-m-sent">اتبعت ✓</button>' +
    '<button class="sg-btn ghost" id="sg-m-skip">تخطي</button>' +
    '<button class="sg-btn ghost" id="sg-m-block">احظر</button></div>' +
    '<div><button class="sg-btn ghost" id="sg-m-prev">◀ اللي قبله</button>' +
    '<button class="sg-btn ghost" id="sg-m-next">اللي بعده ▶</button></div></div>' +

    '<div class="sg-card"><h2>المحظورين</h2>' +
    '<p class="sg-dim">المحظور ما بيدخلش أي طابور ولا مكتب يدوي، حتى لو اتستورد من ملف.</p>' +
    '<div class="sg-grid"><input id="sg-block-num" placeholder="رقم للحظر…">' +
    '<input id="sg-block-reason" placeholder="السبب (اختياري)"></div>' +
    '<button class="sg-btn" id="sg-block-add">احظر الرقم</button>' +
    '<button class="sg-btn ghost" id="sg-block-current">احظر ليد الدفعة الحالي</button>' +
    '<div id="sg-blocked"></div></div>' +

    '<div class="sg-card"><h2>Excel / CSV</h2>' +
    '<p class="sg-dim">تصدير واستيراد الطابور والتقرير. الاستيراد بيعدي على نفس حماية التير والتكرار والمحظورين.</p>' +
    '<div><button class="sg-btn ghost" id="sg-exp-queue-xlsx">الطابور XLSX</button>' +
    '<button class="sg-btn ghost" id="sg-exp-queue-csv">الطابور CSV</button>' +
    '<button class="sg-btn ghost" id="sg-exp-report-xlsx">التقرير XLSX</button>' +
    '<button class="sg-btn ghost" id="sg-exp-report-csv">التقرير CSV</button></div>' +
    '<div><button class="sg-btn" id="sg-imp-queue">استورد طابور</button>' +
    '<button class="sg-btn ghost" id="sg-imp-report">استورد تقرير</button></div>' +
    '<input type="file" id="sg-file" accept=".csv,.tsv,.txt,.xlsx" style="display:none">' +
    '<div id="sg-import-preview" class="sg-current" style="display:none"></div></div>' +

    '<div class="sg-card"><h2>الردود</h2>' +
    '<p class="sg-dim">بيتابع ردود الليدز من إشعارات واتساب ويربطها بالتقرير اليومي. ' +
    'المحادثات الشخصية ما بتتسجلش إلا لو فعّلت الاختيار اللي تحت.</p>' +
    '<div id="sg-reply-stat"></div>' +
    '<button class="sg-btn ghost" id="sg-notif-settings">فعّل متابعة الردود</button>' +
    '<label class="sg-dim" style="display:block;margin:8px 0">' +
    '<input type="checkbox" id="sg-track-all" style="width:auto"> سجّل كل ردود واتساب (حتى اللي مش ليدز)</label>' +
    '<input id="sg-reply-search" placeholder="دور في الردود بالاسم أو الرقم أو النص…">' +
    '<button class="sg-btn ghost" id="sg-exp-replies-xlsx">الردود XLSX</button>' +
    '<button class="sg-btn ghost" id="sg-exp-replies-csv">الردود CSV</button>' +
    '<button class="sg-btn ghost" id="sg-clear-replies">امسح سجل الردود</button>' +
    '<div id="sg-replies"></div></div>';
  }

  function renderImages() {
    var el = $('sg-images'); if (!el) return;
    var st = cache.gaps && cache.gaps.images;
    if (st) {
      el.innerHTML = '<span class="sg-badge">' +
        (st.count ? st.count + ' من ' + st.max + ' صورة متجهزة' : 'مفيش صور — نص بس') + '</span>' +
        (st.images && st.images.length
          ? '<div class="sg-dim">' + st.images.map(function (im) {
              return esc(im.name) + ' (' + Math.round(im.size / 1024) + 'KB)';
            }).join(' · ') + '</div>' : '');
    } else if (localImages.length) {
      el.innerHTML = '<span class="sg-badge">' + localImages.length + ' من ' + MAX_IMAGES +
        ' صورة (معاينة بس — الإرفاق من التطبيق)</span><div class="sg-thumbs">' +
        localImages.map(function (u) { return '<img src="' + u + '" alt="">'; }).join('') + '</div>';
    } else {
      el.innerHTML = '<span class="sg-badge">مفيش صور — نص بس</span>';
    }
  }
  function renderFacets() {
    var f = cache.facets; if (!f) return;
    var fill = function (id, items) {
      var el = $(id); if (!el) return;
      var prev = el.value;
      el.innerHTML = '<option value="">الكل</option>' + (items || []).map(function (x) {
        return '<option value="' + esc(x.value) + '">' + esc(x.value) +
          ' (' + x.count + ')</option>';
      }).join('');
      if ([].some.call(el.options, function (o) { return o.value === prev; })) el.value = prev;
    };
    fill('sg-type', f.types);
    fill('sg-section', f.sections);
    var tl = $('sg-type-label'), sl = $('sg-section-label'), note = $('sg-facet-note');
    if (tl) tl.textContent = f.typeColumn === 'project' ? 'المشروع (type)' : 'النوع (type)';
    if (sl) sl.textContent = f.sectionColumn === 'area' ? 'المنطقة (section)' : 'القسم (section)';
    if (note) note.textContent = f.sampled ? '(الأعداد من عينة أول 500)' : '';
  }
  function renderManual() {
    var el = $('sg-manual'); if (!el) return;
    var m = cache.manual;
    if (!m || !m.queue) {
      el.innerHTML = '<p class="sg-dim">لسه ما اتحمّلتش قائمة. اختار التير والفلاتر ودوس «حمّل المكتب اليدوي».</p>';
      return;
    }
    var pct = m.queue ? Math.round(m.idx * 100 / m.queue) : 0;
    el.innerHTML =
      '<span class="sg-badge">تير ' + esc(m.tier || '—') + ' · ' + m.idx + '/' + m.queue +
      ' (' + pct + '٪) · فاضل ' + m.remaining + '</span> ' +
      '<span class="sg-badge">النهاردة ' + m.sentToday + '/' + (m.cap || selectedCap()) + '</span>' +
      (m.images ? ' <span class="sg-badge">مع ' + m.images + ' صورة</span>' : '') +
      '<div class="sg-current">' + (m.current ? leadLine(m.current)
        : '<b>خلصت القائمة ✓</b>') + '</div>' +
      '<div class="sg-dim">اللي بعده: ' + (m.next ? esc(m.next.name || m.next.number) : '—') +
      ' · اللي قبله: ' + (m.prev ? esc(m.prev.name || m.prev.number) : '—') + '</div>';
  }
  function renderBlocked() {
    var el = $('sg-blocked'); if (!el) return;
    el.innerHTML = '<div class="sg-badge">محظور: ' + cache.blocked.length + '</div>' +
      (cache.blocked.map(function (b) {
        return '<div class="sg-row"><b>' + esc(b.name || '—') + '<br><span class="sg-dim">' +
          '<span dir="ltr">' + esc(b.number) + '</span>' +
          (b.tier ? ' · ' + esc(b.tier) : '') +
          (b.reason ? ' · ' + esc(b.reason) : '') + '</span></b>' +
          '<button class="sg-btn ghost" data-unblock="' + esc(b.number) + '">فك الحظر</button></div>';
      }).join('') || '<p class="sg-dim">مفيش محظورين.</p>');
    [].forEach.call(el.querySelectorAll('[data-unblock]'), function (btn) {
      btn.addEventListener('click', function () { unblockNumber(btn.getAttribute('data-unblock')); });
    });
  }
  function renderReplies() {
    var stat = $('sg-reply-stat'), el = $('sg-replies');
    var g = cache.gaps;
    if (stat) {
      stat.innerHTML = g
        ? '<span class="sg-badge">' + (g.notifListener ? 'متابعة الردود شغالة ✓' : 'متابعة الردود مش مفعلة') +
          '</span> <span class="sg-badge">ردود النهاردة: ' + g.repliesToday +
          ' · الإجمالي: ' + g.repliesTotal + '</span>'
        : '<span class="sg-badge">متابعة الردود بتشتغل من جوه التطبيق</span>';
      var btn = $('sg-notif-settings');
      if (btn) btn.style.display = g && g.notifListener ? 'none' : '';
      var chk = $('sg-track-all');
      if (chk && g) chk.checked = !!g.replyTrackAll;
    }
    if (!el) return;
    el.innerHTML = cache.replies.map(function (r) {
      return '<div class="sg-row"><b>' + esc(r.name || r.chatTitle || '—') +
        (r.matched ? ' <span class="sg-badge">ليد ✓</span>' : '') +
        '<br><span class="sg-dim"><span dir="ltr">' + esc(r.number || '') + '</span>' +
        (r.tier ? ' · ' + esc(r.tier) : '') + ' · ' + esc(r.date) + ' ' + esc(r.time) +
        ' · ' + esc(r.wa) + '</span><br>' + esc(r.text) + '</b>' +
        (r.number ? '<button class="sg-btn ghost" data-reply-open="' + esc(r.number) +
          '" title="افتح واتساب">✆</button>' : '') + '</div>';
    }).join('') || '<p class="sg-dim">لسه مفيش ردود متسجلة.</p>';
    [].forEach.call(el.querySelectorAll('[data-reply-open]'), function (btn) {
      btn.addEventListener('click', function () {
        if (sender() && sender().manual) sender().manual(btn.getAttribute('data-reply-open'), '');
      });
    });
  }

  function refresh() {
    if (!root) return;
    var g = gaps();
    if (g && g.state) {
      cache.gaps = parseJson(g.state(), null);
      if (cache.gaps && cache.gaps.manual) cache.manual = cache.gaps.manual;
      cache.blocked = g.blockedList ? parseJson(g.blockedList(), []) : cache.blocked;
      var q = $('sg-reply-search') ? $('sg-reply-search').value : '';
      cache.replies = g.replies ? parseJson(g.replies(q, 200), []) : [];
    } else {
      cache.gaps = null;
      cache.blocked = localList('mu_sg_blocked', []);
      cache.replies = [];
      if (!cache.manual) cache.manual = localManualState();
    }
    loadFacets(false);
    renderImages(); renderManual(); renderBlocked(); renderReplies();
  }

  function bind() {
    var on = function (id, ev, fn) { var el = $(id); if (el) el.addEventListener(ev, fn); };
    on('sg-pick-images', 'click', function () {
      var g = gaps();
      if (g && g.pickImages) g.pickImages();
      else $('sg-image-file').click();
    });
    on('sg-image-file', 'change', function (e) {
      var files = [].slice.call(e.target.files || []);
      if (files.length > MAX_IMAGES) msg('الحد الأقصى ' + MAX_IMAGES + ' صور، الزيادة اتشالت');
      localImages.forEach(function (u) { URL.revokeObjectURL(u); });
      localImages = files.slice(0, MAX_IMAGES).map(function (f) { return URL.createObjectURL(f); });
      renderImages();
    });
    on('sg-clear-images', 'click', function () {
      var g = gaps();
      if (g && g.clearImages) { parseJson(g.clearImages(), {}); msg('اتشالت الصور، الإرسال نص بس'); }
      localImages.forEach(function (u) { URL.revokeObjectURL(u); });
      localImages = [];
      refresh();
    });
    on('sg-queue-filtered', 'click', queueFiltered);
    on('sg-manual-load', 'click', manualLoad);
    on('sg-facets-refresh', 'click', function () { loadFacets(true); msg('اتحدثت الفلاتر من التير المختار'); });
    on('sg-m-open', 'click', function () { manualAction('open'); });
    on('sg-m-sent', 'click', function () { manualAction('sent'); });
    on('sg-m-skip', 'click', function () { manualAction('skip'); });
    on('sg-m-block', 'click', function () { manualAction('block'); });
    on('sg-m-prev', 'click', function () { manualAction('prev'); });
    on('sg-m-next', 'click', function () { manualAction('next'); });
    on('sg-block-add', 'click', function () {
      blockNumber($('sg-block-num').value, '', $('sg-block-reason').value);
      $('sg-block-num').value = ''; $('sg-block-reason').value = '';
    });
    on('sg-block-current', 'click', function () {
      var g = gaps();
      if (!g || !g.blockCurrent) { msg('حظر ليد الدفعة الحالي بيشتغل من جوه التطبيق'); return; }
      var st = parseJson(g.blockCurrent(), {});
      if (st.error) { msg(st.error); return; }
      msg('اتحظر الليد الحالي ومش هيدخل أي طابور تاني');
      if (window.refreshSender) window.refreshSender();
      refresh();
    });
    on('sg-exp-queue-xlsx', 'click', function () { exportRows('queue', 'xlsx'); });
    on('sg-exp-queue-csv', 'click', function () { exportRows('queue', 'csv'); });
    on('sg-exp-report-xlsx', 'click', function () { exportRows('report', 'xlsx'); });
    on('sg-exp-report-csv', 'click', function () { exportRows('report', 'csv'); });
    on('sg-exp-replies-xlsx', 'click', function () { exportRows('replies', 'xlsx'); });
    on('sg-exp-replies-csv', 'click', function () { exportRows('replies', 'csv'); });
    on('sg-imp-queue', 'click', function () { startImport('queue'); });
    on('sg-imp-report', 'click', function () { startImport('report'); });
    on('sg-file', 'change', function (e) {
      var f = e.target.files && e.target.files[0];
      if (!f) return;
      if (/\.xlsx$/i.test(f.name)) {
        f.arrayBuffer().then(function (buf) {
          handleImportPayload(cache.importKind, f.name, 'bytes', new Uint8Array(buf));
        });
      } else {
        f.text().then(function (t) {
          handleImportPayload(cache.importKind, f.name, 'text', t);
        });
      }
    });
    on('sg-notif-settings', 'click', function () {
      var g = gaps();
      if (g && g.openNotificationSettings) g.openNotificationSettings();
      else msg('تفعيل متابعة الردود بيشتغل من جوه التطبيق');
    });
    on('sg-track-all', 'change', function (e) {
      var g = gaps();
      if (g && g.setReplyTrackAll) parseJson(g.setReplyTrackAll(!!e.target.checked), {});
      msg(e.target.checked ? 'هيتسجل كل ردود واتساب' : 'هيتسجل ردود الليدز بس');
      refresh();
    });
    on('sg-reply-search', 'input', function () { refresh(); });
    on('sg-clear-replies', 'click', function () {
      var btn = $('sg-clear-replies');
      if (btn && btn.dataset.arm !== '1') { btn.dataset.arm = '1'; btn.textContent = 'متأكد؟ دوس تاني للمسح';
        setTimeout(function(){ btn.dataset.arm=''; btn.textContent='امسح سجل الردود'; }, 4000); return; }
      var g = gaps();
      if (g && g.clearReplies) parseJson(g.clearReplies(), {});
      msg('اتمسح سجل الردود');
      refresh();
    });
    var tierEl = $('stier');
    if (tierEl) tierEl.addEventListener('change', function () { loadFacets(true); });
    document.addEventListener('visibilitychange', function () {
      if (!document.hidden) refresh();
    });
    window.addEventListener('focus', refresh);
  }

  function mount(elOrId) {
    root = typeof elOrId === 'string' ? $(elOrId) : elOrId;
    if (!root) return false;
    root.innerHTML = skeleton();
    bind();
    refresh();
    return true;
  }

  window.SenderGaps = {
    mount: mount,
    refresh: refresh,
    exportQueue: function (format) { exportRows('queue', format || 'xlsx'); },
    exportReport: function (format) { exportRows('report', format || 'xlsx'); },
    exportReplies: function (format) { exportRows('replies', format || 'xlsx'); },
    importQueueText: function (text, fileName) {
      handleImportPayload('queue', fileName || 'queue.csv', 'text', text);
    },
    importReportText: function (text, fileName) {
      handleImportPayload('report', fileName || 'report.csv', 'text', text);
    },
    _test: {
      crc32: crc32, zipStore: zipStore, buildXlsx: buildXlsx, parseXlsx: parseXlsx,
      parseDelimited: parseDelimited, mapRows: mapRows, toCsv: toCsv,
      normalizePhone: normalizePhone, bytesToBase64: bytesToBase64,
      base64ToBytes: base64ToBytes
    }
  };

  if (document.readyState === 'loading') {
    document.addEventListener('DOMContentLoaded', function () {
      if ($('sender-gaps-root')) mount('sender-gaps-root');
    });
  } else if ($('sender-gaps-root')) {
    mount('sender-gaps-root');
  }
})();
