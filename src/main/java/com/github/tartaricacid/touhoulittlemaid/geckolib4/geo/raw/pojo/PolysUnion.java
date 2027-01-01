package com.github.tartaricacid.touhoulittlemaid.geckolib4.geo.raw.pojo;


import com.google.gson.*;

import java.io.IOException;
import java.lang.reflect.Type;

public class PolysUnion {
    public double[][][] doubleArrayArrayArrayValue;
    public PolysEnum enumValue;

    protected static class Serializer implements JsonSerializer<PolysUnion>, JsonDeserializer<PolysUnion> {
        @Override
        public PolysUnion deserialize(JsonElement json, Type typeOfT, JsonDeserializationContext context) throws JsonParseException {
            PolysUnion result = new PolysUnion();
            if (json.isJsonArray()) {
                result.doubleArrayArrayArrayValue = context.deserialize(json, double[][][].class);
            } else if (json.isJsonPrimitive()) {
                try {
                    result.enumValue = PolysEnum.forValue(json.getAsString());
                } catch (IOException e) {
                    throw new IllegalArgumentException(e);
                }
            }
            return result;
        }

        @Override
        public JsonElement serialize(PolysUnion src, Type typeOfSrc, JsonSerializationContext context) {
            return src.doubleArrayArrayArrayValue != null ?
                    context.serialize(src.doubleArrayArrayArrayValue) :
                    new JsonPrimitive(src.enumValue.toValue());
        }
    }
}
