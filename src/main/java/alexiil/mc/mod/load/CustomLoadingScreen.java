package alexiil.mc.mod.load;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Random;

import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.config.Configuration;
import net.minecraftforge.common.config.Property;
import net.minecraftforge.fml.client.event.ConfigChangedEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.Mod.EventHandler;
import net.minecraftforge.fml.common.event.FMLConstructionEvent;
import net.minecraftforge.fml.common.event.FMLPreInitializationEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;

import alexiil.mc.mod.load.frame.FrameDisplayer;
import alexiil.mc.mod.load.mojang.AnimatedMojangConfig;
import alexiil.mc.mod.load.render.MainSplashRenderer;

@Mod(
    //
    modid = Lib.Mod.ID, //
    guiFactory = "alexiil.mc.mod.load.ConfigGuiFactory", //
    acceptableRemoteVersions = "*", //
    clientSideOnly = true//
)
public class CustomLoadingScreen {
    public static final Configuration CONFIG;

    private static final Property PROP_FRAME;
    private static final Property PROP_USE_CUSTOM;
    // private static final Property PROP_DARK_MODE;
    private static final Property PROP_CONFIG;
    private static final Property PROP_CONFIG_RANDOMS;
    private static final Property PROP_WAIT;
    private static final Property PROP_FPS_LIMIT;
    private static final Property PROP_TEXTURE_CLEAR_INTERVAL;
    private static final Property PROP_DEBUG_RESOURCE_LOADING;

    public static final boolean shouldWait;
    public static final boolean useFrame;
    public static final boolean useCustom;
    public static final boolean darkMode;
    public static final boolean debugResourceLoading;
    public static final String customConfigPath;
    public static final int fpsLimit;
    public static final int textureClearInterval;

    /** Settings for the optional SplashAnimation-style intro that plays before the loading screen. */
    public static final String animationFrameDir;
    public static final float animationFrameDelay;
    public static final float animationFadeOut;
    public static final boolean animationScaleUp;
    public static final boolean animationScaleDown;
    public static final boolean animationFilter;
    public static final String animationBackground;

    private static FrameDisplayer displayer;

    static {
        CONFIG = new Configuration(new File("./config/customloadingscreen.cfg"));

        PROP_FRAME = CONFIG.get("general", "use_frame", false);
        PROP_USE_CUSTOM = CONFIG.get("general", "use_custom", true);

        PROP_CONFIG = CONFIG.get("general", "screen_config", "");
        PROP_CONFIG.setComment(
            "The JSON config to use for the custom loading screen."
                + "\nLeave this empty to keep the vanilla/Forge loading screen."
                + "\nPrefix with 'config/' to load from the 'config/customloadingscreen/' directory."
                + "\nUse 'builtin/random' to pick one of 'random_configs' on each load."
                + "\nSee docs/JSON_CONFIG.md for the JSON format and examples."
        );

        String[] defaultRandoms = new String[0];
        PROP_CONFIG_RANDOMS = CONFIG.get("general", "random_configs", defaultRandoms);

        PROP_WAIT = CONFIG.get("general", "smooth_init", true);
        PROP_WAIT.setComment(
            "Sleep for a tiny amount of time each mod progress stage to make configs that rely on receiving all mod load stages work a bit better."
        );

        // PROP_DARK_MODE = CONFIG.get("general", "dark_mode", false);
        // PROP_DARK_MODE.setComment("Use dark-mode for loading screens rather than light.");
        darkMode = false;// PROP_DARK_MODE.getBoolean();

        PROP_DEBUG_RESOURCE_LOADING = CONFIG.get("debug", "resource_loading", false);
        debugResourceLoading = PROP_DEBUG_RESOURCE_LOADING.getBoolean();

        PROP_FPS_LIMIT = CONFIG.get("general", "fps_limit", 75);
        PROP_FPS_LIMIT.setComment(
            "The maximum fps to target for the loading screen. The default is 75. Values between 2 and 300 are allowed."
        );
        PROP_FPS_LIMIT.setMinValue(2);
        PROP_FPS_LIMIT.setMaxValue(300);
        fpsLimit = Math.max(2, Math.min(300, PROP_FPS_LIMIT.getInt()));

        PROP_TEXTURE_CLEAR_INTERVAL = CONFIG.get("performance", "texture_clear_interval", 10);
        PROP_TEXTURE_CLEAR_INTERVAL.setMinValue(0);
        PROP_TEXTURE_CLEAR_INTERVAL.setComment(
            "The interval, in seconds, after which textures will be deleted to save memory, at the cost of additional disk reading if they are used later."
                + "\nSet debug.resource_loading to true to log when this occurs."
                + "\nSet to 0 to disable texture clearing."
        );
        textureClearInterval = Math.max(0, PROP_TEXTURE_CLEAR_INTERVAL.getInt(10));

        useCustom = PROP_USE_CUSTOM.getBoolean();

        String customName = PROP_CONFIG.getString();
        if ("builtin/random".equals(customName)) {
            String[] possible = PROP_CONFIG_RANDOMS.getStringList();
            if (possible.length == 0) {
                CLSLog.info("No configs in 'random_configs', keeping the vanilla loading screen.");
                customConfigPath = "";
            } else {
                customConfigPath = possible[new Random().nextInt(possible.length)];
            }
        } else {
            customConfigPath = customName == null ? "" : customName.trim();
        }
        useFrame = PROP_FRAME.getBoolean();
        if (useFrame) {
            displayer = new FrameDisplayer();
            displayer.start();
        }

        shouldWait = PROP_WAIT.getBoolean();

        animationFrameDir = CONFIG.getString(
            "frame_dir", "animation", "",
            "A directory of numbered PNG frames played full-screen before the loading screen (like SplashAnimation)."
                + "\nBoth '000.png' and 'frame_0001.png' style names work."
                + "\nLeave this empty to disable the pre-loading animation."
        ).trim();
        animationFrameDelay = CONFIG.getFloat(
            "frame_delay", "animation", 0.04F, 0.005F, 1.0F, "The time each animation frame is shown, in seconds."
        );
        animationFadeOut = CONFIG.getFloat(
            "fade_out", "animation", 1.0F, 0.0F, 5.0F,
            "How long the last animation frame fades out, in seconds. Set to 0 to hide it instantly."
        );
        animationScaleUp = CONFIG.getBoolean(
            "scale_up", "animation", false, "Allow the animation to scale up if the screen is bigger than the frames."
        );
        animationScaleDown = CONFIG.getBoolean(
            "scale_down", "animation", true, "Allow the animation to scale down if the screen is smaller than the frames."
        );
        animationFilter = CONFIG.getBoolean(
            "filter", "animation", true, "Use linear filtering when the animation is scaled."
        );
        animationBackground = CONFIG.getString(
            "background", "animation", "000000", "The background colour behind the animation, as a hex RGB value."
        );

        if (CONFIG.hasChanged()) {
            CONFIG.save();
        }

        // Create the animated_mojang config category up-front so it is visible in the config GUI even when the
        // animated loading screen isn't currently selected.
        AnimatedMojangConfig.initialize();

        File clsRoot = new File("./config/customloadingscreen/");

        if (!clsRoot.exists()) {
            clsRoot.mkdir();
        }

        writeExampleSequence(clsRoot);
    }

    /** Writes a commented sequence example on first launch. It is never selected automatically. */
    private static void writeExampleSequence(File clsRoot) {
        File example = new File(clsRoot, "example.json");
        if (example.isFile()) {
            return;
        }
        String json = "{\n" //
            + "    \"_comment\": [\n" //
            + "        \"Example loading screen sequence. This file is NOT enabled automatically.\",\n" //
            + "        \"Create the config files it references in this directory (see docs/examples), then set\",\n" //
            + "        \"general.screen_config=config:example in config/customloadingscreen.cfg to use it.\",\n" //
            + "        \"See docs/JSON_CONFIG.md for the sequence documentation.\"\n" //
            + "    ],\n" //
            + "    \"sequence\": [\n" //
            + "        { \"config\": \"config:animated\", \"until\": \"intro\" },\n" //
            + "        { \"config\": \"config:main_screen\" }\n" //
            + "    ]\n" //
            + "}\n";
        try {
            Files.write(example.toPath(), json.getBytes(StandardCharsets.UTF_8));
            CLSLog.info("Created an example loading screen sequence at " + example);
        } catch (IOException e) {
            CLSLog.warn("Failed to create the example loading screen sequence at " + example, e);
        }
    }

    /** @return true if the mod should leave Forge's original loading screen alone. */
    public static boolean useVanillaSplash() {
        return !useCustom || customConfigPath.isEmpty();
    }

    public static void finish() {
        if (displayer != null) {
            displayer.finish();
        }
    }

    @EventHandler
    public static void construct(FMLConstructionEvent event) {
        ModLoadingListener.setup();
        MainSplashRenderer.onReachConstruct();
    }

    @EventHandler
    public static void preInit(FMLPreInitializationEvent event) {
        MinecraftForge.EVENT_BUS.register(CustomLoadingScreen.class);
        if (Boolean.getBoolean("custom_loading_screen.add_a_100_second_startup_delay")) {
            CLSLog.info("Sleeping for 100 seconds because the system property 'custom_loading_screen.add_a_100_second_startup_delay' is set to true.");
            for (int i = 0; i < 100; i++) {
                CLSLog.info("Sleeping for 100 seconds (currently on second " + i + ")");
                try {
                    Thread.sleep(1_000);
                } catch (InterruptedException e) {
                    // TODO Auto-generated catch block
                    e.printStackTrace();
                }
            }
        }
    }

    @SubscribeEvent
    public static void onConfigChanged(ConfigChangedEvent.OnConfigChangedEvent event) {
        if (CONFIG.hasChanged()) {
            CONFIG.save();
        }
    }
}
