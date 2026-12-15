/*
 * Nova LEHA Browser
 * Copyright (c) 2026 Le Ha. All rights reserved.
 */
package com.leha.nova

import android.Manifest
import android.annotation.SuppressLint
import android.app.PictureInPictureParams
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Color
import android.net.Uri
import android.net.http.SslError
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.Message
import android.util.Rational
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.GeolocationPermissions
import android.webkit.HttpAuthHandler
import android.webkit.PermissionRequest
import android.webkit.SslErrorHandler
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.widget.ArrayAdapter
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ListPopupWindow
import androidx.activity.OnBackPressedCallback
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.progressindicator.LinearProgressIndicator
import com.google.android.material.snackbar.Snackbar
import com.leha.nova.ai.AiSheet
import com.leha.nova.browser.BrowserTab
import com.leha.nova.browser.OpenMode
import com.leha.nova.browser.Route
import com.leha.nova.browser.Scripts
import com.leha.nova.browser.Session
import com.leha.nova.browser.TabHost
import com.leha.nova.core.UrlUtils
import com.leha.nova.core.copyToClipboard
import com.leha.nova.core.dp
import com.leha.nova.core.shareText
import com.leha.nova.core.themeColor
import com.leha.nova.core.toast
import com.leha.nova.data.ProxyProfile
import com.leha.nova.home.HomeController
import com.leha.nova.media.Downloader
import com.leha.nova.media.FullscreenController
import com.leha.nova.media.MediaService
import com.leha.nova.proxy.NetEngine
import com.leha.nova.security.LockActivity
import com.leha.nova.tools.FindBar
import com.leha.nova.ui.AddressBar
import com.leha.nova.ui.AdblockSheets
import com.leha.nova.ui.MediaSheet
import com.leha.nova.ui.MenuSheet
import com.leha.nova.ui.PaneView
import com.leha.nova.ui.PaneTools
import com.leha.nova.ui.Profiles
import com.leha.nova.browser.ProfileUnavailable
import com.leha.nova.ui.SheetKit
import com.leha.nova.ui.SplitContainer
import com.leha.nova.ui.SplitLayout
import com.leha.nova.ui.SplitSheet
import com.leha.nova.ui.TabsSheet
import java.util.concurrent.atomic.AtomicLong

class BrowserActivity : AppCompatActivity(), TabHost, AddressBar.Listener {

    val app get() = NovaApp.instance
    val prefs get() = app.prefs
    val store get() = app.store

    lateinit var session: Session
        private set
    private lateinit var root: FrameLayout
    private lateinit var column: LinearLayout
    private lateinit var topSlot: FrameLayout
    private lateinit var bottomSlot: FrameLayout
    private lateinit var content: FrameLayout
    lateinit var side: com.leha.nova.ui.SidePanel
    lateinit var split: SplitContainer
        private set
    lateinit var bar: AddressBar
        private set
    private lateinit var progress: LinearProgressIndicator
    lateinit var findBar: FindBar
        private set
    private val paneViews = ArrayList<PaneView>()
    private lateinit var mediaFab: com.google.android.material.floatingactionbutton.FloatingActionButton
    var stream: androidx.media3.exoplayer.ExoPlayer? = null
    private lateinit var fullscreen: FullscreenController
    lateinit var home: HomeController
        private set

    private val main = Handler(Looper.getMainLooper())
    private val pendingBlocked = AtomicLong(0)
    private var suggestions: ListPopupWindow? = null
    private var lastBackPress = 0L
    private var fileCallback: ValueCallback<Array<Uri>>? = null
    private var pendingPermission: PermissionRequest? = null
    private var pendingGeo: Pair<String, GeolocationPermissions.Callback>? = null
    private var barUpdateQueued = false

    private val fileChooser = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        fileCallback?.onReceiveValue(WebChromeClient.FileChooserParams.parseResult(r.resultCode, r.data))
        fileCallback = null
    }

    private val mediaPermissions = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { res ->
        val req = pendingPermission ?: return@registerForActivityResult
        pendingPermission = null
        val granted = req.resources.filter { r ->
            when (r) {
                PermissionRequest.RESOURCE_VIDEO_CAPTURE -> res[Manifest.permission.CAMERA] != false && hasPermission(Manifest.permission.CAMERA)
                PermissionRequest.RESOURCE_AUDIO_CAPTURE -> hasPermission(Manifest.permission.RECORD_AUDIO)
                else -> true
            }
        }
        if (granted.isEmpty()) req.deny() else req.grant(granted.toTypedArray())
    }

    private val locationPermission = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { res ->
        val (origin, cb) = pendingGeo ?: return@registerForActivityResult
        pendingGeo = null
        cb.invoke(origin, res.values.any { it }, false)
    }

    val notificationPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) {}

    private var manyCallback: ((List<Uri>) -> Unit)? = null
    private val multiple = registerForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        val callback = manyCallback
        manyCallback = null
        if (uris.isNotEmpty()) callback?.invoke(uris.distinct())
    }
    fun pickMany(types: Array<String>, callback: (List<Uri>) -> Unit) {
        manyCallback = callback
        multiple.launch(types)
    }

    private var openDocCallback: ((Uri) -> Unit)? = null
    private val openDoc = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let { openDocCallback?.invoke(it) }
        openDocCallback = null
    }
    private var createDocCallback: ((Uri) -> Unit)? = null
    private val createDoc = registerForActivityResult(ActivityResultContracts.CreateDocument("*/*")) { uri ->
        uri?.let { createDocCallback?.invoke(it) }
        createDocCallback = null
    }

    fun pickDocument(types: Array<String>, callback: (Uri) -> Unit) {
        openDocCallback = callback
        openDoc.launch(types)
    }

    fun createDocument(name: String, callback: (Uri) -> Unit) {
        createDocCallback = callback
        createDoc.launch(name)
    }

    // ---- Lifecycle ----------------------------------------------------------------------------

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        session = Session(this)
        buildViews()
        fullscreen = FullscreenController(this, root)
        home = HomeController(this)

        val saved = savedInstanceState?.getString(STATE_SESSION)?.let { runCatching { org.json.JSONObject(it) }.getOrNull() }
        val restored = if (saved != null) {
            session.restore(saved); session.tabs.isNotEmpty()
        } else prefs.restoreTabs && store.loadSession()?.let { session.restore(it); session.tabs.isNotEmpty() } == true
        if (!restored) {
            val start = prefs.homepage.ifBlank { UrlUtils.HOME_URL }
            val tab = session.create(start, false, 0)
            session.show(tab, 0)
        }
        parkProtected(0)
        ensurePanesHaveTabs()
        applySplit(animate = false)
        handleIntent(intent)
        onBackPressedDispatcher.addCallback(this, backCallback)
        com.leha.nova.media.SleepTimer.onFire = {
            stream?.pause()
            session.tabs.forEach { it.evaluate(Scripts.PAUSE_MEDIA) }
            MediaService.stop(this)
        }
        main.postDelayed(freezeTicker, 30_000)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(STATE_SESSION, session.toJson().toString())
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    override fun onStart() {
        super.onStart()
        if (prefs.pinEnabled && prefs.pinHash.isNotEmpty() && !LockActivity.unlocked) {
            startActivity(Intent(this, LockActivity::class.java))
        }
    }

    override fun onResume() {
        super.onResume()
        app.restoredTabs?.let { snapshot ->
            app.restoredTabs = null
            session.tabs.toList().forEach { it.destroy() }
            session = Session(this)
            session.restore(snapshot)
            parkProtected(0)
            ensurePanesHaveTabs()
            renderPanes()
            app.applyLanguage()
        }
        home.renderAll()
        app.applyNightMode()
        session.visibleTabs().forEach { it.thaw(); it.webView?.onResume() }
        MediaService.stopIfIdle(this)
        rebuildBar()
        updateBar()
    }

    override fun onPause() {
        super.onPause()
        saveSession()
        session.tabs.filter { it.hasWebView() && !it.incognito }.map { it.cookieManager }.distinct().forEach { it.flush() }
        val n = pendingBlocked.getAndSet(0)
        if (n > 0) prefs.blockedTotal += n
    }

    override fun onStop() {
        super.onStop()
        if (isInPictureInPictureMode) return
        if ((0 until session.paneCount).any { Profiles.locked(session.panes[it].space) }) {
            if (side.opened) side.toggle()
            session.visibleTabs().filter { Profiles.locked(it.space) }.forEach { it.evaluate(Scripts.PAUSE_MEDIA) }
            parkProtected(0)
            ensurePanesHaveTabs()
            renderPanes()
            saveSession()
        }
        stream?.let {
            if (prefs.backgroundPlay && it.playWhenReady) MediaService.start(this,currentTab()?.displayTitle.orEmpty())
            else it.pause()
            return
        }
        val visible = session.visibleTabs()
        if (prefs.backgroundPlay) {
            visible.firstOrNull()?.evaluate(Scripts.IS_PLAYING) { playing ->
                if (playing == "true") {
                    MediaService.start(this, visible.first().displayTitle)
                } else visible.forEach { it.webView?.onPause() }
            }
        } else visible.forEach { it.webView?.onPause() }
    }

    override fun onDestroy() {
        if (stream != null) fullscreen.hide()
        main.removeCallbacksAndMessages(null)
        com.leha.nova.media.SleepTimer.onFire = null
        if (isFinishing) {
            if (prefs.clearOnExit) clearBrowsingData(cache = true, cookies = false, history = true)
            session.tabs.toList().forEach { it.destroy() }
            session.deleteIncognitoProfile()
            MediaService.stop(this)
        }
        super.onDestroy()
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (prefs.autoPip && fullscreen.isShowing && packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)) {
            runCatching {
                enterPictureInPictureMode(PictureInPictureParams.Builder().setAspectRatio(Rational(16, 9)).build())
            }
        }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        if (!::side.isInitialized) return
        side.adapt()
        rebuildBar()
        updateBar()
    }

    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        fullscreen.setPipMode(isInPictureInPictureMode)
    }

    private val freezeTicker = object : Runnable {
        override fun run() {
            val limit = prefs.freezeMinutes * 60_000L
            if (limit > 0) {
                val now = System.currentTimeMillis()
                session.tabs.forEach { t ->
                    if (!session.isVisible(t) && t.hasWebView() && !t.frozen && now - t.lastActive > limit) t.freeze()
                }
            }
            main.postDelayed(this, 30_000)
        }
    }

    // ---- Views --------------------------------------------------------------------------------

    @SuppressLint("ClickableViewAccessibility")
    private fun buildViews() {
        root = FrameLayout(this)
        root.setBackgroundColor(themeColor(com.google.android.material.R.attr.colorSurface))
        column = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        topSlot = FrameLayout(this)
        bottomSlot = FrameLayout(this)
        content = FrameLayout(this)
        split = SplitContainer(this)
        split.setColors(themeColor(com.google.android.material.R.attr.colorOutlineVariant), ContextCompat.getColor(this, R.color.nova_primary))
        split.onRatioChanged = { x, y -> session.ratioX = x; session.ratioY = y }
        for (i in 0 until 4) {
            val pv = PaneView(this, i)
            pv.refresh.setOnRefreshListener {
                session.tabInPane(i)?.reload()
                main.postDelayed({ pv.refresh.isRefreshing = false }, 900)
            }
            paneViews += pv
            split.addView(pv)
        }
        side = com.leha.nova.ui.SidePanel(this,column)
        content.addView(LinearLayout(this).apply {
            addView(side.dock)
            addView(split, LinearLayout.LayoutParams(0, -1, 1f))
        })
        mediaFab = com.google.android.material.floatingactionbutton.FloatingActionButton(this).apply {
            setImageResource(R.drawable.ic_download)
            contentDescription = getString(R.string.media_detect)
            size = com.google.android.material.floatingactionbutton.FloatingActionButton.SIZE_MINI
            visibility = View.GONE
            setOnClickListener { MediaSheet.show(this@BrowserActivity) }
        }
        content.addView(mediaFab, FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
            Gravity.END or Gravity.BOTTOM).apply { setMargins(0, 0, 14.dp, 18.dp) })
        findBar = FindBar(this)
        content.addView(findBar, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM))

        progress = LinearProgressIndicator(this).apply {
            isIndeterminate = false
            max = 100
            trackThickness = 2.dp
            setIndicatorColor(ContextCompat.getColor(context, R.color.nova_primary))
            trackColor = Color.TRANSPARENT
            visibility = View.INVISIBLE
        }
        bar = AddressBar(this)
        bar.listener = this

        column.addView(topSlot, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        column.addView(content, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        column.addView(bottomSlot, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        root.addView(side, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        setContentView(root)

        ViewCompat.setOnApplyWindowInsetsListener(root) { _, insets ->
            val sys = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            val ime = insets.getInsets(WindowInsetsCompat.Type.ime())
            side.safeArea(sys.left,sys.top,maxOf(sys.bottom,ime.bottom))
            if (fullscreen.isShowing) column.setPadding(0, 0, 0, 0)
            else column.setPadding(sys.left, sys.top, sys.right, maxOf(sys.bottom, ime.bottom))
            insets
        }
        rebuildBar()
    }

    private lateinit var paneDock: LinearLayout
    private var barSignature = ""

    fun rebuildBar() {
        val sig = "${resources.configuration.screenWidthDp}|${prefs.addressBarBottom}|${prefs.barHeight}|${prefs.toolbarButtons.sorted()}"
        if (sig == barSignature) return
        barSignature = sig
        (bar.parent as? ViewGroup)?.removeView(bar)
        (progress.parent as? ViewGroup)?.removeView(progress)
        bar.build(prefs.toolbarButtons, prefs.barHeight)
        bar.swipeEnabled = prefs.swipeTabs
        val holder = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        topSlot.removeAllViews()
        bottomSlot.removeAllViews()
        paneDock = PaneTools.dock(this)
        holder.addView(paneDock)
        if (prefs.addressBarBottom) {
            holder.addView(progress, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 2.dp))
            holder.addView(bar)
            bottomSlot.addView(holder)
        } else {
            holder.addView(bar)
            holder.addView(progress, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 2.dp))
            topSlot.addView(holder)
        }
        updateBar()
    }

    fun setBarsVisible(visible: Boolean) {
        topSlot.visibility = if (visible) View.VISIBLE else View.GONE
        bottomSlot.visibility = if (visible) View.VISIBLE else View.GONE
    }

    // ---- Tabs & panes -------------------------------------------------------------------------

    fun currentTab(): BrowserTab? = session.current()

    private fun ensurePanesHaveTabs() {
        for (i in 0 until session.paneCount) {
            if (session.tabInPane(i) == null) {
                val candidate = session.tabs.firstOrNull { t -> t.paneIndex == i && !session.isVisible(t) }

                val tab = candidate ?: session.create(UrlUtils.HOME_URL, false, i)
                session.show(tab, i)
            }
        }
    }

    /** Attaches WebViews to pane views and refreshes chrome. */
    private var warned = false
    fun renderPanes() {
        parkProtected(session.paneCount)
        if (split.expanded >= session.paneCount) split.expanded = -1
        if (session.paneCount > 1 && !session.spacesSupported && !warned) {
            warned = true
            Snackbar.make(content, "WebView chưa hỗ trợ tách đăng nhập. Các ô dùng chung cookie.", Snackbar.LENGTH_LONG).show()
        }
        recomputeRoutes()
        split.layoutMode = session.layout
        split.setRatios(session.ratioX, session.ratioY)
        val multi = session.paneCount > 1
        for (i in 0 until 4) {
            val pv = paneViews[i]
            if (i >= session.paneCount) {
                pv.attach(null)
                continue
            }
            val tab = session.tabInPane(i)
            if (tab != null) {
                val wv = try { tab.ensureWebView(this) } catch (_: ProfileUnavailable) {
                    android.widget.TextView(this).apply {
                        gravity = Gravity.CENTER
                        text = "Không thể mở hồ sơ riêng. Hãy cập nhật Android System WebView."
                    }
                }
                tab.thaw()
                pv.attach(wv)
            } else pv.attach(null)
            pv.showChrome = multi
            pv.focusedPane = i == session.focused
            pv.pullEnabled = prefs.pullToRefresh
            pv.refresh.isEnabled = prefs.pullToRefresh
            updatePaneHeader(i)
        }
        updateBar()
    }

    private fun updatePaneHeader(i: Int) {
        paneViews[i].updateStrip()
        if (session.paneCount > 1) paneViews[i].update()
    }

    fun togglePane(i: Int) {
        if (session.paneCount < 2) return
        split.expanded = if (split.expanded == i) -1 else i
        focusPane(i)
    }

    fun focusPane(i: Int) {
        if (i !in 0 until session.paneCount) return
        if (split.expanded >= 0 && split.expanded != i) split.expanded = i
        session.focused = i
        paneViews.forEachIndexed { idx, pv -> pv.focusedPane = idx == i }
        session.current()?.let { it.lastActive = System.currentTimeMillis(); showMediaFab(it.media.isNotEmpty()) }
        updateBar()
    }

    fun switchToTab(tab: BrowserTab, pane: Int = tab.paneIndex) {
        if (tab !in session.tabs || pane !in 0 until session.paneCount || tab.paneIndex >= session.paneCount) return
        if (tab.paneIndex != pane) {
            newTab(tab.url,tab.incognito,pane=pane)
            return
        }
        session.show(tab, pane)
        renderPanes()
        focusPane(pane)
    }

    fun newTab(url: String = UrlUtils.HOME_URL, incognito: Boolean = false, background: Boolean = false, pane: Int = session.focused): BrowserTab? {
        if (session.localTabs(pane).size >= prefs.maxTabs) {
            toast(getString(R.string.tab_limit, prefs.maxTabs))
            return null
        }
        val tab = session.create(url, incognito, pane, insertAfter = session.tabInPane(pane))
        if (!background) switchToTab(tab, pane) else {
            recomputeRoutes()
            try { tab.ensureWebView(this) } catch (_: ProfileUnavailable) { toast("Không thể mở hồ sơ riêng") }
            updateBar()
            Snackbar.make(content, R.string.opened_background, Snackbar.LENGTH_SHORT)
                .setAction(R.string.switch_to) { switchToTab(tab) }.show()
        }
        return tab
    }

    fun closeTab(tab: BrowserTab, undo: Boolean = true) {
        val pane = session.paneOf(tab)
        val wasIncognito = tab.incognito
        session.remove(tab)
        if (pane != null) {
            val next = session.localTabs(pane).maxByOrNull { it.lastActive }
                ?: session.create(UrlUtils.HOME_URL,false,pane)
            session.show(next,pane)
        }
        if (wasIncognito) session.deleteIncognitoProfile()
        renderPanes()
        if (undo && !wasIncognito) {
            Snackbar.make(content, R.string.tab_closed, Snackbar.LENGTH_LONG)
                .setAction(R.string.undo) {
                    val slot = session.panes.indexOfFirst { it.space == tab.space }
                    if (slot >= 0) { selectSpace(slot); reopenClosedTab() }
                }.show()
        }
    }

    fun reopenClosedTab() {
        val c = session.closed.firstOrNull { it.pane == session.panes[session.focused].space }
            ?: run { toast(R.string.nothing_to_reopen); return }
        if (newTab(c.url) != null) session.closed.remove(c)
    }

    fun closeAllTabs() {
        session.localTabs().forEach { session.remove(it) }
        session.deleteIncognitoProfile()
        ensurePanesHaveTabs()
        renderPanes()
    }

    fun closeOtherTabs() {
        session.localTabs().filter { it !== currentTab() }.forEach { session.remove(it) }
        session.deleteIncognitoProfile()
        renderPanes()
    }

    fun closeIncognitoTabs() {
        session.localTabs().filter { it.incognito }.forEach { session.remove(it) }
        session.deleteIncognitoProfile()
        ensurePanesHaveTabs()
        renderPanes()
        toast(R.string.incognito_closed)
    }

    fun switchTabRelative(dir: Int) {
        val cur = currentTab() ?: return
        val list = session.localTabs()
        if (list.size < 2) return
        var idx = list.indexOf(cur)
        repeat(list.size) {
            idx = (idx + dir + list.size) % list.size
            if (!session.isVisible(list[idx])) {
                switchToTab(list[idx])
                return
            }
        }
    }

    // ---- Split screen -------------------------------------------------------------------------

    fun setSplit(layout: SplitLayout) {
        split.expanded = -1
        if (session.focused >= layout.panes) session.moveSpace(session.focused, layout.panes-1)
        session.layout = layout
        session.focused = session.focused.coerceAtMost(layout.panes - 1)
        ensurePanesHaveTabs()
        applySplit()
    }

    private fun applySplit(animate: Boolean = true) {
        renderPanes()
        if (animate && !com.leha.nova.core.Motion.reduced(this)) {
            split.alpha = 0.6f
            split.animate().alpha(1f).setDuration(180).start()
        }
    }

    fun closePane(i: Int) {
        if (session.paneCount <= 1) return
        split.expanded = -1
        val last = session.paneCount-1
        session.moveSpace(i,last)
        session.layout = when (last) {
            1 -> SplitLayout.SINGLE
            2 -> if (resources.configuration.screenWidthDp < 600) SplitLayout.DUAL_H else SplitLayout.DUAL_V
            else -> SplitLayout.TRIPLE
        }
        session.focused = session.focused.coerceAtMost(last-1)
        applySplit()
    }

    fun selectSpace(slot: Int) {
        val id=session.panes.getOrNull(slot)?.space ?: return
        Profiles.enter(this,id) {
            val target = session.panes.indexOfFirst { it.space==id }
            if (target>=0) activateSpace(target)
        }
    }

    internal fun activateSpace(slot: Int) {
        if (slot < session.paneCount) { focusPane(slot); return }
        if (bar.input.hasFocus()) bar.clearEditing()
        session.swapSlots(session.focused,slot)
        ensurePanesHaveTabs()
        applySplit()
        saveSession()
    }

    /** Only authenticated, visible custom profiles can stay in the four quick slots. */
    private fun parkProtected(start: Int) {
        for (i in start until 4) {
            if (!Profiles.locked(session.panes[i].space)) continue
            val spare = session.panes.indices.firstOrNull { it>=4 && !Profiles.locked(session.panes[it].space) } ?: continue
            session.swapSlots(i,spare)
        }
    }

    /** Opens [url] next to the focused pane; creates a split when needed. */
    fun openBeside(url: String, incognito: Boolean = currentTab()?.incognito == true) {
        if (session.localTabs().size >= prefs.maxTabs) { toast(getString(R.string.tab_limit,prefs.maxTabs)); return }
        split.expanded = -1
        if (session.paneCount == 1) {
            session.layout = if (resources.configuration.orientation == Configuration.ORIENTATION_PORTRAIT &&
                resources.displayMetrics.widthPixels < 600.dp) SplitLayout.DUAL_H else SplitLayout.DUAL_V
        }
        val target = (session.focused + 1) % session.paneCount
        val tab = session.create(url, incognito, target, insertAfter = session.current())
        session.show(tab, target)
        ensurePanesHaveTabs()
        applySplit()
    }

    fun openBesideTab(tab: BrowserTab) = openBeside(tab.url,tab.incognito)

    fun saveTabPair() {
        if (session.paneCount < 2) { toast(R.string.pair_needs_split); return }
        val a = session.tabInPane(0) ?: return
        val b = session.tabInPane(1) ?: return
        val left = a.url
        val right = b.url
        if (UrlUtils.isHome(left) || UrlUtils.isHome(right)) { toast(R.string.pair_needs_pages); return }
        val title = "${a.title.ifBlank { UrlUtils.host(left) }.take(18)} | ${b.title.ifBlank { UrlUtils.host(right) }.take(18)}"
        store.pairs += com.leha.nova.data.TabPair(store.newId(), title, left, right, session.layout != SplitLayout.DUAL_H, if (session.layout == SplitLayout.DUAL_H) session.ratioY else session.ratioX)
        store.savePairs()
        home.renderAll()
        toast(R.string.pair_saved)
    }

    fun openPair(id: Long) {
        val p = store.pairs.firstOrNull { it.id == id } ?: return
        split.expanded = -1
        session.layout = if (p.vertical) SplitLayout.DUAL_V else SplitLayout.DUAL_H
        if (p.vertical) session.ratioX = p.ratio else session.ratioY = p.ratio
        val cur = session.tabInPane(0)
        val t0 = if (cur != null && cur.isHome) cur.also { it.load(p.left) } else session.create(p.left, false, 0)
        session.show(t0, 0)
        val t1 = session.create(p.right, false, 1, insertAfter = t0)
        session.show(t1, 1)
        session.focused = 0
        applySplit()
    }

    // ---- Proxy routing ------------------------------------------------------------------------

    fun proxyById(id: Long): ProxyProfile? = if (id == 0L) null else store.proxies.firstOrNull { it.id == id }

    fun assignProxy(pane: Int, proxyId: Long) {
        session.panes[pane].proxyId = proxyId
        prefs.sp.edit().putString("account_proxy_${session.panes[pane].space}",proxyId.toString()).apply()
        recomputeRoutes()
        updatePaneHeader(pane)
        session.tabInPane(pane)?.reload()
        saveSession()
    }

    /**
     * The primary pane's proxy becomes the WebView-wide proxy; tabs whose route differs
     * are fetched in-app through their own client.
     */
    fun recomputeRoutes() {
        val doh = prefs.doh
        val supported = NetEngine.globalProxySupported
        val global = if (supported) proxyById(session.panes[0].proxyId) else null
        NetEngine.applyGlobal(global, ContextCompat.getMainExecutor(this))
        session.tabs.forEach { t ->
            val p = proxyById(session.panes[t.paneIndex].proxyId)
            val intercept = doh != "off" || p?.key != global?.key
            t.route = Route(p, intercept, doh)
        }
    }

    // ---- Navigation ---------------------------------------------------------------------------

    fun load(url: String, tab: BrowserTab? = currentTab()) {
        val t = tab ?: return
        if (t.webView == null) try { t.ensureWebView(this) } catch (_: ProfileUnavailable) { toast("Không thể mở hồ sơ riêng"); return }
        t.load(url)
    }

    fun goHome() = load(prefs.homepage.ifBlank { UrlUtils.HOME_URL })

    private fun handleIntent(intent: Intent?) {
        intent ?: return
        val url: String? = when (intent.action) {
            Intent.ACTION_VIEW -> intent.dataString
            Intent.ACTION_SEND -> intent.getStringExtra(Intent.EXTRA_TEXT)?.let { text ->
                Regex("https?://\\S+").find(text)?.value ?: text
            }
            Intent.ACTION_WEB_SEARCH -> intent.getStringExtra("query")
            else -> intent.getStringExtra(EXTRA_URL)
        }
        if (url.isNullOrBlank()) return
        if (intent.action == Intent.ACTION_SEND && url.startsWith("http")) {
            setIntent(Intent())
            main.post { SheetKit.confirm(this,"Mở liên kết để tìm ảnh hoặc video?",url.take(160),"Mở") { MediaSheet.quick(this,url) } }
            return
        }
        val resolved = UrlUtils.resolveInput(url, prefs.searchEngine, prefs.customSearch, prefs.httpsUpgrade)
        val cur = currentTab()
        if (cur != null && cur.isHome) load(resolved, cur) else newTab(resolved)
        if (intent.action == Intent.ACTION_SEND) {
            main.postDelayed({ Snackbar.make(content, R.string.shared_link_hint, Snackbar.LENGTH_LONG)
                .setAction(R.string.media_detect) { MediaSheet.show(this) }.show() }, 2500)
        }
        setIntent(Intent())
    }

    private val backCallback = object : OnBackPressedCallback(true) {
        override fun handleOnBackPressed() {
            when {
                fullscreen.isShowing -> fullscreen.hide()
                side.opened -> side.toggle()
                findBar.isOpen -> findBar.close()
                bar.input.hasFocus() -> { bar.clearEditing(); updateBar() }
                split.expanded >= 0 -> togglePane(split.expanded)
                currentTab()?.webView?.canGoBack() == true -> currentTab()?.webView?.goBack()
                session.paneCount > 1 -> closePane(session.focused)
                currentTab()?.isHome == false && session.localTabs().size > 1 -> currentTab()?.let { closeTab(it, undo = false) }
                currentTab()?.isHome == false -> goHome()
                System.currentTimeMillis() - lastBackPress < 2000 -> finish()
                else -> { lastBackPress = System.currentTimeMillis(); toast(R.string.press_back_exit) }
            }
        }
    }

    // ---- Address bar --------------------------------------------------------------------------

    fun updateBar() {
        val tab = currentTab() ?: return
        store.activeSpace = tab.space
        bar.setProfile(tab.space)
        side.refresh()
        val multi = session.paneCount > 1
        paneDock.visibility = if (multi) View.VISIBLE else View.GONE
        if (multi && bar.input.hasFocus()) bar.clearEditing()
        bar.visibility = if (multi) View.GONE else View.VISIBLE
        bar.setUrl(UrlUtils.displayUrl(tab.url))
        val secure = tab.url.startsWith("https://")
        val adOn = app.adBlocker.isEnabledFor(tab.pageHost)
        bar.setSecurity(secure, tab.isHome, tab.blocked.size, adOn)
        bar.setTabCount(session.localTabs().size, tab.incognito)
        bar.setEnabledButton("back", tab.webView?.canGoBack() == true)
        bar.setEnabledButton("forward", tab.webView?.canGoForward() == true)
        if (tab.loading && tab.progress < 100) {
            progress.visibility = View.VISIBLE
            progress.setProgressCompat(tab.progress, true)
        } else progress.visibility = View.INVISIBLE
        for (i in 0 until session.paneCount) updatePaneHeader(i)
    }

    private fun queueBarUpdate() {
        if (barUpdateQueued) return
        barUpdateQueued = true
        main.postDelayed({ barUpdateQueued = false; updateBar() }, 250)
    }

    override fun onSubmit(text: String) {
        bar.clearEditing()
        suggestions?.dismiss()
        val url = UrlUtils.resolveInput(text, prefs.searchEngine, prefs.customSearch, prefs.httpsUpgrade)
        load(url)
    }

    override fun onButton(id: String, view: View) {
        when (id) {
            "home" -> goHome()
            "back" -> currentTab()?.webView?.let { if (it.canGoBack()) it.goBack() }
            "forward" -> currentTab()?.webView?.let { if (it.canGoForward()) it.goForward() }
            "reload" -> currentTab()?.let { if (it.loading) it.webView?.stopLoading() else it.reload() }
            "newtab" -> newTab()?.let { if (prefs.homepage.isBlank()) main.postDelayed({ bar.focusInput() }, 200) }
            "tabs" -> side.toggle()
            "ai" -> AiSheet.show(this)
            "split" -> SplitSheet.show(this)
            "shield" -> AdblockSheets.showSite(this)
            "menu" -> MenuSheet.show(this)
        }
    }

    override fun onButtonLongPress(id: String, view: View): Boolean {
        when (id) {
            "back", "forward" -> showBackForwardList()
            "tabs" -> TabsSheet.show(this)
            "newtab" -> newTab(incognito = true)
            "reload" -> currentTab()?.webView?.let { it.clearCache(false); it.reload(); toast(R.string.hard_reload) }
            "home" -> MenuSheet.showBookmarks(this)
            else -> return false
        }
        return true
    }

    override fun onSecurityClick(view: View) {
        val tab = currentTab() ?: return
        if (tab.isHome) bar.focusInput() else AdblockSheets.showSite(this)
    }

    override fun onSwipeTabs(direction: Int) = switchTabRelative(direction)

    override fun onEditingChanged(editing: Boolean, text: String) {
        if (!editing) { suggestions?.dismiss(); return }
        val q = text.trim().lowercase()
        if (q.length < 1 || q == UrlUtils.displayUrl(currentTab()?.url).lowercase()) { suggestions?.dismiss(); return }
        val items = LinkedHashMap<String, String>()
        store.localBookmarks.asSequence().filter { !it.isFolder && (it.title.lowercase().contains(q) || it.url.lowercase().contains(q)) }
            .take(4).forEach { items[it.url] = it.title }
        store.localHistory.asSequence().filter { it.title.lowercase().contains(q) || it.url.lowercase().contains(q) }
            .take(8).forEach { if (!items.containsKey(it.url)) items[it.url] = it.title.ifBlank { it.url } }
        if (items.isEmpty()) { suggestions?.dismiss(); return }
        val urls = items.keys.toList()
        val labels = items.map { (u, t) -> "$t\n${UrlUtils.shortDisplay(u)}" }
        val popup = suggestions ?: ListPopupWindow(this).also { suggestions = it }
        popup.anchorView = bar
        popup.setAdapter(ArrayAdapter(this, android.R.layout.simple_list_item_1, labels))
        popup.width = bar.width
        popup.isModal = false
        popup.setOnItemClickListener { _, _, pos, _ ->
            popup.dismiss()
            bar.clearEditing()
            load(urls[pos])
        }
        popup.show()
    }

    private fun showBackForwardList() {
        val wv = currentTab()?.webView ?: return
        val list = wv.copyBackForwardList()
        if (list.size == 0) return
        val cur = list.currentIndex
        val labels = (0 until list.size).map { i ->
            val item = list.getItemAtIndex(i)
            (if (i == cur) "● " else "") + item.title.ifBlank { item.url }
        }.reversed()
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.history_tab)
            .setItems(labels.toTypedArray()) { _, which ->
                val idx = list.size - 1 - which
                wv.goBackOrForward(idx - cur)
            }.show()
    }

    // ---- TabHost ------------------------------------------------------------------------------

    override fun homeTitle() = getString(R.string.home_title)

    override fun onTabChanged(tab: BrowserTab) {
        if (tab === currentTab()) queueBarUpdate()
        else session.paneOf(tab)?.let { updatePaneHeader(it) }
    }

    override fun onPageStarted(tab: BrowserTab) {
        if (tab === currentTab()) { updateBar(); showMediaFab(false) }
    }

    override fun onPageFinished(tab: BrowserTab) {
        if (!tab.incognito && !tab.isHome) store.addHistory(tab.url, tab.title,tab.space)
        if (tab.isHome) home.render(tab)
        if (tab.scanWhenReady && !tab.isHome) {
            tab.scanWhenReady = false
            main.postDelayed({ if (!isFinishing && !isDestroyed) MediaSheet.scan(this,tab) },900)
        }
        tab.zoom(tab.savedZoom, true)
        com.leha.nova.ui.Extensions.applyTo(this, tab)
        if (tab === currentTab()) updateBar()
        session.paneOf(tab)?.let { paneViews[it].refresh.isRefreshing = false }
    }

    override fun open(url: String, mode: OpenMode, from: BrowserTab?) {
        val owner = from?.paneIndex ?: session.focused
        if (owner >= session.paneCount && mode != OpenMode.CURRENT) return
        when (mode) {
            OpenMode.CURRENT -> load(url, from)
            OpenMode.NEW_TAB -> newTab(url, from?.incognito == true,pane=owner)
            OpenMode.BACKGROUND -> newTab(url, from?.incognito == true, background = true,pane=owner)
            OpenMode.BESIDE -> openBeside(url)
            OpenMode.INCOGNITO -> newTab(url, incognito = true,pane=owner)
        }
    }

    override fun onCreateWindow(tab: BrowserTab, userGesture: Boolean, resultMsg: Message): Boolean {
        if (!userGesture && !prefs.popups) {
            Snackbar.make(content, R.string.popup_blocked, Snackbar.LENGTH_SHORT).show()
            return false
        }
        if (session.localTabs(tab.paneIndex).size >= prefs.maxTabs) return false
        val pane = session.paneOf(tab) ?: return false
        val child = session.create("", tab.incognito, pane, insertAfter = tab)
        child.pendingUrl = null
        try { child.attachPopup(resultMsg, this) } catch (_: ProfileUnavailable) { session.remove(child); return false }
        switchToTab(child, pane)
        return true
    }

    override fun onCloseWindow(tab: BrowserTab) = closeTab(tab, undo = false)

    override fun onShowCustomView(view: View, callback: WebChromeClient.CustomViewCallback) {
        fullscreen.show(view, callback, currentTab())
    }

    override fun onHideCustomView() = fullscreen.hide()

    override fun onShowFileChooser(callback: ValueCallback<Array<Uri>>, params: WebChromeClient.FileChooserParams): Boolean {
        fileCallback?.onReceiveValue(null)
        fileCallback = callback
        return try {
            fileChooser.launch(params.createIntent())
            true
        } catch (_: ActivityNotFoundException) {
            fileCallback = null
            false
        }
    }

    override fun onDownload(tab: BrowserTab, url: String, userAgent: String, contentDisposition: String?, mime: String?, length: Long) {
        Downloader.request(this, tab, url, userAgent, contentDisposition, mime, length)
    }

    override fun onLongPress(tab: BrowserTab, view: WebView): Boolean {
        val hit = view.hitTestResult
        val type = hit.type
        if (type != WebView.HitTestResult.SRC_ANCHOR_TYPE && type != WebView.HitTestResult.SRC_IMAGE_ANCHOR_TYPE &&
            type != WebView.HitTestResult.IMAGE_TYPE) return false
        val handler = Handler(Looper.getMainLooper()) { msg ->
            val href = msg.data.getString("url")
            val src = msg.data.getString("src")
            val title = msg.data.getString("title")
            MenuSheet.showLinkMenu(this, tab, href ?: hit.extra, src ?: if (type != WebView.HitTestResult.SRC_ANCHOR_TYPE) hit.extra else null, title)
            true
        }
        view.requestFocusNodeHref(handler.obtainMessage())
        return true
    }

    override fun onExternalScheme(tab: BrowserTab, uri: Uri, userGesture: Boolean) {
        val intent = try {
            if (uri.scheme == "intent") Intent.parseUri(uri.toString(), Intent.URI_INTENT_SCHEME)
            else Intent(Intent.ACTION_VIEW, uri)
        } catch (_: Exception) { return }
        intent.addCategory(Intent.CATEGORY_BROWSABLE)
        intent.component = null
        intent.selector = null
        val fallback = intent.getStringExtra("browser_fallback_url")
        val launch = {
            try {
                startActivity(intent)
            } catch (_: ActivityNotFoundException) {
                if (fallback != null) load(fallback, tab) else toast(R.string.no_app_for_link)
            }
        }
        if (uri.scheme in setOf("tel", "mailto", "sms", "geo")) { launch(); return }
        if (prefs.blockExternalApps) {
            Snackbar.make(content, getString(R.string.external_app_prompt), Snackbar.LENGTH_LONG)
                .setAction(R.string.open) { launch() }.show()
            if (fallback != null && !userGesture) load(fallback, tab)
        } else launch()
    }

    override fun onHttpAuth(tab: BrowserTab, handler: HttpAuthHandler, host: String, realm: String?) {
        SheetKit.inputDialog(this, getString(R.string.auth_required, host),
            listOf(Triple(getString(R.string.username), "", false), Triple(getString(R.string.password), "", false)),
            getString(R.string.sign_in)) { v -> handler.proceed(v[0], v[1]) }
    }

    override fun onSslError(tab: BrowserTab, handler: SslErrorHandler, error: SslError) {
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.ssl_title)
            .setMessage(getString(R.string.ssl_message, UrlUtils.host(error.url)))
            .setPositiveButton(R.string.go_back) { _, _ -> handler.cancel() }
            .setNegativeButton(R.string.proceed_unsafe) { _, _ -> handler.proceed() }
            .setOnCancelListener { handler.cancel() }
            .show()
    }

    override fun onPermissionRequest(tab: BrowserTab, request: PermissionRequest) {
        val needs = ArrayList<String>()
        val names = ArrayList<String>()
        request.resources.forEach { r ->
            when (r) {
                PermissionRequest.RESOURCE_VIDEO_CAPTURE -> { needs += Manifest.permission.CAMERA; names += getString(R.string.perm_camera) }
                PermissionRequest.RESOURCE_AUDIO_CAPTURE -> { needs += Manifest.permission.RECORD_AUDIO; names += getString(R.string.perm_mic) }
                PermissionRequest.RESOURCE_PROTECTED_MEDIA_ID -> names += getString(R.string.perm_drm)
            }
        }
        if (names.isEmpty()) { request.deny(); return }
        MaterialAlertDialogBuilder(this)
            .setTitle(UrlUtils.host(request.origin.toString()))
            .setMessage(getString(R.string.perm_request, names.joinToString(", ")))
            .setPositiveButton(R.string.allow) { _, _ ->
                val missing = needs.filter { !hasPermission(it) }
                if (missing.isEmpty()) request.grant(request.resources)
                else { pendingPermission = request; mediaPermissions.launch(missing.toTypedArray()) }
            }
            .setNegativeButton(R.string.deny) { _, _ -> request.deny() }
            .setOnCancelListener { request.deny() }
            .show()
    }

    override fun onGeolocation(tab: BrowserTab, origin: String, callback: GeolocationPermissions.Callback) {
        MaterialAlertDialogBuilder(this)
            .setTitle(UrlUtils.host(origin))
            .setMessage(R.string.perm_location)
            .setPositiveButton(R.string.allow) { _, _ ->
                if (hasPermission(Manifest.permission.ACCESS_FINE_LOCATION) || hasPermission(Manifest.permission.ACCESS_COARSE_LOCATION)) {
                    callback.invoke(origin, true, false)
                } else {
                    pendingGeo = origin to callback
                    locationPermission.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
                }
            }
            .setNegativeButton(R.string.deny) { _, _ -> callback.invoke(origin, false, false) }
            .show()
    }

    override fun onRendererGone(tab: BrowserTab) {
        val url = tab.url
        val pane = session.paneOf(tab)
        tab.destroy()
        tab.pendingUrl = url
        if (pane != null) renderPanes()
        toast(R.string.page_crashed)
    }

    override fun onBlocked(tab: BrowserTab) {
        pendingBlocked.incrementAndGet()
        main.post { if (tab === currentTab()) queueBarUpdate() }
    }

    override fun onMediaFound(tab: BrowserTab) {
        main.post { MediaSheet.notifyFound(this, tab) }
    }

    override fun onPicked(tab: BrowserTab, host: String, selectors: List<String>) {
        main.post { AdblockSheets.onPicked(this, tab, host, selectors) }
    }

    override fun onHomeAction(tab: BrowserTab, action: String, payload: String) {
        main.post { if (tab.webView?.url == UrlUtils.HOME_URL) home.handle(tab, action, payload) }
    }

    // ---- Utilities ----------------------------------------------------------------------------

    val blockedTotal get() = prefs.blockedTotal + pendingBlocked.get()

    fun addOverlay(view: View) {
        content.addView(view, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM))
    }

    fun showMediaFab(visible: Boolean) {
        if (visible == (mediaFab.visibility == View.VISIBLE)) return
        if (visible) {
            mediaFab.visibility = View.VISIBLE
            mediaFab.scaleX = 0.6f; mediaFab.scaleY = 0.6f; mediaFab.alpha = 0f
            mediaFab.animate().scaleX(1f).scaleY(1f).alpha(1f).setDuration(200).setInterpolator(com.leha.nova.core.Motion.ease).start()
        } else mediaFab.visibility = View.GONE
    }

    fun isMetered(): Boolean = getSystemService(android.net.ConnectivityManager::class.java).isActiveNetworkMetered

    fun hasPermission(p: String) = ContextCompat.checkSelfPermission(this, p) == PackageManager.PERMISSION_GRANTED

    fun applyWebSettingsToAll() {
        session.tabs.forEach { it.applySettings() }
    }

    fun clearBrowsingData(cache: Boolean, cookies: Boolean, history: Boolean) {
        if (cache) {
            session.localTabs().firstOrNull { it.hasWebView() }?.webView?.clearCache(true)
            runCatching { cacheDir.deleteRecursively() }
        }
        if (cookies) {
            CookieManager.getInstance().removeAllCookies(null)
            android.webkit.WebStorage.getInstance().deleteAllData()
        }
        if (history) store.clearHistory()
    }

    fun saveSession() {
        if (prefs.restoreTabs) store.saveSession(session.toJson())
    }

    fun shareCurrent() {
        val tab = currentTab() ?: return
        if (tab.isHome) return
        shareText(tab.url, tab.title)
    }

    fun copyCurrentUrl() = currentTab()?.url?.let { copyToClipboard(it) }

    companion object {
        const val EXTRA_URL = "nova_url"
        private const val STATE_SESSION = "session"
    }
}
