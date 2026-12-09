package alexiil.mc.mod.load.baked.render;

import org.lwjgl.opengl.GL11;

import net.minecraft.util.ResourceLocation;

import alexiil.mc.mod.load.mojang.ScrambleRenderer;
import alexiil.mc.mod.load.render.MinecraftDisplayerRenderer;

import buildcraft.lib.expression.api.IExpressionNode.INodeDouble;
import buildcraft.lib.expression.node.value.NodeVariableDouble;

/** Baked version of {@link alexiil.mc.mod.load.json.subtypes.JsonRenderScramble}. */
public class BakedScrambleRender extends BakedRenderPositioned {
    private final BakedArea position;
    private final ScrambleRenderer scrambler;
    private final INodeDouble time;
    private final INodeDouble tileSize;
    private final INodeDouble strength;
    private final INodeDouble stagger;
    private final INodeDouble duration;
    private final INodeDouble delay;
    private final INodeDouble fadeIn;

    private double firstRenderTime = Double.NaN;
    private double timeValue;
    private double tileSizeValue;
    private double strengthValue;
    private double staggerValue;
    private double durationValue;
    private double delayValue;
    private double fadeInValue;

    public BakedScrambleRender(
        NodeVariableDouble varWidth, NodeVariableDouble varHeight, String image, BakedArea position, INodeDouble time,
        String mode, INodeDouble tileSize, INodeDouble strength, boolean rotation, INodeDouble stagger,
        INodeDouble duration, INodeDouble delay, INodeDouble fadeIn, int seed
    ) {
        super(varWidth, varHeight);
        this.position = position;
        this.scrambler = new ScrambleRenderer(new ResourceLocation(image), mode, rotation, seed);
        this.time = time;
        this.tileSize = tileSize;
        this.strength = strength;
        this.stagger = stagger;
        this.duration = duration;
        this.delay = delay;
        this.fadeIn = fadeIn;
    }

    @Override
    public void evaluateVariables(MinecraftDisplayerRenderer renderer) {
        position.evaluate();
        varWidth.value = position._w;
        varHeight.value = position._h;
        timeValue = time.evaluate();
        tileSizeValue = tileSize.evaluate();
        strengthValue = strength.evaluate();
        staggerValue = stagger.evaluate();
        durationValue = duration.evaluate();
        delayValue = delay.evaluate();
        fadeInValue = fadeIn.evaluate();
    }

    @Override
    public void render(MinecraftDisplayerRenderer renderer) {
        if (position._w <= 0 || position._h <= 0) {
            return;
        }
        if (Double.isNaN(firstRenderTime)) {
            firstRenderTime = timeValue;
        }
        double localTime = Math.max(0.0, timeValue - firstRenderTime) - delayValue;
        if (localTime <= 0) {
            return;
        }

        float alpha = fadeInValue <= 0 ? 1F : (float) Math.max(0.0, Math.min(1.0, localTime / fadeInValue));
        float progress = durationValue <= 0 ? 1F : (float) Math.max(0.0, Math.min(1.0, localTime / durationValue));
        if (alpha <= 0.01F) {
            return;
        }

        GL11.glDisable(GL11.GL_ALPHA_TEST);
        try {
            scrambler.render(
                renderer, position._x, position._y, position._w, position._h, progress, alpha, tileSizeValue,
                strengthValue, staggerValue
            );
        } finally {
            GL11.glColor4f(1, 1, 1, 1);
            GL11.glEnable(GL11.GL_ALPHA_TEST);
        }
    }

    @Override
    public String getLocation() {
        // The image is loaded on demand, so there is no single texture for TextureAnimator to pre-scan.
        return null;
    }
}
