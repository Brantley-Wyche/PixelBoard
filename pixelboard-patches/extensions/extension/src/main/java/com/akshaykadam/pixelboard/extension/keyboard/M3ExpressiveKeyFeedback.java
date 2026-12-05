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
import android.animation.ValueAnimator;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.DrawableContainer;
import android.graphics.drawable.DrawableWrapper;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.os.Build;
import android.util.Log;
import android.view.View;
import android.view.ViewGroup;

import com.akshaykadam.pixelboard.extension.settings.GboardExpressiveLookSettings;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * Tactile Material 3 Expressive key-press physics and corner-radius shape
 * morphing for Gboard {@code SoftKeyView}s (including letter keys, pill action
 * keys, and suggestion chips).
 *
 * <p>Adapts three Expressive Keyboard practices to Gboard's View hierarchy:
 * <ul>
 *   <li>Instant first-frame press snap followed by a crisp critically-damped
 *       settle, so rapid typing feels immediate.</li>
 *   <li>Rollover early-release: pressing the next key retargets any still-bouncing
 *       previous key to a fast critically-damped settle.</li>
 *   <li>Multi-axis press formulas ({@code scaleX}, {@code scaleY}, {@code translationY},
 *       {@code rotationZ}, {@code alpha}) paired with corner-radius shape morphing
 *       on keycap {@link GradientDrawable}s (rounded rects morph pill-ward; pills
 *       and suggestion chips morph squircle-ward).</li>
 * </ul>
 */
final class M3ExpressiveKeyFeedback {
    private static final String TAG = "GboardPatches";

    /** Resting radius fraction above which a key/chip is considered pill-shaped. */
    static final float PILL_RADIUS_THRESHOLD = 0.42f;
    /** Target corner fraction when a pill key/chip is pressed (pill -> squircle). */
    static final float PILL_PRESSED_RADIUS_FRACTION = 0.24f;
    /** Target corner fraction when a rounded-rect key is pressed (rect -> pill). */
    static final float RECT_PRESSED_RADIUS_FRACTION = 0.50f;
    /** Maximum overshoot/undershoot allowed on press progress. */
    private static final float MIN_PROGRESS = -0.35f;
    private static final float MAX_PROGRESS = 1.35f;
    private static final int MAX_DRAWABLE_DEPTH = 5;
    private static final int MAX_CHILD_DEPTH = 2;

    private static final class RestingRadii {
        final float uniformRadius;
        final float[] perCornerRadii;

        RestingRadii(float uniformRadius, float[] perCornerRadii) {
            this.uniformRadius = uniformRadius;
            this.perCornerRadii = perCornerRadii;
        }

        float representativeRadius() {
            return perCornerRadii != null && perCornerRadii.length == 8
                    ? perCornerRadii[0]
                    : uniformRadius;
        }

        void restore(GradientDrawable drawable) {
            if (perCornerRadii != null) {
                drawable.setCornerRadii(perCornerRadii.clone());
            } else {
                drawable.setCornerRadius(uniformRadius);
            }
        }
    }

    private static final class MorphEntry {
        final GradientDrawable drawable;
        final RestingRadii resting;
        final float minDim;
        final float targetRadius;

        MorphEntry(GradientDrawable drawable, RestingRadii resting, float minDim, float targetRadius) {
            this.drawable = drawable;
            this.resting = resting;
            this.minDim = minDim;
            this.targetRadius = targetRadius;
        }
    }

    private static final class KeyState {
        boolean pressed;
        float progress;
        boolean touchedTransform;
        M3ExpressiveMotion.KeyPressPreset activePreset = M3ExpressiveMotion.KeyPressPreset.M3_SCALE;
        ValueAnimator animator;
        List<MorphEntry> morphEntries;
    }

    private static final Map<View, KeyState> keyStates =
            Collections.synchronizedMap(new WeakHashMap<View, KeyState>());
    private static final Map<Drawable, Boolean> mutatedRoots =
            Collections.synchronizedMap(new WeakHashMap<Drawable, Boolean>());
    private static final Map<GradientDrawable, RestingRadii> restingRadiiByDrawable =
            Collections.synchronizedMap(new WeakHashMap<GradientDrawable, RestingRadii>());
    private static volatile WeakReference<View> lastPressedKey = new WeakReference<View>(null);

    private M3ExpressiveKeyFeedback() {
    }

    static void onSoftKeyPressed(View key, boolean pressed) {
        try {
            if (key == null || !key.isAttachedToWindow() || key.getVisibility() != View.VISIBLE) {
                if (key != null && !pressed) {
                    clearAndReset(key);
                }
                return;
            }
            if (!GboardExpressiveLookSettings.isEnabled(key.getContext())
                    || !M3ExpressiveMotion.shouldAnimate(key.getContext())) {
                clearAndReset(key);
                return;
            }
            // Sunburst toolbar keys animate their own background & icon directly.
            if (key.getBackground() instanceof GboardExpressiveLookRuntime.SunburstRipple) {
                return;
            }

            M3ExpressiveMotion.KeyPressPreset preset = M3ExpressiveMotion.KeyPressPreset.fromId(
                    GboardExpressiveLookSettings.getKeyPressStyle(key.getContext()));
            boolean morphCorners = GboardExpressiveLookSettings.isKeyShapeMorphEnabled(key.getContext());
            if (preset.isNone() && !morphCorners) {
                clearAndReset(key);
                return;
            }

            KeyState state = keyStates.get(key);
            if (!pressed && (state == null || !state.pressed)) {
                return;
            }
            if (pressed && state != null && state.pressed) {
                return;
            }
            if (state == null) {
                state = new KeyState();
                keyStates.put(key, state);
            }

            int width = key.getWidth();
            int height = key.getHeight();
            if (width <= 0 || height <= 0) {
                state.pressed = pressed;
                return;
            }

            if (pressed) {
                M3ExpressiveKeyTransitions.releaseKeyFromTransition(key);
                triggerRolloverEarlyRelease(key);
                lastPressedKey = new WeakReference<View>(key);

                state.pressed = true;
                state.activePreset = preset;
                state.morphEntries = morphCorners ? collectMorphEntries(key, width, height) : null;
                cancelAnimator(state);
                key.animate().cancel();
                key.setPivotX(width * 0.5f);
                key.setPivotY(height * 0.5f);

                float startP = Math.max(state.progress, M3ExpressiveMotion.PRESS_SNAP_FRACTION);
                state.progress = startP;
                applyProgress(key, state, startP);

                ValueAnimator animator = ValueAnimator.ofFloat(startP, 1.0f);
                animator.setDuration(M3ExpressiveMotion.DURATION_PRESS_SETTLE_MS);
                animator.setInterpolator(M3ExpressiveMotion.pressSettle());
                final KeyState targetState = state;
                animator.addUpdateListener(animation -> {
                    float value = (Float) animation.getAnimatedValue();
                    targetState.progress = value;
                    applyProgress(key, targetState, value);
                });
                state.animator = animator;
                animator.start();
            } else {
                state.pressed = false;
                startRelease(key, state, false);
            }
        } catch (Throwable throwable) {
            Log.w(TAG, "[expressive] softkey animation failed", throwable);
        }
    }

    static boolean isKeyAnimatingOrPressed(View key) {
        KeyState state = keyStates.get(key);
        if (state == null) {
            return false;
        }
        return state.pressed || (state.animator != null && state.animator.isRunning());
    }

    private static void triggerRolloverEarlyRelease(View nextKey) {
        View previous = lastPressedKey.get();
        if (previous == null || previous == nextKey || !previous.isAttachedToWindow()) {
            return;
        }
        KeyState prevState = keyStates.get(previous);
        if (prevState == null || prevState.pressed) {
            return;
        }
        if (prevState.animator != null && prevState.animator.isRunning()) {
            startRelease(previous, prevState, true);
        }
    }

    private static void startRelease(View key, KeyState state, boolean rollover) {
        cancelAnimator(state);
        key.animate().cancel();
        float startP = state.progress;
        if (Math.abs(startP) < 0.002f) {
            resetToRest(key, state);
            return;
        }
        M3ExpressiveMotion.KeyPressPreset preset = state.activePreset != null
                ? state.activePreset
                : M3ExpressiveMotion.KeyPressPreset.M3_SCALE;

        ValueAnimator animator = ValueAnimator.ofFloat(startP, 0.0f);
        if (rollover) {
            animator.setDuration(M3ExpressiveMotion.DURATION_ROLLOVER_RELEASE_MS);
            animator.setInterpolator(M3ExpressiveMotion.rolloverRelease());
        } else {
            animator.setDuration(preset.releaseDurationMs());
            animator.setInterpolator(preset.releaseInterpolator());
        }
        animator.addUpdateListener(animation -> {
            float value = (Float) animation.getAnimatedValue();
            state.progress = value;
            applyProgress(key, state, value);
        });
        animator.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator animation) {
                if (state.animator == animator && !state.pressed) {
                    state.animator = null;
                    resetToRest(key, state);
                }
            }
        });
        state.animator = animator;
        animator.start();
    }

    private static void applyProgress(View key, KeyState state, float rawProgress) {
        float p = clamp(rawProgress, MIN_PROGRESS, MAX_PROGRESS);
        M3ExpressiveMotion.KeyPressPreset preset = state.activePreset;
        if (preset != null && !preset.isNone()) {
            int width = key.getWidth();
            int height = key.getHeight();
            float[] scale = preset.effectiveScale(width, height);
            float sx = 1.0f + (scale[0] - 1.0f) * p;
            float sy = 1.0f + (scale[1] - 1.0f) * p;
            key.setScaleX(sx);
            key.setScaleY(sy);

            if (preset.liftDp != 0f) {
                float density = key.getResources().getDisplayMetrics().density;
                key.setTranslationY(preset.liftDp * density * p);
            }
            float rot = preset.effectiveRotateDeg(width, height);
            if (rot != 0f) {
                key.setRotation(rot * p);
            }
            if (preset.alpha < 1.0f) {
                float clampedP = clamp(p, 0f, 1f);
                key.setAlpha(clamp(1.0f - (1.0f - preset.alpha) * clampedP, 0.1f, 1.0f));
            }
            state.touchedTransform = true;
        }

        List<MorphEntry> entries = state.morphEntries;
        if (entries != null && !entries.isEmpty()) {
            float morphP = clamp(p, 0f, 1.15f);
            for (int i = 0; i < entries.size(); i++) {
                MorphEntry entry = entries.get(i);
                float rest = entry.resting.representativeRadius();
                float radius = clamp(rest + (entry.targetRadius - rest) * morphP,
                        0f, entry.minDim * 0.5f);
                entry.drawable.setCornerRadius(radius);
            }
        }
    }

    private static void clearAndReset(View key) {
        KeyState state = keyStates.remove(key);
        if (state != null) {
            cancelAnimator(state);
            resetToRest(key, state);
        } else if (key.getScaleX() != 1.0f || key.getScaleY() != 1.0f
                || key.getTranslationY() != 0f || key.getRotation() != 0f) {
            key.animate().cancel();
            key.setScaleX(1.0f);
            key.setScaleY(1.0f);
            key.setTranslationY(0f);
            key.setRotation(0f);
        }
    }

    private static void resetToRest(View key, KeyState state) {
        state.progress = 0f;
        if (state.touchedTransform) {
            key.setScaleX(1.0f);
            key.setScaleY(1.0f);
            key.setTranslationY(0f);
            key.setRotation(0f);
            if (state.activePreset != null && state.activePreset.alpha < 1.0f) {
                key.setAlpha(1.0f);
            }
            state.touchedTransform = false;
        }
        List<MorphEntry> entries = state.morphEntries;
        if (entries != null) {
            for (int i = 0; i < entries.size(); i++) {
                MorphEntry entry = entries.get(i);
                entry.resting.restore(entry.drawable);
            }
            state.morphEntries = null;
        }
    }

    private static void cancelAnimator(KeyState state) {
        if (state.animator != null) {
            ValueAnimator running = state.animator;
            state.animator = null;
            running.cancel();
        }
    }

    // ---- Corner-radius shape morphing ---------------------------------------

    /**
     * Pure helper for unit testing: given a keycap's resting corner radius and
     * shorter dimension, returns the target pressed corner radius.
     */
    static float targetPressedCornerRadius(float restingRadius, float minDim) {
        if (minDim <= 0f) {
            return restingRadius;
        }
        if (restingRadius >= minDim * PILL_RADIUS_THRESHOLD) {
            return minDim * PILL_PRESSED_RADIUS_FRACTION;
        }
        return minDim * RECT_PRESSED_RADIUS_FRACTION;
    }

    private static List<MorphEntry> collectMorphEntries(View key, int keyWidth, int keyHeight) {
        if (Build.VERSION.SDK_INT < 24) {
            return null;
        }
        List<View> bgHosts = new ArrayList<View>(2);
        collectBackgroundHosts(key, keyWidth, keyHeight, 0, bgHosts);
        if (bgHosts.isEmpty()) {
            return null;
        }
        Set<GradientDrawable> seen = Collections.newSetFromMap(
                new IdentityHashMap<GradientDrawable, Boolean>());
        List<MorphEntry> entries = new ArrayList<MorphEntry>(2);
        for (int i = 0; i < bgHosts.size(); i++) {
            View host = bgHosts.get(i);
            Drawable bg = host.getBackground();
            if (bg == null) {
                continue;
            }
            if (!Boolean.TRUE.equals(mutatedRoots.get(bg))) {
                bg = bg.mutate();
                mutatedRoots.put(bg, Boolean.TRUE);
            }
            float hostMin = Math.min(host.getWidth(), host.getHeight());
            if (hostMin <= 0f) {
                hostMin = Math.min(keyWidth, keyHeight);
            }
            collectGradientDrawables(bg, 0, hostMin, seen, entries);
        }
        return entries.isEmpty() ? null : entries;
    }

    private static void collectBackgroundHosts(View view, int keyWidth, int keyHeight,
            int depth, List<View> out) {
        Drawable bg = view.getBackground();
        if (bg != null) {
            int w = view.getWidth();
            int h = view.getHeight();
            if (depth == 0 || (w >= keyWidth * 0.55f && h >= keyHeight * 0.55f)) {
                out.add(view);
            }
        }
        if (depth < MAX_CHILD_DEPTH && view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                View child = group.getChildAt(i);
                if (child.getVisibility() == View.VISIBLE) {
                    collectBackgroundHosts(child, keyWidth, keyHeight, depth + 1, out);
                }
            }
        }
    }

    private static void collectGradientDrawables(Drawable drawable, int depth, float fallbackMinDim,
            Set<GradientDrawable> seen, List<MorphEntry> out) {
        if (drawable == null || depth > MAX_DRAWABLE_DEPTH) {
            return;
        }
        if (drawable instanceof GradientDrawable) {
            GradientDrawable gd = (GradientDrawable) drawable;
            if (gd.getShape() != GradientDrawable.RECTANGLE || !seen.add(gd)) {
                return;
            }
            RestingRadii resting = captureRestingRadii(gd);
            if (resting == null) {
                return;
            }
            Rect bounds = gd.getBounds();
            float minDim = (bounds.width() > 0 && bounds.height() > 0)
                    ? Math.min(bounds.width(), bounds.height())
                    : fallbackMinDim;
            if (minDim <= 0f) {
                return;
            }
            float restRadius = resting.representativeRadius();
            float targetRadius = targetPressedCornerRadius(restRadius, minDim);
            if (Math.abs(targetRadius - restRadius) < 1.0f) {
                return;
            }
            out.add(new MorphEntry(gd, resting, minDim, targetRadius));
            return;
        }
        if (drawable instanceof LayerDrawable) {
            LayerDrawable layers = (LayerDrawable) drawable;
            int count = layers.getNumberOfLayers();
            for (int i = 0; i < count; i++) {
                collectGradientDrawables(layers.getDrawable(i), depth + 1, fallbackMinDim, seen, out);
            }
            return;
        }
        if (Build.VERSION.SDK_INT >= 23 && drawable instanceof DrawableWrapper) {
            collectGradientDrawables(((DrawableWrapper) drawable).getDrawable(),
                    depth + 1, fallbackMinDim, seen, out);
            return;
        }
        if (drawable instanceof DrawableContainer) {
            DrawableContainer container = (DrawableContainer) drawable;
            Drawable current = container.getCurrent();
            if (current != null && current != drawable) {
                collectGradientDrawables(current, depth + 1, fallbackMinDim, seen, out);
            }
            Drawable.ConstantState cs = container.getConstantState();
            if (cs instanceof DrawableContainer.DrawableContainerState) {
                Drawable[] children = ((DrawableContainer.DrawableContainerState) cs).getChildren();
                if (children != null) {
                    for (Drawable child : children) {
                        if (child != null && child != drawable) {
                            collectGradientDrawables(child, depth + 1, fallbackMinDim, seen, out);
                        }
                    }
                }
            }
        }
    }

    private static RestingRadii captureRestingRadii(GradientDrawable gd) {
        RestingRadii existing = restingRadiiByDrawable.get(gd);
        if (existing != null) {
            return existing;
        }
        if (Build.VERSION.SDK_INT < 24) {
            return null;
        }
        try {
            float[] radii = gd.getCornerRadii();
            if (radii != null && radii.length == 8) {
                float first = radii[0];
                for (int i = 1; i < 8; i++) {
                    if (Math.abs(radii[i] - first) > 2.0f) {
                        // Asymmetric corners (e.g., split/half-rounded key); leave untouched.
                        return null;
                    }
                }
                RestingRadii captured = new RestingRadii(first, radii.clone());
                restingRadiiByDrawable.put(gd, captured);
                return captured;
            }
            float uniform = gd.getCornerRadius();
            RestingRadii captured = new RestingRadii(uniform, null);
            restingRadiiByDrawable.put(gd, captured);
            return captured;
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static float clamp(float value, float min, float max) {
        return Math.max(min, Math.min(max, value));
    }
}
