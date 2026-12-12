# FlashBot – Flash Sale Assistant (Android, Kotlin + Compose)

## สร้าง APK
1. ติดตั้ง Android Studio (Koala 2024.1+ ขึ้นไป) และ JDK 17 (มาพร้อม Studio)
2. File > Open > เลือกโฟลเดอร์ FlashBot แล้วรอ Gradle Sync (ใช้ Gradle 8.7)
3. เสียบมือถือ (เปิด USB debugging) แล้วกด Run หรือสร้างไฟล์ติดตั้งด้วย
   Build > Build APK(s) -> app/build/outputs/apk/debug/app-debug.apk

## สิทธิ์ที่ต้องตั้ง
- การแจ้งเตือน: กดอนุญาตตอนเปิดแอปครั้งแรก (Android 13+)
- Android 14+: Settings > Apps > FlashBot > Notifications > เปิด "Full screen notifications"
- ปิด Battery optimization ให้ FlashBot (Settings > Apps > FlashBot > Battery > Unrestricted)
- ติดตั้งแอป Shopee ไว้ และล็อกอินล่วงหน้า

## วิธีทำงาน
- เปิดแอปค้างไว้: เมื่อถึงเวลา แอปเปิดหน้าสินค้าให้ทันที
- แอปอยู่เบื้องหลัง/จอดับ: AlarmManager.setAlarmClock ปลุกตรงเวลา แล้วส่งการแจ้งเตือน
  (full-screen) ให้แตะเปิดหน้าสินค้า (Android 10+ ห้ามแอปเบื้องหลังเปิดหน้าจอเอง)
- แจ้งเตือนก่อนเริ่ม 10 วินาที
- ผู้ใช้กดสั่งซื้อและยืนยันชำระเงินเองในแอป Shopee ทุกครั้ง
