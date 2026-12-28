package com.akshaykadam.pixelboard.extension.keyboard;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;

import android.app.Activity;
import android.view.View;
import android.widget.FrameLayout;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowLooper;

import java.util.concurrent.TimeUnit;

/**
 * Mirrors Gboard's view tree with the bounds measured on a 1272px wide phone. In
 * one-handed mode Gboard lays the key area out at 1272px and scales it by 0.801
 * into a 1019px column, so animating that view's scale to 1 pushes keys off screen.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, qualifiers = "w1272dp-h2631dp-mdpi")
public final class OneHandedResizeTest {
    private static final float ONE_HANDED_SCALE = 0.801f;

    private final Activity activity = Robolectric.buildActivity(Activity.class).setup().get();
    private final FrameLayout keyboardHolder = new FrameLayout(activity);
    private final FrameLayout toolbarHolder = new FrameLayout(activity);
    private final FrameLayout toolbarView = new FrameLayout(activity);
    private final FrameLayout bodyHolder = new FrameLayout(activity);
    private final FrameLayout bodyView = new FrameLayout(activity);

    @Before
    public void attachKeyboard() {
        keyboardHolder.addView(toolbarHolder);
        toolbarHolder.addView(toolbarView);
        keyboardHolder.addView(bodyHolder);
        bodyHolder.addView(bodyView);
        layoutFullWidth();
        activity.setContentView(keyboardHolder);
        ShadowLooper.idleMainLooper();
        assertEquals(1272, keyboardHolder.getWidth());
    }

    private static void place(View view, int left, int top, int width, int height) {
        FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(width, height);
        params.leftMargin = left;
        params.topMargin = top;
        view.setLayoutParams(params);
    }

    private void layoutFullWidth() {
        place(keyboardHolder, 0, 1433, 1272, 1044);
        place(toolbarHolder, 0, 151, 1272, 154);
        place(toolbarView, 0, 0, 1272, 154);
        place(bodyHolder, 0, 305, 1272, 739);
        place(bodyView, 0, 0, 1272, 739);
        bodyView.setScaleX(1f);
        bodyView.setScaleY(1f);
    }

    private void layoutOneHanded() {
        place(keyboardHolder, 239, 1499, 1019, 978);
        place(toolbarHolder, 0, 135, 1019, 137);
        place(toolbarView, 0, 0, 1139, 154);
        place(bodyHolder, 0, 272, 1019, 706);
        place(bodyView, 0, 0, 1272, 882);
        bodyView.setScaleX(ONE_HANDED_SCALE);
        bodyView.setScaleY(ONE_HANDED_SCALE);
    }

    private void keyboardViewShown() {
        GboardExpressiveLookRuntime.maybeSmoothOneHandedResize(
                bodyView.getRootView(), bodyView, toolbarHolder);
    }

    private void assertAtRestInOneHandedMode() {
        ShadowLooper.idleMainLooper(2, TimeUnit.SECONDS);
        assertEquals(1019, keyboardHolder.getWidth());
        assertEquals(ONE_HANDED_SCALE, bodyView.getScaleX(), 0.0001f);
        assertEquals(ONE_HANDED_SCALE, bodyView.getScaleY(), 0.0001f);
        assertEquals(1f, keyboardHolder.getScaleX(), 0.0001f);
        assertEquals(1f, keyboardHolder.getScaleY(), 0.0001f);
        assertEquals(0f, keyboardHolder.getTranslationX(), 0.0001f);
        assertEquals(0f, keyboardHolder.getTranslationY(), 0.0001f);
    }

    @Test
    public void resizeAnimatesTheHolderAndNeverAViewGboardScales() {
        layoutOneHanded();
        ShadowLooper.idleMainLooper();

        assertSame(keyboardHolder,
                GboardExpressiveLookRuntime.findResizeSurface(bodyView, toolbarHolder));
        assertSame(keyboardHolder,
                GboardExpressiveLookRuntime.findResizeSurface(toolbarView, toolbarHolder));
    }

    @Test
    public void resizeIsSkippedWithoutASharedHolder() {
        assertNull(GboardExpressiveLookRuntime.findResizeSurface(bodyView, null));
        assertNull(GboardExpressiveLookRuntime.findResizeSurface(new View(activity), toolbarHolder));
    }

    @Test
    public void switchingModesQuicklyKeepsTheOneHandedScale() {
        keyboardViewShown();
        layoutOneHanded();
        ShadowLooper.idleMainLooper();
        keyboardViewShown();

        assertAtRestInOneHandedMode();
    }

    @Test
    public void togglingBackAndForthMidAnimationSettlesInOneHandedMode() {
        keyboardViewShown();
        for (int i = 0; i < 3; i++) {
            layoutOneHanded();
            ShadowLooper.idleMainLooper(60, TimeUnit.MILLISECONDS);
            keyboardViewShown();
            layoutFullWidth();
            ShadowLooper.idleMainLooper(60, TimeUnit.MILLISECONDS);
            keyboardViewShown();
        }
        layoutOneHanded();
        ShadowLooper.idleMainLooper();
        keyboardViewShown();

        assertAtRestInOneHandedMode();
    }
}
