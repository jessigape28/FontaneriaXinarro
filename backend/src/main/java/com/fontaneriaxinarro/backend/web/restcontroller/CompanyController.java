package com.fontaneriaxinarro.backend.web.restcontroller;

import java.io.IOException;

import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.fontaneriaxinarro.backend.exception.ResourceNotFoundException;
import com.fontaneriaxinarro.backend.model.dto.CompanyDTO;
import com.fontaneriaxinarro.backend.service.CompanyService;

@RestController
@RequestMapping("/api/company")
public class CompanyController {

    private final CompanyService companyService;

    public CompanyController(CompanyService companyService) {
        this.companyService = companyService;
    }

    @GetMapping
    public CompanyDTO get() {
        return companyService.get();
    }

    @PutMapping
    public CompanyDTO save(@RequestBody CompanyDTO request) {
        return companyService.save(request);
    }

    @GetMapping("/logo")
    public ResponseEntity<byte[]> logo() {
        CompanyService.Logo logo = companyService.findLogo()
                .orElseThrow(() -> new ResourceNotFoundException("La empresa no tiene logotipo"));

        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(logo.contentType()))
                .cacheControl(CacheControl.noCache())
                .body(logo.data());
    }

    @PutMapping(value = "/logo", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<Void> uploadLogo(@RequestParam("file") MultipartFile file) throws IOException {
        companyService.saveLogo(file.getBytes());

        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/logo")
    public ResponseEntity<Void> deleteLogo() {
        companyService.deleteLogo();

        return ResponseEntity.noContent().build();
    }
}
