package com.campusmarketplace.http;

import com.campusmarketplace.exception.ApiException;
import com.campusmarketplace.model.BaseEntity;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Simple JSON parser and writer using only standard JDK classes.
 */
public final class Json {

    private final String text;
    private int pos;

    private Json(String text) {
        this.text = text;
    }

    public static Object parse(String text) throws ApiException {
        Json parser = new Json(text);
        parser.skipSpaces();
        Object value = parser.readValue();
        parser.skipSpaces();
        if (parser.pos != text.length()) {
            throw new ApiException(400, "Invalid JSON near position " + parser.pos);
        }
        return value;
    }

    private Object readValue() throws ApiException {
        if (pos >= text.length()) {
            throw new ApiException(400, "Unexpected end of JSON");
        }
        char c = text.charAt(pos);
        if (c == '{') return readObject();
        if (c == '[') return readArray();
        if (c == '"') return readString();
        if (c == '-' || Character.isDigit(c)) return readNumber();
        if (text.startsWith("true", pos)) { pos += 4; return true; }
        if (text.startsWith("false", pos)) { pos += 5; return false; }
        if (text.startsWith("null", pos)) { pos += 4; return null; }
        throw new ApiException(400, "Invalid JSON character '" + c + "' at position " + pos);
    }

    private Map<String, Object> readObject() throws ApiException {
        Map<String, Object> map = new LinkedHashMap<>();
        pos++; // skip '{'
        skipSpaces();
        if (pos < text.length() && text.charAt(pos) == '}') {
            pos++;
            return map;
        }
        while (pos < text.length()) {
            skipSpaces();
            if (pos >= text.length() || text.charAt(pos) != '"') {
                throw new ApiException(400, "Expected JSON key at position " + pos);
            }
            String key = readString();
            skipSpaces();
            if (pos >= text.length() || text.charAt(pos++) != ':') {
                throw new ApiException(400, "Expected ':' at position " + pos);
            }
            skipSpaces();
            map.put(key, readValue());
            skipSpaces();
            if (pos >= text.length()) break;
            char c = text.charAt(pos++);
            if (c == '}') return map;
            if (c != ',') throw new ApiException(400, "Expected ',' or '}' at position " + pos);
        }
        throw new ApiException(400, "Unclosed JSON object");
    }

    private List<Object> readArray() throws ApiException {
        List<Object> list = new ArrayList<>();
        pos++; // skip '['
        skipSpaces();
        if (pos < text.length() && text.charAt(pos) == ']') {
            pos++;
            return list;
        }
        while (pos < text.length()) {
            skipSpaces();
            list.add(readValue());
            skipSpaces();
            if (pos >= text.length()) break;
            char c = text.charAt(pos++);
            if (c == ']') return list;
            if (c != ',') throw new ApiException(400, "Expected ',' or ']' at position " + pos);
        }
        throw new ApiException(400, "Unclosed JSON array");
    }

    private String readString() throws ApiException {
        pos++; // skip opening '"'
        StringBuilder sb = new StringBuilder();
        while (pos < text.length()) {
            char c = text.charAt(pos++);
            if (c == '"') return sb.toString();
            if (c == '\\' && pos < text.length()) {
                char esc = text.charAt(pos++);
                if (esc == 'n') sb.append('\n');
                else if (esc == 'r') sb.append('\r');
                else if (esc == 't') sb.append('\t');
                else if (esc == 'b') sb.append('\b');
                else if (esc == 'f') sb.append('\f');
                else sb.append(esc);
            } else {
                sb.append(c);
            }
        }
        throw new ApiException(400, "Unterminated JSON string");
    }

    private Double readNumber() throws ApiException {
        int start = pos;
        while (pos < text.length() && "+-0123456789.eE".indexOf(text.charAt(pos)) >= 0) {
            pos++;
        }
        String num = text.substring(start, pos);
        try {
            return Double.parseDouble(num);
        } catch (NumberFormatException e) {
            throw new ApiException(400, "Invalid number '" + num + "'");
        }
    }

    private void skipSpaces() {
        while (pos < text.length() && Character.isWhitespace(text.charAt(pos))) {
            pos++;
        }
    }

    public static String write(Object value) {
        StringBuilder sb = new StringBuilder();
        writeValue(value, sb);
        return sb.toString();
    }

    private static void writeValue(Object value, StringBuilder sb) {
        if (value == null) {
            sb.append("null");
        } else if (value instanceof String) {
            writeString((String) value, sb);
        } else if (value instanceof Boolean) {
            sb.append(value);
        } else if (value instanceof Number) {
            double d = ((Number) value).doubleValue();
            if (d == Math.rint(d)) {
                sb.append((long) d);
            } else {
                sb.append(d);
            }
        } else if (value instanceof BaseEntity) {
            writeValue(((BaseEntity) value).toMap(), sb);
        } else if (value instanceof Map<?, ?>) {
            Map<?, ?> map = (Map<?, ?>) value;
            sb.append('{');
            boolean first = true;
            for (Map.Entry<?, ?> e : map.entrySet()) {
                if (!first) sb.append(',');
                first = false;
                writeString(String.valueOf(e.getKey()), sb);
                sb.append(':');
                writeValue(e.getValue(), sb);
            }
            sb.append('}');
        } else if (value instanceof Collection<?>) {
            Collection<?> list = (Collection<?>) value;
            sb.append('[');
            boolean first = true;
            for (Object item : list) {
                if (!first) sb.append(',');
                first = false;
                writeValue(item, sb);
            }
            sb.append(']');
        } else {
            writeString(value.toString(), sb);
        }
    }

    private static void writeString(String s, StringBuilder sb) {
        sb.append('"');
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '"') sb.append("\\\"");
            else if (c == '\\') sb.append("\\\\");
            else if (c == '\n') sb.append("\\n");
            else if (c == '\r') sb.append("\\r");
            else if (c == '\t') sb.append("\\t");
            else if (c == '\b') sb.append("\\b");
            else if (c == '\f') sb.append("\\f");
            else sb.append(c);
        }
        sb.append('"');
    }
}
