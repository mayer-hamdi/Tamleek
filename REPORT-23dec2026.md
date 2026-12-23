# فحص تطبيقات ماير — 23 ديسمبر 2026

فحص قراءة بس. ما اترفعش حاجة، ما حصلش تسجيل دخول ولا إعادة تعيين باسورد.
اتجاهلنا snap-sender وLXET Review بطلب المستخدم.

## 1) Meyer Notebook v1.2 APK
- الملف: Meyer-Notebook-v1.2-543bbc84.apk — 71KB — package: dev.meyer.notebook — versionName 1.2 / code 3
- minSdk 26 / targetSdk 35 — صلاحية واحدة: INTERNET — supportsRtl — allowBackup=false
- نيتف جافا صغير، من غير أي مكتبات خارجية. مش Flutter ولا React Native ولا WebView.
- هو مش تطبيق كامل، هو رفيق ويدجت للويب أب:
  - شاشة Setup: ربط الجهاز بكود 6 أرقام من النوت بوك (Devices > Add a device)
  - ويدجت «المهام · Today» على الهوم سكرين (4×3، تحديث كل 30 دقيقة): مهام النهاردة، تعليم خلصت/لسه، زرار + لإضافة مهمة، زرار تحديث
  - شاشة Add Task: عنوان + تصنيف (Business/Development/Personal/Health/Spiritual)
  - أقسام: Sales / Investment / Khalwa / Study، وقراءة 10 صفحات (Sales reading / Investment reading)
  - روابط عميقة: /apps/tasks و/apps/sales و/apps/invest و/apps/khalwa
- الداتا: بيكلم https://meyer-app.pages.dev/api/notebook/ بهيدر X-Notebook-Token.
  التوكن متخزن مشفر بـ AndroidKeyStore + AES/GCM. مفيش مفاتيح مكتوبة في الكود.
  كاش محلي وطابور تعليمات (queue) بيتبعت لما النت يرجع.
- الديزاين (من ملفات اللياوت نفسها):
  - خلفية الويدجت #0F161C، الهيدر #172431، إطار مدور 18dp بحد بيبي بلو #96BDF6 سمكه 2dp
  - نص #F2F6FC، نص باهت #8CA0B6، حدود #253442 / #42566C، بادج #1F2A36
  - خط النظام الافتراضي (مفيش خط مضمن)، أيقونة نوت مرسومة vector، اسم التطبيق «المهام»
  - واجهة الويدجت إنجليزي (NOTEBOOK / Today) مع دعم RTL

## 2) tamleek-sender (sender-3.5.apk)
- 234KB — package: com.meyer.tamleeksender — versionName 3.0 / code 28 (رغم اسم الملف 3.5)
- minSdk 24 / targetSdk 34 — supportsRtl — allowBackup=false
- نيتف جافا، واجهة مرسومة بالكود (Ui/Skin/Bar/Bubble)، خط Cairo مضمن (Regular/SemiBold/Bold)
- أيقونة: أسود #0B0B0F + بيبي بلو #A8D8F0
- الوظيفة: إرسال واتساب لليدز Tamleek Data على دفعات (Batch) أو يدوي (Manual desk)،
  بفقاعة عائمة (overlay) فوق واتساب، لحد 5 صور، فلاتر tier/type/section،
  حماية من التكرار (sent_before)، قائمة محظورين، تقرير يومي، تصدير/استيراد Excel
- الصلاحيات: Accessibility (يفتح الشات ويدوس إرسال)، Notification Listener (يتابع الردود)،
  Foreground Service، SYSTEM_ALERT_WINDOW، إشعارات، WakeLock، تجاهل تحسين البطارية
  وبيستعلم عن واتساب وواتساب بيزنس
- الداتا: SQLite محلي (leads / batch_cells / sent_before / blocked / events)
  وبيكلم https://tamleek-data-app.pages.dev — /api/leads (facets + limit + tier/type/section/cursor)
  و/api/sent — بمفتاح Bearer بيتدخل مرة واحدة في الإعدادات وبيتخزن على الجهاز.
  (في ثابت DEFAULT_KEY في الكود؛ قيمته ما اتقرتش ولا هتتقال.)
- الواجهة إنجليزي، والداتا عربي

## 3) الويب أب https://meyer-app.pages.dev
- PWA عربي RTL، فانيلا HTML/CSS/JS من غير فريم وورك، صفحات ثابتة على Cloudflare Pages
- إصدار v598 · 21 ديسمبر 2026 — manifest + service worker (كاش للصفحات وصور صفحات الكتب والـ PDF)
- الهوية المقفولة في /assets/palette.css: bg #070B0E، card #111820، line #1A2634،
  blue #8EB4F0، blue-strong #C5D9F8، txt #F0F4F8، dim #9AAABB — خط Cairo مستضاف ذاتياً
- الهوم شبكة كروت: يومي / الخلوة / الوقفة / إزاي تتكلم / المبيعات / الأخبار /
  تمليك داتا + كتالوج الوحدات (tamleek-data-app.pages.dev) / التقارير / المعرفة /
  موقع تمليك / ميزانية الشهر / الجيم (meyer-gym-year.pages.dev) / الإعدادات / ستوديو تمليك
- الصفحات أغلفة iframe حوالين /apps/* (tasks, sales, khalwa, invest...)
- صفحة المهام /apps/tasks كبيرة (183KB): مهام + قراءة الرود ماب
  - /data/reading-days.json: خطة قراءة 666 يوم (سيلز لحد يوم 531، استثمار لحد 134)،
    كتب بصفحات وفصول وكويزات، قواعد carry-over وgate لكل تراك لوحده
  - صور صفحات الكتب بتتخزن في الكاش أول ما اليوم يفتح
  - localStorage للتقدم والطابور، ومزامنة عبر /api/notebook/ وmeyer-sync.mayerhamdii.workers.dev
- APIs باينة من الصفحات العامة: /api/notebook/ و/api/notebook/bootstrap و/api/px/reg
  و/api/gemini/status (صفحة الإعدادات: مفتاح جيميناي والاتصالات)
- إشعارات عبر notif.js وتحديث ذاتي عبر update.js

## إيه اللي يتعاد استخدامه لبناء APK جديد بديزاين Meyer Notebook + كتب الرود ماب
- الهوية جاهزة ومتقاسة: أسود #070B0E/#0F161C + بيبي بلو #8EB4F0/#96BDF6 + Cairo + RTL
  وكروت مدورة وحدود رفيعة — نفس لغة النوت بوك والويب أب
- نمط البناء نفسه: نيتف جافا خفيف من غير مكتبات، أو WebView/PWA مغلفة؛
  النوت بوك أثبت إن APK بـ 71KB يقدر يعيش لوحده
- خطة القراءة موجودة أصلاً كداتا (reading-days.json) وتقدر تتحط جوه الـ APK
  مع صور صفحات الكتب، فيشتغل أوفلاين بالكامل من غير سيرفر
- آلية الربط بكود 6 أرقام + توكن مشفر جاهزة كتصميم لو عايز مزامنة بعدين

## اللي ناقص
- سورس المشاريع الأصلي مش موجود (الـ APK بيتفك لفهمه وإعادة بنائه، مش بيرجع المشروع)
- دخول Cloudflare (meyer-app / tamleek-data-app / meyer-sync worker) لسه مش متحقق منه،
  والباسورد منسي — والمستخدم قرر يستنى سورس Instinct الأول
- Turso: وجوده نفسه لسه مش مؤكد، ومفيش أي أثر له في الـ APKs ولا الصفحات العامة
- كتب الرود ماب نفسها: المستخدم هيبعتها النهاردة
- مفتاح توقيع الـ APK الأصلي مش معانا، فالنسخة الجديدة هتتوقع بمفتاح جديد
  (تثبيت جديد، مش تحديث فوق القديم)
