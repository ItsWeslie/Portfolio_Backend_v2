package com.weslie.portfolio.validation;

import com.weslie.portfolio.exception.ApiException;
import com.weslie.portfolio.exception.ErrorCode;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.util.unit.DataSize;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Map;

@Component
public class FileValidator {

    private static final int MAX_NAME_LENGTH = 200;
    private static final int HEADER_BYTES = 20;
    private static final byte[] PNG = HexFormat.of().parseHex("89504e470d0a1a0a");
    private static final byte[] JPEG = HexFormat.of().parseHex("ffd8ff");
    private static final Map<String, MediaType> TYPES = Map.of(
            "jpg", MediaType.IMAGE_JPEG,
            "jpeg", MediaType.IMAGE_JPEG,
            "png", MediaType.IMAGE_PNG,
            "gif", MediaType.IMAGE_GIF,
            "webp", MediaType.parseMediaType("image/webp"),
            "pdf", MediaType.APPLICATION_PDF
    );

    private final long maxBytes;

    public FileValidator(@Value("${spring.servlet.multipart.max-file-size:10MB}") String limit) {
        this.maxBytes = DataSize.parse(limit).toBytes();
        if (maxBytes <= 0) {
            throw new IllegalArgumentException("File size limit must be positive");
        }
    }

    public Metadata validate(MultipartFile file) {
        if (file == null || file.isEmpty() || file.getSize() <= 0) {
            throw new ApiException(ErrorCode.INVALID_FILE, "A non-empty file is required");
        }
        if (file.getSize() > maxBytes) {
            throw new ApiException(ErrorCode.FILE_TOO_LARGE);
        }

        String name = safeName(file.getOriginalFilename());
        String extension = name.substring(name.lastIndexOf('.') + 1);
        MediaType type = TYPES.get(extension);
        if (type == null) {
            throw new ApiException(ErrorCode.UNSUPPORTED_FILE_TYPE);
        }
        checkType(file.getContentType(), type);

        try (var input = file.getInputStream()) {
            byte[] header = input.readNBytes(HEADER_BYTES);
            if (header.length != Math.min(file.getSize(), HEADER_BYTES) || isMatch(extension, header)) {
                throw new ApiException(ErrorCode.INVALID_FILE, "File content does not match its extension");
            }
        } catch (IOException ex) {
            throw new ApiException(ErrorCode.INVALID_FILE, "Unable to read uploaded file");
        }

        return new Metadata(name, type, file.getSize());
    }

    public Metadata stored(String fileName, String contentType, long size) {
        if (size <= 0 || size > maxBytes || size > Integer.MAX_VALUE - 8L) {
            throw new ApiException(ErrorCode.STORAGE_INVALID_RESPONSE);
        }

        // Validate database metadata again before using it in an HTTP response.
        try {
            String name = safeName(fileName);
            MediaType type = TYPES.get(name.substring(name.lastIndexOf('.') + 1));
            if (type != null && type.toString().equals(contentType)) {
                return new Metadata(name, type, size);
            }
        } catch (ApiException ignored) {
            // Treat invalid stored metadata as a storage error.
        }
        throw new ApiException(ErrorCode.STORAGE_INVALID_RESPONSE);
    }

    public void checkStoredContent(Metadata metadata, byte[] content) {
        String extension = metadata.fileName().substring(metadata.fileName().lastIndexOf('.') + 1);
        if (content.length != metadata.fileSize()
                || isMatch(extension, Arrays.copyOf(content, Math.min(content.length, HEADER_BYTES)))) {
            throw new ApiException(ErrorCode.STORAGE_INVALID_RESPONSE);
        }
    }

    private String safeName(String original) {
        if (original == null || original.length() > MAX_NAME_LENGTH) {
            throw new ApiException(ErrorCode.INVALID_FILE_NAME);
        }
        String name = Normalizer.normalize(original, Normalizer.Form.NFKC);
        // Reject directory paths, control characters and invisible format characters.
        if (name.matches("(?s).*[\\\\/:\\p{Cc}\\p{Cf}].*")) {
            throw new ApiException(ErrorCode.INVALID_FILE_NAME);
        }
        name = name.strip();
        int dot = name.lastIndexOf('.');
        if (name.length() > MAX_NAME_LENGTH || dot <= 0 || name.startsWith(".") || name.contains("..")
                || dot == name.length() - 1) {
            throw new ApiException(ErrorCode.INVALID_FILE_NAME);
        }

        String stem = name.substring(0, dot)
                .replaceAll("[^\\p{L}\\p{N}\\p{M} _()-]", "_")
                .strip();
        if (stem.isEmpty() || !stem.matches("(?s).*[\\p{L}\\p{N}].*")) {
            throw new ApiException(ErrorCode.INVALID_FILE_NAME);
        }
        return stem + "." + name.substring(dot + 1).toLowerCase(Locale.ROOT);
    }

    private void checkType(String declared, MediaType expected) {
        // Clients sometimes omit the MIME type or use the generic binary type.
        if (declared == null || declared.isBlank()) {
            return;
        }
        try {
            MediaType type = MediaType.parseMediaType(declared);
            if (type.equalsTypeAndSubtype(expected) || type.equalsTypeAndSubtype(MediaType.APPLICATION_OCTET_STREAM)) {
                return;
            }
        } catch (IllegalArgumentException ignored) {
            // Invalid or mismatched explicit MIME types are rejected below.
        }
        throw new ApiException(ErrorCode.UNSUPPORTED_FILE_TYPE);
    }

    private boolean isMatch(String extension, byte[] header) {
        return !switch (extension) {
            case "jpg", "jpeg" -> header.length >= 4 && has(header, 0, JPEG);
            case "png" -> header.length >= 20 && has(header, 0, PNG)
                    && has(header, 12, ascii("IHDR"));
            case "gif" -> header.length >= 13
                    && (has(header, 0, ascii("GIF87a")) || has(header, 0, ascii("GIF89a")));
            case "webp" -> header.length >= 20 && has(header, 0, ascii("RIFF"))
                    && has(header, 8, ascii("WEBP"))
                    && (has(header, 12, ascii("VP8 ")) || has(header, 12, ascii("VP8L"))
                    || has(header, 12, ascii("VP8X")));
            case "pdf" -> header.length >= 9 && has(header, 0, ascii("%PDF-"))
                    && (header[5] == '1' || header[5] == '2') && header[6] == '.'
                    && header[7] >= '0' && header[7] <= '9'
                    && (header[8] == '\n' || header[8] == '\r');
            default -> false;
        };
    }

    private boolean has(byte[] header, int offset, byte[] signature) {
        return header.length >= offset + signature.length
                && Arrays
                .equals(
                        header,
                        offset,
                        offset + signature.length,
                        signature,
                        0,
                        signature.length);
    }

    private byte[] ascii(String text) {
        return text.getBytes(StandardCharsets.US_ASCII);
    }

    // Signature checks identify the expected format. They do not scan for malicious contents.
    public record Metadata(String fileName, MediaType contentType, long fileSize) {}
}
