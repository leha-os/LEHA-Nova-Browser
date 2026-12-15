package com.leha.nova.ui

import android.graphics.BitmapFactory
import android.view.Gravity
import android.view.ViewGroup
import android.widget.*
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.leha.nova.BrowserActivity
import com.leha.nova.R
import com.leha.nova.browser.BrowserTab
import com.leha.nova.core.*
import com.leha.nova.media.Downloader
import com.leha.nova.media.StreamTools
import com.leha.nova.proxy.NetEngine
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import okhttp3.Request

object PageImages {
    private class Cell(val box: FrameLayout,val image: ImageView,val number: TextView): RecyclerView.ViewHolder(box) {
        var job: Job?=null
    }
    fun show(a: BrowserActivity, tab: BrowserTab, links: List<String>) {
        val urls = links.filter { it.startsWith("https://") || it.startsWith("http://") }.distinct()
        if (urls.isEmpty()) { a.toast(R.string.no_images); return }
        val route = tab.route
        val cookies = tab.cookieManager
        val client = NetEngine.client(route.proxy,route.doh,cookies)
        val scope = CoroutineScope(a.lifecycleScope.coroutineContext + SupervisorJob(a.lifecycleScope.coroutineContext[Job]))
        val slots = Semaphore(3)
        val selected = mutableSetOf<Int>()
        val dialog = SheetKit.create(a,"Ảnh trên trang · ${urls.size}",scrollable=false) { box,d ->
            val all = a.link("Chọn hết") {}
            val save = a.link("Tải ảnh",true) {}
            val list = RecyclerView(a).apply {
                layoutManager = GridLayoutManager(a,if (a.resources.configuration.screenWidthDp>=540) 5 else 3)
            }
            fun labels() {
                all.text = if (selected.size == urls.size) "Bỏ chọn" else "Chọn hết"
                save.text = "Tải ảnh (${selected.size})"
                save.isEnabled = selected.isNotEmpty()
                save.alpha = if (save.isEnabled) 1f else .45f
            }
            list.adapter = object: RecyclerView.Adapter<Cell>() {
                override fun getItemCount() = urls.size
                override fun onCreateViewHolder(parent: ViewGroup,viewType: Int): Cell {
                    val root = object: FrameLayout(a) {
                        override fun onMeasure(w: Int,h: Int) = super.onMeasure(w,MeasureSpec.makeMeasureSpec(MeasureSpec.getSize(w),MeasureSpec.EXACTLY))
                    }
                    root.layoutParams = RecyclerView.LayoutParams(-1,-2).apply { setMargins(3.dp,3.dp,3.dp,3.dp) }
                    val image = ImageView(a).apply { scaleType = ImageView.ScaleType.CENTER_CROP }
                    val number = a.label("",12f,R.color.nova_on_primary,true).apply { gravity = Gravity.CENTER }
                    root.addView(image,FrameLayout.LayoutParams(-1,-1))
                    root.addView(number,FrameLayout.LayoutParams(32.dp,28.dp,Gravity.END).apply { topMargin = 6.dp; marginEnd=6.dp })
                    root.clipToOutline=true
                    return Cell(root,image,number)
                }
                override fun onViewRecycled(holder: Cell) { holder.job?.cancel(); holder.image.setImageDrawable(null) }
                override fun onBindViewHolder(holder: Cell,i: Int) {
                    val url = urls[i]
                    fun mark() {
                        val active = i in selected
                        holder.box.isSelected = active
                        holder.number.text = if (active) "✓" else (i+1).toString()
                        holder.number.background = roundedBg(if (active) a.ink(R.color.nova_primary) else 0x950c2524.toInt(),10)
                        holder.image.alpha = if (active) .65f else 1f
                    }
                    holder.box.contentDescription = UrlUtils.fileNameFromUrl(url)
                    holder.box.background = roundedBg(a.ink(R.color.nova_surface_variant),12)
                    holder.box.setOnClickListener { if (!selected.add(i)) selected.remove(i); mark(); labels() }
                    holder.box.setOnLongClickListener { d.dismiss(); a.newTab(url,tab.incognito); true }
                    mark()
                    if (holder.image.tag == url && holder.image.drawable != null) return
                    holder.job?.cancel()
                    holder.image.tag = url
                    holder.image.setImageResource(R.drawable.ic_photo)
                    if (StreamTools.wifiOnly && !StreamTools.wifi(a)) return
                    holder.job = scope.launch {
                        val bitmap = withContext(Dispatchers.IO) {
                            slots.withPermit {
                                runCatching {
                                    val req = Request.Builder().url(url).header("User-Agent",tab.userAgent).build()
                                    client.newCall(req).execute().use { res ->
                                        if (!res.isSuccessful || res.header("Content-Type")?.startsWith("image/") != true) return@use null
                                        val bytes = res.peekBody(4L*1024*1024).bytes()
                                        val opts = BitmapFactory.Options().apply { inJustDecodeBounds=true; inSampleSize=1 }
                                        BitmapFactory.decodeByteArray(bytes,0,bytes.size,opts)
                                        opts.inJustDecodeBounds=false
                                        while (maxOf(opts.outWidth,opts.outHeight)/opts.inSampleSize > 420) opts.inSampleSize *= 2
                                        BitmapFactory.decodeByteArray(bytes,0,bytes.size,opts)
                                    }
                                }.getOrNull()
                            }
                        }
                        if (bitmap!=null) holder.image.setImageBitmap(bitmap)
                    }
                }
            }
            all.setOnClickListener {
                if (selected.size == urls.size) selected.clear() else selected.addAll(urls.indices)
                list.adapter?.notifyDataSetChanged()
                labels()
            }
            save.setOnClickListener {
                val batch = selected.sorted().map { urls[it] }
                Downloader.confirmMetered(a) {
                    d.dismiss()
                    val stamp = System.currentTimeMillis()
                    batch.forEachIndexed { i,url ->
                        val ext = android.net.Uri.parse(url).lastPathSegment.orEmpty().substringAfterLast('.',"").lowercase()
                            .takeIf { it in listOf("jpeg","jpg","webp","png","gif","avif","bmp","svg") } ?: "jpg"
                        Downloader.enqueue(a,url,"Nova_${stamp}_${i+1}.$ext",tab.userAgent,null,cookies,false)
                    }
                    a.toast("Đã gửi ${batch.size} ảnh đến trình tải xuống")
                }
            }
            labels()
            box.addView(list,LinearLayout.LayoutParams(-1,(a.resources.displayMetrics.heightPixels*.53f).toInt(),1f))
            box.addView(a.row().apply {
                setPadding(0,10.dp,0,0)
                addView(all,fill())
                addView(save,fill())
            })
        }
        dialog.setOnDismissListener { scope.cancel() }
    }
}
