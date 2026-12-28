package company.sala.ring;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** A bounded, private list of recent queries; no remote autocomplete requests. */
final class SearchHistory {
    static final int MAX_RECENT = 20;
    static final int MAX_QUERY = 120;
    private SearchHistory() {}

    static String normalize(String query) {
        if (query == null) return "";
        String clean = query.replaceAll("[\\p{Cntrl}\\s]+", " ").trim();
        int count = clean.codePointCount(0, clean.length());
        return count <= MAX_QUERY ? clean : clean.substring(0, clean.offsetByCodePoints(0, MAX_QUERY)).trim();
    }

    static List<String> record(List<String> past, String query) {
        String value = normalize(query);
        if (value.isEmpty()) return past;
        ArrayList<String> result = new ArrayList<>();
        result.add(value);
        for (String item : past) {
            String normalized = normalize(item);
            if (!normalized.isEmpty() && result.stream().noneMatch(n -> n.equalsIgnoreCase(normalized))) result.add(normalized);
            if (result.size() >= MAX_RECENT) break;
        }
        return java.util.Collections.unmodifiableList(result);
    }

    static List<String> decode(String stored) {
        ArrayList<String> list = new ArrayList<>();
        if (stored != null) for (String item : stored.split("\\n")) {
            String clean = normalize(item);
            if (!clean.isEmpty() && list.stream().noneMatch(n -> n.equalsIgnoreCase(clean))) list.add(clean);
            if (list.size() >= MAX_RECENT) break;
        }
        return java.util.Collections.unmodifiableList(list);
    }

    static List<String> suggest(List<String> past, String query, int limit) {
        String needle = normalize(query).toLowerCase(Locale.ROOT);
        ArrayList<String> matches = new ArrayList<>();
        if (limit <= 0) return matches;
        for (String item : past) {
            if (item.toLowerCase(Locale.ROOT).contains(needle)) matches.add(item);
            if (matches.size() >= limit) break;
        }
        return matches;
    }
}
