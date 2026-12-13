/**
 * PixelBoard - Gboard Enhancement Mod
 *
 * Maintained and customized by Akshay Kadam (@Akshayykadam)
 * Repository: https://github.com/Akshayykadam/PixelBoard
 * Licensed under the GNU General Public License v3.0 (GPLv3)
 */
package com.akshaykadam.pixelboard.extension.keyboard;

import android.graphics.Path;

/**
 * Material 3 Expressive polar shape curves built directly into an Android
 * {@link Path} without Compose dependencies, inspired by MaterialShapes and
 * Expressive Keyboard's shape presets.
 *
 * <p>Every preset supports smooth depth morphing down to {@code 0f} (a perfect
 * circle) and tooth-aligned rotation steps.</p>
 */
public final class M3ExpressiveShapes {
    private static final int PATH_STEPS = 216;
    /** Exponent shaping plump petals with crisper valleys for flower/clover presets. */
    private static final double LOBE_SHARPNESS = 0.55d;

    public enum Profile {
        SINE,
        LOBES,
        CIRCLE
    }

    public enum ToolbarShapePreset {
        COOKIE_12("cookie_12", "Cookie 12 (Sunburst)", Profile.SINE, 12, 0.04f),
        SUNNY_8("sunny_8", "Sunny (8 waves)", Profile.SINE, 8, 0.065f),
        FLOWER_6("flower_6", "Flower (6 petals)", Profile.LOBES, 6, 0.095f),
        CLOVER_4("clover_4", "Clover (4 leaves)", Profile.LOBES, 4, 0.115f),
        COOKIE_7("cookie_7", "Cookie 7", Profile.SINE, 7, 0.055f),
        SOFT_BURST("soft_burst", "Soft Burst", Profile.SINE, 10, 0.085f),
        PUFFY("puffy", "Puffy", Profile.SINE, 4, 0.05f),
        CIRCLE("circle", "Circle", Profile.CIRCLE, 12, 0f);

        public final String id;
        public final String label;
        public final Profile profile;
        public final int waves;
        public final float restingDepth;

        ToolbarShapePreset(String id, String label, Profile profile, int waves, float restingDepth) {
            this.id = id;
            this.label = label;
            this.profile = profile;
            this.waves = waves;
            this.restingDepth = restingDepth;
        }

        public float stepDegrees() {
            return 360f / Math.max(1, waves);
        }

        public float pressedDepth() {
            return restingDepth * 0.5f;
        }

        /**
         * Voice-listening mic keeps a gentler wave (so continuous rotation is visible)
         * unless the preset itself is a plain circle.
         */
        public float voiceListeningDepth() {
            return profile == Profile.CIRCLE ? 0f : restingDepth * 0.72f;
        }

        public static ToolbarShapePreset fromId(String id) {
            if (id != null) {
                for (ToolbarShapePreset preset : values()) {
                    if (preset.id.equals(id)) {
                        return preset;
                    }
                }
            }
            return COOKIE_12;
        }

        public static String[] allIds() {
            ToolbarShapePreset[] presets = values();
            String[] ids = new String[presets.length];
            for (int i = 0; i < presets.length; i++) {
                ids[i] = presets[i].id;
            }
            return ids;
        }

        public static String[] allLabels() {
            ToolbarShapePreset[] presets = values();
            String[] labels = new String[presets.length];
            for (int i = 0; i < presets.length; i++) {
                labels[i] = presets[i].label;
            }
            return labels;
        }
    }

    private M3ExpressiveShapes() {
    }

    /**
     * Radius at polar angle {@code theta} for the given preset and depth.
     * Peaks always touch {@code radius}; valleys dip by {@code 2 * depth * radius}.
     * At {@code depth <= 0} or {@link Profile#CIRCLE}, returns {@code radius}.
     */
    public static float radiusAt(ToolbarShapePreset preset, float radius, double theta, float depth) {
        if (preset == null || preset.profile == Profile.CIRCLE || depth <= 0f) {
            return radius;
        }
        double clampedDepth = Math.min(0.24d, Math.max(0.0d, depth));
        double wave = Math.cos(preset.waves * theta);
        if (preset.profile == Profile.LOBES) {
            // Plump rounded lobes with tighter valleys, matching M3 Flower & Clover shapes.
            double u = 0.5d * (1.0d + wave);
            double shaped = Math.pow(Math.max(0.0d, u), LOBE_SHARPNESS);
            return (float) (radius * (1.0d - 2.0d * clampedDepth * (1.0d - shaped)));
        }
        return (float) (radius * (1.0d - clampedDepth + clampedDepth * wave));
    }

    public static void buildPath(Path path, ToolbarShapePreset preset,
            float centerX, float centerY, float radius, float depth) {
        ToolbarShapePreset resolved = preset != null ? preset : ToolbarShapePreset.COOKIE_12;
        path.reset();
        for (int i = 0; i <= PATH_STEPS; i++) {
            double theta = 2.0d * Math.PI * i / PATH_STEPS;
            float r = radiusAt(resolved, radius, theta, depth);
            float x = centerX + (float) (r * Math.cos(theta - Math.PI / 2.0d));
            float y = centerY + (float) (r * Math.sin(theta - Math.PI / 2.0d));
            if (i == 0) {
                path.moveTo(x, y);
            } else {
                path.lineTo(x, y);
            }
        }
        path.close();
    }

    /**
     * Next angle aligned to a tooth of {@code preset}, strictly ahead of {@code currentDeg}.
     */
    public static float nextAlignedRotation(ToolbarShapePreset preset, float currentDeg) {
        float step = (preset != null ? preset : ToolbarShapePreset.COOKIE_12).stepDegrees();
        return (float) (Math.ceil((currentDeg + 1.0f) / step) * step);
    }

    /**
     * Nearest angle aligned to a tooth of {@code preset} (used when settling out of
     * continuous voice rotation so it takes the shortest spring path).
     */
    public static float nearestAlignedRotation(ToolbarShapePreset preset, float currentDeg) {
        float step = (preset != null ? preset : ToolbarShapePreset.COOKIE_12).stepDegrees();
        return Math.round(currentDeg / step) * step;
    }
}
