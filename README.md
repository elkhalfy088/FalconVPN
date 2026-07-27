# 🦅 FalconVPN

تطبيق VPN مفتوح المصدر لنظام Android يدعم بروتوكولات **VMess / VLESS / Trojan** عبر Xray-core.

---

## ✨ المميزات

- ✅ دعم VMess، VLESS، Trojan
- ✅ مسح رمز QR أو لصق الرابط مباشرة  
- ✅ واجهة بسيطة وداكنة
- ✅ يعمل على Android 5.0+
- ✅ بناء APK تلقائي عبر GitHub Actions

---

## 📱 كيفية الاستخدام

1. الصق رابط سيرفر VPN (vmess:// أو vless:// أو trojan://)  
   أو امسح رمز QR
2. اضغط **"اتصال"**
3. اقبل إذن VPN عند الطلب

---

## 🌐 مصادر سيرفرات مجانية

| المصدر | الرابط |
|--------|--------|
| freefq | https://freefq.com/v2ray/ |
| barry-far configs | https://github.com/barry-far/V2ray-Configs |
| mahdibland | https://github.com/mahdibland/V2RayAggregator |
| تيليجرام | @v2rayng_config |

---

## 🔨 بناء APK عبر GitHub Actions

### الخطوات:

1. **ارفع المشروع على GitHub:**
   ```bash
   git init
   git add .
   git commit -m "Initial commit"
   git remote add origin https://github.com/اسمك/FalconVPN.git
   git push -u origin main
   ```

2. **انتظر اكتمال الـ Build** في تبويب `Actions`

3. **حمّل APK** من:  
   `Actions` → اختر آخر Run → `Artifacts` → `FalconVPN-release`

---

## 🏗️ البناء محلياً (Android Studio)

**المتطلبات:**
- Android Studio Hedgehog أو أحدث
- JDK 17
- Android SDK 34

**الخطوات:**
```bash
# 1. افتح المشروع في Android Studio
# 2. انتظر Gradle sync
# 3. Build > Build Bundle(s)/APK(s) > Build APK(s)
```

أو من سطر الأوامر:
```bash
./gradlew assembleRelease
# APK في: app/build/outputs/apk/release/
```

---

## 📁 هيكل المشروع

```
app/src/main/java/com/falconvpn/app/
├── MainActivity.kt        — الواجهة الرئيسية
├── FalconVpnService.kt    — خدمة VPN (TUN interface)
├── XrayController.kt      — التحكم بـ Xray core
├── ConfigParser.kt        — تحليل روابط VMess/VLESS/Trojan
└── AppPreferences.kt      — حفظ الإعدادات
```

---

## ⚙️ المكتبات المستخدمة

| المكتبة | الغرض |
|---------|--------|
| AndroidLibXrayLite | Xray core (الشبكة الفعلية) |
| ZXing | مسح QR |
| Gson | تحليل JSON |
| Material Components | واجهة المستخدم |

---

## 📄 الترخيص

MIT License — مفتوح المصدر بالكامل
