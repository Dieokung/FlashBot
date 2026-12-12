# Universal Smart Macro (Android) — v0.3

## แท็บในแอป
Dashboard • Library • Recorder • Smart • Editor • Games • History • Settings

## ความสามารถ
- **Recorder**: Tap / Long Press / Swipe (ระยะเวลา + ช่วงหน่วง) และคีย์บอร์ดภายนอก (บันทึกผ่าน Accessibility key filter) เลือกไอคอนได้
- **Playback**: Start/Pause/Resume/Stop, ความเร็ว, จำนวนรอบ (0 = ไม่จำกัด), Retry 3 ครั้ง, แสดง Progress/Action ปัจจุบัน/Log
- **Floating Widget**: ชื่อ Macro, สถานะ (ข้อ/รอบ), ปุ่ม ▶ ⏸ ⏹ ✕ — หยุดฉุกเฉินได้ทันที, กด ▶ เล่นซ้ำหลังจบได้
- **Smart Macro**: Find Image (OpenCV; Confidence/ROI/Timeout), Find Text (OCR ML Kit), Crop ภาพอ้างอิง, ปุ่มทดสอบ, If/Else (ไปข้อ), Repeat, Stop, Wait Until (FIND + Timeout)
- **Library (Room)**: ค้นหา, Favorite, Recent, กรองเกม, Duplicate, Delete, Edit, Export/Import ไฟล์ JSON, Backup/Restore ไฟล์
- **Editor**: แก้ชื่อ/เกม/คำอธิบาย/ไอคอน/รอบ/ความเร็ว และทุกคำสั่ง เพิ่ม-ลบ-เรียงลำดับ
- **Game Profiles**: ผูกเกมกับแอปที่ติดตั้ง (package), เปิดเกม, เปิดเกม+เล่น Macro
- **History**: ประวัติการเล่นถาวร (Room) + Log สด + ส่งออกไฟล์ Log
- **Settings**: สถานะ Permission, Battery Optimization, ตาราง Compatibility, รายชื่อแอปที่ห้ามควบคุม, Backup/Restore, Self-test
- **Logging/Error handling**: Log ลงไฟล์ (หมุนที่ 512KB), crash handler, ข้อผิดพลาดใน ViewModel แจ้งผ่าน Toast

## ความหมายของ "ไปข้อ" (gotoFound / gotoMissing)
-1 = ข้อถัดไป, 0 = หยุด Macro, n = ไปคำสั่งลำดับที่ n
FIND_* ถ้าไม่พบและ "ไม่พบ→ข้อ" = -1 จะหยุด (สถานะ NOT_FOUND); IF_* ถ้า -1 จะไปข้อถัดไป

## ขั้นตอนใช้งาน
1. ติดตั้ง APK > Settings > เปิด Accessibility ของ Smart Macro
2. Recorder > ตั้งชื่อ > เริ่มบันทึก > ทำงานในแอปเป้าหมาย > กด ⏹ มุมขวาบน > กลับมาบันทึกลง Library
3. (Smart) แท็บ Smart > เปิดการจับภาพ > Crop > ทดสอบ > Editor เพิ่ม +FindImg/+FindText
4. Library > ▶ Play หรือใช้ Widget

## วิธี Build และทดสอบ
- Android Studio (Koala+) > เปิดโฟลเดอร์ > Gradle sync > Build > Build APK(s)
- APK: `app/build/outputs/apk/debug/app-debug.apk` (OpenCV ทำให้ใหญ่ ~30–50MB)
- Unit test: `./gradlew testDebugUnitTest` (ทดสอบ JSON ของคำสั่ง)
- ทดสอบบนเครื่องจริง: Settings > "ทดสอบระบบ (Self-test)" ตรวจ JSON, Room CRUD, Export/Import, OpenCV matching, Playback engine

## ข้อจำกัดที่ทราบ
- OCR ไม่รองรับภาษาไทย (ข้อจำกัด ML Kit) ให้ใช้ Find Image
- คีย์บอร์ดภายนอก: Android ไม่อนุญาตให้ฉีด key event เล่นซ้ำโดยไม่ใช้ Root — เล่นซ้ำได้เฉพาะ Back/Home/Recents และพิมพ์ลงช่องกรอกที่โฟกัส (ต่อท้ายข้อความ)
- แอปที่ตั้ง FLAG_SECURE จะจับภาพไม่ได้ (แอปแจ้งเตือน) และบางเกม/แอปบล็อก gesture อัตโนมัติ — แอปนี้ไม่หลบเลี่ยง
- ไม่ใช้ Root, ไม่ฉีดโค้ด, ไม่หลบ Anti-cheat
