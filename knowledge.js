/* Meyer Life — المعرفة + كتالوج الوحدات
   Search/filter UI module. Arabic RTL, identity: black #070B0E / #111820,
   baby blue #8EB4F0, Cairo. No lead data.
   Usage:
     <script src="knowledge-data.js"></script>
     <script src="knowledge.js"></script>
     <div id="meyer-knowledge"></div>            (auto-mounts)
   or: MeyerKnowledge.mount(el, { dataUrlGz: "knowledge-data.json.gz" })
   Data load order: opts.data -> window.KNOWLEDGE_DATA -> fetch .json.gz
   (DecompressionStream) -> fetch .json -> empty state + file importer. */
(function () {
  "use strict";

  var CSS = [
    ".mk{line-height:1.65;overflow-wrap:break-word;direction:rtl;font-family:Cairo,system-ui,sans-serif;background:#070B0E;color:#EAF1FC;border-radius:16px;padding:10px;box-sizing:border-box}",
    ".mk *{box-sizing:border-box}",
    ".mk-head{display:flex;align-items:baseline;gap:10px;flex-wrap:wrap}",
    ".mk-head h2{margin:0;font-size:22px;color:#8EB4F0}",
    ".mk-counts{color:#9FB3CC;font-size:13px}",
    ".mk-tabs{display:flex;gap:8px;margin:7px 0}",
    ".mk-tab{flex:1;padding:10px;border:1px solid #22314A;border-radius:12px;background:#111820;color:#EAF1FC;font:inherit;font-weight:700;cursor:pointer}",
    ".mk-tab.on{background:#8EB4F0;color:#070B0E;border-color:#8EB4F0}",
    ".mk-q{width:100%;padding:9px 11px;border:1px solid #22314A;border-radius:12px;background:#111820;color:#EAF1FC;font:inherit;font-size:16px}",
    ".mk-q:focus{outline:2px solid #8EB4F0}",
    ".mk-filters{display:grid;grid-template-columns:repeat(auto-fit,minmax(130px,1fr));gap:8px;margin:10px 0}",
    ".mk-filters select{width:100%;padding:9px;border:1px solid #22314A;border-radius:10px;background:#111820;color:#EAF1FC;font:inherit;font-size:14px}",
    ".mk-res{color:#9FB3CC;font-size:13px;margin:6px 2px}",
    ".mk-grid{display:grid;grid-template-columns:repeat(auto-fill,minmax(240px,1fr));gap:10px}",
    ".mk-card{background:#111820;border:1px solid #1D2A3F;border-radius:14px;padding:12px;cursor:pointer;text-align:right;font:inherit;color:inherit;width:100%}",
    ".mk-card:active{border-color:#8EB4F0}",
    ".mk-card img{width:100%;height:130px;object-fit:cover;border-radius:10px;margin-bottom:8px;background:#070B0E}",
    ".mk-name{font-weight:800;font-size:16px;line-height:1.5;overflow-wrap:break-word}",
    ".mk-sub{color:#9FB3CC;font-size:13px;margin-top:2px;line-height:1.5}",
    ".mk-price{color:#8EB4F0;font-weight:800;margin-top:6px}",
    ".mk-chips{display:flex;flex-wrap:wrap;gap:5px;margin-top:7px}",
    ".mk-chip{font-size:11.5px;line-height:1.6;border:1px solid #2A3D5C;color:#B9CFEF;border-radius:999px;padding:2px 8px}",
    ".mk-more{display:block;width:100%;margin:8px 0 4px;padding:12px;border:0;border-radius:12px;background:#8EB4F0;color:#070B0E;font:inherit;font-weight:800;cursor:pointer}",
    ".mk-empty{text-align:center;padding:26px 16px;color:#9FB3CC;line-height:1.9}",
    ".mk-empty b{color:#EAF1FC;font-size:18px}",
    ".mk-import{display:inline-block;margin-top:12px;padding:11px 22px;border-radius:12px;background:#8EB4F0;color:#070B0E;font-weight:800;cursor:pointer}",
    ".mk-overlay{position:fixed;inset:0;background:rgba(3,6,9,.82);z-index:9999;overflow:auto;padding:10px}",
    ".mk-sheet{max-width:760px;margin:0 auto;background:#0D141C;border:1px solid #22314A;border-radius:18px;padding:11px;direction:rtl;font-family:Cairo,system-ui,sans-serif;color:#EAF1FC}",
    ".mk-sheet h3{margin:0 0 4px;font-size:21px;color:#8EB4F0}",
    ".mk-x{float:left;background:#111820;color:#EAF1FC;border:1px solid #22314A;border-radius:10px;padding:6px 14px;font:inherit;cursor:pointer}",
    ".mk-kv{display:grid;grid-template-columns:minmax(80px,110px) minmax(0,1fr);gap:5px 12px;margin:8px 0;font-size:14px}",
    ".mk-kv dt{color:#9FB3CC}.mk-kv dd{margin:0}",
    ".mk-unit{border:1px solid #1D2A3F;border-radius:12px;padding:10px 12px;margin:8px 0;background:#111820;font-size:14px;line-height:1.7}",
    ".mk-media{display:grid;grid-template-columns:repeat(auto-fill,minmax(110px,1fr));gap:8px;margin:10px 0}",
    ".mk-media img{width:100%;height:90px;object-fit:cover;border-radius:10px;background:#070B0E}",
    ".mk-sheet a{color:#8EB4F0}",
    ".mk-sec{font-weight:800;margin:14px 0 6px;line-height:1.5;color:#8EB4F0}"
  ].join("\n");

  var STATUS = { live: "متاح", soldout: "مباع", soon: "قريبًا", unconfirmed: "غير مؤكد" };
  var CAT = { Residential: "سكني", Commercial: "تجاري", Coastal: "ساحلي" };

  function esc(s) {
    return String(s == null ? "" : s).replace(/[&<>"']/g, function (c) {
      return { "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;" }[c];
    });
  }
  /* Arabic-aware normalisation for search + name matching. */
  function normalize(s) {
    return String(s == null ? "" : s).toLowerCase()
      .replace(/[إأآا]/g, "ا").replace(/ة/g, "ه").replace(/ى/g, "ي")
      .replace(/ؤ/g, "و").replace(/ئ/g, "ي")
      .replace(/[\u064B-\u0652\u0640]/g, "")
      .replace(/[^a-z0-9\u0600-\u06FF]+/g, " ").trim();
  }
  function fmtPrice(pn, text) {
    if (text) return text;
    if (!pn) return "";
    return "EGP " + Number(pn).toLocaleString("en-US");
  }

  function stats(data) {
    if (!data) return null;
    var k = (data.knowledge || []).length, e = (data.extra || []).length;
    var c = data.catalog && data.catalog.projects ? data.catalog.projects : [];
    return {
      knowledge: k, extra: e, total: k + e,
      catalog: c.length,
      sources: data.catalog && data.catalog.sources ? data.catalog.sources.length : 0,
      units: (data.knowledge || []).concat(data.extra || [])
        .reduce(function (n, r) { return n + ((r.units || []).length); }, 0),
      photos: c.reduce(function (n, p) { return n + ((p.photos || []).length); }, 0),
      plans: c.reduce(function (n, p) { return n + ((p.plans || []).length); }, 0),
      pdfs: c.reduce(function (n, p) { return n + ((p.pdfs || []).length); }, 0)
    };
  }

  function haystack(r) {
    return normalize([r.name, r.dev, r.area, r.compound, r.city, r.sub,
      r.ptype, r.cat, r.source, r.id, r.delivery].join(" "));
  }
  function searchRecords(records, q, f) {
    f = f || {};
    var tokens = normalize(q).split(" ").filter(Boolean);
    var out = records.filter(function (r) {
      if (f.city && r.city !== f.city) return false;
      if (f.cat && r.cat !== f.cat) return false;
      if (f.ptype && r.ptype !== f.ptype) return false;
      if (f.status && r.status !== f.status) return false;
      if (f.maxPrice && !(r.pn && r.pn <= f.maxPrice)) return false;
      if (!tokens.length) return true;
      var h = r._h || (r._h = haystack(r));
      return tokens.every(function (t) { return h.indexOf(t) !== -1; });
    });
    if (f.sort === "price-asc") out.sort(function (a, b) { return (a.pn || 1e15) - (b.pn || 1e15); });
    else if (f.sort === "price-desc") out.sort(function (a, b) { return (b.pn || 0) - (a.pn || 0); });
    else if (f.sort === "name") out.sort(function (a, b) { return String(a.name).localeCompare(String(b.name)); });
    return out;
  }

  /* Accept: full payload, {knowledge,extra,catalog}, catalog {projects},
     or a bare array of project records (importer). */
  function coerceData(d) {
    if (!d) return null;
    if (Array.isArray(d)) return { knowledge: d, extra: [], catalog: { sources: [], projects: [] } };
    if (d.projects && !d.knowledge)
      return { knowledge: [], extra: [], catalog: { updated: d.updated, sources: d.sources || [], projects: d.projects } };
    if (d.knowledge || d.extra || d.catalog) {
      d.knowledge = d.knowledge || []; d.extra = d.extra || [];
      d.catalog = d.catalog || { sources: [], projects: [] };
      return d;
    }
    return null;
  }

  function mount(el, opts) {
    opts = opts || {};
    if (!document.getElementById("mk-css")) {
      var st = document.createElement("style"); st.id = "mk-css"; st.textContent = CSS;
      document.head.appendChild(st);
    }
    var pageSize = opts.pageSize || 60;
    var state = { tab: "knowledge", q: "", city: "", cat: "", ptype: "",
                  status: "", maxPrice: 0, sort: "", shown: pageSize };
    var data = null, all = [], catalogByName = {}, recordsByName = {};

    el.classList.add("mk");
    el.setAttribute("dir", "rtl");

    function setData(d) {
      data = coerceData(d);
      all = data ? data.knowledge.concat(data.extra) : [];
      catalogByName = {}; recordsByName = {};
      (data && data.catalog.projects || []).forEach(function (p) {
        var n = normalize(p.name);
        (catalogByName[n] = catalogByName[n] || []).push(p);
      });
      all.forEach(function (r) {
        var n = normalize(r.name);
        (recordsByName[n] = recordsByName[n] || []).push(r);
      });
      render();
    }

    function topValues(field, limit) {
      var m = {};
      all.forEach(function (r) { if (r[field]) m[r[field]] = (m[r[field]] || 0) + 1; });
      return Object.keys(m).sort(function (a, b) { return m[b] - m[a]; }).slice(0, limit || 60);
    }
    function options(field, label, map) {
      var h = '<option value="">' + label + "</option>";
      topValues(field).forEach(function (v) {
        h += '<option value="' + esc(v) + '"' + (state[field] === v ? " selected" : "") + ">" +
             esc(map && map[v] ? map[v] : v) + "</option>";
      });
      return h;
    }
    function thumbFor(r) {
      var c = catalogByName[normalize(r.name)];
      if (c && c[0].photos && c[0].photos[0]) return c[0].base + c[0].photos[0].path;
      return "";
    }

    function render() {
      if (!data || (!all.length && !(data.catalog.projects || []).length)) {
        el.innerHTML =
          '<div class="mk-empty"><b>لسه مفيش بيانات معرفة</b><br>' +
          "استورد ملف البيانات (knowledge-data.json.gz أو .json أو .js) " +
          "وهتظهر هنا ٦٤١٦ سجل مشروع وكتالوج ٣٠٧٢ مشروع للبحث والفلترة." +
          '<br><label class="mk-import">استيراد ملف البيانات' +
          '<input type="file" accept=".json,.gz,.js" hidden data-mk-import></label></div>';
        bindImport(); return;
      }
      var s = stats(data);
      el.innerHTML =
        '<div class="mk-head"><h2>المعرفة</h2><span class="mk-counts">' +
          s.total.toLocaleString("en-US") + " سجل مشروع (" +
          s.knowledge.toLocaleString("en-US") + " + " + s.extra.toLocaleString("en-US") +
          ") · " + s.units.toLocaleString("en-US") + " وحدة · كتالوج " +
          s.catalog.toLocaleString("en-US") + " مشروع من " + s.sources + " مصادر</span></div>" +
        '<div class="mk-tabs">' +
          '<button class="mk-tab' + (state.tab === "knowledge" ? " on" : "") + '" data-mk-tab="knowledge">المشاريع والأسعار</button>' +
          '<button class="mk-tab' + (state.tab === "catalog" ? " on" : "") + '" data-mk-tab="catalog">كتالوج الصور والبلانات</button></div>' +
        '<input class="mk-q" data-mk-q type="search" placeholder="ابحث باسم المشروع أو المطور أو المنطقة…" value="' + esc(state.q) + '">' +
        (state.tab === "knowledge"
          ? '<div class="mk-filters">' +
            '<select data-mk-f="city">' + options("city", "كل المدن") + "</select>" +
            '<select data-mk-f="cat">' + options("cat", "كل الأنواع", CAT) + "</select>" +
            '<select data-mk-f="ptype">' + options("ptype", "نوع الوحدة") + "</select>" +
            '<select data-mk-f="status">' + options("status", "كل الحالات", STATUS) + "</select>" +
            '<select data-mk-f="maxPrice"><option value="">أي سعر</option>' +
              [3000000, 5000000, 10000000, 20000000, 50000000].map(function (v) {
                return '<option value="' + v + '"' + (state.maxPrice === v ? " selected" : "") +
                  ">لحد " + (v / 1000000) + " مليون</option>"; }).join("") + "</select>" +
            '<select data-mk-f="sort"><option value="">الترتيب الافتراضي</option>' +
              '<option value="price-asc"' + (state.sort === "price-asc" ? " selected" : "") + ">السعر: من الأقل</option>" +
              '<option value="price-desc"' + (state.sort === "price-desc" ? " selected" : "") + ">السعر: من الأعلى</option>" +
              '<option value="name"' + (state.sort === "name" ? " selected" : "") + ">الاسم</option></select></div>"
          : "") +
        '<div class="mk-res" data-mk-res></div><div class="mk-grid" data-mk-grid></div>' +
        '<button class="mk-more" data-mk-more hidden>عرض المزيد</button>';
      bind(); renderResults();
    }

    function cardKnowledge(r) {
      var img = thumbFor(r);
      var chips = [r.ptype, CAT[r.cat] || r.cat, STATUS[r.status] || r.status,
                   r.delivery ? "تسليم " + r.delivery : "", r.unitSizes]
        .filter(Boolean).map(function (c) { return '<span class="mk-chip">' + esc(c) + "</span>"; }).join("");
      return '<button class="mk-card" data-mk-id="' + esc(r.id) + '">' +
        (img ? '<img loading="lazy" alt="" src="' + esc(img) + '" onerror="this.remove()">' : "") +
        '<div class="mk-name">' + esc(r.name || r.id) + "</div>" +
        '<div class="mk-sub">' + esc([r.dev, r.area || r.city].filter(Boolean).join(" · ")) + "</div>" +
        (fmtPrice(r.pn, r.priceText) ? '<div class="mk-price">' + esc(fmtPrice(r.pn, r.priceText)) + "</div>" : "") +
        '<div class="mk-chips">' + chips + "</div></button>";
    }
    function cardCatalog(p) {
      var img = p.photos && p.photos[0] ? p.base + p.photos[0].path : "";
      return '<button class="mk-card" data-mk-cat="' + esc(p.id) + '">' +
        (img ? '<img loading="lazy" alt="" src="' + esc(img) + '" onerror="this.remove()">' : "") +
        '<div class="mk-name">' + esc(p.name) + "</div>" +
        '<div class="mk-sub">' + (p.photos || []).length + " صورة · " +
          (p.plans || []).length + " بلان · " + (p.pdfs || []).length + " PDF</div></button>";
    }

    function renderResults() {
      var grid = el.querySelector("[data-mk-grid]"), res = el.querySelector("[data-mk-res]"),
          more = el.querySelector("[data-mk-more]");
      if (!grid) return;
      var items, card;
      if (state.tab === "knowledge") {
        items = searchRecords(all, state.q, state); card = cardKnowledge;
      } else {
        var tokens = normalize(state.q).split(" ").filter(Boolean);
        items = (data.catalog.projects || []).filter(function (p) {
          var h = normalize(p.name + " " + p.id);
          return tokens.every(function (t) { return h.indexOf(t) !== -1; });
        }); card = cardCatalog;
      }
      res.textContent = items.length.toLocaleString("en-US") + " نتيجة";
      grid.innerHTML = items.slice(0, state.shown).map(card).join("") ||
        '<div class="mk-empty">مفيش نتائج مطابقة — جرّب كلمة تانية أو شيل فلتر.</div>';
      more.hidden = items.length <= state.shown;
      grid.querySelectorAll("[data-mk-id]").forEach(function (b) {
        b.onclick = function () {
          var r = all.filter(function (x) { return x.id === b.getAttribute("data-mk-id"); })[0];
          if (r) openRecord(r);
        };
      });
      grid.querySelectorAll("[data-mk-cat]").forEach(function (b) {
        b.onclick = function () {
          var p = data.catalog.projects.filter(function (x) {
            return x.id === b.getAttribute("data-mk-cat"); })[0];
          if (p) openCatalog(p);
        };
      });
    }

    function mediaHtml(p) {
      function imgs(list, label) {
        if (!list || !list.length) return "";
        return '<div class="mk-sec">' + label + " (" + list.length + ')</div><div class="mk-media">' +
          list.map(function (m) {
            var u = p.base + m.path;
            return '<a href="' + esc(u) + '" target="_blank" rel="noopener">' +
              '<img loading="lazy" alt="" src="' + esc(u) + '" onerror="this.parentNode.remove()"></a>';
          }).join("") + "</div>";
      }
      var h = imgs(p.photos, "الصور") + imgs(p.plans, "البلانات");
      if (p.pdfs && p.pdfs.length)
        h += '<div class="mk-sec">ملفات PDF (' + p.pdfs.length + ")</div>" + p.pdfs.map(function (m, i) {
          return '<div><a href="' + esc(p.base + m.path) + '" target="_blank" rel="noopener">PDF ' + (i + 1) + "</a></div>";
        }).join("");
      if (p.brochure_link)
        h += '<div><a href="' + esc(p.brochure_link) + '" target="_blank" rel="noopener">رابط البروشور</a></div>';
      return h;
    }

    function overlay(html) {
      var ov = document.createElement("div");
      ov.className = "mk-overlay";
      ov.innerHTML = '<div class="mk-sheet"><button class="mk-x">إغلاق ✕</button>' + html + "</div>";
      ov.querySelector(".mk-x").onclick = function () { ov.remove(); };
      ov.onclick = function (ev) { if (ev.target === ov) ov.remove(); };
      document.body.appendChild(ov);
      return ov;
    }

    function openRecord(r) {
      var kv = [["المطور", r.dev], ["المنطقة", r.area], ["المدينة", r.city],
        ["الحي", r.sub], ["الكومباوند", r.compound], ["النوع", r.ptype],
        ["التصنيف", CAT[r.cat] || r.cat], ["الحالة", STATUS[r.status] || r.status],
        ["التسليم", r.delivery], ["المساحات", r.unitSizes],
        ["مساحة المشروع", r.projectArea || (r.acres ? r.acres + " فدان" : "")],
        ["السعر يبدأ من", fmtPrice(r.pn, r.priceText)],
        ["سعر المتر", r.ppm2 ? Number(r.ppm2).toLocaleString("en-US") + " ج.م" : ""],
        ["خطة السداد", r.escalation], ["الكاش", r.cash],
        ["الصيانة", r.maintenance], ["النادي", r.club], ["الجراج", r.parking],
        ["المستندات", (r.docs || []).join("، ")],
        ["المصدر", r.source], ["آخر تحديث", r.checked]]
        .filter(function (x) { return x[1]; })
        .map(function (x) { return "<dt>" + esc(x[0]) + "</dt><dd>" + esc(x[1]) + "</dd>"; }).join("");
      var units = (r.units || []).map(function (u) {
        var rows = (u.rows || []).map(function (row) {
          return Array.isArray(row) ? row.join(": ") : String(row); }).join(" · ");
        return '<div class="mk-unit"><b>' + esc(u.type || "وحدة") + "</b>" +
          (u.bua ? " · " + esc(u.bua) + " م²" : "") +
          (u.beds ? " · " + esc(u.beds) + " غرف" : "") +
          (u.finish ? " · " + esc(u.finish) : "") +
          (fmtPrice(u.pn, u.price) ? '<div class="mk-price">' + esc(fmtPrice(u.pn, u.price)) + "</div>" : "") +
          (u.plan ? "<div>" + esc(u.plan) + "</div>" : "") +
          (rows ? '<div class="mk-sub">' + esc(rows) + "</div>" : "") + "</div>";
      }).join("");
      var cat = catalogByName[normalize(r.name)] || [];
      overlay("<h3>" + esc(r.name || r.id) + "</h3>" +
        '<dl class="mk-kv">' + kv + "</dl>" +
        (units ? '<div class="mk-sec">الوحدات (' + (r.units || []).length + ")</div>" + units : "") +
        cat.map(mediaHtml).join("") +
        (r.src ? '<div class="mk-sec">رابط المصدر</div><a href="' + esc(r.src) +
          '" target="_blank" rel="noopener">' + esc(r.src) + "</a>" : ""));
    }

    function openCatalog(p) {
      var linked = recordsByName[normalize(p.name)] || [];
      var ov = overlay("<h3>" + esc(p.name) + "</h3>" + mediaHtml(p) +
        (linked.length ? '<div class="mk-sec">سجلات المشروع في المعرفة (' + linked.length + ")</div>" +
          linked.map(function (r) {
            return '<div class="mk-unit"><a href="#" data-mk-open="' + esc(r.id) + '">' +
              esc(r.name || r.id) + "</a> — " + esc([r.dev, r.area || r.city, fmtPrice(r.pn, r.priceText)]
              .filter(Boolean).join(" · ")) + "</div>";
          }).join("") : ""));
      ov.querySelectorAll("[data-mk-open]").forEach(function (a) {
        a.onclick = function (ev) {
          ev.preventDefault();
          var r = all.filter(function (x) { return x.id === a.getAttribute("data-mk-open"); })[0];
          ov.remove(); if (r) openRecord(r);
        };
      });
    }

    function bindImport() {
      var inp = el.querySelector("[data-mk-import]");
      if (!inp) return;
      inp.onchange = function () {
        var f = inp.files && inp.files[0]; if (!f) return;
        importFile(f).then(setData).catch(function () {
          el.querySelector(".mk-empty").insertAdjacentHTML("beforeend",
            "<br>الملف ده مش بصيغة بيانات المعرفة المتوقعة.");
        });
      };
    }
    function bind() {
      el.querySelectorAll("[data-mk-tab]").forEach(function (b) {
        b.onclick = function () { state.tab = b.getAttribute("data-mk-tab"); state.shown = pageSize; render(); };
      });
      var q = el.querySelector("[data-mk-q]"), t;
      q.oninput = function () {
        clearTimeout(t);
        t = setTimeout(function () { state.q = q.value; state.shown = pageSize; renderResults(); }, 160);
      };
      el.querySelectorAll("[data-mk-f]").forEach(function (sel) {
        sel.onchange = function () {
          var k = sel.getAttribute("data-mk-f");
          state[k] = k === "maxPrice" ? Number(sel.value) || 0 : sel.value;
          state.shown = pageSize; renderResults();
        };
      });
      el.querySelector("[data-mk-more]").onclick = function () {
        state.shown += pageSize; renderResults();
      };
    }

    /* ---- loading ---- */
    function fetchGz(url) {
      return fetch(url).then(function (r) {
        if (!r.ok) throw new Error(r.status);
        if (typeof DecompressionStream === "undefined") throw new Error("no DecompressionStream");
        var stream = r.body.pipeThrough(new DecompressionStream("gzip"));
        return new Response(stream).text();
      }).then(function (txt) { return JSON.parse(txt); });
    }
    el.innerHTML = '<div class="mk-empty">بنحمّل بيانات المعرفة…</div>';
    var initial = opts.data || (typeof window !== "undefined" && window.KNOWLEDGE_DATA);
    if (initial) setData(initial);
    else if (opts.dataUrlGz || opts.dataUrlJson) {
      var chain = opts.dataUrlGz ? fetchGz(opts.dataUrlGz)
        : Promise.reject(new Error("no gz url"));
      chain.catch(function () {
        if (!opts.dataUrlJson) throw new Error("load failed");
        return fetch(opts.dataUrlJson).then(function (r) { return r.json(); });
      }).then(setData).catch(function () { setData(null); });
    } else setData(null);

    return { setData: setData, stats: function () { return stats(data); } };
  }

  function importFile(file) {
    var name = (file.name || "").toLowerCase();
    if (name.endsWith(".gz")) {
      if (typeof DecompressionStream === "undefined")
        return Promise.reject(new Error("gzip unsupported in this WebView"));
      var stream = file.stream().pipeThrough(new DecompressionStream("gzip"));
      return new Response(stream).text().then(function (t) { return coerceData(JSON.parse(t)); });
    }
    return file.text().then(function (t) {
      if (name.endsWith(".js")) {
        var i = t.indexOf("{"), j = t.lastIndexOf("}");
        return coerceData(JSON.parse(t.slice(i, j + 1)));
      }
      return coerceData(JSON.parse(t));
    });
  }

  var api = { mount: mount, stats: stats, searchRecords: searchRecords,
              normalize: normalize, coerceData: coerceData, importFile: importFile };
  if (typeof window !== "undefined") {
    window.MeyerKnowledge = api;
  }
  if (typeof document !== "undefined") {
    document.addEventListener("DOMContentLoaded", function () {
      document.querySelectorAll("#meyer-knowledge,[data-meyer-knowledge]").forEach(function (el) {
        if (!el.dataset.mkMounted) { el.dataset.mkMounted = "1"; mount(el); }
      });
    });
  }
  if (typeof module !== "undefined" && module.exports) module.exports = api;
})();
