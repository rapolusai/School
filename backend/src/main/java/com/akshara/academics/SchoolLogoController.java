package com.akshara.academics;

import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import com.akshara.audit.AuditService;
import com.akshara.files.FileOwner;
import com.akshara.files.FileStore;
import com.akshara.files.FileType;
import com.akshara.files.FileUploads;
import com.akshara.files.IncomingFile;
import com.akshara.files.StoredFileInfo;
import com.akshara.platform.SchoolProfile;
import com.akshara.platform.TenantDirectory;
import com.akshara.shared.ApiException;
import com.akshara.shared.CurrentUser;
import com.akshara.shared.TenantContext;

/**
 * The school's own logo, shown in its app after sign-in in place of the Rapolus mark. One image per school (PNG, JPEG
 * or WEBP, at most 1 MB); uploading again replaces it, and removing it brings the Rapolus mark back.
 */
@RestController
@RequestMapping("/api/school/profile/logo")
public class SchoolLogoController {

    static final String MODULE = "school";
    static final String LOGO = "logo";
    static final int MAX_BYTES = 1024 * 1024;
    private static final Set<FileType> IMAGES = Set.of(FileType.PNG, FileType.JPEG, FileType.WEBP);

    private final TenantDirectory tenants;
    private final FileStore files;
    private final AuditService audit;

    public SchoolLogoController(TenantDirectory tenants, FileStore files, AuditService audit) {
        this.tenants = tenants;
        this.files = files;
        this.audit = audit;
    }

    static FileOwner owner(UUID tenantId) {
        return new FileOwner(MODULE, LOGO, tenantId);
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAuthority('settings.manage')")
    @Transactional
    public SchoolProfile upload(@RequestPart("file") MultipartFile file) {
        UUID tenantId = TenantContext.require();
        if (file != null && file.getSize() > MAX_BYTES) {
            throw ApiException.badRequest("The logo can be at most 1 MB. Choose a smaller image.", "file");
        }
        IncomingFile incoming = FileUploads.read(file, "file");
        if (!IMAGES.contains(incoming.type())) {
            throw ApiException.badRequest("Upload the logo as a PNG, JPEG or WEBP image.", "file");
        }
        files.deleteAll(owner(tenantId));
        StoredFileInfo stored = files.put(owner(tenantId), incoming, CurrentUser.id().orElse(null));
        SchoolProfile profile = tenants.changeLogo(tenantId, stored.id());
        audit.record("school.logo_changed", "school", tenantId, Map.of("size", stored.size()));
        return profile;
    }

    @DeleteMapping
    @PreAuthorize("hasAuthority('settings.manage')")
    @Transactional
    public SchoolProfile remove() {
        UUID tenantId = TenantContext.require();
        files.deleteAll(owner(tenantId));
        SchoolProfile profile = tenants.changeLogo(tenantId, null);
        audit.record("school.logo_removed", "school", tenantId, Map.of());
        return profile;
    }
}
