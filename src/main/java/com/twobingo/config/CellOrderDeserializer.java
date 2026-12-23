package com.twobingo.config;

import java.lang.reflect.Type;

import com.google.gson.JsonDeserializationContext;
import com.google.gson.JsonDeserializer;
import com.google.gson.JsonElement;
import com.google.gson.JsonParseException;
import com.twobingo.model.CellOrder;

/**
 * Refuses an unknown cell order (400). By default, GSON reads an unknown enum value as null, and the update would
 * answer 200 without any change (TB-20).
 */
class CellOrderDeserializer implements JsonDeserializer<CellOrder> {

    @Override
    public CellOrder deserialize(JsonElement json, Type typeOfT, JsonDeserializationContext context)
            throws JsonParseException {
        try {
            return CellOrder.valueOf(json.getAsString());
        } catch (IllegalArgumentException | IllegalStateException | UnsupportedOperationException e) {
            throw new JsonParseException("Unknown cell order", e);
        }
    }
}
