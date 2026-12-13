// LumiaUX, 2026-12-13. HyperOS adaptation based on CherryPick Icons 0.3.3 (GPL-3.0).
package com.cosmod.launcherglass.hyperos

import android.graphics.*

/** Original monochrome artwork for system apps that supply a flattened tile. */
internal object SystemMarks {
    private val kinds = mapOf(
        "com.miui.gallery" to "gallery", "com.google.android.apps.photos" to "gallery",
        "com.miui.securitycenter" to "security", "com.miui.securitymanager" to "security",
        "com.android.contacts.activities.TwelveKeyDialer" to "dialer",
        "com.android.dialer" to "dialer", "com.google.android.dialer" to "dialer",
        "com.miui.dialer" to "dialer", "com.android.settings" to "settings",
        "com.miui.weather2" to "weather", "com.miui.weather" to "weather",
        "com.android.deskclock" to "clock", "com.google.android.deskclock" to "clock",
        "com.miui.notes" to "notes", "com.google.android.keep" to "notes",
        "com.android.contacts" to "contacts", "com.google.android.contacts" to "contacts",
        "com.android.camera" to "camera", "com.google.android.GoogleCamera" to "camera",
        "com.android.mms" to "messages", "com.google.android.apps.messaging" to "messages",
        "com.android.soundrecorder" to "audio", "com.miui.soundrecorder" to "audio",
        "com.miui.camera" to "camera", "com.xiaomi.camera" to "camera",
        "com.android.providers.downloads.ui" to "download"
    )

    fun create(pkg: String): Bitmap? {
        val kind = kinds[pkg] ?: return null
        val image = Bitmap.createBitmap(256, 256, Bitmap.Config.ARGB_8888)
        val c = Canvas(image)
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        fun outline(width: Float) {
            p.style = Paint.Style.STROKE
            p.strokeWidth = width
        }
        fun hole() {
            p.xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR)
        }
        fun polygon(vararg xy: Float) {
            val path = Path()
            path.moveTo(xy[0], xy[1])
            for (i in 2 until xy.size step 2) path.lineTo(xy[i], xy[i+1])
            path.close()
            c.drawPath(path,p)
        }
        when (kind) {
            "gallery" -> {
                repeat(8) {
                    c.drawRoundRect(109f,28f,147f,98f,19f,19f,p)
                    c.rotate(45f,128f,128f)
                }
                c.drawCircle(128f,128f,20f,p)
            }
            "security" -> {
                val shield = Path().apply {
                    moveTo(120f,23f)
                    quadTo(128f,20f,136f,23f)
                    lineTo(210f,49f)
                    quadTo(222f,53f,222f,66f)
                    cubicTo(222f,149f,204f,195f,139f,231f)
                    quadTo(128f,237f,117f,231f)
                    cubicTo(52f,195f,34f,149f,34f,66f)
                    quadTo(34f,53f,46f,49f)
                    close()
                }
                c.drawPath(shield,p)
                hole()
                c.drawPath(Path().apply {
                    moveTo(140f,56f)
                    quadTo(145f,49f,144f,60f)
                    lineTo(135f,106f)
                    lineTo(171f,106f)
                    quadTo(179f,106f,174f,114f)
                    lineTo(111f,194f)
                    quadTo(104f,202f,106f,191f)
                    lineTo(118f,139f)
                    lineTo(83f,139f)
                    quadTo(75f,139f,80f,131f)
                    close()
                },p)
            }
            "dialer" -> {
                c.drawPath(Path().apply {
                    moveTo(44f,30f)
                    cubicTo(58f,19f,74f,19f,83f,34f)
                    lineTo(106f,74f)
                    cubicTo(112f,85f,109f,94f,100f,101f)
                    lineTo(87f,112f)
                    quadTo(82f,116f,86f,124f)
                    cubicTo(97f,143f,113f,159f,132f,170f)
                    quadTo(140f,174f,144f,169f)
                    lineTo(155f,156f)
                    cubicTo(162f,147f,171f,144f,182f,150f)
                    lineTo(222f,173f)
                    cubicTo(237f,182f,237f,198f,226f,212f)
                    cubicTo(207f,237f,181f,238f,149f,225f)
                    cubicTo(97f,204f,52f,159f,31f,107f)
                    cubicTo(18f,75f,19f,49f,44f,30f)
                    close()
                },p)
            }
            "settings" -> {
                c.drawCircle(128f,128f,108f,p)
                hole()
                c.drawCircle(128f,128f,96f,p)
                p.xfermode=null
                repeat(24) {
                    c.drawRoundRect(122f,34f,134f,55f,3f,3f,p)
                    c.rotate(15f,128f,128f)
                }
                c.drawCircle(128f,128f,82f,p)
                hole()
                c.drawCircle(128f,128f,64f,p)
                p.xfermode=null
                repeat(3) {
                    c.drawRoundRect(120f,58f,136f,129f,6f,6f,p)
                    c.rotate(120f,128f,128f)
                }
                c.drawCircle(128f,128f,24f,p)
                hole()
                c.drawCircle(128f,128f,10f,p)
            }
            "clock" -> {
                outline(17f)
                c.drawCircle(128f,128f,91f,p)
                c.drawLine(128f,128f,128f,69f,p)
                c.drawLine(128f,128f,173f,153f,p)
            }
            "weather" -> {
                c.drawCircle(82f,148f,47f,p)
                c.drawCircle(132f,117f,56f,p)
                c.drawCircle(185f,154f,41f,p)
                c.drawRect(82f,132f,185f,195f,p)
            }
            "notes" -> {
                c.drawRoundRect(45f,31f,211f,225f,25f,25f,p)
                hole()
                outline(14f)
                for (y in listOf(84f,126f,168f)) c.drawLine(80f,y,if(y==168f)136f else 176f,y,p)
            }
            "contacts" -> {
                c.drawCircle(128f,82f,46f,p)
                c.drawRoundRect(42f,147f,214f,220f,36f,36f,p)
            }
            "camera" -> {
                c.drawRoundRect(25f,66f,231f,208f,32f,32f,p)
                c.drawRoundRect(85f,40f,171f,97f,18f,18f,p)
                hole()
                outline(15f)
                c.drawCircle(128f,135f,42f,p)
            }
            "messages" -> {
                c.drawRoundRect(28f,46f,228f,194f,60f,60f,p)
                polygon(60f,164f,48f,220f,121f,180f)
                hole()
                for (x in listOf(84f,128f,172f)) c.drawCircle(x,121f,11f,p)
            }
            "audio" -> {
                outline(17f)
                listOf(24f,51f,89f,60f,38f).forEachIndexed { i, h ->
                    c.drawLine(48f+i*40f,128f-h,48f+i*40f,128f+h,p)
                }
            }
            "download" -> {
                outline(18f)
                c.drawLine(128f,36f,128f,163f,p)
                c.drawLine(72f,110f,128f,166f,p)
                c.drawLine(184f,110f,128f,166f,p)
                c.drawLine(48f,213f,208f,213f,p)
            }
        }
        return image
    }
}
