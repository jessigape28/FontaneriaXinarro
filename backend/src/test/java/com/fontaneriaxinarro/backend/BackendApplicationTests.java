package com.fontaneriaxinarro.backend;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

/**
 * Test de arranque: comprueba que la aplicación entera se monta (controladores, servicios, repositorios,
 * seguridad y entidades contra la base H2 de pruebas). No comprueba ningún comportamiento concreto.
 */
@SpringBootTest
@ActiveProfiles("test")
class BackendApplicationTests {

	@Test
	void contextLoads() {
	}

}
