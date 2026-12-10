package alexiil.mc.mod.load.json;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

import com.google.gson.JsonObject;

import net.minecraft.util.ResourceLocation;

import alexiil.mc.mod.load.baked.BakedAction;
import alexiil.mc.mod.load.baked.BakedConfig;
import alexiil.mc.mod.load.baked.BakedFactory;
import alexiil.mc.mod.load.baked.BakedRenderingPart;
import alexiil.mc.mod.load.baked.BakedVariable;

import buildcraft.lib.expression.FunctionContext;
import buildcraft.lib.expression.FunctionSignature;
import buildcraft.lib.expression.InternalCompiler;
import buildcraft.lib.expression.api.InvalidExpressionException;

public class JsonConfig extends JsonConfigurable<JsonConfig, BakedConfig> {
    public static final int CURRENT_SCHEMA_VERSION = 1;

    public final JsonRenderingPart[] renders;
    public final String[][] functions;
    public final JsonFactory[] factories;
    public final JsonAction[] actions;
    public final JsonVariable[] constants;
    public final JsonVariable[] variables;
    /** Named style objects that can be referenced from render parts and images. */
    public final Map<String, JsonObject> styles;
    /** When non-empty this configuration is a sequence root: the screens below are shown one after another instead of
     * this configuration being rendered directly. */
    public final JsonSequenceStep[] sequence;

    public JsonConfig(
        JsonRenderingPart[] renders, String[][] functions, JsonFactory[] factories, JsonAction[] actions,
        JsonVariable[] constants, JsonVariable[] variables
    ) {
        this(
            renders, functions, factories, actions, constants, variables, Collections.<String, JsonObject>emptyMap(),
            null
        );
    }

    public JsonConfig(
        JsonRenderingPart[] renders, String[][] functions, JsonFactory[] factories, JsonAction[] actions,
        JsonVariable[] constants, JsonVariable[] variables, Map<String, JsonObject> styles, JsonSequenceStep[] sequence
    ) {
        this(null, renders, functions, factories, actions, constants, variables, styles, sequence);
    }

    public JsonConfig(
        JsonConfig parent, JsonRenderingPart[] renders, String[][] functions, JsonFactory[] factories,
        JsonAction[] actions, JsonVariable[] constants, JsonVariable[] variables, Map<String, JsonObject> styles,
        JsonSequenceStep[] sequence
    ) {
        this.renders = consolidateArray(parent == null ? null : parent.renders, renders);
        this.functions = consolidateArray(parent == null ? null : parent.functions, functions);
        this.factories = consolidateArray(parent == null ? null : parent.factories, factories);
        this.actions = consolidateArray(parent == null ? null : parent.actions, actions);
        this.constants = consolidateArray(parent == null ? null : parent.constants, constants);
        this.variables = consolidateArray(parent == null ? null : parent.variables, variables);

        Map<String, JsonObject> mergedStyles = new LinkedHashMap<>();
        if (parent != null) {
            mergedStyles.putAll(parent.styles);
        }
        if (styles != null) {
            mergedStyles.putAll(styles);
        }
        this.styles = Collections.unmodifiableMap(mergedStyles);
        this.sequence = sequence;
    }

    @Override
    public void setLocation(ResourceLocation location) {
        super.setLocation(location);
        location = this.resourceLocation;
        for (JsonVariable c : constants)
            c.setLocation(location);
        for (JsonVariable v : variables)
            v.setLocation(location);
        for (JsonRenderingPart p : renders)
            p.setLocation(location);
        for (JsonFactory f : factories)
            f.setLocation(location);
        for (JsonAction a : actions)
            a.setLocation(location);
    }

    @Override
    protected BakedConfig actuallyBake(FunctionContext context) throws InvalidExpressionException {
        for (JsonVariable c : constants) {
            c.bake(context);
        }

        context = new FunctionContext("User Functions", context);

        for (String[] fn : this.functions) {

            FunctionSignature signature = FunctionSignature.parse(fn[0]);

            String function = null;

            if (signature.func != null) {
                if (fn.length == 2) {
                    throw new InvalidExpressionException("Cannot provide two function implementations!");
                }
                function = signature.func;
            } else {
                function = fn[1];
            }

            String name = signature.name;
            context.putFunction(name, InternalCompiler.compileFunction(function, context, signature.args));
        }

        BakedVariable[] vars = new BakedVariable[variables.length];
        for (int i = 0; i < variables.length; i++) {
            vars[i] = variables[i].bake(context);
        }

        BakedRenderingPart[] array = new BakedRenderingPart[this.renders.length];
        for (int i = 0; i < this.renders.length; i++) {
            JsonRenderingPart jrp = this.renders[i];
            array[i] = jrp.bake(context);
        }

        BakedAction[] actions;
        if (this.actions == null || this.actions.length == 0) {
            actions = new BakedAction[0];
        } else {
            actions = new BakedAction[this.actions.length];
            for (int i = 0; i < this.actions.length; i++) {
                JsonAction ja = this.actions[i];
                actions[i] = ja.bake(context);
            }
        }

        BakedFactory[] factories;
        if (this.factories == null || this.factories.length == 0) {
            factories = new BakedFactory[0];
        } else {
            factories = new BakedFactory[this.factories.length];
            for (int i = 0; i < this.factories.length; i++) {
                JsonFactory jf = this.factories[i];
                factories[i] = jf.bake(context);
            }
        }
        return new BakedConfig(vars, array, actions, factories);
    }
}
