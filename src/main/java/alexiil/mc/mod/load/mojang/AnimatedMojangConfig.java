package alexiil.mc.mod.load.mojang;

import net.minecraftforge.common.config.Configuration;
import net.minecraftforge.common.config.Property;

import alexiil.mc.mod.load.CLSLog;
import alexiil.mc.mod.load.CustomLoadingScreen;

/** Configuration values for the built-in "builtin/animated_mojang" loading screen.
 * <p>
 * These mirror the "Animated Mojang Logo" mod: the same "override colours" behaviour is used, so by default the brand
 * red background with white text is shown, and the values stored in the config file are only used when
 * {@code override_colors} is enabled. */
public final class AnimatedMojangConfig {
    private static final String CATEGORY = "animated_mojang";

    private static final int BRAND_BACKGROUND = 0xFF_EF_32_3D;
    private static final int BRAND_TEXT = 0xFF_FF_FF_FF;

    public static final boolean playSound;
    public static final boolean onlyPlayOnce;
    public static final float holdSeconds;
    public static final boolean overrideColors;

    private static final int CONFIGURED_BACKGROUND;
    private static final int CONFIGURED_BAR;
    private static final int CONFIGURED_BAR_BACKGROUND;
    private static final int CONFIGURED_BORDER;
    private static final int CONFIGURED_LOGO;
    private static final int CONFIGURED_STUDIOS;

    static {
        Configuration cfg = CustomLoadingScreen.CONFIG;

        playSound = cfg.getBoolean(
            "play_sound", CATEGORY, true, "Play the Mojang Studios startup jingle when the animated logo begins."
        );
        onlyPlayOnce = cfg.getBoolean(
            "only_play_once", CATEGORY, true,
            "Only play the intro once per game launch. When false the intro loops while the loading screen is visible."
        );

        Property hold = cfg.get(
            CATEGORY, "hold_seconds", 1.5, "How long (in seconds) the STUDIOS logo is held after the animation finishes."
        );
        holdSeconds = (float) Math.max(0.0, Math.min(5.0, hold.getDouble(1.5)));

        overrideColors = cfg.getBoolean(
            "override_colors", CATEGORY, false,
            "Use the custom colours below instead of the default red background / white text Mojang branding."
        );

        CONFIGURED_BACKGROUND = getColor(cfg, "background", "14181C", 0xFF_14_18_1C, "Background colour (RGB or ARGB hex).");
        CONFIGURED_BAR = getColor(cfg, "bar", "E22837", 0xFF_E2_28_37, "Progress bar colour.");
        CONFIGURED_BAR_BACKGROUND = getColor(
            cfg, "bar_background", "14181C", 0xFF_14_18_1C, "Progress bar background colour."
        );
        CONFIGURED_BORDER = getColor(cfg, "border", "3A3336", 0xFF_3A_33_36, "Progress bar border colour.");
        CONFIGURED_LOGO = getColor(cfg, "logo", "FFFFFF", 0xFF_FF_FF_FF, "Tint colour of the animated MOJANG logo.");
        CONFIGURED_STUDIOS = getColor(cfg, "studios", "FFFFFF", 0xFF_FF_FF_FF, "Tint colour of the STUDIOS logo.");

        if (cfg.hasChanged()) {
            cfg.save();
        }
    }

    private AnimatedMojangConfig() {}

    private static int getColor(Configuration cfg, String name, String def, int defInt, String comment) {
        return parseColor(cfg.getString(name, CATEGORY, def, comment), defInt);
    }

    private static int parseColor(String value, int def) {
        if (value != null) {
            String text = value.trim();
            if (text.startsWith("#")) {
                text = text.substring(1);
            }
            if (text.length() == 6 || text.length() == 8) {
                try {
                    long parsed = Long.parseLong(text, 16);
                    return text.length() == 6 ? (int) (0xFF_00_00_00L | parsed) : (int) parsed;
                } catch (NumberFormatException ignored) {
                    // Fall through to the default value
                }
            }
        }
        CLSLog.warn("Invalid colour '" + value + "' in the animated_mojang config, using the default instead.");
        return def;
    }

    public static int getBackground() {
        return overrideColors ? CONFIGURED_BACKGROUND : BRAND_BACKGROUND;
    }

    public static int getBar() {
        return overrideColors ? CONFIGURED_BAR : BRAND_TEXT;
    }

    public static int getBarBackground() {
        return overrideColors ? CONFIGURED_BAR_BACKGROUND : BRAND_BACKGROUND;
    }

    public static int getBorder() {
        return overrideColors ? CONFIGURED_BORDER : BRAND_TEXT;
    }

    public static int getLogo() {
        return overrideColors ? CONFIGURED_LOGO : BRAND_TEXT;
    }

    public static int getStudios() {
        return overrideColors ? CONFIGURED_STUDIOS : BRAND_TEXT;
    }
}
