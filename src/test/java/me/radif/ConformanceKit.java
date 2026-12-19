package me.radif;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;
import java.util.Map;

/** Reads the shared conformance kit, in {@code conformance/} inside the package or beside it. */
final class ConformanceKit {

    private static final Path DIRECTORY = Files.isDirectory(Paths.get("conformance"))
            ? Paths.get("conformance")
            : Paths.get("..", "conformance");

    private ConformanceKit() {
    }

    static Map<String, Object> file(String name) {
        try {
            return Json.parseObject(new String(Files.readAllBytes(DIRECTORY.resolve(name)), StandardCharsets.UTF_8));
        } catch (IOException unreadable) {
            throw new UncheckedIOException(unreadable);
        }
    }

    @SuppressWarnings("unchecked")
    static List<Map<String, Object>> cases(Map<String, Object> file) {
        return (List<Map<String, Object>>) file.get("cases");
    }

    @SuppressWarnings("unchecked")
    static Map<String, Object> object(Object value) {
        return (Map<String, Object>) value;
    }
}
