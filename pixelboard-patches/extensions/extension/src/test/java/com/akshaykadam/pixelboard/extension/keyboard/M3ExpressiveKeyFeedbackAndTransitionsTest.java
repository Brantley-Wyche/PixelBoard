package com.akshaykadam.pixelboard.extension.keyboard;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class M3ExpressiveKeyFeedbackAndTransitionsTest {

    @Test
    public void centerTransitionStartsCenterBeforeCorners() {
        float center = M3ExpressiveKeyTransitions.staggerStart(
                M3ExpressiveKeyTransitions.LayoutTransitionPreset.CENTER, 0.5f, 0.5f);
        float corner = M3ExpressiveKeyTransitions.staggerStart(
                M3ExpressiveKeyTransitions.LayoutTransitionPreset.CENTER, 0f, 0f);
        assertTrue("Center should reveal before corners", center < corner);
    }

    @Test
    public void waveTransitionMovesTopLeftToBottomRight() {
        float topLeft = M3ExpressiveKeyTransitions.staggerStart(
                M3ExpressiveKeyTransitions.LayoutTransitionPreset.WAVE_SCALE, 0f, 0f);
        float bottomRight = M3ExpressiveKeyTransitions.staggerStart(
                M3ExpressiveKeyTransitions.LayoutTransitionPreset.WAVE_SCALE, 1f, 1f);
        assertTrue("Top-left should reveal before bottom-right", topLeft < bottomRight);
    }

    @Test
    public void foldTransitionStartsBottomRowBeforeTopRow() {
        float bottom = M3ExpressiveKeyTransitions.staggerStart(
                M3ExpressiveKeyTransitions.LayoutTransitionPreset.FOLD, 1f, 0.5f);
        float top = M3ExpressiveKeyTransitions.staggerStart(
                M3ExpressiveKeyTransitions.LayoutTransitionPreset.FOLD, 0f, 0.5f);
        assertTrue("Bottom row should fold in first", bottom < top);
    }

    @Test
    public void allStaggeredPresetsFinishWithinMasterTimeline() {
        for (M3ExpressiveKeyTransitions.LayoutTransitionPreset preset
                : M3ExpressiveKeyTransitions.LayoutTransitionPreset.values()) {
            if (!preset.staggered) {
                continue;
            }
            for (float r = 0f; r <= 1.001f; r += 0.25f) {
                for (float c = 0f; c <= 1.001f; c += 0.25f) {
                    float start = M3ExpressiveKeyTransitions.staggerStart(preset, r, c);
                    assertTrue(preset.id + " start out of bounds: " + start,
                            start >= 0f && start <= 0.56f);
                    assertEquals(preset.id + " must complete by t=1",
                            1.0f, M3ExpressiveKeyTransitions.localProgress(1.0f, start), 0.0001f);
                }
            }
        }
    }

    @Test
    public void oneHandedModeAddsExtraPacingToStaggeredTransitions() {
        M3ExpressiveKeyTransitions.LayoutTransitionPreset wave =
                M3ExpressiveKeyTransitions.LayoutTransitionPreset.WAVE_SCALE;
        long fullWidth = M3ExpressiveKeyTransitions.effectiveDurationMs(wave, false);
        long oneHanded = M3ExpressiveKeyTransitions.effectiveDurationMs(wave, true);
        assertTrue("Full-width wave should be ~0.4s", fullWidth >= 370L && fullWidth <= 450L);
        assertEquals(fullWidth + M3ExpressiveKeyTransitions.ONE_HANDED_EXTRA_MS, oneHanded);
    }

    @Test
    public void popupShapeOnlyTargetsCompactSingleItemPopups() {
        assertEquals(M3ExpressivePopupMotion.PopupAnimPreset.POP,
                M3ExpressivePopupMotion.PopupAnimPreset.fromId("unknown"));
        assertEquals(M3ExpressivePopupMotion.PopupAnimPreset.ZOOM,
                M3ExpressivePopupMotion.PopupAnimPreset.fromId("zoom"));

        assertTrue(M3ExpressivePopupMotion.isSingleItemPopupDimensions(1, 120, 140));
        assertTrue(!M3ExpressivePopupMotion.isSingleItemPopupDimensions(2, 120, 140));
        assertTrue(!M3ExpressivePopupMotion.isSingleItemPopupDimensions(1, 420, 120));
        assertTrue(!M3ExpressivePopupMotion.isSingleItemPopupDimensions(0, 120, 140));
    }
}
