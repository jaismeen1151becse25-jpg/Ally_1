package ally;

import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.List;

public class Body {

    private static final double MAX_AMOUNT = 9999999999.0;

    private JsonObject json;

    public Body(String text) {
        if (text == null || text.isBlank()) {
            json = new JsonObject();
            return;
        }
        try {
            json = JsonParser.parseString(text).getAsJsonObject();
        } catch (JsonParseException | IllegalStateException e) {
            throw new IllegalArgumentException("Request body must be a json object");
        }
    }

    public String text(String key, String fallback) {
        if (!json.has(key) || json.get(key).isJsonNull()) {
            return fallback;
        }
        String value = json.get(key).getAsString().trim();
        if (value.isEmpty()) {
            return fallback;
        }
        return value;
    }

    public String text(String key) {
        String value = text(key, null);
        if (value == null) {
            throw new IllegalArgumentException(key + " is required");
        }
        return value;
    }

    public String text(String key, String fallback, int maxLength) {
        String value = text(key, fallback);
        if (value != null && value.length() > maxLength) {
            throw new IllegalArgumentException(key + " must be at most " + maxLength + " characters");
        }
        return value;
    }

    public String text(String key, int maxLength) {
        String value = text(key, null, maxLength);
        if (value == null) {
            throw new IllegalArgumentException(key + " is required");
        }
        return value;
    }

    public double number(String key, double fallback) {
        if (text(key, null) == null) {
            return fallback;
        }
        double value;
        try {
            value = Double.parseDouble(text(key));
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException(key + " must be a number");
        }
        if (Double.isNaN(value) || Double.isInfinite(value) || Math.abs(value) > MAX_AMOUNT) {
            throw new IllegalArgumentException(key + " is not a sensible number");
        }
        return value;
    }

    public double positive(String key) {
        double value = number(key, 0);
        if (value <= 0) {
            throw new IllegalArgumentException(key + " must be more than 0");
        }
        return value;
    }

    public String date(String key, String fallback) {
        String value = text(key, fallback);
        if (value == null) {
            return null;
        }
        try {
            return LocalDate.parse(value).toString();
        } catch (DateTimeParseException e) {
            throw new IllegalArgumentException(key + " must look like 2026-11-18");
        }
    }

    public String oneOf(String key, String fallback, String... allowed) {
        String value = text(key, fallback);
        if (value == null) {
            return null;
        }
        value = value.toUpperCase();
        if (!List.of(allowed).contains(value)) {
            throw new IllegalArgumentException(key + " must be one of " + String.join(", ", allowed));
        }
        return value;
    }
}
