package com.kestrelprep.kestrelprep_backend.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.kestrelprep.kestrelprep_backend.dto.CodeRunResponse;
import com.kestrelprep.kestrelprep_backend.service.CodeCompilerService.LanguageInfo;

class CodeCompilerServiceTest {

    private final CodeCompilerService service = new CodeCompilerService();

    @Test
    @DisplayName("getSupportedLanguages returns expected language catalog")
    void testGetSupportedLanguages() {
        List<LanguageInfo> languages = service.getSupportedLanguages();
        assertTrue(languages.stream().anyMatch(l -> "javascript".equals(l.id())));
        assertTrue(languages.stream().anyMatch(l -> "typescript".equals(l.id())));
        assertTrue(languages.stream().anyMatch(l -> "java".equals(l.id())));
        assertTrue(languages.stream().anyMatch(l -> "python".equals(l.id())));
        assertTrue(languages.stream().anyMatch(l -> "cpp".equals(l.id())));
        assertTrue(languages.stream().anyMatch(l -> "c".equals(l.id())));
    }

    @Test
    @DisplayName("runCode compiles and executes Java with custom public class and stdin")
    void testJavaCompileAndRunWithStdin() {
        String code = """
                import java.util.Scanner;
                public class TwoSumTest {
                    public static void main(String[] args) {
                        Scanner sc = new Scanner(System.in);
                        int a = sc.nextInt();
                        int b = sc.nextInt();
                        System.out.println(a + b);
                    }
                }
                """;

        CodeRunResponse res = service.runCode("java", code, "15 27\n");
        assertTrue(res.isRuntimeAvailable());
        assertTrue(res.isSuccess(), "Expected Java run to succeed, stderr=" + res.getStderr() + ", compile=" + res.getCompileOutput());
        assertEquals("42", res.getStdout().trim());
        assertEquals(0, res.getExitCode());
    }

    @Test
    @DisplayName("runCode returns compilation error details for invalid Java syntax")
    void testJavaCompileError() {
        String badCode = """
                public class BrokenMain {
                    public static void main(String[] args) {
                        System.out.println("missing semicolon")
                    }
                }
                """;

        CodeRunResponse res = service.runCode("java", badCode, "");
        assertTrue(res.isRuntimeAvailable());
        assertFalse(res.isSuccess());
        assertFalse(res.getCompileOutput().isBlank());
    }

    @Test
    @DisplayName("runCode executes JavaScript and TypeScript when Node is installed")
    void testJavaScriptAndTypeScriptExecution() {
        boolean nodeAvailable = service.getSupportedLanguages().stream()
                .filter(l -> "javascript".equals(l.id()))
                .findFirst()
                .map(LanguageInfo::available)
                .orElse(false);

        if (!nodeAvailable) {
            return;
        }

        CodeRunResponse jsRes = service.runCode("javascript", "console.log(2 + 3);", "");
        assertTrue(jsRes.isSuccess(), "JS failed: " + jsRes.getStderr());
        assertEquals("5", jsRes.getStdout().trim());

        CodeRunResponse tsRes = service.runCode("typescript", "const sum = (a: number, b: number): number => a + b;\nconsole.log(sum(4, 6));", "");
        assertTrue(tsRes.isSuccess(), "TS failed: " + tsRes.getStderr());
        assertEquals("10", tsRes.getStdout().trim());
    }

    @Test
    @DisplayName("runCode throws IllegalArgumentException for unsupported language or blank code")
    void testUnsupportedLanguageAndBlankCode() {
        assertThrows(IllegalArgumentException.class, () -> service.runCode("ruby", "puts 1", ""));
        assertThrows(IllegalArgumentException.class, () -> service.runCode("java", "   ", ""));
    }
}
