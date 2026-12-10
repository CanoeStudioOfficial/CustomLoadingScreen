package alexiil.mc.mod.load.json.serial;

import java.lang.reflect.Type;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Map.Entry;
import java.util.Set;

import com.google.gson.JsonArray;
import com.google.gson.JsonDeserializationContext;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import com.google.gson.JsonSyntaxException;

import net.minecraft.util.JsonUtils;

import alexiil.mc.mod.load.CLSLog;
import alexiil.mc.mod.load.json.ConfigManager;
import alexiil.mc.mod.load.json.JsonAction;
import alexiil.mc.mod.load.json.JsonConfig;
import alexiil.mc.mod.load.json.JsonFactory;
import alexiil.mc.mod.load.json.JsonRenderingPart;
import alexiil.mc.mod.load.json.JsonSequenceStep;
import alexiil.mc.mod.load.json.JsonVariable;
import alexiil.mc.mod.load.json.JsonVariable.JsonConstant;

import buildcraft.lib.expression.api.InvalidExpressionException;

public enum ConfigDeserialiser implements IThrowingDeserialiser<JsonConfig> {
    INSTANCE;

    private static final String[] POSITION_KEYS = { "x", "y", "width", "height" };

    @Override
    public JsonConfig deserialize0(JsonElement json, Type typeOfT, JsonDeserializationContext context) throws InvalidExpressionException {
        if (json.isJsonObject()) {
            JsonObject source = json.getAsJsonObject();
            JsonObject obj = copy(source);

            JsonConfig parent = source.has("parent") ? JsonUtils.deserializeClass(source, "parent", context, JsonConfig.class) : null;
            readSchemaVersion(source);

            Map<String, JsonObject> styles = readStyles(source, parent == null ? Collections.<String, JsonObject>emptyMap() : parent.styles);

            JsonElement rendersElement = obj.get("renders");
            if (rendersElement != null && rendersElement.isJsonArray()) {
                JsonArray resolvedRenders = new JsonArray();
                for (JsonElement element : rendersElement.getAsJsonArray()) {
                    resolvedRenders.add(resolvePart(element, styles));
                }
                obj.add("renders", resolvedRenders);
            }

            // A sequence root only needs the "sequence" array, so "renders" is optional here.
            JsonRenderingPart[] renders = obj.has("renders")
                ? JsonUtils.deserializeClass(obj, "renders", context, JsonRenderingPart[].class)
                : new JsonRenderingPart[0];
            JsonFactory[] factories = obj.has("factories")
                ? JsonUtils.deserializeClass(obj, "factories", context, JsonFactory[].class) : new JsonFactory[0];
            JsonAction[] actions = obj.has("actions")
                ? JsonUtils.deserializeClass(obj, "actions", context, JsonAction[].class) : new JsonAction[0];
            JsonConstant[] constants = obj.has("constants")
                ? JsonUtils.deserializeClass(obj, "constants", context, JsonConstant[].class) : new JsonConstant[0];
            JsonVariable[] variables = obj.has("variables")
                ? JsonUtils.deserializeClass(obj, "variables", context, JsonVariable[].class) : new JsonVariable[0];
            JsonSequenceStep[] sequence = obj.has("sequence")
                ? JsonUtils.deserializeClass(obj, "sequence", context, JsonSequenceStep[].class) : null;

            List<String[]> functions = new ArrayList<>();
            if (obj.has("functions")) {
                deserializeFunctions(obj.get("functions"), functions);
            }

            JsonConfig cfg = new JsonConfig(
                parent, renders, functions.toArray(new String[0][]), factories, actions, constants, variables, styles,
                sequence
            );
            cfg.setSource(source);
            return cfg;
        } else if (json.isJsonPrimitive()) {
            JsonPrimitive prim = json.getAsJsonPrimitive();
            if (prim.isString()) {
                return ConfigManager.getAsConfig(prim.getAsString());
            } else {
                throw new JsonSyntaxException("Expected an object or a string, found " + prim);
            }
        } else {
            throw new JsonSyntaxException("Expected an object or a string, found " + json);
        }
    }

    private static void readSchemaVersion(JsonObject obj) {
        if (!obj.has("schema_version")) {
            return;
        }
        JsonElement element = obj.get("schema_version");
        if (!element.isJsonPrimitive() || !element.getAsJsonPrimitive().isNumber()) {
            throw new JsonSyntaxException("'schema_version' must be a number");
        }
        int version = element.getAsInt();
        if (version < 1) {
            throw new JsonSyntaxException("Unsupported schema_version " + version);
        }
        if (version > JsonConfig.CURRENT_SCHEMA_VERSION) {
            CLSLog.warn(
                "Config schema_version " + version + " is newer than the supported version "
                    + JsonConfig.CURRENT_SCHEMA_VERSION + "; trying to load it anyway."
            );
        }
    }

    private static Map<String, JsonObject> readStyles(JsonObject obj, Map<String, JsonObject> parentStyles) {
        Map<String, JsonObject> styles = new LinkedHashMap<>();
        if (parentStyles != null) {
            styles.putAll(parentStyles);
        }
        readStyleObject(obj, "styles", styles);
        readStyleObject(obj, "presets", styles);
        return styles;
    }

    private static void readStyleObject(JsonObject obj, String key, Map<String, JsonObject> styles) {
        if (!obj.has(key)) {
            return;
        }
        JsonElement element = obj.get(key);
        if (!element.isJsonObject()) {
            throw new JsonSyntaxException("'" + key + "' must be an object of style names to style objects");
        }
        for (Entry<String, JsonElement> entry : element.getAsJsonObject().entrySet()) {
            if (!entry.getValue().isJsonObject()) {
                throw new JsonSyntaxException("Style '" + entry.getKey() + "' in '" + key + "' must be an object");
            }
            styles.put(entry.getKey(), entry.getValue().getAsJsonObject());
        }
    }

    private static JsonElement resolvePart(JsonElement element, Map<String, JsonObject> styles) {
        if (!element.isJsonObject()) {
            return element;
        }
        JsonObject part = resolveStyle(element.getAsJsonObject(), styles, "renders", new HashSet<String>());

        if (part.has("visible") && !part.has("should_render")) {
            JsonElement visible = part.get("visible");
            if (visible.isJsonPrimitive() && visible.getAsJsonPrimitive().isBoolean()) {
                part.addProperty("should_render", visible.getAsBoolean() ? "true" : "false");
            } else if (visible.isJsonPrimitive() && visible.getAsJsonPrimitive().isString()) {
                part.addProperty("should_render", visible.getAsString());
            } else {
                throw new JsonSyntaxException("'visible' must be a boolean or a string expression");
            }
            part.remove("visible");
        }

        JsonElement image = part.get("image");
        if (image != null && image.isJsonObject()) {
            part.add("image", resolveRender(image.getAsJsonObject(), styles));
        }
        return part;
    }

    private static JsonObject resolveRender(JsonObject object, Map<String, JsonObject> styles) {
        JsonObject render = resolveStyle(object, styles, "image", new HashSet<String>());

        if (!render.has("colour") && render.has("color")) {
            render.add("colour", render.get("color"));
        }

        if (!render.has("position")) {
            boolean hasAny = render.has("x") || render.has("y") || render.has("width") || render.has("height");
            if (hasAny) {
                JsonObject position = new JsonObject();
                position.addProperty("x", render.has("x") ? asExpression(render.get("x"), "x") : "0");
                position.addProperty("y", render.has("y") ? asExpression(render.get("y"), "y") : "0");
                position.addProperty(
                    "width", render.has("width") ? asExpression(render.get("width"), "width") : "screen_width"
                );
                position.addProperty(
                    "height", render.has("height") ? asExpression(render.get("height"), "height") : "screen_height"
                );
                render.add("position", position);
                for (String key : POSITION_KEYS) {
                    render.remove(key);
                }
            }
        }
        return render;
    }

    private static JsonObject resolveStyle(JsonObject object, Map<String, JsonObject> styles, String where, Set<String> visiting) {
        JsonObject resolved = copy(object);

        String styleName = null;
        if (resolved.has("style")) {
            styleName = asString(resolved.get("style"), "style", where);
        } else if (resolved.has("preset")) {
            styleName = asString(resolved.get("preset"), "preset", where);
        }
        if (styleName == null) {
            return resolved;
        }

        if (!visiting.add(styleName)) {
            throw new JsonSyntaxException(
                "Style cycle detected while resolving '" + styleName + "' in " + where + ": " + visiting
            );
        }

        JsonObject style = styles.get(styleName);
        if (style == null) {
            throw new JsonSyntaxException(
                "Unknown style '" + styleName + "' in " + where + ". Available styles: " + styles.keySet()
            );
        }

        JsonObject resolvedStyle = resolveStyle(style, styles, "style '" + styleName + "'", visiting);
        visiting.remove(styleName);

        JsonObject merged = merge(resolvedStyle, resolved);
        merged.remove("style");
        merged.remove("preset");
        return merged;
    }

    private static JsonObject merge(JsonObject base, JsonObject override) {
        JsonObject result = copy(base);
        for (Entry<String, JsonElement> entry : override.entrySet()) {
            JsonElement existing = result.get(entry.getKey());
            JsonElement value = entry.getValue();
            if (existing != null && existing.isJsonObject() && value.isJsonObject()) {
                result.add(entry.getKey(), merge(existing.getAsJsonObject(), value.getAsJsonObject()));
            } else {
                result.add(entry.getKey(), value);
            }
        }
        return result;
    }

    private static JsonObject copy(JsonObject object) {
        return ConfigManager.GSON_DEFAULT.toJsonTree(object, JsonObject.class).getAsJsonObject();
    }

    private static String asExpression(JsonElement element, String key) {
        if (!element.isJsonPrimitive()) {
            throw new JsonSyntaxException("'" + key + "' must be a string or number expression");
        }
        return element.getAsString();
    }

    private static String asString(JsonElement element, String key, String where) {
        if (!element.isJsonPrimitive() || !element.getAsJsonPrimitive().isString()) {
            throw new JsonSyntaxException("'" + key + "' in " + where + " must be a string");
        }
        return element.getAsString();
    }

    private static void deserializeFunctions(JsonElement json, List<String[]> functions) {
        if (!json.isJsonObject()) {
            CLSLog.warn("Ignoring a legacy 'functions' array; use an object of name -> expression instead.");
            return;
        }
        JsonObject obj = json.getAsJsonObject();
        Set<Entry<String, JsonElement>> entrySet = obj.entrySet();
        for (Entry<String, JsonElement> entry : entrySet) {
            String name = entry.getKey();
            JsonElement jvalue = entry.getValue();
            String value = jvalue.getAsString();
            functions.add(new String[] { name, value });
        }
    }
}
