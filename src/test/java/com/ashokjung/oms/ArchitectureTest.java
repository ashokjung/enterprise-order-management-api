package com.ashokjung.oms;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/** Fails the build when a dependency rule is broken. Reads the import lines, so it needs no extra library. */
class ArchitectureTest {

    private static final Path ROOT = Path.of("src/main/java/com/ashokjung/oms");
    private static final String BASE = "com.ashokjung.oms.";
    private static final Set<String> MODULES = Set.of("customer", "product", "pricing", "cart", "order", "inventory", "payment",
            "fulfilment", "shipment", "returns");

    private record Dependency(String from, String to) {
        String module() {
            return from.split("\\.")[0];
        }

        String layer() {
            String[] parts = from.split("\\.");
            return parts.length > 1 ? parts[1] : "";
        }

        boolean internal() {
            return to.startsWith(BASE);
        }

        String targetModule() {
            return to.substring(BASE.length()).split("\\.")[0];
        }

        String targetLayer() {
            return to.substring(BASE.length()).split("\\.")[1];
        }
    }

    private static List<Dependency> dependencies() throws IOException {
        try (Stream<Path> files = Files.walk(ROOT)) {
            List<Dependency> all = new ArrayList<>();
            for (Path file : files.filter(f -> f.toString().endsWith(".java")).toList()) {
                String from = ROOT.relativize(file).toString().replace(java.io.File.separatorChar, '.');
                Files.readAllLines(file).stream().filter(line -> line.startsWith("import "))
                        .forEach(line -> all.add(new Dependency(from, line.replaceAll("^import (static )?|;$", ""))));
            }
            return all;
        }
    }

    private static void assertNone(Predicate<Dependency> violation) throws IOException {
        assertThat(dependencies().stream().filter(violation).toList()).isEmpty();
    }

    @Test
    void domainApplicationAndApiUseOnlyTheJdk() throws IOException {
        assertThat(dependencies()).isNotEmpty();
        assertNone(d -> (MODULES.contains(d.module()) && !d.layer().equals("adapter") || d.module().equals("shared"))
                && !d.internal() && !d.to().startsWith("java."));
    }

    @Test
    void modulesReachEachOtherOnlyThroughTheirApi() throws IOException {
        assertNone(d -> MODULES.contains(d.module()) && d.internal() && MODULES.contains(d.targetModule())
                && !d.targetModule().equals(d.module()) && !d.targetLayer().equals("api"));
    }

    @Test
    void dependenciesPointInwards() throws IOException {
        assertNone(d -> d.layer().equals("domain") && d.internal() && Set.of("application", "adapter").contains(d.targetLayer()));
        assertNone(d -> d.layer().equals("application") && d.internal() && d.targetLayer().equals("adapter"));
        assertNone(d -> d.module().equals("shared") && d.internal() && !d.targetModule().equals("shared"));
        assertNone(d -> MODULES.contains(d.module()) && !d.layer().equals("adapter") && d.internal() && d.targetModule().equals("platform"));
    }
}
