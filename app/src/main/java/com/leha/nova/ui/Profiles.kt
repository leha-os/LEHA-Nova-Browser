package com.leha.nova.ui

import android.graphics.Color
import android.view.Gravity
import android.widget.*
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.leha.nova.BrowserActivity
import com.leha.nova.NovaApp
import com.leha.nova.R
import com.leha.nova.core.*

/** A profile owns a stable WebView storage name even if its screen position changes. */
object Profiles {
    private val sp get() = NovaApp.instance.prefs.sp
    private val palette = listOf("#116c59","#345eb4","#b74d24","#7845ac","#b22e68","#007786","#535f71","#784527")
    fun title(id: Int) = sp.getString("profile_label_$id",null)?.takeIf { it.isNotBlank() }
        ?: when(id) { 0 -> "Cá nhân"; 1 -> "Công việc"; else -> "Hồ sơ ${id+1}" }
    fun color(id: Int) = Color.parseColor(palette[index(id)])
    private fun index(id: Int) = sp.getString("profile_tint_$id",null)?.toIntOrNull()?.takeIf { it in palette.indices } ?: id%palette.size
    fun locked(id: Int) = id>=4 && id.toString() in sp.getStringSet("account_locks",emptySet()).orEmpty()
    fun initial(id: Int): String {
        val name = title(id)
        return name.substring(0,name.offsetByCodePoints(0,1)).uppercase()
    }
    private fun verify(a: BrowserActivity, block: () -> Unit) {
        val modes = BiometricManager.Authenticators.BIOMETRIC_WEAK or BiometricManager.Authenticators.DEVICE_CREDENTIAL
        if (BiometricManager.from(a).canAuthenticate(modes) != BiometricManager.BIOMETRIC_SUCCESS) {
            a.toast("Hãy thiết lập khóa màn hình trên thiết bị.")
            return
        }
        val prompt = BiometricPrompt(a,ContextCompat.getMainExecutor(a),object: BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) { block() }
        })
        prompt.authenticate(BiometricPrompt.PromptInfo.Builder().setTitle("Xác thực hồ sơ").setAllowedAuthenticators(modes).build())
    }
    fun enter(a: BrowserActivity,id: Int, block: () -> Unit) {
        if (locked(id)) verify(a,block) else block()
    }
    private fun avatar(a: BrowserActivity,id: Int,size: Int) = a.label(initial(id),size*.44f,medium=true).apply {
        gravity = Gravity.CENTER
        setTextColor(Color.WHITE)
        background = roundedBg(color(id),size)
        layoutParams = LinearLayout.LayoutParams(size.dp,size.dp).apply { gravity=Gravity.CENTER_HORIZONTAL }
    }

    fun show(a: BrowserActivity) {
        val s = a.session
        val current = s.panes[s.focused].space
        SheetKit.create(a,"Hồ sơ") { box,d ->
            val banner = LinearLayout(a).apply {
                orientation=LinearLayout.VERTICAL
                gravity=Gravity.CENTER_HORIZONTAL
                setPadding(8.dp,16.dp,8.dp,10.dp)
                background=roundedBg(a.ink(R.color.nova_surface),18)
                addView(avatar(a,current,56))
                addView(a.label(title(current),19f,medium=true).apply { setPadding(0,7.dp,0,4.dp) })
                val shared = !s.spacesSupported || current<4 && !a.prefs.isolatePanes ||
                    (current>0 && s.localTabs().any { it.profileName == null })
                addView(a.label(if (shared) "Đang dùng chung cookie" else "Phiên riêng trên thiết bị",13f,R.color.nova_text_secondary))
                addView(a.row().apply {
                    setPadding(0,14.dp,0,8.dp)
                    fun stat(value: Int,caption: String) {
                        addView(LinearLayout(a).apply {
                            orientation=LinearLayout.VERTICAL
                            gravity=Gravity.CENTER
                            addView(a.label(value.toString(),18f,medium=true))
                            addView(a.label(caption,12f,R.color.nova_text_secondary))
                        },fill())
                    }
                    stat(s.localTabs().size,"Tab")
                    stat(a.store.localBookmarks.count { !it.isFolder },"Dấu trang")
                    stat(a.store.localHistory.size,"Lịch sử")
                },LinearLayout.LayoutParams(-1,-2))
                addView(a.link("Tùy chỉnh hồ sơ") { d.dismiss(); enter(a,current) { edit(a,current) } })
            }
            box.addView(banner,LinearLayout.LayoutParams(-1,-2))
            box.addView(a.row().apply {
                setPadding(4.dp,8.dp,0,6.dp)
                addView(a.label("Tất cả hồ sơ",15f,medium=true),fill())
                addView(a.link("Thêm hồ sơ") {
                    if (!s.spacesSupported) { a.toast("Cần cập nhật Android System WebView để tạo phiên riêng.",true); return@link }
                    d.dismiss()
                    edit(a,null)
                })
            })
            s.panes.map { it.space }.sorted().chunked(2).forEach { pair ->
                box.addView(a.row().apply {
                    pair.forEach { id ->
                        val slot = s.panes.indexOfFirst { it.space == id }
                        val here = id==current
                        val tile = LinearLayout(a).apply {
                            orientation=LinearLayout.VERTICAL
                            gravity=Gravity.CENTER_HORIZONTAL
                            setPadding(8.dp,14.dp,8.dp,14.dp)
                            action(if (here) a.ink(R.color.nova_primary_soft) else a.ink(R.color.nova_surface),15) {
                                d.dismiss()
                                if (!here) a.selectSpace(slot)
                            }
                            contentDescription="Chuyển tới "+title(id)
                            setOnLongClickListener { d.dismiss(); enter(a,id) { edit(a,id) }; true }
                            addView(avatar(a,id,44))
                            addView(a.label(title(id),14.5f,medium=true).apply { setPadding(0,8.dp,0,3.dp) })
                            val detail=when {
                                here -> "Đang dùng"
                                locked(id) -> "Đã khóa"
                                slot < s.paneCount -> "Đang mở"
                                else -> "${s.localTabs(slot).size} tab"
                            }
                            addView(a.label(detail,12f,if (here) R.color.nova_primary else R.color.nova_text_secondary))
                        }
                        addView(tile,fill().apply { setMargins(4.dp,4.dp,4.dp,4.dp) })
                    }
                    if (pair.size==1) addView(android.view.View(a),fill())
                })
            }
        }
    }

    private fun edit(a: BrowserActivity,id: Int?) {
        val box=LinearLayout(a).apply {
            orientation=LinearLayout.VERTICAL
            setPadding(20.dp,10.dp,20.dp,0)
        }
        val name=EditText(a).apply {
            hint="Tên hồ sơ"
            setSingleLine()
            if (id!=null) setText(title(id))
            filters=arrayOf(android.text.InputFilter.LengthFilter(44))
        }
        box.addView(name)
        var selected=id?.let { index(it) } ?: (a.session.panes.size%palette.size)
        val tones = a.row()
        fun render() {
            tones.removeAllViews()
            palette.forEachIndexed { i,c ->
                tones.addView(a.label(if (i==selected) "✓" else "",17f,medium=true).apply {
                    gravity=Gravity.CENTER
                    setTextColor(Color.WHITE)
                    contentDescription="Màu ${i+1}"
                    action(Color.parseColor(c),24) { selected=i; render() }
                },LinearLayout.LayoutParams(0,36.dp,1f).apply { setMargins(2.dp,10.dp,2.dp,10.dp) })
            }
        }
        render()
        box.addView(tones)
        val lock=CheckBox(a).apply {
            text="Xác thực khi mở hồ sơ"
            isChecked=id!=null && locked(id)
        }
        if (id == null || id>=4) box.addView(lock)
        MaterialAlertDialogBuilder(a).setTitle(if (id==null) "Thêm hồ sơ" else "Tùy chỉnh hồ sơ")
            .setView(box).setNegativeButton("Hủy",null).setPositiveButton("Lưu") { _,_ ->
                fun save() {
                    val s=a.session
                    val slot=if (id==null) s.addProfile() else s.panes.indexOfFirst { it.space==id }
                    if (slot<0) return
                    val space=s.panes[slot].space
                    val locks=sp.getStringSet("account_locks",emptySet()).orEmpty().toMutableSet()
                    if (lock.isChecked) locks.add(space.toString()) else locks.remove(space.toString())
                    sp.edit().putString("profile_label_$space",name.text.toString().trim())
                        .putString("profile_tint_$space",selected.toString()).putStringSet("account_locks",locks).apply()
                    if (id==null) a.activateSpace(slot) else { a.renderPanes(); show(a) }
                }
                if (id==null && lock.isChecked || id!=null && !locked(id) && lock.isChecked) verify(a,::save)
                else save()
            }.show()
    }
}
