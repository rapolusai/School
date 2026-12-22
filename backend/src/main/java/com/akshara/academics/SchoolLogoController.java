package com.akshara.academics;

import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import com.akshara.audit.AuditService;
import com.akshara.files.FileAccessPolicy;
import com.akshara.files.FileOwner;
import com.akshara.files.FileStore;
import com.akshara.files.FileType;
import com.akshara.files.FileUploads;
import com.akshara.files.IncomingFile;
import com.akshara.files.StoredFileInfo;
import com.akshara.shared.ApiException;
import com.akshara.shared.CurrentUser;
import com.akshara.shared.TenantContext;

/**
 * The school's own logo, shown next to its name once its people sign in. One image (PNG, JPEG or WEBP, at most 5 MB)
 * per school; uploading a new one replaces the old. Every member may see it; admins (settings.manage) change it.
 */
@RestController
@RequestMapping("/api/school/profile/logo")
public class SchoolLogoController {

    static final String MODULE = "school";
    static final String TYPE = "logo";
    private static final Set<FileType> IMAGES = Set.of(FileType.PNG, FileType.JPEG, FileType.WEBP);

    private final FileStore files;
    private final AuditService audit;

    public SchoolLogoController(FileStore files, AuditService audit) {
        this.files = files;
        this.audit = audit;
    }

    /** The current logo's file id (download it from {@code GET /api/files/{id}}), or null when there is none. */
    public record LogoRef(UUID fileId) {
    }

    @GetMapping
    @Transactional(readOnly = true)
    public LogoRef get() {
        UUID tenantId = TenantContext.current()
                .orElseThrow(() -> new AccessDeniedException("Only people in a school have a school logo"));
        return new LogoRef(latest(files.list(owner(tenantId))));
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAuthority('settings.manage')")
    @Transactional
    public LogoRef upload(@RequestPart("file") MultipartFile part) {
        UUID tenantId = TenantContext.require();
        IncomingFile file = FileUploads.read(part, "file");
        if (!IMAGES.contains(file.type())) {
            throw ApiException.badRequest("Upload the logo as a PNG, JPG or WEBP image.", "file");
        }
        FileOwner owner = owner(tenantId);
        files.deleteAll(owner);
        StoredFileInfo stored = files.put(owner, file, CurrentUser.id().orElse(null));
        Map<String, Object> details = new LinkedHashMap<>();
        details.put("fileId", stored.id());
        details.put("bytes", file.size());
        audit.record("school.logo_updated", "school", tenantId, details);
        return new LogoRef(stored.id());
    }

    @DeleteMapping
    @PreAuthorize("hasAuthority('settings.manage')")
    @Transactional
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void remove() {
        UUID tenantId = TenantContext.require();
        if (files.deleteAll(owner(tenantId)) > 0) {
            audit.record("school.logo_removed", "school", tenantId, Map.of());
        }
    }

    static FileOwner owner(UUID tenantId) {
        return new FileOwner(MODULE, TYPE, tenantId);
    }

    private static UUID latest(List<StoredFileInfo> stored) {
        return stored.stream().max(Comparator.comparing(StoredFileInfo::createdAt)).map(StoredFileInfo::id).orElse(null);
    }

    /** Anyone signed in to the school may download its logo; the file store already keeps schools apart. */
    @Component
    static class LogoFiles implements FileAccessPolicy {

        @Override
        public String ownerModule() {
            return MODULE;
        }

        @Override
        public boolean canRead(StoredFileInfo file) {
            return TYPE.equals(file.ownerType()) && CurrentUser.id().isPresent()
                    && TenantContext.current().filter(t -> t.equals(file.ownerId())).isPresent();
        }
    }
}
