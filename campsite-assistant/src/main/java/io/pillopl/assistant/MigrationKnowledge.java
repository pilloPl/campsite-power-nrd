package io.pillopl.assistant;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/**
 * What the assistant knows besides the live state, loaded once from the classpath: the new model
 * ({@code assistant/CLAUDE.md}, {@code assistant/swiat.md}), the re-wired places ({@code assistant/miejsca.md}), the
 * "Co i jak" mapping (section of {@code assistant/archetypy.md}) and the migration folder ({@code migracja/**}: any
 * JSON or Markdown, e.g. decyzje.json, problemy.json, migracja.md). Entries of the migration folder are every JSON
 * object with an {@code id} in any array of any file, so a richer folder needs no code change.
 */
public class MigrationKnowledge {

    /**
     * Above this the migration folder goes into the prompt as an index only; the entries are read by the tool.
     */
    static final int MAX_FOLDER_IN_PROMPT = 60_000;

    static final int MAX_ENTRY_IN_PROMPT = 2_500;

    private final ObjectMapper json = new ObjectMapper();
    private final String newModel;
    private final String world;
    private final String places;
    private final String mapping;
    private final Map<String, String> folder = new LinkedHashMap<>();
    private final List<Entry> entries = new ArrayList<>();

    /**
     * One entry of the migration folder: a decision, a problem or anything else with an id.
     *
     * @param kind the name of the array it came from (e.g. decyzje, problemy)
     */
    public record Entry(String id, String kind, String file, JsonNode content) {

        public String status() {
            JsonNode status = content.get("status");
            return status == null || status.isNull() ? null : status.asText();
        }

        /**
         * A decision that may be cited: from an array of decisions with an accepted status (przyjęta / przyjeta /
         * accepted) or without a status. Rejected, replaced, open or hypothetical decisions are not citable.
         */
        public boolean usableDecision() {
            if (!kind.toLowerCase(Locale.ROOT).startsWith("decyz")) {
                return false;
            }
            String s = status() == null ? "" : status().toLowerCase(Locale.ROOT);
            return s.isEmpty() || s.startsWith("przyj") || s.startsWith("accept") || s.startsWith("zaakcept");
        }

        /**
         * The entry without its working history (queries, history, dates), for the prompt and the tool.
         */
        public JsonNode essence() {
            if (!content.isObject()) {
                return content;
            }
            com.fasterxml.jackson.databind.node.ObjectNode copy = ((com.fasterxml.jackson.databind.node.ObjectNode) content).deepCopy();
            copy.remove(BULKY);
            JsonNode verdict = copy.get("werdykt");
            if (verdict != null && verdict.isObject() && verdict.has("uwagi")) {
                copy.put("werdykt", verdict.path("werdykt").asText() + ": " + verdict.get("uwagi").asText());
            }
            return copy;
        }
    }

    /**
     * Fields of an entry that record how it was reached, not what it says; left out of the prompt.
     */
    static final List<String> BULKY = List.of("zapytania", "historia", "data", "kto", "krok");

    public MigrationKnowledge() {
        this.newModel = text("classpath:assistant/CLAUDE.md");
        this.world = text("classpath:assistant/swiat.md");
        this.places = text("classpath:assistant/miejsca.md");
        this.mapping = section(text("classpath:assistant/archetypy.md"), "### Co i jak");
        try {
            Resource[] resources = new PathMatchingResourcePatternResolver().getResources("classpath*:migracja/**/*");
            List<Resource> sorted = new ArrayList<>(List.of(resources));
            sorted.sort(Comparator.comparing(r -> String.valueOf(r.getFilename())));
            for (Resource resource : sorted) {
                String name = resource.getFilename();
                if (name == null || !resource.isReadable() || !(name.endsWith(".json") || name.endsWith(".md"))) {
                    continue;
                }
                String content = new String(resource.getContentAsByteArray(), StandardCharsets.UTF_8);
                folder.put(name, content);
                if (name.endsWith(".json")) {
                    collect(name, null, json.readTree(content));
                }
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private void collect(String file, String kind, JsonNode node) {
        if (node.isObject()) {
            if (kind != null && node.hasNonNull("id")) {
                entries.add(new Entry(node.get("id").asText(), kind, file, node));
                return;
            }
            Iterator<Map.Entry<String, JsonNode>> fields = node.fields();
            while (fields.hasNext()) {
                Map.Entry<String, JsonNode> field = fields.next();
                collect(file, field.getValue().isArray() ? field.getKey() : kind, field.getValue());
            }
        } else if (node.isArray()) {
            node.forEach(element -> collect(file, kind, element));
        }
    }

    public String newModel() {
        return newModel;
    }

    public String world() {
        return world;
    }

    public String places() {
        return places;
    }

    public String mapping() {
        return mapping;
    }

    public Map<String, String> folder() {
        return folder;
    }

    public List<Entry> entries() {
        return entries;
    }

    /**
     * The migration folder for the prompt: whole files while small, an index of the entries above.
     */
    public String folderForPrompt() {
        StringBuilder text = new StringBuilder();
        folder.forEach((name, content) -> {
            if (name.endsWith(".md")) {
                text.append("\n#### ").append(name).append("\n\n").append(content.strip()).append("\n");
            }
        });
        Map<String, List<Entry>> byKind = new LinkedHashMap<>();
        entries.forEach(entry -> byKind.computeIfAbsent(entry.kind() + " (" + entry.file() + ")", k -> new ArrayList<>()).add(entry));
        byKind.forEach((kind, list) -> {
            text.append("\n#### ").append(kind).append(" - bez historii i zapytań (pełne: narzędzie decisions)\n\n");
            for (Entry entry : list) {
                String line = entry.essence().toString();
                String citable = entry.kind().toLowerCase(Locale.ROOT).startsWith("decyz")
                        ? (entry.usableDecision() ? " [WOLNO POWOŁAĆ]" : " [NIE WOLNO POWOŁAĆ: " + entry.status() + "]") : "";
                text.append("- ").append(entry.id()).append(citable).append(": ")
                        .append(abbreviate(line, MAX_ENTRY_IN_PROMPT)).append("\n");
            }
        });
        folder.forEach((name, content) -> {
            if (name.endsWith(".json") && entries.stream().noneMatch(e -> e.file().equals(name))) {
                text.append("\n#### ").append(name).append("\n\n").append(abbreviate(content.strip(), 4000)).append("\n");
            }
        });
        return abbreviate(text.toString(), MAX_FOLDER_IN_PROMPT);
    }

    public Optional<Entry> entry(String id) {
        return entries.stream().filter(e -> e.id().equalsIgnoreCase(id == null ? "" : id.trim())).findFirst();
    }

    public List<Entry> search(String query) {
        if (query == null || query.isBlank()) {
            return entries;
        }
        String needle = query.trim().toLowerCase(Locale.ROOT);
        Optional<Entry> byId = entry(needle);
        if (byId.isPresent()) {
            return List.of(byId.get());
        }
        List<String> words = List.of(needle.split("\\s+"));
        return entries.stream()
                .filter(e -> {
                    String content = e.content().toString().toLowerCase(Locale.ROOT);
                    return words.stream().allMatch(content::contains);
                })
                .toList();
    }

    private static String firstText(JsonNode node) {
        for (String field : List.of("decyzja", "opis", "nowy", "stary")) {
            if (node.hasNonNull(field)) {
                return node.get(field).asText();
            }
        }
        return node.toString();
    }

    static String section(String markdown, String heading) {
        int start = markdown.indexOf(heading);
        if (start < 0) {
            return "";
        }
        int end = markdown.indexOf("\n### ", start + heading.length());
        return markdown.substring(start, end < 0 ? markdown.length() : end).strip();
    }

    private static String text(String location) {
        try {
            Resource resource = new PathMatchingResourcePatternResolver().getResource(location);
            return resource.exists() ? new String(resource.getContentAsByteArray(), StandardCharsets.UTF_8) : "";
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    static String abbreviate(String text, int max) {
        return text.length() <= max ? text : text.substring(0, max) + "…";
    }
}
