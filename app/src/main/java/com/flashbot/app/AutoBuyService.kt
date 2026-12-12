package com.flashbot.app

import android.accessibilityservice.AccessibilityService
import android.os.SystemClock
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

/**
 * กดปุ่มสั่งซื้อในแอป Shopee ให้อัตโนมัติ หลัง FlashBot เปิดหน้าสินค้า
 * (ทำงานเฉพาะช่วง armed และเฉพาะแอป com.shopee.th ตาม accessibility_service_config.xml)
 *
 * ลำดับ: "ซื้อเลย" -> (เลือกตัวเลือก) "ยืนยัน/ซื้อสินค้า" -> หน้าสรุป "สั่งสินค้า"
 * หยุดก่อนขั้นจ่ายเงินที่ต้องใส่ PIN/OTP ให้ผู้ใช้ยืนยันเอง
 */
class AutoBuyService : AccessibilityService() {

    // เรียงจากขั้นท้ายสุดไปต้น: ถ้าเห็นปุ่มขั้นท้ายให้กดก่อน
    private val stepKeywords: List<List<String>> = listOf(
        listOf("สั่งสินค้า", "สั่งซื้อ", "ยืนยันการสั่งซื้อ", "place order"),
        listOf("ยืนยัน", "ซื้อสินค้า", "ตกลง", "confirm"),
        listOf("ซื้อเลย", "ซื้อทันที", "buy now"),
    )

    private val blockList = listOf(
        "ยกเลิก", "cancel", "ลงรถเข็น", "add to cart", "แชท", "chat", "แชร์", "share", "รีวิว",
    )

    private var lastScan = 0L

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null || !AutoBuy.isArmed()) return

        val now = SystemClock.elapsedRealtime()
        if (now - lastScan < 100) return
        lastScan = now
        if (now - AutoBuy.lastClickAt < 500) return

        val root = rootInActiveWindow ?: return
        for (keywords in stepKeywords) {
            val target = findClickable(root, keywords) ?: continue
            if (target.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
                AutoBuy.clicks++
                AutoBuy.lastClickAt = SystemClock.elapsedRealtime()
                return
            }
        }
    }

    private fun findClickable(root: AccessibilityNodeInfo, keywords: List<String>): AccessibilityNodeInfo? {
        for (kw in keywords) {
            val hits = root.findAccessibilityNodeInfosByText(kw) ?: continue
            for (n in hits) {
                if (!n.isVisibleToUser || !n.isEnabled) continue
                val label = (n.text?.toString() ?: n.contentDescription?.toString() ?: "").lowercase()
                if (label.isEmpty() || label.length > 40 || blockList.any { label.contains(it) }) continue
                var cur: AccessibilityNodeInfo? = n
                var depth = 0
                while (cur != null && !cur.isClickable && depth < 5) { cur = cur.parent; depth++ }
                if (cur != null && cur.isClickable) return cur
            }
        }
        return null
    }

    override fun onInterrupt() {}
}
