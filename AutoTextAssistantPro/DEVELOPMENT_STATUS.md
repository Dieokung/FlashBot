# DEVELOPMENT_STATUS

- [x] ซอร์สโค้ดทั้งโปรเจกต์ (model / engine / services / Compose UI)
- [x] Unit Tests (MatcherTest: match, AND/OR, ข้อความชำระเงิน, JSON round-trip)
- [x] GitHub Actions workflow (test + assembleDebug + Release)
- [x] README ภาษาไทย
- [ ] **ยังไม่ได้คอมไพล์/Build จริง** — สภาพแวดล้อมที่สร้างโค้ดเข้าถึง Android SDK/Maven ไม่ได้ ต้องรันผ่าน GitHub Actions ครั้งแรก แล้วแก้ error ถ้ามี
- [ ] ยังไม่ได้ทดสอบติดตั้งบนเครื่องจริง
- [ ] ยังไม่ได้สร้าง GitHub Repository / Release

ขั้นต่อไป: push ขึ้น GitHub → ดู log ของ Actions → แก้ error คอมไพล์ → ทดสอบบนเครื่อง

## อัปเดต: ปรับให้ใช้กับเกม
- [x] Image Library: เพิ่มเครื่องมือครอปภาพ (ก่อนหน้านี้ใส่ทั้งภาพ ทำให้ไม่ตรงกับหน้าจอ) + ปุ่ม "ตัดจากเฟรมล่าสุด"
- [x] จับคู่ภาพแบบสี + ลองหลายขนาด (±16%) + threshold เริ่มต้น 0.80
- [x] Log / Test Mode แสดง "คะแนนตรงกัน" ของแต่ละภาพ ไว้ปรับ threshold
- [x] รองรับเกมแนวนอน: ปรับขนาดการจับภาพเมื่อหมุนจอ
- [x] แตะนานขึ้นเล็กน้อย (90 ms)
- [ ] ยังไม่ได้คอมไพล์/ทดสอบบนเครื่องจริง
