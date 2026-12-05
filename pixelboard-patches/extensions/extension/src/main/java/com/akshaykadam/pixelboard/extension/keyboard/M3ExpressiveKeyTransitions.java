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
import android.animation.TimeInterpolator;
import android.animation.ValueAnimator;
import android.os.Build;
import android.os.SystemClock;
import android.util.Log;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.LinearInterpolator;
import android.view.animation.PathInterpolator;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * Staggered per-key and per-row keyboard layout transitions adapted from
 * Expressive Keyboard's {@code KeyWaveProgress} and {@code KeyboardBodyMotion}.
 *
 * <p>Drives all visible {@code SoftKeyView}s inside a keyboard surface from a
 * single master {@link ValueAnimator} so frame overhead stays minimal, and
 * immediately releases any key the user taps mid-transition.</p>
 */
public final class M3ExpressiveKeyTransitions {
    private static final String TAG = "GboardPatches";
    private static final String SOFT_KEY_SIMPLE_NAME = "SoftKeyView";
    static final int MIN_STAGGER_KEYS = 6;
    private static final float LOCAL_WINDOW = 0.48f;
    private static final long MIN_RETRIGGER_MS = 160L;
    /** Extra pacing in one-handed/compact mode where shorter key travel otherwise reads faster. */
    static final long ONE_HANDED_EXTRA_MS = 80L;
    private static final float COMPACT_WIDTH_RATIO = 0.92f;
    private static final float TRANSFORM_EPSILON = 0.02f;

    private static final TimeInterpolator KEY_EASE = Build.VERSION.SDK_INT >= 21
            ? new PathInterpolator(0.2f, 0f, 0f, 1f)
            : new DecelerateInterpolator(1.6f);

    public enum LayoutTransitionPreset {
        WAVE_SCALE("wave_scale", "Wave Scale", 510L, true),
        WAVE("wave", "Wave", 500L, true),
        CENTER("center", "Center", 510L, true),
        CASCADE("cascade", "Cascade", 470L, true),
        SPLIT("split", "Split", 510L, true),
        FOLD("fold", "Fold", 530L, true),
        SLIDE("slide", "Classic Slide", 0L, false),
        NONE("none", "Off", 0L, false);

        public final String id;
        public final String label;
        public final long durationMs;
        public final boolean staggered;

        LayoutTransitionPreset(String id, String label, long durationMs, boolean staggered) {
            this.id = id;
            this.label = label;
            this.durationMs = durationMs;
            this.staggered = staggered;
        }

        public static LayoutTransitionPreset fromId(String id) {
            if (id != null) {
                for (LayoutTransitionPreset preset : values()) {
                    if (preset.id.equals(id)) {
                        return preset;
                    }
                }
            }
            return WAVE_SCALE;
        }

        public static String[] allIds() {
            LayoutTransitionPreset[] presets = values();
            String[] ids = new String[presets.length];
            for (int i = 0; i < presets.length; i++) {
                ids[i] = presets[i].id;
            }
            return ids;
        }

        public static String[] allLabels() {
            LayoutTransitionPreset[] presets = values();
            String[] labels = new String[presets.length];
            for (int i = 0; i < presets.length; i++) {
                labels[i] = presets[i].label;
            }
            return labels;
        }
    }

    private static final class KeySlot {
        final View view;
        final float row;
        final float col;
        final float start;
        boolean released;

        KeySlot(View view, float row, float col, float start) {
            this.view = view;
            this.row = row;
            this.col = col;
            this.start = start;
        }
    }

    private static final class ActiveTransition {
        final ValueAnimator animator;
        final List<KeySlot> slots;
        final LayoutTransitionPreset preset;

        ActiveTransition(ValueAnimator animator, List<KeySlot> slots, LayoutTransitionPreset preset) {
            this.animator = animator;
            this.slots = slots;
            this.preset = preset;
        }
    }

    private static final Map<View, ActiveTransition> activeByKeyboard =
            Collections.synchronizedMap(new WeakHashMap<View, ActiveTransition>());
    private static final Map<View, KeySlot> slotByKey =
            Collections.synchronizedMap(new WeakHashMap<View, KeySlot>());
    private static final Map<View, Long> lastTriggerTimeMs =
            Collections.synchronizedMap(new WeakHashMap<View, Long>());

    private M3ExpressiveKeyTransitions() {
    }

    /**
     * Plays a staggered key entrance on {@code keyboardView} when it hosts a
     * grid of {@code SoftKeyView}s.
     *
     * @return {@code true} if the staggered key transition ran (or was debounced),
     *         {@code false} if the view does not contain enough keys and should fall
     *         back to a whole-panel entrance.
     */
    static boolean animateKeyboardEntrance(View keyboardView, LayoutTransitionPreset preset) {
        if (keyboardView == null || preset == null || !preset.staggered) {
            return false;
        }
        if (!keyboardView.isAttachedToWindow() || keyboardView.getVisibility() != View.VISIBLE
                || keyboardView.getWidth() == 0 || keyboardView.getHeight() == 0) {
            return false;
        }
        try {
            long now = SystemClock.uptimeMillis();
            Long previous = lastTriggerTimeMs.get(keyboardView);
            if (previous != null && now - previous.longValue() < MIN_RETRIGGER_MS) {
                return true;
            }

            List<View> keys = new ArrayList<View>(40);
            collectSoftKeys(keyboardView, keys);
            if (keys.size() < MIN_STAGGER_KEYS) {
                return false;
            }

            cancelForKeyboard(keyboardView);
            lastTriggerTimeMs.put(keyboardView, Long.valueOf(now));

            int count = keys.size();
            float[] centersX = new float[count];
            float[] centersY = new float[count];
            float minX = Float.MAX_VALUE;
            float maxX = -Float.MAX_VALUE;
            float minY = Float.MAX_VALUE;
            float maxY = -Float.MAX_VALUE;

            for (int i = 0; i < count; i++) {
                View key = keys.get(i);
                float[] pos = relativeCenter(key, keyboardView);
                centersX[i] = pos[0];
                centersY[i] = pos[1];
                if (pos[0] < minX) minX = pos[0];
                if (pos[0] > maxX) maxX = pos[0];
                if (pos[1] < minY) minY = pos[1];
                if (pos[1] > maxY) maxY = pos[1];
            }

            float spanX = Math.max(1f, maxX - minX);
            float spanY = Math.max(1f, maxY - minY);
            float density = keyboardView.getResources().getDisplayMetrics().density;

            List<KeySlot> slots = new ArrayList<KeySlot>(count);
            for (int i = 0; i < count; i++) {
                View key = keys.get(i);
                if (M3ExpressiveKeyFeedback.isKeyAnimatingOrPressed(key)) {
                    continue;
                }
                float col = clamp01((centersX[i] - minX) / spanX);
                float row = clamp01((centersY[i] - minY) / spanY);
                float start = staggerStart(preset, row, col);
                KeySlot slot = new KeySlot(key, row, col, start);
                slots.add(slot);
                slotByKey.put(key, slot);

                if (preset == LayoutTransitionPreset.FOLD) {
                    key.setPivotX(key.getWidth() * 0.5f);
                    key.setPivotY(key.getHeight() * 0.85f);
                    key.setCameraDistance(80f * density * density);
                } else {
                    key.setPivotX(key.getWidth() * 0.5f);
                    key.setPivotY(key.getHeight() * 0.5f);
                }
            }
            if (slots.isEmpty()) {
                return false;
            }

            boolean oneHanded = isOneHandedOrCompact(keyboardView);
            ValueAnimator animator = ValueAnimator.ofFloat(0f, 1f);
            animator.setDuration(effectiveDurationMs(preset, oneHanded));
            animator.setInterpolator(new LinearInterpolator());

            ActiveTransition transition = new ActiveTransition(animator, slots, preset);
            activeByKeyboard.put(keyboardView, transition);

            // Apply initial frame immediately so keys don't flash at full opacity before frame 1.
            applyFrame(slots, preset, 0f, density);

            animator.addUpdateListener(animation -> {
                float master = (Float) animation.getAnimatedValue();
                applyFrame(slots, preset, master, density);
            });
            animator.addListener(new AnimatorListenerAdapter() {
                @Override
                public void onAnimationEnd(Animator animation) {
                    finishTransition(keyboardView, transition);
                }

                @Override
                public void onAnimationCancel(Animator animation) {
                    finishTransition(keyboardView, transition);
                }
            });
            animator.start();
            return true;
        } catch (Throwable throwable) {
            Log.w(TAG, "[expressive] staggered key transition failed", throwable);
            return false;
        }
    }

    /**
     * Immediately releases a single key from any running layout entrance so a
     * tap mid-transition feels instantaneous and never fights key-press physics.
     */
    static void releaseKeyFromTransition(View key) {
        if (key == null) {
            return;
        }
        KeySlot slot = slotByKey.remove(key);
        if (slot != null && !slot.released) {
            slot.released = true;
            resetKeyView(key, true);
        }
    }

    static void cancelForKeyboard(View keyboardView) {
        ActiveTransition active = activeByKeyboard.remove(keyboardView);
        if (active != null) {
            active.animator.cancel();
            cleanupSlots(active.slots);
        }
    }

    /**
     * Effective transition duration in milliseconds, giving one-handed/compact
     * layouts slightly more breathing room so narrower key travel stays smooth.
     */
    static long effectiveDurationMs(LayoutTransitionPreset preset, boolean oneHanded) {
        if (preset == null || !preset.staggered || preset.durationMs <= 0L) {
            return 0L;
        }
        return oneHanded ? preset.durationMs + ONE_HANDED_EXTRA_MS : preset.durationMs;
    }

    private static boolean isOneHandedOrCompact(View keyboardView) {
        View root = keyboardView.getRootView();
        if (root != null && root.getWidth() > 0 && keyboardView.getWidth() > 0
                && keyboardView.getWidth() < root.getWidth() * COMPACT_WIDTH_RATIO) {
            return true;
        }
        View current = keyboardView;
        int depth = 0;
        while (current != null && depth < 8) {
            if (current.getScaleX() < 1.0f - TRANSFORM_EPSILON
                    || Math.abs(current.getTranslationX()) > 2.0f) {
                return true;
            }
            if (current == root || !(current.getParent() instanceof View)) {
                break;
            }
            current = (View) current.getParent();
            depth++;
        }
        return false;
    }

    /**
     * Pure helper for unit testing: normalized stagger start in {@code [0, 0.50]}
     * for a key at normalized {@code (row, col)} in {@code [0, 1]}.
     */
    static float staggerStart(LayoutTransitionPreset preset, float row, float col) {
        float r = clamp01(row);
        float c = clamp01(col);
        float x = c * 2f - 1f;
        float y = r * 2f - 1f;
        float distance = Math.max(Math.abs(x), Math.abs(y));
        switch (preset) {
            case CENTER:
                return 0.04f + 0.46f * distance;
            case SPLIT:
                return 0.06f + 0.30f * (1f - Math.abs(x)) + 0.14f * r;
            case FOLD:
                return 0.04f + 0.46f * (1f - r);
            case CASCADE:
                return 0.04f + 0.46f * r;
            case WAVE:
            case WAVE_SCALE:
            default:
                return 0.04f + 0.30f * r + 0.16f * c;
        }
    }

    /**
     * Pure helper for unit testing: local raw progress in {@code [0, 1]} at
     * master time {@code masterT} for a key starting at {@code start}.
     */
    static float localProgress(float masterT, float start) {
        return clamp01((masterT - start) / LOCAL_WINDOW);
    }

    private static void applyFrame(List<KeySlot> slots, LayoutTransitionPreset preset,
            float masterT, float density) {
        for (int i = 0; i < slots.size(); i++) {
            KeySlot slot = slots.get(i);
            if (slot.released) {
                continue;
            }
            View key = slot.view;
            if (!key.isAttachedToWindow()) {
                slot.released = true;
                continue;
            }
            float raw = localProgress(masterT, slot.start);
            float progress = KEY_EASE.getInterpolation(raw);
            float remaining = 1f - progress;

            key.setAlpha(progress);
            switch (preset) {
                case CENTER: {
                    float x = slot.col * 2f - 1f;
                    float y = slot.row * 2f - 1f;
                    key.setTranslationX(-x * 22f * density * remaining);
                    key.setTranslationY(-y * 14f * density * remaining);
                    float scale = 1f - 0.30f * remaining;
                    key.setScaleX(scale);
                    key.setScaleY(scale);
                    break;
                }
                case SPLIT: {
                    float side = slot.col < 0.5f ? -1f : 1f;
                    key.setTranslationX(side * 30f * density * remaining);
                    key.setRotation(side * 7f * remaining);
                    break;
                }
                case FOLD: {
                    key.setRotationX(64f * remaining);
                    key.setTranslationY(10f * density * remaining);
                    break;
                }
                case CASCADE: {
                    key.setTranslationY(16f * density * remaining);
                    break;
                }
                case WAVE_SCALE: {
                    key.setTranslationY(13f * density * remaining);
                    float scale = 1f - 0.24f * remaining;
                    key.setScaleX(scale);
                    key.setScaleY(scale);
                    break;
                }
                case WAVE:
                default: {
                    key.setTranslationY(14f * density * remaining);
                    break;
                }
            }
        }
    }

    private static void finishTransition(View keyboardView, ActiveTransition transition) {
        ActiveTransition current = activeByKeyboard.get(keyboardView);
        if (current == transition) {
            activeByKeyboard.remove(keyboardView);
        }
        cleanupSlots(transition.slots);
    }

    private static void cleanupSlots(List<KeySlot> slots) {
        for (int i = 0; i < slots.size(); i++) {
            KeySlot slot = slots.get(i);
            slotByKey.remove(slot.view);
            if (!slot.released) {
                slot.released = true;
                boolean preservePress = M3ExpressiveKeyFeedback.isKeyAnimatingOrPressed(slot.view);
                resetKeyView(slot.view, !preservePress);
            }
        }
    }

    private static void resetKeyView(View key, boolean resetScaleAndTranslationY) {
        key.setAlpha(1f);
        key.setTranslationX(0f);
        key.setRotationX(0f);
        if (resetScaleAndTranslationY) {
            key.setTranslationY(0f);
            key.setRotation(0f);
            key.setScaleX(1f);
            key.setScaleY(1f);
        }
    }

    private static void collectSoftKeys(View view, List<View> out) {
        if (view.getVisibility() != View.VISIBLE) {
            return;
        }
        if (SOFT_KEY_SIMPLE_NAME.equals(view.getClass().getSimpleName())) {
            if (view.getWidth() > 0 && view.getHeight() > 0
                    && !(view.getBackground() instanceof GboardExpressiveLookRuntime.SunburstRipple)) {
                out.add(view);
            }
            return;
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                collectSoftKeys(group.getChildAt(i), out);
            }
        }
    }

    private static float[] relativeCenter(View child, View ancestor) {
        float x = child.getWidth() * 0.5f;
        float y = child.getHeight() * 0.5f;
        View current = child;
        while (current != null && current != ancestor) {
            x += current.getLeft();
            y += current.getTop();
            if (current.getParent() instanceof View) {
                current = (View) current.getParent();
            } else {
                break;
            }
        }
        return new float[] {x, y};
    }

    private static float clamp01(float value) {
        return Math.max(0f, Math.min(1f, value));
    }
}
