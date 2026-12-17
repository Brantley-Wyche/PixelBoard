package com.akshaykadam.pixelboard.extension.keyboard;

import org.junit.Assert;
import org.junit.Test;

public class GboardExpressiveLookRuntimeTest {

    @Test
    public void sunburstPeaksTouchTheRadius() {
        Assert.assertEquals(50f, GboardExpressiveLookRuntime.sunburstRadius(50f, 0), 0.001f);
        Assert.assertEquals(50f, GboardExpressiveLookRuntime.sunburstRadius(
                50f, 2 * Math.PI / GboardExpressiveLookRuntime.SUNBURST_WAVES), 0.001f);
    }

    @Test
    public void sunburstValleysAreGentle() {
        double valley = Math.PI / GboardExpressiveLookRuntime.SUNBURST_WAVES;
        float expected = 50f * (1 - 2 * GboardExpressiveLookRuntime.SUNBURST_DEPTH);
        Assert.assertEquals(expected, GboardExpressiveLookRuntime.sunburstRadius(50f, valley), 0.001f);
        Assert.assertTrue(expected > 44f);
    }

    @Test
    public void activeToolbarKeysMorphIntoACircle() {
        // Gboard marks the open menu key and the dictating mic key as activated.
        Assert.assertEquals(0f, GboardExpressiveLookRuntime.sunburstTargetDepth(false, true), 0.0001f);
        Assert.assertEquals(0f, GboardExpressiveLookRuntime.sunburstTargetDepth(true, true), 0.0001f);
        Assert.assertEquals(1f, GboardExpressiveLookRuntime.sunburstTargetScale(false, true), 0.0001f);
    }

    @Test
    public void restingToolbarKeysStaySunbursts() {
        Assert.assertEquals(GboardExpressiveLookRuntime.SUNBURST_DEPTH,
                GboardExpressiveLookRuntime.sunburstTargetDepth(false, false), 0.0001f);
        Assert.assertEquals(1f, GboardExpressiveLookRuntime.sunburstTargetScale(false, false), 0.0001f);
    }

    @Test
    public void pressingSquishesTheShapeAndSoftensItTowardACircle() {
        float pressedDepth = GboardExpressiveLookRuntime.sunburstTargetDepth(true, false);
        Assert.assertTrue(pressedDepth > 0f);
        Assert.assertTrue(pressedDepth < GboardExpressiveLookRuntime.SUNBURST_DEPTH);
        Assert.assertTrue(GboardExpressiveLookRuntime.sunburstTargetScale(true, false) < 1f);
        Assert.assertTrue(GboardExpressiveLookRuntime.sunburstTargetScale(true, true) < 1f);
    }

    @Test
    public void flatDepthDrawsAPerfectCircle() {
        for (int i = 0; i < 24; i++) {
            double theta = 2 * Math.PI * i / 24;
            Assert.assertEquals(50f, GboardExpressiveLookRuntime.sunburstRadius(50f, theta, 0f), 0.001f);
        }
    }

    @Test
    public void toolbarTopSpacingOnlyAppliesToTheSunburstToolbarRow() {
        int spacing = GboardExpressiveLookRuntime.TOOLBAR_TOP_SPACING_DP;
        Assert.assertEquals(spacing, GboardExpressiveLookRuntime.toolbarTopSpacingDp(true, true));
        // Non-English candidate strips reuse the header without sunburst buttons and must keep the same top spacing.
        Assert.assertEquals(spacing, GboardExpressiveLookRuntime.toolbarTopSpacingDp(true, false, true));
        // Emoji / GIF headers reuse the same holder with neither sunburst keys nor candidates.
        Assert.assertEquals(0, GboardExpressiveLookRuntime.toolbarTopSpacingDp(true, false));
        Assert.assertEquals(0, GboardExpressiveLookRuntime.toolbarTopSpacingDp(true, false, false));
        // Emoji row shown above the toolbar.
        Assert.assertEquals(0, GboardExpressiveLookRuntime.toolbarTopSpacingDp(false, true));
        Assert.assertEquals(0, GboardExpressiveLookRuntime.toolbarTopSpacingDp(false, false, true));
    }

    @Test
    public void toolbarSideSpacingAndIconScaleApplyToSunburstToolbar() {
        Assert.assertEquals(
                GboardExpressiveLookRuntime.TOOLBAR_SIDE_SPACING_DP,
                GboardExpressiveLookRuntime.toolbarSideSpacingDp(true));
        Assert.assertEquals(0, GboardExpressiveLookRuntime.toolbarSideSpacingDp(true, true));
        Assert.assertEquals(0, GboardExpressiveLookRuntime.toolbarSideSpacingDp(false));
        Assert.assertTrue(GboardExpressiveLookRuntime.TOOLBAR_ACCESS_POINT_ICON_SCALE > 1.0f);
    }

    @Test
    public void oneHandedResizeStartTransformsBridgeOldBoundsIntoNewBounds() {
        float[] toOneHanded = GboardExpressiveLookRuntime.computeResizeStartTransforms(
                0, 1200, 1080, 1800,
                220, 1260, 1080, 1800);
        Assert.assertNotNull(toOneHanded);
        Assert.assertEquals(1080f / 860f, toOneHanded[0], 0.001f);
        Assert.assertEquals(600f / 540f, toOneHanded[1], 0.001f);
        Assert.assertEquals(540f - 650f, toOneHanded[2], 0.001f);
        Assert.assertEquals(1500f - 1530f, toOneHanded[3], 0.001f);

        float[] toFullWidth = GboardExpressiveLookRuntime.computeResizeStartTransforms(
                220, 1260, 1080, 1800,
                0, 1200, 1080, 1800);
        Assert.assertNotNull(toFullWidth);
        Assert.assertEquals(860f / 1080f, toFullWidth[0], 0.001f);
        Assert.assertEquals(650f - 540f, toFullWidth[2], 0.001f);
    }

    @Test
    public void keyboardEntranceSlideSkipsViewsGboardHasTransformed() {
        Assert.assertTrue(GboardExpressiveLookRuntime.canSlideKeyboardEntrance(1f, 1f, 0f, 0f));
        // One-handed mode shrinks and shifts the keyboard view.
        Assert.assertFalse(GboardExpressiveLookRuntime.canSlideKeyboardEntrance(0.8f, 0.8f, 0f, 0f));
        Assert.assertFalse(GboardExpressiveLookRuntime.canSlideKeyboardEntrance(1f, 1f, 120f, 0f));
        Assert.assertFalse(GboardExpressiveLookRuntime.canSlideKeyboardEntrance(1f, 1f, 0f, 40f));
    }

    @Test
    public void sunburstFitsInsideTheKey() {
        Assert.assertTrue(GboardExpressiveLookRuntime.SUNBURST_SCALE > 0.5f);
        Assert.assertTrue(GboardExpressiveLookRuntime.SUNBURST_SCALE < 1f);
    }

    @Test
    public void voiceRotatingMicKeepsVisibleWaveWhileMenuBecomesCircle() {
        M3ExpressiveShapes.ToolbarShapePreset flower = M3ExpressiveShapes.ToolbarShapePreset.FLOWER_6;
        float menuActiveDepth = GboardExpressiveLookRuntime.shapeTargetDepth(flower, false, true, false);
        float micListeningDepth = GboardExpressiveLookRuntime.shapeTargetDepth(flower, false, true, true);
        Assert.assertEquals(0f, menuActiveDepth, 0.0001f);
        Assert.assertTrue("Listening mic should keep visible petals to spin",
                micListeningDepth > 0f && micListeningDepth < flower.restingDepth);
    }

    @Test
    public void expressiveShapesTouchOuterRadiusAtPeaksAndMatchCircleAtZeroDepth() {
        for (M3ExpressiveShapes.ToolbarShapePreset preset : M3ExpressiveShapes.ToolbarShapePreset.values()) {
            Assert.assertEquals(preset.id, 50f,
                    M3ExpressiveShapes.radiusAt(preset, 50f, 0.0d, preset.restingDepth), 0.001f);
            Assert.assertEquals(preset.id, 50f,
                    M3ExpressiveShapes.radiusAt(preset, 50f, Math.PI / preset.waves, 0f), 0.001f);
            if (preset.profile != M3ExpressiveShapes.Profile.CIRCLE) {
                float valley = M3ExpressiveShapes.radiusAt(
                        preset, 50f, Math.PI / preset.waves, preset.restingDepth);
                Assert.assertTrue("Expected valley below radius for " + preset.id, valley < 50f);
            }
        }
    }

    @Test
    public void nearestAlignedRotationChoosesShortestToothPath() {
        M3ExpressiveShapes.ToolbarShapePreset clover = M3ExpressiveShapes.ToolbarShapePreset.CLOVER_4;
        Assert.assertEquals(90f, clover.stepDegrees(), 0.001f);
        Assert.assertEquals(90f, M3ExpressiveShapes.nearestAlignedRotation(clover, 82f), 0.001f);
        Assert.assertEquals(0f, M3ExpressiveShapes.nearestAlignedRotation(clover, 15f), 0.001f);
    }

    @Test
    public void headerSunburstIsFifteenPercentWiderAndFitsInsideTheKey() {
        Assert.assertEquals(36.8f, GboardExpressiveLookRuntime.sunburstDiameter(40, 1f, false), 0.001f);
        Assert.assertEquals(32f, GboardExpressiveLookRuntime.sunburstDiameter(40, 1f, true), 0.001f);
    }

    @Test
    public void headerSunburstStopsGrowingAboveTheStockCircleSize() {
        Assert.assertEquals(39.1f, GboardExpressiveLookRuntime.sunburstDiameter(60, 1f, false), 0.001f);
        Assert.assertEquals(78.2f, GboardExpressiveLookRuntime.sunburstDiameter(120, 2f, false), 0.001f);
        Assert.assertEquals(48f, GboardExpressiveLookRuntime.sunburstDiameter(60, 1f, true), 0.001f);
    }
}
