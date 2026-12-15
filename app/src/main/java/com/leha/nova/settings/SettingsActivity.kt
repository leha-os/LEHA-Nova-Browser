/*
 * Nova LEHA Browser
 * Copyright (c) 2026 Le Ha. All rights reserved.
 */
package com.leha.nova.settings

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.MenuItem
import android.widget.EditText
import android.widget.LinearLayout
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.preference.EditTextPreference
import androidx.preference.ListPreference
import androidx.preference.MultiSelectListPreference
import androidx.preference.Preference
import androidx.preference.PreferenceFragmentCompat
import androidx.preference.SwitchPreferenceCompat
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.leha.nova.BuildConfig
import com.leha.nova.NovaApp
import com.leha.nova.R
import com.leha.nova.adblock.AdBlocker
import com.leha.nova.core.Fmt
import com.leha.nova.core.dp
import com.leha.nova.core.toast
import com.leha.nova.data.Prefs
import com.leha.nova.proxy.NetEngine
import com.leha.nova.security.LockActivity
import com.leha.nova.data.Backup
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import com.leha.nova.ui.SheetKit
import android.text.InputType

class SettingsActivity : AppCompatActivity() {

    private val exporter = registerForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        uri?.let { password(it, false) }
    }
    private val importer = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let { password(it, true) }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_settings)
        setSupportActionBar(findViewById(R.id.toolbar))
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.settings_root)) { v, insets ->
            val s = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(s.left, s.top, s.right, s.bottom)
            insets
        }
        if (savedInstanceState == null) {
            val screen = intent.getStringExtra(EXTRA_SCREEN)
            supportFragmentManager.beginTransaction().replace(R.id.settings_container, SettingsFragment.of("root")).commit()
            if (screen != null) open(screen)
        }
        supportFragmentManager.addOnBackStackChangedListener { updateTitle() }
        updateTitle()
    }

    private fun updateTitle() {
        val f = supportFragmentManager.findFragmentById(R.id.settings_container) as? SettingsFragment
        title = f?.screenTitle(this) ?: getString(R.string.settings)
    }

    fun open(screen: String) {
        supportFragmentManager.beginTransaction()
            .setCustomAnimations(R.anim.slide_in_right, R.anim.slide_out_left, R.anim.slide_in_left, R.anim.slide_out_right)
            .replace(R.id.settings_container, SettingsFragment.of(screen))
            .addToBackStack(screen)
            .commit()
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        if (item.itemId == android.R.id.home) { onBackPressedDispatcher.onBackPressed(); return true }
        return super.onOptionsItemSelected(item)
    }

    fun exportBackup() = exporter.launch("NovaLEHA-${System.currentTimeMillis()}.nova")
    fun importBackup() = importer.launch(arrayOf("*/*"))

    private fun password(uri: Uri, restoring: Boolean) {
        val form = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(22.dp,0,22.dp,0)
        }
        fun field(label: String): android.widget.EditText {
            val (layout,input) = SheetKit.textField(this,label)
            input.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            form.addView(layout)
            return input
        }
        val key = field("Mật khẩu bản sao")
        val confirm = if (restoring) null else field("Nhập lại mật khẩu")
        val dialog = MaterialAlertDialogBuilder(this)
            .setTitle(if (restoring) "Khôi phục dữ liệu?" else "Mã hóa bản sao")
            .setMessage(if (restoring) "Dữ liệu được khôi phục sẽ thay thế dữ liệu hiện tại. Chỉ dùng tệp của bạn. Để trống mật khẩu với JSON 1.0.0."
                else "Dùng ít nhất 8 ký tự và giữ mật khẩu ở nơi an toàn. Không thể mở bản sao nếu quên mật khẩu.")
            .setView(form).setNegativeButton("Hủy",null)
            .setPositiveButton(if (restoring) "Khôi phục" else "Sao lưu",null).show()
        dialog.getButton(-1).setOnClickListener {
            if (confirm != null && (key.length() < 8 || key.text.toString() != confirm.text.toString())) {
                confirm.error = "Mật khẩu quá ngắn hoặc không khớp"
                return@setOnClickListener
            }
            val pass = CharArray(key.length()) { key.text[it] }
            key.text.clear(); confirm?.text?.clear()
            dialog.dismiss()
            val progress = MaterialAlertDialogBuilder(this)
                .setMessage(if (restoring) "Đang kiểm tra và khôi phục…" else "Đang mã hóa và sao lưu…")
                .setCancelable(false).show()
            lifecycleScope.launch {
                val app = NovaApp.instance
                try {
                    if (restoring) Backup.restore(app,uri,pass) else Backup.export(app,uri,pass)
                    toast(if (restoring) R.string.restore_done else R.string.backup_done)
                    if (restoring) finish()
                } catch (_: Exception) {
                    toast(if (restoring) "Không thể khôi phục. Kiểm tra mật khẩu, tệp và dung lượng trống."
                        else "Không thể sao lưu. Kiểm tra quyền ghi và dung lượng.",true)
                } finally {
                    pass.fill(0.toChar())
                    if (!isDestroyed) progress.dismiss()
                }
            }
        }
    }

    companion object {
        const val EXTRA_SCREEN = "screen"
    }
}

class SettingsFragment : PreferenceFragmentCompat() {

    private val screen get() = requireArguments().getString("screen") ?: "root"
    private val app get() = NovaApp.instance

    override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
        val res = when (screen) {
            "general" -> R.xml.pref_general
            "appearance" -> R.xml.pref_appearance
            "layout" -> R.xml.pref_layout
            "content" -> R.xml.pref_content
            "adblock" -> R.xml.pref_adblock
            "downloads" -> R.xml.pref_downloads
            "media" -> R.xml.pref_media
            "advanced" -> R.xml.pref_advanced
            "privacy" -> R.xml.pref_privacy
            "security" -> R.xml.pref_security
            "proxy" -> R.xml.pref_proxy
            "ai" -> R.xml.pref_ai
            "backup" -> R.xml.pref_backup
            "about" -> R.xml.pref_about
            else -> R.xml.pref_root
        }
        setPreferencesFromResource(res, rootKey)
        setup()
    }

    fun screenTitle(ctx: android.content.Context): String = when (screen) {
        "general" -> ctx.getString(R.string.pref_general)
        "appearance" -> ctx.getString(R.string.pref_appearance)
        "layout" -> ctx.getString(R.string.pref_layout)
        "content" -> ctx.getString(R.string.pref_content)
        "adblock" -> ctx.getString(R.string.pref_adblock)
        "downloads" -> ctx.getString(R.string.pref_downloads)
        "media" -> ctx.getString(R.string.pref_media)
        "advanced" -> ctx.getString(R.string.pref_advanced)
        "privacy" -> ctx.getString(R.string.pref_privacy)
        "security" -> ctx.getString(R.string.pref_security)
        "proxy" -> ctx.getString(R.string.pref_proxy)
        "ai" -> ctx.getString(R.string.pref_ai)
        "backup" -> ctx.getString(R.string.pref_backup)
        "about" -> ctx.getString(R.string.pref_about)
        else -> ctx.getString(R.string.settings)
    }

    private fun click(key: String, action: () -> Unit) {
        findPreference<Preference>(key)?.setOnPreferenceClickListener { action(); true }
    }

    private fun setup() {
        val act = requireActivity() as SettingsActivity
        // Root navigation
        listOf("general", "appearance", "layout", "content", "adblock", "downloads", "media", "advanced",
            "privacy", "security", "proxy", "ai", "backup", "about").forEach { s -> click("screen_$s") { act.open(s) } }

        findPreference<ListPreference>(Prefs.K.LANGUAGE)?.setOnPreferenceChangeListener { _, _ ->
            view?.post { app.applyLanguage() }; true
        }
        findPreference<ListPreference>(Prefs.K.DARK_MODE)?.setOnPreferenceChangeListener { _, _ ->
            view?.post { app.applyNightMode() }; true
        }
        findPreference<MultiSelectListPreference>(Prefs.K.TOOLBAR_BUTTONS)?.setOnPreferenceChangeListener { _, v ->
            @Suppress("UNCHECKED_CAST")
            val set = v as Set<String>
            if (!set.contains("menu")) { act.toast(R.string.menu_required); false } else true
        }
        findPreference<ListPreference>(Prefs.K.DOH)?.setOnPreferenceChangeListener { _, _ -> NetEngine.invalidate(); true }
        findPreference<MultiSelectListPreference>(Prefs.K.FILTER_LISTS)?.apply {
            entries = AdBlocker.SOURCES.map { it.title }.toTypedArray()
            entryValues = AdBlocker.SOURCES.map { it.id }.toTypedArray()
        }
        click("update_filters") {
            act.toast(R.string.updating_filters)
            app.background.execute {
                val n = app.adBlocker.updateLists(NetEngine.base)
                act.runOnUiThread { act.toast(act.getString(R.string.filters_updated, n, app.adBlocker.ruleCount)) }
            }
        }
        findPreference<Preference>("update_filters")?.summary =
            if (app.prefs.filtersUpdatedAt > 0) getString(R.string.filters_updated_at, Fmt.dateTime(app.prefs.filtersUpdatedAt)) else null
        findPreference<Preference>("blocked_stats")?.summary =
            getString(R.string.blocked_total_summary, app.prefs.blockedTotal, app.adBlocker.ruleCount)

        findPreference<SwitchPreferenceCompat>(Prefs.K.PIN_ENABLED)?.setOnPreferenceChangeListener { _, v ->
            if (v == true) { askPin(); false } else { app.prefs.pinHash = ""; true }
        }
        click("change_pin") { askPin() }

        findPreference<EditTextPreference>(Prefs.K.AI_KEY)?.apply {
            setSummaryProvider { p ->
                val k = (p as EditTextPreference).text.orEmpty()
                if (k.isBlank()) getString(R.string.ai_key_missing) else "••••" + k.takeLast(4)
            }
            setOnBindEditTextListener { it.setSingleLine(); it.inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD }
        }
        click("ai_get_key") { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://aistudio.google.com/apikey"))) }

        click("manage_sites") { manageSites() }
        click("clear_cache") {
            requireContext().cacheDir.deleteRecursively()
            android.webkit.WebView(requireContext()).apply { clearCache(true); destroy() }
            act.toast(R.string.cache_cleared)
        }
        click("clear_cookies") {
            android.webkit.CookieManager.getInstance().removeAllCookies(null)
            android.webkit.WebStorage.getInstance().deleteAllData()
            act.toast(R.string.cookies_cleared)
        }
        click("clear_history") { app.store.clearHistory(); act.toast(R.string.history_cleared) }
        click("export_backup") { act.exportBackup() }
        click("import_backup") { act.importBackup() }
        click("manage_proxies_info") {
            MaterialAlertDialogBuilder(act).setMessage(R.string.proxy_info_long).setPositiveButton(R.string.ok, null).show()
        }
        findPreference<Preference>("about_version")?.summary = "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})"
        click("about_github") { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(getString(R.string.github_url)))) }
    }

    private fun askPin() {
        val act = requireActivity() as SettingsActivity
        val box = LinearLayout(act).apply { orientation = LinearLayout.VERTICAL; setPadding(24.dp, 8.dp, 24.dp, 0) }
        val e1 = EditText(act).apply { hint = getString(R.string.new_pin); inputType = android.text.InputType.TYPE_CLASS_NUMBER or android.text.InputType.TYPE_NUMBER_VARIATION_PASSWORD }
        val e2 = EditText(act).apply { hint = getString(R.string.confirm_pin); inputType = e1.inputType }
        box.addView(e1); box.addView(e2)
        MaterialAlertDialogBuilder(act).setTitle(R.string.set_pin).setView(box)
            .setPositiveButton(R.string.save) { _, _ ->
                val p1 = e1.text.toString()
                if (p1.length !in 4..8 || p1 != e2.text.toString()) { act.toast(R.string.pin_invalid); return@setPositiveButton }
                app.prefs.pinHash = LockActivity.hash(p1)
                app.prefs.sp.edit().putBoolean(Prefs.K.PIN_ENABLED, true).apply()
                LockActivity.unlocked = true
                findPreference<SwitchPreferenceCompat>(Prefs.K.PIN_ENABLED)?.isChecked = true
                act.toast(R.string.pin_saved)
            }
            .setNegativeButton(R.string.cancel, null).show()
    }

    private fun manageSites() {
        val act = requireActivity()
        val sites = app.store.allSites().sortedBy { it.host }
        if (sites.isEmpty()) { act.toast(R.string.no_site_settings); return }
        val labels = sites.map { s ->
            val flags = buildList {
                if (s.adblockOff) add(getString(R.string.site_flag_ads))
                if (s.keepLight) add(getString(R.string.site_flag_light))
                if (s.ua.isNotEmpty()) add("UA: ${s.ua}")
                if (s.zoom != 100) add("${s.zoom}%")
                if (s.speed > 0f) add("${s.speed}x")
            }.joinToString(" · ")
            "${s.host}\n$flags"
        }
        MaterialAlertDialogBuilder(act).setTitle(R.string.pref_sites)
            .setItems(labels.toTypedArray()) { _, w ->
                val s = sites[w]
                MaterialAlertDialogBuilder(act).setTitle(s.host).setMessage(R.string.reset_site_q)
                    .setPositiveButton(R.string.reset) { _, _ ->
                        app.store.editSite(s.host) { it.adblockOff = false; it.keepLight = false; it.ua = ""; it.speed = 0f; it.zoom = 100 }
                        act.toast(R.string.done)
                    }.setNegativeButton(R.string.cancel, null).show()
            }.setPositiveButton(R.string.ok, null).show()
    }

    companion object {
        fun of(screen: String) = SettingsFragment().apply { arguments = Bundle().apply { putString("screen", screen) } }
    }
}
