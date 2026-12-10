package alexiil.mc.mod.load;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

import org.lwjgl.opengl.Display;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.IResource;
import net.minecraft.client.resources.IResourceManager;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.MathHelper;

import net.minecraftforge.fml.common.ProgressManager;
import net.minecraftforge.fml.common.ProgressManager.ProgressBar;

import alexiil.mc.mod.load.baked.BakedConfig;
import alexiil.mc.mod.load.baked.BakedRenderingPart;
import alexiil.mc.mod.load.baked.render.BakedMojangRender;
import alexiil.mc.mod.load.json.ConfigManager;
import alexiil.mc.mod.load.json.JsonConfig;
import alexiil.mc.mod.load.json.JsonSequenceStep;
import alexiil.mc.mod.load.progress.SingleProgressBarTracker;
import alexiil.mc.mod.load.progress.SingleProgressBarTracker.LockUnlocker;
import alexiil.mc.mod.load.render.MainSplashRenderer;
import alexiil.mc.mod.load.render.MinecraftDisplayerRenderer;

import buildcraft.lib.expression.DefaultContexts;
import buildcraft.lib.expression.FunctionContext;
import buildcraft.lib.expression.api.InvalidExpressionException;
import buildcraft.lib.expression.node.value.NodeVariableBoolean;
import buildcraft.lib.expression.node.value.NodeVariableDouble;
import buildcraft.lib.expression.node.value.NodeVariableLong;
import buildcraft.lib.expression.node.value.NodeVariableObject;

public class ClsManager {
    public static final Resolution RESOLUTION = new Resolution();

    private static final FunctionContext FUNC_CTX
        = new FunctionContext("CLS", DefaultContexts.createWithAll(), ClsRandom.CTX_RANDOM);

    private static final NodeVariableObject<String> NODE_STATUS = FUNC_CTX.putVariableString("status");
    private static final NodeVariableObject<String> NODE_STATUS_SUB = FUNC_CTX.putVariableString("sub_status");
    private static final NodeVariableDouble NODE_PERCENTAGE = FUNC_CTX.putVariableDouble("percentage");
    private static final NodeVariableLong NODE_SCREEN_WIDTH = FUNC_CTX.putVariableLong("screen_width");
    private static final NodeVariableLong NODE_SCREEN_HEIGHT = FUNC_CTX.putVariableLong("screen_height");
    private static final NodeVariableDouble NODE_TIME = FUNC_CTX.putVariableDouble("time");
    private static final NodeVariableBoolean NODE_IS_RELOADING = FUNC_CTX.putVariableBoolean("is_reloading");

    private static final NodeVariableObject<String> NODE_ERROR_MESSAGE = FUNC_CTX.putVariableString("error_message");

    private static final List<String> forgeProgressBarTitles = new ArrayList<>();
    private static final List<String> forgeProgressBarMessages = new ArrayList<>();
    private static final List<Double> forgeProgressBarPercents = new ArrayList<>();

    private static MinecraftDisplayerRenderer instance;
    private static IResourceManager resManager;

    /** Non-null while a multi-screen loading sequence is active. */
    private static BakedConfig[] sequenceScreens;
    private static JsonSequenceStep[] sequenceSteps;
    /** Index of the sequence screen that is currently displayed. Written by the splash thread. */
    private static volatile int sequenceIndex;
    private static long sequenceStepStartMillis;
    /** Set as soon as mod loading is complete so the sequence stops switching to later screens. */
    private static volatile boolean sequenceStopped;
    /** Safety net for animated steps that never report completion (for example because rendering failed). */
    private static final long INTRO_STEP_TIMEOUT_MILLIS = 60_000L;

    static {
        FUNC_CTX.putConstantBoolean("dark_mode", CustomLoadingScreen.darkMode);

        FUNC_CTX.put_l("forge_progress_bar_count", forgeProgressBarTitles::size);
        FUNC_CTX.put_l_o("forge_progress_bar_title", String.class, (index) -> {
            if (index < 0 || index >= forgeProgressBarTitles.size()) {
                return "Invalid Index";
            }
            return forgeProgressBarTitles.get((int) index);
        }).setNeverInline();
        FUNC_CTX.put_l_o("forge_progress_bar_message", String.class, (index) -> {
            if (index < 0 || index >= forgeProgressBarMessages.size()) {
                return "Invalid Index";
            }
            return forgeProgressBarMessages.get((int) index);
        }).setNeverInline();
        FUNC_CTX.put_l_d("forge_progress_bar_percent", (index) -> {
            if (index < 0 || index >= forgeProgressBarPercents.size()) {
                return 0;
            }
            return forgeProgressBarPercents.get((int) index);
        }).setNeverInline();

        Tips.load();

        FUNC_CTX.put_s("tip", Tips::getFirstTip);
        FUNC_CTX.put_l("tip_count", Tips::getTipCount);
        FUNC_CTX.put_b("has_tips", Tips::hasAnyTips);
        FUNC_CTX.put_l_o("tip", String.class, Tips::getTip);

        FUNC_CTX.put_l("memory_bytes_total", Runtime.getRuntime()::totalMemory);
        FUNC_CTX.put_l("memory_bytes_max", Runtime.getRuntime()::maxMemory);
        FUNC_CTX.put_l("memory_bytes_free", Runtime.getRuntime()::freeMemory);
        FUNC_CTX.put_l("memory_bytes_used", () -> {
            return Runtime.getRuntime().totalMemory() - Runtime.getRuntime().freeMemory();
        });

        FUNC_CTX.put_l("memory_total", () -> Runtime.getRuntime().totalMemory() / 1024 / 1024);
        FUNC_CTX.put_l("memory_max", () -> Runtime.getRuntime().maxMemory() / 1024 / 1024);
        FUNC_CTX.put_l("memory_free", () -> Runtime.getRuntime().freeMemory() / 1024 / 1024);
        FUNC_CTX.put_l("memory_used", () -> {
            return (Runtime.getRuntime().totalMemory() - Runtime.getRuntime().freeMemory()) / 1024 / 1024;
        });

        FUNC_CTX.put_s_s("translate", Translation::translate);
    }

    public static boolean load() throws InvalidExpressionException {
        resManager = Minecraft.getMinecraft().getResourceManager();
        Minecraft.getMinecraft().refreshResources();

        String used = CustomLoadingScreen.customConfigPath;
        JsonConfig cfg;
        try {
            cfg = ConfigManager.getAsConfig(used);
        } catch (RuntimeException e) {
            CLSLog.warn("Couldn't load the loading screen config '" + used + "', using the fallback screen.", e);
            NODE_ERROR_MESSAGE.value = "Error: couldn't load the config file '" + used + "'";
            return false;
        }

        NODE_ERROR_MESSAGE.value
            = "Unknown error! Check your logs + config file (this should never be shown normally)";

        if (cfg.sequence != null && cfg.sequence.length > 0) {
            return loadSequence(used, cfg.sequence);
        }

        try {
            instance = new MinecraftDisplayerRenderer(cfg.bake(FUNC_CTX));
            return true;
        } catch (InvalidExpressionException e) {
            NODE_ERROR_MESSAGE.value = "Error: Failed to bake '" + used + "', check your logs for details!";
            CLSLog.warn("Failed to bake " + used);
            Map<Throwable, Integer> seen = new HashMap<>();
            warn("", "", seen, e);
            return false;
        }
    }

    /** Loads every screen of a sequence up-front so that switching screens later cannot fail while the splash thread is
     * rendering. */
    private static boolean loadSequence(String used, JsonSequenceStep[] steps) {
        List<JsonSequenceStep> validSteps = new ArrayList<>();
        List<BakedConfig> screens = new ArrayList<>();
        Map<Throwable, Integer> seen = new HashMap<>();

        for (int i = 0; i < steps.length; i++) {
            JsonSequenceStep step = steps[i];
            if (step == null || step.config == null || step.config.trim().isEmpty()) {
                CLSLog.warn("Ignoring sequence step " + (i + 1) + " in '" + used + "': it has no 'config'.");
                continue;
            }
            String location = step.config.trim();
            if (step.until != null && !step.until.trim().isEmpty()
                && !"intro".equalsIgnoreCase(step.until.trim())) {
                CLSLog.warn(
                    "Unknown 'until' value '" + step.until + "' in sequence step " + (i + 1) + " of '" + used
                        + "'; only 'intro' is supported."
                );
            }
            try {
                JsonConfig screen = ConfigManager.getAsConfig(location);
                if (screen.sequence != null && screen.sequence.length > 0) {
                    CLSLog.warn(
                        "Ignoring sequence step " + (i + 1) + " in '" + used
                            + "': nested sequences are not supported."
                    );
                    continue;
                }
                FunctionContext stepContext = new FunctionContext("CLS sequence step " + (validSteps.size() + 1), FUNC_CTX);
                screens.add(screen.bake(stepContext));
                validSteps.add(step);
            } catch (InvalidExpressionException e) {
                CLSLog.warn(
                    "Failed to load sequence step " + (i + 1) + " ('" + location + "') of '" + used + "'.", e
                );
                warn("", "", seen, e);
            } catch (RuntimeException e) {
                CLSLog.warn("Failed to load sequence step " + (i + 1) + " ('" + location + "') of '" + used + "'.", e);
            }
        }

        if (validSteps.isEmpty()) {
            NODE_ERROR_MESSAGE.value = "Error: the sequence in '" + used + "' has no usable screens";
            CLSLog.warn("The sequence in '" + used + "' has no usable screens, using the fallback screen.");
            return false;
        }

        sequenceSteps = validSteps.toArray(new JsonSequenceStep[0]);
        sequenceScreens = screens.toArray(new BakedConfig[0]);
        sequenceIndex = 0;
        sequenceStopped = false;
        sequenceStepStartMillis = System.currentTimeMillis();
        updateIntroState(sequenceScreens[0]);
        instance = new MinecraftDisplayerRenderer(sequenceScreens[0], false);
        CLSLog.info("Loaded loading screen sequence '" + used + "' with " + sequenceScreens.length + " screen(s).");
        return true;
    }

    /** @return true when the given baked screen contains an animated logo intro. */
    private static boolean containsIntro(BakedConfig config) {
        if (config == null) {
            return false;
        }
        for (BakedRenderingPart part : config.renderingParts) {
            if (part != null && part.render instanceof BakedMojangRender) {
                return true;
            }
        }
        return false;
    }

    private static void updateIntroState(BakedConfig screen) {
        if (containsIntro(screen)) {
            BakedMojangRender.markIntroActive();
        } else {
            BakedMojangRender.markIntroInactive();
        }
    }

    /** @return true when the currently displayed sequence screen contains an animated intro. */
    public static boolean isSequenceHoldingIntro() {
        BakedConfig[] screens = sequenceScreens;
        int index = sequenceIndex;
        return screens != null && index >= 0 && index < screens.length && containsIntro(screens[index]);
    }

    /** Called from the main thread when mod loading is complete: the sequence must not advance any further. */
    public static void onLoadingFinished() {
        sequenceStopped = true;
    }

    private static void warn(String indent, String prefix, Map<Throwable, Integer> seen, Throwable e) {
        if (e == null) {
            return;
        }
        Integer id = seen.get(e);
        boolean seenBefore = true;
        if (id == null) {
            seen.put(e, id = seen.size() + 1);
            seenBefore = false;
        }
        if (seenBefore) {
            CLSLog.warn(indent + prefix + " #" + id);
            return;
        }
        CLSLog.warn(indent + prefix + " #" + id + ": " + e.getClass().getSimpleName() + " " + e.getMessage());
        warn(indent + "  ", "Caused by", seen, e.getCause());
        for (Throwable t : e.getSuppressed()) {
            warn(indent + "  ", "Suppressed", seen, t);
        }
    }

    public static void renderFrame() {
        try (LockUnlocker u = SingleProgressBarTracker.lockUpdate()) {
            NODE_IS_RELOADING.value = SingleProgressBarTracker.isInReload();
            NODE_STATUS.value = SingleProgressBarTracker.getStatusText();
            NODE_STATUS_SUB.value = SingleProgressBarTracker.getSubStatus();
            NODE_PERCENTAGE.value = SingleProgressBarTracker.getEstimatedProgress() / SingleProgressBarTracker.MAX_PROGRESS_D;

            Iterator<ProgressBar> i = ProgressManager.barIterator();
            forgeProgressBarTitles.clear();
            forgeProgressBarMessages.clear();
            forgeProgressBarPercents.clear();
            while (i.hasNext()) {
                ProgressBar b = i.next();
                forgeProgressBarTitles.add(b.getTitle());
                forgeProgressBarMessages.add(b.getMessage());
                double div = b.getSteps();
                if (div <= 0) {
                    forgeProgressBarPercents.add(0.0);
                } else {
                    forgeProgressBarPercents.add((b.getStep()) / div);
                }
            }
        }
        RESOLUTION.update();
        NODE_TIME.value = MainSplashRenderer.getTotalTime() / 1000.0;
        if (sequenceScreens != null && !sequenceStopped) {
            advanceSequenceIfNeeded();
        }
        if (instance != null) {
            instance.render();
        }
    }

    private static void advanceSequenceIfNeeded() {
        BakedConfig[] screens = sequenceScreens;
        int index = sequenceIndex;
        if (screens == null || index < 0 || index >= screens.length - 1) {
            return;
        }

        JsonSequenceStep step = sequenceSteps[index];
        long elapsed = System.currentTimeMillis() - sequenceStepStartMillis;
        boolean advance;

        if (step.seconds > 0) {
            advance = elapsed >= (long) (step.seconds * 1000.0);
        } else if (isIntroStep(step, screens[index])) {
            advance = !BakedMojangRender.shouldHoldIntro();
            if (!advance && elapsed >= INTRO_STEP_TIMEOUT_MILLIS) {
                CLSLog.warn(
                    "Sequence screen " + (index + 1) + " has been waiting for its animated intro for too long;"
                        + " switching to the next screen."
                );
                advance = true;
            }
        } else {
            // No duration and no intro: this screen is held like a normal loading screen.
            return;
        }

        if (advance) {
            switchSequenceScreen(index + 1);
        }
    }

    private static boolean isIntroStep(JsonSequenceStep step, BakedConfig screen) {
        if (step.until != null && !step.until.trim().isEmpty()) {
            return "intro".equalsIgnoreCase(step.until.trim());
        }
        return containsIntro(screen);
    }

    private static void switchSequenceScreen(int next) {
        BakedConfig[] screens = sequenceScreens;
        CLSLog.info("Switching the loading screen to sequence screen " + (next + 1) + "/" + screens.length + ".");
        MinecraftDisplayerRenderer previous = instance;
        instance = null;
        if (previous != null) {
            try {
                previous.close();
            } catch (Throwable t) {
                CLSLog.warn("Failed to close the previous sequence screen.", t);
            }
        }
        try {
            MinecraftDisplayerRenderer nextRenderer = new MinecraftDisplayerRenderer(screens[next], false);
            updateIntroState(screens[next]);
            instance = nextRenderer;
            sequenceIndex = next;
            sequenceStepStartMillis = System.currentTimeMillis();
        } catch (Throwable t) {
            CLSLog.warn("Failed to create sequence screen " + (next + 1) + "; keeping the previous frame.", t);
            sequenceStopped = true;
        }
    }

    public static boolean renderTransitionFrame() {
        renderFrame();
        return true;
    }

    public static void finish() {
        if (instance != null) {
            instance.close();
        }
    }

    public static class Resolution {
        private double width, height;
        private double scale = 1;

        private void update() {
            this.width = Display.getWidth();
            this.height = Display.getHeight();
            int scaleFactor = 1;
            boolean unicode = false;
            int guiScale = Minecraft.getMinecraft().gameSettings.guiScale;

            if (guiScale == 0) {
                guiScale = 1000;
            }

            while (scaleFactor < guiScale && width / (scaleFactor + 1) >= 320 && height / (scaleFactor + 1) >= 240) {
                ++scaleFactor;
            }

            if (unicode && scaleFactor % 2 != 0 && scaleFactor != 1) {
                --scaleFactor;
            }

            width = MathHelper.ceil(width / scaleFactor);
            height = MathHelper.ceil(height / scaleFactor);

            NODE_SCREEN_WIDTH.value = (long) width;
            NODE_SCREEN_HEIGHT.value = (long) height;
        }

        public double getWidth() {
            return width;
        }

        public double getHeight() {
            return height;
        }

        public double getScale() {
            return scale;
        }
    }

    public static IResource getResource(ResourceLocation identifier) throws IOException {
        return resManager.getResource(identifier);
    }
}
