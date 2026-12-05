# 🧩 المنصة: الخدمات والإعداد والتحديثات · The platform: services, setup, updates

Albrhi Home لم يعد تطبيقًا ثابتًا يفرض كل وظائفه: هو منصة تعرض لكل تلفزيون ما يناسبه. · Albrhi Home is no longer a fixed app that forces every feature on everyone: it is a platform that shows each TV only what fits it.

## العربي

### الطبقات
```
الشاشات (Home, Quick settings, Setup)         ← تسأل فقط، ولا تكتشف شيئًا بنفسها
        │
Registry  ←  Module (لمبات، مكيف، صلاة، مباريات، طقس، AirPlay، عرض HDMI)
        │            كل وحدة: supported · linked · enabled · healthy
Caps (قدرات الجهاز)      Settings/Migrations      Updater
        │
Platform (محوّل المنصة): AndroidTv عام ← Tcl …   كل ما يخص الشركة المصنّعة هنا فقط
```
- **`Registry`** هي الجهة الوحيدة التي تعرف حالة كل خدمة. الواجهة تسأل `Registry.show(ctx, "lights")` فقط.
- **`ServiceState`** خمس حالات لا تختلط: **غير مدعومة** (الجهاز لا يستطيع) · **تحتاج ربطًا** · **جاهزة** · **معطّلة** (قرار المستخدم) · **غير متاحة مؤقتًا** (عطل اتصال). تُشتق من أربع حقائق منفصلة وتُختبر بوحدات اختبار.
- **`Caps`** يكتشف الجهاز مرة واحدة: الشركة والموديل والنظام والدقة والذاكرة وHDMI-CEC وAirPlay. وملف الأداء: جهاز بذاكرة أقل من 3 GB بمعالج 32 بت يُعدّ «خفيفًا» فتُقصَّر حركاته.
- **`Platform`** يعزل كل ما يختلف بين الشركات (صف تطبيقات الشركة، تطبيق التلفزيون المباشر، AirPlay، زر الإعدادات). دعم شركة جديدة = صنف فرعي واحد. وهكذا تدخل منصات مثل Tizen وwebOS لاحقًا بدون لمس الـ Core.
- **الوحدات داخل التطبيق نفسه (وقت البناء)**: لا تُحمَّل أكواد من الإنترنت. إضافة خدمة (كاميرا، ستائر، حساسات) = وحدة جديدة تُسجَّل في `Registry`.

### ما الذي يراه المستخدم؟
- **لا أقسام فارغة:** بدون لمبات مربوطة لا يظهر صف المشاهد ولا شريحة الإضاءة. بدون رمز مكيف لا يظهر المكيف. تعطيل خدمة يخفيها فورًا ويوقف أوامرها (أزرار الريموت، روتين PS5، إطفاء الإضاءة مع التلفزيون)، ويبقى ربطها محفوظًا.
- **الإعدادات السريعة ← الخدمات:** كل خدمة يدعمها تلفزيونك، بمفتاح تفعيل، وحالتها بالكلمات، وما يحتاج ربطًا يفتح صفحة ربطه.
- **أول تشغيل:** إعداد كامل من ثماني صفحات: ① الجهاز (ما اكتُشف) ② الصلاحيات ③ المظهر (التصميم، السمة، صفوف التطبيقات، حواف الشاشة) ④ تفاصيل الشاشة الرئيسية (الاسم في التحية، 24 ساعة، الهجري، الدوك الذكي) ⑤ الخدمات ⑥ إعداد الخدمات التي اخترتها (طريقة حساب الصلاة والتنبيه…) ⑦ التحديثات ⑧ ملخص. كله قابل للتخطي، ويُعاد من الخدمات. التحديث فوق نسخة قديمة **لا يطلب الإعداد** (يُعدّ منتهيًا تلقائيًا).
- **الإعدادات** تُحفظ في تخزين التطبيق وتبقى بعد كل تحديث. `Migrations` يرحّلها عند تغيّر شكلها. النسخة الاحتياطية (`layout.json`) تشمل الآن حالة الخدمات، والأسرار (رمز المكيف) لا تدخلها أبدًا.

### يعمل بجانب واجهة Google أيضًا
Albrhi Home يظهر كتطبيق عادي (بأيقونة وشعار) في صف **تطبيقاتك** داخل واجهة Google TV الأصلية ويُفتح منها بدون أي تعديل على النظام، وزر Home يرجعك لواجهة Google. جعله الرئيسية خيار منفصل في الأسفل.

### الشاشة الرئيسية الأساسية (واجهة Google وزر الاسترجاع)
الإعدادات السريعة ← **الشاشة الرئيسية**: تعرض من يرد الآن على زر Home، وفيها **«اجعل Albrhi Home الرئيسية»** (يُعطَّل لانشر Google بـ`pm disable-user`، ولا يُحذف شيء) و**«استرجاع كل شيء للأصل»** (يُفعَّل لانشر Google ويُمسح اختيارنا). كل زر يسبقه تأكيد، وبعد "اجعلها الرئيسية" يُفحص الناتج، **وإن لم تصبح هي الرئيسية يتراجع التطبيق تلقائيًا** فلا يبقى زر Home بلا مجيب (لانشر Android الاحتياطي لا يُمس). وفي شاشة الطوارئ (لو انهار التطبيق ثلاث مرات) زر «استرجاع واجهة Google تلقائيًا».
**كيف؟** تعطيل تطبيق آخر يحتاج صلاحية الشل، فيطلب التطبيق من تلفزيونك نفسه (خدمة ADB على 127.0.0.1:5555، بعميل ADB صغير مكتوب داخل التطبيق `Adb.java`) تنفيذ أوامر ثابتة فقط. أول مرة يعرض التلفزيون مربع «هل تريد السماح بتصحيح USB؟» لمفتاح التطبيق: اختر «السماح دائمًا». لازم **تصحيح USB** مفعّلًا في خيارات المطوّر. المفتاح محفوظ في مجلد التطبيق الخاص، وللإلغاء: خيارات المطوّر ← «إلغاء تراخيص تصحيح USB». الأوامر المسموحة فقط: `pm disable-user/enable` على لانشرات Google المعروفة (`launcherx`, `tvlauncher`, `leanbacklauncher` وشاشة الإعداد الأولي عند الحاجة)، و`cmd package set-home-activity`، و`pm clear-package-preferred-activities`، وضغطة Home.

### الصلاحيات
الإعدادات السريعة ← **الصلاحيات**: كل ما يحتاجه التطبيق (الظهور فوق التطبيقات، تثبيت التطبيقات، خدمة أزرار الريموت، التنبيهات الدقيقة، آخر التطبيقات المستخدمة، إشعار الخدمة، اسم الشبكة) بحالته وما يتعطل بدونه، والضغط على السطر الناقص يفتح شاشة النظام التي تمنحه. وزر **«فعّل كل الناقص تلقائيًا»** (من 1.0.4) يجعل التطبيق يمنح نفسه كل الناقص بنفسه عبر خدمة ADB في تلفزيونك (مرة واحدة تقبل فيها مربع «السماح بتصحيح USB»، وتصحيح USB نفسه تفعّله أنت من خيارات المطوّر)، بأوامر ثابتة فقط: `appops set` و`pm grant` لحزمة التطبيق نفسه وللصلاحيات المعروفة. بهذا يكتمل التثبيت من التلفزيون وحده. التثبيت من التلفزيون وحده يترك بعضها مغلقًا، لذلك هي الخطوة الثانية في الإعداد الأولي. وإن لم يكن في تلفزيونك شاشة لإذن ما، يعرض التطبيق أمر `adb` الذي يمنحه من الكمبيوتر.

### التحديثات (OTA) من GitHub Releases
```
الإعدادات السريعة ← التحديثات
  GitHub API → أحدث إصدار بوسم tv-vX.Y.Z في قناتك (مستقر أو تجريبي)
  → manifest.json في الإصدار (الإصدار، versionCode، minSdk، SHA-256، الحجم، الملاحظات، mandatory)
  → تنزيل الـ APK → تحقق → تثبيت بتأكيدك
```
**قبل التثبيت يجب أن يمر الملف بكل هذا:** رابط من هذا المستودع فقط وبـ https · بصمة SHA-256 والحجم مطابقان للبيان · نفس اسم الحزمة · نفس versionCode المعلن · لا يطلب Android أحدث من جهازك · **موقّع بنفس شهادة التطبيق المثبّت**. وAndroid نفسه يرفض أي ملف بتوقيع مختلف، فلا يكفي أن يكون الملف على GitHub. لا يُنزَّل شيء قبل قراءة البيان، ولا يُثبَّت ملف ناقص (يُحفظ كـ `.part` ثم يُتحقق منه ويُعاد تسميته).

- **متى يتحقق؟** بعد تشغيل الخدمة بـ 90 ثانية، ثم كل 12 ساعة، وعند عودة الشبكة، وعند فتح الرئيسية (كلها بحد أدنى 12 ساعة بين فحصين). بدون إنترنت يستمر التطبيق بالعمل بلا أي رسالة.
- **التنزيل التلقائي** (مفعّل افتراضيًا) ينزّل ويتحقق في الخلفية ثم يعرض بطاقة صغيرة «تحديث جديد» مرة واحدة لكل إصدار. **التثبيت بتأكيدك**: Android يسمح بالتثبيت الصامت فقط لتطبيق ثبّت نفسه (Android 12+)، وغير ذلك يسأل مرة واحدة على التلفزيون. الصفحة تقول لك أيهما ينطبق.
- **القناة:** المستقر افتراضيًا. التجريبي (Beta) يشمل الإصدارات ذات اللاحقة `-beta.N` (تُنشر كـ pre-release).
- **التحديث المطلوب (`mandatory`)** لا يُفرض صامتًا (غير ممكن بدون صلاحيات النظام): تبقى البطاقة تذكّرك عند كل فتح للرئيسية حتى يُثبَّت.
- **لا رجوع من داخل التطبيق:** Android لا يسمح بتثبيت إصدار أقدم فوق أحدث بدون حذف. لذلك تُرحَّل الإعدادات بحيث يقرؤها الإصدار الأقدم، وأي خلل يُصلَح بإصدار أحدث. وشاشة الطوارئ (`CrashGuard`) تحمي التشغيل.
- لا توجد في التطبيق أي مفاتيح أو توكنات GitHub: القراءة عامة بدون تسجيل.

### نشر إصدار (للمطوّر)
```bash
cd google-tv/albrhi-widget
echo "1.0.1" > VERSION                      # x.y.z   (أو 1.1.0-beta.1 للتجريبي)
# اكتب ملاحظاتك: release-notes/1.0.1.txt (سطر لكل تغيير)
./release.sh                                # تجربة جافة: اختبارات + بناء + dist/ (لا ينشر شيئًا)
./release.sh --publish                      # بعد كتابة yes: ينشئ الإصدار tv-v1.0.1 على GitHub
```
- يُوقَّع الإصدار **على جهازك** بـ `debug.keystore` (المفتاح لا يغادر جهازك ولا يدخل GitHub). **نفس المفتاح لكل إصدار**، وإلا يرفض Android التحديث. احتفظ بنسخة خاصة منه.
- GitHub Actions (`.github/workflows/ci.yml`) يشغّل الاختبارات والبناء عند كل push ويتحقق أن الـ APK يحمل رقم `VERSION`. النشر نفسه يدوي عمدًا.
- الاختبارات: `./tests.sh` (بدون مكتبات): الإصدارات، حالات الخدمات، قرارات التحديث وروابطه الموثوقة، وحسابات الصلاة.

### التثبيت
- **الكمبيوتر:** `google-tv/install.sh <ip:port>` ينزّل آخر إصدار ويتحقق من بصمته ويثبّته بجانب واجهتك ويمنحه صلاحياته (لا يجعله الشاشة الرئيسية ولا يعطّل شيئًا). `--accessibility` اختياري.
- **التلفزيون فقط:** تطبيق Downloader + رابط الـ APK (تعرضه [صفحة التثبيت](https://ibrahim2100.github.io/smart-tv-mods/) في GitHub Pages مع QR).
- المتصفح لا يستطيع تنفيذ ADB: لا وعد بتثبيت بنقرة. وصلاحيات مثل `WRITE_SECURE_SETTINGS` لا يمنحها إلا ADB مرة واحدة.
- تلفزيونات بعينها (TCL، Haier) لها حزم استرجاع في `albrhi-tv-restore/`.

---

## English

### Layers
The screens only ask; they never probe anything. **`Registry`** is the one place that knows each service's state; every **`Module`** (lights, AC, prayer, sports, weather, AirPlay, HDMI offer) says whether the device **supports** it, whether it is **linked**, whether the user **enabled** it, and whether it is **healthy**. **`ServiceState`** keeps five states apart: *unsupported* · *needs linking* · *ready* · *disabled by you* · *temporarily unavailable*. **`Caps`** finds what the TV can do once (maker, model, Android, screen, RAM, CEC, AirPlay) and sets a light performance profile on small TVs. **`Platform`** isolates everything brand-specific (the maker's app row, the Live TV app, AirPlay, the settings key): a new brand is one subclass, and Tizen or webOS can come later without touching the Core. Modules are compiled into the app (no code is downloaded); a future camera or curtain service is one more module registered in `Registry`.

### What the user sees
No empty sections: with no linked lights the scenes row and the lights chip are gone; with no AC token the AC is gone. Disabling a service hides it at once and stops its commands (remote buttons, the PS5 routine, lights-off-with-TV) while its link stays. Quick settings → **Services** lists every service your TV supports, with a switch and its state in words. First run: a full eight-page setup (device, permissions, look, home details, services, how each chosen service behaves, updates, summary), all skippable and repeatable from Services; an app updated over an old install never asks. Settings survive updates (`Migrations`), and the layout backup now includes which services are on; secrets (the AC token) never enter it.

### Also works beside Google's launcher
Albrhi Home appears as a normal app (with an icon and a banner) in the **Your apps** row of the stock Google TV home and opens from there with no change to the system; the Home button returns to Google's. Making it the main Home is a separate option below.

### Main Home (Google's launcher, and the restore button)
Quick settings → **Home screen** shows who answers the Home button, with **"Make Albrhi Home the main one"** (Google's launcher is switched off with `pm disable-user`; nothing is deleted) and **"Restore everything to the original"** (Google's launcher is switched on and our choice cleared). Each asks to confirm first; after "make main" the result is checked and, **if it did not become the Home, the app rolls itself back**, so the Home button is never left without an owner (Android's own fallback Home is never touched). The emergency screen (after three crashes) has a "restore Google's launcher automatically" button.
**How:** switching another app off needs the shell, so the app asks this TV's own ADB daemon (127.0.0.1:5555, through a small ADB client inside the app, `Adb.java`) to run fixed commands only. The first time, the TV shows its "Allow USB debugging?" box for the app's key: choose "Always allow". **USB debugging** must be on in Developer options. The key lives in the app's private folder; to revoke it use Developer options → "Revoke USB debugging authorizations". The only commands ever sent: `pm disable-user/enable` on the known Google launchers (`launcherx`, `tvlauncher`, `leanbacklauncher`, and the first-run screen only when it still answers Home), `cmd package set-home-activity`, `pm clear-package-preferred-activities`, and one Home key press.

### Permissions
Quick settings → **Permissions** lists everything the app needs (appear on top, install apps, the remote-button service, exact alarms, usage access, the service notification, Wi-Fi name) with its state and what stops working without it; the **"Grant everything missing"** button (1.0.4) lets the app grant itself all of them through this TV's own ADB daemon (one approval of the "Allow USB debugging?" box; USB debugging itself is switched on by you in Developer options), with fixed commands only: `appops set` and `pm grant` for the app's own package and the known permissions, so a TV-only install ends up complete; pressing a missing line opens the system screen that grants it (or, when this TV has no such screen, shows the `adb` command to run from a computer). Installing from the TV alone leaves some of these off, so this is step 2 of the first-run setup.

### Updates (OTA) from GitHub Releases
Quick settings → **Updates**. The app reads the GitHub API for the newest `tv-vX.Y.Z` release in your channel (stable, or beta with `-beta.N`), reads that release's `manifest.json` (version, versionCode, minSdk, SHA-256, size, notes, mandatory), downloads the APK, verifies it, and installs it with your confirmation. **An update must pass all of this first:** a https link inside this repository · SHA-256 and size match the manifest · same package · the announced versionCode · not asking for a newer Android than yours · **signed by the same certificate as the installed app** (Android also refuses any other signature, so a file on GitHub alone is never enough). Nothing is installed from a partial download (`.part`, verified, then renamed).
Checks: 90 s after the service starts, every 12 h, when the network returns, and when the home opens (never twice within 12 h); offline, the app just keeps working. Auto-download is on by default and shows one small "new update" card per version; **installing asks you** (Android only allows a silent update for an app that installed itself, on Android 12+; otherwise it asks once on the TV; the page says which applies). A **mandatory** update cannot be forced silently; its card keeps coming back until installed. There is no in-app rollback (Android refuses installing an older version over a newer one), so settings are migrated forward-compatibly and problems are fixed by a newer release; `CrashGuard` protects startup. No GitHub tokens or secrets are in the app.

### Publishing (developer)
`echo 1.0.1 > VERSION`, write `release-notes/1.0.1.txt`, run `./release.sh` (dry run: tests + build + `dist/`), then `./release.sh --publish` (asks "yes", creates the GitHub release). It is signed **on your computer** with your `debug.keystore`: the key never goes to GitHub, and **the same key must sign every release**. GitHub Actions runs the tests and the build on every push; publishing is manual on purpose. Tests: `./tests.sh`.

### Installing
**Computer:** `google-tv/install.sh <ip:port>` (downloads the newest release, checks its SHA-256, installs it beside your launcher, grants its permissions; it does not make it your Home). **TV only:** Downloader + the APK link (shown by the [install page](https://ibrahim2100.github.io/smart-tv-mods/) with a QR). A browser cannot run ADB, so there is no one-click install, and permissions like `WRITE_SECURE_SETTINGS` can only be granted through ADB once.
