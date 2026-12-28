# البناء من المصدر

ابنِ ملف APK الخاص بـ Tandem على Linux أو macOS أو Windows، بـ Android Studio أو بسكربت Gradle المرفق (Gradle wrapper)، وثبّته على جهاز.

## ما تحتاجه

- **JDK 17 أو 21.** يأتي Android Studio ومعه واحد يعمل؛ ومن سطر الأوامر، أي JDK 17 أو 21 (Temurin مثلًا).
- **Android SDK** مع المنصّة 34 (`platforms;android-34`) وأدوات البناء 34.0.0 (`build-tools;34.0.0`).
- **Android NDK** (اختياري، أي إصدار حديث؛ وCI يستخدم 29.0.14206865) لأداة تمرير ذراع التحكّم المساعدة. ودونه يُبنى Tandem بلا تلك الميزة.
- Git.

يأتي Gradle مع المستودع (`./gradlew`، أو `gradlew.bat` على Windows)؛ وأول بناء ينزّل Gradle 8.9 وكل ما يحتاجه غير ذلك.

```sh
git clone https://github.com/ZahakJ/tandem
cd tandem
```

## بـ Android Studio

Android Studio Koala (2024.1) أو أحدث.

1. **File › Open** واختر مجلد `tandem`. يجد Android Studio الـSDK وحده ويكتب مكانه في `local.properties`.
2. إن سألك، فدعه يثبّت أجزاء الـSDK الناقصة. وإلا فافتح **Tools › SDK Manager** وحدّد Android 14 (API 34) تحت **SDK Platforms**، وAndroid SDK Build-Tools 34.0.0 وNDK (Side by side) تحت **SDK Tools**.
3. اختر إعداد **app** واضغط **Run** والجهاز متصل، أو ابنِ ملف APK من قائمة **Build**.

## من سطر الأوامر

ثبّت JDK 17 وأدوات سطر الأوامر لـ Android SDK، ثم أخبر Gradle أين الـSDK، إما بمتغيّر بيئة:

```sh
export ANDROID_HOME="$HOME/Android/Sdk"          # Linux
export ANDROID_HOME="$HOME/Library/Android/sdk"  # macOS
```

```bat
set ANDROID_HOME=%LOCALAPPDATA%\Android\Sdk
```

أو بملف `local.properties` في جذر المستودع (يتجاهله git؛ وعلى Windows اكتب المسار بـ `/` أو `\\`):

```properties
sdk.dir=/home/you/Android/Sdk
```

ثبّت حزم الـSDK (وتخطَّ الـNDK إن لم تكن تحتاج تمرير ذراع التحكّم):

```sh
sdkmanager "platforms;android-34" "build-tools;34.0.0" "ndk;29.0.14206865"
```

ثم ابنِ:

```sh
./gradlew assembleDebug
```

على Windows، استخدم `gradlew.bat assembleDebug` (أو `.\gradlew assembleDebug` في PowerShell)؛ وكل ما عدا ذلك كما هو.

## أين يذهب ملف APK

| الأمر | الناتج |
| --- | --- |
| `./gradlew assembleDebug` | `app/build/outputs/apk/debug/app-debug.apk` |
| `./gradlew assembleRelease -Ptandem.noDiscord` | `app/build/outputs/apk/release/app-release.apk`: مصغَّر بـ R8 وسريع. يُوقَّع بمفتاح debug الخاص بك ما لم يوجد ملف `keystore.properties` (انظر [إصدار النسخ](../../../RELEASING.md)). |

بناء الإصدار (release) دون Discord SDK يتوقف ويخبرك بذلك، ما لم تمرّر `-Ptandem.noDiscord` ([حالة Discord](#discord-status)). أما بناءات debug فلا تحتاجه أبدًا، لكنها أبطأ: لتجرّب إحساس Tandem الحقيقي، استخدم بناء release.

وبناء debug لا يمسّ ملفاتك أيضًا: مهما ضغطت فيه، لا يحذف ولا ينقل ولا يستبدل شيئًا في التخزين خارج مجلداته، ما عدا مجلدًا اسمه `TandemTest` في أعلى التخزين. ضع فيه ألعابًا لتجرّب الحذف.

بناءاتك تُوقَّع بمفتاحك أنت؛ والإصدارات الرسمية بمفتاح المشروع. وكلاهما يستخدم معرّف التطبيق نفسه، فلن يثبّت Android أحدهما فوق الآخر، والتبديل بينهما يعني إلغاء التثبيت أولًا.

> [!WARNING]
> إلغاء التثبيت يحذف بيانات Tandem، فخذ نسخة احتياطية أولًا (**الإعدادات › Tandem › بياناتك › نسخ احتياطي**).

## التثبيت على جهاز

مع تفعيل تصحيح أخطاء USB (أو تصحيح الأخطاء اللاسلكي):

```sh
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

`./gradlew installDebug` يبني ويثبّت في خطوة واحدة؛ وفي Android Studio يفعل **Run** الأمرين. ولترى ما يسجّله Tandem:

```sh
adb logcat -s Tandem
```

وعلى الجهاز، **الإعدادات › Tandem › إرسال تقرير خطأ** يحفظ الأسطر نفسها، مع حجب البيانات الخاصة، ودون adb.

## الاختبارات

```sh
./gradlew testDebugUnitTest
```

يشغّل اختبارات الوحدات على حاسوبك، دون أي جهاز. وCI يشغّل البناء نفسه لكل طلب دمج (pull request).

## أداة تمرير ذراع التحكّم المساعدة

تمرير ذراع التحكّم ([مرجع الأزرار](controls.md#play-with-a-controller-passthrough)) يحتاج أداة مساعدة أصلية صغيرة، يصنعها البناء لك متى كان NDK مثبّتًا. ودون NDK ينبّه البناء («No NDK found») ويستبعدها، فتبقى الميزة مخفية.

<details>
<summary>كيف تُبنى الأداة المساعدة وتُحزم</summary>

الأداة المساعدة برنامج C صغير، `app/src/padlink/padlink.c`. يصرّفها البناء لمعمارية ARM بـ 64 بت بأحدث NDK في الـSDK (المهمتان `buildPadLink` و`buildAccess`) ويحزمها باسم `lib/arm64-v8a/libpadlink.so`؛ والمكتبات الأصلية تُفكّ عند التثبيت (`useLegacyPackaging`)، فيستطيع Tandem تشغيلها عبر Shizuku أو `su`. ولتجربتها يدويًا على جهاز: `adb shell <Tandem's lib folder>/libpadlink.so` يطبع طريقة استخدامها. أما البرنامج الثاني، `app/src/access/letgo.c`، فيشغّل الأداة التي تقف وراء صلاحيات الجهاز ([كيف تعمل](../../../DEVICE-ACCESS.md)، بالإنجليزية).

</details>

## حالة Discord

حالة Discord الاختيارية ([الخصوصية](privacy.md#discord-status)) تستخدم Social SDK من Discord، وهو برنامج مغلق المصدر. ملفات APK الرسمية لـ Tandem تتضمّنه (معطّلًا حتى تربط حسابك تحت **الحسابات**)، لكن المستودع لا يحمله، فالبناء من المصدر يستبعده: لا تُصرَّف أي شيفرة لـ Discord ولا يظهر الإعداد. وبناء release (`assembleRelease`) دونه يتوقف ويخبرك بما ينقص؛ مرّر `-Ptandem.noDiscord` لتبني نسخة بلا Discord. أما بناءات debug فلا تحتاجه أبدًا. وللبناء معه:

1. أنشئ تطبيق Discord في [Discord Developer Portal](https://discord.com/developers/applications) وفعّل له Social SDK. وتحت **OAuth2**، فعّل **Public Client** وأضف عنوان إعادة التوجيه `discord-<application ID>:/authorize/callback`، بمعرّف تطبيقك.
2. نزّل Social SDK من البوابة وانسخ منه `lib/release/discord_partner_sdk.aar` إلى `third_party/discord/` (أي مجلد داخله يفي بالغرض). يتجاهل git ذلك المجلد؛ فلا تُودِع الـSDK في المستودع أبدًا.
3. ضع معرّف التطبيق في `local.properties` (أو مرّر `-Pdiscord.appId=...`):

   ```properties
   discord.appId=123456789012345678
   ```

4. ثبّت Android NDK وCMake 3.22.1 (**SDK Manager › SDK Tools**، أو `sdkmanager "ndk;29.0.14206865" "cmake;3.22.1"`)، وابنِ كالمعتاد. ودون NDK يستبعد البناء Discord ويخبرك بذلك.

<details>
<summary>ما يضيفه البناء مع Discord SDK</summary>

حين يوجد ملف `.aar` والمعرّف كلاهما، يصرّف البناء جسر JNI صغيرًا (`app/src/discord`) ويضيف نشاط تسجيل الدخول الخاص بالـSDK لعنوان إعادة التوجيه. وتُحذف أذونات الدردشة الصوتية التي في الـSDK، ولا يتضمّن البناء إلا مكتبة ARM بـ 64 بت (نحو 9 ميغابايت إضافية).

</details>

## مع Nix

إن كنت تستخدم Nix، فملف `shell.nix` في المستودع يجلب JDK 17 وAndroid SDK (المنصّة 34، وأدوات البناء 34.0.0، والـNDK) و`adb` و`cwebp`، فلا تحتاج تثبيت أي شيء آخر:

```sh
nix-shell --run './gradlew assembleDebug'
```

ويضيف CMake وحده متى وُجد `third_party/discord`، ويوجّه Gradle إلى `aapt2` الخاص بالـSDK (فالذي ينزّله Gradle لا يعمل على NixOS).

## صور الدليل

الدليل داخل التطبيق هو هذا الدليل نفسه، يُحزم في ملف APK وقت البناء مع لقطات الشاشة التي تعرضها صفحاته. ومع وجود `cwebp` في `PATH` (من حزمة `webp` أو `libwebp`)، يصغّر البناء تلك الصور إلى نصف حجمها تقريبًا؛ ودونه تدخل كما هي، ويخبرك البناء بذلك.

## لقطات شاشة بلا جهاز

الاختبارات في `app/src/shots` ترسم بعض الشاشات بـ Robolectric على حاسوبك، بالإنجليزية والعربية، بمقاسات شاشتي Thor، على بيانات تجريبية مصطنعة: مفيدة لتفقّد تخطيط أو ترجمة دون جهاز محمول. أما لقطات الشاشة الحقيقية للدليل فتأتي من جهاز ([`site/assets/screenshots`](../../../../site/assets/screenshots/README.md) يشرح الطريقة).

```sh
./gradlew testDebugUnitTest -Ptandem.shots=/some/folder --tests '*SettingsHomeShot*'
```

يكتب ملفات PNG في ذلك المجلد (`app/build/shots` مع `-Ptandem.shots` وحده بلا قيمة). ودون هذه الخاصية لا يُجلب ولا يُشغَّل أي شيء إضافي. وكل اختبار مسمّى بما يرسمه (`HandbookShot` و`MonitorHubShot` و`RadiosShot` و`SystemShot` وغيرها)؛ والتعليق في أعلى كلٍّ منها يذكر ما فيه.

## التكامل المستمر

كل دفع (push) وطلب دمج يبنيه GitHub Actions ([`ci.yml`](../../../../.github/workflows/ci.yml))، ويُرفق ملف APK الخاص بـ debug بالتشغيل بوصفه artifact، فتستطيع تجربة طلب دمج دون أن تبنيه بنفسك. والإصدارات تُبنى من الوسوم (tags) بواسطة [`release.yml`](../../../../.github/workflows/release.yml) بعد أن يوافق المشرف على التشغيل، ولا ترى تشغيلات طلبات الدمج أسرارها أبدًا؛ انظر [إصدار النسخ](../../../RELEASING.md).

## بناء هذا الموقع

الموقع موجود في `site/`، وتُولَّد صفحات التوثيق من ملفات Markdown في `docs/` بسكربت صغير بلا اعتماديات (Node.js 18 أو أحدث):

```sh
node scripts/build-docs.mjs
```

يكتب ذلك `site/docs/`، ويفشل عند وجود رابط مكسور بين الصفحات أو إلى عنوان. والتعليق في رأس السكربت يذكر الإضافات التي يستطيع الدليل استخدامها وتبقى مقروءة جيدًا على GitHub: رموز الأزرار `<kbd>A</kbd>`، وتنبيهات `> [!TIP]`، والأقسام المطوية `<details>`. وللمعاينة، شغّل `site/` على أي خادم ملفات ثابتة، مثل `npx serve site` أو `python3 -m http.server -d site`.
