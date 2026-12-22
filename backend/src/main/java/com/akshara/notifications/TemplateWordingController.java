package com.akshara.notifications;

import java.util.List;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** The school's own wording for its messages (settings.manage). */
@RestController
@RequestMapping("/api/message-templates")
@PreAuthorize("hasAuthority('settings.manage')")
public class TemplateWordingController {

    private final TemplateWordingService wording;

    public TemplateWordingController(TemplateWordingService wording) {
        this.wording = wording;
    }

    @GetMapping
    public List<TemplateWordingService.TemplateView> list() {
        return wording.list();
    }

    @PutMapping("/{key}")
    public TemplateWordingService.TemplateView save(@PathVariable String key,
            @Valid @RequestBody TemplateWordingService.WordingForm request) {
        return wording.save(key, request.text());
    }

    @DeleteMapping("/{key}")
    public TemplateWordingService.TemplateView reset(@PathVariable String key) {
        return wording.reset(key);
    }
}
