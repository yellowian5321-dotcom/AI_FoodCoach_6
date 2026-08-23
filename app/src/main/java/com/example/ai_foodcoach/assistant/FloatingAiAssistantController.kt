package com.example.ai_foodcoach.assistant

import android.animation.AnimatorSet
import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.content.Context
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.animation.DecelerateInterpolator
import android.view.animation.OvershootInterpolator
import android.widget.FrameLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.doOnLayout
import androidx.lifecycle.lifecycleScope
import com.example.ai_foodcoach.R
import com.google.android.material.card.MaterialCardView
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs

class FloatingAiAssistantController(
    private val activity: AppCompatActivity,
    private val overlay: FrameLayout,
    private val orbContainer: FrameLayout,
    private val orbImage: CatSpriteAnimationView,
    private val glowView: View,
    private val menuDismissArea: View,
    private val quickMenuCard: MaterialCardView,
    private val quickMenuItems: List<View>,
    private val suggestionCard: MaterialCardView,
    private val suggestionText: TextView,
    suggestionAlreadyRequested: Boolean,
    private val suggestionProvider: suspend () -> String,
    private val onMenuItemSelected: (Int) -> Unit,
    private val onOpenAssistant: () -> Unit
) {

    private val positionPrefs =
        activity.getSharedPreferences(
            PREFS_NAME,
            Context.MODE_PRIVATE
        )

    private val touchSlop =
        ViewConfiguration
            .get(activity)
            .scaledTouchSlop

    private var assistantVisible = false
    private var positionRestored = false

    private var suggestionRequestedThisLaunch =
        suggestionAlreadyRequested

    private var pendingSuggestion:
            PendingSuggestion? = null

    private var quickMenuOpen = false

    private var requestJob: Job? = null
    private var bubbleJob: Job? = null
    private var dimJob: Job? = null

    private var breathingAnimator:
            AnimatorSet? = null

    private var pressAnimator:
            AnimatorSet? = null

    private var downRawX = 0f
    private var downRawY = 0f
    private var startX = 0f
    private var startY = 0f
    private var dragging = false

    init {
        setupTouchHandling()

        menuDismissArea
            .setOnClickListener {
                if (quickMenuOpen) {
                    becomeFullyVisible()

                    hideQuickMenu(
                        immediate = false
                    )
                }
            }

        suggestionCard
            .setOnClickListener {
                becomeFullyVisible()
                showIdleCharacter()
                onOpenAssistant()
            }

        quickMenuItems.forEach {
                menuItem ->

            menuItem.setOnClickListener {
                becomeFullyVisible()

                hideQuickMenu(
                    immediate = true
                )

                onMenuItemSelected(
                    menuItem.id
                )
            }
        }

        overlay.doOnLayout {
            restorePositionIfNeeded()
        }
    }

    fun setVisible(
        visible: Boolean
    ) {
        assistantVisible = visible

        if (!visible) {
            overlay.visibility =
                View.GONE

            hideSuggestion(
                immediate = true
            )

            hideQuickMenu(
                immediate = true
            )

            stopThinkingAnimation()
            stopCharacterMotion()

            orbImage.stopSpriteAnimation(
                clearSheet = true
            )

            cancelIdleDim()

            return
        }

        overlay.visibility =
            View.VISIBLE

        overlay.post {
            restorePositionIfNeeded()

            showIdleCharacter(
                immediate = true
            )

            val pending =
                pendingSuggestion

            if (pending != null) {
                pendingSuggestion = null

                showSuggestion(
                    message =
                        pending.message,

                    playWave =
                        pending.playWave,

                    visibleMillis =
                        pending.visibleMillis
                )
            } else if (
                !suggestionRequestedThisLaunch
            ) {
                requestSuggestion()
            } else if (
                requestJob?.isActive == true
            ) {
                becomeFullyVisible()
                startThinkingAnimation()
            } else {
                scheduleIdleDim()
            }
        }
    }

    fun hasRequestedSuggestionThisLaunch():
            Boolean {

        return suggestionRequestedThisLaunch
    }

    /**
     * 食物辨識完成後主動要求一則餐點建議。
     * 產生建議時小貓顯示思考狀態，
     * 完成後會招手並顯示較久的對話泡泡。
     */
    fun requestContextualSuggestion(
        provider: suspend () -> String
    ) {
        suggestionRequestedThisLaunch =
            true

        becomeFullyVisible()

        showIdleCharacter(
            immediate = true
        )

        startThinkingAnimation()

        requestJob?.cancel()

        requestJob =
            activity.lifecycleScope.launch {
                val suggestion =
                    try {
                        provider()
                    } catch (_: Exception) {
                        "我暫時無法取得 AI 建議，確認餐點份量後仍可先存入今天的紀錄。"
                    }

                stopThinkingAnimation()

                showSuggestion(
                    message = suggestion,
                    playWave = true,
                    visibleMillis =
                        CONTEXT_SUGGESTION_VISIBLE_MILLIS
                )
            }
    }

    /**
     * App 開啟時的一般建議。
     */
    private fun requestSuggestion() {
        suggestionRequestedThisLaunch =
            true

        becomeFullyVisible()

        showIdleCharacter(
            immediate = true
        )

        startThinkingAnimation()

        requestJob?.cancel()

        requestJob =
            activity.lifecycleScope.launch {
                val suggestion =
                    try {
                        suggestionProvider()
                    } catch (_: Exception) {
                        "今天記得記錄飲食與活動，我會幫你整理健康狀況。"
                    }

                stopThinkingAnimation()

                showSuggestion(
                    message = suggestion
                )
            }
    }

    private fun showSuggestion(
        message: String,
        playWave: Boolean = false,
        visibleMillis: Long =
            SUGGESTION_VISIBLE_MILLIS
    ) {
        if (!assistantVisible) {
            pendingSuggestion =
                PendingSuggestion(
                    message = message,
                    playWave = playWave,
                    visibleMillis =
                        visibleMillis
                )

            return
        }

        hideQuickMenu(
            immediate = true
        )

        bubbleJob?.cancel()
        cancelIdleDim()
        becomeFullyVisible()

        if (playWave) {
            playWaveCharacterAnimation()
        } else {
            showIdleCharacter()
        }

        suggestionText.text =
            message

        suggestionCard.visibility =
            View.VISIBLE

        suggestionCard.alpha = 0f
        suggestionCard.scaleX = 0.96f
        suggestionCard.scaleY = 0.96f

        suggestionCard.doOnLayout {
            updateSuggestionPosition()

            suggestionCard.animate()
                .alpha(1f)
                .scaleX(1f)
                .scaleY(1f)
                .setDuration(
                    BUBBLE_ENTER_MILLIS
                )
                .setInterpolator(
                    DecelerateInterpolator()
                )
                .start()
        }

        bubbleJob =
            activity.lifecycleScope.launch {
                delay(
                    visibleMillis
                )

                hideSuggestion(
                    immediate = false
                )
            }
    }

    private fun hideSuggestion(
        immediate: Boolean
    ) {
        bubbleJob?.cancel()
        bubbleJob = null

        if (
            suggestionCard.visibility !=
            View.VISIBLE
        ) {
            if (assistantVisible) {
                scheduleIdleDim()
            }

            return
        }

        if (immediate) {
            suggestionCard
                .animate()
                .cancel()

            suggestionCard.visibility =
                View.GONE

            suggestionCard.alpha = 0f

            return
        }

        suggestionCard.animate()
            .alpha(0f)
            .scaleX(0.97f)
            .scaleY(0.97f)
            .setDuration(
                BUBBLE_EXIT_MILLIS
            )
            .withEndAction {
                suggestionCard.visibility =
                    View.GONE

                scheduleIdleDim()
            }
            .start()
    }

    private fun setupTouchHandling() {
        orbContainer.setOnTouchListener {
                view,
                event ->

            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    view.parent
                        ?.requestDisallowInterceptTouchEvent(
                            true
                        )

                    downRawX = event.rawX
                    downRawY = event.rawY

                    startX =
                        orbContainer.x

                    startY =
                        orbContainer.y

                    dragging = false

                    becomeFullyVisible()
                    showIdleCharacter()

                    true
                }

                MotionEvent.ACTION_MOVE -> {
                    val deltaX =
                        event.rawX -
                                downRawX

                    val deltaY =
                        event.rawY -
                                downRawY

                    if (
                        !dragging &&
                        (
                                abs(deltaX) >
                                        touchSlop ||
                                        abs(deltaY) >
                                        touchSlop
                                )
                    ) {
                        dragging = true

                        hideSuggestion(
                            immediate = true
                        )

                        hideQuickMenu(
                            immediate = true
                        )
                    }

                    if (dragging) {
                        val maxX =
                            (
                                    overlay.width -
                                            orbContainer.width
                                    ).coerceAtLeast(0)

                        val maxY =
                            (
                                    overlay.height -
                                            orbContainer.height
                                    ).coerceAtLeast(0)

                        orbContainer.x =
                            (
                                    startX +
                                            deltaX
                                    ).coerceIn(
                                    0f,
                                    maxX.toFloat()
                                )

                        orbContainer.y =
                            (
                                    startY +
                                            deltaY
                                    ).coerceIn(
                                    0f,
                                    maxY.toFloat()
                                )

                        updateSuggestionPosition()
                    }

                    true
                }

                MotionEvent.ACTION_UP -> {
                    view.parent
                        ?.requestDisallowInterceptTouchEvent(
                            false
                        )

                    if (dragging) {
                        snapToNearestSide()
                    } else {
                        view.performClick()
                        toggleQuickMenu()
                    }

                    dragging = false

                    true
                }

                MotionEvent.ACTION_CANCEL -> {
                    view.parent
                        ?.requestDisallowInterceptTouchEvent(
                            false
                        )

                    if (dragging) {
                        snapToNearestSide()
                    } else {
                        scheduleIdleDim()
                    }

                    dragging = false

                    true
                }

                else -> false
            }
        }
    }

    private fun snapToNearestSide() {
        val centerX =
            orbContainer.x +
                    orbContainer.width / 2f

        val snapToLeft =
            centerX <
                    overlay.width / 2f

        val targetX =
            if (snapToLeft) {
                dp(
                    SIDE_MARGIN_DP
                )
            } else {
                overlay.width -
                        orbContainer.width -
                        dp(
                            SIDE_MARGIN_DP
                        )
            }
                .coerceAtLeast(0)
                .toFloat()

        orbContainer.animate()
            .x(targetX)
            .setDuration(
                SNAP_ANIMATION_MILLIS
            )
            .setInterpolator(
                OvershootInterpolator(
                    0.65f
                )
            )
            .withEndAction {
                savePosition(
                    snapToLeft
                )

                updateSuggestionPosition()
                updateQuickMenuPosition()
                scheduleIdleDim()
            }
            .start()
    }

    private fun restorePositionIfNeeded() {
        if (
            positionRestored ||
            overlay.width <= 0 ||
            overlay.height <= 0 ||
            orbContainer.width <= 0 ||
            orbContainer.height <= 0
        ) {
            return
        }

        positionRestored = true

        val onLeft =
            positionPrefs.getBoolean(
                KEY_ON_LEFT,
                false
            )

        val yFraction =
            positionPrefs.getFloat(
                KEY_Y_FRACTION,
                DEFAULT_Y_FRACTION
            )
                .coerceIn(
                    0f,
                    1f
                )

        val maxY =
            (
                    overlay.height -
                            orbContainer.height
                    ).coerceAtLeast(0)

        orbContainer.x =
            if (onLeft) {
                dp(
                    SIDE_MARGIN_DP
                ).toFloat()
            } else {
                (
                        overlay.width -
                                orbContainer.width -
                                dp(
                                    SIDE_MARGIN_DP
                                )
                        )
                    .coerceAtLeast(0)
                    .toFloat()
            }

        orbContainer.y =
            maxY *
                    yFraction

        updateSuggestionPosition()
        updateQuickMenuPosition()
    }

    private fun savePosition(
        onLeft: Boolean
    ) {
        val maxY =
            (
                    overlay.height -
                            orbContainer.height
                    ).coerceAtLeast(1)

        val yFraction =
            (
                    orbContainer.y /
                            maxY.toFloat()
                    )
                .coerceIn(
                    0f,
                    1f
                )

        positionPrefs.edit()
            .putBoolean(
                KEY_ON_LEFT,
                onLeft
            )
            .putFloat(
                KEY_Y_FRACTION,
                yFraction
            )
            .apply()
    }

    private fun updateSuggestionPosition() {
        if (
            suggestionCard.visibility !=
            View.VISIBLE ||
            suggestionCard.width <= 0 ||
            suggestionCard.height <= 0 ||
            overlay.width <= 0 ||
            overlay.height <= 0
        ) {
            return
        }

        val orbCenterX =
            orbContainer.x +
                    orbContainer.width / 2f

        val orbOnLeft =
            orbCenterX <
                    overlay.width / 2f

        val gap =
            dp(
                BUBBLE_GAP_DP
            ).toFloat()

        val desiredX =
            if (orbOnLeft) {
                orbContainer.x +
                        orbContainer.width +
                        gap
            } else {
                orbContainer.x -
                        suggestionCard.width -
                        gap
            }

        val desiredY =
            orbContainer.y +
                    (
                            orbContainer.height -
                                    suggestionCard.height
                            ) / 2f

        suggestionCard.x =
            desiredX.coerceIn(
                dp(
                    BUBBLE_EDGE_MARGIN_DP
                ).toFloat(),

                (
                        overlay.width -
                                suggestionCard.width -
                                dp(
                                    BUBBLE_EDGE_MARGIN_DP
                                )
                        )
                    .coerceAtLeast(0)
                    .toFloat()
            )

        suggestionCard.y =
            desiredY.coerceIn(
                dp(
                    BUBBLE_EDGE_MARGIN_DP
                ).toFloat(),

                (
                        overlay.height -
                                suggestionCard.height -
                                dp(
                                    BUBBLE_EDGE_MARGIN_DP
                                )
                        )
                    .coerceAtLeast(0)
                    .toFloat()
            )
    }

    private fun toggleQuickMenu() {
        animateOrbPress()

        if (quickMenuOpen) {
            hideQuickMenu(
                immediate = false
            )
        } else {
            showQuickMenu()
        }
    }

    private fun showQuickMenu() {
        hideSuggestion(
            immediate = true
        )

        cancelIdleDim()
        becomeFullyVisible()
        stopThinkingAnimation()
        playWaveCharacterAnimation()

        quickMenuOpen = true

        menuDismissArea.visibility =
            View.VISIBLE

        quickMenuCard.visibility =
            View.VISIBLE

        quickMenuCard.alpha = 1f

        quickMenuCard.doOnLayout {
            updateQuickMenuPosition()

            val orbOnLeft =
                orbContainer.x +
                        orbContainer.width / 2f <
                        overlay.width / 2f

            val startTranslationX =
                if (orbOnLeft) {
                    -dp(
                        MENU_ITEM_TRANSLATION_DP
                    ).toFloat()
                } else {
                    dp(
                        MENU_ITEM_TRANSLATION_DP
                    ).toFloat()
                }

            quickMenuItems
                .forEachIndexed {
                        index,
                        menuItem ->

                    menuItem
                        .animate()
                        .cancel()

                    menuItem.alpha = 0f

                    menuItem.translationX =
                        startTranslationX

                    menuItem.scaleX = 0.94f
                    menuItem.scaleY = 0.94f

                    menuItem.animate()
                        .alpha(1f)
                        .translationX(0f)
                        .scaleX(1f)
                        .scaleY(1f)
                        .setStartDelay(
                            index *
                                    MENU_ITEM_DELAY_MILLIS
                        )
                        .setDuration(
                            MENU_ITEM_ENTER_MILLIS
                        )
                        .setInterpolator(
                            OvershootInterpolator(
                                0.55f
                            )
                        )
                        .start()
                }
        }
    }

    private fun hideQuickMenu(
        immediate: Boolean
    ) {
        if (
            !quickMenuOpen &&
            quickMenuCard.visibility !=
            View.VISIBLE
        ) {
            return
        }

        quickMenuOpen = false

        menuDismissArea.visibility =
            View.GONE

        showIdleCharacter()

        if (
            immediate ||
            quickMenuItems.isEmpty()
        ) {
            quickMenuItems.forEach {
                    menuItem ->

                menuItem
                    .animate()
                    .cancel()

                menuItem.alpha = 1f
                menuItem.translationX = 0f
                menuItem.scaleX = 1f
                menuItem.scaleY = 1f
            }

            quickMenuCard.visibility =
                View.GONE

            return
        }

        val orbOnLeft =
            orbContainer.x +
                    orbContainer.width / 2f <
                    overlay.width / 2f

        val endTranslationX =
            if (orbOnLeft) {
                -dp(
                    MENU_ITEM_TRANSLATION_DP
                ).toFloat()
            } else {
                dp(
                    MENU_ITEM_TRANSLATION_DP
                ).toFloat()
            }

        val reversedItems =
            quickMenuItems
                .asReversed()

        reversedItems
            .forEachIndexed {
                    index,
                    menuItem ->

                val animation =
                    menuItem.animate()
                        .alpha(0f)
                        .translationX(
                            endTranslationX
                        )
                        .scaleX(0.94f)
                        .scaleY(0.94f)
                        .setStartDelay(
                            index *
                                    MENU_ITEM_EXIT_DELAY_MILLIS
                        )
                        .setDuration(
                            MENU_ITEM_EXIT_MILLIS
                        )

                if (
                    index ==
                    reversedItems.lastIndex
                ) {
                    animation.withEndAction {
                        quickMenuCard.visibility =
                            View.GONE

                        quickMenuItems.forEach {
                                item ->

                            item.alpha = 1f
                            item.translationX = 0f
                            item.scaleX = 1f
                            item.scaleY = 1f
                        }

                        scheduleIdleDim()
                    }
                }

                animation.start()
            }
    }

    private fun updateQuickMenuPosition() {
        if (
            quickMenuCard.visibility !=
            View.VISIBLE ||
            quickMenuCard.width <= 0 ||
            quickMenuCard.height <= 0 ||
            overlay.width <= 0 ||
            overlay.height <= 0
        ) {
            return
        }

        val orbOnLeft =
            orbContainer.x +
                    orbContainer.width / 2f <
                    overlay.width / 2f

        val gap =
            dp(
                BUBBLE_GAP_DP
            ).toFloat()

        val desiredX =
            if (orbOnLeft) {
                orbContainer.x +
                        orbContainer.width +
                        gap
            } else {
                orbContainer.x -
                        quickMenuCard.width -
                        gap
            }

        val desiredY =
            orbContainer.y +
                    (
                            orbContainer.height -
                                    quickMenuCard.height
                            ) / 2f

        quickMenuCard.x =
            desiredX.coerceIn(
                dp(
                    BUBBLE_EDGE_MARGIN_DP
                ).toFloat(),

                (
                        overlay.width -
                                quickMenuCard.width -
                                dp(
                                    BUBBLE_EDGE_MARGIN_DP
                                )
                        )
                    .coerceAtLeast(0)
                    .toFloat()
            )

        quickMenuCard.y =
            desiredY.coerceIn(
                dp(
                    BUBBLE_EDGE_MARGIN_DP
                ).toFloat(),

                (
                        overlay.height -
                                quickMenuCard.height -
                                dp(
                                    BUBBLE_EDGE_MARGIN_DP
                                )
                        )
                    .coerceAtLeast(0)
                    .toFloat()
            )
    }

    private fun animateOrbPress() {
        pressAnimator?.cancel()

        orbContainer.scaleX = 1f
        orbContainer.scaleY = 1f

        val scaleX =
            ObjectAnimator.ofFloat(
                orbContainer,
                View.SCALE_X,
                1f,
                0.86f,
                1.08f,
                1f
            )

        val scaleY =
            ObjectAnimator.ofFloat(
                orbContainer,
                View.SCALE_Y,
                1f,
                0.86f,
                1.08f,
                1f
            )

        pressAnimator =
            AnimatorSet().apply {
                playTogether(
                    scaleX,
                    scaleY
                )

                duration =
                    ORB_PRESS_MILLIS

                start()
            }
    }

    private fun becomeFullyVisible() {
        cancelIdleDim()

        orbContainer.animate()
            .alpha(
                ACTIVE_ALPHA
            )
            .setDuration(
                BRIGHTEN_MILLIS
            )
            .start()
    }

    private fun scheduleIdleDim() {
        if (
            !assistantVisible ||
            suggestionCard.visibility ==
            View.VISIBLE ||
            quickMenuOpen
        ) {
            return
        }

        cancelIdleDim()

        dimJob =
            activity.lifecycleScope.launch {
                delay(
                    IDLE_BEFORE_DIM_MILLIS
                )

                if (
                    assistantVisible &&
                    suggestionCard.visibility !=
                    View.VISIBLE &&
                    !quickMenuOpen &&
                    requestJob?.isActive != true &&
                    !dragging
                ) {
                    orbContainer.animate()
                        .alpha(
                            IDLE_ALPHA
                        )
                        .setDuration(
                            DIM_ANIMATION_MILLIS
                        )
                        .start()

                    delay(
                        LIE_DOWN_AFTER_DIM_MILLIS
                    )

                    if (
                        assistantVisible &&
                        suggestionCard.visibility !=
                        View.VISIBLE &&
                        !quickMenuOpen &&
                        requestJob?.isActive != true &&
                        !dragging
                    ) {
                        showLyingCharacter()
                    }
                }
            }
    }

    private fun cancelIdleDim() {
        dimJob?.cancel()
        dimJob = null
    }

    private fun startThinkingAnimation() {
        stopThinkingAnimation()
        stopCharacterMotion()

        glowView.visibility =
            View.VISIBLE

        val glowAlpha =
            ObjectAnimator.ofFloat(
                glowView,
                View.ALPHA,
                0.2f,
                0.85f,
                0.2f
            ).apply {
                duration =
                    BREATHING_MILLIS

                repeatCount =
                    ValueAnimator.INFINITE
            }

        val glowScaleX =
            ObjectAnimator.ofFloat(
                glowView,
                View.SCALE_X,
                0.9f,
                1.18f,
                0.9f
            ).apply {
                duration =
                    BREATHING_MILLIS

                repeatCount =
                    ValueAnimator.INFINITE
            }

        val glowScaleY =
            ObjectAnimator.ofFloat(
                glowView,
                View.SCALE_Y,
                0.9f,
                1.18f,
                0.9f
            ).apply {
                duration =
                    BREATHING_MILLIS

                repeatCount =
                    ValueAnimator.INFINITE
            }

        val orbScaleX =
            ObjectAnimator.ofFloat(
                orbImage,
                View.SCALE_X,
                1f,
                1.05f,
                1f
            ).apply {
                duration =
                    BREATHING_MILLIS

                repeatCount =
                    ValueAnimator.INFINITE
            }

        val orbScaleY =
            ObjectAnimator.ofFloat(
                orbImage,
                View.SCALE_Y,
                1f,
                1.05f,
                1f
            ).apply {
                duration =
                    BREATHING_MILLIS

                repeatCount =
                    ValueAnimator.INFINITE
            }

        breathingAnimator =
            AnimatorSet().apply {
                playTogether(
                    glowAlpha,
                    glowScaleX,
                    glowScaleY,
                    orbScaleX,
                    orbScaleY
                )

                start()
            }
    }

    private fun stopThinkingAnimation() {
        breathingAnimator?.cancel()
        breathingAnimator = null

        glowView.visibility =
            View.INVISIBLE

        glowView.alpha = 0f
        glowView.scaleX = 1f
        glowView.scaleY = 1f

        orbImage.scaleX = 1f
        orbImage.scaleY = 1f

        if (
            assistantVisible &&
            !quickMenuOpen
        ) {
            startIdleCharacterMotion()
        }
    }

    private fun showIdleCharacter(
        immediate: Boolean = false
    ) {
        stopCharacterMotion()

        orbImage.playSpriteSheet(
            drawableRes =
                R.drawable.cat_anim_idle_sheet,

            durationMillis =
                IDLE_ANIMATION_MILLIS,

            loop = true,
            restart = immediate
        )
    }

    private fun showLyingCharacter() {
        if (
            !assistantVisible ||
            quickMenuOpen ||
            suggestionCard.visibility ==
            View.VISIBLE ||
            requestJob?.isActive == true ||
            dragging
        ) {
            return
        }

        stopCharacterMotion()

        orbImage.playSpriteSheet(
            drawableRes =
                R.drawable.cat_anim_lie_down_sheet,

            durationMillis =
                LIE_DOWN_ANIMATION_MILLIS,

            loop = false
        ) {
            if (
                assistantVisible &&
                !quickMenuOpen &&
                suggestionCard.visibility !=
                View.VISIBLE &&
                requestJob?.isActive != true &&
                !dragging
            ) {
                orbImage.pivotX =
                    orbImage.width / 2f

                orbImage.pivotY =
                    orbImage.height.toFloat()

                orbImage.scaleX =
                    SLEEP_CHARACTER_SCALE

                orbImage.scaleY =
                    SLEEP_CHARACTER_SCALE

                orbImage.playSpriteSheet(
                    drawableRes =
                        R.drawable.cat_anim_sleep_sheet,

                    durationMillis =
                        SLEEP_ANIMATION_MILLIS,

                    loop = true
                )
            }
        }
    }

    private fun playWaveCharacterAnimation() {
        stopCharacterMotion()

        orbImage.playSpriteSheet(
            drawableRes =
                R.drawable.cat_anim_wave_sheet,

            durationMillis =
                WAVE_ANIMATION_MILLIS,

            loop = false
        ) {
            if (assistantVisible) {
                showIdleCharacter(
                    immediate = true
                )
            }
        }
    }

    private fun startIdleCharacterMotion() {
        if (
            !assistantVisible ||
            quickMenuOpen ||
            requestJob?.isActive == true
        ) {
            return
        }

        if (
            !orbImage.isPlaying(
                R.drawable.cat_anim_idle_sheet
            )
        ) {
            showIdleCharacter(
                immediate = false
            )
        }
    }

    private fun stopCharacterMotion() {
        orbImage.rotation = 0f
        orbImage.translationY = 0f

        orbImage.scaleX = 1f
        orbImage.scaleY = 1f

        orbImage.pivotX =
            orbImage.width / 2f

        orbImage.pivotY =
            orbImage.height / 2f
    }

    fun dispose() {
        requestJob?.cancel()
        bubbleJob?.cancel()
        dimJob?.cancel()

        stopThinkingAnimation()
        stopCharacterMotion()

        orbImage.stopSpriteAnimation(
            clearSheet = true
        )

        pressAnimator?.cancel()
        pressAnimator = null

        orbContainer
            .animate()
            .cancel()

        suggestionCard
            .animate()
            .cancel()

        menuDismissArea
            .setOnClickListener(null)

        quickMenuCard
            .animate()
            .cancel()

        quickMenuItems.forEach {
            it.animate().cancel()
        }
    }

    private fun dp(
        value: Int
    ): Int {
        return (
                value *
                        activity.resources
                            .displayMetrics
                            .density
                ).toInt()
    }

    private data class PendingSuggestion(
        val message: String,
        val playWave: Boolean,
        val visibleMillis: Long
    )

    companion object {
        private const val PREFS_NAME =
            "floating_ai_assistant"

        private const val KEY_ON_LEFT =
            "orb_on_left"

        private const val KEY_Y_FRACTION =
            "orb_y_fraction"

        private const val DEFAULT_Y_FRACTION =
            0.56f

        private const val ACTIVE_ALPHA =
            1f

        private const val IDLE_ALPHA =
            0.6f

        private const val SLEEP_CHARACTER_SCALE =
            0.91f

        private const val SIDE_MARGIN_DP =
            8

        private const val BUBBLE_GAP_DP =
            8

        private const val BUBBLE_EDGE_MARGIN_DP =
            10

        private const val MENU_ITEM_TRANSLATION_DP =
            20

        private const val SUGGESTION_VISIBLE_MILLIS =
            5_000L

        private const val CONTEXT_SUGGESTION_VISIBLE_MILLIS =
            9_000L

        private const val IDLE_BEFORE_DIM_MILLIS =
            2_000L

        private const val BREATHING_MILLIS =
            1_500L

        private const val LIE_DOWN_AFTER_DIM_MILLIS =
            2_600L

        private const val IDLE_ANIMATION_MILLIS =
            1_200L

        private const val WAVE_ANIMATION_MILLIS =
            1_600L

        private const val LIE_DOWN_ANIMATION_MILLIS =
            1_000L

        private const val SLEEP_ANIMATION_MILLIS =
            1_500L

        private const val BUBBLE_ENTER_MILLIS =
            220L

        private const val BUBBLE_EXIT_MILLIS =
            180L

        private const val BRIGHTEN_MILLIS =
            180L

        private const val DIM_ANIMATION_MILLIS =
            320L

        private const val SNAP_ANIMATION_MILLIS =
            240L

        private const val ORB_PRESS_MILLIS =
            320L

        private const val MENU_ITEM_DELAY_MILLIS =
            65L

        private const val MENU_ITEM_ENTER_MILLIS =
            220L

        private const val MENU_ITEM_EXIT_DELAY_MILLIS =
            35L

        private const val MENU_ITEM_EXIT_MILLIS =
            130L
    }
}