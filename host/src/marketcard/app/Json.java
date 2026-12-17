package marketcard.app;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * JSON toi gian cho backend (khong can thu vien ngoai).
 * - parseObject: chi doc object 1 cap voi gia tri chuoi / so / true / false / null.
 * - Builder: tao object JSON 1 cap.
 */
public final class Json {

    private Json() {
    }

    public static Map<String, String> parseObject(String s) {
        Parser p = new Parser(s);
        Map<String, String> out = p.object();
        p.ws();
        if (p.pos != s.length()) {
            throw new IllegalArgumentException("JSON thừa ký tự");
        }
        return out;
    }

    public static String quote(String s) {
        if (s == null) {
            return "null";
        }
        StringBuilder sb = new StringBuilder(s.length() + 2).append('"');
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '"': sb.append("\\\""); break;
                case '\\': sb.append("\\\\"); break;
                case '\n': sb.append("\\n"); break;
                case '\r': sb.append("\\r"); break;
                case '\t': sb.append("\\t"); break;
                case '<': sb.append("\\u003c"); break;   // an toan khi nhung vao HTML
                default:
                    if (c < 0x20) {
                        sb.append(String.format("\\u%04x", (int) c));
                    } else {
                        sb.append(c);
                    }
            }
        }
        return sb.append('"').toString();
    }

    public static Builder obj() {
        return new Builder();
    }

    public static final class Builder {
        private final StringBuilder sb = new StringBuilder("{");

        private Builder key(String k) {
            if (sb.length() > 1) {
                sb.append(',');
            }
            sb.append(quote(k)).append(':');
            return this;
        }

        public Builder put(String k, String v) {
            key(k).sb.append(quote(v));
            return this;
        }

        public Builder put(String k, long v) {
            key(k).sb.append(v);
            return this;
        }

        public Builder put(String k, boolean v) {
            key(k).sb.append(v);
            return this;
        }

        /** Gia tri da la JSON (object/array). */
        public Builder raw(String k, String json) {
            key(k).sb.append(json);
            return this;
        }

        @Override
        public String toString() {
            return sb.toString() + "}";
        }
    }

    private static final class Parser {
        final String s;
        int pos;

        Parser(String s) {
            this.s = s;
        }

        void ws() {
            while (pos < s.length() && Character.isWhitespace(s.charAt(pos))) {
                pos++;
            }
        }

        char peek() {
            if (pos >= s.length()) {
                throw new IllegalArgumentException("JSON không đầy đủ");
            }
            return s.charAt(pos);
        }

        void expect(char c) {
            ws();
            if (peek() != c) {
                throw new IllegalArgumentException("JSON sai cú pháp tại vị trí " + pos);
            }
            pos++;
        }

        Map<String, String> object() {
            Map<String, String> m = new LinkedHashMap<>();
            expect('{');
            ws();
            if (peek() == '}') {
                pos++;
                return m;
            }
            while (true) {
                ws();
                String k = string();
                expect(':');
                ws();
                m.put(k, value());
                ws();
                char c = peek();
                pos++;
                if (c == '}') {
                    return m;
                }
                if (c != ',') {
                    throw new IllegalArgumentException("JSON sai cú pháp tại vị trí " + (pos - 1));
                }
            }
        }

        String value() {
            char c = peek();
            if (c == '"') {
                return string();
            }
            if (s.startsWith("null", pos)) {
                pos += 4;
                return null;
            }
            if (s.startsWith("true", pos)) {
                pos += 4;
                return "true";
            }
            if (s.startsWith("false", pos)) {
                pos += 5;
                return "false";
            }
            int start = pos;
            while (pos < s.length() && "+-0123456789.eE".indexOf(s.charAt(pos)) >= 0) {
                pos++;
            }
            if (start == pos) {
                throw new IllegalArgumentException("Chỉ hỗ trợ giá trị chuỗi / số / true / false / null");
            }
            return s.substring(start, pos);
        }

        String string() {
            if (peek() != '"') {
                throw new IllegalArgumentException("Cần chuỗi tại vị trí " + pos);
            }
            pos++;
            StringBuilder sb = new StringBuilder();
            while (true) {
                char c = peek();
                pos++;
                if (c == '"') {
                    return sb.toString();
                }
                if (c != '\\') {
                    sb.append(c);
                    continue;
                }
                char e = peek();
                pos++;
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
                        if (pos + 4 > s.length()) {
                            throw new IllegalArgumentException("JSON không đầy đủ");
                        }
                        sb.append((char) Integer.parseInt(s.substring(pos, pos + 4), 16));
                        pos += 4;
                        break;
                    default:
                        throw new IllegalArgumentException("Ký tự thoát không hợp lệ");
                }
            }
        }
    }
}
