# Uronto VPN — Android অ্যাপ v0.1

প্রবাসীদের জন্য বাংলাদেশ VPN + Smart DNS। **Powered by ABS Computer।**

> **ডিজাইন v4 চূড়ান্ত (মালিকের সিদ্ধান্ত 2026-12-28):** দুটো থিমই আছে —
> স্টাইল A প্রিমিয়াম ডার্ক ও স্টাইল B হালকা প্রিমিয়াম। অ্যাকাউন্ট পেজে
> সিস্টেম / ডার্ক / হালকা বদলানোর অপশন, পছন্দ সেভ থাকে।

## প্রমাণিত নকশা (এক বাটন)

1. প্রথমবার একবার: কাস্টমারের hostname (যেমন `abc123.dns.abs-computer.com`)
   ফোনের **Private DNS** সেটিংসে বসাতে হয় (অ্যাপে গাইড + কপি বাটন +
   সেটিংসে যাওয়ার বাটন আছে)।
2. তারপর প্রতিদিন শুধু বড় **চালু করুন** বাটন:
   - **bKash** অ্যাপ (`com.bKash.customerapp`) VPN টানেল থেকে অটো বাদ
     (split tunnel) → Smart DNS (Private DNS hostname) পথে চলে।
   - **Nagad / TallyPay** ও বাকি সব VPN টানেল দিয়ে চলে।
   - দুটো একসাথে — মালিকের ফোনে প্রমাণিত।

## কী আছে

- **লগইন** — মোবাইল/ইমেইল + পাসওয়ার্ড (`uronto-api.php?action=login`)।
  টোকেন EncryptedSharedPreferences-এ (Android Keystore) সেভ হয়।
- **হোম** — বড় Connect ring বাটন, সংযোগের অবস্থা, সার্ভার, প্যাকেজ +
  মেয়াদ বাকি + শেষ তারিখ, hostname, রিনিউ, রিফ্রেশ, WhatsApp সাপোর্ট।
- **সার্ভার তালিকা (স্কেলেবল)** — দেশ/শহর অনুযায়ী তালিকা; এখন বাংলাদেশ
  (ঢাকা) চালু, ভারত/সিঙ্গাপুর "শীঘ্রই আসছে" জায়গা রাখা। API `action=me`
  উত্তরে `servers` array পাঠালে অ্যাপ নিজে তালিকা বদলে নেবে — নতুন দেশ
  যোগে অ্যাপ আপডেট লাগবে না।
- **প্রথম সেটআপ গাইড** — hostname কপি বাটন, Private DNS সেটিংসে সরাসরি
  যাওয়ার বাটন, ধাপে ধাপে বাংলা নির্দেশ। প্রথম লগইনে নিজে থেকে খোলে।
- **প্যাকেজ তালিকা** — `action=packages` থেকে; অর্ডার/রিনিউ ব্রাউজারে
  `https://abs-computer.com/uronto-vpn.php`।
- **অ্যাকাউন্ট** — নাম/মোবাইল/ইমেইল, সেটআপ গাইড, রিনিউ, WhatsApp,
  আপডেট চেক, লগআউট, **version নম্বর** ও Powered by ABS Computer।
- **অটো-আপডেট চেক** — GitHub Release-এর সর্বশেষ tag দেখে (Afsa ধাঁচে);
  নতুন সংস্করণ থাকলে হোমে ব্যানার + ডাউনলোড বাটন। অ্যাকাউন্ট পেজে
  হাতে চেকের বাটনও আছে।
- **WireGuard** — অফিসিয়াল `com.wireguard.android:tunnel` লাইব্রেরি,
  GoBackend; API থেকে আসা `.conf` profile parse করে, bKash অটো বাদ
  দিয়ে (`ExcludedApplications`) টানেল চালু হয়। VPN অনুমতির সিস্টেম
  ডায়ালগ সঠিকভাবে দেখানো হয়।
- অ্যাপের নাম **Uronto VPN**, অ্যাডাপ্টিভ আইকন (কাগজের প্লেন),
  লগইন + হোম + অ্যাকাউন্টে Powered by ABS Computer।

## API চুক্তি (সমান্তরালে তৈরি হচ্ছে)

বেস: `https://abs-computer.com/uronto-api.php`

| Action | পদ্ধতি | পাঠাতে হয় | উত্তর |
|---|---|---|---|
| `login` | POST (form) | `identifier`, `password` | `{ok, token, user}` |
| `me` | GET, Bearer token | — | `{ok, user, orders:[{package_name,status,expires_at,days_left,hostname,profile}]}` (+ ঐচ্ছিক `servers:[...]`) |
| `packages` | GET | — | `{ok, packages:[{name_bn,name_en,type,days,price,offer_price,badge,features}]}` |
| `logout` | POST, Bearer token | — | `{ok}` |

- `profile` = WireGuard client `.conf`-এর পুরো লেখা। খালি থাকলে অ্যাপ
  ধরে নেয় Smart DNS-শুধু প্যাকেজ (VPN বাটনে সেই বার্তা দেখায়)।
- `status` `active/approved/paid/running` হলে প্যাকেজ চালু ধরা হয়।
- উত্তরে `error`/`message` থাকলে অ্যাপ সেটাই দেখায়।

## ফাইল কাঠামো

```
uronto-android/
├── settings.gradle.kts / build.gradle.kts / gradle.properties
├── gradlew, gradlew.bat, gradle/wrapper/   (Gradle 8.7)
├── .github/workflows/build.yml             (push-এ APK, tag-এ Release)
├── README-BN.md
└── app/
    ├── build.gradle.kts                    (minSdk 26, targetSdk 34)
    └── src/main/
        ├── AndroidManifest.xml             (GoBackend VpnService সহ)
        ├── java/com/abscomputer/uronto/
        │   ├── AppConfig.kt      সব URL/নম্বর/ধ্রুবক এক জায়গায়
        │   ├── ApiClient.kt      uronto-api.php ক্লায়েন্ট
        │   ├── Models.kt         user/order/package পার্সিং
        │   ├── Servers.kt        দেশ/সার্ভার তালিকা (স্কেলেবল)
        │   ├── SessionStore.kt   এনক্রিপ্টেড টোকেন সেভ
        │   ├── VpnController.kt  WireGuard টানেল + bKash বাদ
        │   ├── UpdateChecker.kt  GitHub Release আপডেট চেক
        │   ├── LoginActivity.kt
        │   └── MainActivity.kt   হোম/সার্ভার/প্যাকেজ/সেটআপ/অ্যাকাউন্ট
        └── res/                  লেআউট, রঙ, আইকন (অস্থায়ী ছাঁচ)
```

## Build ধাপ

### GitHub Actions (সহজ পথ)
1. প্রজেক্ট GitHub repo-তে push করুন (মালিকের অনুমতিতে)।
2. প্রতিটা push-এ workflow debug + release APK বানিয়ে artifact দেবে।
3. `v0.1.0`-এর মতো tag push করলে GitHub Release-ও তৈরি হবে — অ্যাপের
   অটো-আপডেট চেক এই Release থেকেই নতুন সংস্করণ খুঁজবে।

### নিজের কম্পিউটারে
- JDK 17 + Android SDK (API 34) লাগবে।
- `./gradlew assembleDebug` → `app/build/outputs/apk/debug/app-debug.apk`
- `./gradlew assembleRelease` → `app/build/outputs/apk/release/app-release.apk`

## Signing (স্থায়ী key — v0.1.4 থেকে)

আগে CI প্রতিবার নতুন debug key দিয়ে সাইন করত, তাই নতুন version
পুরনোটার উপর বসত না ("The app wasn't installed")। এখন স্থায়ী
release keystore GitHub Secrets-এ থাকে, CI সেটা decode করে সাইন করে —
প্রতিটা release-এর signature একই, update সরাসরি বসে।

একবারের সেটআপ (মালিক): repo Settings → Secrets and variables →
Actions-এ ৪টা secret বসাতে হবে — `URONTO_KEYSTORE_B64`,
`URONTO_KEYSTORE_PASSWORD`, `URONTO_KEY_ALIAS`, `URONTO_KEY_PASSWORD`
(মানগুলো মালিকের কাছে গোপন ফাইলে আছে, repo-তে নেই)।

খেয়াল: এই key হারালে বা বদলালে পুরনো ইনস্টলের উপর আপডেট বসবে না —
keystore-এর ব্যাকআপ মালিকের কাছে নিরাপদে রাখতে হবে। Secret না থাকলে
CI সতর্কবার্তা দিয়ে debug key-তে ফিরে যায় (শুধু লোকাল টেস্টের জন্য)।

## মালিকের ঠিক করে দেওয়ার জিনিস

- `AppConfig.GITHUB_REPO` — এখন `abushaidsheik/uronto-android` ধরা আছে;
  আসল repo নাম নিশ্চিত হলে বদলাতে হবে (আপডেট চেক এর উপর নির্ভর করে)।
- `AppConfig.WHATSAPP_NUMBER` — সাপোর্ট নম্বর (এখনকার নম্বর বসানো আছে)।
- UI ডিজাইন — ডেমো v3 অনুমোদনের পর।

## অযাচাই (সৎ অবস্থা)

- এই পরিবেশে Java/Android SDK নেই, তাই **লোকালে compile যাচাই হয়নি**।
  XML well-formed, Kotlin কাঠামো/ব্র্যাকেট ও ID মিল যাচাই করা হয়েছে।
  আসল compile প্রমাণ হবে প্রথম GitHub Actions build-এ। WireGuard tunnel
  লাইব্রেরির সর্বশেষ সংস্করণ (`1.0.20260102`) ধরা হয়েছে; build-এ সমস্যা
  হলে আগের প্রমাণিত `1.0.20250531`-এ নামিয়ে দেখতে হবে।
- API এখনো সমান্তরালে তৈরি হচ্ছে — লগইন/me/packages-এর আসল উত্তর দিয়ে
  টেস্ট হয়নি; পার্সিং defensive রাখা হয়েছে।
- ফোনে VPN চালু, bKash/Nagad একসাথে চলা, Private DNS গাইডের বাটন —
  কোনোটাই এই অ্যাপ দিয়ে এখনো প্রমাণিত নয় (নকশাটা হাতে-কলমে প্রমাণিত,
  অ্যাপটা নয়)।
