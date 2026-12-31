/* Meyer Life — gaps/misc module. Arabic RTL, identity #070B0E/#111820/#8EB4F0 Cairo.
   Requires data.js (window.MISC_DATA) loaded first.
   Usage: MeyerMisc.mount(document.getElementById('misc'), {reportsBase:'', getSlides:async()=>[]})
   Publish rule: NEVER auto-posts. Every share needs explicit confirm in the modal.
   AI text: only when user typed a key in the field (sessionStorage only, never exported). */
(function(){
"use strict";
var D=window.MISC_DATA||{news:[],reports:[],gymYear:[],templates:[],profile:{}};
var $=function(s,r){return (r||document).querySelector(s)};
var esc=function(s){return String(s==null?"":s).replace(/[&<>"']/g,function(c){return{"&":"&amp;","<":"&lt;",">":"&gt;",'"':"&quot;","'":"&#39;"}[c]})};
var num=function(v){var n=parseFloat(v);return isNaN(n)||n<0?0:n};
var fmt=function(n){return Math.round(n).toLocaleString("ar-EG")};
var today=function(){var d=new Date(Date.now()-6*3600e3);return d.getFullYear()+"-"+String(d.getMonth()+1).padStart(2,"0")+"-"+String(d.getDate()).padStart(2,"0")};
function load(k,def){try{var v=localStorage.getItem(k);return v?JSON.parse(v):def}catch(e){return def}}
function save(k,v){try{localStorage.setItem(k,JSON.stringify(v))}catch(e){}}
var CSS=".mm{line-height:1.7;overflow-wrap:break-word;direction:rtl;font-family:Cairo,sans-serif;background:#070B0E;color:#F2F6FC;padding:10px;border-radius:16px}"+
".mm h2{color:#8EB4F0;margin:4px 0 10px;line-height:1.45}.mm h3{color:#8EB4F0;margin:8px 0 8px;line-height:1.5}.mm p{margin:6px 0;line-height:1.75}"+
".mm .tabs{display:flex;gap:6px;flex-wrap:wrap;margin-bottom:12px}"+
".mm .tab{line-height:1.55;font-size:14px;background:#111820;color:#F2F6FC;border:1px solid #8EB4F0;border-radius:999px;padding:7px 13px;cursor:pointer;font-family:Cairo}"+
".mm .tab.on{background:#8EB4F0;color:#070B0E;font-weight:700}"+
".mm .card{background:#111820;border:1px solid rgba(142,180,240,.45);border-radius:14px;padding:11px;margin:8px 0}"+
".mm .dim{color:#A9B8CC;font-size:13px;line-height:1.7}.mm .acc{color:#8EB4F0;font-weight:700}"+
".mm input[type=checkbox],.mm input[type=radio]{width:20px;height:20px;accent-color:#8EB4F0}.mm input,.mm textarea,.mm select{width:100%;font-size:15px;line-height:1.55;box-sizing:border-box;background:#070B0E;color:#F2F6FC;border:1px solid rgba(142,180,240,.6);border-radius:10px;padding:9px;margin:4px 0 10px;font-family:Cairo}"+
".mm label{font-size:13px;color:#A9B8CC}.mm .btn{background:#8EB4F0;color:#070B0E;border:0;border-radius:10px;padding:10px 16px;font-weight:700;cursor:pointer;font-family:Cairo;margin:4px 0 4px 6px}"+
".mm .btn.ghost{background:transparent;color:#8EB4F0;border:1px solid #8EB4F0}"+
".mm .btn:disabled{opacity:.45;cursor:not-allowed}.mm .row{display:flex;gap:8px;flex-wrap:wrap}.mm .row>*{flex:1 1 130px;min-width:0}"+
".mm .bar{height:10px;background:#070B0E;border-radius:99px;overflow:hidden;border:1px solid rgba(142,180,240,.4)}"+
".mm .bar i{display:block;height:100%;background:#8EB4F0}.mm .grid14{display:grid;grid-template-columns:repeat(7,1fr);gap:6px}"+
".mm .day{aspect-ratio:1;border:1px solid rgba(142,180,240,.5);border-radius:9px;display:flex;align-items:center;justify-content:center;font-size:12px;background:#070B0E}"+
".mm .day.done{background:#8EB4F0;color:#070B0E;font-weight:700}.mm a{color:#8EB4F0}"+
".mm .modal{position:fixed;inset:0;background:rgba(0,0,0,.75);display:flex;align-items:center;justify-content:center;z-index:9999;padding:10px}"+
".mm .modal .box{background:#111820;border:1px solid #8EB4F0;border-radius:16px;padding:11px;max-width:480px;width:100%;max-height:88vh;overflow:auto}"+
".mm .chk{display:flex;gap:8px;align-items:flex-start}.mm .chk input{width:auto;margin-top:4px}";

function mount(el,opts){
 opts=opts||{}; if(!document.getElementById("mm-css")){var st=document.createElement("style");st.id="mm-css";st.textContent=CSS;document.head.appendChild(st)}
 el.classList.add("mm");
 var allTabs=[["publish","نشر ستوديو"],["news","الأخبار"],["reports","التقارير"],["budget","الميزانية"],["gym","الجيم"],["progress","التقدم"],["settings","الإعدادات والنسخة"]];
 if(opts.single){ /* each section opens alone: no cross-tabs (reports is not inside gym) */
  el.innerHTML='<div class="body"></div>'; var sbody=$(".body",el);
  return {open:function(view){if(VIEWS[view])VIEWS[view](sbody,opts)}};
 }
 var tabs=opts.tabs?allTabs.filter(function(t){return opts.tabs.indexOf(t[0])>=0}):allTabs;
 el.innerHTML='<div class="tabs">'+tabs.map(function(t,i){return '<button class="tab'+(i?"":" on")+'" data-t="'+t[0]+'">'+t[1]+"</button>"}).join("")+'</div><div class="body"></div>';
 var body=$(".body",el);
 el.querySelectorAll(".tab").forEach(function(b){b.onclick=function(){el.querySelectorAll(".tab").forEach(function(x){x.classList.remove("on")});b.classList.add("on");VIEWS[b.dataset.t](body,opts)}});
 VIEWS[tabs[0][0]](body,opts);
 return {open:function(view){var b=el.querySelector('.tab[data-t="'+view+'"]');if(b)b.click();else if(VIEWS[view])VIEWS[view](body,opts)}};
}
function toast(body,msg){var d=document.createElement("div");d.className="card acc";d.textContent=msg;body.prepend(d);setTimeout(function(){d.remove()},3500)}
async function copyText(t){try{await navigator.clipboard.writeText(t);return true}catch(e){var ta=document.createElement("textarea");ta.value=t;document.body.appendChild(ta);ta.select();try{document.execCommand("copy")}catch(_){}ta.remove();return true}}

/* ---------- Publish (approval flow, no auto-post) ---------- */
function viewPublish(body,opts){
 var p=D.profile||{};
 body.innerHTML="<h2>نشر ستوديو تمليك</h2><p class='dim'>مفيش نشر تلقائي أبدًا. تجهّز النص والصور هنا، تراجع، تأكّد بنفسك، وبعدين تشارك من موبايلك. إنستجرام وفيسبوك مش بيسمحوا بملء الكابشن تلقائيًا من بره، فالنص بيتنسخ وتلصقه إنت.</p>"+
 "<div class='card'><h3>١) النص</h3><label>قالب جاهز (قابل للتعديل)</label><select id='mp_tpl'>"+D.templates.map(function(t){return "<option value='"+t.id+"'>"+esc(t.name)+"</option>"}).join("")+"</select>"+
 "<div class='row'><div><label>العنوان / المشروع</label><input id='mp_title'></div><div><label>المنطقة</label><input id='mp_area'></div></div>"+
 "<div class='row'><div><label>المساحة</label><input id='mp_size'></div><div><label>السعر / نظام السداد</label><input id='mp_price'></div></div>"+
 "<label>التفاصيل</label><textarea id='mp_details' rows='3'></textarea>"+
 "<button class='btn ghost' id='mp_fill'>املأ من القالب</button>"+
 "<label>الكابشن النهائي (عدّله براحتك)</label><textarea id='mp_caption' rows='7'></textarea>"+
 "<label>سكريبت الريل / الفيديو</label><textarea id='mp_script' rows='4'></textarea></div>"+
 "<div class='card'><h3>٢) نص بالذكاء الاصطناعي (اختياري)</h3><p class='dim'>بيشتغل بس لو كتبت مفتاحك بنفسك هنا. المفتاح بيتحفظ في جلسة المتصفح بس، مش بيتصدّر في النسخة الاحتياطية ومش بيتبعت لأي مكان غير خدمة جيميناي.</p>"+
 "<label>مفتاح جيميناي</label><input id='mp_key' type='password' autocomplete='off' placeholder='الصق المفتاح هنا'>"+
 "<button class='btn ghost' id='mp_ai'>ولّد كابشن بالمفتاح</button><span class='dim' id='mp_ai_msg'></span></div>"+
 "<div class='card'><h3>٣) الصور والنشر</h3><label>صور الكاروسيل (أو سيبها لو الستوديو مجهّزها)</label><input id='mp_files' type='file' accept='image/*' multiple>"+
 "<div class='row'><button class='btn' id='mp_ig'>راجع وانشر على إنستجرام</button><button class='btn' id='mp_fb'>راجع وانشر على فيسبوك</button></div>"+
 "<button class='btn ghost' id='mp_copy'>انسخ الكابشن بس</button></div>";
 var key=$("#mp_key",body); key.value=sessionStorage.getItem("mm_ai_key")||"";
 key.onchange=function(){sessionStorage.setItem("mm_ai_key",key.value.trim())};
 function fill(){var t=D.templates.filter(function(x){return x.id===$("#mp_tpl",body).value})[0]||D.templates[0];if(!t)return;
  var vals={title:$("#mp_title",body).value,area:$("#mp_area",body).value,size:$("#mp_size",body).value,price:$("#mp_price",body).value,details:$("#mp_details",body).value,phone:p.phone||""};
  var rep=function(s){return s.replace(/\{(\w+)\}/g,function(_,k){return vals[k]||""}).replace(/\n{3,}/g,"\n\n").trim()};
  $("#mp_caption",body).value=rep(t.caption);$("#mp_script",body).value=rep(t.script)}
 $("#mp_fill",body).onclick=fill; fill();
 $("#mp_copy",body).onclick=async function(){await copyText($("#mp_caption",body).value);toast(body,"اتنسخ الكابشن")};
 $("#mp_ai",body).onclick=async function(){
  var k=key.value.trim(),msg=$("#mp_ai_msg",body);
  if(!k){msg.textContent=" مفيش مفتاح — استخدم القوالب القابلة للتعديل فوق.";return}
  msg.textContent=" بيولّد…";
  try{var r=await fetch("https://generativelanguage.googleapis.com/v1beta/models/gemini-2.0-flash:generateContent?key="+encodeURIComponent(k),
   {method:"POST",headers:{"Content-Type":"application/json"},body:JSON.stringify({contents:[{parts:[{text:"اكتب كابشن إنستجرام عربي مصري قصير لبوست عقاري تمليك، من غير أرقام مخترعة، بناءً على: "+$("#mp_caption",body).value}]}]})});
   var j=await r.json();var txt=j&&j.candidates&&j.candidates[0]&&j.candidates[0].content.parts.map(function(x){return x.text}).join("");
   if(txt){$("#mp_caption",body).value=txt.trim();msg.textContent=" جاهز — راجعه وعدّله قبل النشر."}else msg.textContent=" المفتاح ما ردّش بنص. راجع المفتاح أو استخدم القالب.";
  }catch(e){msg.textContent=" فشل الاتصال. استخدم القالب القابل للتعديل."}};
 async function confirmAndShare(platform){
  var caption=$("#mp_caption",body).value.trim();
  if(!caption){toast(body,"اكتب الكابشن الأول");return}
  var files=Array.from($("#mp_files",body).files||[]);
  if(!files.length&&opts.getSlides){try{files=await opts.getSlides()||[]}catch(e){}}
  var m=document.createElement("div");m.className="modal";
  m.innerHTML="<div class='box'><h3>تأكيد النشر على "+(platform==="ig"?"إنستجرام":"فيسبوك")+"</h3>"+
   "<p class='dim'>راجع النص والصور. التطبيق مش هينشر لوحده: بعد التأكيد هيفتح المشاركة/التطبيق وإنت اللي تدوس نشر هناك.</p>"+
   "<div class='card' style='white-space:pre-wrap'>"+esc(caption)+"</div>"+
   "<p class='dim'>الصور: "+(files.length?files.length+" صورة":"مفيش صور مختارة — هتختارها في التطبيق")+"</p>"+
   "<label class='chk'><input type='checkbox' id='mm_ok'><span>راجعت النص والصور وموافق أنشر بنفسي دلوقتي</span></label>"+
   "<div class='row'><button class='btn' id='mm_go' disabled>أكّد وافتح المشاركة</button><button class='btn ghost' id='mm_no'>إلغاء</button></div></div>";
  document.body.appendChild(m);
  $("#mm_ok",m).onchange=function(e){$("#mm_go",m).disabled=!e.target.checked};
  $("#mm_no",m).onclick=function(){m.remove()};
  $("#mm_go",m).onclick=async function(){
   m.remove(); await copyText(caption);
   var shared=false;
   if(navigator.share){try{var payload={title:"تمليك",text:caption};if(files.length&&navigator.canShare&&navigator.canShare({files:files}))payload.files=files;await navigator.share(payload);shared=true}catch(e){}}
   if(!shared){ /* deep-link fallback; caption already copied for pasting */
    var url=platform==="ig"?"instagram://camera":"fb://feed";
    var web=platform==="ig"?"https://www.instagram.com/":"https://www.facebook.com/";
    var a=document.createElement("a");a.href=url;document.body.appendChild(a);a.click();a.remove();
    setTimeout(function(){window.open(web,"_blank")},1200);
   }
   toast(body,"الكابشن اتنسخ — الصقه في "+(platform==="ig"?"إنستجرام":"فيسبوك")+" ودوس نشر بنفسك");
  };
 }
 $("#mp_ig",body).onclick=function(){confirmAndShare("ig")};
 $("#mp_fb",body).onclick=function(){confirmAndShare("fb")};
}

/* ---------- News (32) ---------- */
function viewNews(body){
 var cats=["الكل"].concat(Array.from(new Set(D.news.map(function(n){return n.category}))));
 var cat="الكل";
 var lastSeen=load("misc_news_seen","");
 var newCount=D.news.filter(function(n){return n.date>lastSeen}).length;
 function badge(txt,bg){return "<span style='background:"+bg+";color:#070B0E;border-radius:999px;padding:3px 12px;font-weight:700;font-size:12px;white-space:nowrap;flex:0 0 auto'>"+esc(txt)+"</span>"}
 function impactBadge(v){return badge(v, v==="إيجابي"?"#9fe8b1":v==="سلبي"?"#f0a8a8":"#2a3644")}
 body.innerHTML="<h2>الأخبار — اللي اتحرك في السوق</h2><p class='dim'>اللي اتحرك في السوق، الأحدث الأول. إيه اللي حصل، وتأثيره على السوق والاستثمار والمعيشة، بالمصدر واللينك. أخبار عالمية مترجمة لما تأثر على مصر.</p>"+
 "<div class='row' id='mn_cats'>"+cats.map(function(c){var n=c==="الكل"?D.news.length:D.news.filter(function(x){return x.category===c}).length;
  return "<button class='tab"+(c===cat?" on":"")+"' data-cat='"+esc(c)+"'>"+esc(c)+" "+n+"</button>"}).join("")+"</div>"+
 "<p class='dim'>آخر تحديث "+esc(D.newsUpdated||"")+" · "+D.news.length+" خبر"+(newCount?" · "+newCount+" خبر جديد من آخر زيارة":"")+"</p><div id='mn_list'></div>";
 function render(){
  $("#mn_list",body).innerHTML=D.news.filter(function(n){return cat==="الكل"||n.category===cat}).map(function(n){
   var isNew=n.date>lastSeen;
   return "<div class='card'><div class='row' style='align-items:center'>"+(isNew?badge("جديد","#8EB4F0"):"")+
   "<span class='dim' style='flex:0 0 auto;white-space:nowrap'>"+esc(n.category)+"</span>"+impactBadge(n.impact||"محايد")+
   "<span class='dim' style='flex:0 0 auto;white-space:nowrap'>"+esc(n.date)+"</span></div>"+
   "<p class='dim'>· "+esc(n.source)+"</p><h3 style='color:#F2F6FC'>"+esc(n.title)+"</h3>"+
   "<h3>إيه اللي حصل</h3><p>"+esc(n.what)+"</p>"+
   "<h3>يعني إيه بالبلدي</h3><p>"+esc(n.plain)+"</p>"+
   "<h3>بالأرقام · مثال محسوب</h3><p>"+esc(n.numbers)+"</p>"+
   "<h3>تأثيره على الاستثمار العقاري</h3><p>"+esc(n.invest)+"</p>"+
   "<h3>تأثيره على السكن</h3><p>"+esc(n.housing)+"</p>"+
   "<p class='dim'>اللي هيستفيد: "+esc(n.benefit||"")+"<br>اللي هيتضرر: "+esc(n.harm||"")+"</p>"+
   "<p class='dim'>التحليل فوق قراءة تمليك على الخبر، مش كلام المصدر.</p>"+
   "<div class='row'><button class='btn ghost' data-share='"+esc(n.id)+"'>شارك</button>"+
   (n.url?"<a class='btn ghost' style='text-align:center;text-decoration:none' href='"+esc(n.url)+"' target='_blank' rel='noopener'>اقرا الخبر ›</a>":"")+"</div></div>"}).join("")||"<p class='dim'>مفيش أخبار في القسم ده.</p>";
  body.querySelectorAll("[data-share]").forEach(function(b){b.onclick=async function(){var n=D.news.filter(function(x){return x.id===b.dataset.share})[0];
   var txt=n.title+"\n\nإيه اللي حصل: "+n.what+"\n\nبالبلدي: "+n.plain+"\n\nبالأرقام: "+n.numbers+"\nالمصدر: "+n.source+" "+(n.url||"")+"\nماير حمدي · تمليك";
   if(navigator.share){try{await navigator.share({title:n.title,text:txt,url:n.url||undefined});return}catch(e){}}
   await copyText(txt);toast(body,"اتنسخ الخبر للمشاركة")}});
 }
 body.querySelectorAll("[data-cat]").forEach(function(b){b.onclick=function(){cat=b.dataset.cat;
  body.querySelectorAll("[data-cat]").forEach(function(x){x.classList.toggle("on",x.dataset.cat===cat)});render()}});
 render();
 if(D.news.length)save("misc_news_seen",D.news.map(function(n){return n.date}).sort().pop());
}

/* ---------- Reports (15 entries, 14 PDFs) ---------- */
function viewReports(body,opts){
 var base=(opts&&opts.reportsBase)||"";
 body.innerHTML="<h2>التقارير الربع سنوية ("+D.reports.length+")</h2><p class='dim'>JLL القاهرة وKW مصر، الأحدث الأول. "+D.reports.filter(function(r){return r.pdf}).length+" تقرير PDF + تقرير ويب بس من غير PDF.</p>"+
 D.reports.map(function(r){return "<div class='card'><div class='acc'>"+esc(r.publisher)+" — "+esc(r.sector)+" · "+esc(r.quarter)+"</div>"+
  "<p>"+esc(r.note)+"</p><div class='dim'>"+(r.date?esc(r.date)+" · ":"")+(r.pages?r.pages+" صفحة":"")+"</div>"+
  (r.pdf?"<a href='#' data-pdf='"+esc(r.pdf)+"'>افتح الـ PDF ›</a> ":"<span class='dim'>مفيش PDF منشور للربع ده</span> ")+

  (r.source?"<a href='"+esc(r.source)+"' target='_blank' rel='noopener'>صفحة المصدر ›</a>":"")+"</div>"}).join("");
 body.querySelectorAll("[data-pdf]").forEach(function(a){a.onclick=function(e){e.preventDefault();
  if(window.MeyerNotify&&MeyerNotify.openReport)MeyerNotify.openReport(a.dataset.pdf);
  else window.open(base+a.dataset.pdf,"_blank")}});
}

/* ---------- Budget full (budget_v2 compatible) ---------- */
function viewBudget(body){
 var s=load("budget_v2",{salary:"",rent:"",transport:"",installment:"",limit:"",expenses:[],withdrawals:[]});
 if(!Array.isArray(s.expenses))s.expenses=[]; if(!Array.isArray(s.withdrawals))s.withdrawals=[];
 body.innerHTML="<h2>ميزانية الشهر</h2>"+
 "<div class='card'><h3>أرقامك الأساسية</h3><div class='row'>"+
 [["salary","المرتب الشهري"],["rent","الإيجار"],["transport","المواصلات"],["installment","القسط"]].map(function(f){
  return "<div><label>"+f[1]+" (جنيه)</label><input type='number' id='mb_"+f[0]+"' value='"+esc(s[f[0]])+"'></div>"}).join("")+"</div><div id='mb_calc'></div></div>"+
 "<div class='card'><h3>مصروف النهاردة وحد الصرف</h3><label>حد الصرف النهاردة (جنيه)</label><input type='number' id='mb_limit' value='"+esc(s.limit)+"'>"+
 "<div id='mb_today'></div><div class='row'><div><label>صرفت كام؟</label><input type='number' id='mb_amt'></div><div><label>ملاحظة</label><input id='mb_note' placeholder='مثال: غدا بره'></div></div>"+
 "<button class='btn' id='mb_add'>ضيف مصروف</button><div id='mb_list'></div></div>"+
 "<div class='card'><h3>كاش (سحوبات)</h3><div class='row'><div><label>سحبت كام؟</label><input type='number' id='mb_wamt'></div><div><label>التاريخ</label><input type='date' id='mb_wdate' value='"+today()+"'></div></div>"+
 "<button class='btn' id='mb_wadd'>سجّل سحب</button><div id='mb_wlist'></div></div>";
 function calc(){var sal=num(s.salary),sav=sal*0.10,fixed=num(s.rent)+num(s.transport)+num(s.installment),avail=sal-fixed-sav;
  var spentMonth=s.expenses.filter(function(e){return (e.date||"").slice(0,7)===today().slice(0,7)}).reduce(function(a,e){return a+num(e.amount)},0);
  var now=new Date(Date.now()-6*3600e3),daysLeft=new Date(now.getFullYear(),now.getMonth()+1,0).getDate()-now.getDate()+1;
  return{sal:sal,sav:sav,fixed:fixed,avail:avail,spentMonth:spentMonth,remain:avail-spentMonth,suggest:daysLeft?Math.max(0,avail-spentMonth)/daysLeft:0}}
 function render(){save("budget_v2",s);var c=calc(),t=today();
  $("#mb_calc",body).innerHTML=(c.avail<0?"<p class='acc'>خد بالك: الإيجار والمواصلات والقسط والتحويض (10%) أكبر من المرتب، فمفيش باقي للمصروف اليومي.</p>":"")+
   [["إيجار",num(s.rent)],["مواصلات",num(s.transport)],["قسط",num(s.installment)],["تحويض (10%)",c.sav],["الباقي للمصروف اليومي",Math.max(0,c.avail)]].map(function(r){
    return "<div class='row'><span>"+r[0]+"</span><span class='acc'>"+fmt(r[1])+" جنيه</span></div><div class='bar'><i style='width:"+(c.sal?Math.min(100,r[1]/c.sal*100):0)+"%'></i></div>"}).join("")+
   "<p class='dim'>من الباقي: صرفت لحد دلوقتي "+fmt(c.spentMonth)+"، فاضل "+fmt(c.remain)+" · المقترح للنهاردة: "+fmt(c.suggest)+" جنيه</p>";
  var todays=s.expenses.map(function(e,i){return{e:e,i:i}}).filter(function(x){return x.e.date===t});
  var spentToday=todays.reduce(function(a,x){return a+num(x.e.amount)},0),lim=num(s.limit);
  $("#mb_today",body).innerHTML="<p>صرف النهاردة: <span class='acc'>"+fmt(spentToday)+" جنيه</span>"+
   (lim?(spentToday>lim?" · عديت الحد بـ "+fmt(spentToday-lim):" · فاضل من حدك: "+fmt(lim-spentToday)):" · اكتب حدك فوق عشان تشوف الفاضل")+"</p>"+
   (lim?"<div class='bar'><i style='width:"+Math.min(100,spentToday/lim*100)+"%'></i></div>":"");
  $("#mb_list",body).innerHTML=todays.length?todays.map(function(x){return "<div class='row'><span>"+esc(x.e.note||"مصروف")+" — "+fmt(num(x.e.amount))+"</span><button class='btn ghost' data-del='"+x.i+"'>امسح</button></div>"}).join(""):"<p class='dim'>مفيش مصاريف متسجلة النهاردة.</p>";
  body.querySelectorAll("[data-del]").forEach(function(b){b.onclick=function(){s.expenses.splice(+b.dataset.del,1);render()}});
  var month=t.slice(0,7),cur=s.withdrawals.filter(function(w){return (w.date||"").slice(0,7)===month}),prev=s.withdrawals.filter(function(w){return (w.date||"").slice(0,7)!==month});
  $("#mb_wlist",body).innerHTML="<p>سحوبات الشهر ده: <span class='acc'>"+fmt(cur.reduce(function(a,w){return a+num(w.amount)},0))+" جنيه</span> ("+cur.length+")</p>"+
   (prev.length?"<p class='dim'>سحوبات سابقة: "+prev.slice(-8).reverse().map(function(w){return esc(w.date)+" — "+fmt(num(w.amount))}).join(" · ")+"</p>":"<p class='dim'>مفيش سحوبات سابقة.</p>");
 }
 ["salary","rent","transport","installment","limit"].forEach(function(f){$("#mb_"+f,body).oninput=function(e){s[f]=e.target.value;render()}});
 $("#mb_add",body).onclick=function(){var a=num($("#mb_amt",body).value);if(!a)return;s.expenses.push({date:today(),amount:a,note:$("#mb_note",body).value});$("#mb_amt",body).value="";$("#mb_note",body).value="";render()};
 $("#mb_wadd",body).onclick=function(){var a=num($("#mb_wamt",body).value);if(!a)return;s.withdrawals.push({date:$("#mb_wdate",body).value||today(),amount:a});$("#mb_wamt",body).value="";render()};
 render();
}

/* ---------- Gym year (12 months) ---------- */
function viewGym(body){
 var g=load("misc_gym_v1",{done:{},month:1});
 body.innerHTML="<h2>الجيم — سنة كاملة · 12 شهر</h2><button class='btn' onclick=\"goPage('diet')\">الأكل اليومي — وجبات النهاردة وطريقتها</button><p class='dim'>"+esc(D.gymSourceNote||"")+"</p><label>الشهر الحالي</label><select id='mg_month'>"+
  D.gymYear.map(function(m){return "<option value='"+m.month+"'"+(m.month===g.month?" selected":"")+">الشهر "+m.month+": "+esc(m.title)+"</option>"}).join("")+"</select><div id='mg_body'></div>";
 function render(){save("misc_gym_v1",g);var m=D.gymYear[g.month-1]||D.gymYear[0];var t=today(),doneToday=!!g.done[t];
  var total=Object.keys(g.done).length;
  $("#mg_body",body).innerHTML="<div class='card'><div class='acc'>الشهر "+m.month+": "+esc(m.title)+"</div><p>التركيز: "+esc(m.focus)+"</p>"+
   "<p class='dim'>"+m.sessionsPerWeek+" حصص في الأسبوع · "+esc(m.note)+"</p>"+
   "<button class='btn' id='mg_today'>"+(doneToday?"تمرين النهاردة متعلّم ✓ (دوس للإلغاء)":"علّم تمرين النهاردة")+"</button>"+
   "<p class='dim'>إجمالي أيام التمرين المسجلة: "+total+"</p></div>"+
   D.gymYear.map(function(x){return "<div class='card'><span class='acc'>"+x.month+". "+esc(x.title)+"</span> <span class='dim'>"+esc(x.focus)+" · "+x.sessionsPerWeek+"/أسبوع</span></div>"}).join("");
  $("#mg_today",body).onclick=function(){if(g.done[t])delete g.done[t];else g.done[t]=g.month;render()}}
 $("#mg_month",body).onchange=function(e){g.month=+e.target.value;render()};render();
}

/* ---------- Progress / streak ---------- */
function collectDoneDates(opts){
 var dates=new Set();
 function scan(v){if(!v)return;if(typeof v==="string"){var m=v.match(/\d{4}-\d{2}-\d{2}/g);if(m&&/done|true|✓|1/.test(v))m.forEach(function(d){dates.add(d)});return}
  if(Array.isArray(v)){v.forEach(scan);return}
  if(typeof v==="object"){Object.keys(v).forEach(function(k){if(/^\d{4}-\d{2}-\d{2}$/.test(k)&&v[k])dates.add(k);else scan(v[k])})}}
 if(opts&&opts.getProgressDates){try{(opts.getProgressDates()||[]).forEach(function(d){dates.add(d)})}catch(e){}}
 ["ml_daily","ml_lessons_done","misc_gym_v1","misc_progress_v1"].forEach(function(k){scan(load(k,null))});
 return dates;
}
function viewProgress(body,opts){
 var manual=load("misc_progress_v1",{});
 body.innerHTML="<h2>الصورة — التقدم والاستمرارية</h2><p class='dim'>كل رقم من علامة سجلتها بنفسك، مش من الخطة.</p><div id='mpr'></div>"+
 "<button class='btn' id='mpr_mark'>علّم إنجاز النهاردة</button>";
 function render(){var dates=collectDoneDates(opts);Object.keys(manual).forEach(function(d){if(manual[d])dates.add(d)});
  var t=new Date(Date.now()-6*3600e3),iso=function(d){return d.getFullYear()+"-"+String(d.getMonth()+1).padStart(2,"0")+"-"+String(d.getDate()).padStart(2,"0")};
  var last14=[];for(var i=13;i>=0;i--){var d=new Date(t);d.setDate(t.getDate()-i);last14.push(iso(d))}
  var cur=0;for(var j=0;;j++){var dd=new Date(t);dd.setDate(t.getDate()-j);if(dates.has(iso(dd)))cur++;else if(j===0)continue;else break}
  var sorted=Array.from(dates).sort(),longest=0,run=0,prev=null;
  sorted.forEach(function(d){if(prev&&(new Date(d)-new Date(prev))===86400000)run++;else run=1;longest=Math.max(longest,run);prev=d});
  var week=last14.slice(7).filter(function(d){return dates.has(d)}).length;
  $("#mpr",body).innerHTML="<div class='card'><p>النهاردة: <span class='acc'>"+(dates.has(iso(t))?"في علامة ✓":"لسه مفيش علامة")+"</span></p>"+
   "<p>الاستمرارية الحالية: <span class='acc'>"+cur+" يوم</span> · أطول سلسلة: <span class='acc'>"+longest+" يوم</span></p>"+
   "<p class='dim'>آخر 7 أيام: "+week+" يوم فيه علامة · إجمالي الأيام المسجلة: "+dates.size+"</p></div>"+
   "<h3>آخر 14 يوم</h3><div class='grid14'>"+last14.map(function(d){return "<div class='day"+(dates.has(d)?" done":"")+"' title='"+d+"'>"+(+d.slice(8))+"</div>"}).join("")+"</div>"+
   (dates.size?"":"<p class='dim'>مفيش علامات مسجلة هنا لسه — أول علامة هتبدأ السلسلة.</p>");
 }
 $("#mpr_mark",body).onclick=function(){var t=today();manual[t]=!manual[t];if(!manual[t])delete manual[t];save("misc_progress_v1",manual);render()};
 render();
}

/* ---------- Settings + backup export/import ---------- */
var SECRET_RE=/key|token|pass|secret|auth/i;
function exportData(){
 var out={app:"meyer-life",kind:"progress-backup",version:1,exportedAt:new Date().toISOString(),data:{}};
 for(var i=0;i<localStorage.length;i++){var k=localStorage.key(i);if(SECRET_RE.test(k))continue;
  try{out.data[k]=JSON.parse(localStorage.getItem(k))}catch(e){out.data[k]=localStorage.getItem(k)}}
 return out;
}
function viewSettings(body){
 var p=D.profile||{};
 body.innerHTML="<h2>الإعدادات</h2><div class='card'><div class='acc'>"+esc(p.name||"")+"</div><div class='dim'>"+esc(p.role||"")+" · "+esc(p.phone||"")+" · إنستجرام "+esc(p.instagram||"")+"</div>"+
 "<p class='dim'>الهوية ثابتة: أسود + بيبي بلو، خط Cairo، عربي RTL.</p>"+
 "<label>مفتاح جيميناي (اختياري — جلسة بس، مش بيتصدّر)</label><input id='ms_key' type='password' autocomplete='off'>"+
 "<button class='btn ghost' id='ms_notif'>فعّل إشعارات الجهاز</button> <span class='dim' id='ms_notif_msg'></span></div>"+
 "<div class='card'><h3>نسخة احتياطية من التقدم (JSON)</h3><p class='dim'>التصدير بياخد بيانات التقدم والميزانية والجيم والإعدادات المحلية، وبيستبعد أي مفاتيح/كلمات سر.</p>"+
 "<button class='btn' id='ms_export'>صدّر النسخة الاحتياطية</button>"+
 "<label>استيراد نسخة</label><input id='ms_file' type='file' accept='application/json,.json'><div id='ms_imp'></div></div>";
 var key=$("#ms_key",body);key.value=sessionStorage.getItem("mm_ai_key")||"";
 key.onchange=function(){sessionStorage.setItem("mm_ai_key",key.value.trim());toast(body,key.value.trim()?"اتحفظ المفتاح للجلسة دي بس":"اتشال المفتاح")};
 $("#ms_notif",body).onclick=async function(){var msg=$("#ms_notif_msg",body);
  if(!("Notification"in window)){msg.textContent="الجهاز/المتصفح مش بيدعم إشعارات هنا.";return}
  var r=await Notification.requestPermission();msg.textContent=r==="granted"?"الإشعارات مفعّلة.":"الإشعارات مش مفعّلة ("+r+")."};
 $("#ms_export",body).onclick=function(){
  var blob=new Blob([JSON.stringify(exportData(),null,2)],{type:"application/json"});
  var a=document.createElement("a");a.href=URL.createObjectURL(blob);a.download="meyer-life-backup-"+today()+".json";a.click();
  setTimeout(function(){URL.revokeObjectURL(a.href)},2000);toast(body,"اتصدّرت النسخة الاحتياطية")};
 $("#ms_file",body).onchange=function(e){var f=e.target.files[0];if(!f)return;
  f.text().then(function(txt){var j;try{j=JSON.parse(txt)}catch(_){$("#ms_imp",body).innerHTML="<p class='acc'>الملف مش JSON صالح.</p>";return}
   if(!j||j.kind!=="progress-backup"||!j.data||typeof j.data!=="object"){$("#ms_imp",body).innerHTML="<p class='acc'>ده مش ملف نسخة ماير لايف.</p>";return}
   var keys=Object.keys(j.data).filter(function(k){return !SECRET_RE.test(k)});
   $("#ms_imp",body).innerHTML="<p>النسخة من "+esc(j.exportedAt||"")+" وفيها "+keys.length+" قسم: "+esc(keys.join("، "))+"</p>"+
    "<label class='chk'><input type='checkbox' id='ms_ok'><span>متأكد — الاستيراد هيكتب فوق البيانات الحالية في الأقسام دي</span></label>"+
    "<button class='btn' id='ms_go' disabled>استورد دلوقتي</button>";
   $("#ms_ok",body).onchange=function(ev){$("#ms_go",body).disabled=!ev.target.checked};
   $("#ms_go",body).onclick=function(){keys.forEach(function(k){save(k,j.data[k])});toast(body,"تم الاستيراد — حدّث الصفحة عشان كل الأقسام تقرا البيانات الجديدة")};
  })};
}
var VIEWS={publish:viewPublish,news:viewNews,reports:viewReports,budget:viewBudget,gym:viewGym,progress:viewProgress,settings:viewSettings};
window.MeyerMisc={mount:mount,views:VIEWS,exportData:exportData,collectDoneDates:collectDoneDates};
})();
