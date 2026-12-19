package alexiil.mc.mod.load.world;

import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.awt.image.ConvolveOp;
import java.awt.image.Kernel;
import java.io.IOException;
import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;

import org.lwjgl.opengl.GL11;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.TextureUtil;
import net.minecraft.util.ResourceLocation;

import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import alexiil.mc.mod.load.render.TextureLoader;

/**
 * The background used by the in-game loading screens (entering a world, downloading terrain).
 *
 * <p>It plays the bundled terrain screenshots as a looping background: every slide stays sharp for a few seconds and
 * then cross-fades into the next one through a blurred copy.</p>
 */
@SideOnly(Side.CLIENT)
public final class WorldLoadingBackground {

    private static final int FRAME_COUNT = 34;
    /** How long a slide remains sharp before the next one starts to appear. */
    private static final int FRAME_HOLD_MILLIS = 5_000;
    /** Duration of the blurry cross-fade between two slides. */
    private static final int TRANSITION_MILLIS = 1_400;
    private static final int DOT_ANIMATION_MILLIS = 350;
    private static final int BLUR_WIDTH = 160;
    private static final int BLUR_HEIGHT = 90;

    private static final ResourceLocation[] FRAMES = createFrames();
    private static final Map<Integer, DynamicTexture> BLURRED_TEXTURES = new HashMap<>();
    private static final boolean[] BLUR_FAILED = new boolean[FRAME_COUNT];
    private static int nextBlurIndex;

    private WorldLoadingBackground() {}

    public static void render(Minecraft minecraft, int width, int height) {
        preloadNextBlurredFrame(minecraft);

        GL11.glDisable(GL11.GL_LIGHTING);
        GL11.glDisable(GL11.GL_FOG);
        GL11.glDisable(GL11.GL_DEPTH_TEST);
        GL11.glEnable(GL11.GL_TEXTURE_2D);
        GL11.glEnable(GL11.GL_BLEND);
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
        GL11.glColor4f(1, 1, 1, 1);

        long slideDuration = FRAME_HOLD_MILLIS + TRANSITION_MILLIS;
        long animationTime = Minecraft.getSystemTime();
        int frame = (int) ((animationTime / slideDuration) % FRAME_COUNT);
        long slideTime = animationTime % slideDuration;

        if (slideTime < FRAME_HOLD_MILLIS) {
            drawImage(minecraft, FRAMES[frame], width, height, 1.0F);
        } else {
            int nextFrame = (frame + 1) % FRAME_COUNT;
            float transition = (float) (slideTime - FRAME_HOLD_MILLIS) / (float) TRANSITION_MILLIS;
            transition = smoothStep(transition);
            float blurAmount = (float) Math.sin(Math.PI * transition);

            DynamicTexture currentBlur = getBlurredTexture(minecraft, frame);
            DynamicTexture nextBlur = getBlurredTexture(minecraft, nextFrame);

            // The two sharp images cross-fade, while their blurred copies take over in the middle of the transition.
            drawImage(minecraft, FRAMES[frame], width, height, 1.0F - transition);
            drawTexture(currentBlur == null ? null : currentBlur, minecraft, FRAMES[frame], width, height,
                (1.0F - transition) * blurAmount);
            drawImage(minecraft, FRAMES[nextFrame], width, height, transition);
            drawTexture(nextBlur == null ? null : nextBlur, minecraft, FRAMES[nextFrame], width, height,
                transition * blurAmount);
        }

        GL11.glColor4f(1, 1, 1, 1);
        GL11.glEnable(GL11.GL_TEXTURE_2D);
    }

    public static String getAnimatedLoadingText() {
        int dots = (int) ((Minecraft.getSystemTime() / DOT_ANIMATION_MILLIS) % 4);
        StringBuilder text = new StringBuilder("Loading");
        for (int i = 0; i < dots; ++i) {
            text.append('.');
        }
        return text.toString();
    }

    /** Builds one low-resolution blurred copy per rendered frame so a slide change never has to wait for a decode. */
    private static void preloadNextBlurredFrame(Minecraft minecraft) {
        int frame = nextBlurIndex;
        nextBlurIndex = (nextBlurIndex + 1) % FRAME_COUNT;
        if (!BLURRED_TEXTURES.containsKey(frame) && !BLUR_FAILED[frame]) {
            createBlurredTexture(minecraft, frame);
        }
    }

    private static DynamicTexture getBlurredTexture(Minecraft minecraft, int frame) {
        DynamicTexture texture = BLURRED_TEXTURES.get(frame);
        if (texture == null && !BLUR_FAILED[frame]) {
            texture = createBlurredTexture(minecraft, frame);
        }
        return texture;
    }

    private static DynamicTexture createBlurredTexture(Minecraft minecraft, int frame) {
        InputStream inputStream = null;
        try {
            inputStream = TextureLoader.openResourceStream(FRAMES[frame]);
            if (inputStream == null) {
                throw new IOException("Missing background " + FRAMES[frame]);
            }
            BufferedImage source = TextureUtil.readBufferedImage(inputStream);
            if (source == null) {
                throw new IOException("Empty background " + FRAMES[frame]);
            }

            BufferedImage reduced = new BufferedImage(BLUR_WIDTH, BLUR_HEIGHT, BufferedImage.TYPE_INT_ARGB);
            Graphics2D graphics = reduced.createGraphics();
            graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            graphics.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_SPEED);
            graphics.drawImage(source, 0, 0, BLUR_WIDTH, BLUR_HEIGHT, null);
            graphics.dispose();

            BufferedImage blurred = new BufferedImage(BLUR_WIDTH, BLUR_HEIGHT, BufferedImage.TYPE_INT_ARGB);
            new ConvolveOp(new Kernel(5, 5, gaussianKernel()), ConvolveOp.EDGE_NO_OP, null).filter(reduced, blurred);

            DynamicTexture texture = new DynamicTexture(blurred);
            // DynamicTexture defaults to nearest filtering; linear filtering matters once it is enlarged.
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, texture.getGlTextureId());
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
            BLURRED_TEXTURES.put(frame, texture);
            return texture;
        } catch (IOException | RuntimeException exception) {
            BLUR_FAILED[frame] = true;
            return null;
        } finally {
            if (inputStream != null) {
                try {
                    inputStream.close();
                } catch (IOException ignored) {
                    // The sharp source image remains usable without its blurred copy.
                }
            }
        }
    }

    private static void drawTexture(DynamicTexture texture, Minecraft minecraft, ResourceLocation fallback, int width,
        int height, float alpha) {
        if (texture == null) {
            drawImage(minecraft, fallback, width, height, alpha);
            return;
        }
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, texture.getGlTextureId());
        drawQuad(width, height, alpha);
    }

    private static void drawImage(Minecraft minecraft, ResourceLocation texture, int width, int height, float alpha) {
        TextureLoader.bindTexture(minecraft.getTextureManager(), texture);
        drawQuad(width, height, alpha);
    }

    private static void drawQuad(int width, int height, float alpha) {
        GL11.glColor4f(1, 1, 1, alpha);
        GL11.glEnable(GL11.GL_TEXTURE_2D);
        GL11.glBegin(GL11.GL_QUADS);
        GL11.glTexCoord2f(0.0F, 1.0F);
        GL11.glVertex2f(0.0F, height);
        GL11.glTexCoord2f(1.0F, 1.0F);
        GL11.glVertex2f(width, height);
        GL11.glTexCoord2f(1.0F, 0.0F);
        GL11.glVertex2f(width, 0.0F);
        GL11.glTexCoord2f(0.0F, 0.0F);
        GL11.glVertex2f(0.0F, 0.0F);
        GL11.glEnd();
    }

    private static float[] gaussianKernel() {
        float[] gaussian = new float[] { //
            1.0F, 4.0F, 6.0F, 4.0F, 1.0F, //
            4.0F, 16.0F, 24.0F, 16.0F, 4.0F, //
            6.0F, 24.0F, 36.0F, 24.0F, 6.0F, //
            4.0F, 16.0F, 24.0F, 16.0F, 4.0F, //
            1.0F, 4.0F, 6.0F, 4.0F, 1.0F //
        };
        for (int i = 0; i < gaussian.length; ++i) {
            gaussian[i] /= 256.0F;
        }
        return gaussian;
    }

    private static float smoothStep(float value) {
        value = Math.max(0.0F, Math.min(1.0F, value));
        return value * value * (3.0F - 2.0F * value);
    }

    private static ResourceLocation[] createFrames() {
        ResourceLocation[] frames = new ResourceLocation[FRAME_COUNT];
        for (int i = 0; i < FRAME_COUNT; ++i) {
            frames[i] = new ResourceLocation("customloadingscreen", "textures/loading/backgrounds/" + (i + 1) + ".jpg");
        }
        return frames;
    }
}
