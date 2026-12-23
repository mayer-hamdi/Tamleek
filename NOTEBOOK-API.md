# Notebook API — اللي لقيناه في الـ backup (23 ديسمبر 2026)

المصدر: `cloudflare-backup-23dec2026/meyer-app/apps/tasks/index.html` (قسم «notebook API (KV)» + شاشة الأجهزة)،
`apps/nb-tick.js`، و`apps/progress/index.html`. السيرفر نفسه (Pages Functions) مش في الـ backup،
فاللي تحت ده من كود العميل + تحقق قراءة فقط على اللايف.

Base: `https://meyer-app.pages.dev/api/notebook/…`
المصادقة: هيدر `x-notebook-token: <device token>` في كل حاجة ما عدا `bootstrap`.
CORS: `Access-Control-Allow-Origin: *` وبيسمح بـ `content-type, x-notebook-token` (اتأكدنا بـ OPTIONS)،
يعني التطبيق الموحد يقدر يناديه من أي origin.
التوكن بيتحفظ في `localStorage` تحت `meyer.nb.device` على شكل `{id, token}`.

## Endpoints

| Endpoint | Method | Auth | Body / Query | الرد |
|---|---|---|---|---|
| `bootstrap` | POST | لا | `{code, name}` — الكود مرة واحدة | `{device_id, device_token}` |
| `pair` | POST | أيوه | `{}` | `{code, expires_at}` — كود جديد لجهاز تاني، صلاحية ~10 دقايق، مرة واحدة |
| `today` | GET | أيوه | اختياري `?date=YYYY-MM-DD` | `{date, plan_day, counts:{done,total}, rows:[…], published_at, derived, stale}` |
| `tick` | POST | أيوه | `{date, id, done, ts}` | — |
| `push` | POST | أيوه | `{date, ticks:[{date,id,done,ts}]}` — تفريغ طابور الأوفلاين | — |
| `items` | GET | أيوه | — | `{items:[…], last, source, updated_at, counts}` كل النوتبوك |
| `items` | POST | أيوه | `{items:[…], last, progress}` رفع المستند كله (≤400 عنصر) | — |
| `rows` | POST | أيوه | `{days:[{date, plan_day, rows}]}` نشر صفوف اليوم + بكرة | — |
| `item` | POST | أيوه | `{id:'item:<id>', deleted}` | — |
| `devices` | GET | أيوه | — | `{devices:[{id, name, last, current}]}` |
| `revoke` | POST | أيوه | `{device_id}` | — |

## شكل صف اليوم (`today.rows[]`)

`{id, title, section, source, counter:{got,total}|null, done, ticked_at}` وأحيانًا `part` أو `lesson`.
الـ ids بأنواع: `item:<id>` لمهام ماير، `khalwa:<key>:<date>`، `sales:<planDay>:<i>`،
`reading:<sec>:<id>:<key>`، `study:<track>:<date>`. الأقسام: `business / spiritual / personal / development / health`.
اليوم بيتحسب بتوقيت القاهرة (`Africa/Cairo`).

## التحقق اللايف (قراءة فقط، 23 ديسمبر 2026)

بالجهاز المربوط أصلًا: `today` رجّع 200 (12 صف، plan_day 13)، `items` رجّع 200 (83 عنصر)،
`devices` رجّع 200 (9 أجهزة). ما عملناش أي tick أو كتابة. ملحوظة: طلبات من غير User-Agent متصفح
بتتضرب 403 من Cloudflare (error 1010) — من المتصفح عادي.

## ملحوظات للدمج

- كود الربط: العميل الأصلي مش بيفرض صيغة (خانة نص + autocapitalize)، والعدّاد بيقول ~10 دقايق.
  `notebook-sync.js` بيقبل 6 خانات (أرقام/حروف) — لو الكود الفعلي أرقام بس، ده شغال برضه.
- التيك الأوفلاين بيتحط في طابور `meyer.nb.queue` وبيتفرّغ بـ `push` مجمّع حسب التاريخ (نفس سلوك `nb-tick.js`).
- صفوف اليوم أصلها بيتنشر من صفحة المهام (`rows`)؛ لو الصفحة دي وقفت، `today` بيرجع صفوف مشتقة (`derived:true`).
