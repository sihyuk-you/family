package com.family.platform.photo;

import com.family.platform.config.AppProperties;
import com.family.platform.common.AppException;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.Set;
import java.util.UUID;
import net.coobird.thumbnailator.Thumbnails;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

@Service
public class StorageService {

    private static final Set<String> IMAGE_EXTENSIONS = Set.of("jpg", "jpeg", "png", "heic");
    private static final Set<String> ALLOWED_EXTENSIONS = Set.of("jpg", "jpeg", "png", "heic");

    private final Path uploadRoot;
    private final Path originalDir;
    private final Path thumbnailDir;

    public StorageService(AppProperties appProperties) {
        this.uploadRoot = Paths.get(appProperties.uploadDir()).toAbsolutePath().normalize();
        this.originalDir = uploadRoot.resolve("original");
        this.thumbnailDir = uploadRoot.resolve("thumb");
        try {
            Files.createDirectories(originalDir);
            Files.createDirectories(thumbnailDir);
        } catch (IOException e) {
            throw new AppException(HttpStatus.INTERNAL_SERVER_ERROR, "UPLOAD_INIT_FAILED", "업로드 폴더 초기화에 실패했습니다.");
        }
    }

    public StoredPhoto savePhoto(MultipartFile file) {
        String originalName = file.getOriginalFilename() == null ? "file" : file.getOriginalFilename();
        String extension = extractExtension(originalName).toLowerCase();
        if (!ALLOWED_EXTENSIONS.contains(extension)) {
            throw new AppException(HttpStatus.BAD_REQUEST, "UNSUPPORTED_FILE", "지원되지 않는 파일 형식입니다. (jpg/jpeg/png/heic)");
        }

        String base = UUID.randomUUID().toString();
        String originalFileName = base + "." + extension;
        String thumbFileName = base + "_thumb." + (extension.equals("heic") ? "jpg" : extension);

        Path originalPath = originalDir.resolve(originalFileName).normalize();
        Path thumbPath = thumbnailDir.resolve(thumbFileName).normalize();

        try (InputStream in = file.getInputStream()) {
            Files.copy(in, originalPath, StandardCopyOption.REPLACE_EXISTING);

            if (extension.equals("heic")) {
                // HEIC thumbnail generation can fail depending on runtime codecs; keep a direct copy fallback.
                Files.copy(originalPath, thumbPath, StandardCopyOption.REPLACE_EXISTING);
            } else {
                Thumbnails.of(originalPath.toFile())
                    .size(256, 256)
                    .keepAspectRatio(true)
                    .toFile(thumbPath.toFile());
            }

            return new StoredPhoto(
                originalFileName,
                thumbFileName,
                originalName,
                file.getContentType() == null ? "application/octet-stream" : file.getContentType(),
                file.getSize()
            );
        } catch (IOException e) {
            throw new AppException(HttpStatus.INTERNAL_SERVER_ERROR, "UPLOAD_FAILED", "파일 저장에 실패했습니다.");
        }
    }

    public Resource loadOriginal(String fileName) {
        return loadFrom(originalDir.resolve(fileName));
    }

    public Resource loadThumb(String fileName) {
        return loadFrom(thumbnailDir.resolve(fileName));
    }

    public void deleteOriginal(String fileName) {
        deleteIfExists(originalDir.resolve(fileName));
    }

    public void deleteThumb(String fileName) {
        deleteIfExists(thumbnailDir.resolve(fileName));
    }

    private Resource loadFrom(Path path) {
        Path normalized = path.toAbsolutePath().normalize();
        if (!Files.exists(normalized)) {
            throw new AppException(HttpStatus.NOT_FOUND, "FILE_NOT_FOUND", "파일을 찾을 수 없습니다.");
        }
        return new FileSystemResource(normalized);
    }

    private void deleteIfExists(Path path) {
        try {
            Files.deleteIfExists(path);
        } catch (IOException ignored) {
        }
    }

    private String extractExtension(String fileName) {
        int idx = fileName.lastIndexOf('.');
        if (idx <= 0 || idx == fileName.length() - 1) {
            throw new AppException(HttpStatus.BAD_REQUEST, "INVALID_FILE_NAME", "파일 확장자를 확인해주세요.");
        }
        return fileName.substring(idx + 1);
    }

    public record StoredPhoto(
        String originalStoredName,
        String thumbnailStoredName,
        String originalName,
        String contentType,
        long size
    ) {
    }
}
