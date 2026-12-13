/**
 * PixelBoard - Gboard Enhancement Mod
 *
 * Maintained and customized by Akshay Kadam (@Akshayykadam)
 * Repository: https://github.com/Akshayykadam/PixelBoard
 * Licensed under the GNU General Public License v3.0 (GPLv3)
 */
package com.akshaykadam.pixelboard.extension.keyboard;

import android.animation.ObjectAnimator;
import android.animation.TimeInterpolator;
import android.content.Context;
import android.content.res.ColorStateList;
import android.content.res.Resources;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.DrawableContainer;
import android.graphics.drawable.DrawableWrapper;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.os.Build;
import android.util.Log;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.widget.ImageView;
import android.widget.TextView;

import com.akshaykadam.pixelboard.extension.settings.GboardExpressiveLookSettings;

import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * Material 3 Expressive key-preview popup motion and optional single-character
 * expressive bubble shape for Gboard's {@code BasicPopupView}, adapted from
 * Expressive Keyboard's {@code PopupBubbles}.
 *
 * <p>Recycled {@code BasicPopupView} instances are also reused by Gboard for
 * multi-variant long-press accent strips. Whenever a popup shows more than one
 * visible item (or is wide), any expressive shape is cleanly removed and the
 * original stock background is restored.</p>
 */
public final class M3ExpressivePopupMotion {
    private static final String TAG = "GboardPatches";

    private static final float POP_START_SCALE_X = 0.78f;
    private static final float POP_START_SCALE_Y = 0.74f;
    private static final int POP_START_TRANSLATION_DP = 6;
    private static final float POP_START_ALPHA = 0.65f;

    private static final float ZOOM_START_SCALE = 0.22f;
    private static final int SLIDE_START_TRANSLATION_DP = 14;
    private static final float SINGLE_POPUP_MAX_ASPECT = 1.45f;
    private static final float SHAPE_RADIUS_SCALE = 0.92f;
    private static final int FALLBACK_POPUP_FILL = 0xFFD7C4FF;

    private static final TimeInterpolator ZOOM_SPRING =
            M3ExpressiveMotion.springInterpolator(0.60f, 1300f);
    private static final long DURATION_ZOOM_MS =
            M3ExpressiveMotion.springDurationMs(0.60f, 1300f);
    private static final TimeInterpolator SLIDE_SPRING =
            M3ExpressiveMotion.springInterpolator(1.0f, 1600f);
    private static final long DURATION_SLIDE_MS =
            M3ExpressiveMotion.springDurationMs(1.0f, 1600f);

    public enum PopupAnimPreset {
        POP("pop", "Pop Spring"),
        ZOOM("zoom", "Zoom"),
        SLIDE("slide", "Slide Up"),
        FADE("fade", "Fade"),
        NONE("none", "Off");

        public final String id;
        public final String label;

        PopupAnimPreset(String id, String label) {
            this.id = id;
            this.label = label;
        }

        public static PopupAnimPreset fromId(String id) {
            if (id != null) {
                for (PopupAnimPreset preset : values()) {
                    if (preset.id.equals(id)) {
                        return preset;
                    }
                }
            }
            return POP;
        }

        public static String[] allIds() {
            PopupAnimPreset[] presets = values();
            String[] ids = new String[presets.length];
            for (int i = 0; i < presets.length; i++) {
                ids[i] = presets[i].id;
            }
            return ids;
        }

        public static String[] allLabels() {
            PopupAnimPreset[] presets = values();
            String[] labels = new String[presets.length];
            for (int i = 0; i < presets.length; i++) {
                labels[i] = presets[i].label;
            }
            return labels;
        }
    }

    private static final Map<View, Boolean> pendingPopupAnimations =
            Collections.synchronizedMap(new WeakHashMap<View, Boolean>());
    private static final Map<View, Drawable> originalBackgrounds =
            Collections.synchronizedMap(new WeakHashMap<View, Drawable>());
    private static final Map<View, View> styledHostByPopup =
            Collections.synchronizedMap(new WeakHashMap<View, View>());

    private M3ExpressivePopupMotion() {
    }

    static void onPopupView(View popup) {
        try {
            if (popup == null) {
                return;
            }
            Context context = popup.getContext();
            if (!GboardExpressiveLookSettings.isEnabled(context)) {
                restoreOriginalShape(popup);
                return;
            }
            if (Boolean.TRUE.equals(pendingPopupAnimations.get(popup))) {
                return;
            }
            pendingPopupAnimations.put(popup, Boolean.TRUE);
            ViewTreeObserver observer = popup.getViewTreeObserver();
            if (!observer.isAlive()) {
                pendingPopupAnimations.remove(popup);
                return;
            }
            observer.addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener() {
                @Override
                public boolean onPreDraw() {
                    try {
                        ViewTreeObserver currentObserver = popup.getViewTreeObserver();
                        if (currentObserver.isAlive()) {
                            currentObserver.removeOnPreDrawListener(this);
                        }
                        pendingPopupAnimations.remove(popup);
                        applyPopupStyleAndMotion(popup);
                    } catch (Throwable throwable) {
                        Log.w(TAG, "[expressive] popup animation failed", throwable);
                    }
                    return true;
                }
            });
        } catch (Throwable throwable) {
            Log.w(TAG, "[expressive] failed to schedule popup animation", throwable);
        }
    }

    private static void applyPopupStyleAndMotion(View popup) {
        if (!popup.isAttachedToWindow() || popup.getVisibility() != View.VISIBLE
                || popup.getWidth() == 0 || popup.getHeight() == 0) {
            return;
        }
        Context context = popup.getContext();
        applyExpressivePopupShape(popup, context);

        if (!M3ExpressiveMotion.shouldAnimate(context)) {
            return;
        }
        PopupAnimPreset preset = PopupAnimPreset.fromId(
                GboardExpressiveLookSettings.getPopupAnimStyle(context));
        if (preset == PopupAnimPreset.NONE) {
            return;
        }
        // Leave stock scale animators (if present on a layout) undisturbed.
        if (Math.abs(popup.getScaleX() - 1.0f) > 0.01f
                || Math.abs(popup.getScaleY() - 1.0f) > 0.01f) {
            return;
        }

        popup.animate().cancel();
        float density = popup.getResources().getDisplayMetrics().density;
        switch (preset) {
            case ZOOM: {
                popup.setPivotX(popup.getWidth() * 0.5f);
                popup.setPivotY(popup.getHeight());
                popup.setScaleX(ZOOM_START_SCALE);
                popup.setScaleY(ZOOM_START_SCALE);
                popup.setTranslationY(0f);
                popup.setAlpha(0f);
                popup.animate()
                        .scaleX(1.0f)
                        .scaleY(1.0f)
                        .setDuration(DURATION_ZOOM_MS)
                        .setInterpolator(ZOOM_SPRING)
                        .start();
                startAlphaFade(popup, 0f, M3ExpressiveMotion.DURATION_EFFECTS_FAST_MS,
                        M3ExpressiveMotion.effectsFast());
                break;
            }
            case SLIDE: {
                popup.setScaleX(1.0f);
                popup.setScaleY(1.0f);
                popup.setTranslationY(SLIDE_START_TRANSLATION_DP * density);
                popup.setAlpha(0f);
                popup.animate()
                        .translationY(0f)
                        .setDuration(DURATION_SLIDE_MS)
                        .setInterpolator(SLIDE_SPRING)
                        .start();
                startAlphaFade(popup, 0f, DURATION_SLIDE_MS, SLIDE_SPRING);
                break;
            }
            case FADE: {
                popup.setScaleX(1.0f);
                popup.setScaleY(1.0f);
                popup.setTranslationY(0f);
                popup.setAlpha(0f);
                startAlphaFade(popup, 0f, DURATION_SLIDE_MS, SLIDE_SPRING);
                break;
            }
            case POP:
            default: {
                popup.setPivotX(popup.getWidth() * 0.5f);
                popup.setPivotY(popup.getHeight());
                popup.setScaleX(POP_START_SCALE_X);
                popup.setScaleY(POP_START_SCALE_Y);
                popup.setTranslationY(POP_START_TRANSLATION_DP * density);
                popup.setAlpha(POP_START_ALPHA);
                popup.animate()
                        .scaleX(1.0f)
                        .scaleY(1.0f)
                        .translationY(0f)
                        .setDuration(M3ExpressiveMotion.DURATION_FAST_SPATIAL_MS)
                        .setInterpolator(M3ExpressiveMotion.spatialFast())
                        .start();
                startAlphaFade(popup, POP_START_ALPHA,
                        M3ExpressiveMotion.DURATION_EFFECTS_FAST_MS,
                        M3ExpressiveMotion.effectsFast());
                break;
            }
        }
    }

    private static void startAlphaFade(View view, float startAlpha, long durationMs,
            TimeInterpolator interpolator) {
        ObjectAnimator alphaAnim = ObjectAnimator.ofFloat(view, View.ALPHA, startAlpha, 1.0f);
        alphaAnim.setDuration(durationMs);
        alphaAnim.setInterpolator(interpolator);
        alphaAnim.start();
    }

    // ---- Expressive single-character popup shape -----------------------------

    static boolean isSingleItemPopupDimensions(int visibleContentCount, int width, int height) {
        return visibleContentCount == 1
                && width > 0
                && height > 0
                && width <= height * SINGLE_POPUP_MAX_ASPECT;
    }

    private static void applyExpressivePopupShape(View popup, Context context) {
        if (!GboardExpressiveLookSettings.isPopupShapeEnabled(context)) {
            restoreOriginalShape(popup);
            return;
        }
        int contentCount = countVisibleContentItems(popup, 0);
        if (!isSingleItemPopupDimensions(contentCount, popup.getWidth(), popup.getHeight())) {
            restoreOriginalShape(popup);
            return;
        }
        View host = findBackgroundHost(popup, popup.getWidth(), popup.getHeight(), 0);
        if (host == null) {
            return;
        }
        Drawable currentBg = host.getBackground();
        M3ExpressiveShapes.ToolbarShapePreset shapePreset =
                M3ExpressiveShapes.ToolbarShapePreset.fromId(
                        GboardExpressiveLookSettings.getToolbarShape(context));

        if (currentBg instanceof ExpressivePopupDrawable) {
            ((ExpressivePopupDrawable) currentBg).setShapePreset(shapePreset);
            styledHostByPopup.put(popup, host);
            return;
        }
        if (currentBg == null) {
            return;
        }

        // Capture stock background before replacing so recycled multi-variant popups restore cleanly.
        originalBackgrounds.put(host, currentBg);
        styledHostByPopup.put(popup, host);

        int fillColor = extractFillColor(currentBg, context);
        host.setBackground(new ExpressivePopupDrawable(fillColor, shapePreset));
    }

    private static void restoreOriginalShape(View popup) {
        View host = styledHostByPopup.remove(popup);
        if (host == null) {
            host = popup;
        }
        Drawable original = originalBackgrounds.remove(host);
        if (original != null && host.getBackground() instanceof ExpressivePopupDrawable) {
            host.setBackground(original);
        }
    }

    private static int countVisibleContentItems(View view, int depth) {
        if (view == null || view.getVisibility() != View.VISIBLE || depth > 5) {
            return 0;
        }
        if (view instanceof TextView) {
            CharSequence text = ((TextView) view).getText();
            return (text != null && text.length() > 0) ? 1 : 0;
        }
        if (view instanceof ImageView) {
            return ((ImageView) view).getDrawable() != null ? 1 : 0;
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            int total = 0;
            for (int i = 0; i < group.getChildCount(); i++) {
                total += countVisibleContentItems(group.getChildAt(i), depth + 1);
                if (total > 1) {
                    return total;
                }
            }
            return total;
        }
        return 0;
    }

    private static View findBackgroundHost(View view, int popupW, int popupH, int depth) {
        if (view == null || view.getVisibility() != View.VISIBLE || depth > 3) {
            return null;
        }
        if (view.getBackground() != null
                && (depth == 0 || (view.getWidth() >= popupW * 0.55f
                && view.getHeight() >= popupH * 0.55f))) {
            return view;
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                View found = findBackgroundHost(group.getChildAt(i), popupW, popupH, depth + 1);
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    private static int extractFillColor(Drawable drawable, Context context) {
        Integer extracted = findSolidColor(drawable, 0);
        if (extracted != null) {
            return extracted.intValue();
        }
        if (Build.VERSION.SDK_INT >= 31 && context != null) {
            try {
                Resources res = context.getResources();
                return res.getColor(android.R.color.system_accent1_200, null);
            } catch (Throwable ignored) {
                // Fall back below.
            }
        }
        return FALLBACK_POPUP_FILL;
    }

    private static Integer findSolidColor(Drawable drawable, int depth) {
        if (drawable == null || depth > 4) {
            return null;
        }
        if (drawable instanceof ColorDrawable) {
            int c = ((ColorDrawable) drawable).getColor();
            return (c >>> 24) >= 0x80 ? Integer.valueOf(c) : null;
        }
        if (Build.VERSION.SDK_INT >= 24 && drawable instanceof GradientDrawable) {
            ColorStateList csl = ((GradientDrawable) drawable).getColor();
            if (csl != null) {
                int c = csl.getDefaultColor();
                if ((c >>> 24) >= 0x80) {
                    return Integer.valueOf(c);
                }
            }
        }
        if (drawable instanceof LayerDrawable) {
            LayerDrawable layers = (LayerDrawable) drawable;
            for (int i = layers.getNumberOfLayers() - 1; i >= 0; i--) {
                Integer c = findSolidColor(layers.getDrawable(i), depth + 1);
                if (c != null) {
                    return c;
                }
            }
        }
        if (Build.VERSION.SDK_INT >= 23 && drawable instanceof DrawableWrapper) {
            return findSolidColor(((DrawableWrapper) drawable).getDrawable(), depth + 1);
        }
        if (drawable instanceof DrawableContainer) {
            Drawable current = drawable.getCurrent();
            if (current != null && current != drawable) {
                return findSolidColor(current, depth + 1);
            }
        }
        return null;
    }

    /**
     * Filled M3 Expressive shape centered in the popup bubble bounds, matching
     * the keyboard's active theme fill color and subtle shadow lift.
     */
    static final class ExpressivePopupDrawable extends Drawable {
        private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint shadowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path path = new Path();
        private M3ExpressiveShapes.ToolbarShapePreset shapePreset;
        private M3ExpressiveShapes.ToolbarShapePreset lastBuiltPreset;
        private int lastWidth = -1;
        private int lastHeight = -1;

        ExpressivePopupDrawable(int fillColor, M3ExpressiveShapes.ToolbarShapePreset preset) {
            fillPaint.setStyle(Paint.Style.FILL);
            fillPaint.setColor(fillColor);
            shadowPaint.setStyle(Paint.Style.FILL);
            shadowPaint.setColor(0x24000000);
            this.shapePreset = preset != null
                    ? preset : M3ExpressiveShapes.ToolbarShapePreset.COOKIE_12;
        }

        void setShapePreset(M3ExpressiveShapes.ToolbarShapePreset preset) {
            M3ExpressiveShapes.ToolbarShapePreset resolved = preset != null
                    ? preset : M3ExpressiveShapes.ToolbarShapePreset.COOKIE_12;
            if (resolved != shapePreset) {
                shapePreset = resolved;
                rebuildPathIfNeeded();
                invalidateSelf();
            }
        }

        @Override
        protected void onBoundsChange(Rect bounds) {
            rebuildPathIfNeeded();
        }

        private void rebuildPathIfNeeded() {
            Rect bounds = getBounds();
            if (bounds.isEmpty()) {
                return;
            }
            if (shapePreset == lastBuiltPreset
                    && bounds.width() == lastWidth
                    && bounds.height() == lastHeight) {
                return;
            }
            lastBuiltPreset = shapePreset;
            lastWidth = bounds.width();
            lastHeight = bounds.height();
            float radius = Math.min(bounds.width(), bounds.height()) * 0.5f * SHAPE_RADIUS_SCALE;
            M3ExpressiveShapes.buildPath(path, shapePreset,
                    bounds.exactCenterX(), bounds.exactCenterY(),
                    radius, shapePreset.restingDepth);
        }

        @Override
        public void draw(Canvas canvas) {
            Rect bounds = getBounds();
            if (bounds.isEmpty()) {
                return;
            }
            rebuildPathIfNeeded();
            canvas.save();
            canvas.translate(0f, Math.max(1f, bounds.height() * 0.025f));
            canvas.drawPath(path, shadowPaint);
            canvas.restore();
            canvas.drawPath(path, fillPaint);
        }

        @Override
        public void setAlpha(int alpha) {
            fillPaint.setAlpha(alpha);
            invalidateSelf();
        }

        @Override
        public void setColorFilter(ColorFilter colorFilter) {
            fillPaint.setColorFilter(colorFilter);
            invalidateSelf();
        }

        @Override
        public int getOpacity() {
            return PixelFormat.TRANSLUCENT;
        }
    }
}
