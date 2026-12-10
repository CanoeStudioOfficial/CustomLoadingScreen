package alexiil.mc.mod.load.baked.render;

import java.awt.image.BufferedImage;
import java.io.InputStream;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;

import javax.imageio.ImageIO;

import org.lwjgl.opengl.GL11;

import net.minecraft.client.Minecraft;
import net.minecraft.client.audio.PositionedSoundRecord;
import net.minecraft.client.audio.SoundHandler;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.texture.ITextureObject;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.SoundEvent;

import alexiil.mc.mod.load.CLSLog;
import alexiil.mc.mod.load.baked.BakedRender;
import alexiil.mc.mod.load.mojang.AnimatedMojangConfig;
import alexiil.mc.mod.load.mojang.ScrambleRenderer;
import alexiil.mc.mod.load.render.ClsTexture;
import alexiil.mc.mod.load.render.MinecraftDisplayerRenderer;
import alexiil.mc.mod.load.render.TextureLoader;

import buildcraft.lib.expression.FunctionContext;
import buildcraft.lib.expression.GenericExpressionCompiler;
import buildcraft.lib.expression.api.IExpressionNode.INodeDouble;
import buildcraft.lib.expression.api.InvalidExpressionException;

/** Renders the animated "Mojang Studios" intro (the garbled letters that reassemble into the MOJANG logo), the vanilla
 * style progress bar and the STUDIOS logo that follows it.
 * <p>
 * This is a strict port of the Animated Mojang Logo mod mechanism: all frames are preloaded three at a time before the
 * timeline starts, the timeline is fixed at 25 frames per second, the progress bar is smoothed exactly like the
 * original, and the STUDIOS logo is positioned relative to the logo.
 * <p>
 * Custom animations can be supplied either as a directory of {@code frame_0001.png ...} images or as a single sprite
 * sheet. A single custom image can still be used through the procedural scramble fallback.
 * <p>
 * The animation is driven by the standard CLS expression variables ({@code time}, {@code percentage},
 * {@code screen_width} and {@code screen_height}) so it can be selected with {@code screen_config} =
 * {@code builtin/animated_mojang}. */
public class BakedMojangRender extends BakedRender {
    private static final int BUILTIN_FRAME_COUNT = 79;
    private static final int FRAME_FPS = 25;
    private static final float FADE_IN = 0.3F;
    /** Mirrors the source mod's one second countdown after the timeline has finished. */
    private static final float FINISH_DELAY = 1.0F;
    private static final int FRAMES_PER_PRELOAD_TICK = 3;
    private static final long PRELOAD_TICK_NANOS = 50_000_000L;
    private static final float DEFAULT_LOGO_ASPECT = 2400.0F / 514.0F;
    private static final float STUDIOS_ASPECT = 2240.0F / 360.0F;

    private static final ResourceLocation STUDIOS_TEXTURE
        = new ResourceLocation("customloadingscreen", "textures/mojang/studios.png");
    private static final ResourceLocation STARTUP_SOUND
        = new ResourceLocation("customloadingscreen", "startup");
    private static final ResourceLocation[] BUILTIN_FRAME_TEXTURES = new ResourceLocation[BUILTIN_FRAME_COUNT];

    static {
        for (int i = 0; i < BUILTIN_FRAME_COUNT; i++) {
            BUILTIN_FRAME_TEXTURES[i] = new ResourceLocation(
                "customloadingscreen", "textures/mojang/frames/frame_" + String.format("%04d", i + 1) + ".png"
            );
        }
    }

    /** Whether the intro has already finished at least once in this game session. */
    private static boolean hasPlayedOnce = false;
    /** True while an animated intro is the active loading screen. */
    private static volatile boolean introActive = false;
    /** Set as soon as the active intro has played through one full cycle. */
    private static volatile boolean introCompleted = false;

    /** @return true when the loading screen should stay open until the intro finishes. */
    public static boolean shouldHoldIntro() {
        return introActive && !introCompleted;
    }

    /** Marks the screen that is currently displayed as containing an animated intro. Used by loading screen sequences
     * so that only the active step decides whether loading has to wait. */
    public static void markIntroActive() {
        introActive = true;
        introCompleted = false;
    }

    /** Marks the screen that is currently displayed as not containing an animated intro. */
    public static void markIntroInactive() {
        introActive = false;
    }

    private final INodeDouble time;
    private final INodeDouble percentage;
    private final INodeDouble screenWidth;
    private final INodeDouble screenHeight;

    /** Individual frame locations, or null when a sprite sheet or the procedural fallback is used. */
    private final ResourceLocation[] frameLocations;
    private final ResourceLocation sheetTexture;
    private final int sheetColumns;
    private final int sheetRows;
    private final int frameCount;
    /** Maximum number of frame textures kept loaded, or 0 to keep every frame (strict source behaviour). */
    private final int frameCacheLimit;
    private final Map<Integer, Boolean> loadedFrameOrder = new LinkedHashMap<>(16, 0.75F, true);
    /** Non-null when a single custom_logo is scrambled instead of playing a frame sequence. */
    private final ScrambleRenderer customLogo;

    private final Tessellator tessellator = new Tessellator(0x100);

    private double timeValue, percentageValue, screenWidthValue, screenHeightValue;
    private double smoothedProgress = 0;
    private double animationStartTime = Double.NaN;
    private float logoAspect = DEFAULT_LOGO_ASPECT;
    private int preloadIndex = 0;
    private long lastPreloadNano = 0;
    private boolean framesPreloaded = false;
    private boolean preloadErrorLogged = false;
    private boolean soundPlayed = false;
    private boolean soundFailed = false;

    public BakedMojangRender(FunctionContext context) throws InvalidExpressionException {
        time = GenericExpressionCompiler.compileExpressionDouble("time", context);
        percentage = GenericExpressionCompiler.compileExpressionDouble("percentage", context);
        screenWidth = GenericExpressionCompiler.compileExpressionDouble("screen_width", context);
        screenHeight = GenericExpressionCompiler.compileExpressionDouble("screen_height", context);

        String frameDir = trim(AnimatedMojangConfig.customFrameDir);
        int requestedCount = AnimatedMojangConfig.customFrameCount;
        String sheet = trim(AnimatedMojangConfig.customSheet);

        ResourceLocation[] resolvedFrames = BUILTIN_FRAME_TEXTURES;
        ResourceLocation resolvedSheet = null;
        int resolvedColumns = 0;
        int resolvedRows = 0;
        int resolvedCount = BUILTIN_FRAME_COUNT;

        if (!frameDir.isEmpty() && requestedCount > 0) {
            try {
                ResourceLocation base = new ResourceLocation(frameDir);
                ResourceLocation[] frames = new ResourceLocation[requestedCount];
                for (int i = 0; i < requestedCount; i++) {
                    frames[i] = new ResourceLocation(
                        base.getNamespace(), base.getPath() + "/frame_" + String.format("%04d", i + 1) + ".png"
                    );
                }
                resolvedFrames = frames;
                resolvedCount = requestedCount;
            } catch (RuntimeException e) {
                CLSLog.warn("Invalid custom_frame_dir '" + frameDir + "', using the built-in Mojang frames.", e);
            }
        } else if (!sheet.isEmpty() && requestedCount > 0 && AnimatedMojangConfig.customSheetColumns > 0
            && AnimatedMojangConfig.customSheetRows > 0) {
                try {
                    resolvedSheet = new ResourceLocation(sheet);
                    resolvedColumns = AnimatedMojangConfig.customSheetColumns;
                    resolvedRows = AnimatedMojangConfig.customSheetRows;
                    resolvedFrames = null;
                    resolvedCount = Math.min(requestedCount, resolvedColumns * resolvedRows);
                } catch (RuntimeException e) {
                    CLSLog.warn("Invalid custom_sheet '" + sheet + "', using the built-in Mojang frames.", e);
                }
            }

        frameLocations = resolvedFrames;
        sheetTexture = resolvedSheet;
        sheetColumns = resolvedColumns;
        sheetRows = resolvedRows;
        frameCount = Math.max(1, resolvedCount);
        frameCacheLimit = AnimatedMojangConfig.frameCacheSize;
        introActive = true;
        // The procedural fallback only applies when no frame sequence or sprite sheet was configured.
        customLogo = (frameLocations == null || frameLocations == BUILTIN_FRAME_TEXTURES) && sheetTexture == null
            ? createCustomLogo() : null;
    }

    private static String trim(String value) {
        return value == null ? "" : value.trim();
    }

    private static ScrambleRenderer createCustomLogo() {
        String path = trim(AnimatedMojangConfig.customLogo);
        if (path.isEmpty()) {
            return null;
        }
        try {
            return new ScrambleRenderer(
                new ResourceLocation(path), AnimatedMojangConfig.scrambleMode, AnimatedMojangConfig.scrambleRotation,
                AnimatedMojangConfig.scrambleSeed
            );
        } catch (RuntimeException e) {
            CLSLog.warn(
                "Invalid custom_logo '" + path + "' in the animated_mojang config, using the built-in frames instead.", e
            );
            return null;
        }
    }

    @Override
    public void evaluateVariables(MinecraftDisplayerRenderer renderer) {
        timeValue = time.evaluate();
        percentageValue = percentage.evaluate();
        screenWidthValue = screenWidth.evaluate();
        screenHeightValue = screenHeight.evaluate();
    }

    @Override
    public void render(MinecraftDisplayerRenderer renderer) {
        double width = screenWidthValue;
        double height = screenHeightValue;
        if (width <= 0 || height <= 0) {
            return;
        }

        // Exact smoothing from the source mod: currentProgress = currentProgress * 0.95 + raw * 0.05
        smoothedProgress = Math.max(0.0, Math.min(1.0, smoothedProgress * 0.95 + percentageValue * 0.05));

        GL11.glDisable(GL11.GL_ALPHA_TEST);
        try {
            drawFill(0, 0, width, height, AnimatedMojangConfig.getBackground());
            drawProgressBar(width, height);

            if (AnimatedMojangConfig.onlyPlayOnce && hasPlayedOnce) {
                drawStudios(renderer, width, height, 1.0F);
                return;
            }

            preloadStep(renderer);
            if (!framesPreloaded) {
                // The source mod shows only the background and progress bar until all frames are preloaded.
                return;
            }

            if (Double.isNaN(animationStartTime)) {
                animationStartTime = timeValue;
            }
            if (!soundPlayed) {
                soundPlayed = tryPlayStartupSound();
            }

            float animDuration = frameCount / (float) FRAME_FPS;
            double localTime = Math.max(0.0, timeValue - animationStartTime);
            double totalDuration = animDuration + 0.6F + AnimatedMojangConfig.holdSeconds + FINISH_DELAY;
            float cycleTime = (float) Math.min(localTime, totalDuration);

            drawLogo(renderer, width, height, cycleTime, animDuration);
            drawStudios(renderer, width, height, getStudiosOpacity(cycleTime, animDuration));

            if (localTime >= totalDuration) {
                hasPlayedOnce = true;
                introCompleted = true;
            }
        } finally {
            GL11.glColor4f(1, 1, 1, 1);
            GL11.glEnable(GL11.GL_ALPHA_TEST);
        }
    }

    private void preloadStep(MinecraftDisplayerRenderer renderer) {
        if (framesPreloaded) {
            return;
        }
        if (customLogo != null) {
            framesPreloaded = true;
            return;
        }
        long now = System.nanoTime();
        if (lastPreloadNano != 0 && now - lastPreloadNano < PRELOAD_TICK_NANOS) {
            return;
        }
        lastPreloadNano = now;

        if (sheetTexture != null) {
            loadTexture(renderer, sheetTexture);
            updateLogoAspect();
            framesPreloaded = true;
            return;
        }

        int preloadTarget = frameCacheLimit <= 0 ? frameCount : Math.min(frameCacheLimit, frameCount);
        for (int i = 0; i < FRAMES_PER_PRELOAD_TICK && preloadIndex < preloadTarget; i++) {
            preloadFrame(renderer, preloadIndex);
            preloadIndex++;
        }
        if (preloadIndex >= preloadTarget) {
            updateLogoAspect();
            framesPreloaded = true;
            int loaded = Math.min(preloadTarget, frameCount);
            CLSLog.info(
                "Preloaded " + loaded + " of " + frameCount + " animated Mojang logo frames"
                    + (frameCacheLimit > 0 ? " (frame cache size: " + frameCacheLimit + ")" : "")
            );
        }
    }

    private void preloadFrame(MinecraftDisplayerRenderer renderer, int index) {
        loadTexture(renderer, frameLocations[index]);
        if (frameCacheLimit > 0) {
            loadedFrameOrder.put(index, Boolean.TRUE);
        }
    }

    private void ensureFrameWindow(MinecraftDisplayerRenderer renderer, int currentIndex) {
        if (frameCacheLimit <= 0 || frameLocations == null) {
            return;
        }
        int lookahead = Math.max(2, frameCacheLimit / 4);
        int last = Math.min(frameCount - 1, currentIndex + lookahead);
        for (int i = currentIndex; i <= last; i++) {
            ensureFrameLoaded(renderer, i);
        }
    }

    private void ensureFrameLoaded(MinecraftDisplayerRenderer renderer, int index) {
        if (loadedFrameOrder.remove(index) != null) {
            loadedFrameOrder.put(index, Boolean.TRUE);
            return;
        }
        loadTexture(renderer, frameLocations[index]);
        loadedFrameOrder.put(index, Boolean.TRUE);
        trimFrameCache(renderer, index);
    }

    private void trimFrameCache(MinecraftDisplayerRenderer renderer, int keepIndex) {
        if (frameCacheLimit <= 0) {
            return;
        }
        Iterator<Integer> iterator = loadedFrameOrder.keySet().iterator();
        while (loadedFrameOrder.size() > frameCacheLimit && iterator.hasNext()) {
            int index = iterator.next();
            if (index == keepIndex) {
                continue;
            }
            iterator.remove();
            renderer.textureManager.deleteTexture(frameLocations[index]);
        }
    }

    private void loadTexture(MinecraftDisplayerRenderer renderer, ResourceLocation location) {
        ITextureObject texture = renderer.textureManager.getTexture(location);
        if (texture != null) {
            return;
        }
        ClsTexture smooth = new ClsTexture(location, true, true);
        if (!renderer.textureManager.loadTexture(location, smooth) && !preloadErrorLogged) {
            preloadErrorLogged = true;
            CLSLog.warn("Failed to preload the animated Mojang logo frame " + location);
        }
    }

    private void updateLogoAspect() {
        if (sheetTexture != null) {
            BufferedImage image = readImage(sheetTexture);
            if (image != null) {
                int columns = Math.max(1, sheetColumns);
                int rows = Math.max(1, sheetRows);
                logoAspect = (image.getWidth() / (float) columns) / (image.getHeight() / (float) rows);
            }
        } else if (frameLocations != null && frameLocations != BUILTIN_FRAME_TEXTURES) {
            BufferedImage image = readImage(frameLocations[0]);
            if (image != null && image.getHeight() > 0) {
                logoAspect = image.getWidth() / (float) image.getHeight();
            }
        }
    }

    private static BufferedImage readImage(ResourceLocation location) {
        try (InputStream stream = TextureLoader.openResourceStream(location)) {
            if (stream != null) {
                return ImageIO.read(stream);
            }
        } catch (Exception e) {
            CLSLog.warn("Failed to read the dimensions of the animated Mojang logo image " + location, e);
        }
        return null;
    }

    private void drawLogo(
        MinecraftDisplayerRenderer renderer, double width, double height, float cycleTime, float animDuration
    ) {
        float opacity = getLogoOpacity(cycleTime);
        if (opacity <= 0) {
            return;
        }

        if (customLogo != null) {
            drawCustomLogo(renderer, width, height, cycleTime, animDuration, opacity);
            return;
        }

        int index = getFrameIndex(cycleTime, animDuration);
        double logoScale = Math.min(width * 0.75, height) * 0.24;
        int renderHeight = (int) logoScale;
        int renderWidth = (int) (renderHeight * logoAspect);
        int x = (int) (width / 2.0 - renderWidth / 2.0);
        int y = (int) ((height - 28) / 2.0 - renderHeight / 2.0);

        if (sheetTexture != null) {
            int columns = Math.max(1, sheetColumns);
            int rows = Math.max(1, sheetRows);
            int safeIndex = Math.max(0, Math.min(index, columns * rows - 1));
            int column = safeIndex % columns;
            int row = safeIndex / columns;
            drawTextureRegion(
                renderer, sheetTexture, x, y, renderWidth, renderHeight, column / (float) columns,
                row / (float) rows, (column + 1) / (float) columns, (row + 1) / (float) rows, AnimatedMojangConfig.getLogo(),
                opacity
            );
        } else {
            ensureFrameWindow(renderer, index);
            drawTexture(
                renderer, frameLocations[index], x, y, renderWidth, renderHeight, AnimatedMojangConfig.getLogo(),
                opacity
            );
        }
    }

    private void drawCustomLogo(
        MinecraftDisplayerRenderer renderer, double width, double height, float cycleTime, float animDuration,
        float opacity
    ) {
        double logoScale = Math.min(width * 0.75, height) * 0.24;
        float aspect = customLogo.getAspect();
        int renderHeight = (int) logoScale;
        int renderWidth = (int) (renderHeight * aspect);
        double maxWidth = width * 0.75;
        if (renderWidth > maxWidth) {
            renderWidth = (int) maxWidth;
            renderHeight = (int) (renderWidth / aspect);
        }
        int x = (int) (width / 2.0 - renderWidth / 2.0);
        int y = (int) ((height - 28) / 2.0 - renderHeight / 2.0);
        float progress = animDuration <= FADE_IN ? 1F : (cycleTime - FADE_IN) / (animDuration - FADE_IN);
        customLogo.render(
            renderer, x, y, renderWidth, renderHeight, progress, opacity, AnimatedMojangConfig.scrambleTileSize,
            AnimatedMojangConfig.scrambleStrength, AnimatedMojangConfig.scrambleStagger
        );
    }

    private void drawStudios(MinecraftDisplayerRenderer renderer, double width, double height, float opacity) {
        if (opacity <= 0) {
            return;
        }
        double logoScale = Math.min(width * 0.75, height) * 0.3;
        int logoHeight = (int) logoScale;
        int logoY = (int) (height / 2.0 - logoHeight / 2.0);

        int studiosHeight = (int) (logoHeight * 0.3);
        int studiosWidth = (int) (studiosHeight * STUDIOS_ASPECT);
        int studiosX = (int) (width / 2.0 - studiosWidth / 2.0);
        int studiosY = logoY + logoHeight - 25;

        drawTexture(
            renderer, STUDIOS_TEXTURE, studiosX, studiosY, studiosWidth, studiosHeight,
            AnimatedMojangConfig.getStudios(), opacity
        );
    }

    private void drawProgressBar(double width, double height) {
        double progress = Math.max(0.0, Math.min(1.0, smoothedProgress));
        int centerX = (int) (width / 2.0);
        int halfWidth = (int) (Math.min(width * 0.75, height) * 0.25 * 4.0 * 0.5);
        int barY = (int) (height * 0.8325);

        int x1 = centerX - halfWidth;
        int x2 = centerX + halfWidth;
        int y1 = barY - 5;
        int y2 = barY + 5;

        int barWidth = x2 - x1;
        int filled = Math.min((int) Math.ceil((barWidth - 2) * progress), barWidth - 4);

        int barColor = AnimatedMojangConfig.getBar();
        int backgroundColor = AnimatedMojangConfig.getBarBackground();
        int borderColor = AnimatedMojangConfig.getBorder();

        drawFill(x1 + 1, y1, x2 - 1, y1 + 1, borderColor);
        drawFill(x1 + 1, y2 - 1, x2 - 1, y2, borderColor);
        drawFill(x1, y1, x1 + 1, y2, borderColor);
        drawFill(x2 - 1, y1, x2, y2, borderColor);
        drawFill(x1 + 1, y1 + 1, x2 - 1, y2 - 1, backgroundColor);
        drawFill(x1 + 2, y1 + 2, x1 + 2 + filled, y2 - 2, barColor);
    }

    private void drawFill(double x1, double y1, double x2, double y2, int argb) {
        int alpha = (argb >>> 24) & 0xFF;
        if (alpha <= 0 || x2 <= x1 || y2 <= y1) {
            return;
        }
        GL11.glDisable(GL11.GL_TEXTURE_2D);
        GL11.glColor4f(
            ((argb >>> 16) & 0xFF) / 255.0F, ((argb >>> 8) & 0xFF) / 255.0F, (argb & 0xFF) / 255.0F, alpha / 255.0F
        );

        BufferBuilder buffer = tessellator.getBuffer();
        buffer.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION);
        buffer.pos(x1, y2, 0).endVertex();
        buffer.pos(x2, y2, 0).endVertex();
        buffer.pos(x2, y1, 0).endVertex();
        buffer.pos(x1, y1, 0).endVertex();
        tessellator.draw();

        GL11.glEnable(GL11.GL_TEXTURE_2D);
        GL11.glColor4f(1, 1, 1, 1);
    }

    private void drawTexture(
        MinecraftDisplayerRenderer renderer, ResourceLocation location, int x, int y, int width, int height,
        int rgb, float opacity
    ) {
        drawTextureRegion(renderer, location, x, y, width, height, 0, 0, 1, 1, rgb, opacity);
    }

    private void drawTextureRegion(
        MinecraftDisplayerRenderer renderer, ResourceLocation location, int x, int y, int width, int height,
        float u0, float v0, float u1, float v1, int rgb, float opacity
    ) {
        int alpha = Math.max(0, Math.min(255, (int) (opacity * 255.0F + 0.5F)));
        if (alpha <= 0 || width <= 0 || height <= 0) {
            return;
        }

        bindTexture(renderer, location);

        GL11.glColor4f(
            ((rgb >>> 16) & 0xFF) / 255.0F, ((rgb >>> 8) & 0xFF) / 255.0F, (rgb & 0xFF) / 255.0F, alpha / 255.0F
        );

        BufferBuilder buffer = tessellator.getBuffer();
        buffer.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_TEX);
        buffer.pos(x, y + height, 0).tex(u0, v1).endVertex();
        buffer.pos(x + width, y + height, 0).tex(u1, v1).endVertex();
        buffer.pos(x + width, y, 0).tex(u1, v0).endVertex();
        buffer.pos(x, y, 0).tex(u0, v0).endVertex();
        tessellator.draw();

        GL11.glColor4f(1, 1, 1, 1);
    }

    private void bindTexture(MinecraftDisplayerRenderer renderer, ResourceLocation location) {
        ITextureObject texture = renderer.textureManager.getTexture(location);
        if (texture == null) {
            ClsTexture smooth = new ClsTexture(location, true, true);
            if (renderer.textureManager.loadTexture(location, smooth)) {
                texture = smooth;
            } else {
                TextureLoader.bindTexture(renderer.textureManager, location);
                return;
            }
        }

        int glTextureId = texture.getGlTextureId();
        if (glTextureId == -1) {
            TextureLoader.bindTexture(renderer.textureManager, location);
        } else {
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, glTextureId);
        }
    }

    private boolean tryPlayStartupSound() {
        if (!AnimatedMojangConfig.playSound || soundFailed) {
            return true;
        }
        try {
            Minecraft minecraft = Minecraft.getMinecraft();
            if (minecraft == null) {
                return false;
            }
            SoundHandler soundHandler = minecraft.getSoundHandler();
            if (soundHandler == null || soundHandler.getAccessor(STARTUP_SOUND) == null) {
                // The sound registry hasn't been loaded yet, try again next frame.
                return false;
            }
            soundHandler.playSound(PositionedSoundRecord.getMasterRecord(new SoundEvent(STARTUP_SOUND), 1.0F));
            return true;
        } catch (Throwable t) {
            soundFailed = true;
            CLSLog.warn("Failed to play the animated Mojang logo startup sound!", t);
            return true;
        }
    }

    private static float getLogoOpacity(float cycleTime) {
        return clamp01(cycleTime / FADE_IN);
    }

    private static float getStudiosOpacity(float cycleTime, float animDuration) {
        float start = animDuration + 0.2F;
        return clamp01((cycleTime - start) / 0.4F);
    }

    private int getFrameIndex(float cycleTime, float animDuration) {
        if (frameCount <= 1 || animDuration <= FADE_IN) {
            return 0;
        }
        if (cycleTime <= FADE_IN) {
            return 0;
        }
        float progress = (cycleTime - FADE_IN) / (animDuration - FADE_IN);
        int index = (int) (progress * (frameCount - 1));
        return Math.max(0, Math.min(frameCount - 1, index));
    }

    private static float clamp01(float value) {
        return Math.max(0.0F, Math.min(1.0F, value));
    }

    @Override
    public String getLocation() {
        // This renderer loads its own textures, so there is no single texture for TextureAnimator to pre-scan.
        return null;
    }
}
