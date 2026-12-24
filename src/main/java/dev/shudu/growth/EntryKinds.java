package dev.shudu.growth;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Map;

// What can be filled in, and which fields each kind has. Every field is optional.
public class EntryKinds {

    enum Type { TEXT, LONG_TEXT, DATE, DATES, NUMBER, FLAG }

    static final Map<String, Map<String, Type>> KINDS = Map.ofEntries(
            Map.entry("weekday", Map.of("day", Type.NUMBER, "focus", Type.TEXT)),
            Map.entry("priority", Map.of("week", Type.DATE, "text", Type.TEXT, "done", Type.FLAG)),
            Map.entry("task", Map.of("date", Type.DATE, "text", Type.TEXT, "done", Type.FLAG)),
            Map.entry("event", Map.of("date", Type.DATE, "title", Type.TEXT)),
            Map.entry("habit", Map.of("name", Type.TEXT, "perWeek", Type.NUMBER, "done", Type.DATES)),
            Map.entry("journal", Map.of("date", Type.DATE, "area", Type.TEXT, "text", Type.LONG_TEXT)),
            Map.entry("reading", Map.of("quarter", Type.NUMBER, "plan", Type.TEXT, "done", Type.FLAG)),
            Map.entry("passage", Map.of("date", Type.DATE, "reference", Type.TEXT, "notes", Type.LONG_TEXT)),
            Map.entry("prayer", Map.of("date", Type.DATE, "prayer", Type.LONG_TEXT, "answered", Type.FLAG,
                    "answer", Type.LONG_TEXT)),
            Map.entry("church", Map.of("date", Type.DATE, "notes", Type.LONG_TEXT)),
            Map.entry("application", Map.of("company", Type.TEXT, "role", Type.TEXT, "link", Type.TEXT,
                    "date", Type.DATE, "status", Type.TEXT, "followUp", Type.DATE)),
            Map.entry("skill", Map.of("name", Type.TEXT, "level", Type.TEXT)),
            Map.entry("certification", Map.of("name", Type.TEXT, "status", Type.TEXT, "date", Type.DATE)),
            Map.entry("project", Map.of("name", Type.TEXT, "link", Type.TEXT, "notes", Type.LONG_TEXT)),
            Map.entry("interview", Map.of("date", Type.DATE, "company", Type.TEXT, "notes", Type.LONG_TEXT)),
            Map.entry("category", Map.of("name", Type.TEXT, "type", Type.TEXT, "budget", Type.NUMBER)),
            Map.entry("money", Map.of("month", Type.NUMBER, "category", Type.TEXT, "amount", Type.NUMBER,
                    "note", Type.TEXT)),
            Map.entry("saving", Map.of("name", Type.TEXT, "target", Type.NUMBER, "saved", Type.NUMBER)),
            Map.entry("debt", Map.of("name", Type.TEXT, "owed", Type.NUMBER, "paid", Type.NUMBER,
                    "monthly", Type.NUMBER)),
            Map.entry("wellbeing", Map.of("date", Type.DATE, "mood", Type.NUMBER, "energy", Type.NUMBER,
                    "sleep", Type.NUMBER, "movement", Type.TEXT, "triggered", Type.LONG_TEXT,
                    "helped", Type.LONG_TEXT)),
            Map.entry("weekly", Map.of("week", Type.DATE, "accomplished", Type.LONG_TEXT, "struggled", Type.LONG_TEXT,
                    "learned", Type.LONG_TEXT, "matched", Type.LONG_TEXT, "improve", Type.LONG_TEXT)),
            Map.entry("quarterly", Map.of("quarter", Type.NUMBER, "keep", Type.LONG_TEXT, "stop", Type.LONG_TEXT,
                    "start", Type.LONG_TEXT, "focus", Type.LONG_TEXT)),
            Map.entry("yearly", Map.of("proud", Type.LONG_TEXT, "hard", Type.LONG_TEXT, "learned", Type.LONG_TEXT,
                    "next", Type.LONG_TEXT)),
            // more kinds go here
            Map.entry("",Map.of()));

    // Returns what is wrong with the fields, or null if they are fine
    static String problem(String kind, Map<String, Object> data) {
        Map<String, Type> fields = KINDS.get(kind);
        for (Map.Entry<String, Object> field : data.entrySet()) {
            Type type = fields.get(field.getKey());
            if (type == null) {
                return "unknown field " + field.getKey();
            }
            if (field.getValue() != null && !fits(type, field.getValue())) {
                return field.getKey() + " is not valid";
            }
        }
        return null;
    }

    private static boolean fits(Type type, Object value) {
        return switch (type) {
            case TEXT -> value instanceof String text && text.length() <= 500;
            case LONG_TEXT -> value instanceof String text && text.length() <= 10_000;
            case DATE -> isDate(value);
            case DATES -> value instanceof List<?> list && list.size() <= 400 && list.stream().allMatch(EntryKinds::isDate);
            case NUMBER -> value instanceof Number number && number.doubleValue() >= 0
                    && number.doubleValue() <= 1_000_000_000;
            case FLAG -> value instanceof Boolean;
        };
    }

    private static boolean isDate(Object value) {
        try {
            return value instanceof String text && LocalDate.parse(text) != null;
        } catch (DateTimeParseException e) {
            return false;
        }
    }
}
