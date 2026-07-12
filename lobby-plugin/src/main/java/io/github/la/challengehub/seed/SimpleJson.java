package io.github.la.challengehub.seed;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

final class SimpleJson {
    private final String input;
    private int index;

    private SimpleJson(String input) {
        this.input = input == null ? "" : input;
    }

    static Object parse(String input) {
        SimpleJson parser = new SimpleJson(input);
        Object value = parser.readValue();
        parser.skipWhitespace();
        if (!parser.isAtEnd()) {
            throw new SeedSearchException("Invalid JSON: trailing data at offset " + parser.index);
        }
        return value;
    }

    private Object readValue() {
        skipWhitespace();
        if (isAtEnd()) {
            throw new SeedSearchException("Invalid JSON: unexpected end of input");
        }
        char current = this.input.charAt(this.index);
        return switch (current) {
            case '{' -> readObject();
            case '[' -> readArray();
            case '"' -> readString();
            case 't' -> readLiteral("true", Boolean.TRUE);
            case 'f' -> readLiteral("false", Boolean.FALSE);
            case 'n' -> readLiteral("null", null);
            default -> readNumber();
        };
    }

    private Map<String, Object> readObject() {
        expect('{');
        Map<String, Object> object = new LinkedHashMap<>();
        skipWhitespace();
        if (consume('}')) {
            return object;
        }
        while (true) {
            skipWhitespace();
            String key = readString();
            skipWhitespace();
            expect(':');
            object.put(key, readValue());
            skipWhitespace();
            if (consume('}')) {
                return object;
            }
            expect(',');
        }
    }

    private List<Object> readArray() {
        expect('[');
        List<Object> values = new ArrayList<>();
        skipWhitespace();
        if (consume(']')) {
            return values;
        }
        while (true) {
            values.add(readValue());
            skipWhitespace();
            if (consume(']')) {
                return values;
            }
            expect(',');
        }
    }

    private String readString() {
        expect('"');
        StringBuilder builder = new StringBuilder();
        while (!isAtEnd()) {
            char current = this.input.charAt(this.index++);
            if (current == '"') {
                return builder.toString();
            }
            if (current != '\\') {
                builder.append(current);
                continue;
            }
            if (isAtEnd()) {
                throw new SeedSearchException("Invalid JSON string escape at end of input");
            }
            char escaped = this.input.charAt(this.index++);
            switch (escaped) {
                case '"' -> builder.append('"');
                case '\\' -> builder.append('\\');
                case '/' -> builder.append('/');
                case 'b' -> builder.append('\b');
                case 'f' -> builder.append('\f');
                case 'n' -> builder.append('\n');
                case 'r' -> builder.append('\r');
                case 't' -> builder.append('\t');
                case 'u' -> builder.append(readUnicodeEscape());
                default -> throw new SeedSearchException("Invalid JSON string escape: \\" + escaped);
            }
        }
        throw new SeedSearchException("Invalid JSON string: missing closing quote");
    }

    private char readUnicodeEscape() {
        if (this.index + 4 > this.input.length()) {
            throw new SeedSearchException("Invalid JSON unicode escape at offset " + this.index);
        }
        String hex = this.input.substring(this.index, this.index + 4);
        this.index += 4;
        try {
            return (char) Integer.parseInt(hex, 16);
        } catch (NumberFormatException exception) {
            throw new SeedSearchException("Invalid JSON unicode escape: " + hex, exception);
        }
    }

    private Object readLiteral(String literal, Object value) {
        if (!this.input.startsWith(literal, this.index)) {
            throw new SeedSearchException("Invalid JSON literal at offset " + this.index);
        }
        this.index += literal.length();
        return value;
    }

    private Number readNumber() {
        int start = this.index;
        if (consume('-')) {
            // sign consumed
        }
        readDigits();
        boolean floating = false;
        if (consume('.')) {
            floating = true;
            readDigits();
        }
        if (!isAtEnd() && (this.input.charAt(this.index) == 'e' || this.input.charAt(this.index) == 'E')) {
            floating = true;
            this.index++;
            if (!isAtEnd() && (this.input.charAt(this.index) == '+' || this.input.charAt(this.index) == '-')) {
                this.index++;
            }
            readDigits();
        }
        String raw = this.input.substring(start, this.index);
        try {
            return floating ? Double.parseDouble(raw) : Long.parseLong(raw);
        } catch (NumberFormatException exception) {
            throw new SeedSearchException("Invalid JSON number: " + raw, exception);
        }
    }

    private void readDigits() {
        int start = this.index;
        while (!isAtEnd() && Character.isDigit(this.input.charAt(this.index))) {
            this.index++;
        }
        if (start == this.index) {
            throw new SeedSearchException("Invalid JSON number at offset " + this.index);
        }
    }

    private void skipWhitespace() {
        while (!isAtEnd() && Character.isWhitespace(this.input.charAt(this.index))) {
            this.index++;
        }
    }

    private void expect(char expected) {
        if (isAtEnd() || this.input.charAt(this.index) != expected) {
            throw new SeedSearchException("Invalid JSON: expected '" + expected + "' at offset " + this.index);
        }
        this.index++;
    }

    private boolean consume(char expected) {
        if (!isAtEnd() && this.input.charAt(this.index) == expected) {
            this.index++;
            return true;
        }
        return false;
    }

    private boolean isAtEnd() {
        return this.index >= this.input.length();
    }
}
