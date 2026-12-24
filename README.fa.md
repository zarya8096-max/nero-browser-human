<div dir="rtl">

# Nero Browser — نسخه انسانی و گیمینگ

**[English](README.md)** | **فارسی**

مرورگر فوق‌سریع، مدرن و کم‌مصرف برای **اندروید (Kotlin + Jetpack Compose + Chromium WebView)** و **دسکتاپ (Linux و Windows با Rust + Tauri v2 multi-webview)** — با الهام از معماری کم‌مصرف `nero-browser` و بهینه‌شده برای **بازی‌های تحت وب با FPS بالا**.

> موتور Headless مخصوص بات‌ها و ایجنت‌های AI: [zarya8096-max/nero-browser](https://github.com/zarya8096-max/nero-browser) (`v1.0.0`).

## ویژگی‌های کلیدی
- **رابط کاربری Obsidian Aurora + Pearl Light + فارسی کامل (RTL):**
  - **اندروید:** نوار آدرس شناور پایین صفحه، تعویض‌گر تب گریدی با فضای کاری (`اصلی` / `گیمینگ` / `کار`)، تب ناشناس، تاریک‌سازی صفحات وب، حالت دسکتاپ، حالت مطالعه (خودکار RTL برای فارسی)، دانلود منیجر بومی و آمار لحظه‌ای مسدودسازی تبلیغات.
  - **دسکتاپ:** سایدبار عمودی Arc/Zen (قابل تبدیل به نوار افقی)، پالت دستور `Ctrl+K`، نشانک‌ها، تاریخچه و WebView واقعی سیستم‌عامل (WebKitGTK / Chromium WebView2).
- **حالت اختصاصی گیمینگ (Game Mode):**
  - تشخیص خودکار بازی‌های اینترنتی و کلودگیم (`krunker.io`, `slowroads.io`, `hexgl`, `lichess`, `poki`, `xbox.com/play`, `geforcenow` و غیره).
  - **خواباندن فوری همه تب‌های پس‌زمینه** تا ۱۰۰٪ CPU/GPU/RAM در اختیار بازی فعال باشد.
  - **اندروید:** درخواست بالاترین رفرش‌ریت صفحه (90/120/144Hz)، تمام‌صفحه واقعی، روشن‌ماندن صفحه، اولویت رندرر بالا و شتاب‌دهی سخت‌افزاری WebGL/WASM.
  - **HUD زنده FPS / Frame-Time / Gamepad** روی صفحه + صفحه خانه جدید با بازی آفلاین و بنچمارک زنده **Nero Drift**.
- **محافظ تبلیغات و ردیاب (Nero Shield):** لیست اشتراکی `shared/shield-rules.txt` (روی اندروید رهگیری کامل subresource با `shouldInterceptRequest`؛ روی دسکتاپ مسدودسازی در سطح navigation با `core::ShieldEngine`).

## دانلود مستقیم
فایل آماده نصب **APK اندروید** و باینری‌های **لینوکس** و **ویندوز** را مستقیم از [Releases](https://github.com/zarya8096-max/nero-browser-human/releases) دانلود کنید.

</div>
