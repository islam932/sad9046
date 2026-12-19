# LockSet – قفل تطبيق الإعدادات

1. ارفع المحتوى على repo جديد في GitHub (branch: main).
2. من تبويب Actions شغّل "Build APK" (أو بيشتغل تلقائي مع الـ push).
3. نزّل الـ artifact باسم LockSet-APK وثبّت الـ APK.
4. افتح التطبيق → اختار رقم سري → فعّل خدمة إمكانية الوصول (الوضع A).
5. (اختياري، صفر فجوة) الوضع B: `adb shell dpm set-device-owner com.lockset.app/.AdminReceiver`
