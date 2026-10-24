package io.pillopl.acceptance;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/**
 * Files of the reconciliation, one JSON object per line, one file per kind and day:
 * {@code <directory>/acceptance-<kind>-<yyyy-MM-dd>.jsonl}. A line is appended under a file lock, so several
 * processes may write to the same directory.
 */
public class ReconciliationLog {

    private final Path directory;

    private final Clock clock;

    private final ObjectMapper json = new ObjectMapper();

    public ReconciliationLog(Path directory, Clock clock) {
        this.directory = directory;
        this.clock = clock;
    }

    public synchronized void append(String kind, Map<String, Object> entry) {
        byte[] line = (toJson(entry) + "\n").getBytes(StandardCharsets.UTF_8);
        try {
            Files.createDirectories(directory);
            try (FileChannel channel = FileChannel.open(fileOf(kind), StandardOpenOption.CREATE,
                    StandardOpenOption.WRITE, StandardOpenOption.APPEND);
                 FileLock ignored = channel.lock()) {
                channel.write(ByteBuffer.wrap(line));
            }
        } catch (IOException e) {
            throw new ReconciliationNotWritten(fileOf(kind), e);
        }
    }

    /**
     * @return the last lines of today's file of the kind, the newest last; empty when there is no file yet
     */
    public List<String> lastLines(String kind, int limit) {
        Path file = fileOf(kind);
        if (!Files.exists(file)) {
            return List.of();
        }
        try {
            List<String> lines = Files.readAllLines(file, StandardCharsets.UTF_8);
            return List.copyOf(lines.subList(Math.max(0, lines.size() - limit), lines.size()));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    public Path fileOf(String kind) {
        return directory.resolve("acceptance-" + kind + "-" + LocalDate.now(clock) + ".jsonl");
    }

    private String toJson(Map<String, Object> entry) {
        try {
            return json.writeValueAsString(entry);
        } catch (JsonProcessingException e) {
            throw new UncheckedIOException(e);
        }
    }

    /**
     * A line of the reconciliation could not be written.
     */
    public static class ReconciliationNotWritten extends RuntimeException {

        ReconciliationNotWritten(Path file, IOException cause) {
            super("Can't write the reconciliation to " + file, cause);
        }
    }
}
