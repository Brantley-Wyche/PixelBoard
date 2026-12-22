package com.akshaykadam.pixelboard.extension.keyboard;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertSame;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.DrawableWrapper;
import android.graphics.drawable.GradientDrawable;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public final class KeyboardThemeColorsSamplingTest {
    private static final class CountingCallback implements Drawable.Callback {
        int invalidations;

        @Override
        public void invalidateDrawable(Drawable who) {
            invalidations++;
        }

        @Override
        public void scheduleDrawable(Drawable who, Runnable what, long when) {
        }

        @Override
        public void unscheduleDrawable(Drawable who, Runnable what) {
        }
    }

    /** Like Gboard's TranslucentKeytopDrawable: a resize makes the next draw rebuild the shape. */
    private static final class Keytop extends DrawableWrapper {
        private final GradientDrawable shape;
        private boolean outdated = true;

        Keytop(int color) {
            super(new GradientDrawable());
            shape = (GradientDrawable) getDrawable();
            shape.setColor(color);
        }

        @Override
        protected void onBoundsChange(Rect bounds) {
            super.onBoundsChange(bounds);
            outdated = true;
        }

        @Override
        public void draw(Canvas canvas) {
            if (outdated) {
                outdated = false;
                shape.setCornerRadius(getBounds().height() / 2f);
            }
            super.draw(canvas);
        }
    }

    /** Sampling runs before every frame, so requesting another one redraws the keyboard forever. */
    @Test
    public void samplingAKeycapDoesNotRequestAnotherFrame() {
        Keytop keycap = new Keytop(0xFF5B2E91);
        keycap.setBounds(0, 0, 173, 152);
        CountingCallback host = new CountingCallback();
        keycap.setCallback(host);
        Canvas screen = new Canvas(Bitmap.createBitmap(173, 152, Bitmap.Config.ARGB_8888));
        keycap.draw(screen);
        host.invalidations = 0;

        assertEquals(0xFF5B2E91, KeyboardThemeColors.sampleDrawableColor(keycap, 0));
        keycap.draw(screen);

        assertEquals(0, host.invalidations);
        assertSame(host, keycap.getCallback());
        assertEquals(new Rect(0, 0, 173, 152), keycap.getBounds());
    }

    @Test
    public void samplesOffsetAndNotYetLaidOutDrawables() {
        Keytop offset = new Keytop(0xFF5B2E91);
        offset.setBounds(400, 300, 573, 452);
        assertEquals(0xFF5B2E91, KeyboardThemeColors.sampleDrawableColor(offset, 0));

        Keytop unsized = new Keytop(0xFF5B2E91);
        assertEquals(0xFF5B2E91, KeyboardThemeColors.sampleDrawableColor(unsized, 0));
        assertEquals(new Rect(), unsized.getBounds());
    }
}
