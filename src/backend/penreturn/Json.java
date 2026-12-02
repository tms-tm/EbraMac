package penreturn;

/**
 * A small JSON reader that uses only String methods and plain arrays (no libraries, no collections).
 * It reads what the web pages send: objects, arrays, strings, numbers, true, false and null.
 * Limits keep a bad request small: at most 8 levels deep and 200 members per object or array.
 */
public class Json {
    public static final int OBJECT = 0, ARRAY = 1, STRING = 2, NUMBER = 3, BOOL = 4, NULL = 5;
    private static final int MAX_DEPTH = 8;
    private static final int MAX_MEMBERS = 200;

    private final int type;
    private String text = "";
    private double number = 0;
    private boolean flag = false;
    private String[] keys = new String[0];   // objects only
    private Json[] values = new Json[0];     // objects and arrays
    private int count = 0;

    private Json(int type) { this.type = type; }

    // ---- reading values ----

    public int type() { return type; }
    public boolean isString() { return type == STRING; }
    public boolean isNumber() { return type == NUMBER; }
    public boolean isBool() { return type == BOOL; }
    public boolean isArray() { return type == ARRAY; }
    public boolean isObject() { return type == OBJECT; }

    public String asString() { return text; }
    public double asNumber() { return number; }
    public boolean asBool() { return flag; }
    public int size() { return count; }

    /** Member of an object, or null if there is none with that name (or this is not an object). */
    public Json get(String key) {
        if (type != OBJECT) return null;
        for (int i = 0; i < count; i++) if (keys[i].equals(key)) return values[i];
        return null;
    }

    /** Element i of an array, or null if out of range. */
    public Json at(int i) {
        if (type != ARRAY || i < 0 || i >= count) return null;
        return values[i];
    }

    /** String member, or def if missing or not a string. */
    public String str(String key, String def) {
        Json j = get(key);
        return j != null && j.isString() ? j.text : def;
    }

    /** Whole-number member, or def if missing, not a number, or not a whole number. */
    public int integer(String key, int def) {
        Json j = get(key);
        if (j == null || !j.isNumber() || j.number != Math.floor(j.number) || Math.abs(j.number) > 1e9) return def;
        return (int) j.number;
    }

    public boolean bool(String key, boolean def) {
        Json j = get(key);
        return j != null && j.isBool() ? j.flag : def;
    }

    /** Array-of-strings member; empty if missing. Anything else is refused with the given message. */
    public String[] strings(String key, String message) throws ValidationException {
        Json j = get(key);
        if (j == null) return new String[0];
        if (!j.isArray()) throw new ValidationException(message);
        String[] out = new String[j.count];
        for (int i = 0; i < j.count; i++) {
            if (!j.values[i].isString()) throw new ValidationException(message);
            out[i] = j.values[i].text;
        }
        return out;
    }

    // ---- parsing ----

    /** Parses one JSON value. Throws ValidationException("Bad request.") for anything that is not valid JSON. */
    public static Json parse(String s) throws ValidationException {
        if (s == null) throw bad();
        int[] pos = {0};
        Json v = value(s, pos, 0);
        skipSpace(s, pos);
        if (pos[0] != s.length()) throw bad();
        return v;
    }

    private static ValidationException bad() { return new ValidationException("Bad request."); }

    private static void skipSpace(String s, int[] pos) {
        while (pos[0] < s.length() && " \t\r\n".indexOf(s.charAt(pos[0])) >= 0) pos[0]++;
    }

    private static Json value(String s, int[] pos, int depth) throws ValidationException {
        if (depth > MAX_DEPTH) throw bad();
        skipSpace(s, pos);
        if (pos[0] >= s.length()) throw bad();
        char c = s.charAt(pos[0]);
        if (c == '{') return object(s, pos, depth);
        if (c == '[') return array(s, pos, depth);
        if (c == '"') {
            Json j = new Json(STRING);
            j.text = string(s, pos);
            return j;
        }
        if (s.startsWith("true", pos[0])) { pos[0] += 4; Json j = new Json(BOOL); j.flag = true; return j; }
        if (s.startsWith("false", pos[0])) { pos[0] += 5; return new Json(BOOL); }
        if (s.startsWith("null", pos[0])) { pos[0] += 4; return new Json(NULL); }
        if (c == '-' || (c >= '0' && c <= '9')) return number(s, pos);
        throw bad();
    }

    private static Json object(String s, int[] pos, int depth) throws ValidationException {
        Json o = new Json(OBJECT);
        o.keys = new String[8];
        o.values = new Json[8];
        pos[0]++; // {
        skipSpace(s, pos);
        if (pos[0] < s.length() && s.charAt(pos[0]) == '}') { pos[0]++; return o; }
        while (true) {
            skipSpace(s, pos);
            if (pos[0] >= s.length() || s.charAt(pos[0]) != '"') throw bad();
            String key = string(s, pos);
            skipSpace(s, pos);
            if (pos[0] >= s.length() || s.charAt(pos[0]) != ':') throw bad();
            pos[0]++;
            Json v = value(s, pos, depth + 1);
            if (o.count >= MAX_MEMBERS) throw bad();
            if (o.count == o.keys.length) {
                o.keys = java.util.Arrays.copyOf(o.keys, o.count * 2);
                o.values = java.util.Arrays.copyOf(o.values, o.count * 2);
            }
            o.keys[o.count] = key;
            o.values[o.count++] = v;
            skipSpace(s, pos);
            if (pos[0] >= s.length()) throw bad();
            char c = s.charAt(pos[0]++);
            if (c == '}') return o;
            if (c != ',') throw bad();
        }
    }

    private static Json array(String s, int[] pos, int depth) throws ValidationException {
        Json a = new Json(ARRAY);
        a.values = new Json[8];
        pos[0]++; // [
        skipSpace(s, pos);
        if (pos[0] < s.length() && s.charAt(pos[0]) == ']') { pos[0]++; return a; }
        while (true) {
            Json v = value(s, pos, depth + 1);
            if (a.count >= MAX_MEMBERS) throw bad();
            if (a.count == a.values.length) a.values = java.util.Arrays.copyOf(a.values, a.count * 2);
            a.values[a.count++] = v;
            skipSpace(s, pos);
            if (pos[0] >= s.length()) throw bad();
            char c = s.charAt(pos[0]++);
            if (c == ']') return a;
            if (c != ',') throw bad();
        }
    }

    private static String string(String s, int[] pos) throws ValidationException {
        StringBuilder sb = new StringBuilder();
        pos[0]++; // opening quote
        while (pos[0] < s.length()) {
            char c = s.charAt(pos[0]++);
            if (c == '"') return sb.toString();
            if (c < 32) throw bad();
            if (c != '\\') { sb.append(c); continue; }
            if (pos[0] >= s.length()) throw bad();
            char e = s.charAt(pos[0]++);
            switch (e) {
                case '"': sb.append('"'); break;
                case '\\': sb.append('\\'); break;
                case '/': sb.append('/'); break;
                case 'b': sb.append('\b'); break;
                case 'f': sb.append('\f'); break;
                case 'n': sb.append('\n'); break;
                case 'r': sb.append('\r'); break;
                case 't': sb.append('\t'); break;
                case 'u':
                    if (pos[0] + 4 > s.length()) throw bad();
                    try {
                        sb.append((char) Integer.parseInt(s.substring(pos[0], pos[0] + 4), 16));
                    } catch (NumberFormatException ex) {
                        throw bad();
                    }
                    pos[0] += 4;
                    break;
                default: throw bad();
            }
        }
        throw bad(); // no closing quote
    }

    private static Json number(String s, int[] pos) throws ValidationException {
        int start = pos[0];
        if (s.charAt(pos[0]) == '-') pos[0]++;
        while (pos[0] < s.length() && "0123456789.eE+-".indexOf(s.charAt(pos[0])) >= 0) pos[0]++;
        Json j = new Json(NUMBER);
        try {
            j.number = Double.parseDouble(s.substring(start, pos[0]));
        } catch (NumberFormatException e) {
            throw bad();
        }
        if (Double.isNaN(j.number) || Double.isInfinite(j.number)) throw bad();
        return j;
    }
}
