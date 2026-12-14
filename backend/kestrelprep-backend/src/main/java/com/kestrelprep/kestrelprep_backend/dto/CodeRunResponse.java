package com.kestrelprep.kestrelprep_backend.dto;

public class CodeRunResponse {

    private boolean success;
    private String language;
    private String stdout;
    private String stderr;
    private String compileOutput;
    private int exitCode;
    private long executionTimeMs;
    private boolean timedOut;
    private boolean runtimeAvailable;

    public CodeRunResponse() {
    }

    public CodeRunResponse(
            boolean success,
            String language,
            String stdout,
            String stderr,
            String compileOutput,
            int exitCode,
            long executionTimeMs,
            boolean timedOut,
            boolean runtimeAvailable
    ) {
        this.success = success;
        this.language = language;
        this.stdout = stdout;
        this.stderr = stderr;
        this.compileOutput = compileOutput;
        this.exitCode = exitCode;
        this.executionTimeMs = executionTimeMs;
        this.timedOut = timedOut;
        this.runtimeAvailable = runtimeAvailable;
    }

    public boolean isSuccess() {
        return success;
    }

    public void setSuccess(boolean success) {
        this.success = success;
    }

    public String getLanguage() {
        return language;
    }

    public void setLanguage(String language) {
        this.language = language;
    }

    public String getStdout() {
        return stdout;
    }

    public void setStdout(String stdout) {
        this.stdout = stdout;
    }

    public String getStderr() {
        return stderr;
    }

    public void setStderr(String stderr) {
        this.stderr = stderr;
    }

    public String getCompileOutput() {
        return compileOutput;
    }

    public void setCompileOutput(String compileOutput) {
        this.compileOutput = compileOutput;
    }

    public int getExitCode() {
        return exitCode;
    }

    public void setExitCode(int exitCode) {
        this.exitCode = exitCode;
    }

    public long getExecutionTimeMs() {
        return executionTimeMs;
    }

    public void setExecutionTimeMs(long executionTimeMs) {
        this.executionTimeMs = executionTimeMs;
    }

    public boolean isTimedOut() {
        return timedOut;
    }

    public void setTimedOut(boolean timedOut) {
        this.timedOut = timedOut;
    }

    public boolean isRuntimeAvailable() {
        return runtimeAvailable;
    }

    public void setRuntimeAvailable(boolean runtimeAvailable) {
        this.runtimeAvailable = runtimeAvailable;
    }
}
