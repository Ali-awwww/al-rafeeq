-- RESET-DATA-AT-LAUNCH.sql
-- الرفيق v1.0.0 — إعادة ضبط بيانات المسابقة يوم الإطلاق
--
-- ⛔ لا يُنفَّذ هذا الملف قبل يوم الإطلاق أبداً. تنفيذه يمسح كل بيانات
-- المسابقة الحية (مباريات Sibaq وغرفها ونتائجها وتصنيفات لاعبيها).
-- Sibaq يبقى يعمل ببياناته حتى إطلاق الرفيق — القرار Q1-(ii).
--
-- يُنفَّذ فقط ضمن خطوات LAUNCH-SEQUENCE.md، بعد نسخة احتياطية
-- (خطوة 1) وبعد التقاط العدّادات الحية (خطوة 2).
-- يُنفَّذ في Supabase SQL Editor بدور ي bypasses RLS (مالك المشروع)
-- — سياسات RLS تمنع هذه الحذوفات من العميل، وهذا مقصود.
--
-- ترتيب الحذف يحترم المفاتيح الخارجية: results ← matches ← rooms،
-- ثم elo_applied، ثم إعادة ضبط profiles. لا يُحذف أي صف من auth.users
-- (حسابات Google تبقى؛ اللاعبون يدخلون الرفيق بالحساب نفسه).

BEGIN;

-- 1) نتائج المباريات (الأصغر — تُحذف أولاً).
DELETE FROM public.results;

-- 2) المباريات (بكل حالاتها: playing / finished / expired).
DELETE FROM public.matches;

-- 3) الغرف (بكل أوضاعها: random / friend / async / daily).
DELETE FROM public.rooms;

-- 4) سجل تطبيق Elo (حارس عدم التكرار) — يفرغ مع المباريات.
DELETE FROM public.elo_applied;

-- 5) إعادة ضبط كل لاعب: Elo 1200 والعدادات صفراً.
--    لا يُحذف صف profiles نفسه (id = auth.uid() يبقى للربط بالدخول).
UPDATE public.profiles
   SET rating = 1200,
       total_score = 0,
       games_played = 0,
       games_won = 0,
       best_streak = 0;

-- 6) الأسئلة: لا تُمسح هنا. إعادة الزرع خطوة مستقلة في
--    LAUNCH-SEQUENCE.md (خطوة 4) بعد التقاط العدّ الحي،
--    وتُنفَّذ بملف زرع منفصل يُجهَّز يوم الإطلاق — لا يوجد ملف
--    زرع في هذا المجلد اليوم، ولا يُزرع شيء قبل الإطلاق.

COMMIT;

-- ============================================================
-- تحقق بعد التنفيذ (قراءة فقط — سجّل مخرجاتها في سجل الإطلاق)
-- ============================================================
-- SELECT (SELECT count(*) FROM public.results)  AS results_rows,
--        (SELECT count(*) FROM public.matches)  AS matches_rows,
--        (SELECT count(*) FROM public.rooms)    AS rooms_rows,
--        (SELECT count(*) FROM public.elo_applied) AS elo_applied_rows,
--        (SELECT count(*) FROM public.profiles WHERE rating <> 1200) AS profiles_not_1200,
--        (SELECT count(*) FROM public.profiles WHERE total_score <> 0) AS profiles_with_score;
--   المتوقع: كلها 0. أي رقم غير صفر: أوقف وبلّغ المنسق قبل المتابعة.
-- SELECT count(*) FROM public.questions WHERE is_active = true;
--   المتوقع: العدد الجديد بعد إعادة الزرع (خطوة 4) — لا يُقارن بالقديم.
