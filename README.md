# FocusNet — نت التطبيق الحالي

تطبيق أندرويد محلي وخفيف (Kotlin + Jetpack Compose + Material 3) مصمم خصيصاً لهاتف **OnePlus 12 (Android 15/16/17)**، يعمل على حجب الإنترنت عن **جميع التطبيقات افتراضياً** عبر خدمة VPN محلية (Blackhole VpnService) ويسمح بالإنترنت **فقط للتطبيق المفتوح حالياً في الواجهة الأمامية** (بالإضافة إلى أي تطبيقات تستثنيها يدوياً). بمجرد الخروج إلى الشاشة الرئيسية أو إطفاء الشاشة، يُقطع الإنترنت فوراً عن كل التطبيقات.

A lightweight standalone Native Android app (Kotlin + Jetpack Compose + Material 3) tailored for **OnePlus 12 (Android 15/16/17)**. FocusNet blocks internet access for all apps by default via a local Blackhole `VpnService` and dynamically allows internet **only** for the currently active foreground app (plus explicitly whitelisted apps). Exiting to the Home Launcher or turning off the screen immediately cuts off internet access.

---

## المميزات / Features

- **حجب محلي بدون روت / No Root Required**: يستخدم `VpnService` محلياً (IPv4 + IPv6 Blackhole TUN) بدون خوادم خارجية.
- **مراقبة ذكية للتطبيق الحالي / Smart Foreground Detection**: يتجاهل شريط الإشعارات ولوحة المفاتيح (SystemUI / Oplus SystemUI / IME) حتى لا ينقطع الاتصال عند سحب الإشعارات أو الكتابة.
- **قطع فوري عند إطفاء الشاشة / Instant Screen-Off Block**: يوقف الإنترنت ويعلق الفحص مؤقتاً عند إطفاء الشاشة لتوفير البطارية.
- **واجهة عربية كاملة (RTL) + زر وصول سريع (Quick Settings Tile)**: وضع ليلي ونهاري، قائمة استثناءات مع بحث فوري، ومساعد صلاحيات مخصص لـ OnePlus (ColorOS / OxygenOS).

---

## البناء المحلي / Local Build

**Build Matrix**: Kotlin `2.0.20` · AGP `8.5.2` · Gradle `8.7` · JDK `17` (Temurin) · `compileSdk 35` / `minSdk 24`

```bash
chmod +x ./gradlew
./gradlew assembleDebug
```

ستجد ملف الـ APK الناتج في:
`app/build/outputs/apk/debug/app-debug.apk`

---

## تحميل الـ APK من GitHub Actions / Cloud APK Downloads

عند الدفع إلى فرع `main` أو التشغيل اليدوي (`workflow_dispatch`)، يقوم سير العمل [`.github/workflows/build-apk.yml`](.github/workflows/build-apk.yml) ببناء التطبيق تلقائياً:

1. افتح تبويب **Actions** في مستودع GitHub.
2. اختر أحدث تشغيل ناجح لـ **Build FocusNet APK**.
3. من قسم **Artifacts** بالأسفل، قم بتحميل **`focusnet-apks`** الذي يحتوي على:
   - `FocusNet-debug.apk` (جاهز للتثبيت المباشر)
   - `FocusNet-release.apk` (يُبنى تلقائياً فقط إذا أضفت أسرار التوقيع أدناه)
   - `SHA256SUMS.txt` للتحقق من سلامة الملفات

### تفعيل توقيع نسخة Release (اختياري) / Optional Release Signing

لتمكين بناء `FocusNet-release.apk` الموقّع، أضف هذه الأسرار في **Settings → Secrets and variables → Actions**:

| Secret | الوصف / Description |
| :--- | :--- |
| `KEYSTORE_BASE64` | ملف الـ `.jks` أو `.keystore` مشفّراً بـ Base64 (`base64 -w 0 release.jks`) |
| `KEYSTORE_PASSWORD` | كلمة مرور ملف الـ Keystore |
| `KEY_ALIAS` | الاسم المستعار للمفتاح (Key Alias) |
| `KEY_PASSWORD` | كلمة مرور المفتاح (Key Password) |

> إذا لم تُضف هذه الأسرار، سيتخطى سير العمل خطوة Release بأمان ويكتفي برفع `FocusNet-debug.apk` دون أي أخطاء.
