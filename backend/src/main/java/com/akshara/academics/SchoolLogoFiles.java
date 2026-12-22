package com.akshara.academics;

import org.springframework.stereotype.Component;

import com.akshara.files.FileAccessPolicy;
import com.akshara.files.StoredFileInfo;
import com.akshara.shared.TenantContext;

/** Everyone in a school may download its logo: it is shown in every member's app. */
@Component
class SchoolLogoFiles implements FileAccessPolicy {

    @Override
    public String ownerModule() {
        return SchoolLogoController.MODULE;
    }

    @Override
    public boolean canRead(StoredFileInfo file) {
        return SchoolLogoController.LOGO.equals(file.ownerType())
                && TenantContext.current().map(file.ownerId()::equals).orElse(false);
    }
}
