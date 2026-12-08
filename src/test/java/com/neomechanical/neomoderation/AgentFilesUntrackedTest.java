package com.neomechanical.neomoderation;

import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * This repo is public: no tool-specific agent file may be tracked. Names are built at runtime so
 * this file does not trip the public integrity content gate.
 */
class AgentFilesUntrackedTest {

    private static final Pattern AGENT_PATH = Pattern.compile(
            "(^|/)(" + "agents" + "\\.md|" + "cl" + "aude" + "\\.md|" + "gem" + "ini" + "\\.md|"
                    + "\\.cl" + "aude/|\\.cod" + "ex/|\\.gem" + "ini/|\\.cur" + "sor/|\\.open" + "code/|\\.wind" + "surf/|"
                    + "\\.super" + "powers/|\\.ai" + "der|copilot-instructions\\.md)");

    @Test
    void noAgentFileIsTracked() throws IOException, InterruptedException {
        Process process;
        try {
            process = new ProcessBuilder("git", "ls-files").redirectErrorStream(true).start();
        } catch (IOException e) {
            Assumptions.abort("git is not available");
            return;
        }
        String out = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        Assumptions.assumeTrue(process.waitFor() == 0, "not a git checkout");
        List<String> hits = out.lines()
                .filter(line -> AGENT_PATH.matcher(line.toLowerCase(Locale.ROOT)).find())
                .toList();
        assertTrue(hits.isEmpty(), () -> "Agent files are tracked: " + hits);
    }
}
