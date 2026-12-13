/**
 * PixelBoard - Gboard Enhancement Mod
 *
 * Maintained and customized by Akshay Kadam (@Akshayykadam)
 * Repository: https://github.com/Akshayykadam/PixelBoard
 * Licensed under the GNU General Public License v3.0 (GPLv3)
 */
package com.akshaykadam.pixelboard.extension.settings;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.AnimatorSet;
import android.animation.ObjectAnimator;
import android.animation.ValueAnimator;
import android.app.AlertDialog;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.drawable.Animatable;
import android.graphics.drawable.Drawable;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.animation.LinearInterpolator;

import com.akshaykadam.pixelboard.extension.keyboard.M3ExpressiveMotion;
import com.akshaykadam.pixelboard.extension.keyboard.M3ExpressiveShapes;

/**
 * Material 3 Expressive UI primitives for PixelBoard's Advanced Settings and
 * OTA Updater screens, adapted from Expressive Keyboard's Compose M3 1.5
 * components ({@code LoadingIndicator}, {@code LinearWavyProgressIndicator},
 * and expressive spring screen/dialog transitions).
 */
public final class M3ExpressiveSettingsUi {
    private static final float ROW_PRESS_SCALE = 0.985f;
    private static final float CARD_ENTRANCE_TRANSLATION_DP = 16f;
    private static final long CARD_STAGGER_MS = 45L;
    private static final float DIALOG_START_SCALE = 0.90f;
    private static final float DIALOG_OFFSET_DP = 12f;

    private M3ExpressiveSettingsUi() {
    }

    /**
     * Parses a percentage {@code 0..100} from a progress title such as
     * {@code "Downloading Update… 42%"}, or returns {@code -1} if absent.
     */
    public static int parseProgressPercent(CharSequence text) {
        if (text == null) {
            return -1;
        }
        String s = text.toString();
        int pctIdx = s.indexOf('%');
        if (pctIdx <= 0) {
            return -1;
        }
        int start = pctIdx - 1;
        while (start >= 0 && Character.isDigit(s.charAt(start))) {
            start--;
        }
        if (start == pctIdx - 1) {
            return -1;
        }
        try {
            int value = Integer.parseInt(s.substring(start + 1, pctIdx));
            return Math.max(0, Math.min(100, value));
        } catch (NumberFormatException ignored) {
            return -1;
        }
    }

    /**
     * Attaches subtle M3 Expressive press squish + spring bounce to an interactive
     * settings row or action button without consuming touch events.
     */
    public static void attachPressSpring(View view) {
        if (view == null) {
            return;
        }
        view.setOnTouchListener((v, event) -> {
            if (!v.isEnabled() || !GboardExpressiveLookSettings.isEnabled(v.getContext())
                    || !M3ExpressiveMotion.shouldAnimate(v.getContext())) {
                return false;
            }
            int action = event.getActionMasked();
            if (action == MotionEvent.ACTION_DOWN) {
                v.setPivotX(v.getWidth() * 0.5f);
                v.setPivotY(v.getHeight() * 0.5f);
                v.animate().cancel();
                v.animate()
                        .scaleX(ROW_PRESS_SCALE)
                        .scaleY(ROW_PRESS_SCALE)
                        .setDuration(M3ExpressiveMotion.DURATION_PRESS_IN_MS)
                        .setInterpolator(M3ExpressiveMotion.pressIn())
                        .start();
            } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                v.animate().cancel();
                v.animate()
                        .scaleX(1.0f)
                        .scaleY(1.0f)
                        .setDuration(M3ExpressiveMotion.DURATION_FAST_SPATIAL_MS)
                        .setInterpolator(M3ExpressiveMotion.spatialFast())
                        .start();
            }
            return false;
        });
    }

    /**
     * Staggers a spring entrance across section cards when navigating to a new
     * settings screen depth.
     */
    public static void animateSectionEntrance(ViewGroup container, Context context) {
        if (container == null || !GboardExpressiveLookSettings.isEnabled(context)
                || !M3ExpressiveMotion.shouldAnimate(context)) {
            return;
        }
        float offsetPx = CARD_ENTRANCE_TRANSLATION_DP
                * container.getResources().getDisplayMetrics().density;
        int count = Math.min(container.getChildCount(), 8);
        for (int i = 0; i < count; i++) {
            View child = container.getChildAt(i);
            if (child == null || child.getVisibility() != View.VISIBLE) {
                continue;
            }
            long delay = i * CARD_STAGGER_MS;
            child.animate().cancel();
            child.setAlpha(0f);
            child.setTranslationY(offsetPx);

            ObjectAnimator slide = ObjectAnimator.ofFloat(child, View.TRANSLATION_Y, offsetPx, 0f);
            slide.setStartDelay(delay);
            slide.setDuration(M3ExpressiveMotion.DURATION_DEFAULT_SPATIAL_MS);
            slide.setInterpolator(M3ExpressiveMotion.spatialDefault());

            ObjectAnimator fade = ObjectAnimator.ofFloat(child, View.ALPHA, 0f, 1f);
            fade.setStartDelay(delay);
            fade.setDuration(M3ExpressiveMotion.DURATION_EFFECTS_FAST_MS + 60L);
            fade.setInterpolator(M3ExpressiveMotion.effectsFast());

            AnimatorSet set = new AnimatorSet();
            set.playTogether(slide, fade);
            set.addListener(new AnimatorListenerAdapter() {
                @Override
                public void onAnimationEnd(Animator animation) {
                    child.setAlpha(1f);
                    child.setTranslationY(0f);
                }
            });
            set.start();
        }
    }

    /**
     * Plays a Material 3 Expressive spring entrance on a choice/confirmation dialog.
     *
     * <p>Never sets {@code alpha = 0f} until the animator is actually ready to start,
     * so a dialog can never get stuck invisible if a posted callback is dropped.</p>
     */
    public static void animateDialogEntrance(android.app.Dialog dialog, Context context) {
        if (dialog == null || !GboardExpressiveLookSettings.isEnabled(context)
                || !M3ExpressiveMotion.shouldAnimate(context)) {
            return;
        }
        Window window = dialog.getWindow();
        if (window == null) {
            return;
        }
        View decor = window.getDecorView();
        if (decor == null) {
            return;
        }
        float offsetPx = DIALOG_OFFSET_DP * context.getResources().getDisplayMetrics().density;
        Runnable start = () -> {
            if (!dialog.isShowing()) {
                return;
            }
            if (decor.getWidth() > 0 && decor.getHeight() > 0) {
                decor.setPivotX(decor.getWidth() * 0.5f);
                decor.setPivotY(decor.getHeight() * 0.5f);
            }
            decor.setScaleX(DIALOG_START_SCALE);
            decor.setScaleY(DIALOG_START_SCALE);
            decor.setTranslationY(offsetPx);
            decor.setAlpha(0f);

            ObjectAnimator sx = ObjectAnimator.ofFloat(decor, View.SCALE_X, DIALOG_START_SCALE, 1f);
            ObjectAnimator sy = ObjectAnimator.ofFloat(decor, View.SCALE_Y, DIALOG_START_SCALE, 1f);
            ObjectAnimator ty = ObjectAnimator.ofFloat(decor, View.TRANSLATION_Y, offsetPx, 0f);
            sx.setDuration(M3ExpressiveMotion.DURATION_DEFAULT_SPATIAL_MS);
            sy.setDuration(M3ExpressiveMotion.DURATION_DEFAULT_SPATIAL_MS);
            ty.setDuration(M3ExpressiveMotion.DURATION_DEFAULT_SPATIAL_MS);
            sx.setInterpolator(M3ExpressiveMotion.spatialDefault());
            sy.setInterpolator(M3ExpressiveMotion.spatialDefault());
            ty.setInterpolator(M3ExpressiveMotion.spatialDefault());

            ObjectAnimator alpha = ObjectAnimator.ofFloat(decor, View.ALPHA, 0f, 1f);
            alpha.setDuration(M3ExpressiveMotion.DURATION_EFFECTS_FAST_MS);
            alpha.setInterpolator(M3ExpressiveMotion.effectsFast());

            AnimatorSet set = new AnimatorSet();
            set.playTogether(sx, sy, ty, alpha);
            set.addListener(new AnimatorListenerAdapter() {
                @Override
                public void onAnimationEnd(Animator animation) {
                    decor.setScaleX(1f);
                    decor.setScaleY(1f);
                    decor.setTranslationY(0f);
                    decor.setAlpha(1f);
                }
            });
            set.start();
        };
        if (decor.getWidth() > 0 && decor.getHeight() > 0) {
            start.run();
        } else {
            decor.getViewTreeObserver().addOnPreDrawListener(
                    new android.view.ViewTreeObserver.OnPreDrawListener() {
                        @Override
                        public boolean onPreDraw() {
                            if (decor.getViewTreeObserver().isAlive()) {
                                decor.getViewTreeObserver().removeOnPreDrawListener(this);
                            }
                            start.run();
                            return true;
                        }
                    });
        }
    }

    /**
     * Pure-Java Material 3 Expressive morphing loading indicator: rotates smoothly
     * while continuously morphing between M3 expressive polar shapes.
     */
    public static final class MorphingLoadingDrawable extends Drawable implements Animatable {
        private static final M3ExpressiveShapes.ToolbarShapePreset[] SEQUENCE = new M3ExpressiveShapes.ToolbarShapePreset[] {
                M3ExpressiveShapes.ToolbarShapePreset.COOKIE_7,
                M3ExpressiveShapes.ToolbarShapePreset.FLOWER_6,
                M3ExpressiveShapes.ToolbarShapePreset.CLOVER_4,
                M3ExpressiveShapes.ToolbarShapePreset.SOFT_BURST,
                M3ExpressiveShapes.ToolbarShapePreset.PUFFY,
        };
        private static final int PATH_STEPS = 144;
        private static final long MORPH_STEP_MS = 650L;

        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path path = new Path();
        private ValueAnimator animator;
        private float cycleProgress;

        public MorphingLoadingDrawable(int color) {
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(color);
        }

        @Override
        public void start() {
            if (animator != null && animator.isRunning()) {
                return;
            }
            ValueAnimator anim = ValueAnimator.ofFloat(0f, SEQUENCE.length);
            anim.setDuration(MORPH_STEP_MS * SEQUENCE.length);
            anim.setInterpolator(new LinearInterpolator());
            anim.setRepeatCount(ValueAnimator.INFINITE);
            anim.setRepeatMode(ValueAnimator.RESTART);
            anim.addUpdateListener(animation -> {
                cycleProgress = (Float) animation.getAnimatedValue();
                invalidateSelf();
            });
            animator = anim;
            anim.start();
        }

        @Override
        public void stop() {
            if (animator != null) {
                ValueAnimator running = animator;
                animator = null;
                running.cancel();
            }
        }

        @Override
        public boolean isRunning() {
            return animator != null && animator.isRunning();
        }

        @Override
        public boolean setVisible(boolean visible, boolean restart) {
            boolean changed = super.setVisible(visible, restart);
            if (!visible) {
                stop();
            } else if (restart) {
                start();
            }
            return changed;
        }

        /** Pure helper for unit testing: interpolated polar radius between two shapes. */
        static float morphedRadius(float cyclePos, float radius, double theta) {
            int n = SEQUENCE.length;
            float wrapped = ((cyclePos % n) + n) % n;
            int idxA = (int) Math.floor(wrapped) % n;
            int idxB = (idxA + 1) % n;
            float frac = wrapped - idxA;
            // Smooth ease inside each morph beat.
            float eased = M3ExpressiveMotion.spatialDefault().getInterpolation(frac);
            M3ExpressiveShapes.ToolbarShapePreset a = SEQUENCE[idxA];
            M3ExpressiveShapes.ToolbarShapePreset b = SEQUENCE[idxB];
            float rA = M3ExpressiveShapes.radiusAt(a, radius, theta, a.restingDepth * 1.15f);
            float rB = M3ExpressiveShapes.radiusAt(b, radius, theta, b.restingDepth * 1.15f);
            return rA + (rB - rA) * eased;
        }

        @Override
        public void draw(Canvas canvas) {
            Rect bounds = getBounds();
            if (bounds.isEmpty()) {
                return;
            }
            float cx = bounds.exactCenterX();
            float cy = bounds.exactCenterY();
            float radius = Math.min(bounds.width(), bounds.height()) * 0.45f;
            path.reset();
            for (int i = 0; i <= PATH_STEPS; i++) {
                double theta = 2.0d * Math.PI * i / PATH_STEPS;
                float r = morphedRadius(cycleProgress, radius, theta);
                float x = cx + (float) (r * Math.cos(theta - Math.PI / 2.0d));
                float y = cy + (float) (r * Math.sin(theta - Math.PI / 2.0d));
                if (i == 0) {
                    path.moveTo(x, y);
                } else {
                    path.lineTo(x, y);
                }
            }
            path.close();

            float rotationDeg = (cycleProgress * 90f) % 360f;
            canvas.save();
            canvas.rotate(rotationDeg, cx, cy);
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

    /**
     * Pure-Java Material 3 Expressive wavy linear progress indicator, matching
     * Compose Material 3 1.5's {@code LinearWavyProgressIndicator}.
     */
    public static final class WavyProgressView extends View {
        private static final long WAVE_PERIOD_MS = 1200L;

        private final Paint activePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint trackPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path wavePath = new Path();
        private float progressFraction = -1f;
        private float wavePhase;
        private ValueAnimator phaseAnimator;

        public WavyProgressView(Context context, int accentColor, int trackColor) {
            super(context);
            float density = context.getResources().getDisplayMetrics().density;
            activePaint.setStyle(Paint.Style.STROKE);
            activePaint.setStrokeCap(Paint.Cap.ROUND);
            activePaint.setStrokeJoin(Paint.Join.ROUND);
            activePaint.setStrokeWidth(3.5f * density);
            activePaint.setColor(accentColor);

            trackPaint.setStyle(Paint.Style.STROKE);
            trackPaint.setStrokeCap(Paint.Cap.ROUND);
            trackPaint.setStrokeWidth(3.5f * density);
            trackPaint.setColor(trackColor);
        }

        /** Sets progress in {@code 0..1}, or negative for indeterminate wavy mode. */
        public void setProgressFraction(float fraction) {
            this.progressFraction = fraction < 0f ? -1f : Math.max(0f, Math.min(1f, fraction));
            invalidate();
        }

        @Override
        protected void onAttachedToWindow() {
            super.onAttachedToWindow();
            startWave();
        }

        @Override
        protected void onDetachedFromWindow() {
            stopWave();
            super.onDetachedFromWindow();
        }

        private void startWave() {
            stopWave();
            if (!M3ExpressiveMotion.shouldAnimate(getContext())) {
                return;
            }
            ValueAnimator anim = ValueAnimator.ofFloat(0f, (float) (2.0d * Math.PI));
            anim.setDuration(WAVE_PERIOD_MS);
            anim.setInterpolator(new LinearInterpolator());
            anim.setRepeatCount(ValueAnimator.INFINITE);
            anim.setRepeatMode(ValueAnimator.RESTART);
            anim.addUpdateListener(animation -> {
                wavePhase = (Float) animation.getAnimatedValue();
                invalidate();
            });
            phaseAnimator = anim;
            anim.start();
        }

        private void stopWave() {
            if (phaseAnimator != null) {
                ValueAnimator running = phaseAnimator;
                phaseAnimator = null;
                running.cancel();
            }
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            int width = getWidth();
            int height = getHeight();
            if (width <= 0 || height <= 0) {
                return;
            }
            float density = getResources().getDisplayMetrics().density;
            float pad = activePaint.getStrokeWidth() * 0.5f + density;
            float usableW = Math.max(1f, width - pad * 2f);
            float cy = height * 0.5f;
            float amp = Math.min(2.6f * density, (height - activePaint.getStrokeWidth()) * 0.4f);
            float wavelength = 22f * density;
            float gap = 6f * density;

            float activeEndX;
            if (progressFraction < 0f) {
                // Indeterminate: gentle full-width traveling wave.
                activeEndX = pad + usableW;
            } else {
                activeEndX = pad + usableW * progressFraction;
                float trackStart = Math.min(pad + usableW, activeEndX + gap);
                if (trackStart < pad + usableW) {
                    canvas.drawLine(trackStart, cy, pad + usableW, cy, trackPaint);
                }
            }

            if (activeEndX > pad + 1f) {
                wavePath.reset();
                float step = Math.max(1.5f, density * 1.5f);
                boolean first = true;
                for (float x = pad; x <= activeEndX; x += step) {
                    float angle = (float) (2.0d * Math.PI * (x - pad) / wavelength) - wavePhase;
                    float y = cy + (float) Math.sin(angle) * amp;
                    if (first) {
                        wavePath.moveTo(x, y);
                        first = false;
                    } else {
                        wavePath.lineTo(x, y);
                    }
                }
                float endAngle = (float) (2.0d * Math.PI * (activeEndX - pad) / wavelength) - wavePhase;
                wavePath.lineTo(activeEndX, cy + (float) Math.sin(endAngle) * amp);
                canvas.drawPath(wavePath, activePaint);
            }
        }
    }
}
