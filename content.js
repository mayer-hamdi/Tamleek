/* Meyer Life — content gaps module (khalwa / waqfa / books / listen / exams / brands / MIT).
   Arabic RTL, identity: black #070B0E/#0F161C + baby blue #8EB4F0, Cairo. No deps.
   Usage: MeyerContent.mount(el, {section:'khalwa', dataBase:'gaps/content/data/', audioBase:'listen-audio/', onTick:fn})
   dataBase defaults to <this script's dir>/data/ . Audio files are NOT bundled (see INTEGRATION.md). */
(function () {
  "use strict";
  var scriptDir = "";
  try { var cs = document.currentScript; if (cs && cs.src) scriptDir = cs.src.replace(/[^/]*$/, ""); } catch (e) {}
  var cache = {};
  function esc(s) { return String(s == null ? "" : s).replace(/[&<>"']/g, function (c) { return { "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;" }[c]; }); }
  function ls(k, d) { try { var v = JSON.parse(localStorage.getItem(k)); return v == null ? d : v; } catch (e) { return d; } }
  function save(k, v) { try { localStorage.setItem(k, JSON.stringify(v)); } catch (e) {} }
  function today() { var d = new Date(Date.now() - 6 * 3600e3); return d.getFullYear() + "-" + ("0" + (d.getMonth() + 1)).slice(-2) + "-" + ("0" + d.getDate()).slice(-2); }
  function dayIndex() { var n = new Date(Date.now() - 6 * 3600e3); return Math.floor((n - new Date(n.getFullYear(), 0, 0)) / 864e5); }

  var CSS = ".mc{line-height:1.7;overflow-wrap:break-word;direction:rtl;font-family:Cairo,system-ui,sans-serif;color:#F2F6FC;background:#070B0E;padding:4px 2px;box-sizing:border-box}" +
    ".mc *{box-sizing:border-box}.mc h2{font-size:19px;margin:4px 0 8px;line-height:1.45}.mc h3{font-size:15px;margin:10px 0 4px;color:#8EB4F0;line-height:1.5}.mc p{margin:6px 0;line-height:1.75}" +
    ".mc .card{background:#0F161C;border:1px solid rgba(142,180,240,.22);border-radius:14px;padding:11px;margin:0 0 8px}" +
    ".mc .dim{color:#8CA0B6;font-size:13px;line-height:1.7}.mc .badge{line-height:1.65;vertical-align:middle;display:inline-block;background:#1F2A36;color:#8EB4F0;border-radius:999px;padding:2px 10px;font-size:12px;font-weight:700}" +
    ".mc .btn{background:#8EB4F0;color:#070B0E;border:0;border-radius:10px;padding:9px 16px;font-family:inherit;font-weight:800;cursor:pointer;font-size:14px}" +
    ".mc .btn.ghost{background:transparent;color:#8EB4F0;border:1px solid rgba(142,180,240,.45)}" +
    ".mc .btn:disabled{opacity:.45;cursor:default}.mc .row{display:flex;gap:8px;flex-wrap:wrap;align-items:center}" +
    ".mc .chips{display:flex;gap:6px;overflow-x:auto;padding-bottom:8px}.mc .chip{flex:0 0 auto;background:#111820;color:#F2F6FC;border:1px solid rgba(142,180,240,.3);border-radius:999px;padding:5px 11px;font-size:13px;font-family:inherit;font-weight:700;cursor:pointer}" +
    ".mc .chip.on{background:#8EB4F0;color:#070B0E}.mc textarea,.mc input,.mc select{width:100%;background:#111820;color:#F2F6FC;border:1px solid rgba(142,180,240,.3);border-radius:10px;padding:10px;font-family:inherit;font-size:14px;margin:6px 0}" +
    ".mc .tick{width:30px;height:30px;flex:0 0 30px;border-radius:50%;border:2px solid #8EB4F0;background:transparent;color:#070B0E;cursor:pointer;font-weight:900}" +
    ".mc .tick.on{background:#8EB4F0}.mc .step{display:flex;gap:8px;padding:7px 0;align-items:flex-start}.mc .step>*{min-width:0}.mc .step{border-bottom:1px solid rgba(142,180,240,.14)}" +
    ".mc .verses{line-height:2;font-size:15px}.mc .clock{font-size:34px;font-weight:900;color:#8EB4F0;direction:ltr;text-align:center}" +
    ".mc .bar{height:8px;background:#1F2A36;border-radius:99px;overflow:hidden}.mc .bar i{display:block;height:100%;background:#8EB4F0;width:0}" +
    ".mc .item{padding:10px 0;border-bottom:1px solid rgba(142,180,240,.14);cursor:pointer}.mc .item b{font-size:14px}" +
    ".mc .page{white-space:pre-wrap;line-height:1.9;font-size:15px;direction:ltr;text-align:left;background:#111820;border-radius:12px;padding:10px;min-height:160px}" +
    ".mc .page.ar{direction:rtl;text-align:right}.mc .opt{line-height:1.65;font-size:14.5px;display:block;width:100%;text-align:right;background:#111820;color:#F2F6FC;border:1px solid rgba(142,180,240,.3);border-radius:10px;padding:10px;margin:6px 0;font-family:inherit;cursor:pointer}" +
    ".mc .opt.right{border-color:#8EB4F0;background:rgba(142,180,240,.18)}.mc .opt.wrong{opacity:.5;text-decoration:line-through}" +
    ".mc .blocked{border:1px dashed rgba(142,180,240,.5);border-radius:12px;padding:12px;color:#C9D9F2;font-size:13px;line-height:1.8;margin:8px 0}" +
    ".mc a{color:#8EB4F0}.mc audio{width:100%;margin:8px 0;display:block}.mc input[type=checkbox],.mc input[type=radio]{width:20px;height:20px;accent-color:#8EB4F0}.mc .kv>*{min-width:0;overflow-wrap:break-word}.mc .chip{line-height:1.55}.mc .kv{display:flex;justify-content:space-between;gap:10px;padding:6px 0;border-bottom:1px solid rgba(142,180,240,.12);font-size:13px}" +
    ".mc .mit p{line-height:1.95;font-size:15px}.mc .mit .key{border-right:3px solid #8EB4F0;padding:4px 12px;color:#C9D9F2}" +
    ".mc .q{margin:10px 0}.mc .q b{color:#C9D9F2;font-size:14px}.mc .ptime{font-size:44px}.mc .pchip{background:#111820;color:#F2F6FC;border:1px solid rgba(142,180,240,.35);border-radius:999px;padding:6px 14px;font-family:inherit;font-weight:800;cursor:pointer}.mc .pchip.on{background:#8EB4F0;color:#070B0E}"+
    ".mc details{margin:8px 0}.mc summary{cursor:pointer;color:#8EB4F0;font-weight:700;padding:6px 0}";
  function injectCss() {
    if (document.getElementById("mc-css")) return;
    var st = document.createElement("style"); st.id = "mc-css"; st.textContent = CSS; document.head.appendChild(st);
  }

  var SECTIONS = [["khalwa", "الخلوة"], ["waqfa", "الوقفة"], ["books", "الكتب"], ["listen", "سماع"],
                  ["exams", "الامتحانات"], ["brands", "البراندات والفنادق"], ["mit", "محاضرة MIT"]];

  function mount(el, opts) {
    opts = opts || {}; injectCss();
    var dataBase = opts.dataBase || (scriptDir + "data/");
    var audioBase = opts.audioBase || "listen-audio/";
    var cur = opts.section || "khalwa";
    el.classList.add("mc");
    el.innerHTML = (opts.only ? "" : '<div class="chips">' + SECTIONS.map(function (s) {
      return '<button type="button" class="chip' + (s[0] === cur ? " on" : "") + '" data-sec="' + s[0] + '">' + s[1] + "</button>";
    }).join("") + '</div>') + '<div class="mc-body"><p class="dim">بيحمّل…</p></div>';
    var body = el.querySelector(".mc-body");
    function get(name) {
      if (!cache[name] && window.CONTENT_DATA && window.CONTENT_DATA[name]) cache[name]=Promise.resolve(window.CONTENT_DATA[name]);
      if (!cache[name]) cache[name] = fetch(dataBase + name).then(function (r) {
        if (!r.ok) throw new Error(name + " " + r.status); return r.json();
      });
      return cache[name];
    }
    var ctx = { el: body, get: get, audioBase: audioBase, spiritTab: opts.spiritTab || null, onTick: opts.onTick || function () {} };
    function show(sec) {
      cur = sec;
      el.querySelectorAll(".chip").forEach(function (c) { c.classList.toggle("on", c.dataset.sec === sec); });
      body.innerHTML = '<p class="dim">بيحمّل…</p>';
      RENDER[sec](ctx).catch(function (e) { body.innerHTML = '<div class="blocked">مش قادر أحمّل المحتوى: ' + esc(e.message) + "</div>"; });
    }
    el.querySelectorAll(".chip").forEach(function (c) { c.addEventListener("click", function () { show(c.dataset.sec); }); });
    show(cur);
    return { show: show };
  }

  /* ---------------- Khalwa ---------------- */
  function spiritTabs(cur){
    return '<div class="chips">'+[["study","دراسة"],["khalwa","خلوة"],["recovery","تعافي"],["adhd","جلسة ADHD"]].map(function(t){
      return '<button type="button" class="chip'+(t[0]===cur?' on':'')+'" data-spirit="'+t[0]+'">'+t[1]+'</button>'}).join("")+'</div>';
  }
  function wireSpirit(ctx,el){
    el.querySelectorAll("[data-spirit]").forEach(function(b){b.addEventListener("click",function(){
      ctx.spiritTab=b.dataset.spirit; save("mc_spirit_tab",ctx.spiritTab); renderKhalwa(ctx);});});
  }
  function renderEpisode(ctx,D,kind){
    var el=ctx.el, iso=today();
    var base = kind==="study" ? D.overview : (D.playlists||[]).find(function(x){return x.id==="recovery"}) || {title:"التعافي",channel:"د. عماد رشاد",episodes:[]};
    var key="mc_episode_"+kind;
    var st=ls(key,null);
    if(!st){
      var old=ls("mc_khalwa_eps",{}), prefix=kind==="study"?"ov":"recovery", idx=0;
      while(idx<base.episodes.length && old[prefix+":"+idx]) idx++;
      st={idx:idx,lastDone:"",pending:false,notes:{},extra:[],playlists:[]}; save(key,st);
    }
    st.notes=st.notes||{}; st.extra=st.extra||[]; st.playlists=st.playlists||[];
    var book=ls("mc_study_book",{});
    var slotToday = kind==="recovery" ? (new Date(iso+"T12:00:00").getDay()===6 || iso==="2026-12-30")
      : ([1,4].includes(new Date(iso+"T12:00:00").getDay()) || (book.finished && book.finishedDate && book.finishedDate<iso));
    if(st.pending && st.lastDone && st.lastDone<iso && slotToday){st.idx++;st.pending=false;save(key,st);}
    var eps=base.episodes.concat(st.extra);
    var ep=eps[st.idx], doneToday=!!(st.pending&&st.lastDone===iso);
    var title=kind==="study"?"دراسة — كتاب المسيح، من هو؟ + نظرة عامة على الكتاب المقدس":"تعافي — حلقات د. عماد رشاد";
    var bookCard="";
    if(kind==="study"){
      var bDone=book.dailyDone===iso;
      bookCard='<div class="card"><span class="badge">الكتاب اللي شغال عليه كل يوم</span>'+
      '<h3 style="font-size:17px;line-height:1.7">المسيح، من هو؟ — طبيعة شخصه وعمله الكفاري</h3>'+
      '<p class="dim">د. القس أشرف عزمي · الكتاب 509 صفحة: صفحة واحدة كل يوم + موضوع الصفحة. لو الموضوع بيخلص في أول الصفحة اللي بعدها كمّله. نظرة عامة ماشية جنبه حلقتين في الأسبوع (الاثنين والخميس)، وبعد ما تخلص الكتاب هتبقى كل يوم.</p>'+
      (function(){var log=(ls("ml_rollover",{}).log||{})["study-book"]||[];var doneN=log.filter(function(d){return d<iso}).length;var pg=Math.min(509,doneN+1);book._pg=pg;
        return '<p><b>صفحة النهاردة: '+pg+' من 509</b> <span class="dim">· خلصت '+doneN+' · فاضل '+(509-doneN)+' صفحة · على صفحة في اليوم تخلص في حوالي '+Math.ceil((509-doneN)/30)+' شهر</span></p>'+
        '<label><b>موضوع صفحة '+pg+' إيه؟</b></label><input id="mc-book-topic" placeholder="عنوان/موضوع الصفحة" value="'+esc((book.topics||{})[pg]||"")+'">';})()+
      (book.finished?'<p><b>خلصت الكتاب ✓</b> <span class="dim">('+esc(book.finishedDate||"")+')</span></p>'
        :'<label><b>وصلت لصفحة كام؟</b></label><input id="mc-book-page" inputmode="numeric" placeholder="رقم الصفحة" value="'+esc(book.page||"")+'">')+
      '<label><b>أنا اتعلمت إيه من الكتاب؟</b></label><textarea id="mc-book-note" rows="4" placeholder="اكتب اللي اتعلمته…">'+esc(book.note||"")+'</textarea>'+
      '<p class="dim">بيتحفظ على الجهاز وأنت بتكتب.</p><div class="row">'+
      (book.finished?'<button type="button" class="btn ghost" id="mc-book-unfinish">لسه ما خلصتش الكتاب — إلغاء</button>'
        :'<button type="button" class="btn'+(bDone?' ghost':'')+'" id="mc-book-done">'+(bDone?'✓ خلصت جزء النهاردة — دوس للإلغاء':'خلصت جزء النهاردة')+'</button>'+
         '<button type="button" class="btn ghost" id="mc-book-finish">خلصت الكتاب كله ✓</button>')+
      '</div></div>';
    }
    var schedNote=kind==="study"
      ? (book.finished?"حلقة واحدة بس هي اللي عليها الدور، كل يوم دلوقتي بعد ما خلصت الكتاب. لو ما خلصتهاش تفضل هي هي بكرة."
                      :"نظرة عامة: حلقتين في الأسبوع، الاثنين والخميس، جنب الكتاب. حلقة واحدة بس هي اللي عليها الدور، ولو فاتتك تفضل هي هي في الميعاد اللي بعده.")
      :"حلقة واحدة بس هي اللي عليها الدور، كل يوم سبت بس (والنهاردة 30 ديسمبر حلقة استثنائية عشان عايز تتفرج النهاردة). لو فاتتك تفضل هي هي السبت اللي بعده.";
    el.innerHTML=spiritTabs(kind)+"<h2>"+title+'</h2>'+bookCard+'<p class="dim">'+schedNote+'</p>'+
      (ep?'<div class="card"><span class="badge">الحلقة '+(st.idx+1)+' من '+eps.length+'</span>'+
        '<h3 style="font-size:17px;line-height:1.7">'+esc(ep.title)+'</h3>'+
        (ep.duration?'<p class="dim">المدة: '+esc(ep.duration)+'</p>':'')+
        '<p><a class="btn" style="display:inline-block;text-decoration:none" href="'+esc(ep.url)+'" target="_blank" rel="noopener">▶ افتح الحلقة على يوتيوب</a></p>'+
        '<label><b>أنا اتعلمت إيه؟</b></label><textarea id="mc-ep-note" rows="5" placeholder="اكتب اللي اتعلمته من الحلقة…">'+esc(st.notes[st.idx]||"")+'</textarea>'+
        '<p class="dim">بيتحفظ على الجهاز وأنت بتكتب.</p>'+
        '<div class="row"><button type="button" class="btn'+(doneToday?' ghost':'')+'" id="mc-ep-done">'+(doneToday?'✓ خلصت حلقة النهاردة — دوس للإلغاء':'خلصت الحلقة')+'</button></div>'+
        (doneToday?'<p class="dim">تمام. الحلقة اللي بعدها هتظهر في ميعادها اللي جاي.</p>':'')+'</div>'
      :'<div class="card"><h3>خلصت كل الحلقات الحالية ✓</h3><p class="dim">ضيف بلاي ليست أو حلقات جديدة تحت وهتكمل من هنا.</p></div>')+
      '<details><summary>ضيف بلاي ليست أو حلقة بعد كده</summary><div class="card">'+
      '<input id="mc-pl-title" placeholder="اسم البلاي ليست"><input id="mc-pl-url" placeholder="لينك البلاي ليست على يوتيوب"><button type="button" class="btn ghost" id="mc-pl-add">احفظ البلاي ليست</button>'+
      (st.playlists.length?st.playlists.map(function(pl){return '<p><a href="'+esc(pl.url)+'" target="_blank" rel="noopener">'+esc(pl.title||pl.url)+'</a></p>'}).join(""):'')+
      '<hr style="border-color:rgba(142,180,240,.2)"><input id="mc-ep-title" placeholder="عنوان حلقة جديدة"><input id="mc-ep-url" placeholder="لينك الحلقة على يوتيوب"><button type="button" class="btn ghost" id="mc-ep-add">ضيف الحلقة لآخر الدور</button>'+
      '<p class="dim">البلاي ليست بتتحفظ هنا، والحلقات اللي تضيفها بتكمل بعد الحالية بالترتيب.</p></div></details>';
    wireSpirit(ctx,el);
    if(kind==="study"){
      var bNote=el.querySelector("#mc-book-note"), bPage=el.querySelector("#mc-book-page"), bTopic=el.querySelector("#mc-book-topic");
      if(bTopic)bTopic.addEventListener("input",function(){book.topics=book.topics||{};book.topics[book._pg]=bTopic.value;save("mc_study_book",book);});
      if(bNote)bNote.addEventListener("input",function(){book.note=bNote.value;save("mc_study_book",book);});
      if(bPage)bPage.addEventListener("input",function(){book.page=bPage.value;save("mc_study_book",book);});
      var bDoneBtn=el.querySelector("#mc-book-done");
      if(bDoneBtn)bDoneBtn.addEventListener("click",function(){
        var nowDone=book.dailyDone!==iso; book.dailyDone=nowDone?iso:"";
        save("mc_study_book",book); ctx.onTick("study-book","__all__",nowDone); renderKhalwa(ctx);});
      var bFin=el.querySelector("#mc-book-finish");
      if(bFin)bFin.addEventListener("click",function(){
        book.finished=true; book.finishedDate=iso; book.dailyDone=iso;
        save("mc_study_book",book); ctx.onTick("study-book","__all__",true); renderKhalwa(ctx);});
      var bUn=el.querySelector("#mc-book-unfinish");
      if(bUn)bUn.addEventListener("click",function(){
        book.finished=false; book.finishedDate="";
        save("mc_study_book",book); renderKhalwa(ctx);});
    }
    var note=el.querySelector("#mc-ep-note");
    if(note)note.addEventListener("input",function(){st.notes[st.idx]=note.value;save(key,st);});
    var doneBtn=el.querySelector("#mc-ep-done");
    if(doneBtn)doneBtn.addEventListener("click",function(){
      if(doneToday){st.pending=false;st.lastDone="";}
      else{st.pending=true;st.lastDone=iso;}
      save(key,st); ctx.onTick(kind,"__all__",!doneToday); renderKhalwa(ctx);
    });
    el.querySelector("#mc-pl-add").addEventListener("click",function(){
      var u=el.querySelector("#mc-pl-url").value.trim(); if(!u)return;
      st.playlists.push({title:el.querySelector("#mc-pl-title").value.trim(),url:u}); save(key,st); renderKhalwa(ctx);});
    el.querySelector("#mc-ep-add").addEventListener("click",function(){
      var u=el.querySelector("#mc-ep-url").value.trim(); if(!u)return;
      st.extra.push({title:el.querySelector("#mc-ep-title").value.trim()||"حلقة جديدة",url:u}); save(key,st); renderKhalwa(ctx);});
  }

  var ADHD_SESSIONS=[
   ["فهم ADHD ونظام واحد للمهام","اكتب أكتر 3 حاجات بتضيع منك، واختار مكان واحد بس للمهام."],
   ["تقويم واحد وقائمة مهام واحدة","انقل كل مواعيدك ومهامك لمكان واحد، وبص عليه الصبح وبالليل."],
   ["ترتيب الأولويات وتقسيم المهمة الكبيرة","اختار مهمة واحدة كبيرة وقسمها لخطوات صغيرة واضحة."],
   ["بداية 5 دقايق ضد التأجيل","أي مهمة تقيلة: اشتغل 5 دقايق بس، وبعدها قرر تكمل ولا لأ."],
   ["تقليل المشتتات: الموبايل والمكان","اقفل الإشعارات وقت الشغل، وحط الموبايل بعيد عن إيدك."],
   ["ورقة الأفكار المشتتة وارجع للمهمة","أي فكرة تقطعك اكتبها في ورقة وكمل اللي في إيدك."],
   ["إدارة الوقت والمنبهات","حط منبه لبداية ونهاية كل مهمة، وقدّر وقتها قبل ما تبدأ."],
   ["الأفكار اللي بتوقفك وتعديلها","اكتب فكرة «أنا دايمًا بفشل» ورد عليها بجملة عملية واقعية."],
   ["حل المشكلات خطوة خطوة","مشكلة واحدة: عرّفها، اقترح حلول، اختار واحد وجربه أسبوع."],
   ["الاندفاع: وقف وفكر واتصرف","قبل أي رد سريع: وقف 10 ثواني، فكر في النتيجة، بعدين اتصرف."],
   ["مراجعة الأسبوع وتثبيت العادات","راجع إيه نفع وإيه لأ، وثبّت عادة واحدة بس للأسبوع اللي جاي."],
   ["خطة الاستمرار ومنع الانتكاس","اكتب هتعمل إيه لما تقع أسبوع، وازاي ترجع من غير جلد ذات."]];
  function renderAdhd(ctx){
    var el=ctx.el, iso=today();
    var st=ls("mc_adhd",{idx:0,lastDone:"",pending:false,notes:{}});
    var isSat=new Date(iso+"T12:00:00").getDay()===6;
    if(st.pending&&st.lastDone&&st.lastDone<iso&&isSat){st.idx++;st.pending=false;save("mc_adhd",st);}
    var n=st.idx%ADHD_SESSIONS.length, ses=ADHD_SESSIONS[n], doneToday=!!(st.pending&&st.lastDone===iso);
    el.innerHTML=spiritTabs("adhd")+"<h2>جلسة ADHD الأسبوعية — كل يوم سبت</h2>"+
      '<p class="dim">جلسة مهارات عملية مرة في الأسبوع (تنظيم وتقليل تشتت)، مش تشخيص ولا بديل عن متخصص. لو فاتتك جلسة تفضل هي هي السبت اللي بعده.</p>'+
      '<div class="card"><span class="badge">الجلسة '+(n+1)+' من '+ADHD_SESSIONS.length+'</span>'+
      '<h3 style="font-size:17px;line-height:1.7">'+esc(ses[0])+'</h3><p>'+esc(ses[1])+'</p>'+
      '<label><b>طبقت إيه الأسبوع ده؟</b></label><textarea id="mc-adhd-note" rows="4" placeholder="اكتب اللي طبقته…">'+esc(st.notes[st.idx]||"")+'</textarea>'+
      '<p class="dim">بيتحفظ على الجهاز وأنت بتكتب.</p><div class="row">'+
      '<button type="button" class="btn'+(doneToday?' ghost':'')+'" id="mc-adhd-done">'+(doneToday?'✓ خلصت جلسة النهاردة — دوس للإلغاء':'خلصت الجلسة')+'</button></div>'+
      (doneToday?'<p class="dim">تمام. الجلسة اللي بعدها السبت اللي جاي.</p>':(isSat?'':'<p class="dim">الجلسة ميعادها السبت، دي معاينة بس.</p>'))+'</div>';
    wireSpirit(ctx,el);
    var note=el.querySelector("#mc-adhd-note");
    if(note)note.addEventListener("input",function(){st.notes[st.idx]=note.value;save("mc_adhd",st);});
    var btn=el.querySelector("#mc-adhd-done");
    if(btn)btn.addEventListener("click",function(){
      if(doneToday){st.pending=false;st.lastDone="";}else{st.pending=true;st.lastDone=iso;}
      save("mc_adhd",st); ctx.onTick("adhd","__all__",!doneToday); renderAdhd(ctx);});
  }
  function renderKhalwa(ctx) {
    return ctx.get("khalwa.json").then(function (D) {
      var spirit = ctx.spiritTab || ls("mc_spirit_tab", "khalwa");
      if (spirit === "adhd") { renderAdhd(ctx); return; }
      if (spirit === "study" || spirit === "recovery") { renderEpisode(ctx, D, spirit); return; }
      var el = ctx.el, iso = today(), di = dayIndex();
      // Sequential portion (user 2026-12-31): Lamentations one chapter a
      // day first (5 days), then 5 psalms a day in order 1..150. Psalm 119
      // counts as its 22 sections (8 verses each), each section one of the
      // day's five, so it spreads over the days around it. The same portion
      // returns unchanged every day until the whole khalwa is finished
      // (rollover); the next portion appears only the day after finishing.
      var seq = ls("mc_khalwa_seq", null);
      if (!seq || seq.v !== 2) { seq = { i: 0, lastDone: "", pending: false, v: 2 }; save("mc_khalwa_seq", seq); }
      if (seq.pending && seq.lastDone && seq.lastDone < iso) {
        seq.i++; seq.pending = false; save("mc_khalwa_seq", seq);
      }
      var seqKey = "seq" + seq.i;
      var st = ls("mc_khalwa_" + seqKey, null) || ls("mc_khalwa_" + iso, {});
      var line = ls("mc_khalwa_line_" + seqKey, ls("mc_khalwa_line_" + iso, ""));
      var reading = D.readings[seq.i % D.readings.length];
      function numbered(v, start) { return v.map(function (t, k) { return (start + k) + " " + t; }); }
      var portion = [], portionTitle = "";
      if (seq.i < 5 && D.lamentations && D.lamentations[seq.i]) {
        var lam = D.lamentations[seq.i];
        portion = [{ ref: "مراثي إرميا " + lam.n, verses: numbered(lam.v, 1) }];
        portionTitle = "مراثي إرميا — إصحاح " + lam.n + " من 5، وبعدها المزامير 5 كل يوم";
      } else if (D.psalmsFull) {
        var units = [];
        D.psalmsFull.forEach(function (p) {
          if (p.n !== 119) { units.push({ ref: "مزمور " + p.n, verses: numbered(p.v, 1) }); return; }
          (p.qa || []).forEach(function (label, j) {
            units.push({ ref: "مزمور 119 · جزء " + label + " (آيات " + (j * 8 + 1) + "–" + (j * 8 + 8) + ")",
                         verses: numbered(p.v.slice(j * 8, j * 8 + 8), j * 8 + 1) });
          });
        });
        var base = ((seq.i - 5) * 5) % units.length;
        for (var u = 0; u < 5; u++) portion.push(units[(base + u) % units.length]);
        portionTitle = "المزامير الخمسة بالترتيب";
      }
      var week = Math.floor(di / 7);
      // memorization: same 4 verses stay until all 4 are ticked, even into
      // the next week; the next set starts the week after completion
      var memSt = ls("mc_khalwa_mem_seq", null);
      if (!memSt) { memSt = { i: week, done: ls("mc_khalwa_mem_" + week, {}), doneWeek: null }; save("mc_khalwa_mem_seq", memSt); }
      if (memSt.doneWeek != null && week > memSt.doneWeek) { memSt = { i: memSt.i + 1, done: {}, doneWeek: null }; save("mc_khalwa_mem_seq", memSt); }
      var memPair = [0,1,2,3].map(function(j){return D.mem[(memSt.i * 4 + j) % D.mem.length];});
      var memDone = memSt.done || {};
      var answers = ls("mc_khalwa_answers_" + seqKey, ls("mc_khalwa_answers_" + iso, ["","",""]));
      var prayerNotes = ls("mc_khalwa_prayer_" + seqKey, ls("mc_khalwa_prayer_" + iso, ""));
      var prayerMin = ls("mc_khalwa_prayer_min", 5);
      function tickBtn(id) { return '<button type="button" class="tick' + (st[id] ? " on" : "") + '" data-tick="' + id + '">' + (st[id] ? "✓" : "") + "</button>"; }
      function verses(v) { return '<p class="verses">' + v.map(esc).join(" ") + "</p>"; }
      var questions = [
        "إيه الفكرة الرئيسية في قراءة النهاردة؟ اكتبها بجملة واحدة.",
        "إيه الآية أو الكلمة اللي لمستك أكتر، وليه؟",
        "إيه خطوة عملية واحدة هتعملها النهاردة بناءً على القراءة دي؟"];
      el.innerHTML =
        spiritTabs("khalwa") + "<h2>الخلوة</h2><p class=\"dim\">" + esc(D.intro) + "</p>" +
        '<div class="card"><h3>خلوة النهاردة — خطوات تفاعلية بالترتيب</h3>' +
        '<div class="step">' + tickBtn("silence") + '<div style="flex:1"><b>1 · الصمت</b> <span class="badge">دقيقتين</span><div class="clock" id="mc-clock">2:00</div><div class="row"><button class="btn ghost" id="mc-clock-btn" type="button">ابدأ</button></div></div></div>' +
        '<div class="step">' + tickBtn("psalm") + '<div style="flex:1"><b>2 · قراءة الخلوة</b> <span class="badge">' + esc(portionTitle) + "</span>" +
        portion.map(function (p) { return "<p><b>" + esc(p.ref) + "</b></p>" + verses(p.verses); }).join("") + "</div></div>" +
        '<div class="step">' + tickBtn("reading") + '<div style="flex:1"><b>3 · قراءة النهاردة: ' + esc(reading.ref) + '</b>' +
        verses(reading.verses) + "</div></div>" +
        '<div class="step">' + tickBtn("study") + '<div style="flex:1"><b>4 · أسئلة الدراسة</b> <span class="badge">على قراءة النهاردة</span>' +
        questions.map(function(q,i){return '<div class="q"><b>'+(i+1)+'. '+esc(q)+'</b><textarea class="mc-answer" data-qi="'+i+'" rows="2" placeholder="إجابتك…">'+esc(answers[i]||"")+'</textarea></div>'}).join("") +
        '<p class="dim">إجاباتك بتتحفظ على الجهاز وأنت بتكتب، والخطوة بتتعلم لوحدها لما تجاوب التلاتة.</p></div></div>' +
        '<div class="step">' + tickBtn("prayer") + '<div style="flex:1"><b>5 · وقت الصلاة</b> <span class="badge">تايمر</span>' +
        '<div class="clock ptime" id="mc-pclock"></div><div class="bar"><i id="mc-pbar"></i></div>' +
        '<div class="row" style="margin:10px 0">' + [1,3,5,10,15].map(function(m){return '<button type="button" class="pchip'+(prayerMin===m?" on":"")+'" data-pmin="'+m+'">'+m+' د</button>'}).join("") +
        '<button type="button" class="pchip" id="mc-pminus">− دقيقة</button><button type="button" class="pchip" id="mc-pplus">+ دقيقة</button></div>' +
        '<div class="row"><button class="btn" id="mc-pbtn" type="button">ابدأ الصلاة</button><button class="btn ghost" id="mc-preset" type="button">من الأول</button></div>' +
        '<textarea id="mc-prayer-notes" rows="3" placeholder="نوتس الصلاة: طلبات، شكر، أسماء بتصلي لها…">' + esc(prayerNotes) + '</textarea>' +
        '<p class="dim">النوتس بتتحفظ على الجهاز. لما التايمر يخلص الخطوة بتتعلم لوحدها.</p></div></div>' +
        '<div class="step">' + tickBtn("line") + '<div style="flex:1"><b>6 · سطر واحد</b> <span class="badge">حوالي 3 دقايق</span><textarea id="mc-line" rows="2" placeholder="سطر واحد تكتبه بنفسك…">' + esc(line) + '</textarea><p class="dim">بيتحفظ على الجهاز ده وأنت بتكتب.</p></div></div>' +
        '<p class="dim" id="mc-prog"></p></div>' +
        '<div class="card"><h3>الحفظ — 4 آيات في الأسبوع</h3>' + memPair.map(function (m, i) {
          return '<div class="step"><button type="button" class="tick' + (memDone[i] ? " on" : "") + '" data-mem="' + i + '">' + (memDone[i] ? "✓" : "") + "</button><div><b>" + esc(m.ref) + '</b><p class="verses">' + esc(m.text) + "</p></div></div>";
        }).join("") + "</div>" +
        '<details><summary>القراءات (' + D.readings.length + ")</summary>" +
        D.readings.map(function (p) { return "<h3>" + esc(p.ref) + "</h3>" + verses(p.verses); }).join("") + "</details>";
      var STEP_IDS = ["silence", "psalm", "reading", "study", "prayer", "line"];
      var wasAll = null;
      function paintProg() {
        var n = STEP_IDS.filter(function (x) { return st[x]; }).length;
        var all = n === STEP_IDS.length;
        el.querySelector("#mc-prog").textContent = n + " من " + STEP_IDS.length + (all ? " — خلصت خلوة النهاردة ✓ اتعلمت في النوت بوك والويدجت. أشوفك بكرة." : "");
        if (all && !seq.pending) { seq.pending = true; seq.lastDone = iso; save("mc_khalwa_seq", seq); }
        if (!all && wasAll && seq.pending && seq.lastDone === iso) { seq.pending = false; save("mc_khalwa_seq", seq); }
        if (all || wasAll) ctx.onTick("khalwa", "__all__", all);
        wasAll = all;
      }
      paintProg(); wireSpirit(ctx, el);
      el.querySelectorAll("[data-tick]").forEach(function (b) {
        b.addEventListener("click", function () {
          var id = b.dataset.tick; st[id] = !st[id]; save("mc_khalwa_" + seqKey, st);
          b.classList.toggle("on", !!st[id]); b.textContent = st[id] ? "✓" : ""; paintProg();
        });
      });
      var left = 120, tid = null, clock = el.querySelector("#mc-clock"), cbtn = el.querySelector("#mc-clock-btn");
      cbtn.addEventListener("click", function () {
        if (tid) { clearInterval(tid); tid = null; cbtn.textContent = "كمّل"; return; }
        if (left <= 0) left = 120;
        cbtn.textContent = "إيقاف مؤقت";
        tid = setInterval(function () {
          left--; clock.textContent = Math.floor(left / 60) + ":" + ("0" + (left % 60)).slice(-2);
          if (left <= 0) { clearInterval(tid); tid = null; cbtn.textContent = "ابدأ";
            if (!st.silence) el.querySelector('[data-tick="silence"]').click(); }
        }, 1000);
      });
      el.querySelector("#mc-line").addEventListener("input", function (e) {
        save("mc_khalwa_line_" + seqKey, e.target.value);
        if (e.target.value.trim() && !st.line) el.querySelector('[data-tick="line"]').click();
      });
      el.querySelectorAll(".mc-answer").forEach(function (ta) {
        ta.addEventListener("input", function () {
          answers[+ta.dataset.qi] = ta.value; save("mc_khalwa_answers_" + seqKey, answers);
          if (answers.every(function (a) { return a && a.trim(); }) && !st.study) el.querySelector('[data-tick="study"]').click();
        });
      });
      el.querySelector("#mc-prayer-notes").addEventListener("input", function (e) {
        save("mc_khalwa_prayer_" + seqKey, e.target.value);
      });
      var pTotal = prayerMin * 60, pLeft = pTotal, pTid = null;
      var pClock = el.querySelector("#mc-pclock"), pBar = el.querySelector("#mc-pbar"), pBtn = el.querySelector("#mc-pbtn");
      function paintPrayer() {
        pClock.textContent = Math.floor(pLeft / 60) + ":" + ("0" + (pLeft % 60)).slice(-2);
        pBar.style.width = (pTotal ? Math.round((pTotal - pLeft) / pTotal * 100) : 0) + "%";
        el.querySelectorAll("[data-pmin]").forEach(function (c) { c.classList.toggle("on", +c.dataset.pmin === prayerMin); });
      }
      function setPrayerMin(m) {
        prayerMin = Math.max(1, Math.min(60, m)); save("mc_khalwa_prayer_min", prayerMin);
        if (pTid) { clearInterval(pTid); pTid = null; }
        pTotal = prayerMin * 60; pLeft = pTotal; pBtn.textContent = "ابدأ الصلاة"; paintPrayer();
      }
      el.querySelectorAll("[data-pmin]").forEach(function (c) {
        c.addEventListener("click", function () { setPrayerMin(+c.dataset.pmin); });
      });
      el.querySelector("#mc-pminus").addEventListener("click", function () { setPrayerMin(prayerMin - 1); });
      el.querySelector("#mc-pplus").addEventListener("click", function () { setPrayerMin(prayerMin + 1); });
      el.querySelector("#mc-preset").addEventListener("click", function () { setPrayerMin(prayerMin); });
      pBtn.addEventListener("click", function () {
        if (pTid) { clearInterval(pTid); pTid = null; pBtn.textContent = "كمّل الصلاة"; return; }
        if (pLeft <= 0) { pLeft = pTotal; }
        pBtn.textContent = "إيقاف مؤقت"; paintPrayer();
        pTid = setInterval(function () {
          pLeft--; paintPrayer();
          if (pLeft <= 0) {
            clearInterval(pTid); pTid = null; pBtn.textContent = "ابدأ الصلاة";
            try { if (navigator.vibrate) navigator.vibrate([300, 150, 300]); } catch (e) {}
            if (!st.prayer) el.querySelector('[data-tick="prayer"]').click();
          }
        }, 1000);
      });
      paintPrayer();
      el.querySelectorAll("[data-mem]").forEach(function (b) {
        b.addEventListener("click", function () { memDone[b.dataset.mem] = !memDone[b.dataset.mem];
          memSt.done = memDone;
          memSt.doneWeek = [0,1,2,3].every(function(j){return memDone[j];}) ? week : null;
          save("mc_khalwa_mem_seq", memSt); renderKhalwa(ctx); });
      });
    });
  }

  /* ---------------- Waqfa ---------------- */
  function renderWaqfa(ctx) {
    return ctx.get("waqfa.json").then(function (D) {
      var el = ctx.el, store = ls("meyer.waqfa.v1", { attempts: [] });
      var topic = D.topics[Math.floor(Math.random() * D.topics.length)];
      var ticks = [false, false, false, false], left = D.duration_seconds, tid = null, rec = null, chunks = [], blobUrl = null;
      function paint() {
        var days = {}; store.attempts.forEach(function (a) { days[a.day] = true; });
        el.innerHTML = "<h2>الوقفة</h2><p class=\"dim\">" + (store.attempts.length ? store.attempts.length + " وقفة · " + Object.keys(days).length + " يوم" : "لسه مفيش وقفات") + "</p>" +
          '<div class="card"><h3>الموضوع</h3><p style="font-size:16px;line-height:1.8">' + esc(topic) + '</p><div class="row">' +
          '<button class="btn ghost" id="w-new" type="button">موضوع تاني</button><button class="btn" id="w-start" type="button">ابدأ الوقفة</button></div></div>' +
          '<div class="card"><h3>الوقت</h3><div class="clock" id="w-clock">1:00</div><div class="bar"><i id="w-bar"></i></div>' +
          '<div class="row" style="margin-top:12px"><button class="btn ghost" id="w-stop" type="button" hidden>وقّف</button></div>' +
          '<p class="dim" id="w-mic"></p><p class="dim">التسجيل بيفضل على الجهاز ده، ومش بيطلع منه حاجة إلا لو إنت بعتّه للتقييم بنفسك.</p></div>' +
          '<div class="card" id="w-review" hidden><h3>سمّع نفسك</h3><div id="w-player"></div><h3>علّم على اللي عملته</h3>' +
          D.steps.map(function (s, i) { return '<div class="step"><button type="button" class="tick' + (ticks[i] ? " on" : "") + '" data-wtick="' + i + '">' + (ticks[i] ? "✓" : "") + "</button><div>" + esc(s) + "</div></div>"; }).join("") +
          '<button class="btn" id="w-save" type="button">احفظ الوقفة</button></div>' +
          '<div class="card"><h3>وقفاتك</h3>' + (store.attempts.length ? store.attempts.slice().reverse().slice(0, 20).map(function (a) {
            return '<div class="item"><b>' + esc(a.day) + "</b> · " + a.seconds + ' ثانية<div class="dim">' + esc(a.topic) + "<br>الخطوات: " +
              D.steps.map(function (s, i) { return s + (a.ticks && a.ticks[i] ? " ✓" : " ✗"); }).join(" · ") + "</div></div>";
          }).join("") : '<p class="dim">أول وقفة ليك هتظهر هنا.</p>') + "</div>";
        wire();
      }
      var wSession = 0, wBlob = null;
      function idbSave(blob, meta) { try { var rq = indexedDB.open("meyer-waqfa", 1);
        rq.onupgradeneeded = function () { rq.result.createObjectStore("rec", { keyPath: "at" }); };
        rq.onsuccess = function () { var tx = rq.result.transaction("rec", "readwrite"); tx.objectStore("rec").put(Object.assign({ blob: blob }, meta)); };
      } catch (e) {} }
      function finish() { wSession++;
        if (tid) { clearInterval(tid); tid = null; }
        if (rec && rec.state !== "inactive") rec.stop();
        el.querySelector("#w-stop").hidden = true;
        el.querySelector("#w-review").hidden = false;
        var sb = el.querySelector("#w-start"); if (sb) sb.disabled = false;
      }
      function wire() {
        el.querySelector("#w-new").addEventListener("click", function () {
          var t = topic; while (D.topics.length > 1 && t === topic) t = D.topics[Math.floor(Math.random() * D.topics.length)];
          topic = t; paint();
        });
        el.querySelector("#w-start").addEventListener("click", function () {
          var my = ++wSession; this.disabled = true;
          left = D.duration_seconds; ticks = [false, false, false, false]; blobUrl = null; wBlob = null; chunks = [];
          el.querySelector("#w-review").hidden = true; el.querySelector("#w-stop").hidden = false;
          if (navigator.mediaDevices && window.MediaRecorder) {
            navigator.mediaDevices.getUserMedia({ audio: true }).then(function (stream) {
              if (my !== wSession) { stream.getTracks().forEach(function (t) { t.stop(); }); return; }
              rec = new MediaRecorder(stream);
              rec.ondataavailable = function (e) { if (e.data.size) chunks.push(e.data); };
              rec.onstop = function () { wBlob = new Blob(chunks, { type: rec.mimeType }); blobUrl = URL.createObjectURL(wBlob);
                stream.getTracks().forEach(function (t) { t.stop(); });
                var pl = el.querySelector("#w-player"); if (pl) pl.innerHTML = '<audio controls src="' + blobUrl + '"></audio>'; };
              rec.start();
            }).catch(function () { el.querySelector("#w-mic").textContent = "مش قادر أوصل للمايك. تقدر تعمل الوقفة بالوقت وتعلّم على الخطوات."; });
          } else el.querySelector("#w-mic").textContent = "التسجيل مش متاح هنا. اعمل الوقفة بالوقت وعلّم على الخطوات.";
          tid = setInterval(function () {
            left--;
            el.querySelector("#w-clock").textContent = Math.floor(left / 60) + ":" + ("0" + (left % 60)).slice(-2);
            el.querySelector("#w-bar").style.width = Math.round((D.duration_seconds - left) / D.duration_seconds * 100) + "%";
            if (left <= 0) finish();
          }, 1000);
        });
        el.querySelector("#w-stop").addEventListener("click", finish);
        el.querySelectorAll("[data-wtick]").forEach(function (b) {
          b.addEventListener("click", function () { var i = +b.dataset.wtick; ticks[i] = !ticks[i];
            b.classList.toggle("on", ticks[i]); b.textContent = ticks[i] ? "✓" : ""; });
        });
        el.querySelector("#w-save").addEventListener("click", function () {
          var meta = { at: Date.now(), day: today(), topic: topic, seconds: D.duration_seconds - left, ticks: ticks.slice() };
          store.attempts.push(meta); if (wBlob) idbSave(wBlob, meta);
          save("meyer.waqfa.v1", store); ctx.onTick("waqfa", "done", true); paint();
        });
      }
      paint();
    });
  }

  /* ---------------- Books ---------------- */
  function renderBooks(ctx) {
    return ctx.get("books-index.json").then(function (idx) {
      var el = ctx.el;
      el.innerHTML = "<h2>الكتب</h2><p class=\"dim\">وصل " + idx.received.length + " من " + idx.total + " · قراءة 10 صفحات في اليوم لكل تراك</p>" +
        idx.books.map(function (b) {
          return '<div class="item" data-book="' + (b.received ? b.slug : "") + '"><b>' + b.n + ". " + esc(b.title) + '</b> <span class="badge">' + esc(b.track) + "</span> " +
            (b.received ? '<span class="badge">وصل · ' + b.pdf_pages + " صفحة</span>" : '<span class="badge">لسه ما وصلش</span>') +
            (b.quiz_questions ? ' <span class="badge">كويز ' + b.quiz_questions + " سؤال</span>" : "") +
            '<div class="dim">' + esc(b.author) + "</div></div>";
        }).join("");
      el.querySelectorAll("[data-book]").forEach(function (it) {
        if (!it.dataset.book) return;
        it.addEventListener("click", function () { openBook(ctx, it.dataset.book, function () { renderBooks(ctx); }); });
      });
    });
  }
  function openBook(ctx, slug, back) {
    return ctx.get("books/" + slug + ".json").then(function (book) {
      var el = ctx.el, key = "mc_book_" + slug, prog = ls(key, { page: 1 });
      var hasText = book.pages.some(function (p) { return p.text.trim().length > 50; });
      function paint() {
        var p = book.pages[Math.min(Math.max(prog.page, 1), book.pages.length) - 1];
        el.innerHTML = '<div class="row"><button class="btn ghost" id="b-back" type="button">رجوع للكتب</button><span class="badge">' + esc(book.track) + "</span></div>" +
          "<h2>" + esc(book.title) + '</h2><p class="dim">' + esc(book.author) + " · " + book.pdf_pages + " صفحة</p>" +
          book.blocked.map(function (b) { return '<div class="blocked">' + esc(b) + "</div>"; }).join("") +
          (hasText ? '<div class="row"><button class="btn ghost" id="b-prev" type="button">اللي قبلها</button>' +
            '<input id="b-jump" type="number" min="1" max="' + book.pages.length + '" value="' + p.n + '" style="width:90px">' +
            '<span class="dim">من ' + book.pages.length + '</span><button class="btn ghost" id="b-next" type="button">اللي بعدها</button>' +
            '<button class="btn" id="b-done10" type="button">خلصت 10 صفحات النهاردة</button></div>' +
            '<div class="page">' + esc(p.text || "(صفحة فاضية في الـPDF)") + "</div>" : "") +
          (book.quiz.length ? "<h3>الكويزات (" + book.quiz.reduce(function (a, d) { return a + d.quiz.length; }, 0) + " سؤال)</h3>" +
            book.quiz.map(function (d) {
              return "<details><summary>يوم " + d.plan_day + " · " + esc(d.pages) + " · " + esc(d.chapter) + " (" + d.quiz.length + ")</summary>" +
                d.quiz.map(function (q) {
                  return '<div class="card"><p>' + esc(q.prompt) + '</p><button class="btn ghost" type="button" data-reveal>شوف الإجابة</button>' +
                    '<div hidden><p><b>الإجابة:</b> ' + esc(q.answer) + "</p>" + (q.why ? '<p class="dim">' + esc(q.why) + "</p>" : "") + "</div></div>";
                }).join("") + "</details>";
            }).join("") : "") +
          (book.notes.length ? "<h3>ملاحظات الأيام</h3>" + book.notes.map(function (n) {
            return "<details><summary>يوم " + n.day + " · " + esc(n.pages) + " · " + esc(n.chapter) + "</summary>" +
              (n.ideas || []).map(function (i) { return "<p>" + i + "</p>"; }).join("") +
              (n.questions || []).map(function (q) { return '<p class="dim">س: ' + esc(typeof q === "string" ? q : (q.q || q.prompt || "")) + "</p>"; }).join("") + "</details>";
          }).join("") : "");
        el.querySelector("#b-back").addEventListener("click", back);
        el.querySelectorAll("[data-reveal]").forEach(function (b) {
          b.addEventListener("click", function () { b.nextElementSibling.hidden = !b.nextElementSibling.hidden; });
        });
        if (hasText) {
          var go = function (n) { prog.page = Math.min(Math.max(n, 1), book.pages.length); save(key, prog); paint(); };
          el.querySelector("#b-prev").addEventListener("click", function () { go(prog.page - 1); });
          el.querySelector("#b-next").addEventListener("click", function () { go(prog.page + 1); });
          el.querySelector("#b-jump").addEventListener("change", function (e) { go(+e.target.value || 1); });
          el.querySelector("#b-done10").addEventListener("click", function () { ctx.onTick("book", slug, true); go(prog.page + 10); });
        }
      }
      paint();
      if (!hasText && slug.indexOf("01-") === 0) { /* Influence: Arabic day paras from listen data */
        ctx.get("listen.json").then(function (L) {
          var parts = L.parts.filter(function (p) { return p.track === "sales"; });
          el.insertAdjacentHTML("beforeend", "<h3>النص العربي بالأيام (من النسخة الاحتياطية)</h3>" + parts.map(function (p) {
            return "<details><summary>يوم " + p.day + " · " + esc(p.label) + "</summary>" +
              p.paras.map(function (x) { return "<p>" + esc(x.t) + "</p>"; }).join("") + "</details>";
          }).join(""));
        });
      }
    });
  }

  /* ---------------- Listen ---------------- */
  function renderListen(ctx) {
    return ctx.get("listen.json").then(function (L) {
      var el = ctx.el, ready = L.parts.filter(function (p) { return p.ready; }).length;
      var rate = +(localStorage.getItem("ml_listen_rate") || 1);
      el.innerHTML = "<h2>سماع</h2><p class=\"dim\">" + ready + " جزء صوته جاهز من " + L.parts.length +
        " · الباقي نصه موجود وصوته لسه ما اتسجلش</p>" +
        '<div class="card"><b>سرعة السماع</b><div class="row" style="margin-top:8px">' +
        [1, 1.5, 2, 3].map(function (r) { return '<button type="button" class="pchip' + (rate === r ? " on" : "") + '" data-rate="' + r + '">' + r + 'x</button>'; }).join("") +
        '</div><p class="dim">السرعة بتتحفظ وتتطبق على سماع الكتب كمان.</p></div>' +
        ["sales", "investment"].map(function (track) {
          return "<h3>" + (track === "sales" ? "سيلز" : "استثمار") + "</h3>" + L.parts.filter(function (p) { return p.track === track; }).map(function (p) {
            return '<div class="card"><b>' + esc(p.label) + '</b> <span class="badge">يوم ' + p.day + "</span> " +
              (p.ready ? '<span class="badge">الصوت جاهز</span><audio controls preload="none" src="' + esc(ctx.audioBase + p.audio.mp3.file) + '"></audio>'
                       : '<span class="badge">الصوت لسه ما اتسجلش</span>') +
              "<details class=\"listen-text\"><summary>النص (" + p.paras.length + " فقرة) — دوس عشان يظهر تحت الصوت</summary>" +
              '<div class="listen-paras" style="max-height:55vh;overflow:auto;padding:4px 2px">' +
              p.paras.map(function (x, xi) { return '<p data-para="' + xi + '" style="padding:8px;border-radius:10px;line-height:1.9">' + esc(x.t) + "</p>"; }).join("") + "</div></details></div>";
          }).join("");
        }).join("");
      function applyRate() {
        el.querySelectorAll("audio").forEach(function (a) { a.playbackRate = rate; });
        el.querySelectorAll("[data-rate]").forEach(function (c) { c.classList.toggle("on", +c.dataset.rate === rate); });
      }
      el.querySelectorAll("[data-rate]").forEach(function (c) {
        c.addEventListener("click", function () {
          rate = +c.dataset.rate;
          try { localStorage.setItem("ml_listen_rate", rate); } catch (e) {}
          applyRate();
        });
      });
      el.querySelectorAll("audio").forEach(function (a, ai) {
        var key = "ml_listen_pos_" + (a.getAttribute("src") || ai);
        a.addEventListener("loadedmetadata", function () { var v = +localStorage.getItem(key); if (v > 5 && v < a.duration - 5) a.currentTime = v; });
        a.addEventListener("timeupdate", function () { try { localStorage.setItem(key, a.currentTime); } catch (e) {} });
        a.addEventListener("ended", function () { try { localStorage.removeItem(key); } catch (e) {} });
        a.addEventListener("play", function () { a.playbackRate = rate;
          el.querySelectorAll("audio").forEach(function (o) { if (o !== a && !o.paused) o.pause(); });
          var det = a.closest(".card").querySelector(".listen-text"); if (det) det.open = true; });
        a.addEventListener("timeupdate", function () {
          if (!a.duration || a.paused) return;
          var box = a.closest(".card").querySelector(".listen-paras"); if (!box) return;
          var paras = box.querySelectorAll("[data-para]"), total = 0, lens = [];
          paras.forEach(function (pp) { var l = Math.max(pp.textContent.length, 20); lens.push(l); total += l; });
          var target = a.currentTime / a.duration * total, acc = 0, idx = 0;
          for (var i = 0; i < lens.length; i++) { acc += lens[i]; if (target <= acc) { idx = i; break; } idx = i; }
          if (box.dataset.cur == idx) return; box.dataset.cur = idx;
          paras.forEach(function (pp, i) { pp.style.background = i === idx ? "rgba(142,180,240,.18)" : ""; pp.style.color = i === idx ? "#fff" : ""; });
          var cur = paras[idx];
          if (cur) box.scrollTo({ top: cur.offsetTop - box.offsetTop - 40, behavior: "smooth" });
        });
      });
      applyRate();
    });
  }

  /* ---------------- Exams ---------------- */
  function renderExams(ctx) {
    return ctx.get("exams.json").then(function (E) {
      var el = ctx.el, track = "sales";
      function paint() {
        var t = E.tracks[track];
        el.innerHTML = "<h2>الامتحانات النهائية</h2><div class=\"chips\">" + Object.keys(E.tracks).map(function (k) {
          return '<button type="button" class="chip' + (k === track ? " on" : "") + '" data-track="' + k + '">' + E.tracks[k].label + " (" + E.tracks[k].total_items + ")</button>";
        }).join("") + "</div><h3>" + esc(t.title) + '</h3><p class="dim">' + esc(t.description) + "</p>" +
          t.items.map(function (it, i) {
            var h = '<div class="card" data-item="' + i + '"><p><b>' + (i + 1) + ".</b> " + esc(it.prompt) + "</p>";
            if (it.type === "calc") h += '<div class="row"><input type="number" step="any" placeholder="إجابتك (' + esc(it.answer_unit || "") + ')" style="width:200px"><button class="btn" type="button" data-check>صحّح</button></div><p class="dim" data-fb></p>';
            else h += '<textarea rows="3" placeholder="اكتب إجابتك…"></textarea><button class="btn ghost" type="button" data-reveal>شوف الإجابة المرجعية</button><div hidden>' +
              (it.key_points ? "<p><b>نقاط المفتاح:</b></p><ul>" + it.key_points.map(function (k) { return "<li>" + esc(k) + "</li>"; }).join("") + "</ul>" : "") +
              "<p>" + esc(it.model_answer || it.answer || "") + "</p>" + (it.why ? '<p class="dim">' + esc(it.why) + "</p>" : "") +
              '<label class="dim"><input type="checkbox" data-self style="width:auto"> جاوبت صح</label></div>';
            return h + "</div>";
          }).join("") + '<div class="card"><button class="btn" id="ex-score" type="button">احسب النتيجة</button> <span id="ex-out"></span></div>';
        el.querySelectorAll("[data-track]").forEach(function (b) { b.addEventListener("click", function () { track = b.dataset.track; paint(); }); });
        el.querySelectorAll("[data-reveal]").forEach(function (b) { b.addEventListener("click", function () { b.nextElementSibling.hidden = !b.nextElementSibling.hidden; }); });
        var correct = {};
        el.querySelectorAll("[data-check]").forEach(function (b) {
          b.addEventListener("click", function () {
            var card = b.closest("[data-item]"), i = +card.dataset.item, it = t.items[i];
            var v = parseFloat(card.querySelector("input").value);
            var ok = isFinite(v) && Math.abs(v - it.answer_value) <= (it.tolerance || 0);
            correct[i] = ok;
            card.querySelector("[data-fb]").textContent = (ok ? "صح. " : "مش مظبوطة. الإجابة: " + it.answer_text + ". ") + (it.why || "");
          });
        });
        el.querySelector("#ex-score").addEventListener("click", function () {
          var n = 0;
          t.items.forEach(function (it, i) {
            if (it.type === "calc") { if (correct[i]) n++; }
            else { var c = el.querySelector('[data-item="' + i + '"] [data-self]'); if (c && c.checked) n++; }
          });
          var pct = Math.round(n / t.items.length * 100);
          el.querySelector("#ex-out").textContent = n + " من " + t.items.length + " = " + pct + "% — " + (pct >= t.pass_score ? "ناجح" : "لسه، النجاح من " + t.pass_score + "%");
          save("mc_exam_" + track, { score: n, total: t.items.length, pct: pct, date: today() });
          ctx.onTick("exam", track, pct >= t.pass_score);
        });
      }
      paint();
    });
  }

  /* ---------------- Brands directory ---------------- */
  var REST_GLOBAL = ["McDonald's","KFC","Starbucks","Costa Coffee","Pizza Hut","Domino's","Burger King","Subway","Hard Rock Cafe","TGI Fridays","Chili's","Applebee's","IHOP","Tim Hortons","Dunkin'","Krispy Kreme","Cinnabon","Auntie Anne's","Baskin Robbins","Häagen-Dazs","Paul","Ladurée","Eataly","Zuma","Nobu","Hakkasan","Nusr-Et (Salt Bae)","Five Guys","Shake Shack","Wagamama","P.F. Chang's","The Cheesecake Factory","Texas Roadhouse","Buffalo Wild Wings","Hardee's","Popeyes","Taco Bell","Papa John's","Little Caesars","Cold Stone","Movenpick Café"];
  var REST_LOCAL = ["BeFit","i7","Cilantro","Beano's","TBS","NOLA","Tseppas","La Poire","Mori Sushi","Kazoku","Zooba","Abou El Sid","Felfela","Gad","El Abd","Mandarine Koueidar","Salé Sucré","30 North","Ratio's","Sachi","Lexie's","Koya","Sequoia","The Smokery","Crimson","Pier 88","Ovio","Ted's","Left Bank","Café Younes","Dukes","Il Mulino","Bistro","Villa Belle Époque","Kababgy","Hawawshi El Rabea","El Brens","Sobhy Kaber","Farahat","Abo Tarek","El Dahan","Spectra","Chili House","Cook Door","Mo'men","Heart Attack","Buffalo Burger","Willy's Kitchen","Daddy's Burger","Minouche","The Bakery Shop"];
  function renderBrands(ctx) {
    return ctx.get("brands.json").then(function (B) {
      var el = ctx.el, tab = "chains", q = "", chainFilter = "egypt", groupCat = "all", groupArea = "all";
      var groups = (B.egypt_groups && B.egypt_groups.groups) || [];
      var TABS = [["chains", "سلاسل الفنادق (" + B.chains.length + ")"],
                  ["groups", "المجموعات المصرية (" + groups.length + ")"],
                  ["global", "مطاعم وكافيهات عالمية (" + REST_GLOBAL.length + ")"],
                  ["local", "مطاعم وكافيهات محلية (" + REST_LOCAL.length + ")"],
                  ["brands", "البراندات " + B.brands.length], ["hotels", "الفنادق " + B.hotels.length],
                  ["guide", "الدليل"], ["exam", "امتحان الدليل " + B.exam.items.length]];
      function match(s) { return !q || String(s || "").toLowerCase().indexOf(q.toLowerCase()) >= 0; }
      function initial(name) { return '<span class="badge" style="width:38px;height:38px;border-radius:50%;display:inline-flex;align-items:center;justify-content:center;font-size:16px;flex:0 0 38px">' + esc(String(name || "?").charAt(0)) + "</span>"; }
      function paint() {
        var h = '<div class="chips">' + TABS.map(function (t) { return '<button type="button" class="chip' + (t[0] === tab ? " on" : "") + '" data-tab="' + t[0] + '">' + t[1] + "</button>"; }).join("") + "</div>";
        if (tab === "chains") {
          var inEgypt = B.chains.filter(function (c) { return c.egypt; }).length;
          h += "<h2>سلاسل الفنادق</h2><p class=\"dim\">" + B.chains.length + " سلسلة · " + inEgypt + " فيها فنادق في مصر · " +
            B.meta.counts.hotels + " فندق · " + B.meta.counts.boutique_brands + " علامة بوتيك. ابدأ بسلسلة، افتح علاماتها في مصر، وبعدين الفندق.</p>" +
            '<div class="row">' +
            [["egypt", "في مصر (" + inEgypt + ")"], ["all", "كل السلاسل (" + B.chains.length + ")"], ["boutique", "فيها بوتيك"]].map(function (f) {
              return '<button type="button" class="chip' + (chainFilter === f[0] ? " on" : "") + '" data-cf="' + f[0] + '">' + f[1] + "</button>"; }).join("") + "</div>" +
            '<input id="br-q" placeholder="دوّر على فندق أو علامة أو سلسلة" value="' + esc(q) + '">' +
            "<p class=\"dim\">بيدوّر في " + B.chains.length + " سلسلة و" + B.brands.length + " علامة و" + B.hotels.length +
            " فندق. كل الفنادق في الملف في مصر، فأي سلسلة أو علامة أجنبية بترجع كسلسلة أو علامة، مش كفندق.</p>" +
            '<div class="card"><h3>قبل ما تقرا عن سلسلة</h3><p class="dim">إيه اللي بيخلي سلسلة كبيرة، ومعنى خمس نجوم، ومعنى «سبع نجوم»، ومعنى البوتيك.</p>' +
            '<div class="row"><button type="button" class="chip" data-goto="guide">5 نجوم مقابل 7</button>' +
            '<button type="button" class="chip" data-goto="guide">ليه السلاسل بتكبر</button>' +
            '<button type="button" class="chip" data-goto="guide">بوتيك</button>' +
            '<button type="button" class="chip" data-goto="guide">براندد مقابل مستقل</button></div></div>' +
            B.chains.filter(function (c) {
              if (chainFilter === "egypt" && !c.egypt) return false;
              if (chainFilter === "boutique" && !(c.boutique_brands && c.boutique_brands.length)) return false;
              return match(c.name + " " + c.name_ar);
            }).map(function (c) {
              var eg = c.egypt || {};
              return '<details class="card"><summary style="display:flex;gap:10px;align-items:center">' + initial(c.name) +
                "<span style=\"flex:1\"><b>" + esc(c.name_ar || c.name) + " · " + esc(c.name) + "</b><br><span class=\"dim\">" +
                (eg.brands ? eg.brands + " علامة في مصر · " + eg.hotels + " فندق · " + (eg.destinations ? eg.destinations.length : 0) + " مقصد" : "مش في مصر") +
                "</span></span>" + (c.egypt ? '<span class="badge">مصر</span>' : "") + "</summary>" +
                '<p class="dim">' + esc(c.hq || "") + (c.founded ? " · من " + esc(c.founded) : "") + "</p><p>" + esc(c.why || "") + "</p>" +
                (Array.isArray(c.how) ? "<ul>" + c.how.map(function (x) { return "<li>" + esc(x) + "</li>"; }).join("") + "</ul>" : "<p>" + esc(c.how || "") + "</p>") +
                (c.egypt_note ? '<p class="dim">' + esc(c.egypt_note) + "</p>" : "") +
                (function () {
                  var cb = B.brands.filter(function (b) { return b.parent_id === c.id || (c.brand_ids || []).indexOf(b.id) >= 0; });
                  var ch = B.hotels.filter(function (x) { return x.chain_id === c.id || x.chain === c.name; });
                  if (!cb.length && !ch.length) return "";
                  return "<h4>علامات السلسلة (" + cb.length + ")</h4>" + cb.map(function (b) {
                    var bh = ch.filter(function (x) { return x.brand_id === b.id || (b.hotel_ids || []).indexOf(x.id) >= 0; });
                    return "<details><summary>" + esc(b.name) + (b.name_ar ? " · " + esc(b.name_ar) : "") +
                      (b.in_egypt ? ' <span class="badge">في مصر</span>' : "") +
                      (bh.length ? ' <span class="badge">' + bh.length + " فندق</span>" : "") + "</summary>" +
                      '<p class="dim">' + esc(b.tier || "") + (b.star_class ? " · " + esc(b.star_class) : "") + "</p><p>" + esc(b.notes || "") + "</p>" +
                      bh.map(function (x) { return '<p class="dim">🏨 ' + esc(x.name) + " · " + esc(x.destination_ar || x.destination || "") +
                        " · " + (x.status === "open" ? "مفتوح" : "جاي") + "</p>"; }).join("") + "</details>";
                  }).join("") +
                  (ch.length ? "<h4>فنادقها في مصر (" + ch.length + ")</h4>" + ch.map(function (x) {
                    return '<p class="dim">🏨 ' + esc(x.name) + " · " + esc(x.brand) + " · " + esc(x.destination_ar || x.destination || "") + "</p>"; }).join("") : "");
                })() + "</details>";
            }).join("");
        }
        if (tab === "groups") {
          var cats = [["all", "الكل (" + groups.length + ")"],
                      ["hospitality", "ضيافة (" + groups.filter(function (g) { return g.category === "hospitality"; }).length + ")"],
                      ["wellness_fitness", "ويلنس ولياقة (" + groups.filter(function (g) { return g.category === "wellness_fitness"; }).length + ")"],
                      ["lifestyle", "لايف ستايل (" + groups.filter(function (g) { return g.category === "lifestyle"; }).length + ")"],
                      ["restaurant", "مطاعم (" + groups.filter(function (g) { return g.category === "restaurant"; }).length + ")"]];
          var areas = ["all", "North Coast", "Cairo", "New Cairo"];
          h += "<h2>المجموعات المصرية</h2><p class=\"dim\">" + groups.length + " مدخل: ضيافة وويلنس ولياقة ولايف ستايل ومطاعم. كل مدخل مكتوب عليه هو إيه، افتح واحد تشوف برانداته وفروعه، ومين بيديره، وبتشتغل فين، ووضعها في العقار.</p>" +
            '<input id="br-q" placeholder="دوّر على مجموعة أو براند أو فرع" value="' + esc(q) + '">' +
            '<div class="row">' + cats.map(function (c) { return '<button type="button" class="chip' + (groupCat === c[0] ? " on" : "") + '" data-gcat="' + c[0] + '">' + c[1] + "</button>"; }).join("") + "</div>" +
            '<div class="row">' + areas.map(function (a) {
              var n = a === "all" ? groups.length : groups.filter(function (g) { return (g.areas || []).join(" ").indexOf(a) >= 0; }).length;
              var label = a === "all" ? "كل المناطق" : a === "North Coast" ? "الساحل الشمالي" : a === "Cairo" ? "القاهرة" : "القاهرة الجديدة";
              return '<button type="button" class="chip' + (groupArea === a ? " on" : "") + '" data-garea="' + a + '">' + label + " (" + n + ")</button>"; }).join("") + "</div>" +
            groups.filter(function (g) {
              if (groupCat !== "all" && g.category !== groupCat) return false;
              if (groupArea !== "all" && (g.areas || []).join(" ").indexOf(groupArea) < 0) return false;
              return match(g.name + " " + g.name_ar + " " + (g.brands || []).map(function (b) { return b.name; }).join(" "));
            }).map(function (g) {
              var outlets = (g.brands || []).reduce(function (a, b) { return a + ((b.outlets || []).length); }, 0);
              var status = g.hotel_status === "open" ? "فندق" : g.hotel_status === "planned" ? "مخطط" : "مفيش فندق";
              return '<details class="card"><summary style="display:flex;gap:10px;align-items:center">' + initial(g.name) +
                "<span style=\"flex:1\"><b>" + esc(g.name_ar || g.name) + " · " + esc(g.name) + "</b><br><span class=\"dim\">" +
                esc((g.founders || []).join(" & ")) + (g.founded ? " · من سنة " + esc(g.founded) : "") + " · " +
                esc(g.category === "hospitality" ? "ضيافة" : g.category === "wellness_fitness" ? "ويلنس ولياقة" : g.category === "lifestyle" ? "لايف ستايل" : "مطاعم") +
                (outlets ? " · " + outlets + " فرع" : "") + "</span></span><span class=\"badge\">" + status + "</span></summary>" +
                "<p>" + esc(g.what || "") + "</p>" +
                (g.brands || []).map(function (b) { return '<p class="dim"><b>' + esc(b.name_ar || b.name) + "</b> · " + esc(b.kind || "") + ((b.outlets || []).length ? " · " + b.outlets.length + " فرع" : "") + "</p>"; }).join("") +
                (g.hotel_headline ? '<p class="dim">' + esc(g.hotel_headline) + "</p>" : "") + "</details>";
            }).join("");
        }
        if (tab === "global" || tab === "local") {
          var list = tab === "global" ? REST_GLOBAL : REST_LOCAL;
          h += "<h2>" + (tab === "global" ? "مطاعم وكافيهات عالمية" : "مطاعم وكافيهات محلية") + "</h2>" +
            '<p class="dim">براندات F&B مهمة للتجاري والمولات: وجودها بيشد حركة ويرفع قيمة المحل اللي جنبها. الأسماء دي للمتابعة والبحث — اتأكد من الفرع والحالة قبل ما تقولها لعميل.</p>' +
            '<input id="br-q" placeholder="دوّر على براند…" value="' + esc(q) + '">' +
            list.filter(match).map(function (name) {
              return '<div class="card" style="display:flex;gap:10px;align-items:center">' + initial(name) +
                "<span style=\"flex:1\"><b>" + esc(name) + "</b><br><span class=\"dim\">" +
                (tab === "global" ? "براند عالمي · مطعم/كافيه" : "براند محلي · مطعم/كافيه") + "</span></span>" +
                '<span class="badge">' + (tab === "global" ? "عالمي" : "محلي") + "</span></div>";
            }).join("");
        }
        if (tab === "brands" || tab === "hotels") {
          h += '<input id="br-q" placeholder="دوّر بالاسم…" value="' + esc(q) + '">';
          if (tab === "brands") h += B.brands.filter(function (b) { return match(b.name + " " + b.name_ar); }).slice(0, 400).map(function (b) {
            return "<details><summary>" + esc(b.name) + (b.name_ar ? " · " + esc(b.name_ar) : "") + (b.in_egypt ? ' <span class="badge">في مصر</span>' : "") + "</summary>" +
              '<p class="dim">' + esc(b.tier || "") + (b.star_class ? " · " + esc(b.star_class) : "") + "</p><p>" + esc(b.notes || "") + "</p></details>";
          }).join("");
          if (tab === "hotels") h += B.hotels.filter(function (x) { return match(x.name + x.brand + x.destination_ar); }).map(function (x) {
            return "<details><summary>" + esc(x.name) + ' <span class="badge">' + (x.status === "open" ? "مفتوح" : "جاي") + "</span></summary>" +
              '<p class="dim">' + esc(x.brand) + " · " + esc(x.chain) + " · " + esc(x.destination_ar || x.destination || "") + "</p><p>" + esc(x.location_ar || "") + "</p>" +
              (x.known_for ? "<p>" + esc(x.known_for) + "</p>" : "") + "</details>";
          }).join("");
        }
        if (tab === "guide") h += Object.keys(B.guide).map(function (k) {
          var g = B.guide[k];
          return '<div class="card"><h3>' + esc(g.title) + "</h3><p>" + esc(g.body || "") + "</p>" +
            Object.keys(g).filter(function (x) { return x !== "title" && x !== "body"; }).map(function (x) {
              var v = g[x];
              return "<p><b>" + esc(x) + ":</b> " + esc(typeof v === "string" ? v : JSON.stringify(v)) + "</p>";
            }).join("") + "</div>";
        }).join("");
        if (tab === "exam") h += '<p class="dim">' + esc(B.exam.description) + "</p>" + B.exam.items.map(function (it, i) {
          return '<div class="card"><p><b>' + (i + 1) + ".</b> " + esc(it.prompt) + '</p><button class="btn ghost" type="button" data-reveal>شوف الإجابة</button><div hidden><p>' +
            esc(it.answer_text || it.answer || it.model_answer || "") + "</p>" + (it.why ? '<p class="dim">' + esc(it.why) + "</p>" : "") + "</div></div>";
        }).join("");
        el.innerHTML = h;
        el.querySelectorAll("[data-tab]").forEach(function (b) { b.addEventListener("click", function () { tab = b.dataset.tab; paint(); }); });
        el.querySelectorAll("[data-cf]").forEach(function (b) { b.addEventListener("click", function () { chainFilter = b.dataset.cf; paint(); }); });
        el.querySelectorAll("[data-gcat]").forEach(function (b) { b.addEventListener("click", function () { groupCat = b.dataset.gcat; paint(); }); });
        el.querySelectorAll("[data-garea]").forEach(function (b) { b.addEventListener("click", function () { groupArea = b.dataset.garea; paint(); }); });
        el.querySelectorAll("[data-goto]").forEach(function (b) { b.addEventListener("click", function () { tab = b.dataset.goto; paint(); }); });
        el.querySelectorAll("[data-reveal]").forEach(function (b) { b.addEventListener("click", function () { b.nextElementSibling.hidden = !b.nextElementSibling.hidden; }); });
        var qi = el.querySelector("#br-q");
        if (qi) qi.addEventListener("input", function (e) { q = e.target.value; var pos = qi.selectionStart; paint();
          var nq = el.querySelector("#br-q"); if (nq) { nq.focus(); try { nq.setSelectionRange(pos, pos); } catch (err) {} } });
      }
      paint();
    });
  }

  function renderMit(ctx) {
    return ctx.get("mit.json").then(function (M) {
      var el = ctx.el, done = ls("mc_mit_done", {}), ans = ls("mc_mit_ans", {});
      var h = "<h2>" + esc(M.title) + "</h2><p class=\"dim\">" + esc(M.about) + "</p>";
      h += (M.sections || []).map(function (s) {
        return '<div class="card mit"><h3>' + esc(s.num) + ". " + esc(s.title) + "</h3>" + (s.html || "") +
          '<button class="btn ' + (done[s.num] ? "" : "ghost") + '" type="button" data-mitdone="' + esc(s.num) + '">' +
          (done[s.num] ? "خلصت ✓" : "علّم إنك خلصتها") + "</button></div>";
      }).join("");
      h += "<h3>أسئلة تقيس بيها نفسك</h3>" + (M.mcq || []).map(function (q, i) {
        return '<div class="card"><p><b>' + (i + 1) + ".</b> " + esc(q.q) + "</p>" +
          (q.options || []).map(function (o, j) {
            var cls = ans[i] == null ? "" : (j === q.right ? " right" : (j === ans[i] ? " wrong" : ""));
            return '<button class="opt' + cls + '" type="button" data-mitq="' + i + '" data-mito="' + j + '">' + esc(o) + "</button>";
          }).join("") + (ans[i] == null ? "" : '<p class="dim">' + (ans[i] === q.right ? "صح ✓" : "غلط، الصح متعلم عليه") + "</p>") + "</div>";
      }).join("");
      h += "<h3>ورقة قبل الاجتماع</h3>" + (M.essays || []).map(function (e, i) {
        return '<div class="card"><b>' + esc(e.label) + '</b><p>' + esc(e.q) + '</p><textarea data-mitessay="' + i + '" placeholder="اكتب هنا">' +
          esc(ls("mc_mit_essay_" + i, "")) + "</textarea>" + (e.model_html || "") + "</div>";
      }).join("");
      el.innerHTML = h;
      el.querySelectorAll("[data-mitdone]").forEach(function (b) { b.addEventListener("click", function () {
        done[b.dataset.mitdone] = !done[b.dataset.mitdone]; save("mc_mit_done", done); renderMit(ctx); }); });
      el.querySelectorAll("[data-mitq]").forEach(function (b) { b.addEventListener("click", function () {
        ans[b.dataset.mitq] = +b.dataset.mito; save("mc_mit_ans", ans); renderMit(ctx); }); });
      el.querySelectorAll("[data-mitessay]").forEach(function (t) { t.addEventListener("input", function () {
        save("mc_mit_essay_" + t.dataset.mitessay, t.value); }); });
    });
  }

  var RENDER = { khalwa: renderKhalwa, waqfa: renderWaqfa, books: renderBooks, listen: renderListen,
                 exams: renderExams, brands: renderBrands, mit: renderMit };
  window.MeyerContent = { mount: mount, sections: SECTIONS };
})();
