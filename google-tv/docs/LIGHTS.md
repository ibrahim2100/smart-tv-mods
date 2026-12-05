# 💡 الإضاءة الذكية (Smart Life / Tuya) من التلفزيون · Smart lights from the TV

![lights panel](screenshots/poster-lights.jpg) ![home chip](screenshots/poster-home.jpg)

## العربي

> **المشاهد في الواجهة الجديدة:** أربعة أزرار دائرية في الرئيسية تُبنى من لمباتك المربوطة: **مضيء** (الكل ما عدا اللمبة اليدوية/الصفراء)، **هادئ** (اللمبات التي في اسمها «صغير» فقط)، **نوم** (يطفئ الكل ويبقي اليدوية)، **إطفاء الكل**. التفصيل: [POSTER.md](POSTER.md).

تتحكم بسويتشات **Smart Life / Tuya** من لانشر Albrhi Home (مجرّب على TCL).

**كيف يتصل:** يجرّب أولًا **البروتوكول المحلي** (3.3 على TCP 6668): سريع وبلا إنترنت. وإن تعذّر الوصول للسويتش (مثل جهاز خلف mesh) ينتقل تلقائيًا إلى **سحابة Tuya**. لا يعتمد على Alexa.

**ما فيه**
- لوحة «الإضاءة» في الإعدادات السريعة: بلاطة لكل زر وحالته (شغّالة/مطفأة)، وروتين.
- رقاقة «الإضاءة 1/3» في الشاشة الرئيسية بجانب مداخل HDMI (تفتح اللوحة).
- روتين جاهز: «إطفاء كل الإضاءة» و«تشغيل كل الإضاءة»، ومشاهد مخصصة (مثل «PS5»).
- **زر ريموت بضغطة وضغطتين:** من «أزرار الريموت» ثم الزر ثم «ضغطتان سريعتان». أهداف: قلب/تشغيل/إطفاء أي زر، أو روتين.
- **إطفاء الإضاءة مع إطفاء التلفزيون** (مفتاح في اللوحة، مفعّل افتراضيًا).
- **إضاءة «يدوية»:** زر لا يدخل في أي روتين ولا يُطفأ مع التلفزيون ولا يظهر لأزرار الريموت، من اللوحة فقط.
- مشهد PS5 يُشغَّل عند فتح مدخل PS5 من الشاشة الرئيسية.

**الإعداد (مرة واحدة)**
1. افتح https://iot.tuya.com وأنشئ مشروعًا (Smart Home)، فعّل APIs: IoT Core وAuthorization Token Management وSmart Home Basic Service، وصِل حساب Smart Life من Devices ← Link App Account (QR).
2. شغّل `python3 google-tv/tools/tuya-keys.py` وأدخل Access ID وAccess Secret (الثاني يُكتب مخفيًا). يحفظ ملفين خاصين خارج المستودع في `~/.albrhi/` بصلاحيات 600.
3. أرسلهما للتلفزيون: `./albrhi-tv-restore/tcl-lights.sh <ip:port> push` (يستورد الملف ثم يحذفه من التلفزيون).
4. **لا تضع هذه الملفات في git ولا ترسلها لأحد.** نسخة احتياطية مشفّرة: `./albrhi-tv-restore/tcl-lights.sh backup`.

**تخصيص:** افتح `~/.albrhi/lights-import.json` وعدّل: `gangs[].name` لتسمية الأزرار، `gangs[].manual: true` لجعل زر يدويًا، و`routines` لمشاهد مخصصة: `{"name":"…","actions":[{"dev":"<id>","dp":"1","on":false}]}`. ثم `push` من جديد.

**أعطال شائعة**
- الأزرار الخاصة بالريموت لا تعمل بعد تحديث التطبيق: `./albrhi-tv-restore/tcl-rebind.sh <ip:port>` (والتطبيق يعيد ربطها وحده في الدقائق الأولى بعد تشغيله لو مُنح `WRITE_SECURE_SETTINGS`).
- سويتش لا يرد محليًا: غالبًا عزل أجهزة في mesh. السحابة تغطيه.

## English

> **Scenes on the new home:** four round buttons built from your linked bulbs: **Bright** (all but the manual/yellow bulb), **Calm** (only bulbs with "صغير" in their name), **Sleep** (everything off but the manual one) and **All off**. Details: [POSTER.md](POSTER.md).

Controls **Smart Life / Tuya** switches from the Albrhi Home launcher (tested on a TCL TV).

**How it connects:** **local protocol first** (3.3 on TCP 6668: fast, no internet); if a switch cannot be reached on the LAN (for example behind a mesh node) it falls back to **Tuya's cloud** automatically. No Alexa involved.

**Features:** a "Lights" panel in quick settings (a tile per button with its state, plus routines) · a "Lights 1/3" chip on the home screen next to the HDMI inputs · ready routines (all off / all on) and custom scenes (e.g. "PS5") · **single and double press** on any remote button (remote buttons → the button → "two quick presses") · **lights off when the TV goes to standby** (switch in the panel, on by default) · **manual-only lights** (never in a routine, never switched with the TV, not offered to remote buttons) · the PS5 scene runs when the PS5 input is opened from the home screen.

**Setup (once):** create a Tuya IoT cloud project (Smart Home), enable *IoT Core*, *Authorization Token Management* and *Smart Home Basic Service*, and link your Smart Life account (Devices → Link App Account, QR). Run `python3 google-tv/tools/tuya-keys.py` and enter the Access ID and Access Secret (hidden prompt): it writes two private files to `~/.albrhi/` (chmod 600), outside the repository. Send them with `./albrhi-tv-restore/tcl-lights.sh <ip:port> push` (the app imports the file and deletes it). **Never commit or share those files.** Encrypted backup: `./albrhi-tv-restore/tcl-lights.sh backup`.

**Customize:** edit `~/.albrhi/lights-import.json` (`gangs[].name`, `gangs[].manual`, `routines`) and push again.

**Troubleshooting:** remote special buttons dead after an app update → `./albrhi-tv-restore/tcl-rebind.sh <ip:port>` (the app also re-binds it by itself during its first minutes after start when it holds `WRITE_SECURE_SETTINGS`; TCL's own app-boot manager forbids the binding at boot). A switch that never answers locally is usually mesh client isolation; the cloud covers it.
