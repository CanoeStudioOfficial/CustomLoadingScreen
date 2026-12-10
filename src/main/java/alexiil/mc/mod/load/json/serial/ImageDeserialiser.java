package alexiil.mc.mod.load.json.serial;

import java.lang.reflect.Type;

import com.google.gson.JsonDeserializationContext;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import com.google.gson.JsonSyntaxException;

import alexiil.mc.mod.load.json.ConfigManager;
import alexiil.mc.mod.load.json.JsonRender;
import alexiil.mc.mod.load.json.subtypes.JsonRenderImage;
import alexiil.mc.mod.load.json.subtypes.JsonRenderMojang;
import alexiil.mc.mod.load.json.subtypes.JsonRenderPanorama;
import alexiil.mc.mod.load.json.subtypes.JsonRenderScramble;
import alexiil.mc.mod.load.json.subtypes.JsonRenderSlideshow;
import alexiil.mc.mod.load.json.subtypes.JsonRenderText;

import buildcraft.lib.expression.api.InvalidExpressionException;

public enum ImageDeserialiser implements IThrowingDeserialiser<JsonRender> {
    INSTANCE;

    private static final JsonPrimitive BUILTIN_TEXT = new JsonPrimitive("builtin/text");
    private static final JsonPrimitive BUILTIN_IMAGE = new JsonPrimitive("builtin/image");
    private static final JsonPrimitive BUILTIN_SLIDESHOW = new JsonPrimitive("builtin/slideshow");
    private static final JsonPrimitive BUILTIN_PANORAMA = new JsonPrimitive("builtin/panorama");
    private static final JsonPrimitive BUILTIN_ANIMATED_MOJANG = new JsonPrimitive("builtin/animated_mojang");
    private static final JsonPrimitive BUILTIN_SCRAMBLE_IMAGE = new JsonPrimitive("builtin/scramble_image");

    @Override
    public JsonRender deserialize0(JsonElement json, Type typeOfT, JsonDeserializationContext context) throws InvalidExpressionException {
        if (json.isJsonObject()) {
            JsonObject obj = json.getAsJsonObject();
            if (obj.has("parent") || obj.has("type")) {
                JsonRender render = deserialise0(context, obj);
                render.setSource(obj);
                return render;
            } else {
                throw new JsonSyntaxException("Expected either a builtin parent/type, or a known existing parent!");
            }
        } else if (json.isJsonPrimitive()) {
            JsonPrimitive prim = json.getAsJsonPrimitive();
            if (prim.isString()) {
                return ConfigManager.getAsImage(prim.getAsString());
            } else {
                throw new JsonSyntaxException("Expected an object or a string, found " + prim);
            }
        } else {
            throw new JsonSyntaxException("Expected an object or a string, found " + json);
        }
    }

    private static JsonElement getParent(JsonObject obj) {
        if (obj.has("parent")) {
            return obj.get("parent");
        }
        if (!obj.has("type")) {
            return null;
        }
        JsonElement type = obj.get("type");
        if (!type.isJsonPrimitive() || !type.getAsJsonPrimitive().isString()) {
            throw new JsonSyntaxException("'type' must be a string");
        }
        return new JsonPrimitive(normaliseType(type.getAsString()));
    }

    private static String normaliseType(String type) {
        if (type.indexOf(':') >= 0 || type.indexOf('/') >= 0) {
            return type;
        }
        switch (type) {
            case "mojang":
            case "animated_mojang":
                return "builtin/animated_mojang";
            case "scramble":
            case "scramble_image":
                return "builtin/scramble_image";
            default:
                return "builtin/" + type;
        }
    }

    private static JsonRender deserialise0(JsonDeserializationContext context, JsonObject obj) {
        JsonElement pe = getParent(obj);
        if (pe == null) {
            throw new JsonSyntaxException("Expected either a builtin parent/type, or a known existing parent!");
        }
        if (BUILTIN_TEXT.equals(pe)) {
            return new JsonRenderText(null, obj, context);
        } else if (BUILTIN_IMAGE.equals(pe)) {
            return new JsonRenderImage(null, obj, context);
        } else if (BUILTIN_SLIDESHOW.equals(pe)) {
            return new JsonRenderSlideshow(null, obj, context);
        } else if (BUILTIN_PANORAMA.equals(pe)) {
            return new JsonRenderPanorama(null, obj, context);
        } else if (BUILTIN_ANIMATED_MOJANG.equals(pe)) {
            return new JsonRenderMojang(null, obj, context);
        } else if (BUILTIN_SCRAMBLE_IMAGE.equals(pe)) {
            return new JsonRenderScramble(null, obj, context);
        } else {
            JsonRender parent = context.deserialize(pe, JsonRender.class);
            if (parent instanceof JsonRenderText) {
                return new JsonRenderText((JsonRenderText) parent, obj, context);
            } else if (parent instanceof JsonRenderSlideshow) {
                return new JsonRenderSlideshow((JsonRenderSlideshow) parent, obj, context);
            } else if (parent instanceof JsonRenderScramble) {
                return new JsonRenderScramble((JsonRenderScramble) parent, obj, context);
            } else if (parent instanceof JsonRenderImage) {
                return new JsonRenderImage((JsonRenderImage) parent, obj, context);
            } else if (parent instanceof JsonRenderPanorama) {
                return new JsonRenderPanorama((JsonRenderPanorama) parent, obj, context);
            } else if (parent instanceof JsonRenderMojang) {
                return new JsonRenderMojang((JsonRenderMojang) parent, obj, context);
            } else {
                throw new IllegalStateException("Unknown JsonRender " + parent.getClass());
            }
        }
    }
}
