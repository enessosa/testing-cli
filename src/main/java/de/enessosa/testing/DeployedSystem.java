package de.enessosa.testing;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** A test system that currently has containers, read from the labels set by {@link TestSystem}. */
public record DeployedSystem(String repo, String branch, String commit, String port, int running, int containers) {

    public static List<DeployedSystem> list() {
        return parse(Shell.output("docker", "ps", "-a", "--filter", "label=testing.repo", "--format",
            "{{.Label \"testing.repo\"}}\t{{.Label \"testing.branch\"}}\t{{.Label \"testing.commit\"}}\t"
                + "{{.Label \"testing.port\"}}\t{{.State}}"));
    }

    /** One line per container, combined into one entry per repository. */
    static List<DeployedSystem> parse(String output) {
        Map<String, DeployedSystem> systems = new TreeMap<>();
        output.lines().filter(line -> !line.isBlank()).map(line -> line.split("\t", -1)).forEach(c ->
            systems.merge(c[0], new DeployedSystem(c[0], c[1], c[2], c[3], c[4].equals("running") ? 1 : 0, 1),
                (a, b) -> new DeployedSystem(a.repo, a.branch, a.commit, a.port, a.running + b.running,
                    a.containers + b.containers)));
        return new ArrayList<>(systems.values());
    }
}
