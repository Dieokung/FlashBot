# Auto Text Assistant Pro

แอป Android (Kotlin + Jetpack Compose + Material 3) ตรวจจับข้อความ/รูปภาพบนหน้าจอ แล้วแตะตามกฎที่คุณตั้งเอง รองรับ Android 10+

## ฟีเจอร์ที่ใช้งานได้
- OCR ภาษาอังกฤษ (ML Kit) + อ่านข้อความภาษาไทย/อังกฤษจาก UI tree ผ่าน Accessibility
- จับคู่รูปภาพต้นแบบจาก Gallery (OpenCV template matching)
- Exact / Partial match, AND / OR, Priority, หลายข้อความต่อกฎ, ข้อความ+ภาพพร้อมกัน
- Delay, Cooldown, Repeat Limit, Timeout, กันแตะซ้ำ, Error Recovery (หยุดเองหลังผิดพลาด 5 ครั้งติด)
- Start/Stop และ Emergency Stop (ปุ่มในแอป + ปุ่มในการแจ้งเตือน)
- Dashboard: สถานะ, จำนวนเป้าหมาย/Actions, เวลาประมวลผล, CPU/RAM, Logs, Live Preview พร้อมกรอบ
- โหมด Balanced / Fast / Precision
- หลายโปรไฟล์, Export/Import JSON, Rule Editor, Test Mode (วิเคราะห์ Screenshot โดยไม่แตะจริง), ประวัติการทำงาน

## ข้อจำกัด (โปรดอ่าน)
- **ML Kit ไม่รองรับ OCR ภาษาไทย** — ข้อความไทยอ่านได้เฉพาะจาก UI tree (แอปที่เปิดเผยข้อความ) ส่วนข้อความไทยที่เป็นรูปภาพ ให้ใช้ภาพต้นแบบแทน
- แอปบางตัว (ธนาคาร/เกม/แอปที่ตั้ง FLAG_SECURE) จะจับภาพหรือรับการแตะไม่ได้
- ไม่แตะข้อความเกี่ยวกับการชำระเงิน/ยืนยันสั่งซื้อ และไม่หลบเลี่ยง CAPTCHA
- Export JSON ไม่รวมไฟล์ภาพต้นแบบ
- Build เป็น Debug APK (ลงชื่อด้วย debug key) เหมาะสำหรับติดตั้งทดสอบ

## วิธี Build ผ่าน GitHub
1. สร้าง Repository เปล่าบน GitHub
2. อัปโหลดไฟล์ไปที่ branch `main` (workflow อยู่ที่ `.github/workflows/build-autotext.yml` ของรีโปนี้)
3. เปิดแท็บ **Actions** รอ workflow "Build APK" เสร็จ
4. ไปที่ **Releases** ดาวน์โหลด `AutoTextAssistantPro.apk` (หรือโหลดจาก Artifacts ในหน้า run)

## วิธีติดตั้งและใช้งาน
1. คัดลอก APK ลงมือถือ เปิดไฟล์ แล้วอนุญาต "ติดตั้งจากแหล่งที่ไม่รู้จัก"
2. เปิดแอป → Settings → **เปิดการตั้งค่า Accessibility** → เลือก Auto Text Assistant Pro → เปิดใช้งาน
3. (ถ้าเป็นแอปที่ติดตั้งจากไฟล์แล้วถูกจำกัด Android 13+) ไปที่ ข้อมูลแอป → ⋮ → อนุญาตการตั้งค่าที่ถูกจำกัด
4. แท็บ **Rule Editor** เพิ่มกฎ (ข้อความเป้าหมายบรรทัดละ 1 รายการ / เลือกภาพจาก Image Library)
5. แท็บ **Recognition** ทดสอบกฎกับ Screenshot ก่อน
6. แท็บ **Dashboard** กด **Start** → อนุญาตการจับภาพหน้าจอ → สลับไปแอปเป้าหมาย
7. หยุดทันทีได้จากปุ่ม Emergency Stop ในการแจ้งเตือน
