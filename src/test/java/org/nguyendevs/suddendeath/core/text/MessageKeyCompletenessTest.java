package org.nguyendevs.suddendeath.core.text;

import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Guards against features referencing message keys that were never seeded into
 * {@code language/messages.yml}: a missing key silently renders as the raw
 * config path at runtime, which is exactly the class of bug this test exists
 * to catch.
 */
class MessageKeyCompletenessTest {

    private static final Pattern MSG_KEY = Pattern.compile("Utils\\.msg(?:List)?\\(\"([^\"]+)\"\\)");
    private static final Pattern SEND_MSG_KEY = Pattern.compile("sendMsg\\(\\s*\\w+\\s*,\\s*\"([^\"]+)\"\\s*\\)");
    private static final Pattern GUI_KEY = Pattern.compile("\"(gui-[a-z0-9-]+)\"");
    private static final Pattern PAPI_KEY = Pattern.compile("\"(papi-[a-z0-9-]+)\"");

    // Synthesized at runtime from Feature names in EventManager and /sds start.
    private static final Set<String> DYNAMIC_EVENT_KEYS = Set.of("blood-moon", "thunderstorm", "meteor-rain");

    @Test
    void everyReferencedMessageKeyExistsInMessagesYml() throws IOException {
        YamlConfiguration messages = loadMessages();
        Path sourceRoot = Path.of("src", "main", "java");
        Assumptions.assumeTrue(Files.isDirectory(sourceRoot),
                "Source tree not found (test expects to run from the project root)");

        Set<String> referenced = collectReferencedKeys(sourceRoot);
        referenced.addAll(DYNAMIC_EVENT_KEYS);
        assertFalse(referenced.isEmpty(), "No message keys were collected from the source tree");

        List<String> missing = new ArrayList<>();
        for (String key : referenced) {
            if (!messages.contains(key)) {
                missing.add(key);
            }
        }
        assertTrue(missing.isEmpty(), "Message keys referenced in code but missing from language/messages.yml: " + missing);
    }

    private YamlConfiguration loadMessages() throws IOException {
        try (InputStream stream = getClass().getResourceAsStream("/language/messages.yml")) {
            assertNotNull(stream, "language/messages.yml not found on the test classpath");
            try (Reader reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
                return YamlConfiguration.loadConfiguration(reader);
            }
        }
    }

    private Set<String> collectReferencedKeys(Path sourceRoot) throws IOException {
        Set<String> keys = new TreeSet<>();
        try (Stream<Path> files = Files.walk(sourceRoot)) {
            files.filter(path -> path.toString().endsWith(".java")).forEach(path -> {
                try {
                    String source = Files.readString(path, StandardCharsets.UTF_8);
                    Matcher matcher = MSG_KEY.matcher(source);
                    while (matcher.find()) {
                        keys.add(matcher.group(1));
                    }
                    matcher = SEND_MSG_KEY.matcher(source);
                    while (matcher.find()) {
                        keys.add(matcher.group(1));
                    }
                    matcher = GUI_KEY.matcher(source);
                    while (matcher.find()) {
                        keys.add(matcher.group(1));
                    }
                    matcher = PAPI_KEY.matcher(source);
                    while (matcher.find()) {
                        keys.add(matcher.group(1));
                    }
                } catch (IOException e) {
                    throw new RuntimeException("Unable to read " + path, e);
                }
            });
        }
        return keys;
    }
}
