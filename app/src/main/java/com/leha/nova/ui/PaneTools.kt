package com.leha.nova.ui

import android.view.Gravity
import android.widget.*
import android.view.inputmethod.EditorInfo
import com.leha.nova.BrowserActivity
import com.leha.nova.R
import com.leha.nova.core.*

object PaneTools {
    fun editAddress(a: BrowserActivity, i: Int) {
        val input = EditText(a).apply {
            setSingleLine()
            inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_URI
            imeOptions = EditorInfo.IME_ACTION_GO
            hint = a.getString(R.string.address_hint)
            setText(UrlUtils.displayUrl(a.session.tabInPane(i)?.url))
            setSelectAllOnFocus(true)
            textSize = 16f
        }
        val d = SheetKit.create(a,"Ô ${a.session.panes[i].space+1}") { box,dialog ->
            fun go() {
                if (input.text.isBlank()) return
                dialog.dismiss()
                a.focusPane(i)
                a.onSubmit(input.text.toString())
            }
            box.addView(input,LinearLayout.LayoutParams(-1,52.dp))
            input.setOnEditorActionListener { _,_,_ -> go(); true }
            box.addView(a.row().apply {
                addView(a.link("Xóa") { input.text.clear() },fill())
                addView(a.link("Trang chủ") { dialog.dismiss(); a.focusPane(i); a.goHome() },fill())
                addView(a.link("Mở",true) { go() },fill())
            })
        }
        d.window?.setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE)
        input.requestFocus()
        input.selectAll()
    }

    fun options(a: BrowserActivity,i: Int) {
        val s = a.session
        val tab = s.tabInPane(i) ?: return
        SheetKit.create(a,"Ô ${tab.space+1}") { box,d ->
            fun item(label: String, value: String = "", fn: () -> Unit) {
                box.addView(a.row().apply {
                    minimumHeight = 48.dp
                    addView(a.label(label), fill())
                    addView(a.label(value,13f,R.color.nova_primary,true))
                    action { d.dismiss(); fn() }
                })
            }
            val status = when {
                tab.profileError -> "Không mở được hồ sơ"
                !s.spacesSupported -> "WebView dùng chung cookie"
                tab.incognito -> "Ẩn danh"
                tab.space < 4 && !a.prefs.isolatePanes -> "Tách phiên đang tắt"
                tab.space != 0 && tab.profileName == null -> "Phiên chung · mở tab mới để tách"
                else -> "Hồ sơ ${tab.space+1}"
            }
            box.addView(a.label(status,13f,R.color.nova_text_secondary))
            item("Hồ sơ",Profiles.title(tab.space).take(18)) { Profiles.show(a) }
            item("Địa chỉ") { editAddress(a,i) }
            item("Tab",s.localTabs(i).size.toString()) { TabsSheet.show(a) }
            item("Thiết bị",tab.deviceFor(tab.pageHost) ?: tab.device ?: "Mặc định") { MenuSheet.showUserAgent(a) }
            item("Thu phóng","${tab.pageZoom}%") { MenuSheet.showZoom(a) }
            item("Proxy",a.proxyById(s.panes[i].proxyId)?.name ?: "Trực tiếp") { SplitSheet.showProxyPicker(a,i) }
            box.rule()
            item(if (a.split.expanded == i) "Trở lại bố cục chia" else "Phóng to ô") { a.togglePane(i) }
            item("Ẩn ô này") { a.closePane(i) }
        }
    }

    fun dock(a: BrowserActivity): LinearLayout = a.row().apply {
        setPadding(5.dp,2.dp,5.dp,2.dp)
        setBackgroundColor(a.ink(R.color.nova_surface))
        fun button(icon: Int, title: String, fn: () -> Unit) {
            addView(a.icon(icon,title,click = fn),LinearLayout.LayoutParams(0,44.dp,1f))
        }
        button(R.drawable.ic_side,"Bảng bên") { a.side.toggle() }
        button(R.drawable.ic_left,"Quay lại") { a.currentTab()?.webView?.goBack() }
        button(R.drawable.ic_right,"Tiến tới") { a.currentTab()?.webView?.goForward() }
        button(R.drawable.ic_railhome,"Trang chủ") { a.goHome() }
        button(R.drawable.ic_plus,"Thêm tab") { a.newTab() }
        button(R.drawable.ic_pane,"Bố cục") { SplitSheet.show(a) }
        button(R.drawable.ic_note,"Ghi chú") { Notes.show(a) }
        button(R.drawable.ic_more,"Menu") { MenuSheet.show(a) }
    }
}
