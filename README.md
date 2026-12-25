<p align="center"><img src="docs/logo.png" width="140" alt="Shashti Auto" /></p>
<h1 align="center">شاشتي أوتو · Shashti Auto · شاشتی ئۆتۆ</h1>

<div dir="rtl">

**أندرويد أوتو على شاشة سيارتك إذا بيها CarbitLink**، بدون جهاز إضافي وبدون تنصيب أي شيء في السيارة. مجاني وبدون إعلانات، والمطلوب فقط دعوة بالخير 🤍

### 📥 [تحميل التطبيق](https://github.com/Sajadalnabeel/shashti-auto/releases)

### هل يعمل على سيارتي؟
- يجب أن يكون في شاشة السيارة تطبيق **CarbitLink** (أو EasyConnection).
- هاتف **أندرويد 10** أو أحدث. لا يعمل مع الآيفون.
- مجرّب على: جيلي ازكارا 2023 (CarbitLink 6.6، بالكابل). إذا جرّبته على سيارة أخرى، [اكتب لنا النتيجة](https://github.com/Sajadalnabeel/shashti-auto/issues).

### طريقة التشغيل
1. نصّب التطبيق وافتحه، واسمح بالأذونات.
2. افتح إعدادات Android Auto في الهاتف، واضغط على «الإصدار» 10 مرات.
3. اضغط ⋮ ثم «بدء خادم الوحدة الرئيسية». تُعاد هذه الخطوة بعد كل إعادة تشغيل للهاتف.
4. اربط الهاتف بالسيارة عبر البلوتوث، لأن الصوت يمر من خلاله.
5. افتح CarbitLink على شاشة السيارة، ووصّل كابل بيانات بمنفذ البيانات.
6. عندما يسألك الهاتف، اختر «شاشتي أوتو».

لكي يرجع الفيديو عند التوقف، اسمح بالموقع واختر «الموقع الدقيق».

### المميزات
- خرائط وWaze وسبوتفاي وكل ما يدعمه Android Auto
- الخريطة ويوتيوب معًا على الشاشة، وتنتقل بين نصف الشاشة والشاشة الكاملة بدون أن تنقطع الأغنية
- التحكم بأغاني يوتيوب من أزرار المقود (مجرّب على ازكارا 2023)
- الأغنية التالية تبدأ وحدها أثناء القيادة
- الفيديو والسيارة متوقفة، وأثناء القيادة الصوت مع أزرار كبيرة، وتطلب الأغنية بصوتك
- سجل بآخر الفيديوهات، محفوظ على هاتفك فقط
- تقريب الخريطة وتدويرها بإصبعين
- عربي وكردي وإنكليزي، مع كيبورد عربي وكردي للمواقع

</div>

## English
Android Auto on car screens that only have **CarbitLink** (EasyConnection). The app runs on an Android 10+ phone; nothing is installed in the car. Free, no ads.

[Download](https://github.com/Sajadalnabeel/shashti-auto/releases), then follow the guide inside the app. Tested on a 2023 Geely Azkarra (CarbitLink 6.6, cable). Android Auto's developer mode is not an official feature, so an Android Auto update can break the app.

Unofficial: not connected to Google, CarbitLink or any car maker. By [Sajad Alnabeel](https://www.instagram.com/sajadalnabeel).

### Changes from the original (December 2026)
- Arabic, English and Central Kurdish, chosen in the app
- Interface size and 1080p choices, direct video path, faster touch
- YouTube and other web pages beside the map or full screen, with an Arabic/English/Kurdish keyboard, voice typing and a watch history kept on the phone
- Video only while the car stands still; music controls while driving
- Half screen and full screen without restarting the song
- Steering wheel buttons control YouTube (tested on the Azkarra 2023)
- Two-finger gestures from the car screen
- Opens on Android Auto's app list, with shortcuts beside it
- Removed the self-updater, its install permission, and the donation pop-ups

### License and credits
GPL-3.0, see [LICENSE](LICENSE). Modified from [AA Bridge](https://github.com/alimorgaan/AA-Bridge) by Ali Morgan (commit 056791085ff22f0d8a5655c4e38c69174e647372), which is based on [CarAALink](https://github.com/JObersi10/CarAALink) by JObersi10.
The Android Auto head unit certificate comes from aasdk, see [PROVENANCE.md](app/src/main/assets/aa/PROVENANCE.md).

### Build
JDK 17+, Android SDK 34: `./gradlew assembleRelease` (signing: `keystore.properties`).
