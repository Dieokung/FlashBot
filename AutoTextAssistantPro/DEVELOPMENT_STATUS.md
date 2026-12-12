# DEVELOPMENT_STATUS

- [x] ซอร์สโค้ดทั้งโปรเจกต์ (model / engine / services / Compose UI)
- [x] Unit Tests (MatcherTest: match, AND/OR, ข้อความชำระเงิน, JSON round-trip)
- [x] GitHub Actions workflow (test + assembleDebug + Release)
- [x] README ภาษาไทย
- [ ] **ยังไม่ได้คอมไพล์/Build จริง** — สภาพแวดล้อมที่สร้างโค้ดเข้าถึง Android SDK/Maven ไม่ได้ ต้องรันผ่าน GitHub Actions ครั้งแรก แล้วแก้ error ถ้ามี
- [ ] ยังไม่ได้ทดสอบติดตั้งบนเครื่องจริง
- [ ] ยังไม่ได้สร้าง GitHub Repository / Release

ขั้นต่อไป: push ขึ้น GitHub → ดู log ของ Actions → แก้ error คอมไพล์ → ทดสอบบนเครื่อง
