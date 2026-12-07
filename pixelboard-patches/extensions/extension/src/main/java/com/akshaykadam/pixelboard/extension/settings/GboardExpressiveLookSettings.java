/**
 * PixelBoard - Gboard Enhancement Mod
 *
 * Maintained and customized by Akshay Kadam (@Akshayykadam)
 * Repository: https://github.com/Akshayykadam/PixelBoard
 * Licensed under the GNU General Public License v3.0 (GPLv3)
 */
package com.akshaykadam.pixelboard.extension.settings;

import android.content.Context;
import android.content.SharedPreferences;

/**
 * Settings helper for the Material 3 Expressive keyboard look & motion (issue #133).
 *
 * <p>When enabled, the {@code GboardAiWritingToolsRuntime} flag override hook
 * turns on Gboard's native top-rounded keyboard module and rounded (Belka) keycaps
 * ({@code top_rounded_keyboard}, {@code always_top_rounded_keyboard_for_debug},
 * {@code top_rounded_keyboard_radius}, and {@code GboardRoundedKeysSettings} flags).
 * That module's per-view callback is also where {@code GboardExpressiveLookRuntime}
 * applies the toolbar shapes, key-press physics, corner morphing, staggered layout
 * transitions, and hides the hairline above the rounded top.</p>
 */
public final class GboardExpressiveLookSettings {
    public static final String PREF_KEY_ENABLED = "expressive_look_enabled";
    public static final boolean DEFAULT_ENABLED = true;

    public static final String PREF_KEY_KEY_PRESS_STYLE = "expressive_key_press_style";
    public static final String DEFAULT_KEY_PRESS_STYLE = "m3_scale";

    public static final String PREF_KEY_KEY_SHAPE_MORPH = "expressive_key_shape_morph";
    public static final boolean DEFAULT_KEY_SHAPE_MORPH = true;

    public static final String PREF_KEY_LAYOUT_TRANSITION = "expressive_layout_transition";
    public static final String DEFAULT_LAYOUT_TRANSITION = "wave_scale";

    public static final String PREF_KEY_TOOLBAR_SHAPE = "expressive_toolbar_shape";
    public static final String DEFAULT_TOOLBAR_SHAPE = "cookie_12";

    public static final String PREF_KEY_VOICE_ROTATION = "expressive_voice_rotation";
    public static final boolean DEFAULT_VOICE_ROTATION = true;

    public static final String PREF_KEY_POPUP_ANIM_STYLE = "expressive_popup_anim_style";
    public static final String DEFAULT_POPUP_ANIM_STYLE = "pop";

    public static final String PREF_KEY_POPUP_SHAPE = "expressive_popup_shape";
    public static final boolean DEFAULT_POPUP_SHAPE = true;

    public static final String FLAG_TOP_ROUNDED_KEYBOARD = "top_rounded_keyboard";
    public static final String FLAG_ALWAYS_TOP_ROUNDED_KEYBOARD =
            "always_top_rounded_keyboard_for_debug";
    public static final String FLAG_TOP_ROUNDED_KEYBOARD_RADIUS = "top_rounded_keyboard_radius";

    /** Material 3 extra-large corner, in dp. Gboard's own default is 20. */
    public static final double TOP_CORNER_RADIUS_DP = 28.0d;

    private static volatile Boolean cachedEnabled;
    private static volatile String cachedKeyPressStyle;
    private static volatile Boolean cachedKeyShapeMorph;
    private static volatile String cachedLayoutTransition;
    private static volatile String cachedToolbarShape;
    private static volatile Boolean cachedVoiceRotation;
    private static volatile String cachedPopupAnimStyle;
    private static volatile Boolean cachedPopupShape;

    private GboardExpressiveLookSettings() {
    }

    public static SharedPreferences preferences(Context context) {
        return GboardPatchesSettings.preferences(context);
    }

    public static boolean readEnabled(SharedPreferences preferences) {
        if (preferences == null) {
            return DEFAULT_ENABLED;
        }
        return preferences.getBoolean(PREF_KEY_ENABLED, DEFAULT_ENABLED);
    }

    public static String readKeyPressStyle(SharedPreferences preferences) {
        if (preferences == null) {
            return DEFAULT_KEY_PRESS_STYLE;
        }
        String value = preferences.getString(PREF_KEY_KEY_PRESS_STYLE, DEFAULT_KEY_PRESS_STYLE);
        return value != null && !value.isEmpty() ? value : DEFAULT_KEY_PRESS_STYLE;
    }

    public static boolean readKeyShapeMorph(SharedPreferences preferences) {
        if (preferences == null) {
            return DEFAULT_KEY_SHAPE_MORPH;
        }
        return preferences.getBoolean(PREF_KEY_KEY_SHAPE_MORPH, DEFAULT_KEY_SHAPE_MORPH);
    }

    public static String readLayoutTransition(SharedPreferences preferences) {
        if (preferences == null) {
            return DEFAULT_LAYOUT_TRANSITION;
        }
        String value = preferences.getString(PREF_KEY_LAYOUT_TRANSITION, DEFAULT_LAYOUT_TRANSITION);
        return value != null && !value.isEmpty() ? value : DEFAULT_LAYOUT_TRANSITION;
    }

    public static String readToolbarShape(SharedPreferences preferences) {
        if (preferences == null) {
            return DEFAULT_TOOLBAR_SHAPE;
        }
        String value = preferences.getString(PREF_KEY_TOOLBAR_SHAPE, DEFAULT_TOOLBAR_SHAPE);
        return value != null && !value.isEmpty() ? value : DEFAULT_TOOLBAR_SHAPE;
    }

    public static boolean readVoiceRotation(SharedPreferences preferences) {
        if (preferences == null) {
            return DEFAULT_VOICE_ROTATION;
        }
        return preferences.getBoolean(PREF_KEY_VOICE_ROTATION, DEFAULT_VOICE_ROTATION);
    }

    public static String readPopupAnimStyle(SharedPreferences preferences) {
        if (preferences == null) {
            return DEFAULT_POPUP_ANIM_STYLE;
        }
        String value = preferences.getString(PREF_KEY_POPUP_ANIM_STYLE, DEFAULT_POPUP_ANIM_STYLE);
        return value != null && !value.isEmpty() ? value : DEFAULT_POPUP_ANIM_STYLE;
    }

    public static boolean readPopupShape(SharedPreferences preferences) {
        if (preferences == null) {
            return DEFAULT_POPUP_SHAPE;
        }
        return preferences.getBoolean(PREF_KEY_POPUP_SHAPE, DEFAULT_POPUP_SHAPE);
    }

    public static void ensureDefaults(Context context, SharedPreferences preferences) {
        if (preferences == null) {
            return;
        }
        SharedPreferences.Editor editor = null;
        if (!preferences.contains(PREF_KEY_ENABLED)) {
            editor = preferences.edit();
            editor.putBoolean(PREF_KEY_ENABLED, DEFAULT_ENABLED);
        }
        if (!preferences.contains(PREF_KEY_KEY_PRESS_STYLE)) {
            if (editor == null) {
                editor = preferences.edit();
            }
            editor.putString(PREF_KEY_KEY_PRESS_STYLE, DEFAULT_KEY_PRESS_STYLE);
        }
        if (!preferences.contains(PREF_KEY_KEY_SHAPE_MORPH)) {
            if (editor == null) {
                editor = preferences.edit();
            }
            editor.putBoolean(PREF_KEY_KEY_SHAPE_MORPH, DEFAULT_KEY_SHAPE_MORPH);
        }
        if (!preferences.contains(PREF_KEY_LAYOUT_TRANSITION)) {
            if (editor == null) {
                editor = preferences.edit();
            }
            editor.putString(PREF_KEY_LAYOUT_TRANSITION, DEFAULT_LAYOUT_TRANSITION);
        }
        if (!preferences.contains(PREF_KEY_TOOLBAR_SHAPE)) {
            if (editor == null) {
                editor = preferences.edit();
            }
            editor.putString(PREF_KEY_TOOLBAR_SHAPE, DEFAULT_TOOLBAR_SHAPE);
        }
        if (!preferences.contains(PREF_KEY_VOICE_ROTATION)) {
            if (editor == null) {
                editor = preferences.edit();
            }
            editor.putBoolean(PREF_KEY_VOICE_ROTATION, DEFAULT_VOICE_ROTATION);
        }
        if (!preferences.contains(PREF_KEY_POPUP_ANIM_STYLE)) {
            if (editor == null) {
                editor = preferences.edit();
            }
            editor.putString(PREF_KEY_POPUP_ANIM_STYLE, DEFAULT_POPUP_ANIM_STYLE);
        }
        if (!preferences.contains(PREF_KEY_POPUP_SHAPE)) {
            if (editor == null) {
                editor = preferences.edit();
            }
            editor.putBoolean(PREF_KEY_POPUP_SHAPE, DEFAULT_POPUP_SHAPE);
        }
        if (editor != null) {
            editor.apply();
        }
    }

    public static void ensureDefaults(SharedPreferences preferences) {
        ensureDefaults(null, preferences);
    }

    public static boolean isEnabled(Context context) {
        Boolean cached = cachedEnabled;
        if (cached != null) {
            return cached.booleanValue();
        }
        if (context == null) {
            return DEFAULT_ENABLED;
        }
        try {
            SharedPreferences prefs = preferences(context);
            boolean enabled = readEnabled(prefs);
            if (prefs != null) {
                GboardRoundedKeysSettings.applyToGboardPreferences(context, enabled);
                cachedEnabled = Boolean.valueOf(enabled);
            }
            return enabled;
        } catch (Throwable throwable) {
            return DEFAULT_ENABLED;
        }
    }

    public static String getKeyPressStyle(Context context) {
        String cached = cachedKeyPressStyle;
        if (cached != null) {
            return cached;
        }
        if (context == null) {
            return DEFAULT_KEY_PRESS_STYLE;
        }
        try {
            String value = readKeyPressStyle(preferences(context));
            cachedKeyPressStyle = value;
            return value;
        } catch (Throwable throwable) {
            return DEFAULT_KEY_PRESS_STYLE;
        }
    }

    public static boolean isKeyShapeMorphEnabled(Context context) {
        Boolean cached = cachedKeyShapeMorph;
        if (cached != null) {
            return cached.booleanValue();
        }
        if (context == null) {
            return DEFAULT_KEY_SHAPE_MORPH;
        }
        try {
            boolean enabled = readKeyShapeMorph(preferences(context));
            cachedKeyShapeMorph = Boolean.valueOf(enabled);
            return enabled;
        } catch (Throwable throwable) {
            return DEFAULT_KEY_SHAPE_MORPH;
        }
    }

    public static String getLayoutTransition(Context context) {
        String cached = cachedLayoutTransition;
        if (cached != null) {
            return cached;
        }
        if (context == null) {
            return DEFAULT_LAYOUT_TRANSITION;
        }
        try {
            String value = readLayoutTransition(preferences(context));
            cachedLayoutTransition = value;
            return value;
        } catch (Throwable throwable) {
            return DEFAULT_LAYOUT_TRANSITION;
        }
    }

    public static String getToolbarShape(Context context) {
        String cached = cachedToolbarShape;
        if (cached != null) {
            return cached;
        }
        if (context == null) {
            return DEFAULT_TOOLBAR_SHAPE;
        }
        try {
            String value = readToolbarShape(preferences(context));
            cachedToolbarShape = value;
            return value;
        } catch (Throwable throwable) {
            return DEFAULT_TOOLBAR_SHAPE;
        }
    }

    public static boolean isVoiceRotationEnabled(Context context) {
        Boolean cached = cachedVoiceRotation;
        if (cached != null) {
            return cached.booleanValue();
        }
        if (context == null) {
            return DEFAULT_VOICE_ROTATION;
        }
        try {
            boolean enabled = readVoiceRotation(preferences(context));
            cachedVoiceRotation = Boolean.valueOf(enabled);
            return enabled;
        } catch (Throwable throwable) {
            return DEFAULT_VOICE_ROTATION;
        }
    }

    public static String getPopupAnimStyle(Context context) {
        String cached = cachedPopupAnimStyle;
        if (cached != null) {
            return cached;
        }
        if (context == null) {
            return DEFAULT_POPUP_ANIM_STYLE;
        }
        try {
            String value = readPopupAnimStyle(preferences(context));
            cachedPopupAnimStyle = value;
            return value;
        } catch (Throwable throwable) {
            return DEFAULT_POPUP_ANIM_STYLE;
        }
    }

    public static boolean isPopupShapeEnabled(Context context) {
        Boolean cached = cachedPopupShape;
        if (cached != null) {
            return cached.booleanValue();
        }
        if (context == null) {
            return DEFAULT_POPUP_SHAPE;
        }
        try {
            boolean enabled = readPopupShape(preferences(context));
            cachedPopupShape = Boolean.valueOf(enabled);
            return enabled;
        } catch (Throwable throwable) {
            return DEFAULT_POPUP_SHAPE;
        }
    }

    public static void invalidateCache() {
        cachedEnabled = null;
        cachedKeyPressStyle = null;
        cachedKeyShapeMorph = null;
        cachedLayoutTransition = null;
        cachedToolbarShape = null;
        cachedVoiceRotation = null;
        cachedPopupAnimStyle = null;
        cachedPopupShape = null;
    }

    public static boolean writeEnabled(SharedPreferences preferences, boolean enabled) {
        if (preferences == null) {
            return false;
        }
        boolean saved = preferences.edit().putBoolean(PREF_KEY_ENABLED, enabled).commit();
        invalidateCache();
        return saved;
    }

    public static boolean writeKeyPressStyle(SharedPreferences preferences, String styleId) {
        if (preferences == null) {
            return false;
        }
        String normalized = styleId != null && !styleId.isEmpty() ? styleId : DEFAULT_KEY_PRESS_STYLE;
        invalidateCache();
        return preferences.edit().putString(PREF_KEY_KEY_PRESS_STYLE, normalized).commit();
    }

    public static boolean writeKeyShapeMorph(SharedPreferences preferences, boolean enabled) {
        if (preferences == null) {
            return false;
        }
        invalidateCache();
        return preferences.edit().putBoolean(PREF_KEY_KEY_SHAPE_MORPH, enabled).commit();
    }

    public static boolean writeLayoutTransition(SharedPreferences preferences, String transitionId) {
        if (preferences == null) {
            return false;
        }
        String normalized = transitionId != null && !transitionId.isEmpty()
                ? transitionId : DEFAULT_LAYOUT_TRANSITION;
        invalidateCache();
        return preferences.edit().putString(PREF_KEY_LAYOUT_TRANSITION, normalized).commit();
    }

    public static boolean writeToolbarShape(SharedPreferences preferences, String shapeId) {
        if (preferences == null) {
            return false;
        }
        String normalized = shapeId != null && !shapeId.isEmpty() ? shapeId : DEFAULT_TOOLBAR_SHAPE;
        invalidateCache();
        return preferences.edit().putString(PREF_KEY_TOOLBAR_SHAPE, normalized).commit();
    }

    public static boolean writeVoiceRotation(SharedPreferences preferences, boolean enabled) {
        if (preferences == null) {
            return false;
        }
        invalidateCache();
        return preferences.edit().putBoolean(PREF_KEY_VOICE_ROTATION, enabled).commit();
    }

    public static boolean writePopupAnimStyle(SharedPreferences preferences, String styleId) {
        if (preferences == null) {
            return false;
        }
        String normalized = styleId != null && !styleId.isEmpty() ? styleId : DEFAULT_POPUP_ANIM_STYLE;
        invalidateCache();
        return preferences.edit().putString(PREF_KEY_POPUP_ANIM_STYLE, normalized).commit();
    }

    public static boolean writePopupShape(SharedPreferences preferences, boolean enabled) {
        if (preferences == null) {
            return false;
        }
        invalidateCache();
        return preferences.edit().putBoolean(PREF_KEY_POPUP_SHAPE, enabled).commit();
    }

    /**
     * Returns {@code true} if the given flag name is a rounded keyboard or keycap flag.
     */
    public static boolean isExpressiveLookPhenotypeFlag(String flagName) {
        return GboardRoundedKeysSettings.isRoundedKeyPhenotypeFlag(flagName)
                || FLAG_TOP_ROUNDED_KEYBOARD.equals(flagName)
                || FLAG_ALWAYS_TOP_ROUNDED_KEYBOARD.equals(flagName)
                || FLAG_TOP_ROUNDED_KEYBOARD_RADIUS.equals(flagName);
    }

    public static Object computeOverrideValue(String flagName, Object originalResult, boolean enabled) {
        if (!enabled) {
            return originalResult;
        }
        if ((GboardRoundedKeysSettings.isRoundedKeyPhenotypeFlag(flagName)
                || FLAG_TOP_ROUNDED_KEYBOARD.equals(flagName)
                || FLAG_ALWAYS_TOP_ROUNDED_KEYBOARD.equals(flagName))
                && originalResult instanceof Boolean) {
            return Boolean.TRUE;
        }
        if (FLAG_TOP_ROUNDED_KEYBOARD_RADIUS.equals(flagName) && originalResult instanceof Double) {
            return Double.valueOf(TOP_CORNER_RADIUS_DP);
        }
        return originalResult;
    }
}
