package alexiil.mc.mod.load.animation;

import java.awt.image.BufferedImage;
import java.io.File;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.List;

import javax.imageio.ImageIO;

import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.Display;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;

import net.minecraft.util.math.MathHelper;

import alexiil.mc.mod.load.CLSLog;
import alexiil.mc.mod.load.CustomLoadingScreen;

/** A built-in version of the SplashAnimation mod. When a frame directory is configured (by default {@code animation/})
 * this plays the numbered frames full-screen, fades out and then lets the normal CLS loading screen continue. It is
 * completely independent from the JSON loading screen configuration. */
public final class SplashAnimationStage {
    private static final SplashAnimationStage INSTANCE = new SplashAnimationStage();

    private final boolean active;
    private final String frameDirectory;
    private final List<File> frames = new ArrayList<>();
    private final float frameDelay;
    private final float fadeOutTime;
    private final boolean scaleUp;
    private final boolean scaleDown;
    private final boolean filter;
    private final int backgroundColor;
    private final int bufferSize;

    private final Deque<BufferedImage> pendingImages = new ArrayDeque<>();
    private Thread loaderThread;

    private boolean glInitialised;
    private int animTexture;
    private int animTexWidth;
    private int animTexHeight;
    private int imageWidth;
    private int imageHeight;
    private int uploadedFrame = -1;
    private long startTime;

    private volatile boolean finished;
    private boolean shutdown;

    private SplashAnimationStage() {
        frameDirectory = CustomLoadingScreen.animationFrameDir;
        frameDelay = clamp((float) CustomLoadingScreen.animationFrameDelay, 0.005F, 1.0F);
        fadeOutTime = clamp((float) CustomLoadingScreen.animationFadeOut, 0.0F, 5.0F);
        scaleUp = CustomLoadingScreen.animationScaleUp;
        scaleDown = CustomLoadingScreen.animationScaleDown;
        filter = CustomLoadingScreen.animationFilter;
        backgroundColor = parseColour(CustomLoadingScreen.animationBackground);

        File dir = new File(frameDirectory);
        if (dir.isDirectory()) {
            File[] files = dir.listFiles();
            if (files != null) {
                for (File file : files) {
                    if (file.isFile() && frameNumber(file.getName()) >= 0) {
                        frames.add(file);
                    }
                }
            }
        }
        frames.sort(Comparator.comparingLong(file -> frameNumber(file.getName())));
        bufferSize = Math.max(5, (int) Math.ceil(1.0F / frameDelay));
        active = !frames.isEmpty();
        if (active) {
            CLSLog.info(
                "SplashAnimation: playing " + frames.size() + " frames from '" + frameDirectory + "' at "
                    + String.format("%.2f", 1.0F / frameDelay) + " fps."
            );
        }
    }

    public static SplashAnimationStage get() {
        return INSTANCE;
    }

    public boolean isActive() {
        return active;
    }

    public boolean isFinished() {
        return finished;
    }

    /** Renders the current frame. Must be called from the splash render thread. */
    public void render() {
        if (!active || finished) {
            return;
        }
        if (!glInitialised) {
            initGl();
        }
        if (finished) {
            return;
        }
        startLoader();

        long elapsed = startTime == 0L ? 0L : System.currentTimeMillis() - startTime;
        float animationMillis = frames.size() * frameDelay * 1000.0F;
        int index;
        float alpha = 1.0F;
        boolean done = false;
        if (elapsed < animationMillis) {
            index = Math.min(frames.size() - 1, (int) (elapsed / (frameDelay * 1000.0F)));
        } else {
            index = frames.size() - 1;
            if (fadeOutTime <= 0) {
                done = true;
                alpha = 0;
            } else {
                float fade = (elapsed - animationMillis) / (fadeOutTime * 1000.0F);
                if (fade >= 1.0F) {
                    done = true;
                    alpha = 0;
                } else {
                    alpha = 1.0F - fade;
                }
            }
        }

        consumeFrame(index);
        draw(alpha);
        if (done) {
            finish();
        }
    }

    private void finish() {
        if (finished) {
            return;
        }
        finished = true;
        shutdown = true;
        if (animTexture != 0) {
            GL11.glDeleteTextures(animTexture);
            animTexture = 0;
        }
        synchronized (pendingImages) {
            pendingImages.clear();
            pendingImages.notifyAll();
        }
        CLSLog.info("SplashAnimation: intro finished; switching to the CLS loading screen.");
    }

    private void initGl() {
        glInitialised = true;
        BufferedImage first = readFrame(frames.get(0));
        if (first == null) {
            CLSLog.warn("SplashAnimation: couldn't read the first frame, skipping the animation.");
            finish();
            return;
        }
        imageWidth = first.getWidth();
        imageHeight = first.getHeight();

        animTexWidth = MathHelper.smallestEncompassingPowerOfTwo(imageWidth);
        animTexHeight = MathHelper.smallestEncompassingPowerOfTwo(imageHeight);
        int maxTextureSize = GL11.glGetInteger(GL11.GL_MAX_TEXTURE_SIZE);
        if (maxTextureSize > 0 && (animTexWidth > maxTextureSize || animTexHeight > maxTextureSize)) {
            CLSLog.warn("SplashAnimation: the frames are too large for this GPU, skipping the animation.");
            finish();
            return;
        }

        animTexture = GL11.glGenTextures();
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, animTexture);
        int glFilter = filter ? GL11.GL_LINEAR : GL11.GL_NEAREST;
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, glFilter);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, glFilter);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);
        GL11.glTexImage2D(
            GL11.GL_TEXTURE_2D, 0, GL11.GL_RGBA, animTexWidth, animTexHeight, 0, GL12.GL_BGRA,
            GL12.GL_UNSIGNED_INT_8_8_8_8_REV, (java.nio.IntBuffer) null
        );
    }

    private void startLoader() {
        if (loaderThread != null) {
            return;
        }
        loaderThread = new Thread(() -> {
            int next = 0;
            while (!shutdown && next < frames.size()) {
                synchronized (pendingImages) {
                    while (!shutdown && pendingImages.size() >= bufferSize) {
                        try {
                            pendingImages.wait(50L);
                        } catch (InterruptedException e) {
                            Thread.currentThread().interrupt();
                            return;
                        }
                    }
                }
                if (shutdown) {
                    return;
                }
                BufferedImage image = readFrame(frames.get(next));
                next++;
                if (image == null) {
                    continue;
                }
                synchronized (pendingImages) {
                    pendingImages.add(image);
                    pendingImages.notifyAll();
                }
            }
        }, "CLS SplashAnimation Loader");
        loaderThread.setDaemon(true);
        loaderThread.start();
    }

    /** Advances the frame queue until the requested frame is uploaded. Missing frames are skipped. */
    private void consumeFrame(int index) {
        if (index <= uploadedFrame) {
            return;
        }
        synchronized (pendingImages) {
            while (!pendingImages.isEmpty() && uploadedFrame < index) {
                BufferedImage image = pendingImages.poll();
                int frame = uploadedFrame + 1;
                uploadedFrame = frame;
                if (frame == index) {
                    upload(image);
                    return;
                }
            }
        }
    }

    private void upload(BufferedImage image) {
        int[] pixels = image.getRGB(0, 0, image.getWidth(), image.getHeight(), null, 0, image.getWidth());
        java.nio.IntBuffer buffer = BufferUtils.createIntBuffer(pixels.length);
        buffer.put(pixels);
        buffer.position(0);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, animTexture);
        GL11.glTexSubImage2D(
            GL11.GL_TEXTURE_2D, 0, 0, 0, image.getWidth(), image.getHeight(), GL12.GL_BGRA,
            GL12.GL_UNSIGNED_INT_8_8_8_8_REV, buffer
        );
        if (startTime == 0L) {
            startTime = System.currentTimeMillis();
        }
    }

    private void draw(float alpha) {
        float w = Display.getWidth();
        float h = Display.getHeight();
        GL11.glViewport(0, 0, (int) w, (int) h);
        GL11.glMatrixMode(GL11.GL_PROJECTION);
        GL11.glLoadIdentity();
        GL11.glOrtho(-w / 2F, w / 2F, h / 2F, -h / 2F, -1, 1);
        GL11.glMatrixMode(GL11.GL_MODELVIEW);
        GL11.glLoadIdentity();

        GL11.glDisable(GL11.GL_TEXTURE_2D);
        GL11.glColor4f(
            ((backgroundColor >> 16) & 0xFF) / 255.0F, ((backgroundColor >> 8) & 0xFF) / 255.0F,
            (backgroundColor & 0xFF) / 255.0F, 1.0F
        );
        GL11.glBegin(GL11.GL_QUADS);
        GL11.glVertex2f(-w / 2F, -h / 2F);
        GL11.glVertex2f(-w / 2F, h / 2F);
        GL11.glVertex2f(w / 2F, h / 2F);
        GL11.glVertex2f(w / 2F, -h / 2F);
        GL11.glEnd();

        if (alpha <= 0.0F || uploadedFrame < 0) {
            return;
        }

        float imageRatio = imageWidth / (float) imageHeight;
        float displayRatio = w / h;
        float scale = displayRatio > imageRatio ? h / imageHeight : w / imageWidth;
        if ((scale > 1.0F && !scaleUp) || (scale < 1.0F && !scaleDown)) {
            scale = 1.0F;
        }
        float drawWidth = imageWidth * scale;
        float drawHeight = imageHeight * scale;

        GL11.glEnable(GL11.GL_TEXTURE_2D);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, animTexture);
        GL11.glColor4f(1, 1, 1, alpha);
        GL11.glBegin(GL11.GL_QUADS);
        GL11.glTexCoord2f(0, 0);
        GL11.glVertex2f(-drawWidth / 2F, -drawHeight / 2F);
        GL11.glTexCoord2f(0, imageHeight / (float) animTexHeight);
        GL11.glVertex2f(-drawWidth / 2F, drawHeight / 2F);
        GL11.glTexCoord2f(imageWidth / (float) animTexWidth, imageHeight / (float) animTexHeight);
        GL11.glVertex2f(drawWidth / 2F, drawHeight / 2F);
        GL11.glTexCoord2f(imageWidth / (float) animTexWidth, 0);
        GL11.glVertex2f(drawWidth / 2F, -drawHeight / 2F);
        GL11.glEnd();
        GL11.glDisable(GL11.GL_TEXTURE_2D);
        GL11.glColor4f(1, 1, 1, 1);
    }

    private static BufferedImage readFrame(File file) {
        try {
            return ImageIO.read(file);
        } catch (Exception e) {
            CLSLog.warn("SplashAnimation: failed to read the frame " + file, e);
            return null;
        }
    }

    /** @return The number in the file name (so both {@code 000.png} and {@code frame_0001.png} work), or -1. */
    private static long frameNumber(String name) {
        StringBuilder digits = new StringBuilder();
        for (int i = 0; i < name.length(); i++) {
            char c = name.charAt(i);
            if (c >= '0' && c <= '9') {
                digits.append(c);
            } else if (digits.length() > 0) {
                break;
            }
        }
        if (digits.length() == 0) {
            return -1;
        }
        try {
            return Long.parseLong(digits.toString());
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    private static float clamp(float value, float min, float max) {
        return Math.max(min, Math.min(max, value));
    }

    private static int parseColour(String value) {
        try {
            String text = value.trim();
            long colour = Long.parseLong(text, 16);
            if (text.length() <= 6) {
                colour |= 0xFF000000L;
            }
            return (int) colour;
        } catch (NumberFormatException e) {
            return 0xFF000000;
        }
    }
}
