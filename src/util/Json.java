package util;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class Json {

    private Json() {}

    public static Object parse(String source) {
        Parser parser = new Parser(source);
        Object value = parser.readValue(0);
        parser.skipWhitespace();
        if (!parser.isAtEnd()) {
            throw new IllegalArgumentException("Unexpected content after JSON value");
        }
        return value;
    }

    @SuppressWarnings("unchecked")
    public static Map<String, Object> parseObject(String source) {
        Object value = parse(source);
        if (!(value instanceof Map<?, ?>)) {
            throw new IllegalArgumentException("Expected a JSON object");
        }
        return (Map<String, Object>) value;
    }

    public static String stringify(Object value) {
        StringBuilder output = new StringBuilder();
        writeValue(output, value);
        return output.toString();
    }

    private static void writeValue(StringBuilder output, Object value) {
        if (value == null) {
            output.append("null");
        } else if (value instanceof String text) {
            writeString(output, text);
        } else if (value instanceof Number || value instanceof Boolean) {
            output.append(value);
        } else if (value instanceof Map<?, ?> map) {
            output.append('{');
            boolean first = true;
            for (Map.Entry<?, ?> entry : map.entrySet()) {
                if (!(entry.getKey() instanceof String key)) {
                    throw new IllegalArgumentException("JSON object keys must be strings");
                }
                if (!first) output.append(',');
                writeString(output, key);
                output.append(':');
                writeValue(output, entry.getValue());
                first = false;
            }
            output.append('}');
        } else if (value instanceof Iterable<?> values) {
            output.append('[');
            boolean first = true;
            for (Object item : values) {
                if (!first) output.append(',');
                writeValue(output, item);
                first = false;
            }
            output.append(']');
        } else {
            throw new IllegalArgumentException("Unsupported JSON value: " + value.getClass().getName());
        }
    }

    private static void writeString(StringBuilder output, String value) {
        output.append('"');
        for (int index = 0; index < value.length(); index++) {
            char character = value.charAt(index);
            switch (character) {
                case '"' -> output.append("\\\"");
                case '\\' -> output.append("\\\\");
                case '\b' -> output.append("\\b");
                case '\f' -> output.append("\\f");
                case '\n' -> output.append("\\n");
                case '\r' -> output.append("\\r");
                case '\t' -> output.append("\\t");
                default -> {
                    if (character < 0x20) {
                        output.append(String.format("\\u%04x", (int) character));
                    } else {
                        output.append(character);
                    }
                }
            }
        }
        output.append('"');
    }

    private static final class Parser {
        private final String source;
        private int index;

        private Parser(String source) {
            this.source = source;
        }

        private Object readValue(int depth) {
            if (depth > 64) throw error("JSON nesting is too deep");
            skipWhitespace();
            if (isAtEnd()) throw error("Expected a JSON value");
            return switch (source.charAt(index)) {
                case '{' -> readObject(depth + 1);
                case '[' -> readArray(depth + 1);
                case '"' -> readString();
                case 't' -> readLiteral("true", Boolean.TRUE);
                case 'f' -> readLiteral("false", Boolean.FALSE);
                case 'n' -> readLiteral("null", null);
                default -> readNumber();
            };
        }

        private Map<String, Object> readObject(int depth) {
            Map<String, Object> object = new LinkedHashMap<>();
            index++;
            skipWhitespace();
            if (take('}')) return object;
            do {
                skipWhitespace();
                if (isAtEnd() || source.charAt(index) != '"') throw error("Expected an object key");
                String key = readString();
                skipWhitespace();
                if (!take(':')) throw error("Expected ':' after object key");
                object.put(key, readValue(depth));
                skipWhitespace();
                if (take('}')) return object;
                if (!take(',')) throw error("Expected ',' or '}' in object");
            } while (true);
        }

        private List<Object> readArray(int depth) {
            List<Object> array = new ArrayList<>();
            index++;
            skipWhitespace();
            if (take(']')) return array;
            do {
                array.add(readValue(depth));
                skipWhitespace();
                if (take(']')) return array;
                if (!take(',')) throw error("Expected ',' or ']' in array");
            } while (true);
        }

        private String readString() {
            index++;
            StringBuilder value = new StringBuilder();
            while (!isAtEnd()) {
                char character = source.charAt(index++);
                if (character == '"') return value.toString();
                if (character < 0x20) throw error("Unescaped control character in string");
                if (character != '\\') {
                    value.append(character);
                    continue;
                }
                if (isAtEnd()) throw error("Incomplete escape sequence");
                char escaped = source.charAt(index++);
                switch (escaped) {
                    case '"', '\\', '/' -> value.append(escaped);
                    case 'b' -> value.append('\b');
                    case 'f' -> value.append('\f');
                    case 'n' -> value.append('\n');
                    case 'r' -> value.append('\r');
                    case 't' -> value.append('\t');
                    case 'u' -> value.append(readUnicodeEscape());
                    default -> throw error("Invalid escape sequence");
                }
            }
            throw error("Unterminated string");
        }

        private char readUnicodeEscape() {
            if (index + 4 > source.length()) throw error("Incomplete Unicode escape");
            try {
                char value = (char) Integer.parseInt(source.substring(index, index + 4), 16);
                index += 4;
                return value;
            } catch (NumberFormatException exception) {
                throw error("Invalid Unicode escape");
            }
        }

        private Object readNumber() {
            int start = index;
            take('-');
            if (!take('0')) {
                readDigits();
            }
            if (take('.')) readDigits();
            if (take('e') || take('E')) {
                if (!take('+')) take('-');
                readDigits();
            }
            if (start == index) throw error("Expected a JSON value");
            try {
                return new BigDecimal(source.substring(start, index));
            } catch (NumberFormatException exception) {
                throw error("Invalid number");
            }
        }

        private void readDigits() {
            int start = index;
            while (!isAtEnd() && Character.isDigit(source.charAt(index))) index++;
            if (start == index) throw error("Expected a digit");
        }

        private Object readLiteral(String text, Object value) {
            if (!source.startsWith(text, index)) throw error("Invalid JSON literal");
            index += text.length();
            return value;
        }

        private void skipWhitespace() {
            while (!isAtEnd() && Character.isWhitespace(source.charAt(index))) index++;
        }

        private boolean take(char expected) {
            if (!isAtEnd() && source.charAt(index) == expected) {
                index++;
                return true;
            }
            return false;
        }

        private boolean isAtEnd() {
            return index >= source.length();
        }

        private IllegalArgumentException error(String message) {
            return new IllegalArgumentException(message + " at character " + index);
        }
    }
}