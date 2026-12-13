package com.mediai.senior;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;

/** Las dependencias apuntan hacia el dominio y AWS solo aparece en infrastructure. */
class HexagonalArchitectureTest {

    private static final Path ROOT = Path.of("src/main/java/com/mediai/senior");
    private static final List<String> EXTERNAL = List.of("software.amazon", "com.amazonaws", "com.anthropic");

    @Test
    void domainDependsOnNothingElse() throws IOException {
        assertNoneContain("domain", Stream.concat(EXTERNAL.stream(),
                Stream.of("com.mediai.senior.application", "com.mediai.senior.infrastructure")).toList());
    }

    @Test
    void applicationDependsOnlyOnDomain() throws IOException {
        assertNoneContain("application",
                Stream.concat(EXTERNAL.stream(), Stream.of("com.mediai.senior.infrastructure")).toList());
    }

    private static void assertNoneContain(String layer, List<String> forbidden) throws IOException {
        List<Path> sources;
        try (Stream<Path> files = Files.walk(ROOT.resolve(layer))) {
            sources = files.filter(file -> file.toString().endsWith(".java")).toList();
        }
        assertFalse(sources.isEmpty(), "No se encontraron clases en " + layer);

        for (Path source : sources) {
            String code = Files.readString(source);
            assertEquals(List.of(), forbidden.stream().filter(code::contains).toList(), source.toString());
        }
    }
}
