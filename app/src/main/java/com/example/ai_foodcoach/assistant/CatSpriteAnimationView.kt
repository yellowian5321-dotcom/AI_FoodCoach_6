package com.example.ai_foodcoach.assistant

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.util.AttributeSet
import android.view.animation.LinearInterpolator
import androidx.annotation.DrawableRes
import androidx.appcompat.widget.AppCompatImageView
import kotlin.math.floor

/**
 * 播放透明 PNG Sprite Sheet 動畫。
 *
 * 功能：
 * 1. 自動偵測每格真正有圖片的範圍。
 * 2. 將每格水平置中。
 * 3. 將每格固定在相同底線。
 * 4. 一次只顯示一個完整影格。
 * 5. 避免圖片淡入淡出造成閃爍與重影。
 * 6. 只有影格改變時才重新繪製。
 */
class CatSpriteAnimationView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : AppCompatImageView(
    context,
    attrs,
    defStyleAttr
) {

    private val framePaint = Paint(
        Paint.ANTI_ALIAS_FLAG or
                Paint.FILTER_BITMAP_FLAG or
                Paint.DITHER_FLAG
    )

    private val sourceRect = Rect()

    private val contentDestinationRect =
        RectF()

    private val viewContentRect =
        RectF()

    private val bitmapCache =
        mutableMapOf<Int, Bitmap>()

    private val frameLayoutCache =
        mutableMapOf<
                FrameLayoutKey,
                FrameLayoutInfo
                >()

    private var spriteSheet: Bitmap? =
        null

    private var spriteAnimator:
            ValueAnimator? = null

    private var currentSheetRes =
        0

    private var columns =
        DEFAULT_COLUMNS

    private var rows =
        DEFAULT_ROWS

    private var frameCount =
        DEFAULT_FRAME_COUNT

    private var frameBounds:
            List<Rect> = emptyList()

    private var maximumContentWidth =
        1

    private var maximumContentHeight =
        1

    private var currentFrame =
        0

    private var animationToken =
        0

    /**
     * 判斷指定的 Sprite Sheet
     * 是否正在播放。
     */
    fun isPlaying(
        @DrawableRes drawableRes: Int
    ): Boolean {
        return currentSheetRes ==
                drawableRes &&
                spriteAnimator?.isRunning ==
                true
    }

    /**
     * 播放 Sprite Sheet。
     */
    fun playSpriteSheet(
        @DrawableRes drawableRes: Int,
        durationMillis: Long,
        loop: Boolean,
        restart: Boolean = true,
        columns: Int = DEFAULT_COLUMNS,
        rows: Int = DEFAULT_ROWS,
        frameCount: Int =
            columns * rows,
        onFinished: (() -> Unit)? = null
    ) {
        /*
         * 同一個動畫已經播放時，
         * restart=false 就不要重啟。
         */
        if (
            !restart &&
            currentSheetRes ==
            drawableRes &&
            spriteAnimator?.isRunning ==
            true
        ) {
            return
        }

        stopSpriteAnimation(
            clearSheet = false
        )

        /*
         * 優先讀取已快取的 Bitmap。
         */
        val decodedSheet =
            bitmapCache[drawableRes]
                ?: BitmapFactory
                    .decodeResource(
                        resources,
                        drawableRes
                    )
                    ?.also { bitmap ->
                        bitmapCache[
                            drawableRes
                        ] = bitmap
                    }
                ?: run {
                    setImageResource(
                        drawableRes
                    )

                    onFinished?.invoke()

                    return
                }

        this.columns =
            columns.coerceAtLeast(1)

        this.rows =
            rows.coerceAtLeast(1)

        this.frameCount =
            frameCount.coerceIn(
                1,
                this.columns *
                        this.rows
            )

        val layoutKey =
            FrameLayoutKey(
                drawableRes =
                    drawableRes,

                columns =
                    this.columns,

                rows =
                    this.rows,

                frameCount =
                    this.frameCount
            )

        /*
         * 偵測每一格實際內容範圍。
         * 同一張圖只需要偵測一次。
         */
        val layoutInfo =
            frameLayoutCache[
                layoutKey
            ] ?: buildFrameLayoutInfo(
                bitmap =
                    decodedSheet,

                columns =
                    this.columns,

                rows =
                    this.rows,

                frameCount =
                    this.frameCount
            ).also { info ->
                frameLayoutCache[
                    layoutKey
                ] = info
            }

        spriteSheet =
            decodedSheet

        currentSheetRes =
            drawableRes

        frameBounds =
            layoutInfo.frameBounds

        maximumContentWidth =
            layoutInfo
                .maximumContentWidth

        maximumContentHeight =
            layoutInfo
                .maximumContentHeight

        /*
         * 不再讓 ImageView 自己畫完整圖片。
         * 改由 onDraw() 畫出指定影格。
         */
        super.setImageDrawable(null)

        currentFrame = 0

        invalidate()

        if (
            this.frameCount <= 1 ||
            durationMillis <= 0L
        ) {
            onFinished?.invoke()
            return
        }

        val token =
            ++animationToken

        val endValue =
            if (loop) {
                this.frameCount
                    .toFloat()
            } else {
                (
                        this.frameCount -
                                1
                        ).toFloat()
            }

        var cancelled =
            false

        spriteAnimator =
            ValueAnimator.ofFloat(
                0f,
                endValue
            ).apply {
                duration =
                    durationMillis

                interpolator =
                    LinearInterpolator()

                repeatCount =
                    if (loop) {
                        ValueAnimator
                            .INFINITE
                    } else {
                        0
                    }

                addUpdateListener {
                        animator ->

                    updateDisplayedFrame(
                        framePosition =
                            animator
                                .animatedValue
                                    as Float,

                        loop =
                            loop
                    )
                }

                addListener(
                    object :
                        AnimatorListenerAdapter() {

                        override fun
                                onAnimationCancel(
                            animation:
                            Animator
                        ) {
                            cancelled =
                                true
                        }

                        override fun
                                onAnimationEnd(
                            animation:
                            Animator
                        ) {
                            if (
                                !cancelled &&
                                token ==
                                animationToken &&
                                !loop
                            ) {
                                currentFrame =
                                    this@CatSpriteAnimationView
                                        .frameCount -
                                            1

                                invalidate()

                                onFinished
                                    ?.invoke()
                            }
                        }
                    }
                )

                start()
            }
    }

    /**
     * 停止目前 Sprite Sheet 動畫。
     */
    fun stopSpriteAnimation(
        clearSheet: Boolean = false
    ) {
        animationToken++

        spriteAnimator?.cancel()

        spriteAnimator =
            null

        if (clearSheet) {
            spriteSheet =
                null

            currentSheetRes =
                0

            frameBounds =
                emptyList()

            currentFrame =
                0

            invalidate()
        }
    }

    /**
     * 根據 ValueAnimator 的位置，
     * 計算目前要顯示哪一格。
     */
    private fun updateDisplayedFrame(
        framePosition: Float,
        loop: Boolean
    ) {
        val safeFramePosition =
            if (loop) {
                framePosition %
                        frameCount
            } else {
                framePosition
                    .coerceIn(
                        0f,
                        (
                                frameCount -
                                        1
                                ).toFloat()
                    )
            }

        val baseFrame =
            floor(
                safeFramePosition
            )
                .toInt()
                .coerceIn(
                    0,
                    frameCount - 1
                )

        /*
         * 只有影格真的改變時，
         * 才要求 Android 重新繪製。
         */
        if (
            baseFrame !=
            currentFrame
        ) {
            currentFrame =
                baseFrame

            invalidate()
        }
    }

    /**
     * 畫出目前影格。
     */
    override fun onDraw(
        canvas: Canvas
    ) {
        val sheet =
            spriteSheet

        if (
            sheet == null ||
            frameBounds.isEmpty()
        ) {
            super.onDraw(
                canvas
            )

            return
        }

        if (
            width <= 0 ||
            height <= 0
        ) {
            return
        }

        viewContentRect.set(
            paddingLeft.toFloat(),

            paddingTop.toFloat(),

            (
                    width -
                            paddingRight
                    ).toFloat(),

            (
                    height -
                            paddingBottom
                    ).toFloat()
        )

        /*
         * 一次只顯示一個完整不透明影格。
         *
         * 不再把兩張透明圖片疊在一起，
         * 避免閃爍與殘影。
         */
        drawFrame(
            canvas =
                canvas,

            sheet =
                sheet,

            frameIndex =
                currentFrame,

            alpha =
                255
        )

        framePaint.alpha =
            255
    }

    /**
     * 將指定影格畫到畫面上。
     */
    private fun drawFrame(
        canvas: Canvas,
        sheet: Bitmap,
        frameIndex: Int,
        alpha: Int
    ) {
        val bounds =
            frameBounds.getOrNull(
                frameIndex
            ) ?: return

        sourceRect.set(
            bounds
        )

        /*
         * 全部影格使用相同縮放比例，
         * 避免每格忽大忽小。
         */
        val scale =
            minOf(
                viewContentRect.width() /
                        maximumContentWidth
                            .toFloat(),

                viewContentRect.height() /
                        maximumContentHeight
                            .toFloat()
            )

        val displayedWidth =
            bounds.width() *
                    scale

        val displayedHeight =
            bounds.height() *
                    scale

        /*
         * 水平固定在正中央。
         */
        val left =
            viewContentRect
                .centerX() -
                    displayedWidth /
                    2f

        /*
         * 垂直固定在相同底線。
         */
        val bottom =
            viewContentRect.bottom

        contentDestinationRect.set(
            left,

            bottom -
                    displayedHeight,

            left +
                    displayedWidth,

            bottom
        )

        framePaint.alpha =
            alpha

        canvas.drawBitmap(
            sheet,
            sourceRect,
            contentDestinationRect,
            framePaint
        )
    }

    /**
     * 偵測 Sprite Sheet 每一格
     * 真正有圖片內容的透明範圍。
     */
    private fun buildFrameLayoutInfo(
        bitmap: Bitmap,
        columns: Int,
        rows: Int,
        frameCount: Int
    ): FrameLayoutInfo {
        val frameWidth =
            bitmap.width /
                    columns

        val frameHeight =
            bitmap.height /
                    rows

        val bitmapPixels =
            IntArray(
                bitmap.width *
                        bitmap.height
            )

        bitmap.getPixels(
            bitmapPixels,
            0,
            bitmap.width,
            0,
            0,
            bitmap.width,
            bitmap.height
        )

        val detectedBounds =
            ArrayList<Rect>(
                frameCount
            )

        var maximumWidth =
            1

        var maximumHeight =
            1

        repeat(
            frameCount
        ) { frameIndex ->

            val column =
                frameIndex %
                        columns

            val row =
                frameIndex /
                        columns

            val cellLeft =
                column *
                        frameWidth

            val cellTop =
                row *
                        frameHeight

            val cellRight =
                if (
                    column ==
                    columns - 1
                ) {
                    bitmap.width
                } else {
                    cellLeft +
                            frameWidth
                }

            val cellBottom =
                if (
                    row ==
                    rows - 1
                ) {
                    bitmap.height
                } else {
                    cellTop +
                            frameHeight
                }

            var minimumX =
                cellRight

            var minimumY =
                cellBottom

            var maximumX =
                cellLeft - 1

            var maximumY =
                cellTop - 1

            /*
             * 檢查目前格子裡每一個像素。
             */
            for (
            y in cellTop
                    until cellBottom
            ) {
                val rowOffset =
                    y *
                            bitmap.width

                for (
                x in cellLeft
                        until cellRight
                ) {
                    val alpha =
                        bitmapPixels[
                            rowOffset + x
                        ]
                            .ushr(24) and
                                0xFF

                    if (
                        alpha >
                        ALPHA_THRESHOLD
                    ) {
                        if (
                            x < minimumX
                        ) {
                            minimumX =
                                x
                        }

                        if (
                            x > maximumX
                        ) {
                            maximumX =
                                x
                        }

                        if (
                            y < minimumY
                        ) {
                            minimumY =
                                y
                        }

                        if (
                            y > maximumY
                        ) {
                            maximumY =
                                y
                        }
                    }
                }
            }

            val contentBounds =
                if (
                    maximumX >=
                    minimumX &&
                    maximumY >=
                    minimumY
                ) {
                    Rect(
                        minimumX,
                        minimumY,
                        maximumX + 1,
                        maximumY + 1
                    )
                } else {
                    Rect(
                        cellLeft,
                        cellTop,
                        cellRight,
                        cellBottom
                    )
                }

            detectedBounds +=
                contentBounds

            maximumWidth =
                maxOf(
                    maximumWidth,
                    contentBounds
                        .width()
                )

            maximumHeight =
                maxOf(
                    maximumHeight,
                    contentBounds
                        .height()
                )
        }

        return FrameLayoutInfo(
            frameBounds =
                detectedBounds,

            maximumContentWidth =
                maximumWidth,

            maximumContentHeight =
                maximumHeight
        )
    }

    override fun
            onDetachedFromWindow() {
        stopSpriteAnimation(
            clearSheet = true
        )

        bitmapCache.values.forEach {
                bitmap ->

            if (
                !bitmap.isRecycled
            ) {
                bitmap.recycle()
            }
        }

        bitmapCache.clear()

        frameLayoutCache.clear()

        super.onDetachedFromWindow()
    }

    private data class FrameLayoutKey(
        @DrawableRes
        val drawableRes: Int,

        val columns: Int,

        val rows: Int,

        val frameCount: Int
    )

    private data class FrameLayoutInfo(
        val frameBounds:
        List<Rect>,

        val maximumContentWidth:
        Int,

        val maximumContentHeight:
        Int
    )

    companion object {
        private const val
                DEFAULT_COLUMNS =
            4

        private const val
                DEFAULT_ROWS =
            4

        private const val
                DEFAULT_FRAME_COUNT =
            16

        private const val
                ALPHA_THRESHOLD =
            8
    }
}