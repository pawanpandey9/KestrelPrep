package com.kestrelprep.kestrelprep_backend.service;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import org.springframework.stereotype.Service;

import com.kestrelprep.kestrelprep_backend.dto.CodeRunResponse;

@Service
public class CodeCompilerService {

    private static final int MAX_OUTPUT_BYTES = 64 * 1024;
    private static final long COMPILE_TIMEOUT_SECONDS = 12;
    private static final long RUN_TIMEOUT_SECONDS = 5;

    private static final Pattern JAVA_PUBLIC_CLASS = Pattern.compile(
            "(?m)^\\s*public\\s+(?:final\\s+|abstract\\s+)?class\\s+([A-Za-z_][A-Za-z0-9_]*)"
    );
    private static final Pattern JAVA_ANY_CLASS = Pattern.compile(
            "(?m)^\\s*(?:final\\s+|abstract\\s+)?class\\s+([A-Za-z_][A-Za-z0-9_]*)"
    );

    public record LanguageInfo(
            String id,
            String label,
            String extension,
            boolean available,
            String version
    ) {}

    private record ToolProbe(boolean available, List<String> commandPrefix, String version) {}

    private record ExecResult(
            int exitCode,
            String stdout,
            String stderr,
            boolean timedOut,
            long elapsedMs
    ) {}

    private final Map<String, ToolProbe> probeCache = new ConcurrentHashMap<>();

    public List<LanguageInfo> getSupportedLanguages() {
        ToolProbe nodeProbe = probeNode();
        ToolProbe javaProbe = probeJava();
        ToolProbe pythonProbe = probePython();
        ToolProbe cppProbe = probeCommand("cpp", List.of("g++", "--version"));
        ToolProbe cProbe = probeCommand("c", List.of("gcc", "--version"));

        return List.of(
                new LanguageInfo("javascript", "JavaScript (Node.js)", "js", nodeProbe.available(), nodeProbe.version()),
                new LanguageInfo("typescript", "TypeScript", "ts", nodeProbe.available(), nodeProbe.version()),
                new LanguageInfo("java", "Java", "java", javaProbe.available(), javaProbe.version()),
                new LanguageInfo("python", "Python", "py", pythonProbe.available(), pythonProbe.version()),
                new LanguageInfo("cpp", "C++ (g++)", "cpp", cppProbe.available(), cppProbe.version()),
                new LanguageInfo("c", "C (gcc)", "c", cProbe.available(), cProbe.version())
        );
    }

    public CodeRunResponse runCode(String rawLanguage, String code, String stdin) {
        String language = normalizeLanguage(rawLanguage);
        if (code == null || code.isBlank()) {
            throw new IllegalArgumentException("Code cannot be empty.");
        }

        Path workDir = null;
        try {
            workDir = Files.createTempDirectory("kestrelprep-compile-");
            return switch (language) {
                case "javascript" -> runInterpreted(language, probeNode(), workDir, "solution.js", List.of("solution.js"), code, stdin, Map.of());
                case "typescript" -> runTypeScript(workDir, code, stdin);
                case "python" -> runInterpreted(
                        language,
                        probePython(),
                        workDir,
                        "solution.py",
                        List.of("-I", "solution.py"),
                        code,
                        stdin,
                        Map.of("PYTHONIOENCODING", "utf-8")
                );
                case "java" -> runJava(workDir, code, stdin);
                case "cpp" -> runCompiledNative(
                        language,
                        probeCommand("cpp", List.of("g++", "--version")),
                        workDir,
                        "solution.cpp",
                        List.of("g++", "-std=c++17", "-O2", "solution.cpp", "-o"),
                        code,
                        stdin
                );
                case "c" -> runCompiledNative(
                        language,
                        probeCommand("c", List.of("gcc", "--version")),
                        workDir,
                        "solution.c",
                        List.of("gcc", "-O2", "solution.c", "-o"),
                        code,
                        stdin
                );
                default -> throw new IllegalArgumentException("Unsupported language: " + rawLanguage);
            };
        } catch (IllegalArgumentException e) {
            throw e;
        } catch (Exception e) {
            return new CodeRunResponse(
                    false,
                    language,
                    "",
                    "Execution failed: " + e.getMessage(),
                    "",
                    -1,
                    0,
                    false,
                    true
            );
        } finally {
            deleteDirectoryQuietly(workDir);
        }
    }

    private CodeRunResponse runTypeScript(Path workDir, String code, String stdin) throws IOException {
        ToolProbe node = probeNode();
        if (!node.available()) {
            return unavailableRuntimeResponse("typescript", "Node.js runtime is not installed on the server.");
        }
        Path sourceFile = workDir.resolve("solution.ts");
        Files.writeString(sourceFile, code, StandardCharsets.UTF_8);

        List<String> cmd = new ArrayList<>(node.commandPrefix());
        if (isNodeMajorBelow(node.version(), 23)) {
            cmd.add("--experimental-strip-types");
        }
        cmd.add(sourceFile.getFileName().toString());

        ExecResult result = executeProcess(cmd, workDir, stdin, RUN_TIMEOUT_SECONDS, Map.of());
        return toRunResponse("typescript", result, "");
    }

    private CodeRunResponse runInterpreted(
            String language,
            ToolProbe probe,
            Path workDir,
            String fileName,
            List<String> args,
            String code,
            String stdin,
            Map<String, String> env
    ) throws IOException {
        if (!probe.available()) {
            return unavailableRuntimeResponse(language, capitalize(language) + " runtime is not installed on the server.");
        }
        Files.writeString(workDir.resolve(fileName), code, StandardCharsets.UTF_8);

        List<String> cmd = new ArrayList<>(probe.commandPrefix());
        cmd.addAll(args);

        ExecResult result = executeProcess(cmd, workDir, stdin, RUN_TIMEOUT_SECONDS, env);
        return toRunResponse(language, result, "");
    }

    private CodeRunResponse runJava(Path workDir, String code, String stdin) throws IOException {
        ToolProbe javaProbe = probeJava();
        if (!javaProbe.available()) {
            return unavailableRuntimeResponse("java", "Java JDK (javac/java) is not installed on the server.");
        }

        String className = detectJavaClassName(code);
        String fileName = className + ".java";
        Files.writeString(workDir.resolve(fileName), code, StandardCharsets.UTF_8);

        ExecResult compileResult = executeProcess(
                List.of("javac", "-encoding", "UTF-8", fileName),
                workDir,
                null,
                COMPILE_TIMEOUT_SECONDS,
                Map.of()
        );

        String compileOutput = combineOutput(compileResult.stdout(), compileResult.stderr());
        if (compileResult.timedOut() || compileResult.exitCode() != 0) {
            return new CodeRunResponse(
                    false,
                    "java",
                    "",
                    compileResult.timedOut() ? "Compilation timed out." : "",
                    compileOutput,
                    compileResult.exitCode(),
                    compileResult.elapsedMs(),
                    compileResult.timedOut(),
                    true
            );
        }

        ExecResult runResult = executeProcess(
                List.of("java", "-Xmx256m", "-Dfile.encoding=UTF-8", "-cp", workDir.toAbsolutePath().toString(), className),
                workDir,
                stdin,
                RUN_TIMEOUT_SECONDS,
                Map.of()
        );

        return toRunResponse("java", runResult, compileOutput);
    }

    private CodeRunResponse runCompiledNative(
            String language,
            ToolProbe probe,
            Path workDir,
            String sourceName,
            List<String> compileBaseCmd,
            String code,
            String stdin
    ) throws IOException {
        if (!probe.available()) {
            return unavailableRuntimeResponse(language, language.toUpperCase(Locale.ROOT) + " compiler is not installed on the server.");
        }

        Files.writeString(workDir.resolve(sourceName), code, StandardCharsets.UTF_8);
        String binaryName = isWindows() ? "solution.exe" : "solution";

        List<String> compileCmd = new ArrayList<>(compileBaseCmd);
        compileCmd.add(binaryName);

        ExecResult compileResult = executeProcess(compileCmd, workDir, null, COMPILE_TIMEOUT_SECONDS, Map.of());
        String compileOutput = combineOutput(compileResult.stdout(), compileResult.stderr());

        if (compileResult.timedOut() || compileResult.exitCode() != 0) {
            return new CodeRunResponse(
                    false,
                    language,
                    "",
                    compileResult.timedOut() ? "Compilation timed out." : "",
                    compileOutput,
                    compileResult.exitCode(),
                    compileResult.elapsedMs(),
                    compileResult.timedOut(),
                    true
            );
        }

        Path binaryPath = workDir.resolve(binaryName).toAbsolutePath();
        ExecResult runResult = executeProcess(
                List.of(binaryPath.toString()),
                workDir,
                stdin,
                RUN_TIMEOUT_SECONDS,
                Map.of()
        );
        return toRunResponse(language, runResult, compileOutput);
    }

    private CodeRunResponse toRunResponse(String language, ExecResult result, String compileOutput) {
        String stderr = result.stderr();
        if (result.timedOut()) {
            stderr = (stderr.isBlank() ? "" : stderr + "\n")
                    + "Execution timed out after " + RUN_TIMEOUT_SECONDS + " seconds.";
        }
        boolean success = !result.timedOut() && result.exitCode() == 0;
        return new CodeRunResponse(
                success,
                language,
                result.stdout(),
                stderr,
                compileOutput,
                result.exitCode(),
                result.elapsedMs(),
                result.timedOut(),
                true
        );
    }

    private CodeRunResponse unavailableRuntimeResponse(String language, String message) {
        return new CodeRunResponse(
                false,
                language,
                "",
                message,
                "",
                -1,
                0,
                false,
                false
        );
    }

    private ExecResult executeProcess(
            List<String> command,
            Path workDir,
            String stdin,
            long timeoutSeconds,
            Map<String, String> extraEnv
    ) throws IOException {
        ProcessBuilder pb = new ProcessBuilder(command);
        pb.directory(workDir.toFile());
        if (extraEnv != null && !extraEnv.isEmpty()) {
            pb.environment().putAll(extraEnv);
        }

        long startNanos = System.nanoTime();
        Process process = pb.start();

        CompletableFuture<String> stdoutFuture = CompletableFuture.supplyAsync(() -> readStreamLimited(process.getInputStream()));
        CompletableFuture<String> stderrFuture = CompletableFuture.supplyAsync(() -> readStreamLimited(process.getErrorStream()));

        try (OutputStream os = process.getOutputStream()) {
            if (stdin != null && !stdin.isEmpty()) {
                os.write(stdin.getBytes(StandardCharsets.UTF_8));
                os.flush();
            }
        } catch (IOException ignored) {
            // Process may exit before reading stdin
        }

        boolean finished;
        try {
            finished = process.waitFor(timeoutSeconds, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            finished = false;
        }

        if (!finished) {
            destroyProcessTree(process);
        }

        long elapsedMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startNanos);
        String stdout = stdoutFuture.join();
        String stderr = stderrFuture.join();
        int exitCode = finished ? process.exitValue() : -1;

        return new ExecResult(exitCode, stdout, stderr, !finished, elapsedMs);
    }

    private void destroyProcessTree(Process process) {
        try {
            process.descendants().forEach(ProcessHandle::destroyForcibly);
        } catch (Exception ignored) {
        }
        process.destroyForcibly();
        try {
            process.waitFor(1, TimeUnit.SECONDS);
        } catch (InterruptedException ignored) {
            Thread.currentThread().interrupt();
        }
    }

    private String readStreamLimited(InputStream is) {
        try (is) {
            ByteArrayOutputStream buffer = new ByteArrayOutputStream();
            byte[] chunk = new byte[4096];
            int total = 0;
            boolean truncated = false;
            int read;
            while ((read = is.read(chunk)) != -1) {
                int allowed = Math.min(read, MAX_OUTPUT_BYTES - total);
                if (allowed > 0) {
                    buffer.write(chunk, 0, allowed);
                    total += allowed;
                }
                if (total >= MAX_OUTPUT_BYTES && read > allowed) {
                    truncated = true;
                }
            }
            String text = buffer.toString(StandardCharsets.UTF_8);
            return truncated ? text + "\n... [Output truncated at 64 KB]" : text;
        } catch (IOException e) {
            return "";
        }
    }

    private ToolProbe probeNode() {
        return probeCommand("node", List.of("node", "--version"));
    }

    private ToolProbe probeJava() {
        return probeCache.computeIfAbsent("java", key -> {
            ToolProbe javac = runProbe(List.of("javac", "-version"));
            ToolProbe java = runProbe(List.of("java", "-version"));
            if (javac.available() && java.available()) {
                return new ToolProbe(true, List.of("java"), javac.version());
            }
            return new ToolProbe(false, List.of(), "");
        });
    }

    private ToolProbe probePython() {
        return probeCache.computeIfAbsent("python", key -> {
            for (List<String> candidate : List.of(
                    List.of("python3"),
                    List.of("python"),
                    List.of("py", "-3")
            )) {
                List<String> versionCmd = new ArrayList<>(candidate);
                versionCmd.add("--version");
                ToolProbe probe = runProbe(versionCmd);
                if (probe.available() && probe.version().toLowerCase(Locale.ROOT).contains("python")) {
                    return new ToolProbe(true, candidate, probe.version());
                }
            }
            return new ToolProbe(false, List.of(), "");
        });
    }

    private ToolProbe probeCommand(String cacheKey, List<String> versionCommand) {
        return probeCache.computeIfAbsent(cacheKey, k -> runProbe(versionCommand));
    }

    private ToolProbe runProbe(List<String> versionCommand) {
        Path tempDir = null;
        try {
            tempDir = Files.createTempDirectory("kestrelprep-probe-");
            ExecResult result = executeProcess(versionCommand, tempDir, null, 3, Map.of());
            if (!result.timedOut() && result.exitCode() == 0) {
                String combined = combineOutput(result.stdout(), result.stderr()).trim();
                String firstLine = combined.lines().findFirst().orElse("").trim();
                if (!firstLine.isBlank()) {
                    List<String> prefix = versionCommand.subList(0, versionCommand.size() - 1);
                    return new ToolProbe(true, List.copyOf(prefix), firstLine);
                }
            }
        } catch (Exception ignored) {
        } finally {
            deleteDirectoryQuietly(tempDir);
        }
        return new ToolProbe(false, List.of(), "");
    }

    String detectJavaClassName(String code) {
        Matcher publicMatcher = JAVA_PUBLIC_CLASS.matcher(code);
        if (publicMatcher.find()) {
            return publicMatcher.group(1);
        }
        Matcher anyMatcher = JAVA_ANY_CLASS.matcher(code);
        if (anyMatcher.find()) {
            return anyMatcher.group(1);
        }
        return "Main";
    }

    String normalizeLanguage(String rawLanguage) {
        if (rawLanguage == null || rawLanguage.isBlank()) {
            return "javascript";
        }
        return switch (rawLanguage.trim().toLowerCase(Locale.ROOT)) {
            case "js", "javascript", "node" -> "javascript";
            case "ts", "typescript" -> "typescript";
            case "py", "python", "python3" -> "python";
            case "java" -> "java";
            case "cpp", "c++", "cc", "cxx" -> "cpp";
            case "c" -> "c";
            default -> rawLanguage.trim().toLowerCase(Locale.ROOT);
        };
    }

    private boolean isNodeMajorBelow(String version, int targetMajor) {
        if (version == null || version.isBlank()) {
            return false;
        }
        String cleaned = version.trim().startsWith("v") ? version.trim().substring(1) : version.trim();
        String[] parts = cleaned.split("\\.");
        try {
            return Integer.parseInt(parts[0]) < targetMajor;
        } catch (NumberFormatException e) {
            return false;
        }
    }

    private String combineOutput(String stdout, String stderr) {
        if (stdout == null || stdout.isBlank()) {
            return stderr == null ? "" : stderr;
        }
        if (stderr == null || stderr.isBlank()) {
            return stdout;
        }
        return stdout + "\n" + stderr;
    }

    private String capitalize(String value) {
        if (value == null || value.isEmpty()) {
            return "";
        }
        return Character.toUpperCase(value.charAt(0)) + value.substring(1);
    }

    private boolean isWindows() {
        return System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win");
    }

    private void deleteDirectoryQuietly(Path dir) {
        if (dir == null || !Files.exists(dir)) {
            return;
        }
        try (Stream<Path> walk = Files.walk(dir)) {
            walk.sorted(Comparator.reverseOrder()).forEach(path -> {
                try {
                    Files.deleteIfExists(path);
                } catch (IOException ignored) {
                }
            });
        } catch (IOException ignored) {
        }
    }
}
