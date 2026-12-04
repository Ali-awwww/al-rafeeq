# LAUNCH-SEQUENCE.md — خطوات يوم إطلاق الرفيق v1.0.0

> **خطوات فقط — لا يُنفَّذ أي شيء منها في مرحلة البناء.**
> هذا الملف هو أمر التنفيذ ليوم الإطلاق. كل خطوة لها تحقق؛ لا تُتجاوز
> خطوة فشل تحققها. المسؤول عن التنفيذ: المنسق مع الوالد (خطوات Supabase
> في SQL Editor)، والباني (ملف الزرع)، والناشر (إحالة Sibaq).
>
> القرار الحاكم: Q1-(ii) — المشروع القديم `jobugefmtkuoboyfhmjq` ببيانات
> نظيفة. إعادة الضبط (Elo 1200، متصدرون فارغون، أسئلة مزروعة من جديد)
> تحدث **يوم الإطلاق فقط**، عندما يتقاعد Sibaq — أبداً قبله.

## الخطوة 0 — الشروط المسبقة (قبل يوم الإطلاق)

- [ ] الرفيق v1.0.0 مبني ومُراجَع ومختبر، والـ APK جاهز للنشر.
- [ ] موافقة علي الصريحة على الإطلاق وعلى محتوى المشكاة (المسودة).
- [ ] وصول حي إلى Supabase SQL Editor لمشروع `jobugefmtkuoboyfhmjq`
      (حساب المالك — R1 في BUILD كان محظوراً بصلاحيات؛ يُحل قبل الإطلاق).
- [ ] Sibaq v1.5.19 ما زال يعمل حياً ببياناته حتى هذه اللحظة.

## الخطوة 1 — نسخة احتياطية (قبل أي تغيير)

1. من لوحة Supabase: خذ نسخة احتياطية / لقطة (snapshot) للمشروع.
2. صدّر نسخة من الجداول الأربعة + `questions` (CSV أو pg_dump) إلى
   مكان آمن، وسجّل مكانها.
3. **التحقق:** النسخة موجودة وقابلة للقراءة. بلا نسخة، لا متابعة —
   إعادة الضبط في الخطوة 5 لا رجعة فيها.

## الخطوة 2 — التقاط العدّادات الحية (R1 — قبل أي تغيير)

نفّذ في SQL Editor وسجّل المخرجات حرفياً في سجل الإطلاق:

```sql
-- (أ) العدّ الحاسم — يحسم نزاع 502 / 965 / 865:
SELECT count(*) FROM questions WHERE is_active = true;
-- (ب) كل سياسات الجداول الأربعة مع تعبيراتها (البند 434):
SELECT policyname, tablename, cmd, roles, qual, with_check
  FROM pg_policies
  WHERE tablename IN ('rooms', 'matches', 'results', 'profiles')
  ORDER BY tablename, policyname;
-- (ج) RLS مفعّلة على الجداول الأربعة:
SELECT relname, relrowsecurity AS rls_enabled, relforcerowsecurity AS rls_forced
  FROM pg_class
  WHERE oid IN ('public.rooms'::regclass, 'public.matches'::regclass,
                'public.results'::regclass, 'public.profiles'::regclass)
  ORDER BY relname;
-- (د) تعريف عرض leaderboard الحي:
SELECT pg_get_viewdef('public.leaderboard'::regclass, true);
-- (هـ) عدّادات البيانات التي ستُمسح:
SELECT (SELECT count(*) FROM profiles) AS profiles_rows,
       (SELECT count(*) FROM matches)  AS matches_rows,
       (SELECT count(*) FROM rooms)    AS rooms_rows,
       (SELECT count(*) FROM results)  AS results_rows;
-- (و) نوع عمود questions.id — يطابق QuizQuestion.id في العميل:
--    إن كان bigint فالعميل يفكّه Long؛ إن كان uuid/text فالعميل يفكّه
--    String. سجّل النوع حرفياً قبل أول مباراة (F15 — خطر فك ترميز).
SELECT column_name, data_type, udt_name
  FROM information_schema.columns
  WHERE table_schema = 'public' AND table_name = 'questions'
    AND column_name IN ('id', 'is_active', 'difficulty');
-- (ز) وجود عمود matches.current_question_index (المطابقة تعتمد عليه):
SELECT column_name, data_type
  FROM information_schema.columns
  WHERE table_schema = 'public' AND table_name = 'matches'
    AND column_name = 'current_question_index';
-- (ح) منع التطبيق المزدوج لـ Elo (QA F11 — قبل أول مباراة حقيقية):
--    1) الدالة موجودة؟ 2) جدول elo_applied موجود؟ 3) نفّذ تطبيقاً
--    تجريبياً على مباراة اختبار مرتين متتاليتين وتأكد أن النقاط
--    لم تتغير في المرة الثانية.
SELECT proname FROM pg_proc WHERE proname = 'apply_match_elo';
SELECT to_regclass('public.elo_applied') AS elo_applied_table;
```

**التحقق:** (أ) عدد واحد محدد؛ (ب) سياسة `matches` UPDATE نصها مسجّل
حرفياً (لا يُبنى عليها شيء إن كانت غير المتوقعة — أوقف وبلّغ المنسق)؛
(ج) RLS = true في الجداول الأربعة؛ (د) تعريف العرض يطابق السجل
(10 أعمدة، الترتيب نقاط ↓ ثم انتصارات ↓)؛ (و) نوع `questions.id`
مسجّل ويطابق نوع `QuizQuestion.id` في العميل (Long مقابل bigint، أو
String مقابل uuid/text) — أي عدم تطابق يوقف الإطلاق حتى يُصحَّح العميل؛
(ز) عمود `current_question_index` موجود في `matches` (بدونه لا تعمل
المباراة الحية)؛ (ح) `apply_match_elo` موجودة و`elo_applied` موجود
والتطبيق التجريبي المزدوج لم يغيّر النقاط في المرة الثانية — إن غيّرها،
أوقف وبلّغ المنسق قبل أي مباراة حقيقية.

## الخطوة 3 — تطبيق تكييف المخطط (001)

1. نفّذ `001-rafeeq-v1-schema.sql` — البيان الوحيد الفعلي هو فهرس
   `rooms_random_waiting_idx` (يُنفَّذ وحده، خارج معاملة، لأنه
   `CONCURRENTLY`). بقية الملف توثيق.
2. **التحقق:** `SELECT indexname FROM pg_indexes WHERE tablename='rooms';`
   — الفهرس موجود. وإن وُجد فهرس مكافئ مسبقاً، يُتخطى البيان ويُسجَّل.

## الخطوة 4 — إعادة زرع الأسئلة

1. جهّز ملف الزرع الجديد (من الباني): أسئلة الرفيق كاملة، بعد العدّ
   الحي من الخطوة 2 — لا يُزرع أي سؤال قبل هذه الخطوة.
2. طبّق الزرع (INSERT) في SQL Editor.
3. **التحقق:** `SELECT count(*) FROM questions WHERE is_active = true;`
   — يساوي عدد أسئلة ملف الزرع تماماً. أي فرق: أوقف وبلّغ المنسق.

## الخطوة 5 — إعادة ضبط بيانات المسابقة

1. نفّذ `RESET-DATA-AT-LAUNCH.sql` كاملاً (مرة واحدة).
2. **التحقق** (استعلامات التحقق في آخر الملف): results وmatches وrooms
   وelo_applied كلها 0؛ كل profiles على rating=1200 وtotal_score=0.
   أي رقم غير صفر: أوقف وبلّغ المنسق قبل المتابعة.
3. **التحقق من العرض:** `SELECT * FROM leaderboard LIMIT 5;` — فارغ.

## الخطوة 6 — إطلاق الرفيق v1.0.0

1. انشر إصدار الرفيق v1.0.0 (GitHub Release + APK موقّع + المعرض).
2. اختبر من التطبيق المنشور: دخول Google يعمل؛ إنشاء غرفة صديق يعمل؛
   مطابقة عشوائية تجد غرفة؛ المتصدرون فارغون؛ الحملة محلية تعمل.
3. **التحقق:** مباراة صديق كاملة تنتهي وتُحفظ نتيجتها وElo يُحدَّث
   (لاعبان حقيقيان، أو لاعب + مراجعة السجلات).

## الخطوة 7 — إحالة Sibaq

1. حدّث المعرض: الرفيق هو التطبيق الحالي للمسابقة؛ Sibaq مُحال.
2. أوقف أي إعلان أو رابط تثبيت لـ Sibaq؛ أرشف المستودع إن قرر علي ذلك.
3. أبلغ المستخدمين داخل Sibaq (إن وُجدت قناة) أن الرفيق هو الخليفة
   وأن بيانات المسابقة بدأت من جديد.
4. **لا تحذف** مشروع Supabase ولا بيانات Sibaq القديمة من النسخة
   الاحتياطية (خطوة 1) — الحذف غير مطلوب، والنسخة مرجع.

## ما بعد الإطلاق (اليوم نفسه)

- سجّل في سجل الإطلاق: العدّادات قبل/بعد، نص سياسة `matches`، عدد
  الأسئلة المزروعة، نتيجة اختبار المباراة، ورابط إصدار الرفيق.
- أي خطوة فشلت ولم تُستدرك: يُبلَّغ المنسق فوراً، ولا يُعاد تنفيذ
  `RESET-DATA-AT-LAUNCH.sql` مرة ثانية دون مراجعة (هو idempotent
  على بيانات فارغة، لكن إعادة تنفيذه بعد بدء لعب حقيقي تمسح لعباً جديداً).
