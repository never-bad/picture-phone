package com.family.videotel.ui

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.Gravity
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.RecyclerView
import androidx.viewpager2.widget.ViewPager2
import coil.Coil
import coil.request.ImageRequest
import com.family.videotel.R
import java.io.File

/**
 * 相册全屏翻看（PRD REQ-VTEL-01）：左右滑翻看生活照，右上角红色大圆关闭回照片墙，零文字。
 */
class AlbumViewerActivity : AppCompatActivity() {

    private lateinit var pager: ViewPager2
    private var files: List<String> = emptyList()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        files = intent.getStringArrayListExtra(EXTRA_FILES)?.toList() ?: emptyList()
        val startAt = intent.getIntExtra(EXTRA_INDEX, 0)

        val root = FrameLayout(this)
        pager = ViewPager2(this)
        pager.adapter = object : RecyclerView.Adapter<PhotoHolder>() {
            override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
                PhotoHolder(ImageView(parent.context))

            override fun getItemCount() = files.size
            override fun onBindViewHolder(holder: PhotoHolder, position: Int) {
                val cacheDir = (application as com.family.videotel.App).photoCache.dir
                val request = ImageRequest.Builder(holder.itemView.context)
                    .data(File(cacheDir, files[position]).absolutePath)
                    .target(holder.image)
                    .build()
                Coil.imageLoader(holder.itemView.context).enqueue(request)
            }
        }
        root.addView(pager, FrameLayout.LayoutParams(-1, -1))

        // 红色大圆关闭（老人界面零文字，图形表达"关掉"）
        val close = ImageView(this).apply { setImageResource(R.drawable.ic_close_red) }
        val closeSize = (resources.displayMetrics.density * 88).toInt()
        root.addView(close, FrameLayout.LayoutParams(closeSize, closeSize, Gravity.TOP or Gravity.END).apply {
            setMargins((resources.displayMetrics.density * 24).toInt(),
                (resources.displayMetrics.density * 24).toInt(), 0, 0)
        })
        close.setOnClickListener { finish() }

        setContentView(root)
        pager.setCurrentItem(startAt.coerceIn(0, files.size.coerceAtLeast(1) - 1), false)
    }

    private class PhotoHolder(val image: ImageView) :
        RecyclerView.ViewHolder(FullPhotoView(image))

    /** 全屏等比居中显示 */
    private class FullPhotoView(imageView: ImageView) : FrameLayout(imageView.context) {
        init {
            imageView.scaleType = ImageView.ScaleType.FIT_CENTER
            addView(imageView, LayoutParams(-1, -1))
        }
    }

    companion object {
        private const val EXTRA_FILES = "files"
        private const val EXTRA_INDEX = "index"

        fun start(context: Context, files: List<String>, index: Int) {
            val i = Intent(context, AlbumViewerActivity::class.java)
                .putStringArrayListExtra(EXTRA_FILES, ArrayList(files))
                .putExtra(EXTRA_INDEX, index)
            context.startActivity(i)
        }
    }
}
