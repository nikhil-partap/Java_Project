package com.campusmarketplace.http;

import com.campusmarketplace.exception.ApiException;
import com.campusmarketplace.model.BaseEntity;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Converts JSON text to Java objects (parse) and Java objects to JSON text (write). */
public class Json {

    private final String text;
    private int pos = 0; // the character we are reading now

    private Json(String text) {
        this.text = text;
    }

    // ---- JSON text -> Java object ----

    public static Object parse(String text) throws ApiException {
        try {
            return new Json(text).readValue();
        } catch (RuntimeException e) { // text ended too early, or a wrong character
            throw new ApiException(400, "Invalid JSON");
        }
    }

    private Object readValue() {
        skipSpaces();
        char c = text.charAt(pos);
        if (c == '{') return readObject();
        if (c == '[') return readArray();
        if (c == '"') return readString();
        if (text.startsWith("true", pos)) { pos += 4; return true; }
        if (text.startsWith("false", pos)) { pos += 5; return false; }
        if (text.startsWith("null", pos)) { pos += 4; return null; }
        return readNumber();
    }

    private Map<String, Object> readObject() {
        Map<String, Object> map = new LinkedHashMap<>();
        expect('{');
        while (!nextIs('}')) {
            if (!map.isEmpty()) expect(',');
            skipSpaces();
            String key = readString();
            expect(':');
            map.put(key, readValue());
        }
        expect('}');
        return map;
    }

    private List<Object> readArray() {
        List<Object> list = new ArrayList<>();
        expect('[');
        while (!nextIs(']')) {
            if (!list.isEmpty()) expect(',');
            list.add(readValue());
        }
        expect(']');
        return list;
    }

    private String readString() {
        expect('"');
        StringBuilder sb = new StringBuilder();
        while (text.charAt(pos) != '"') {
            char c = text.charAt(pos++);
            if (c == '\\') { // \n, \t, \" and so on
                c = text.charAt(pos++);
                if (c == 'n') c = '\n';
                else if (c == 'r') c = '\r';
                else if (c == 't') c = '\t';
            }
            sb.append(c);
        }
        pos++; // closing quote
        return sb.toString();
    }

    private Double readNumber() {
        int start = pos;
        while (pos < text.length() && "+-.eE0123456789".indexOf(text.charAt(pos)) >= 0) {
            pos++;
        }
        return Double.parseDouble(text.substring(start, pos));
    }

    private void skipSpaces() {
        while (Character.isWhitespace(text.charAt(pos))) {
            pos++;
        }
    }

    private boolean nextIs(char c) {
        skipSpaces();
        return text.charAt(pos) == c;
    }

    private void expect(char c) {
        if (!nextIs(c)) {
            throw new IllegalArgumentException("Expected " + c);
        }
        pos++;
    }

    // ---- Java object -> JSON text ----

    public static String write(Object value) {
        StringBuilder sb = new StringBuilder();
        writeValue(value, sb);
        return sb.toString();
    }

    private static void writeValue(Object value, StringBuilder sb) {
        if (value == null || value instanceof Number || value instanceof Boolean) {
            sb.append(value);
        } else if (value instanceof BaseEntity) {
            writeValue(((BaseEntity) value).toMap(), sb); // polymorphism: the child's toMap() runs
        } else if (value instanceof Map<?, ?>) {
            String comma = "";
            sb.append('{');
            for (Map.Entry<?, ?> entry : ((Map<?, ?>) value).entrySet()) {
                sb.append(comma);
                writeString(entry.getKey().toString(), sb);
                sb.append(':');
                writeValue(entry.getValue(), sb);
                comma = ",";
            }
            sb.append('}');
        } else if (value instanceof List<?>) {
            String comma = "";
            sb.append('[');
            for (Object item : (List<?>) value) {
                sb.append(comma);
                writeValue(item, sb);
                comma = ",";
            }
            sb.append(']');
        } else {
            writeString(value.toString(), sb);
        }
    }

    private static void writeString(String s, StringBuilder sb) {
        String escaped = s.replace("\\", "\\\\")
                .replace("\"", "\\\"")
                .replace("\n", "\\n")
                .replace("\r", "\\r")
                .replace("\t", "\\t");
        sb.append('"').append(escaped).append('"');
    }
}
