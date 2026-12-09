package alexiil.mc.mod.load.json.subtypes;

import com.google.gson.JsonDeserializationContext;
import com.google.gson.JsonObject;

import alexiil.mc.mod.load.baked.BakedRender;
import alexiil.mc.mod.load.baked.render.BakedMojangRender;
import alexiil.mc.mod.load.json.JsonRender;

import buildcraft.lib.expression.FunctionContext;
import buildcraft.lib.expression.api.InvalidExpressionException;

/** The "builtin/animated_mojang" rendering parent. It ignores the normal image properties and instead renders the
 * animated Mojang logo intro, the progress bar and the STUDIOS logo. */
public class JsonRenderMojang extends JsonRender {

    public JsonRenderMojang(JsonRenderMojang parent, JsonObject json, JsonDeserializationContext context) {
        super(parent, json, context);
    }

    @Override
    protected BakedRender actuallyBake(FunctionContext context) throws InvalidExpressionException {
        return new BakedMojangRender(context);
    }
}
