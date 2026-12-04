# الرفيق (Al-Rafiq) — v1.0.0

رفيقك اليومي للصلاة والقرآن والمسابقة: مواقيت صلاة محسوبة على جهازك،
مصحف مدني بصفحات SVG، ختمة مع تتبّع، مشكاة نور يومية (آية + حديث + تأمل)،
ومسابقة قرآنية مع الأصدقاء والعالم وضد الذكاء الاصطناعي.

## ما الجديد

- مواقيت الصلاة بـ 11 طريقة حساب (رابطة العالم الإسلامي افتراضياً)، مع تنبيهات أذان وإعادة الجدولة بعد إعادة التشغيل
- المصحف المدني (604 صفحات SVG — alfurqan.online مع مرآة quran.ws)، إشارات، تفسير أونلاين، تلاوة 10 قرّاء
- الختمة: خطط 30/60/90/180/365 يوماً مع سلسلة قراءة وتقدّم الأجزاء
- مشكاة النور: 30 يوماً من الآيات والأحاديث والتأملات (المحتوى مسودة بانتظار الموافقة)
- المسابقة: غرف أصدقاء، مباراة عشوائية بتصفية تقييم، تحدٍّ يومي، حملة 50 مستوى ضد الذكاء الاصطناعي، متصدرون
- حديث اليوم وآية اليوم من بيانات مضمّنة موثّقة (صحيح البخاري وصحيح مسلم مع الأرقام)
- ودجت الصلاة القادمة، ومسح جدول شهري بالصور للمؤذن (مراجعة قبل الاعتماد)
- تسجيل الدخول للمسابقة فقط — لا تسجيل دخول لباقي التطبيق

## البناء

```bash
./gradlew assembleRelease \
  -PSUPABASE_URL="https://jobugefmtkuoboyfhmjq.supabase.co" \
  -PSUPABASE_ANON_KEY="<anon key from secrets>" \
  -PGOOGLE_CLIENT_ID="<google client id>"
```

- Kotlin 2.4.21، AGP 9.1.1، Compose BOM 2024.09.00، Room 2.7.0، Supabase Kotlin BOM 3.9.0
- minSdk 24، targetSdk 36، الإصدار 1.0.0 (versionCode 1)
- بلا Firebase وبلا google-services.json — Supabase للمسابقة فقط
- النشر عبر GitHub Actions (`.github/workflows/release.yml`) عند دفع وسم `v*`

## الإعداد عند الإطلاق

راجع `supabase/LAUNCH-SEQUENCE.md` (خطوات 0–7): فحص عدد الأسئلة الحي
وسیاسات `matches`/`results`/`profiles` في محرر SQL، ثم فهرس
`rooms_random_waiting_idx`، ثم **إعادة تعيين البيانات** في يوم الإطلاق
فقط (`RESET-DATA-AT-LAUNCH.sql` — لا يُشغَّل قبل ذلك أبداً).

## التراخيص

- خط المصحف KFGQPC Uthman Taha Naskh: مضمّن دون تعديل وفق ترخيص المجمع
  (راجع `app/src/main/res/font/FONT-LICENSE.md`)
- تسجيل الأذان المضمّن: «The Adhan - Muslim Call to Prayer - Aaqib Azeez»،
  CC BY-SA 4.0، ويكيميديا كومنز (راجع `app/src/main/res/raw/README-ADHAN.md`)
