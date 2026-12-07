/**
 * PixelBoard - Gboard Enhancement Mod
 *
 * Maintained and customized by Akshay Kadam (@Akshayykadam)
 * Repository: https://github.com/Akshayykadam/PixelBoard
 * Licensed under the GNU General Public License v3.0 (GPLv3)
 */
package com.akshaykadam.pixelboard.extension.keyboard;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ObjectAnimator;
import android.animation.ValueAnimator;
import android.content.Context;
import android.content.res.ColorStateList;
import android.content.res.Resources;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.InsetDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.Build;
import android.util.Log;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.view.animation.LinearInterpolator;
import android.widget.ImageView;

import com.akshaykadam.pixelboard.extension.settings.GboardExpressiveLookSettings;

import java.lang.ref.WeakReference;
import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * Material 3 Expressive look and motion (issue #133): selectable expressive
 * toolbar shapes with press/rotation/voice-listening morphs, active toolbar
 * icon pops, floating voice toolbar styling, no divider line above the emoji
 * row at the rounded keyboard top, multi-axis spring key-press physics with
 * corner morphing, popup physics, staggered key-wave layout transitions, and
 * smooth toolbar spacing glides.
 *
 * <p>Called from Gboard's top-rounded keyboard module, {@code SoftKeyView}, and
 * {@code BasicPopupView}. Every step is best effort and leaves the stock look
 * in place when the expected views are not found.</p>
 */
public final class GboardExpressiveLookRuntime {
    private static final String TAG = "GboardPatches";

    static final int SUNBURST_WAVES = 12;
    static final float SUNBURST_DEPTH = 0.04f;
    /** Pressed keys soften about halfway toward a circle; active keys become one. */
    static final float SUNBURST_PRESSED_DEPTH = 0.02f;
    static final float SUNBURST_ACTIVE_DEPTH = 0f;
    static final float SUNBURST_SCALE = 0.80f;
    private static final float HEADER_SUNBURST_ENLARGEMENT = 1.15f;
    private static final float STOCK_HEADER_CIRCLE_DP = 34f;
    static final float SUNBURST_PRESSED_SCALE = 0.90f;
    static final float SUNBURST_ACTIVE_PRESSED_SCALE = 0.94f;
    static final float TOOLBAR_ACCESS_POINT_ICON_SCALE = 1.14f;
    static final float SUNBURST_STEP_DEGREES = 360f / SUNBURST_WAVES;
    private static final int FALLBACK_SUNBURST_FILL = 0xFFD7C4FF;
    private static final int FALLBACK_SUNBURST_ICON = 0xFF2A1450;
    private static final int RIPPLE_COLOR = 0x33000000;

    static final String MENU_KEY_ID = "key_pos_header_access_points_menu";
    static final String MIC_KEY_ID = "key_pos_header_power_key";
    static final String TOOLBAR_HOLDER_ID = "keyboard_header_view_holder";
    // Obfuscated resource IDs for the keyboard and voice-action slots in the companion widget.
    private static final int[][] VOICE_TOOLBAR_KEYS = {
            {0x7f0b2a71, 0x7f0b2a81}, // Gboard 18.8.3
            {0x7f0b2a35, 0x7f0b2a45}, // Gboard 18.6.3
    };
    /** android:tag on the emoji row (fast access bar) container in Gboard's layout. */
    static final String EMOJI_ROW_DIVIDER_TAG = ".divider.horizontal.for-fast-access-bar";
    /** Extra space above the toolbar when it is the top row, clear of the rounded corners. */
    static final int TOOLBAR_TOP_SPACING_DP = 8;
    /** Symmetric horizontal margin so toolbar buttons sit clear of the rounded corners and screen edges. */
    static final int TOOLBAR_SIDE_SPACING_DP = 12;

    private static final int PANEL_ENTRANCE_TRANSLATION_DP = 10;
    private static final float TRANSFORM_EPSILON = 0.01f;
    private static final float PANEL_ENTRANCE_ALPHA = 0.88f;
    private static final float TOOLBAR_ACTIVE_POP_START_SCALE = 0.80f;
    private static final float VOICE_BREATH_AMPLITUDE = 0.035f;

    /** Views found on the last keyboard view change, re-checked before every frame. */
    private static final class Targets implements ViewTreeObserver.OnPreDrawListener {
        final WeakReference<View> rootRef;
        WeakReference<View> menuKey = new WeakReference<View>(null);
        WeakReference<View> micKey = new WeakReference<View>(null);
        WeakReference<View> emojiRow = new WeakReference<View>(null);
        WeakReference<View> toolbarHolder = new WeakReference<View>(null);

        Targets(View root) {
            this.rootRef = new WeakReference<View>(root);
        }

        @Override
        public boolean onPreDraw() {
            try {
                View holder = toolbarHolder.get();
                View root = rootRef.get();
                if ((holder == null || !holder.isAttachedToWindow()) && root != null) {
                    holder = findViewByIdName(root, TOOLBAR_HOLDER_ID);
                    if (holder != null) {
                        toolbarHolder = new WeakReference<View>(holder);
                    }
                }
                View menu = null;
                View mic = null;
                // Style every visible header child inside toolbarHolder (including incoming
                // crossfade children alongside an outgoing one), preferring the last child.
                if (holder instanceof ViewGroup && holder.isAttachedToWindow()) {
                    ViewGroup holderGroup = (ViewGroup) holder;
                    for (int i = 0; i < holderGroup.getChildCount(); i++) {
                        View child = holderGroup.getChildAt(i);
                        if (child.getVisibility() != View.VISIBLE) {
                            continue;
                        }
                        View childMenu = findShownViewByIdName(child, MENU_KEY_ID);
                        View childMic = findShownViewByIdName(child, MIC_KEY_ID);
                        styleSunburst(childMenu, false, false);
                        styleSunburst(childMic, true, false);
                        if (childMenu != null) {
                            menu = childMenu;
                        }
                        if (childMic != null) {
                            mic = childMic;
                        }
                    }
                    menuKey = new WeakReference<View>(menu);
                    micKey = new WeakReference<View>(mic);
                } else {
                    menu = menuKey.get();
                    mic = micKey.get();
                    styleSunburst(menu, false, false);
                    styleSunburst(mic, true, false);
                }
                animateActiveToolbarIcons(holder, menu, mic);
                hideTopDivider(emojiRow.get());
                spaceToolbar(holder, menu, mic);
                scaleToolbarIcons(holder, menu, mic);
                trackHiddenKeyboardViews();
            } catch (Throwable throwable) {
                Log.w(TAG, "[expressive] pre-draw failed", throwable);
            }
            return true;
        }
    }

    private static final class VoiceToolbar implements View.OnAttachStateChangeListener,
            ViewTreeObserver.OnPreDrawListener {
        private final View widget;
        private final int keyboardId;
        private final int actionId;
        private ViewTreeObserver observer;

        VoiceToolbar(View widget, int keyboardId, int actionId) {
            this.widget = widget;
            this.keyboardId = keyboardId;
            this.actionId = actionId;
        }

        @Override
        public void onViewAttachedToWindow(View view) {
            observer = view.getViewTreeObserver();
            observer.addOnPreDrawListener(this);
        }

        @Override
        public void onViewDetachedFromWindow(View view) {
            if (observer != null && observer.isAlive()) {
                observer.removeOnPreDrawListener(this);
            }
            observer = null;
        }

        @Override
        public boolean onPreDraw() {
            try {
                if (widget.isShown()) {
                    // Gboard rebinds the same action slot as microphone, Done, or editor action.
                    styleSunburst(widget.findViewById(keyboardId), false, true);
                    styleSunburst(widget.findViewById(actionId), true, true);
                }
            } catch (Throwable throwable) {
                Log.w(TAG, "[expressive] voice toolbar styling failed", throwable);
            }
            return true;
        }
    }

    private static final Map<View, Boolean> voiceToolbars =
            Collections.synchronizedMap(new WeakHashMap<View, Boolean>());
    private static final Map<View, Targets> targetsByRoot =
            Collections.synchronizedMap(new WeakHashMap<View, Targets>());
    private static final Map<View, Boolean> activeKeyboardViews =
            Collections.synchronizedMap(new WeakHashMap<View, Boolean>());
    private static final Map<View, Boolean> toolbarMarginInitialized =
            Collections.synchronizedMap(new WeakHashMap<View, Boolean>());
    private static final Map<View, int[]> originalToolbarHorizontalMargins =
            Collections.synchronizedMap(new WeakHashMap<View, int[]>());
    private static final Map<View, Boolean> toolbarActivatedStates =
            Collections.synchronizedMap(new WeakHashMap<View, Boolean>());
    private static volatile String lastSummary;

    private GboardExpressiveLookRuntime() {
    }

    public static void onKeyboardView(View view) {
        try {
            if (view == null || !GboardExpressiveLookSettings.isEnabled(view.getContext())) {
                return;
            }
            // Runs after the module has applied its rounded outline.
            view.post(() -> applySafely(view));
        } catch (Throwable throwable) {
            Log.w(TAG, "[expressive] failed to schedule", throwable);
        }
    }

    public static void onCompanionWidget(View widget) {
        try {
            if (widget == null || voiceToolbars.containsKey(widget)
                    || !GboardExpressiveLookSettings.isEnabled(widget.getContext())) {
                return;
            }
            for (int[] keyIds : VOICE_TOOLBAR_KEYS) {
                if (widget.findViewById(keyIds[0]) instanceof ViewGroup
                        && widget.findViewById(keyIds[1]) instanceof ViewGroup) {
                    VoiceToolbar toolbar = new VoiceToolbar(widget, keyIds[0], keyIds[1]);
                    widget.addOnAttachStateChangeListener(toolbar);
                    voiceToolbars.put(widget, Boolean.TRUE);
                    if (widget.isAttachedToWindow()) {
                        toolbar.onViewAttachedToWindow(widget);
                    }
                    return;
                }
            }
        } catch (Throwable throwable) {
            Log.w(TAG, "[expressive] voice toolbar setup failed", throwable);
        }
    }

    /**
     * Called from {@code SoftKeyView.setPressed(boolean)} to give keys tactile
     * Material 3 Expressive spring feedback and corner-radius morphing without
     * delaying touch dispatch.
     */
    public static void onSoftKeyPressed(View key, boolean pressed) {
        M3ExpressiveKeyFeedback.onSoftKeyPressed(key, pressed);
    }

    /**
     * Called from {@code BasicPopupView} when a key preview popup is bound and
     * about to appear, adding selectable M3 Expressive motion and optional
     * expressive single-character popup shapes.
     */
    public static void onPopupView(View popup) {
        M3ExpressivePopupMotion.onPopupView(popup);
    }

    static void applySafely(View view) {
        try {
            View root = view.getRootView();
            if (root.getWidth() == 0 || root.getHeight() == 0) {
                return;
            }
            Targets targets = targetsByRoot.get(root);
            if (targets == null) {
                targets = new Targets(root);
                targetsByRoot.put(root, targets);
                root.getViewTreeObserver().addOnPreDrawListener(targets);
            }
            View menuKey = findShownViewByIdName(root, MENU_KEY_ID);
            View micKey = findShownViewByIdName(root, MIC_KEY_ID);
            if (menuKey != null) {
                targets.menuKey = new WeakReference<View>(menuKey);
            }
            if (micKey != null) {
                targets.micKey = new WeakReference<View>(micKey);
            }
            View emojiRow = findViewByTag(root, EMOJI_ROW_DIVIDER_TAG);
            if (emojiRow != null) {
                targets.emojiRow = new WeakReference<View>(emojiRow);
            }
            View toolbarHolder = findViewByIdName(root, TOOLBAR_HOLDER_ID);
            if (toolbarHolder != null) {
                targets.toolbarHolder = new WeakReference<View>(toolbarHolder);
            }
            targets.onPreDraw();
            if (!isInsideToolbarHolder(view, targets.toolbarHolder.get())) {
                animateKeyboardEntranceIfNew(view);
            }
            logIfChanged("[expressive] menu=" + (targets.menuKey.get() != null)
                    + " mic=" + (targets.micKey.get() != null)
                    + " emojiRow=" + (targets.emojiRow.get() != null)
                    + " toolbar=" + (targets.toolbarHolder.get() != null));
        } catch (Throwable throwable) {
            Log.w(TAG, "[expressive] failed to apply", throwable);
        }
    }

    private static void logIfChanged(String summary) {
        if (!summary.equals(lastSummary)) {
            lastSummary = summary;
            Log.w(TAG, summary);
        }
    }

    /**
     * Clears tracked keyboard views that Gboard hid (e.g., when switching
     * between ABC and ?123) so they animate again when made visible later.
     */
    private static void trackHiddenKeyboardViews() {
        synchronized (activeKeyboardViews) {
            if (activeKeyboardViews.isEmpty()) {
                return;
            }
            java.util.Iterator<Map.Entry<View, Boolean>> it =
                    activeKeyboardViews.entrySet().iterator();
            while (it.hasNext()) {
                View tracked = it.next().getKey();
                if (tracked == null || !tracked.isAttachedToWindow() || !tracked.isShown()) {
                    it.remove();
                }
            }
        }
    }

    // ---- Keyboard / panel & popup entrance animations ------------------------

    private static void animateKeyboardEntranceIfNew(View view) {
        if (!view.isAttachedToWindow() || !view.isShown()
                || view.getWidth() == 0 || view.getHeight() == 0) {
            return;
        }
        if (Boolean.TRUE.equals(activeKeyboardViews.get(view))) {
            return;
        }
        activeKeyboardViews.put(view, Boolean.TRUE);
        view.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
            @Override
            public void onViewAttachedToWindow(View v) {
            }

            @Override
            public void onViewDetachedFromWindow(View v) {
                v.removeOnAttachStateChangeListener(this);
                activeKeyboardViews.remove(v);
                M3ExpressiveKeyTransitions.cancelForKeyboard(v);
            }
        });
        if (!M3ExpressiveMotion.shouldAnimate(view.getContext())) {
            return;
        }

        M3ExpressiveKeyTransitions.LayoutTransitionPreset transitionPreset =
                M3ExpressiveKeyTransitions.LayoutTransitionPreset.fromId(
                        GboardExpressiveLookSettings.getLayoutTransition(view.getContext()));
        if (transitionPreset == M3ExpressiveKeyTransitions.LayoutTransitionPreset.NONE) {
            return;
        }
        if (transitionPreset.staggered
                && M3ExpressiveKeyTransitions.animateKeyboardEntrance(view, transitionPreset)) {
            return;
        }

        // Fallback (Classic Slide, or non-key panels such as Emoji/Clipboard):
        // Gboard positions the keyboard itself with view transforms (one-handed
        // mode shrinks and shifts it), so the pivot, scale and view.animate() are
        // left alone; only an alpha fade and a translationY slide run, through
        // separate animators, and the slide is skipped once Gboard has moved it.
        boolean canSlide = canSlideKeyboardEntrance(view.getScaleX(), view.getScaleY(),
                view.getTranslationX(), view.getTranslationY());
        if (Math.abs(view.getAlpha() - 1.0f) < 0.01f) {
            long fadeMs = canSlide
                    ? M3ExpressiveMotion.DURATION_EFFECTS_FAST_MS + 100L
                    : M3ExpressiveMotion.DURATION_EFFECTS_FAST_MS + 180L;
            ObjectAnimator alphaAnim =
                    ObjectAnimator.ofFloat(view, View.ALPHA, PANEL_ENTRANCE_ALPHA, 1.0f);
            alphaAnim.setDuration(fadeMs);
            alphaAnim.setInterpolator(M3ExpressiveMotion.effectsFast());
            alphaAnim.start();
        }
        if (!canSlide) {
            return;
        }
        ObjectAnimator slide = ObjectAnimator.ofFloat(
                view, View.TRANSLATION_Y, dp(view, PANEL_ENTRANCE_TRANSLATION_DP), 0f);
        slide.setDuration(M3ExpressiveMotion.DURATION_SLOW_SPATIAL_MS);
        slide.setInterpolator(M3ExpressiveMotion.spatialSlow());
        slide.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override
            public void onAnimationUpdate(ValueAnimator animation) {
                // Gboard started transforming the keyboard mid-slide: hand it back.
                if (Math.abs(view.getScaleX() - 1.0f) > TRANSFORM_EPSILON
                        || Math.abs(view.getScaleY() - 1.0f) > TRANSFORM_EPSILON
                        || Math.abs(view.getTranslationX()) > TRANSFORM_EPSILON) {
                    float ours = (Float) animation.getAnimatedValue();
                    animation.removeUpdateListener(this);
                    animation.cancel();
                    if (Math.abs(view.getTranslationY() - ours) < TRANSFORM_EPSILON) {
                        view.setTranslationY(0f);
                    }
                }
            }
        });
        slide.start();
    }

    /**
     * The entrance slide only runs on a keyboard view Gboard has not scaled or
     * shifted itself (for example in one-handed or floating mode).
     */
    static boolean canSlideKeyboardEntrance(
            float scaleX, float scaleY, float translationX, float translationY) {
        return Math.abs(scaleX - 1.0f) <= TRANSFORM_EPSILON
                && Math.abs(scaleY - 1.0f) <= TRANSFORM_EPSILON
                && Math.abs(translationX) <= TRANSFORM_EPSILON
                && Math.abs(translationY) <= TRANSFORM_EPSILON;
    }

    static float[] keyPressScale(int width, int height) {
        return M3ExpressiveMotion.KeyPressPreset.M3_SCALE.effectiveScale(width, height);
    }

    private static boolean isInsideToolbarHolder(View view, View toolbarHolder) {
        if (view == null || toolbarHolder == null) {
            return false;
        }
        if (view == toolbarHolder) {
            return true;
        }
        for (Object parent = view.getParent(); parent instanceof View;
                parent = ((View) parent).getParent()) {
            if (parent == toolbarHolder) {
                return true;
            }
        }
        return false;
    }

    // ---- Active toolbar icon spring pop --------------------------------------

    private static void animateActiveToolbarIcons(View toolbarHolder, View menuKey, View micKey) {
        if (!(toolbarHolder instanceof ViewGroup) || !toolbarHolder.isShown()) {
            return;
        }
        if (!M3ExpressiveMotion.shouldAnimate(toolbarHolder.getContext())) {
            return;
        }
        scanToolbarIcons((ViewGroup) toolbarHolder, menuKey, micKey, 0);
    }

    private static void scanToolbarIcons(ViewGroup group, View menuKey, View micKey, int depth) {
        if (depth > 4) {
            return;
        }
        for (int i = 0; i < group.getChildCount(); i++) {
            View child = group.getChildAt(i);
            if (child == menuKey || child == micKey || child.getVisibility() != View.VISIBLE) {
                continue;
            }
            if ("SoftKeyView".equals(child.getClass().getSimpleName())) {
                boolean active = child.isActivated() || child.isSelected();
                Boolean prev = toolbarActivatedStates.get(child);
                if (active && Boolean.FALSE.equals(prev)
                        && child.getWidth() > 0 && child.getHeight() > 0
                        && !M3ExpressiveKeyFeedback.isKeyAnimatingOrPressed(child)) {
                    child.setPivotX(child.getWidth() * 0.5f);
                    child.setPivotY(child.getHeight() * 0.5f);
                    child.animate().cancel();
                    child.setScaleX(TOOLBAR_ACTIVE_POP_START_SCALE);
                    child.setScaleY(TOOLBAR_ACTIVE_POP_START_SCALE);
                    child.animate()
                            .scaleX(1.0f)
                            .scaleY(1.0f)
                            .setDuration(M3ExpressiveMotion.DURATION_TOOLBAR_POP_MS)
                            .setInterpolator(M3ExpressiveMotion.toolbarPop())
                            .start();
                }
                toolbarActivatedStates.put(child, Boolean.valueOf(active));
            } else if (child instanceof ViewGroup) {
                scanToolbarIcons((ViewGroup) child, menuKey, micKey, depth + 1);
            }
        }
    }

    // ---- Emoji row top divider -----------------------------------------------

    /**
     * Gboard outlines the emoji row (fast access bar) with a 1dp stroke whose
     * side edges are pushed off screen, leaving a line above and below the row.
     * Shifting that background up by the stroke width clips the top line away
     * and keeps the one between the emoji row and the toolbar.
     */
    private static void hideTopDivider(View emojiRow) {
        if (emojiRow == null || !emojiRow.isAttachedToWindow()) {
            return;
        }
        Drawable background = emojiRow.getBackground();
        if (background == null || background instanceof TopEdgeClippedDrawable) {
            return;
        }
        emojiRow.setBackground(new TopEdgeClippedDrawable(background, dp(emojiRow, 2)));
    }

    /** Marker wrapper so the emoji row background is only shifted once. */
    static final class TopEdgeClippedDrawable extends InsetDrawable {
        TopEdgeClippedDrawable(Drawable drawable, int clippedTop) {
            super(drawable, 0, -clippedTop, 0, 0);
        }
    }

    // ---- Toolbar spacing -----------------------------------------------------

    /**
     * Adds a top margin to the toolbar row while it is the first visible row
     * and symmetric horizontal margins while hosting the expressive toolbar, so
     * buttons sit clear of the rounded corners and screen edges.
     */
    private static void spaceToolbar(View toolbarHolder, View menuKey, View micKey) {
        if (toolbarHolder == null || !toolbarHolder.isAttachedToWindow()
                || !(toolbarHolder.getLayoutParams() instanceof ViewGroup.MarginLayoutParams)
                || !(toolbarHolder.getParent() instanceof ViewGroup)) {
            return;
        }
        // The emoji / GIF / sticker headers live in the same holder; spacing them
        // exposes a lighter strip of the keyboard background above the header.
        boolean hostsSunburstToolbar = isShownInside(menuKey, toolbarHolder)
                || isShownInside(micKey, toolbarHolder);
        ViewGroup.MarginLayoutParams params =
                (ViewGroup.MarginLayoutParams) toolbarHolder.getLayoutParams();

        int[] baseMargins = originalToolbarHorizontalMargins.get(toolbarHolder);
        if (baseMargins == null) {
            baseMargins = new int[] {params.leftMargin, params.rightMargin};
            originalToolbarHorizontalMargins.put(toolbarHolder, baseMargins);
        }
        int sideSpacing = dp(toolbarHolder, toolbarSideSpacingDp(hostsSunburstToolbar));
        int wantedLeft = baseMargins[0] + sideSpacing;
        int wantedRight = baseMargins[1] + sideSpacing;
        int wantedTop = dp(toolbarHolder,
                toolbarTopSpacingDp(isFirstVisibleChild(toolbarHolder), hostsSunburstToolbar));

        boolean initialized = Boolean.TRUE.equals(toolbarMarginInitialized.get(toolbarHolder));
        if (!initialized) {
            toolbarMarginInitialized.put(toolbarHolder, Boolean.TRUE);
        }
        boolean topChanged = params.topMargin != wantedTop;
        boolean sidesChanged = params.leftMargin != wantedLeft || params.rightMargin != wantedRight;
        if (topChanged || sidesChanged) {
            int previousTopMargin = params.topMargin;
            params.topMargin = wantedTop;
            params.leftMargin = wantedLeft;
            params.rightMargin = wantedRight;
            toolbarHolder.setLayoutParams(params);
            if (topChanged && initialized && toolbarHolder.getHeight() > 0
                    && M3ExpressiveMotion.shouldAnimate(toolbarHolder.getContext())) {
                int delta = wantedTop - previousTopMargin;
                toolbarHolder.animate().cancel();
                toolbarHolder.setTranslationY(toolbarHolder.getTranslationY() - delta);
                toolbarHolder.animate()
                        .translationY(0f)
                        .setDuration(M3ExpressiveMotion.DURATION_SLOW_SPATIAL_MS)
                        .setInterpolator(M3ExpressiveMotion.spatialSlow())
                        .start();
            }
        }
    }

    static int toolbarTopSpacingDp(boolean firstVisibleRow, boolean hostsSunburstToolbar) {
        return firstVisibleRow && hostsSunburstToolbar ? TOOLBAR_TOP_SPACING_DP : 0;
    }

    static int toolbarSideSpacingDp(boolean hostsSunburstToolbar) {
        return hostsSunburstToolbar ? TOOLBAR_SIDE_SPACING_DP : 0;
    }

    private static void scaleToolbarIcons(View toolbarHolder, View menuKey, View micKey) {
        if (toolbarHolder == null || !toolbarHolder.isAttachedToWindow()) {
            return;
        }
        boolean hostsSunburstToolbar = isShownInside(menuKey, toolbarHolder)
                || isShownInside(micKey, toolbarHolder);
        if (!hostsSunburstToolbar) {
            return;
        }
        scaleSoftKeyIconsRecursively(toolbarHolder, menuKey, micKey);
    }

    private static void scaleSoftKeyIconsRecursively(View view, View menuKey, View micKey) {
        if (view == null || view.getVisibility() != View.VISIBLE) {
            return;
        }
        if (view.getClass().getName().endsWith(".SoftKeyView")) {
            boolean isSunburstKey = view == menuKey || view == micKey
                    || (menuKey != null && view.getId() != View.NO_ID && view.getId() == menuKey.getId())
                    || (micKey != null && view.getId() != View.NO_ID && view.getId() == micKey.getId());
            if (!isSunburstKey) {
                applyIconScaleInsideSoftKey(view, view, TOOLBAR_ACCESS_POINT_ICON_SCALE);
            }
            return;
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                scaleSoftKeyIconsRecursively(group.getChildAt(i), menuKey, micKey);
            }
        }
    }

    private static void applyIconScaleInsideSoftKey(View hostKey, View current, float targetScale) {
        if (current instanceof ImageView) {
            ImageView icon = (ImageView) current;
            if (icon.getDrawable() == null) {
                return;
            }
            int width = icon.getWidth();
            int height = icon.getHeight();
            int minSize = dp(icon, 12);
            if (width > 0 && height > 0
                    && (width < minSize || height < minSize
                            || Math.abs(width - height) > dp(icon, 8))) {
                return;
            }
            if (hostKey.isPressed()) {
                return;
            }
            if (Math.abs(icon.getScaleX() - targetScale) > 0.005f
                    || Math.abs(icon.getScaleY() - targetScale) > 0.005f) {
                icon.setScaleX(targetScale);
                icon.setScaleY(targetScale);
            }
            return;
        }
        if (current instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) current;
            for (int i = 0; i < group.getChildCount(); i++) {
                applyIconScaleInsideSoftKey(hostKey, group.getChildAt(i), targetScale);
            }
        }
    }
    private static boolean isShownInside(View view, View ancestor) {
        if (view == null || !view.isShown()) {
            return false;
        }
        for (Object parent = view.getParent(); parent instanceof View;
                parent = ((View) parent).getParent()) {
            if (parent == ancestor) {
                return true;
            }
        }
        return false;
    }

    private static boolean isFirstVisibleChild(View child) {
        ViewGroup parent = (ViewGroup) child.getParent();
        for (int i = 0; i < parent.getChildCount(); i++) {
            View sibling = parent.getChildAt(i);
            if (sibling == child) {
                return true;
            }
            if (sibling.getVisibility() == View.VISIBLE) {
                return false;
            }
        }
        return false;
    }

    private static View findViewByTag(View view, String tag) {
        if (tag.equals(view.getTag())) {
            return view;
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                View found = findViewByTag(group.getChildAt(i), tag);
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    // ---- Expressive toolbar buttons ------------------------------------------

    /**
     * Puts the animated M3 Expressive shape behind a toolbar key. Runs before
     * every frame because Gboard rebinds these keys (for example on ?123), so it
     * only touches what Gboard has reset; unchanged views are left alone to avoid
     * redraw loops.
     */
    private static void styleSunburst(View button, boolean isMicButton, boolean voiceToolbar) {
        if (button == null || !button.isAttachedToWindow()
                || button.getVisibility() != View.VISIBLE) {
            return;
        }
        Context context = button.getContext();
        int[] colors = sunburstColors(context);
        M3ExpressiveShapes.ToolbarShapePreset shapePreset =
                M3ExpressiveShapes.ToolbarShapePreset.fromId(
                        GboardExpressiveLookSettings.getToolbarShape(context));
        Drawable bg = button.getBackground();
        if (!(bg instanceof SunburstRipple)) {
            button.setBackground(new SunburstRipple(
                    colors[0], button, shapePreset, isMicButton, voiceToolbar));
        } else {
            ((SunburstRipple) bg).syncConfig(shapePreset, isMicButton);
        }
        if (button instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) button;
            for (int i = 0; i < group.getChildCount(); i++) {
                clearDecoration(group.getChildAt(i), colors[1], voiceToolbar);
            }
        }
    }

    /** Drops the key's own circle so only the expressive shape shows, and tints its icon. */
    private static void clearDecoration(View view, int iconColor, boolean voiceToolbar) {
        if (voiceToolbar && view.getTag() instanceof String
                && ((String) view.getTag()).startsWith(".icon.for-voice-")) {
            return;
        }
        if (view.getBackground() != null) {
            view.setBackground(null);
        }
        if (view instanceof ImageView) {
            ImageView icon = (ImageView) view;
            if (icon.getColorFilter() != null) {
                icon.clearColorFilter();
            }
            ColorStateList tint = icon.getImageTintList();
            if (tint == null || tint.isStateful() || tint.getDefaultColor() != iconColor) {
                icon.setImageTintList(ColorStateList.valueOf(iconColor));
            }
            return;
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                clearDecoration(group.getChildAt(i), iconColor, voiceToolbar);
            }
        }
    }

    private static View findShownViewByIdName(View view, String idName) {
        if (view.getVisibility() != View.VISIBLE) {
            return null;
        }
        int id = view.getId();
        if (id != View.NO_ID && (id >>> 24) != 0x01) {
            try {
                if (idName.equals(view.getResources().getResourceEntryName(id))) {
                    return view;
                }
            } catch (Resources.NotFoundException ignored) {
                // Generated ids have no entry name.
            }
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = group.getChildCount() - 1; i >= 0; i--) {
                View found = findShownViewByIdName(group.getChildAt(i), idName);
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    private static View findViewByIdName(View view, String idName) {
        int id = view.getId();
        if (id != View.NO_ID && (id >>> 24) != 0x01) {
            try {
                if (idName.equals(view.getResources().getResourceEntryName(id))) {
                    return view;
                }
            } catch (Resources.NotFoundException ignored) {
                // Generated ids have no entry name.
            }
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                View found = findViewByIdName(group.getChildAt(i), idName);
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    private static int[] sunburstColors(Context context) {
        if (Build.VERSION.SDK_INT >= 31) {
            try {
                Resources resources = context.getResources();
                return new int[] {
                        resources.getColor(android.R.color.system_accent1_200, null),
                        resources.getColor(android.R.color.system_accent1_900, null),
                };
            } catch (Throwable ignored) {
                // Fall through to the fixed lavender pair.
            }
        }
        return new int[] {FALLBACK_SUNBURST_FILL, FALLBACK_SUNBURST_ICON};
    }

    /**
     * Expressive shape fill with a ripple confined to the same shape. There is no
     * separate mask layer: the ripple is clipped to the animated fill itself,
     * so it squishes and morphs with the shape instead of showing a full-size
     * silhouette behind it.
     */
    static final class SunburstRipple extends RippleDrawable {
        private final SunburstDrawable content;

        SunburstRipple(int fillColor, View hostView) {
            this(fillColor, hostView, M3ExpressiveShapes.ToolbarShapePreset.COOKIE_12, false, false);
        }

        SunburstRipple(int fillColor, View hostView,
                M3ExpressiveShapes.ToolbarShapePreset shapePreset, boolean isMicButton) {
            this(fillColor, hostView, shapePreset, isMicButton, false);
        }

        SunburstRipple(int fillColor, View hostView,
                M3ExpressiveShapes.ToolbarShapePreset shapePreset, boolean isMicButton,
                boolean voiceToolbar) {
            this(new SunburstDrawable(fillColor, hostView, shapePreset, isMicButton, voiceToolbar));
        }

        private SunburstRipple(SunburstDrawable drawable) {
            super(ColorStateList.valueOf(RIPPLE_COLOR), drawable, null);
            this.content = drawable;
        }

        void syncConfig(M3ExpressiveShapes.ToolbarShapePreset shapePreset, boolean isMicButton) {
            content.syncConfig(shapePreset, isMicButton);
        }
    }

    static float sunburstDiameter(int shortSide, float density, boolean voiceToolbar) {
        float diameter = shortSide * SUNBURST_SCALE;
        if (voiceToolbar) {
            return diameter;
        }
        // A bigger touch target on a wide or tall layout shouldn't grow the visible button.
        return Math.min(diameter, STOCK_HEADER_CIRCLE_DP * density) * HEADER_SUNBURST_ENLARGEMENT;
    }

    /** Wave depth the shape settles at: sunburst at rest, circle while active. */
    static float sunburstTargetDepth(boolean pressed, boolean activated) {
        return shapeTargetDepth(M3ExpressiveShapes.ToolbarShapePreset.COOKIE_12,
                pressed, activated, false);
    }

    static float shapeTargetDepth(M3ExpressiveShapes.ToolbarShapePreset preset,
            boolean pressed, boolean activated, boolean voiceRotating) {
        M3ExpressiveShapes.ToolbarShapePreset resolved = preset != null
                ? preset : M3ExpressiveShapes.ToolbarShapePreset.COOKIE_12;
        if (activated) {
            return voiceRotating ? resolved.voiceListeningDepth() : SUNBURST_ACTIVE_DEPTH;
        }
        return pressed ? resolved.pressedDepth() : resolved.restingDepth;
    }

    static float sunburstTargetScale(boolean pressed, boolean activated) {
        if (!pressed) {
            return 1.0f;
        }
        return activated ? SUNBURST_ACTIVE_PRESSED_SCALE : SUNBURST_PRESSED_SCALE;
    }

    /**
     * Filled M3 Expressive shape centred in the drawable bounds. Pressing squishes
     * it and softens the waves; while active, the menu button morphs into a full
     * circle and the mic button gently rotates (when voice rotation is enabled),
     * then springs back to tooth-aligned rest when finished.
     */
    static final class SunburstDrawable extends Drawable {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path path = new Path();
        private final WeakReference<View> hostRef;
        private final boolean voiceToolbar;
        private final float density;

        private M3ExpressiveShapes.ToolbarShapePreset shapePreset;
        private boolean isMicButton;
        private boolean pressed;
        private boolean activated;
        private float currentScale = 1.0f;
        private float currentDepth;
        private float currentRotationDeg;
        private float breathOffset;
        private float lastBuiltDepth = -1f;
        private M3ExpressiveShapes.ToolbarShapePreset lastBuiltPreset;
        private ValueAnimator activeAnimator;
        private ValueAnimator voiceRotationAnimator;

        SunburstDrawable(int color, View hostView) {
            this(color, hostView, M3ExpressiveShapes.ToolbarShapePreset.COOKIE_12, false, false);
        }

        SunburstDrawable(int color, View hostView,
                M3ExpressiveShapes.ToolbarShapePreset shapePreset, boolean isMicButton) {
            this(color, hostView, shapePreset, isMicButton, false);
        }

        SunburstDrawable(int color, View hostView,
                M3ExpressiveShapes.ToolbarShapePreset shapePreset, boolean isMicButton,
                boolean voiceToolbar) {
            paint.setColor(color);
            this.hostRef = new WeakReference<View>(hostView);
            this.voiceToolbar = voiceToolbar;
            this.density = hostView != null
                    ? hostView.getResources().getDisplayMetrics().density : 1f;
            this.shapePreset = shapePreset != null
                    ? shapePreset : M3ExpressiveShapes.ToolbarShapePreset.COOKIE_12;
            this.isMicButton = isMicButton;
            this.currentDepth = this.shapePreset.restingDepth;
            if (hostView != null) {
                hostView.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
                    @Override
                    public void onViewAttachedToWindow(View v) {
                    }

                    @Override
                    public void onViewDetachedFromWindow(View v) {
                        stopVoiceRotation();
                    }
                });
            }
        }

        void syncConfig(M3ExpressiveShapes.ToolbarShapePreset newPreset, boolean mic) {
            M3ExpressiveShapes.ToolbarShapePreset resolved = newPreset != null
                    ? newPreset : M3ExpressiveShapes.ToolbarShapePreset.COOKIE_12;
            if (resolved == shapePreset && mic == isMicButton) {
                return;
            }
            shapePreset = resolved;
            isMicButton = mic;
            boolean rotating = shouldVoiceRotate();
            if (!rotating) {
                stopVoiceRotation();
            }
            currentDepth = shapeTargetDepth(shapePreset, pressed, activated, rotating);
            lastBuiltPreset = null;
            rebuildPathForCurrentBounds();
            invalidateSelf();
        }

        private boolean shouldVoiceRotate() {
            if (!isMicButton || !activated) {
                return false;
            }
            View host = hostRef.get();
            Context context = host != null ? host.getContext() : null;
            return GboardExpressiveLookSettings.isVoiceRotationEnabled(context)
                    && M3ExpressiveMotion.shouldAnimate(context);
        }

        @Override
        public boolean setVisible(boolean visible, boolean restart) {
            boolean changed = super.setVisible(visible, restart);
            if (!visible) {
                stopVoiceRotation();
            } else if (shouldVoiceRotate() && voiceRotationAnimator == null) {
                startVoiceRotation();
            }
            return changed;
        }

        @Override
        public boolean isStateful() {
            return true;
        }

        @Override
        protected boolean onStateChange(int[] stateSet) {
            boolean nowPressed = hasState(stateSet, android.R.attr.state_pressed);
            boolean nowActivated = hasState(stateSet, android.R.attr.state_activated);
            if (nowPressed == pressed && nowActivated == activated) {
                return super.onStateChange(stateSet);
            }
            boolean pressChanged = nowPressed != pressed;
            boolean wasActivated = activated;
            pressed = nowPressed;
            activated = nowActivated;
            animateStateTransition(pressChanged, wasActivated);
            return true;
        }

        private void animateStateTransition(boolean pressChanged, boolean wasActivated) {
            View host = hostRef.get();
            Context context = host != null ? host.getContext() : null;
            boolean morphing = activated != wasActivated;
            boolean voiceRotate = shouldVoiceRotate();
            boolean endingVoiceRotate = !activated && wasActivated && voiceRotationAnimator != null;

            if (!voiceRotate) {
                stopVoiceRotation();
            }

            float startScale = currentScale;
            float startDepth = currentDepth;
            float startRotation = currentRotationDeg;
            float targetScale = sunburstTargetScale(pressed, activated);
            float targetDepth = shapeTargetDepth(shapePreset, pressed, activated, voiceRotate);
            float step = shapePreset.stepDegrees();
            float targetRotation;
            if (pressed && pressChanged) {
                targetRotation = startRotation + (step * 0.4f);
            } else if (voiceRotate) {
                targetRotation = startRotation;
            } else if (activated) {
                // A circle looks the same at any angle; hold still.
                targetRotation = startRotation;
            } else if (endingVoiceRotate) {
                // Shortest spring path back to a tooth after voice listening ends.
                targetRotation = M3ExpressiveShapes.nearestAlignedRotation(shapePreset, startRotation);
            } else {
                // Release, or unfurling from a circle: settle on the next tooth.
                targetRotation = M3ExpressiveShapes.nextAlignedRotation(shapePreset, startRotation);
            }

            if (activeAnimator != null) {
                activeAnimator.cancel();
                activeAnimator = null;
            }
            if (pressChanged) {
                animateHostIcons(host, pressed);
            }
            if (host == null || !M3ExpressiveMotion.shouldAnimate(context)) {
                currentScale = targetScale;
                currentDepth = targetDepth;
                currentRotationDeg = targetRotation % 360f;
                breathOffset = 0f;
                rebuildPathForCurrentBounds();
                invalidateSelf();
                return;
            }
            ValueAnimator animator = ValueAnimator.ofFloat(0f, 1f);
            if (pressed && pressChanged && !morphing) {
                animator.setDuration(M3ExpressiveMotion.DURATION_SUNBURST_PRESS_MS);
                animator.setInterpolator(M3ExpressiveMotion.pressIn());
            } else if (endingVoiceRotate) {
                animator.setDuration(M3ExpressiveMotion.DURATION_VOICE_SETTLE_MS);
                animator.setInterpolator(M3ExpressiveMotion.voiceSettle());
            } else if (morphing) {
                animator.setDuration(M3ExpressiveMotion.DURATION_DEFAULT_SPATIAL_MS);
                animator.setInterpolator(M3ExpressiveMotion.spatialDefault());
            } else {
                animator.setDuration(M3ExpressiveMotion.DURATION_FAST_SPATIAL_MS);
                animator.setInterpolator(M3ExpressiveMotion.spatialFast());
            }
            animator.addUpdateListener(animation -> {
                float f = (Float) animation.getAnimatedValue();
                currentScale = startScale + (targetScale - startScale) * f;
                // Spring overshoot past a circle would invert the waves; clamp at flat.
                currentDepth = Math.max(0f, startDepth + (targetDepth - startDepth) * f);
                if (!voiceRotate || voiceRotationAnimator == null) {
                    currentRotationDeg = startRotation + (targetRotation - startRotation) * f;
                }
                rebuildPathForCurrentBounds();
                invalidateSelf();
            });
            if (voiceRotate) {
                animator.addListener(new AnimatorListenerAdapter() {
                    @Override
                    public void onAnimationEnd(Animator animation) {
                        if (shouldVoiceRotate() && voiceRotationAnimator == null) {
                            startVoiceRotation();
                        }
                    }
                });
            }
            activeAnimator = animator;
            animator.start();
        }

        private void startVoiceRotation() {
            stopVoiceRotation();
            View host = hostRef.get();
            if (host == null || !host.isAttachedToWindow()) {
                return;
            }
            final float baseRotation = currentRotationDeg % 360f;
            ValueAnimator loop = ValueAnimator.ofFloat(0f, 360f);
            loop.setDuration(M3ExpressiveMotion.VOICE_ROTATION_PERIOD_MS);
            loop.setInterpolator(new LinearInterpolator());
            loop.setRepeatCount(ValueAnimator.INFINITE);
            loop.setRepeatMode(ValueAnimator.RESTART);
            loop.addUpdateListener(animation -> {
                View currentHost = hostRef.get();
                if (currentHost == null || !currentHost.isAttachedToWindow() || !activated) {
                    stopVoiceRotation();
                    return;
                }
                float delta = (Float) animation.getAnimatedValue();
                currentRotationDeg = (baseRotation + delta) % 360f;
                // Gentle breathing scale (2 cycles per rotation) while listening.
                double phase = Math.toRadians(delta * 2.0d);
                breathOffset = (float) (VOICE_BREATH_AMPLITUDE * (0.5d + 0.5d * Math.sin(phase)));
                invalidateSelf();
            });
            voiceRotationAnimator = loop;
            loop.start();
        }

        private void stopVoiceRotation() {
            if (voiceRotationAnimator != null) {
                ValueAnimator running = voiceRotationAnimator;
                voiceRotationAnimator = null;
                running.cancel();
            }
            breathOffset = 0f;
        }

        private static void animateHostIcons(View host, boolean toPressed) {
            if (host == null || !host.isAttachedToWindow()) {
                return;
            }
            float target = toPressed ? 0.90f : 1.0f;
            if (host instanceof ViewGroup) {
                ViewGroup group = (ViewGroup) host;
                for (int i = 0; i < group.getChildCount(); i++) {
                    View child = group.getChildAt(i);
                    animateIconView(child, target, toPressed);
                }
            }
        }

        private static void animateIconView(View view, float targetScale, boolean toPressed) {
            if (view instanceof ImageView) {
                view.animate().cancel();
                if (!M3ExpressiveMotion.shouldAnimate(view.getContext())) {
                    view.setScaleX(targetScale);
                    view.setScaleY(targetScale);
                    return;
                }
                view.animate()
                        .scaleX(targetScale)
                        .scaleY(targetScale)
                        .setDuration(toPressed
                                ? M3ExpressiveMotion.DURATION_SUNBURST_PRESS_MS
                                : M3ExpressiveMotion.DURATION_FAST_SPATIAL_MS)
                        .setInterpolator(toPressed
                                ? M3ExpressiveMotion.pressIn()
                                : M3ExpressiveMotion.spatialFast())
                        .start();
            } else if (view instanceof ViewGroup) {
                ViewGroup group = (ViewGroup) view;
                for (int i = 0; i < group.getChildCount(); i++) {
                    animateIconView(group.getChildAt(i), targetScale, toPressed);
                }
            }
        }

        @Override
        protected void onBoundsChange(Rect bounds) {
            lastBuiltDepth = -1f;
            lastBuiltPreset = null;
            rebuildPathForCurrentBounds();
        }

        private void rebuildPathForCurrentBounds() {
            Rect bounds = getBounds();
            if (bounds.isEmpty()) {
                return;
            }
            if (shapePreset == lastBuiltPreset
                    && Math.abs(currentDepth - lastBuiltDepth) < 0.0002f) {
                return;
            }
            lastBuiltDepth = currentDepth;
            lastBuiltPreset = shapePreset;
            M3ExpressiveShapes.buildPath(path, shapePreset,
                    bounds.exactCenterX(), bounds.exactCenterY(),
                    sunburstDiameter(Math.min(bounds.width(), bounds.height()), density, voiceToolbar) / 2f,
                    currentDepth);
        }

        @Override
        public void draw(Canvas canvas) {
            Rect bounds = getBounds();
            if (bounds.isEmpty()) {
                return;
            }
            float drawScale = currentScale + breathOffset;
            if (drawScale == 1.0f && currentRotationDeg == 0f) {
                canvas.drawPath(path, paint);
                return;
            }
            float cx = bounds.exactCenterX();
            float cy = bounds.exactCenterY();
            canvas.save();
            if (currentRotationDeg != 0f) {
                canvas.rotate(currentRotationDeg, cx, cy);
            }
            if (drawScale != 1.0f) {
                canvas.scale(drawScale, drawScale, cx, cy);
            }
            canvas.drawPath(path, paint);
            canvas.restore();
        }

        @Override
        public void setAlpha(int alpha) {
            paint.setAlpha(alpha);
            invalidateSelf();
        }

        @Override
        public void setColorFilter(ColorFilter colorFilter) {
            paint.setColorFilter(colorFilter);
            invalidateSelf();
        }

        @Override
        public int getOpacity() {
            return PixelFormat.TRANSLUCENT;
        }
    }

    static float nextAlignedRotation(float currentDeg) {
        return M3ExpressiveShapes.nextAlignedRotation(
                M3ExpressiveShapes.ToolbarShapePreset.COOKIE_12, currentDeg);
    }

    private static boolean hasState(int[] stateSet, int wanted) {
        if (stateSet == null) {
            return false;
        }
        for (int state : stateSet) {
            if (state == wanted) {
                return true;
            }
        }
        return false;
    }

    static void buildSunburstPath(Path path, float centerX, float centerY, float radius) {
        buildSunburstPath(path, centerX, centerY, radius, SUNBURST_DEPTH);
    }

    static void buildSunburstPath(Path path, float centerX, float centerY, float radius, float depth) {
        M3ExpressiveShapes.buildPath(path, M3ExpressiveShapes.ToolbarShapePreset.COOKIE_12,
                centerX, centerY, radius, depth);
    }

    /** Outer radius at angle {@code theta}: peaks touch {@code radius}, valleys dip by 2 x depth. */
    static float sunburstRadius(float radius, double theta) {
        return sunburstRadius(radius, theta, SUNBURST_DEPTH);
    }

    static float sunburstRadius(float radius, double theta, float depth) {
        return M3ExpressiveShapes.radiusAt(
                M3ExpressiveShapes.ToolbarShapePreset.COOKIE_12, radius, theta, depth);
    }

    private static int dp(View view, int value) {
        return Math.round(value * view.getResources().getDisplayMetrics().density);
    }
}
