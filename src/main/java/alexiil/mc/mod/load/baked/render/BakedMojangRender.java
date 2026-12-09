package alexiil.mc.mod.load.baked.render;

import java.util.ArrayDeque;
import java.util.Deque;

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
 * The animation is driven by the standard CLS expression variables ({@code time}, {@code percentage},
 * {@code screen_width} and {@code screen_height}) so it can be selected with {@code screen_config} =
 * {@code builtin/animated_mojang}. */
public class BakedMojangRender extends BakedRender {
    private static final int FRAME_COUNT = 79;
    private static final int FRAME_FPS = 25;
    private static final float FADE_IN = 0.3F;
    /** Extra time the last animation state is kept before it hands back to the (static) loading screen. */
    private static final float FINISH_DELAY = 1.0F;
    /** The number of frame textures that are kept uploaded at once. */
    private static final int MAX_LOADED_FRAMES = 12;
    private static final float LOGO_ASPECT = 2400.0F / 514.0F;
    private static final float STUDIOS_ASPECT = 2240.0F / 360.0F;

    private static final ResourceLocation STUDIOS_TEXTURE
        = new ResourceLocation("customloadingscreen", "textures/mojang/studios.png");
    private static final ResourceLocation STARTUP_SOUND
        = new ResourceLocation("customloadingscreen", "startup");
    private static final ResourceLocation[] FRAME_TEXTURES = new ResourceLocation[FRAME_COUNT];

    static {
        for (int i = 0; i < FRAME_COUNT; i++) {
            FRAME_TEXTURES[i] = new ResourceLocation(
                "customloadingscreen", "textures/mojang/frames/frame_" + String.format("%04d", i + 1) + ".png"
            );
        }
    }

    /** Whether the intro has already finished at least once in this game session. */
    private static boolean hasPlayedOnce = false;

    private final INodeDouble time;
    private final INodeDouble percentage;
    private final INodeDouble screenWidth;
    private final INodeDouble screenHeight;
    /** Non-null when a custom_logo is configured, in which case the image is scrambled procedurally. */
    private final ScrambleRenderer customLogo;

    private final Tessellator tessellator = new Tessellator(0x100);
    private final Deque<ResourceLocation> loadedFrames = new ArrayDeque<ResourceLocation>();

    private double timeValue, percentageValue, screenWidthValue, screenHeightValue;
    private double firstRenderTime = Double.NaN;
    private int lastCycleIndex = -1;
    private boolean soundPlayedForCycle = false;
    private boolean soundFailed = false;
    private ResourceLocation lastBoundFrame = null;

    public BakedMojangRender(FunctionContext context) throws InvalidExpressionException {
        time = GenericExpressionCompiler.compileExpressionDouble("time", context);
        percentage = GenericExpressionCompiler.compileExpressionDouble("percentage", context);
        screenWidth = GenericExpressionCompiler.compileExpressionDouble("screen_width", context);
        screenHeight = GenericExpressionCompiler.compileExpressionDouble("screen_height", context);
        customLogo = createCustomLogo();
    }

    private static ScrambleRenderer createCustomLogo() {
        String path = AnimatedMojangConfig.customLogo;
        if (path == null || path.trim().isEmpty()) {
            return null;
        }
        try {
            return new ScrambleRenderer(
                new ResourceLocation(path.trim()), AnimatedMojangConfig.scrambleMode,
                AnimatedMojangConfig.scrambleRotation, AnimatedMojangConfig.scrambleSeed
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

        GL11.glDisable(GL11.GL_ALPHA_TEST);
        try {
            drawFill(0, 0, width, height, AnimatedMojangConfig.getBackground());
            drawProgressBar(width, height);
            renderIntro(renderer, width, height);
        } finally {
            GL11.glColor4f(1, 1, 1, 1);
            GL11.glEnable(GL11.GL_ALPHA_TEST);
        }
    }

    private void renderIntro(MinecraftDisplayerRenderer renderer, double width, double height) {
        if (Double.isNaN(firstRenderTime)) {
            firstRenderTime = timeValue;
        }
        double localTime = Math.max(0.0, timeValue - firstRenderTime);
        float animDuration = AnimatedMojangConfig.animationSeconds;
        float cycle = animDuration + 0.6F + AnimatedMojangConfig.holdSeconds + FINISH_DELAY;

        if (AnimatedMojangConfig.onlyPlayOnce && hasPlayedOnce) {
            drawStudios(renderer, width, height, 1.0F);
            return;
        }

        int cycleIndex = (int) Math.floor(localTime / cycle);
        float cycleTime = (float) (localTime - cycleIndex * cycle);

        if (AnimatedMojangConfig.onlyPlayOnce && localTime >= cycle) {
            hasPlayedOnce = true;
            drawStudios(renderer, width, height, 1.0F);
            return;
        }

        if (cycleIndex != lastCycleIndex) {
            lastCycleIndex = cycleIndex;
            soundPlayedForCycle = false;
        }
        if (!soundPlayedForCycle) {
            soundPlayedForCycle = tryPlayStartupSound();
        }

        drawLogo(renderer, width, height, cycleTime, animDuration);
        drawStudios(renderer, width, height, getStudiosOpacity(cycleTime, animDuration));
    }

    private void drawLogo(
        MinecraftDisplayerRenderer renderer, double width, double height, float cycleTime, float animDuration
    ) {
        float opacity = getLogoOpacity(cycleTime);
        if (opacity <= 0) {
            return;
        }

        if (customLogo != null) {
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
            return;
        }

        double logoScale = Math.min(width * 0.75, height) * 0.24;
        int renderHeight = (int) logoScale;
        int renderWidth = (int) (renderHeight * LOGO_ASPECT);
        int x = (int) (width / 2.0 - renderWidth / 2.0);
        int y = (int) ((height - 28) / 2.0 - renderHeight / 2.0);

        drawTexture(
            renderer, FRAME_TEXTURES[getFrameIndex(cycleTime, animDuration)], x, y, renderWidth, renderHeight,
            AnimatedMojangConfig.getLogo(), opacity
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
        double progress = Math.max(0.0, Math.min(1.0, percentageValue));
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
        buffer.pos(x, y + height, 0).tex(0, 1).endVertex();
        buffer.pos(x + width, y + height, 0).tex(1, 1).endVertex();
        buffer.pos(x + width, y, 0).tex(1, 0).endVertex();
        buffer.pos(x, y, 0).tex(0, 0).endVertex();
        tessellator.draw();

        GL11.glColor4f(1, 1, 1, 1);
    }

    private void bindTexture(MinecraftDisplayerRenderer renderer, ResourceLocation location) {
        if (!location.equals(lastBoundFrame)) {
            lastBoundFrame = location;
            loadedFrames.remove(location);
            loadedFrames.addLast(location);
            while (loadedFrames.size() > MAX_LOADED_FRAMES) {
                ResourceLocation oldest = loadedFrames.pollFirst();
                if (oldest != null && !oldest.equals(location)) {
                    renderer.textureManager.deleteTexture(oldest);
                }
            }
        }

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

    private static int getFrameIndex(float cycleTime, float animDuration) {
        if (cycleTime <= FADE_IN || animDuration <= FADE_IN) {
            return 0;
        }
        float progress = (cycleTime - FADE_IN) / (animDuration - FADE_IN);
        int index = (int) (progress * (FRAME_COUNT - 1));
        return Math.max(0, Math.min(FRAME_COUNT - 1, index));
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
