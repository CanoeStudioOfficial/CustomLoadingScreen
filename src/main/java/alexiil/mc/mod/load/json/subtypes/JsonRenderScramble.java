package alexiil.mc.mod.load.json.subtypes;

import com.google.gson.JsonDeserializationContext;
import com.google.gson.JsonObject;

import alexiil.mc.mod.load.baked.BakedRender;
import alexiil.mc.mod.load.baked.render.BakedArea;
import alexiil.mc.mod.load.baked.render.BakedScrambleRender;
import alexiil.mc.mod.load.json.Area;
import alexiil.mc.mod.load.mojang.ScrambleRenderer;

import buildcraft.lib.expression.FunctionContext;
import buildcraft.lib.expression.GenericExpressionCompiler;
import buildcraft.lib.expression.api.IExpressionNode.INodeDouble;
import buildcraft.lib.expression.api.InvalidExpressionException;
import buildcraft.lib.expression.node.value.NodeVariableDouble;

/** The {@code builtin/scramble_image} render type: draws an image whose pieces start scrambled and reassemble over time.
 * <p>
 * Example:
 *
 * <pre>
 * {
 *     "image": {
 *         "parent": "builtin/scramble_image",
 *         "image": "config:my_logo.png",
 *         "position": [ "screen_width / 2 - width / 2", "screen_height / 2 - height / 2", "256", "64" ],
 *         "scramble_mode": "tiles",
 *         "duration": "3.0"
 *     }
 * }
 * </pre> */
public class JsonRenderScramble extends JsonRenderImage {
    public final String scrambleMode;
    public final String tileSize;
    public final String strength;
    public final boolean rotation;
    public final String stagger;
    public final String duration;
    public final String delay;
    public final String fadeIn;
    public final int seed;

    public JsonRenderScramble(JsonRenderScramble parent, JsonObject json, JsonDeserializationContext context) {
        super(parent, json, context);
        scrambleMode = overrideObject(
            json, "scramble_mode", context, String.class, parent == null ? null : parent.scrambleMode,
            ScrambleRenderer.MODE_TILES
        );
        tileSize = overrideObject(json, "tile_size", context, String.class, parent == null ? null : parent.tileSize, "16");
        strength = overrideObject(json, "strength", context, String.class, parent == null ? null : parent.strength, "0.6");
        rotation = overrideObject(json, "rotation", context, Boolean.class, parent == null ? null : parent.rotation, true);
        stagger = overrideObject(json, "stagger", context, String.class, parent == null ? null : parent.stagger, "0.4");
        duration = overrideObject(json, "duration", context, String.class, parent == null ? null : parent.duration, "3.16");
        delay = overrideObject(json, "delay", context, String.class, parent == null ? null : parent.delay, "0");
        fadeIn = overrideObject(json, "fade_in", context, String.class, parent == null ? null : parent.fadeIn, "0.3");
        seed = overrideObject(json, "seed", context, Integer.class, parent == null ? null : parent.seed, 0);
    }

    @Override
    protected BakedRender actuallyBake(FunctionContext context) throws InvalidExpressionException {
        NodeVariableDouble varWidth = context.putVariableDouble("elem_width");
        NodeVariableDouble varHeight = context.putVariableDouble("elem_height");

        INodeDouble _time = GenericExpressionCompiler.compileExpressionDouble("time", context);
        INodeDouble _tileSize = GenericExpressionCompiler.compileExpressionDouble(tileSize, context);
        INodeDouble _strength = GenericExpressionCompiler.compileExpressionDouble(strength, context);
        INodeDouble _stagger = GenericExpressionCompiler.compileExpressionDouble(stagger, context);
        INodeDouble _duration = GenericExpressionCompiler.compileExpressionDouble(duration, context);
        INodeDouble _delay = GenericExpressionCompiler.compileExpressionDouble(delay, context);
        INodeDouble _fadeIn = GenericExpressionCompiler.compileExpressionDouble(fadeIn, context);

        BakedArea pos = (position == null ? new Area("0", "0", "screen_width", "screen_height") : position)
            .bake(context);

        return new BakedScrambleRender(
            varWidth, varHeight, image, pos, _time, scrambleMode, _tileSize, _strength, rotation, _stagger, _duration,
            _delay, _fadeIn, seed
        );
    }
}
