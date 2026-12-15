package com.leha.nova

import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.TextView
import com.leha.nova.ui.MenuSheet
import com.leha.nova.ui.Notes
import com.leha.nova.data.Note
import java.io.File
import java.util.concurrent.TimeUnit
import org.junit.Test
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowDialog
import org.robolectric.Shadows.shadowOf
import org.robolectric.Robolectric

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "vi-rVN-w390dp-h844dp-port-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class UiTest {
    private fun View.descendants(): Sequence<View> = sequence {
        yield(this@descendants)
        if (this@descendants is ViewGroup) for (i in 0 until childCount) yieldAll(getChildAt(i).descendants())
    }
    private fun settle() = shadowOf(Looper.getMainLooper()).idleFor(900,TimeUnit.MILLISECONDS)
    private fun capture(view: View, name: String) {
        settle()
        val bitmap = Bitmap.createBitmap(view.width,view.height,Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bitmap))
        File("build/snapshots/$name.png").also { it.parentFile!!.mkdirs() }.outputStream().use {
            bitmap.compress(Bitmap.CompressFormat.PNG,100,it)
        }
        bitmap.recycle()
    }
    private fun View.button(text: String) = descendants().filterIsInstance<TextView>()
        .first { it.text.toString() == text && it.isShown }

    @Test fun phone() {
        val a = Robolectric.buildActivity(BrowserActivity::class.java).setup().get()
        val root = a.window.decorView
        android.provider.Settings.Global.putFloat(a.contentResolver,android.provider.Settings.Global.ANIMATOR_DURATION_SCALE,0f)
        a.currentTab()!!.apply { url="https://example.org"; pageHost="example.org"; title="Tài liệu dự án" }
        repeat(3) { a.newTab() }
        a.newTab()!!.apply {
            url="https://m.youtube.com/watch?v=test"; pageHost="m.youtube.com"
            title="Hẹn Kiếp Phu Thê – Tuyển tập nhạc trữ tình"
        }
        a.updateBar()
        settle()
        val full = a.split.width
        assertTrue(full>0)
        a.side.toggle()
        capture(root,"tabs")
        assertEquals(full,a.split.width)
        assertTrue(a.side.opened)
        a.side.toggle()
        settle()
        assertFalse(a.side.opened)
        capture(a.bar,"bar")
        assertEquals("m.youtube.com",a.bar.input.text.toString())
        a.bar.focusInput()
        assertTrue(a.bar.input.text.toString().endsWith("watch?v=test"))
        a.bar.clearEditing()
        settle()
        MenuSheet.show(a)
        val menu = ShadowDialog.getLatestDialog()
        capture(menu.window!!.decorView,"menu")
        menu.dismiss()
        for (mode in 0..3) {
            a.prefs.sp.edit().putInt("menu_layout",mode).apply()
            MenuSheet.show(a)
            val sheet = ShadowDialog.getLatestDialog()
            settle()
            val item = sheet.window!!.decorView.descendants().first { it.contentDescription == "Ghi chú" }
            assertTrue(item.width > 0)
            if (mode == 2) capture(sheet.window!!.decorView,"compact")
            sheet.dismiss()
        }
        val old = Note.from(org.json.JSONObject().put("text","Soạn nội dung cho buổi họp thứ Sáu.").put("id",7L).put("time",1769751000000L))
        a.store.notes.add(old)
        Notes.edit(a,old)
        val dialog = ShadowDialog.getLatestDialog()
        val editor = dialog.window!!.decorView
        settle()
        val fields = editor.descendants().filterIsInstance<EditText>().toList()
        fields[0].setText("Kế hoạch tuần này")
        val body = fields[1]
        assertEquals(old.text,body.text.toString())
        body.append("\n\nChốt lịch với nhóm thiết kế và gửi tài liệu trước một ngày.")
        body.setSelection(0,13)
        editor.button("B").performClick()
        body.setSelection(body.length())
        capture(editor,"editor")
        editor.button("Lưu").performClick()
        val saved = Note.from(a.store.notes.single().toJson())
        assertEquals("Kế hoạch tuần này",saved.title)
        assertTrue(saved.styles.contains("Đậm"))
        Notes.edit(a,saved)
        settle()
        val reopened = ShadowDialog.getLatestDialog()
        val content = reopened.window!!.decorView.descendants().filterIsInstance<EditText>().last()
        assertEquals(saved.text,content.text.toString())
        assertTrue(content.text.getSpans(0,13,android.text.style.StyleSpan::class.java).isNotEmpty())
        reopened.dismiss()
    }

    @Test @Config(qualifiers="vi-rVN-w1024dp-h768dp-land-mdpi")
    fun tablet() {
        val a = Robolectric.buildActivity(BrowserActivity::class.java).setup().get()
        settle()
        val width = a.split.width
        a.side.toggle()
        settle()
        assertTrue(a.split.width in 1 until width)
        a.side.toggle()
        settle()
        assertEquals(width,a.split.width)
    }

    /** Scenery fixtures stand in for images supplied by the system document picker. */
    private fun landscape(i: Int): Bitmap {
        val bmp = Bitmap.createBitmap(400,400,Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val p = android.graphics.Paint(1)
        val hues = listOf(188f,34f,219f,156f,338f,244f,88f,262f,18f)
        val hue = hues[i%hues.size]
        fun color(h: Float,s: Float,v: Float) = android.graphics.Color.HSVToColor(floatArrayOf(h,s,v))
        p.shader = android.graphics.LinearGradient(0f,0f,0f,340f,color(hue,.54f,.84f),0xffffe4ab.toInt(),android.graphics.Shader.TileMode.CLAMP)
        c.drawPaint(p)
        p.shader = null
        p.color = 0xfffff1cc.toInt()
        c.drawCircle((87+i*133%220).toFloat(),(132-i*37%66).toFloat(),(39+i*41%41).toFloat(),p)
        for (j in 0..4) {
            p.color = color(hue+7*j,.27f+j*.1f,.76f-.128f*j)
            val path = android.graphics.Path()
            path.moveTo(0f,400f)
            for (x in 0..400 step 3) {
                val y = 181+j*44 + 47*kotlin.math.sin(x*.011+j+i*4.7)+19*kotlin.math.cos(x*.021-j*1.3+i)
                path.lineTo(x.toFloat(),y.toFloat())
            }
            path.lineTo(400f,400f)
            c.drawPath(path,p)
        }
        return bmp
    }
    @Test fun photos() {
        val a = Robolectric.buildActivity(BrowserActivity::class.java).setup().get()
        val dir = File(a.filesDir,"attachments").apply { mkdirs() }
        val json = org.json.JSONArray()
        repeat(9) {
            val id = java.util.UUID.randomUUID().toString()
            File(dir,id).outputStream().use { dest -> landscape(it).compress(Bitmap.CompressFormat.PNG,100,dest) }
            json.put(org.json.JSONObject().put("id",id).put("mime","image/png").put("name","hinh$it.png"))
        }
        android.graphics.BitmapFactory.decodeFile(dir.listFiles()!!.first().absolutePath)?.recycle()
        val n = Note(45L,"Chọn bảng màu và ánh sáng cho từng khung cảnh.",1769751000000L,"[]",json.toString(),"Sắc màu miền núi")
        Notes.edit(a,n)
        val d = ShadowDialog.getLatestDialog()
        val v = d.window!!.decorView
        repeat(12) { settle(); Thread.sleep(40) }
        capture(v,"photos")
        val tiles = v.descendants().filter { it.contentDescription?.startsWith("Ảnh ") == true && it is android.widget.ImageView }.toList()
        assertEquals(9,tiles.size)
        assertTrue(tiles[0].width > 0)
        assertEquals(tiles[0].width,tiles[0].height)
        assertSame(tiles[0].parent.parent,tiles[2].parent.parent)
        assertNotSame(tiles[0].parent.parent,tiles[3].parent.parent)
        tiles[2].performClick()
        val preview = ShadowDialog.getLatestDialog()
        assertNotSame(d,preview)
        settle()
        val pager = preview.window!!.decorView.descendants().filterIsInstance<androidx.viewpager2.widget.ViewPager2>().first()
        assertEquals(2,pager.currentItem)
        pager.setCurrentItem(3,false)
        settle()
        assertEquals(3,pager.currentItem)
        preview.dismiss()
        v.descendants().first { it.contentDescription == "Gỡ ảnh 2" }.performClick()
        v.button("Lưu").performClick()
        assertEquals(8,org.json.JSONArray(a.store.notes.first { it.id == n.id }.files).length())
        assertFalse(File(dir,json.getJSONObject(1).getString("id")).exists())
    }

    @Test fun spaces() {
        val a = Robolectric.buildActivity(BrowserActivity::class.java).setup().get()
        val s = a.session
        val root = a.window.decorView
        android.provider.Settings.Global.putFloat(a.contentResolver,android.provider.Settings.Global.ANIMATOR_DURATION_SCALE,0f)
        val first = a.currentTab()!!
        val other = a.newTab("https://example.org/one")!!
        a.switchToTab(first)
        a.setSplit(com.leha.nova.ui.SplitLayout.DUAL_H)
        settle()
        assertEquals(2,s.localTabs(0).size)
        assertNotSame(other,s.tabInPane(1))
        assertEquals(1,s.localTabs(1).size)
        val second = s.tabInPane(1)!!
        second.pageHost = "example.org"
        other.pageHost = "example.org"
        second.chooseDevice("Pixel 9")
        second.savedZoom = 135
        assertNull(other.device)
        assertEquals(100,other.savedZoom)
        a.focusPane(1)
        a.updateBar()
        shadowOf(Looper.getMainLooper()).idleFor(5,TimeUnit.SECONDS)
        capture(root,"panes")
        assertTrue(root.descendants().any { it is android.widget.HorizontalScrollView && it.isShown && it.height>0 })
        com.leha.nova.ui.SplitSheet.show(a)
        val splitMenu = ShadowDialog.getLatestDialog()
        capture(splitMenu.window!!.decorView,"layout")
        splitMenu.dismiss()
        root.descendants().first { it.contentDescription == "Ô 2 · Địa chỉ" }.performClick()
        val ad = ShadowDialog.getLatestDialog()
        val field = ad.window!!.decorView.descendants().filterIsInstance<EditText>().first()
        field.setText("https://example.org/two")
        ad.window!!.decorView.button("Mở").performClick()
        assertEquals("https://example.org/two",second.currentUrl)
        assertSame(first,s.tabInPane(0))
        val added = a.newTab("https://example.org/three")!!
        assertEquals(1,added.space)
        a.closeTab(added,false)
        assertSame(second,s.current())
        a.togglePane(1)
        settle()
        assertEquals(View.GONE,a.split.getChildAt(0).visibility)
        assertEquals(a.split.height,a.split.getChildAt(1).height)
        a.togglePane(1)
        settle()
        assertEquals(View.VISIBLE,a.split.getChildAt(0).visibility)
        a.closePane(0)
        assertSame(second,s.current())
        assertEquals(1,s.localTabs().size)
        a.setSplit(com.leha.nova.ui.SplitLayout.QUAD)
        settle()
        assertSame(first,s.tabInPane(1))
        assertEquals(2,s.localTabs(1).size)
        assertEquals(4,s.visibleTabs().map { it.space }.distinct().size)
        a.focusPane(2)
        a.closeAllTabs()
        assertSame(second,s.tabInPane(0))
        assertSame(first,s.tabInPane(1))
        val restored = com.leha.nova.browser.Session(a)
        restored.restore(s.toJson())
        assertEquals(s.panes.map { it.space },restored.panes.map { it.space })
        assertEquals(s.tabs.map { it.space },restored.tabs.map { it.space })
        a.setSplit(com.leha.nova.ui.SplitLayout.SINGLE)
        a.selectSpace(s.panes.indexOfFirst { it.space == 0 })
        assertSame(first,s.current())
    }

    @Test fun mediaTools() {
        val a = Robolectric.buildActivity(BrowserActivity::class.java).setup().get()
        val media = com.leha.nova.media.StreamTools
        assertEquals(62000L,media.timestamp("1:02"))
        assertEquals(3661000L,media.timestamp("1:01:01"))
        assertNull(media.timestamp("5:61"))
        a.prefs.sp.edit().putStringSet(media.BLOCK,setOf("example.org")).apply()
        assertTrue(media.blocked("https://cdn.example.org/a.mp4"))
        assertFalse(media.blocked("https://otherexample.org/a.mp4"))
        val tracks = com.leha.nova.media.Downloader.subtitles("https://example.com/hls/master.m3u8","""#EXTM3U
#EXT-X-MEDIA:TYPE=SUBTITLES,LANGUAGE="vi",URI="vi.m3u8"
#EXT-X-MEDIA:TYPE=SUBTITLES,LANGUAGE="en-US",URI="../en.vtt"
#EXT-X-MEDIA:TYPE=SUBTITLES,LANGUAGE="fr",URI="fr.vtt"
""")
        assertEquals(2,tracks.size)
        assertEquals("https://example.com/hls/vi.m3u8",tracks["vi"])
        assertEquals("https://example.com/en.vtt",tracks["en"])
        com.leha.nova.ui.MediaSheet.show(a)
        val d = ShadowDialog.getLatestDialog()
        capture(d.window!!.decorView,"media")
        d.dismiss()
        a.prefs.sp.edit().putBoolean(media.WIFI,true).apply()
        com.leha.nova.ui.PageImages.show(a,a.currentTab()!!,listOf("https://example.org/1.png","https://example.org/2.jpg"))
        val picker = ShadowDialog.getLatestDialog()
        settle()
        picker.window!!.decorView.button("Chọn hết").performClick()
        assertTrue(picker.window!!.decorView.button("Tải ảnh (2)").isEnabled)
        picker.dismiss()
    }

    @Test fun accounts() {
        val a = Robolectric.buildActivity(BrowserActivity::class.java).setup().get()
        val s=a.session
        val original=a.currentTab()!!
        val u="https://example.org/"
        a.store.addHistory(u,"Cá nhân",0)
        a.store.addBookmark("Đọc sau",u)
        a.store.addHistory(u,"Công việc",1)
        a.store.addHistory(u+"study","Tài liệu",0)
        a.prefs.sp.edit().putString("profile_label_2","Học tập").putString("profile_label_3","Mua sắm").apply()
        com.leha.nova.ui.Profiles.show(a)
        val d=ShadowDialog.getLatestDialog()
        capture(d.window!!.decorView,"profiles")
        d.dismiss()
        a.selectSpace(1)
        assertEquals(1,a.store.activeSpace)
        assertTrue(a.store.localBookmarks.isEmpty())
        assertEquals("Công việc",a.store.localHistory.single().title)
        a.store.addBookmark("Công việc",u)
        a.store.clearHistory()
        assertEquals(2,a.store.history.size)
        a.selectSpace(1)
        assertSame(original,a.currentTab())
        assertEquals("Đọc sau",a.store.localBookmarks.single().title)
        val extra=s.addProfile()
        assertEquals(4,extra)
        val t=s.create("https://example.com/",false,extra)
        s.show(t,extra)
        assertEquals("nova_pane_5",t.profileName)
        assertNotEquals(t.profileName,s.profileFor(extra,true))
        s.swapSlots(extra,0)
        assertSame(t,s.current())
        val restored=com.leha.nova.browser.Session(a)
        restored.restore(s.toJson())
        assertEquals(5,restored.panes.size)
        assertEquals("nova_pane_5",restored.current()?.profileName)
        assertEquals(4,restored.current()?.space)
        s.swapSlots(extra,0)
        com.leha.nova.ui.Extensions.show(a)
        val ext=ShadowDialog.getLatestDialog()
        capture(ext.window!!.decorView,"extensions")
        ext.dismiss()
    }
}
