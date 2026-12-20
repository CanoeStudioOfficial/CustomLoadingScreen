package alexiil.mc.mod.load.world;

import java.lang.reflect.Field;

import net.minecraft.client.Minecraft;
import net.minecraft.client.LoadingScreenRenderer;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.shader.Framebuffer;
import net.minecraft.util.MinecraftError;

import net.minecraftforge.fml.common.ObfuscationReflectionHelper;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import alexiil.mc.mod.load.CustomLoadingScreen;

/**
 * Replaces the vanilla loading renderer so that world loading uses {@link WorldLoadingBackground}.
 *
 * <p>Based on the vanilla 1.12.2 implementation, keeping the same framebuffer and text handling.</p>
 */
@SideOnly(Side.CLIENT)
public class WorldLoadingRenderer extends LoadingScreenRenderer {

    /** {@code Minecraft.running} is package-private; vanilla's own loading renderer lives in that package. */
    private static final Field RUNNING_FIELD = findRunningField();

    private final Minecraft minecraft;
    private final Framebuffer framebuffer;
    private final int framebufferWidth;
    private final int framebufferHeight;
    private String message = "";
    private String currentlyDisplayedText = "";
    private long systemTime = Minecraft.getSystemTime();
    private boolean loadingSuccess;
    private boolean released;

    /*
     * Minecraft.resize() creates a fresh renderer. Keep the latest text so a resize does not briefly reset the
     * loading screen to an empty state while the current operation continues.
     */
    private static volatile String lastMessage = "";
    private static volatile String lastCurrentlyDisplayedText = "";

    public WorldLoadingRenderer(Minecraft minecraft) {
        super(minecraft);
        this.minecraft = minecraft;
        this.framebufferWidth = minecraft.displayWidth;
        this.framebufferHeight = minecraft.displayHeight;
        this.framebuffer = new Framebuffer(this.framebufferWidth, this.framebufferHeight, false);
        this.framebuffer.setFramebufferFilter(9728);
        this.message = lastMessage;
        this.currentlyDisplayedText = lastCurrentlyDisplayedText;
    }

    public boolean matchesDisplaySize(int width, int height) {
        return !this.released && this.framebufferWidth == width && this.framebufferHeight == height;
    }

    /** Releases the framebuffer. Only has an effect once, and the renderer must not be used afterwards. */
    public void release() {
        if (!this.released) {
            this.released = true;
            this.framebuffer.deleteFramebuffer();
        }
    }

    @Override
    public void resetProgressAndMessage(String message) {
        this.loadingSuccess = false;
        this.message = "";
        lastMessage = "";
        this.currentlyDisplayedText = message;
        lastCurrentlyDisplayedText = message;
        super.resetProgressAndMessage(message);
    }

    @Override
    public void displaySavingString(String message) {
        this.loadingSuccess = true;
        this.message = "";
        lastMessage = "";
        this.currentlyDisplayedText = message;
        lastCurrentlyDisplayedText = message;
        super.displaySavingString(message);
    }

    @Override
    public void displayLoadingString(String message) {
        this.message = message;
        lastMessage = message;
        this.systemTime = 0L;
        super.displayLoadingString(message);
        this.systemTime = 0L;
    }

    @Override
    public void setLoadingProgress(int progress) {
        if (!CustomLoadingScreen.worldLoadingScreen) {
            super.setLoadingProgress(progress);
            return;
        }

        if (!isRunning(this.minecraft)) {
            if (!this.loadingSuccess) {
                throw new MinecraftError();
            }
            return;
        }

        long time = Minecraft.getSystemTime();
        if (time - this.systemTime < 100L) {
            return;
        }

        this.systemTime = time;
        ScaledResolution scaledResolution = new ScaledResolution(this.minecraft);
        int scaleFactor = scaledResolution.getScaleFactor();
        int width = scaledResolution.getScaledWidth();
        int height = scaledResolution.getScaledHeight();

        if (OpenGlHelper.isFramebufferEnabled()) {
            this.framebuffer.framebufferClear();
        } else {
            GlStateManager.clear(256);
        }

        this.framebuffer.bindFramebuffer(false);
        GlStateManager.matrixMode(5889);
        GlStateManager.loadIdentity();
        GlStateManager.ortho(0.0D, scaledResolution.getScaledWidth_double(),
            scaledResolution.getScaledHeight_double(), 0.0D, 100.0D, 300.0D);
        GlStateManager.matrixMode(5888);
        GlStateManager.loadIdentity();
        GlStateManager.translate(0.0F, 0.0F, -200.0F);

        if (!OpenGlHelper.isFramebufferEnabled()) {
            GlStateManager.clear(16640);
        }

        WorldLoadingBackground.render(this.minecraft, width, height);

        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA,
            GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA, GlStateManager.SourceFactor.ONE,
            GlStateManager.DestFactor.ZERO);

        String detailText = this.message.isEmpty() ? this.currentlyDisplayedText : this.message;
        int textY = height / 2 - 12;
        if (!detailText.isEmpty()) {
            this.minecraft.fontRenderer.drawStringWithShadow(detailText,
                (width - this.minecraft.fontRenderer.getStringWidth(detailText)) / 2.0F, textY, 0xFFFFFF);
        }
        String progressText = progress < 0 ? "" : progress + "%";
        if (!progressText.isEmpty()) {
            this.minecraft.fontRenderer.drawStringWithShadow(progressText,
                (width - this.minecraft.fontRenderer.getStringWidth(progressText)) / 2.0F, textY + 14.0F, 0xFFFFFF);
        }

        this.framebuffer.unbindFramebuffer();
        if (OpenGlHelper.isFramebufferEnabled()) {
            this.framebuffer.framebufferRender(width * scaleFactor, height * scaleFactor);
        }
        this.minecraft.updateDisplay();

        try {
            Thread.yield();
        } catch (Exception ignored) {
            // Keep the vanilla renderer's best-effort yield behavior.
        }
    }

    private static Field findRunningField() {
        try {
            return ObfuscationReflectionHelper.findField(Minecraft.class, "running");
        } catch (RuntimeException ignored) {
            return null;
        }
    }

    /** Mirrors vanilla's shutdown guard; assumes the game is running if the field cannot be read. */
    private static boolean isRunning(Minecraft minecraft) {
        if (RUNNING_FIELD == null) {
            return true;
        }
        try {
            return RUNNING_FIELD.getBoolean(minecraft);
        } catch (IllegalAccessException ignored) {
            return true;
        }
    }
}
