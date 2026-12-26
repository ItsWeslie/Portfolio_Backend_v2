package com.weslie.portfolio.validation;

import com.weslie.portfolio.exception.ApiException;
import com.weslie.portfolio.exception.ErrorCode;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class FileValidatorTest {

    private static final byte[] PDF = ascii("%PDF-1.7\n%%EOF");
    private final FileValidator validator = new FileValidator("10MB");

    @ParameterizedTest
    @MethodSource("supportedHeaders")
    void recognizesSupportedHeaders(String name, String mime, byte[] bytes) {
        var result = validator.validate(file(name, mime, bytes));
        assertEquals(name, result.fileName());
        assertEquals(mime, result.contentType().toString());
        assertEquals(bytes.length, result.fileSize());
    }

    // Header fixtures for signature validation, not full image or document decoding.
    private static Stream<Arguments> supportedHeaders() {
        return Stream.of(
                Arguments.of("photo.jpg", "image/jpeg", hex("ffd8ffe000104a46494600")),
                Arguments.of("photo.jpeg", "image/jpeg", hex("ffd8ffe100104578696600")),
                Arguments.of("logo.png", "image/png", hex("89504e470d0a1a0a0000000d4948445200000001")),
                Arguments.of("animation.gif", "image/gif", hex("47494638376101000100800000")),
                Arguments.of("animation.gif", "image/gif", hex("47494638396101000100800000")),
                Arguments.of("photo.webp", "image/webp", hex("524946460c000000574542505650382000000000")),
                Arguments.of("photo.webp", "image/webp", hex("524946460c000000574542505650384c00000000")),
                Arguments.of("photo.webp", "image/webp", hex("524946460c000000574542505650385800000000")),
                Arguments.of("resume.pdf", "application/pdf", PDF)
        );
    }

    @Test
    void normalizesExtensionAndSanitizesDisplayName() {
        var result = validator.validate(file("  Résumé (2026) & draft.PDF  ", "application/pdf", PDF));
        assertEquals("Résumé (2026) _ draft.pdf", result.fileName());
        assertEquals("application/pdf", result.contentType().toString());
        assertEquals("résumé_v2.pdf",
                validator.validate(file("résumé.v2.PDF", "application/pdf", PDF)).fileName());
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"application/octet-stream", "APPLICATION/PDF", "application/pdf; charset=UTF-8"})
    void usesCanonicalTypeWhenClientOmitsItOrSendsGenericType(String type) {
        var result = validator.validate(file("resume.pdf", type, PDF));
        assertEquals("application/pdf", result.contentType().toString());
    }

    @ParameterizedTest
    @ValueSource(strings = {"../resume.pdf", "dir/resume.pdf", "..\\resume.pdf", "C:\\temp\\resume.pdf",
            "folder\uFF0Fresume.pdf", "resume\r\n.pdf", "resume\0.pdf", "resume\u202E.pdf",
            ".resume.pdf", "resume..pdf", "resume", "resume.", "?.pdf", " .pdf"})
    void rejectsUnsafeNames(String name) {
        reject(ErrorCode.INVALID_FILE_NAME, file(name, "application/pdf", PDF));
    }

    @Test
    void rejectsEmptyOrOversizedNames() {
        reject(ErrorCode.INVALID_FILE_NAME, file("", "application/pdf", PDF));
        reject(ErrorCode.INVALID_FILE_NAME, file("x".repeat(197) + ".pdf", "application/pdf", PDF));
    }

    @ParameterizedTest
    @ValueSource(strings = {"resume.exe", "resume.pdf.exe", "icon.svg", "page.html", "archive.zip", "resume.docx"})
    void rejectsUnsupportedExtensions(String name) {
        reject(ErrorCode.UNSUPPORTED_FILE_TYPE, file(name, "application/octet-stream", PDF));
    }

    @ParameterizedTest
    @ValueSource(strings = {"text/html", "image/png", "application/*", "*/*", "application"})
    void rejectsExplicitMimeMismatch(String type) {
        reject(ErrorCode.UNSUPPORTED_FILE_TYPE, file("resume.pdf", type, PDF));
    }

    @ParameterizedTest
    @MethodSource("badHeaders")
    void rejectsContentWithWrongOrTruncatedSignature(String name, String mime, byte[] bytes) {
        reject(ErrorCode.INVALID_FILE, file(name, mime, bytes));
    }

    private static Stream<Arguments> badHeaders() {
        return Stream.of(
                Arguments.of("resume.pdf", "application/pdf", ascii("<html>fake upload</html>")),
                Arguments.of("resume.pdf", "application/pdf", ascii("%PDF-")),
                Arguments.of("resume.pdf", "application/pdf", ascii("%PDF-1.x\n")),
                Arguments.of("photo.png", "image/png", PDF),
                Arguments.of("photo.png", "image/png", hex("89504e470d0a1a0a")),
                Arguments.of("photo.jpg", "image/jpeg", hex("ffd8")),
                Arguments.of("animation.gif", "image/gif", ascii("GIF89a")),
                Arguments.of("animation.gif", "image/gif", ascii("GIF00a1234567")),
                Arguments.of("audio.webp", "image/webp", ascii("RIFF0000WAVEfmt 1234")),
                Arguments.of("photo.webp", "image/webp", ascii("RIFF0000WEBPbad!1234"))
        );
    }

    @Test
    void rejectsMissingOrEmptyFile() {
        reject(ErrorCode.INVALID_FILE, null);
        reject(ErrorCode.INVALID_FILE, file("empty.pdf", "application/pdf", new byte[0]));
    }

    @Test
    void enforcesConfiguredSizeIncludingExactBoundary() {
        var limited = new FileValidator("128B");
        var exact = file("resume.pdf", "application/pdf", Arrays.copyOf(PDF, 128));
        assertEquals(128, limited.validate(exact).fileSize());
        var bigger = file("resume.pdf", "application/pdf", Arrays.copyOf(PDF, 129));
        assertEquals(ErrorCode.FILE_TOO_LARGE,
                assertThrows(ApiException.class, () -> limited.validate(bigger)).code());
        assertThrows(IllegalArgumentException.class, () -> new FileValidator("0B"));
    }

    @Test
    void rejectsOversizedFileBeforeOpeningItsStream() throws IOException {
        MultipartFile file = mock(MultipartFile.class);
        when(file.getSize()).thenReturn(10L * 1024 * 1024 + 1);
        reject(ErrorCode.FILE_TOO_LARGE, file);
        verify(file, never()).getInputStream();
    }

    @Test
    void handlesUnreadableFileWithoutLeakingIoError() throws IOException {
        MultipartFile file = mock(MultipartFile.class);
        when(file.getSize()).thenReturn(20L);
        when(file.getOriginalFilename()).thenReturn("resume.pdf");
        when(file.getContentType()).thenReturn("application/pdf");
        when(file.getInputStream()).thenThrow(new IOException("private filesystem detail"));
        var error = assertThrows(ApiException.class, () -> validator.validate(file));
        assertEquals(ErrorCode.INVALID_FILE, error.code());
        assertFalse(error.getMessage().contains("private filesystem detail"));
    }

    private void reject(ErrorCode expected, MultipartFile file) {
        assertEquals(expected, assertThrows(ApiException.class, () -> validator.validate(file)).code());
    }

    private static MockMultipartFile file(String name, String mime, byte[] data) {
        return new MockMultipartFile("file", name, mime, data);
    }

    private static byte[] ascii(String value) {
        return value.getBytes(StandardCharsets.US_ASCII);
    }

    private static byte[] hex(String value) {
        return HexFormat.of().parseHex(value);
    }
}
