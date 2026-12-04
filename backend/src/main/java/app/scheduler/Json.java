package app.scheduler;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Small JSON parser/writer for the dependency-free API and local store. */
public final class Json {
    private Json() { }

    public static Object parse(String text) {
        Parser parser = new Parser(text == null ? "" : text);
        Object value = parser.value();
        parser.space();
        if (parser.index != parser.text.length()) throw new IllegalArgumentException("Invalid JSON.");
        return value;
    }

    public static String stringify(Object value) {
        StringBuilder out = new StringBuilder();
        write(value, out);
        return out.toString();
    }

    @SuppressWarnings("unchecked")
    public static Map<String, Object> object(Object value) {
        return value instanceof Map ? (Map<String, Object>) value : new LinkedHashMap<String, Object>();
    }

    private static void write(Object value, StringBuilder out) {
        if (value == null) { out.append("null"); return; }
        if (value instanceof String) { string((String) value, out); return; }
        if (value instanceof Number || value instanceof Boolean) { out.append(value); return; }
        if (value instanceof Map) {
            out.append('{');
            boolean first = true;
            for (Map.Entry<?, ?> entry : ((Map<?, ?>) value).entrySet()) {
                if (!first) out.append(',');
                first = false;
                string(String.valueOf(entry.getKey()), out);
                out.append(':');
                write(entry.getValue(), out);
            }
            out.append('}');
            return;
        }
        if (value instanceof Iterable) {
            out.append('[');
            boolean first = true;
            for (Object item : (Iterable<?>) value) {
                if (!first) out.append(',');
                first = false;
                write(item, out);
            }
            out.append(']');
            return;
        }
        string(String.valueOf(value), out);
    }

    private static void string(String value, StringBuilder out) {
        out.append('"');
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (c == '"' || c == '\\') out.append('\\').append(c);
            else if (c == '\n') out.append("\\n");
            else if (c == '\r') out.append("\\r");
            else if (c == '\t') out.append("\\t");
            else if (c < 32) out.append(String.format("\\u%04x", (int) c));
            else out.append(c);
        }
        out.append('"');
    }

    private static final class Parser {
        final String text;
        int index;
        Parser(String text) { this.text = text; }
        void space() { while (index < text.length() && Character.isWhitespace(text.charAt(index))) index++; }

        Object value() {
            space();
            if (index >= text.length()) throw new IllegalArgumentException("Invalid JSON.");
            char c = text.charAt(index);
            if (c == '"') return string();
            if (c == '{') return object();
            if (c == '[') return array();
            if (text.startsWith("true", index)) { index += 4; return Boolean.TRUE; }
            if (text.startsWith("false", index)) { index += 5; return Boolean.FALSE; }
            if (text.startsWith("null", index)) { index += 4; return null; }
            int start = index;
            while (index < text.length() && "-+0123456789.eE".indexOf(text.charAt(index)) >= 0) index++;
            if (start == index) throw new IllegalArgumentException("Invalid JSON.");
            String number = text.substring(start, index);
            try {
                if (number.indexOf('.') >= 0 || number.indexOf('e') >= 0 || number.indexOf('E') >= 0)
                    return Double.valueOf(number);
                return Long.valueOf(number);
            }
            catch (NumberFormatException ex) { throw new IllegalArgumentException("Invalid JSON number."); }
        }

        Map<String, Object> object() {
            Map<String, Object> result = new LinkedHashMap<String, Object>();
            index++;
            space();
            if (take('}')) return result;
            while (true) {
                space();
                if (index >= text.length() || text.charAt(index) != '"') throw new IllegalArgumentException("Invalid JSON object.");
                String key = string();
                space();
                if (!take(':')) throw new IllegalArgumentException("Invalid JSON object.");
                result.put(key, value());
                space();
                if (take('}')) return result;
                if (!take(',')) throw new IllegalArgumentException("Invalid JSON object.");
            }
        }

        List<Object> array() {
            List<Object> result = new ArrayList<Object>();
            index++;
            space();
            if (take(']')) return result;
            while (true) {
                result.add(value());
                space();
                if (take(']')) return result;
                if (!take(',')) throw new IllegalArgumentException("Invalid JSON array.");
            }
        }

        String string() {
            index++;
            StringBuilder out = new StringBuilder();
            while (index < text.length()) {
                char c = text.charAt(index++);
                if (c == '"') return out.toString();
                if (c != '\\') { out.append(c); continue; }
                if (index >= text.length()) break;
                char escaped = text.charAt(index++);
                if (escaped == '"' || escaped == '\\' || escaped == '/') out.append(escaped);
                else if (escaped == 'n') out.append('\n');
                else if (escaped == 'r') out.append('\r');
                else if (escaped == 't') out.append('\t');
                else if (escaped == 'b') out.append('\b');
                else if (escaped == 'f') out.append('\f');
                else if (escaped == 'u' && index + 4 <= text.length()) {
                    out.append((char) Integer.parseInt(text.substring(index, index + 4), 16));
                    index += 4;
                } else throw new IllegalArgumentException("Invalid JSON escape.");
            }
            throw new IllegalArgumentException("Unterminated JSON string.");
        }

        boolean take(char expected) {
            if (index < text.length() && text.charAt(index) == expected) { index++; return true; }
            return false;
        }
    }
}
