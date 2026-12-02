package com.fontaneriaxinarro.backend.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Random;

import javax.imageio.ImageIO;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import com.fontaneriaxinarro.backend.model.dto.CompanyDTO;
import com.fontaneriaxinarro.backend.support.IntegrationTest;

import tools.jackson.databind.json.JsonMapper;

/** Logotipo de la empresa: solo imágenes PNG o JPEG reales, ligeras y legibles. */
class CompanyLogoTest extends IntegrationTest {

    @Autowired
    private CompanyService companyService;

    private void configureCompany() {
        companyService.save(new CompanyDTO("Fontanería Xinarro S.L.", null, "B12345674", null, null, null, null,
                null, null, null, null, null));
    }

    private byte[] image(String format, int width, int height, boolean noisy) throws IOException {
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);

        if (noisy) {
            Random random = new Random(1);
            for (int x = 0; x < width; x++) {
                for (int y = 0; y < height; y++) {
                    image.setRGB(x, y, random.nextInt());
                }
            }
        }

        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(image, format, out);

        return out.toByteArray();
    }

    @Test
    @DisplayName("guarda un PNG y un JPEG, con su tipo, y la ficha avisa de que hay logotipo")
    void savesPngAndJpeg() throws IOException {
        configureCompany();
        assertThat(companyService.get().hasLogo()).isFalse();

        companyService.saveLogo(image("png", 40, 20, false));
        assertThat(companyService.findLogo()).get().extracting(CompanyService.Logo::contentType).isEqualTo("image/png");
        assertThat(companyService.get().hasLogo()).isTrue();

        // Subir otro lo sustituye.
        companyService.saveLogo(image("jpg", 40, 20, false));
        assertThat(companyService.findLogo()).get().extracting(CompanyService.Logo::contentType).isEqualTo("image/jpeg");
    }

    @Test
    @DisplayName("hace falta haber guardado antes los datos de la empresa")
    void requiresCompany() throws IOException {
        byte[] png = image("png", 10, 10, false);

        assertThatThrownBy(() -> companyService.saveLogo(png))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Guarda primero los datos");
    }

    @Test
    @DisplayName("rechaza archivos vacíos, de texto, GIF o con extensión falsa: se mira el contenido")
    void rejectsOtherFiles() throws IOException {
        configureCompany();
        byte[] gif = image("gif", 10, 10, false);
        byte[] text = "esto no es una imagen".getBytes();

        assertThatThrownBy(() -> companyService.saveLogo(new byte[0]))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("vacío");
        assertThatThrownBy(() -> companyService.saveLogo(text))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("PNG o JPEG");
        assertThatThrownBy(() -> companyService.saveLogo(gif))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("PNG o JPEG");
    }

    @Test
    @DisplayName("rechaza imágenes que pesan más de 1 MB")
    void rejectsHeavyImages() throws IOException {
        configureCompany();
        byte[] heavy = image("png", 700, 700, true);
        assertThat(heavy.length).isGreaterThan(1_048_576);

        assertThatThrownBy(() -> companyService.saveLogo(heavy))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("1 MB");
    }

    @Test
    @DisplayName("rechaza imágenes con demasiados píxeles aunque pesen poco")
    void rejectsHugeDimensions() throws IOException {
        configureCompany();
        byte[] wide = image("png", 4001, 1, false);

        assertThatThrownBy(() -> companyService.saveLogo(wide))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("demasiado grande");
    }

    @Test
    @DisplayName("rechaza un archivo que empieza como PNG pero está corrupto")
    void rejectsCorruptImage() {
        configureCompany();
        byte[] corrupt = new byte[64];
        byte[] header = { (byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A };
        System.arraycopy(header, 0, corrupt, 0, header.length);

        assertThatThrownBy(() -> companyService.saveLogo(corrupt))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("No se ha podido leer");
    }

    @Test
    @DisplayName("se puede quitar el logotipo, y guardar de nuevo los datos de la empresa no lo borra")
    void deleteAndKeepOnSave() throws IOException {
        configureCompany();
        companyService.saveLogo(image("png", 10, 10, false));

        companyService.save(new CompanyDTO("Otra razón social", null, "B12345674", null, null, null, null,
                null, null, null, null, null));
        assertThat(companyService.get().hasLogo()).isTrue();

        companyService.deleteLogo();
        assertThat(companyService.get().hasLogo()).isFalse();
        assertThat(companyService.findLogo()).isEmpty();
    }

    @Test
    @DisplayName("el JSON de la ficha se lee y se escribe bien, con y sin el indicador de logotipo")
    void json() throws IOException {
        JsonMapper mapper = JsonMapper.builder().build();

        CompanyDTO parsed = mapper.readValue("{\"legalName\":\"Xinarro\",\"taxId\":\"B12345674\",\"province\":\"MADRID\"}",
                CompanyDTO.class);
        assertThat(parsed.legalName()).isEqualTo("Xinarro");
        assertThat(parsed.hasLogo()).isFalse();

        configureCompany();
        companyService.saveLogo(image("png", 10, 10, false));
        assertThat(mapper.writeValueAsString(companyService.get())).contains("\"hasLogo\":true");
    }
}
