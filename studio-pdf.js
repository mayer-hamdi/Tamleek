/* Studio PDF — client-side text extraction + slide drafting (phase 2 prototype).
   The old studio sent the PDF (base64, ≤8 MB) to the server; this does it in
   the browser with Mozilla pdf.js, vendored locally so it works offline:
     vendor/pdf.min.js        313 KB  (gzip ~87 KB)
     vendor/pdf.worker.min.js 1.1 MB  (gzip ~285 KB)
   pdf.js 3.11.174, Apache-2.0 — see vendor/LICENSE-pdfjs.txt.
   Usage:
     <script src="vendor/pdf.min.js"></script>
     <script src="studio-pdf.js"></script>
     var r = await StudioPdf.extractText(file);        // { pages, text, pageTexts }
     var slides = StudioPdf.textToSlides(r.text, 5);   // [{ title, bullets:[…] }] editable
   If pdf.min.js is not loaded yet, extractText lazy-loads it from
   StudioPdf.vendorPath (default 'vendor/'). */
(function (global) {
  'use strict';

  var vendorPath = 'vendor/';
  var loading = null;

  function loadScript(src) {
    return new Promise(function (resolve, reject) {
      var s = document.createElement('script');
      s.src = src;
      s.onload = resolve;
      s.onerror = function () { reject(new Error('مش قادر أحمّل ' + src)); };
      document.head.appendChild(s);
    });
  }

  function ensurePdfJs() {
    if (global.pdfjsLib) {
      global.pdfjsLib.GlobalWorkerOptions.workerSrc = vendorPath + 'pdf.worker.min.js';
      return Promise.resolve(global.pdfjsLib);
    }
    if (!loading) {
      loading = loadScript(vendorPath + 'pdf.min.js').then(function () {
        if (!global.pdfjsLib) throw new Error('pdf.js اتحمّل بس مش ظاهر');
        global.pdfjsLib.GlobalWorkerOptions.workerSrc = vendorPath + 'pdf.worker.min.js';
        return global.pdfjsLib;
      });
    }
    return loading;
  }

  /* Arabic PDFs usually store glyphs in visual (left-to-right) order using
     presentation forms. Convert back to logical order: NFKC maps the forms
     to standard letters, then each Arabic run is un-reversed word by word
     (digit tokens keep their order). Lines without presentation forms are
     left untouched. */
  function fixArabicVisual(line) {
    if (!/[ﭐ-﷿ﹰ-﻿]/.test(line)) return line;
    line = line.normalize('NFKC');
    return line.replace(/[؀-ۿ]+(?:[ ]+[؀-ۿ]+)*/g, function (run) {
      return run.split(' ').reverse().map(function (w) {
        return /[؀-ۿ]/.test(w) && !/^[٠-٩0-9]+$/.test(w)
          ? w.split('').reverse().join('') : w;
      }).join(' ');
    });
  }

  /* Rebuild lines from positioned text items: group by rounded y, sort by x.
     Items are joined directly (space glyphs are real items in Arabic PDFs);
     a space is inserted only across a wide gap. */
  function itemsToText(items) {
    var lines = {}, order = [];
    items.forEach(function (it) {
      if (!it.str) return;
      var y = Math.round(it.transform[5]);
      var key = null;
      for (var i = 0; i < order.length; i++) {
        if (Math.abs(order[i] - y) <= 2) { key = order[i]; break; }
      }
      if (key === null) { key = y; order.push(y); lines[key] = []; }
      lines[key].push({ x: it.transform[4], w: it.width || 0, s: it.str });
    });
    return order.sort(function (a, b) { return b - a; }).map(function (y) {
      var parts = lines[y].sort(function (a, b) { return a.x - b.x; });
      var out = '';
      parts.forEach(function (p, i) {
        if (i > 0) {
          var prev = parts[i - 1];
          var gap = p.x - (prev.x + prev.w);
          if (gap > 4 && !/\s$/.test(out) && !/^\s/.test(p.s)) out += ' ';
        }
        out += p.s;
      });
      return fixArabicVisual(out.replace(/\s+/g, ' ').trim());
    }).filter(Boolean).join('\n');
  }

  /* file: File/Blob, ArrayBuffer, or Uint8Array. opts: { maxPages } */
  function extractText(file, opts) {
    opts = opts || {};
    var dataP = (file && typeof file.arrayBuffer === 'function')
      ? file.arrayBuffer()
      : Promise.resolve(file);
    return Promise.all([ensurePdfJs(), dataP]).then(function (res) {
      var pdfjs = res[0], data = res[1];
      var bytes = data instanceof Uint8Array ? data : new Uint8Array(data);
      return pdfjs.getDocument({ data: bytes }).promise;
    }).then(function (doc) {
      var total = doc.numPages;
      var n = Math.min(total, opts.maxPages || total);
      var pageTexts = [];
      var chain = Promise.resolve();
      for (var p = 1; p <= n; p++) {
        (function (pageNo) {
          chain = chain.then(function () { return doc.getPage(pageNo); })
            .then(function (page) { return page.getTextContent(); })
            .then(function (tc) { pageTexts.push(itemsToText(tc.items)); });
        })(p);
      }
      return chain.then(function () {
        return { pages: total, pageTexts: pageTexts, text: pageTexts.join('\n\n') };
      });
    });
  }

  /* ---- text -> editable slides -------------------------------------------
     Heuristic draft only: the user edits titles/bullets before rendering.
     Short standalone lines become titles; the rest become bullets, chunked
     evenly into n slides (4–5 for a carousel). Numbers/prices are kept
     verbatim from the text — nothing is invented. */
  function cleanLines(text) {
    return String(text || '')
      .split(/\n+/)
      .map(function (l) { return l.replace(/\s+/g, ' ').trim(); })
      .filter(function (l) { return l.length > 1; });
  }

  function isHeading(line) {
    if (line.length > 60) return false;
    if (/[:：]$/.test(line)) return true;
    if (/^\d+\s*[.)\-–]\s*\S/.test(line) && line.length <= 50) return true;
    // short line with no sentence-ending punctuation reads as a heading
    return line.split(' ').length <= 6 && !/[.!؟?،,؛;]$/.test(line);
  }

  function splitLong(line, max) {
    if (line.length <= max) return [line];
    var parts = line.split(/(?<=[.!؟?])\s+/);
    var out = [], cur = '';
    parts.forEach(function (p) {
      if ((cur + ' ' + p).trim().length > max && cur) { out.push(cur.trim()); cur = p; }
      else cur = (cur + ' ' + p).trim();
    });
    if (cur) out.push(cur);
    return out;
  }

  function textToSlides(text, n) {
    n = Math.max(1, Math.min(10, n || 5));
    var lines = cleanLines(text);
    if (!lines.length) return [];

    // Sections: heading + following lines. Text before the first heading
    // becomes an opening section titled by its first short line.
    var sections = [], cur = null;
    lines.forEach(function (line) {
      if (isHeading(line) && (!cur || cur.bullets.length)) {
        cur = { title: line.replace(/[:：]$/, ''), bullets: [] };
        sections.push(cur);
      } else {
        if (!cur) { cur = { title: '', bullets: [] }; sections.push(cur); }
        splitLong(line, 140).forEach(function (b) { cur.bullets.push(b); });
      }
    });
    sections = sections.filter(function (s) { return s.title || s.bullets.length; });

    // Fit to exactly n slides: merge smallest neighbours / split longest.
    while (sections.length > n) {
      var mi = 0, min = Infinity;
      for (var i = 0; i < sections.length - 1; i++) {
        var size = sections[i].bullets.length + sections[i + 1].bullets.length;
        if (size < min) { min = size; mi = i; }
      }
      var a = sections[mi], b = sections[mi + 1];
      sections.splice(mi, 2, {
        title: a.title || b.title,
        bullets: a.bullets.concat(b.title && b.title !== a.title ? [b.title] : [], b.bullets)
      });
    }
    while (sections.length < n) {
      var li = -1, max = 1;
      sections.forEach(function (s, i) { if (s.bullets.length > max) { max = s.bullets.length; li = i; } });
      if (li < 0) break;
      var s = sections[li], half = Math.ceil(s.bullets.length / 2);
      sections.splice(li, 1,
        { title: s.title, bullets: s.bullets.slice(0, half) },
        { title: '', bullets: s.bullets.slice(half) });
    }

    return sections.map(function (s, i) {
      return {
        title: s.title || ('نقطة ' + (i + 1)),
        bullets: s.bullets.slice(0, 6)  // carousel slide stays readable; rest is in the text
      };
    });
  }

  global.StudioPdf = {
    extractText: extractText,
    textToSlides: textToSlides,
    get vendorPath() { return vendorPath; },
    set vendorPath(v) { vendorPath = v; }
  };
})(typeof window !== 'undefined' ? window : globalThis);
