package it.course.imaging;

import static org.assertj.core.api.Assertions.assertThat;

import java.awt.image.BufferedImage;
import java.nio.file.Path;
import java.util.Map;

import it.course.imaging.image.ImageResponse;
import org.apache.commons.imaging.ImageFormats;
import org.apache.commons.imaging.Imaging;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureRestTestClient;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.client.RestTestClient;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
// Boot 4: TestRestTemplate moved to spring-boot-resttestclient and is deprecated; RestTestClient (Spring 7) replaces it
@AutoConfigureRestTestClient
@ActiveProfiles("test")
class ImagingBackendApplicationTest {

    @TempDir
    static Path storageDir;

    @Autowired
    private RestTestClient rest;

    @DynamicPropertySource
    static void storageProperties(DynamicPropertyRegistry registry) {
        registry.add("app.storage-dir", storageDir::toString);
    }

    @Test
    void exposesCrudContentAndPngConversion() throws Exception {
        BufferedImage image = new BufferedImage(2, 3, BufferedImage.TYPE_INT_RGB);
        image.setRGB(0, 0, 0xFF0000);
        byte[] png = Imaging.writeImageToBytes(image, ImageFormats.PNG);

        ByteArrayResource file = new ByteArrayResource(png) {
            @Override
            public String getFilename() {
                return "test.png";
            }
        };
        MultiValueMap<String, Object> form = new LinkedMultiValueMap<>();
        form.add("file", file);
        form.add("title", "Test");
        form.add("description", "Immagine di prova");

        ImageResponse created = rest.post().uri("/api/images")
                .contentType(MediaType.MULTIPART_FORM_DATA).body(form)
                .exchange()
                .expectStatus().isCreated()
                .expectBody(ImageResponse.class).returnResult().getResponseBody();
        assertThat(created).isNotNull();
        assertThat(created.width()).isEqualTo(2);
        assertThat(created.height()).isEqualTo(3);

        String id = created.id().toString();
        rest.get().uri("/api/images/{id}/content", id)
                .exchange()
                .expectBody(byte[].class).isEqualTo(png);

        ImageResponse updated = rest.patch().uri("/api/images/{id}", id)
                .contentType(MediaType.APPLICATION_JSON).body(Map.of("title", "Aggiornata", "description", ""))
                .exchange()
                .expectBody(ImageResponse.class).returnResult().getResponseBody();
        assertThat(updated).isNotNull();
        assertThat(updated.title()).isEqualTo("Aggiornata");

        rest.post().uri("/api/images/{id}/convert?format=PNG", id)
                .exchange()
                .expectStatus().isOk()
                .expectHeader().contentType(MediaType.IMAGE_PNG);

        rest.delete().uri("/api/images/{id}", id)
                .exchange()
                .expectStatus().isNoContent();
        rest.get().uri("/api/images/{id}", id)
                .exchange()
                .expectStatus().isNotFound();
    }

    @Test
    void healthEndpointIsUp() {
        rest.get().uri("/actuator/health")
                .exchange()
                .expectStatus().isOk()
                .expectBody(String.class).value(body -> assertThat(body).contains("UP"));
    }
}
