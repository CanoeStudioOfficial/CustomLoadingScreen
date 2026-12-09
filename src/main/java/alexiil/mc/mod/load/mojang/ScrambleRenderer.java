package alexiil.mc.mod.load.mojang;

import java.awt.image.BufferedImage;
import java.io.InputStream;

import javax.imageio.ImageIO;

import org.lwjgl.opengl.GL11;

import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.texture.ITextureObject;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.util.ResourceLocation;

import alexiil.mc.mod.load.CLSLog;
import alexiil.mc.mod.load.render.ClsTexture;
import alexiil.mc.mod.load.render.MinecraftDisplayerRenderer;
import alexiil.mc.mod.load.render.TextureLoader;

/** Draws an image as scrambled tiles (or glitched scanlines) that reassemble as {@code progress} goes from 0 to 1.
 * <p>
 * Used both by the built-in animated Mojang screen (as a replacement for the pre-rendered frames) and by the
 * standalone {@code builtin/scramble_image} render type. */
public final class ScrambleRenderer {
    public static final String MODE_TILES = "tiles";
    public static final String MODE_SCANLINES = "scanlines";

    private static final float DEFAULT_ASPECT = 2400.0F / 514.0F;

    private final ResourceLocation texture;
    private final String mode;
    private final boolean rotation;
    private final int seed;

    private final Tessellator tessellator = new Tessellator(0x100);

    private float aspect = -1;
    private boolean aspectLoaded = false;
    private boolean textureFailed = false;

    public ScrambleRenderer(ResourceLocation texture, String mode, boolean rotation, int seed) {
        this.texture = texture;
        this.mode = sanitiseMode(mode);
        this.rotation = rotation;
        this.seed = seed;
    }

    public static String sanitiseMode(String mode) {
        return MODE_SCANLINES.equalsIgnoreCase(mode) ? MODE_SCANLINES : MODE_TILES;
    }

    /** Returns the width / height ratio of the image, falling back to the Mojang logo ratio. */
    public float getAspect() {
        if (!aspectLoaded) {
            aspectLoaded = true;
            try (InputStream stream = TextureLoader.openResourceStream(texture)) {
                if (stream != null) {
                    BufferedImage image = ImageIO.read(stream);
                    if (image != null && image.getHeight() > 0) {
                        aspect = image.getWidth() / (float) image.getHeight();
                    }
                }
            } catch (Exception e) {
                CLSLog.warn("Failed to read the dimensions of the scramble image " + texture, e);
            }
            if (aspect <= 0) {
                aspect = DEFAULT_ASPECT;
            }
        }
        return aspect;
    }

    public void render(
        MinecraftDisplayerRenderer renderer, double x, double y, double width, double height, float progress,
        float alpha, double tileSize, double strength, double stagger
    ) {
        if (width <= 0 || height <= 0 || alpha <= 0.01F || tileSize <= 0) {
            return;
        }
        if (!bindTexture(renderer)) {
            return;
        }

        progress = clamp01(progress);
        GL11.glPushMatrix();
        GL11.glTranslated(x, y, 0);

        if (MODE_SCANLINES.equals(mode)) {
            drawScanlines(width, height, progress, alpha, tileSize, strength, stagger);
        } else {
            drawTiles(width, height, progress, alpha, tileSize, strength, stagger);
        }

        GL11.glPopMatrix();
        GL11.glColor4f(1, 1, 1, 1);
    }

    private void drawTiles(
        double width, double height, float progress, float alpha, double tileSize, double strength, double stagger
    ) {
        int columns = Math.max(1, (int) Math.ceil(width / tileSize));
        int rows = Math.max(1, (int) Math.ceil(height / tileSize));
        double tileWidth = width / columns;
        double tileHeight = height / rows;

        for (int row = 0; row < rows; row++) {
            for (int column = 0; column < columns; column++) {
                int index = row * columns + column;
                float eased = ease(tileProgress(index, progress, stagger));

                double dx = (random(index, 11) * 2.0 - 1.0) * width * strength * (1.0 - eased);
                double dy = (random(index, 12) * 2.0 - 1.0) * height * strength * (1.0 - eased);
                // Keep any optional rotation subtle instead of the previous full 180 degrees.
                float angle = rotation ? (float) ((random(index, 13) * 2.0 - 1.0) * 40.0 * (1.0 - eased)) : 0;
                float startAlpha = (float) (0.6 + 0.4 * random(index, 15));
                float tileAlpha = alpha * (startAlpha + (1.0F - startAlpha) * eased);
                if (tileAlpha <= 0.01F) {
                    continue;
                }

                double tileX = column * tileWidth;
                double tileY = row * tileHeight;
                double centerX = tileX + tileWidth / 2.0;
                double centerY = tileY + tileHeight / 2.0;

                GL11.glPushMatrix();
                GL11.glTranslated(centerX + dx, centerY + dy, 0);
                if (angle != 0) {
                    GL11.glRotated(angle, 0, 0, 1);
                }
                GL11.glTranslated(-centerX, -centerY, 0);
                GL11.glColor4f(1, 1, 1, tileAlpha);

                drawQuad(
                    tileX, tileY, tileWidth, tileHeight, column / (double) columns, row / (double) rows,
                    (column + 1.0) / columns, (row + 1.0) / rows
                );

                GL11.glPopMatrix();
            }
        }
    }

    private void drawScanlines(
        double width, double height, float progress, float alpha, double tileSize, double strength, double stagger
    ) {
        int lines = Math.max(2, (int) Math.ceil(height / Math.max(2.0, tileSize)));
        double lineHeight = height / lines;

        for (int line = 0; line < lines; line++) {
            float eased = ease(tileProgress(line, progress, stagger));
            double dx = (random(line, 21) * 2.0 - 1.0) * width * strength * 0.5 * (1.0 - eased);
            double dy = (random(line, 22) * 2.0 - 1.0) * lineHeight * 0.25 * (1.0 - eased);
            float startAlpha = (float) (0.6 + 0.4 * random(line, 23));
            float lineAlpha = alpha * (startAlpha + (1.0F - startAlpha) * eased);
            if (lineAlpha <= 0.01F) {
                continue;
            }

            GL11.glColor4f(1, 1, 1, lineAlpha);
            drawQuad(
                dx, line * lineHeight + dy, width, lineHeight, 0, line / (double) lines, 1,
                (line + 1.0) / lines
            );
        }
    }

    private void drawQuad(
        double x, double y, double width, double height, double u0, double v0, double u1, double v1
    ) {
        BufferBuilder buffer = tessellator.getBuffer();
        buffer.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_TEX);
        buffer.pos(x, y + height, 0).tex(u0, v1).endVertex();
        buffer.pos(x + width, y + height, 0).tex(u1, v1).endVertex();
        buffer.pos(x + width, y, 0).tex(u1, v0).endVertex();
        buffer.pos(x, y, 0).tex(u0, v0).endVertex();
        tessellator.draw();
    }

    private boolean bindTexture(MinecraftDisplayerRenderer renderer) {
        if (textureFailed) {
            return false;
        }
        ITextureObject textureObject = renderer.textureManager.getTexture(texture);
        if (textureObject == null) {
            ClsTexture smooth = new ClsTexture(texture, true, true);
            if (renderer.textureManager.loadTexture(texture, smooth)) {
                textureObject = smooth;
            } else {
                textureFailed = true;
                CLSLog.warn("Failed to load the scramble image " + texture);
                return false;
            }
        }
        int glTextureId = textureObject.getGlTextureId();
        if (glTextureId == -1) {
            textureFailed = true;
            return false;
        }
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, glTextureId);
        return true;
    }

    private float tileProgress(int index, float progress, double stagger) {
        if (stagger <= 0) {
            return progress;
        }
        float start = (float) (random(index, 10) * stagger);
        return clamp01((progress - start) / (1.0F - (float) stagger));
    }

    private float random(int index, int salt) {
        long value = seed * 0x9E37_79B9_7F4A_7C15L;
        value += index * 0xC2B2_AE3D_27D4_EB4FL;
        value += salt * 0x1656_67B1_9E37_79F9L;
        value ^= value >>> 33;
        value *= 0xFF51_AFD7_ED55_8CCDL;
        value ^= value >>> 33;
        return (value & 0xFF_FFFFL) / (float) 0x100_0000;
    }

    private static float ease(float value) {
        float t = clamp01(value);
        // Gentle acceleration and deceleration, matching the softer feel of the original frame animation.
        if (t < 0.5F) {
            return 4.0F * t * t * t;
        }
        float inverse = -2.0F * t + 2.0F;
        return 1.0F - inverse * inverse * inverse / 2.0F;
    }

    private static float clamp01(float value) {
        return Math.max(0.0F, Math.min(1.0F, value));
    }
}
