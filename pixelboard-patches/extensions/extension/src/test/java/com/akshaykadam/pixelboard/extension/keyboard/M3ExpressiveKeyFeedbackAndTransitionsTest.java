package com.akshaykadam.pixelboard.extension.keyboard;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class M3ExpressiveKeyFeedbackAndTransitionsTest {

    @Test
    public void roundedRectKeysMorphPillWardOnPress() {
        float minDim = 100f;
        float restRadius = 20f; // 0.20 * minDim (standard rounded key)
        float target = M3ExpressiveKeyFeedback.targetPressedCornerRadius(restRadius, minDim);
        assertEquals(50f, target, 0.01f);
        assertTrue("Rounded-rect key should become rounder on press", target > restRadius);
    }

    @Test
    public void pillKeysAndSuggestionChipsMorphSquarerOnPress() {
        float minDim = 100f;
        float pillRadius = 48f; // 0.48 * minDim (Belka pill / action key / suggestion chip)
        float target = M3ExpressiveKeyFeedback.targetPressedCornerRadius(pillRadius, minDim);
        assertEquals(24f, target, 0.01f);
        assertTrue("Pill key/chip should morph squarer on press", target < pillRadius);
    }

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
        assertTrue("Full-width wave should be ~0.5s", fullWidth >= 470L && fullWidth <= 550L);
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
