package com.leha.nova.ui

import android.app.Dialog
import android.graphics.BitmapFactory
import android.view.*
import android.widget.*
import androidx.core.view.*
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.RecyclerView
import androidx.viewpager2.widget.ViewPager2
import com.leha.nova.BrowserActivity
import com.leha.nova.R
import com.leha.nova.core.dp
import com.leha.nova.core.roundedBg
import kotlinx.coroutines.*
import org.json.JSONObject
import java.io.File

/** Only keep three rows of thumbnails in memory. Full photos load on demand. */
internal class PhotoGrid(
    private val a: BrowserActivity,
    private val resolve: (JSONObject) -> File,
    private val open: (JSONObject) -> Unit,
    private val remove: (JSONObject) -> Unit
) : LinearLayout(a) {
    private var entries = listOf<JSONObject>()
    private var first = 0
    private var cols = 3
    private var jobs = SupervisorJob(a.lifecycleScope.coroutineContext[Job])
    private fun square() = object: FrameLayout(a) {
        override fun onMeasure(w: Int,h: Int) = super.onMeasure(w,MeasureSpec.makeMeasureSpec(MeasureSpec.getSize(w),MeasureSpec.EXACTLY))
    }
    init { orientation = VERTICAL }
    override fun onSizeChanged(w: Int,h: Int,oldw: Int,oldh: Int) {
        super.onSizeChanged(w,h,oldw,oldh)
        val next = (w / 96.dp).coerceIn(2,5)
        if (next != cols) {
            cols = next
            post { render(entries) }
        }
    }
    fun stop() { jobs.cancel() }
    private fun loadPhoto(image: ImageView, o: JSONObject, size: Int): Job {
        image.setImageResource(R.drawable.ic_photo)
        return a.lifecycleScope.launch(jobs) {
            val bitmap = withContext(Dispatchers.IO) {
                val file = resolve(o)
                val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true; inSampleSize = 1 }
                BitmapFactory.decodeFile(file.path,opts)
                opts.inJustDecodeBounds = false
                while (maxOf(opts.outWidth,opts.outHeight)/opts.inSampleSize > size) opts.inSampleSize *= 2
                BitmapFactory.decodeFile(file.path,opts)
            }
            if (bitmap != null) image.setImageBitmap(bitmap)
        }
    }
    fun render(photos: List<JSONObject>, end: Boolean = false) {
        jobs.cancelChildren()
        entries = photos
        removeAllViews()
        if (photos.isEmpty()) { first=0; return }
        val per = cols * 3
        val last = photos.lastIndex / per * per
        first = if (end) last else (first/per*per).coerceIn(0,last)
        val stop = minOf(first+per,photos.size)
        addView(a.row().apply {
            addView(a.label("Ảnh  ·  ${photos.size}",14f,medium=true).apply { minHeight = 38.dp },fill())
            if (photos.size > per) {
                addView(a.label("${first+1}–$stop",12f,R.color.nova_text_secondary))
                addView(a.icon(R.drawable.ic_left,"Ảnh trước") { first -= per; render(entries) }.apply {
                    isEnabled = first > 0; alpha = if (isEnabled) 1f else .3f
                }, LayoutParams(40.dp,42.dp))
                addView(a.icon(R.drawable.ic_right,"Ảnh sau") { first += per; render(entries) }.apply {
                    isEnabled = first < last; alpha = if (isEnabled) 1f else .3f
                }, LayoutParams(40.dp,42.dp))
            }
        })
        for (start in first until stop step cols) {
            val row = a.row()
            for (i in start until start+cols) {
                val tile = square()
                row.addView(tile,fill().apply { setMargins(3.dp,3.dp,3.dp,3.dp) })
                if (i >= stop) continue
                val o = photos[i]
                tile.background = roundedBg(a.ink(R.color.nova_surface_variant),12)
                tile.clipToOutline = true
                val preview = ImageView(a).apply {
                    scaleType = ImageView.ScaleType.CENTER_CROP
                    contentDescription = "Ảnh ${i+1} · ${o.getString("name")}"
                    setOnClickListener { viewer(i) }
                    setOnLongClickListener { open(o); true }
                }
                tile.addView(preview,FrameLayout.LayoutParams(-1,-1))
                loadPhoto(preview,o,420)
                val close = a.icon(R.drawable.ic_cross,"Gỡ ảnh ${i+1}") { remove(o) }.apply {
                    setColorFilter(android.graphics.Color.WHITE)
                    background = roundedBg(0x9e142421.toInt(),18)
                }
                tile.addView(close,FrameLayout.LayoutParams(30.dp,30.dp,Gravity.END or Gravity.TOP).apply {
                    topMargin=5.dp; marginEnd=5.dp
                })
            }
            addView(row)
        }
    }

    private class Slide(val image: ImageView): RecyclerView.ViewHolder(image) { var task: Job? = null }
    private fun viewer(pos: Int) {
        val d = Dialog(a,R.style.Theme_Nova_Editor)
        WindowCompat.setDecorFitsSystemWindows(d.window!!,false)
        val images = entries
        val root = LinearLayout(a).apply {
            orientation = VERTICAL
            setBackgroundColor(a.ink(R.color.nova_surface))
        }
        ViewCompat.setOnApplyWindowInsetsListener(root) { v, insets ->
            val p = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            v.setPadding(p.left,p.top,p.right,p.bottom)
            insets
        }
        val pager = ViewPager2(a)
        val count = a.label("",16f,medium=true).apply { gravity = Gravity.CENTER }
        root.addView(a.row().apply {
            addView(a.icon(R.drawable.ic_cross,"Đóng ảnh") { d.dismiss() }, LayoutParams(52.dp,52.dp))
            addView(count,fill())
            addView(a.link("Mở") { open(images[pager.currentItem]) })
        })
        root.addView(pager,LayoutParams(-1,0,1f))
        pager.adapter = object : RecyclerView.Adapter<Slide>() {
            override fun getItemCount() = images.size
            override fun onCreateViewHolder(parent: ViewGroup,viewType: Int) = Slide(ImageView(a).apply {
                layoutParams = ViewGroup.LayoutParams(-1,-1)
                scaleType = ImageView.ScaleType.FIT_CENTER
            })
            override fun onBindViewHolder(holder: Slide, position: Int) {
                holder.task?.cancel()
                holder.task = loadPhoto(holder.image,images[position],2048)
            }
            override fun onViewRecycled(holder: Slide) {
                holder.task?.cancel()
                holder.image.setImageDrawable(null)
            }
        }
        pager.registerOnPageChangeCallback(object: ViewPager2.OnPageChangeCallback() {
            override fun onPageSelected(position: Int) { count.text = "${position+1}/${images.size}" }
        })
        pager.setCurrentItem(pos,false)
        d.setOnDismissListener { pager.adapter = null }
        d.setContentView(root)
        d.show()
        d.window!!.setLayout(-1,-1)
    }
}
