package com.givemeameal.architecture;

import com.givemeameal.GiveMeAMealApplication;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.spi.ToolProvider;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class ModuleBoundariesTest {
    private static final String ROOT = "com.givemeameal.";
    private static final Pattern CLASS_DEPENDENCY =
            Pattern.compile("^\\s+(com\\.givemeameal\\.\\S+)\\s+->\\s+(\\S+)\\s+.*$");
    private static final Map<String, Set<String>> APPLICATION_DEPENDENCIES = Map.of(
            "identity", Set.of("identity"),
            "ingredients", Set.of("ingredients"),
            "pantry", Set.of("identity", "ingredients", "pantry"),
            "proposals", Set.of("identity", "ingredients", "pantry", "proposals"),
            "recipes", Set.of("identity", "pantry", "recipes")
    );

    @Test
    void compiledDomainAndApplicationClassesRespectDependencyDirection() throws Exception {
        var classes = Path.of(GiveMeAMealApplication.class.getProtectionDomain().getCodeSource().getLocation().toURI());
        var output = new StringWriter();
        var errors = new StringWriter();
        var jdeps = ToolProvider.findFirst("jdeps").orElseThrow();
        int result = jdeps.run(new PrintWriter(output), new PrintWriter(errors), "-verbose:class", "-filter:none",
                "--ignore-missing-deps", classes.toString());
        assertThat(result).as(errors.toString()).isZero();

        var violations = new ArrayList<String>();
        int checked = 0;
        for (String line : output.toString().lines().toList()) {
            var edge = CLASS_DEPENDENCY.matcher(line);
            if (!edge.matches()) {
                continue;
            }
            String from = edge.group(1);
            String to = edge.group(2);
            String[] source = from.substring(ROOT.length()).split("\\.");
            if (source.length < 3 || source[source.length - 1].contains("Test")) {
                continue;
            }
            String module = source[0];
            String layer = source[1];
            if (layer.equals("domain")) {
                checked++;
                if (!to.startsWith("java.") && !to.startsWith(ROOT + module + ".domain.")) {
                    violations.add(from + " -> " + to);
                }
            } else if (layer.equals("application") && to.startsWith(ROOT)) {
                checked++;
                String[] target = to.substring(ROOT.length()).split("\\.");
                if (target.length < 3 || !Set.of("application", "domain").contains(target[1])
                        || !APPLICATION_DEPENDENCIES.getOrDefault(module, Set.of()).contains(target[0])) {
                    violations.add(from + " -> " + to);
                }
            }
        }
        assertThat(checked).isPositive();
        assertThat(violations).isEmpty();
    }
}
