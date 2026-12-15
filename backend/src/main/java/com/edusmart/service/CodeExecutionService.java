package com.edusmart.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

/**
 * Compiles and runs classroom code inside short-lived, network-disabled Docker containers
 * with interactive stdin/stdout streaming over WebSocket.
 */
@Service
public class CodeExecutionService {

    private static final Logger log = LoggerFactory.getLogger(CodeExecutionService.class);

    private final Map<String, Process> activeProcesses = new ConcurrentHashMap<>();
    private final Map<String, OutputStream> activeOutputStreams = new ConcurrentHashMap<>();
    private final Map<String, Path> activeWorkspaces = new ConcurrentHashMap<>();

    private record LangConfig(String image, String script) {}

    private LangConfig getLangConfig(String fileName) {
        String ext = getExtension(fileName);
        String baseName = ext.isEmpty() ? fileName : fileName.substring(0, fileName.length() - ext.length() - 1);

        return switch (ext) {
            case "java" -> new LangConfig(
                    "eclipse-temurin:21-jdk",
                    "javac -d /tmp \"" + fileName + "\" 2> /tmp/compile_errors.txt; if [ $? -ne 0 ]; then cat /tmp/compile_errors.txt 1>&2; exit 66; fi; java -cp /tmp \"" + baseName + "\""
            );
            case "py" -> new LangConfig("python:3.11-slim", "python -u \"" + fileName + "\"");
            case "js" -> new LangConfig(
                    "node:20-slim",
                    "printf 'const rl=require(\"readline\");const o=rl.Interface.prototype.close;rl.Interface.prototype.close=function(){o.call(this);this.input&&this.input.unref&&this.input.unref();};\\n' > /tmp/_rl.cjs && node -r /tmp/_rl.cjs \"" + fileName + "\""
            );
            case "c" -> new LangConfig(
                    "gcc:13",
                    "gcc \"" + fileName + "\" -lm -o /tmp/out 2> /tmp/compile_errors.txt; if [ $? -ne 0 ]; then cat /tmp/compile_errors.txt 1>&2; exit 66; fi; stdbuf -o0 /tmp/out"
            );
            case "cpp" -> new LangConfig(
                    "gcc:13",
                    "g++ \"" + fileName + "\" -o /tmp/out 2> /tmp/compile_errors.txt; if [ $? -ne 0 ]; then cat /tmp/compile_errors.txt 1>&2; exit 66; fi; stdbuf -o0 /tmp/out"
            );
            case "php" -> new LangConfig(
                    "php:8.2-cli",
                    "stdbuf -o0 php -d output_buffering=0 -d implicit_flush=1 \"" + fileName + "\""
            );
            default -> new LangConfig("eclipse-temurin:21-jdk", "echo 'Unsupported language'");
        };
    }

    private String getExtension(String fileName) {
        int i = fileName.lastIndexOf('.');
        return i > 0 ? fileName.substring(i + 1).toLowerCase() : "";
    }

    private boolean isSafeFileName(String fileName) {
        return fileName != null
                && !fileName.isBlank()
                && !fileName.contains("/")
                && !fileName.contains("\\")
                && !fileName.contains("..")
                && fileName.matches("[a-zA-Z0-9._-]+");
    }

    public void startInteractiveRun(String sessionId, String fileName, String sourceCode,
                                    Consumer<String> onOutput, Consumer<Integer> onComplete) {
        stopRun(sessionId);

        if (!isSafeFileName(fileName)) {
            onOutput.accept("Invalid file name: " + fileName + "\r\n");
            onComplete.accept(-1);
            return;
        }

        Path workspace = null;
        try {
            workspace = Files.createTempDirectory("edusmart-run-" + UUID.randomUUID());
            activeWorkspaces.put(sessionId, workspace);

            Path sourceFile = workspace.resolve(fileName);
            Files.writeString(sourceFile, sourceCode, StandardCharsets.UTF_8);

            LangConfig langConfig = getLangConfig(fileName);
            List<String> command = List.of(
                    "docker", "run", "-i", "--rm",
                    "--network=none",
                    "--memory=256m",
                    "--cpus=0.5",
                    "--pids-limit=64",
                    "-v", workspace.toAbsolutePath() + ":/workspace",
                    "-w", "/workspace",
                    langConfig.image(),
                    "bash", "-c", langConfig.script()
            );

            Process process = new ProcessBuilder(command).redirectErrorStream(true).start();
            activeProcesses.put(sessionId, process);
            activeOutputStreams.put(sessionId, process.getOutputStream());

            Path finalWorkspace = workspace;
            Thread readerThread = new Thread(() -> {
                try (InputStream is = process.getInputStream()) {
                    byte[] buffer = new byte[1024];
                    int len;
                    while ((len = is.read(buffer)) != -1) {
                        onOutput.accept(new String(buffer, 0, len, StandardCharsets.UTF_8));
                    }
                } catch (IOException e) {
                    log.warn("Error reading process output: {}", e.getMessage());
                } finally {
                    try {
                        boolean finished = process.waitFor(300, TimeUnit.SECONDS);
                        if (!finished) {
                            process.destroyForcibly();
                        }
                        onComplete.accept(process.exitValue());
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                        onComplete.accept(-1);
                    }
                    cleanup(sessionId, finalWorkspace);
                }
            });
            readerThread.setDaemon(true);
            readerThread.start();
        } catch (Exception ex) {
            log.error("Execution setup failed", ex);
            onOutput.accept("Error: " + ex.getMessage() + "\r\n");
            onComplete.accept(-1);
            if (workspace != null) {
                cleanupWorkspace(workspace);
            }
        }
    }

    public void sendInput(String sessionId, String input) {
        OutputStream os = activeOutputStreams.get(sessionId);
        if (os != null) {
            try {
                os.write(input.getBytes(StandardCharsets.UTF_8));
                os.flush();
            } catch (IOException e) {
                log.warn("Failed to write to process input for session {}: {}", sessionId, e.getMessage());
            }
        }
    }

    public void stopRun(String sessionId) {
        Process p = activeProcesses.remove(sessionId);
        if (p != null) {
            p.destroyForcibly();
        }
        OutputStream os = activeOutputStreams.remove(sessionId);
        if (os != null) {
            try {
                os.close();
            } catch (IOException ignored) {
            }
        }
        Path ws = activeWorkspaces.remove(sessionId);
        if (ws != null) {
            cleanupWorkspace(ws);
        }
    }

    private void cleanup(String sessionId, Path workspace) {
        activeProcesses.remove(sessionId);
        activeOutputStreams.remove(sessionId);
        activeWorkspaces.remove(sessionId);
        cleanupWorkspace(workspace);
    }

    private void cleanupWorkspace(Path workspace) {
        if (workspace == null) {
            return;
        }
        try (var paths = Files.walk(workspace)) {
            paths.sorted((a, b) -> b.compareTo(a))
                    .forEach(path -> {
                        try {
                            Files.deleteIfExists(path);
                        } catch (IOException ignored) {
                        }
                    });
        } catch (IOException ex) {
            log.warn("Failed to clean up execution workspace {}: {}", workspace, ex.getMessage());
        }
    }
}
