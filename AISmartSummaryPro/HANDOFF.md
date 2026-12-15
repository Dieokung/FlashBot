# HANDOFF สำหรับ AI/ผู้ช่วยที่รับช่วงต่อ

โปรเจกต์นี้เขียนโดยไม่มี Android SDK ในมือ **จึงไม่เคยถูกคอมไพล์** งานของคุณคือ

1. สร้าง GitHub repo (private) แล้ว push ทั้งโฟลเดอร์นี้ขึ้น branch `main`
2. รัน workflow **Build APK** (แท็บ Actions) อ่าน log
3. **แก้ compile error ทุกจุดจนผ่าน** (คาดว่าจะมี: import ผิด, ชื่อ API ของ Compose/Material3 บางตัวตามเวอร์ชัน, ksp/Room) โดยรักษาพฤติกรรมเดิม
4. เมื่อ build ผ่าน ให้ดาวน์โหลด `app-debug.apk` ส่งให้ผู้ใช้ติดตั้งทดสอบ
5. อย่าบอกผู้ใช้ว่าฟีเจอร์ใดทำงานได้ ถ้ายังไม่ได้ทดสอบจริง (ดูเช็กลิสต์ใน README.md)

## ข้อห้าม (ข้อกำหนดของผู้ใช้ ห้ามตัดออก)
- ห้ามฝัง API Key ใน APK, ห้ามส่งข้อความไป AI ก่อนผู้ใช้เปิดและยอมรับ
- ห้ามแสดงข้อมูลส่วนตัวบนหน้าล็อกโดยผู้ใช้ไม่ได้ตั้งค่า
- ห้ามเปลี่ยนเป็น mockup/ข้อมูลปลอม

## ไฟล์สำคัญ
- `NotifListener.kt` อ่านแจ้งเตือน + รับ SCREEN_ON/USER_PRESENT
- `SummaryWorker.kt` Batch + retry + สถานะ Waiting/Processing/Completed/Failed
- `PopupController.kt` / `ui/PopupUi.kt` Popup แบบ overlay (ลาก ย่อขยาย ปักหมุด)
- `backend/server.js` ตัวกลางเรียก Claude (`ANTHROPIC_API_KEY`, `APP_TOKEN` เป็น env)
