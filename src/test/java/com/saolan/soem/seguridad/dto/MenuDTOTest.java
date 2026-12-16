package com.saolan.soem.seguridad.dto;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Set;

import org.hibernate.validator.messageinterpolation.ParameterMessageInterpolator;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;

/**
 * Restricciones de Bean Validation de {@link MenuDTO}, en particular el
 * formato de {@code paginaRuta}. Las reglas que dependen de otros registros
 * (coherencia detall/ruta, jerarquia, ruta unica) se prueban en
 * {@code MenuServicioTest}. Se usa {@link ParameterMessageInterpolator}
 * porque los mensajes son literales y asi la prueba no depende de Jakarta EL
 * en el classpath de test.
 */
class MenuDTOTest {

    private static final String RUTA_VALIDA = "/seguridad/menus";

    private static ValidatorFactory fabrica;
    private static Validator validador;

    @BeforeAll
    static void crearValidador() {
        fabrica = Validation.byDefaultProvider()
                .configure()
                .messageInterpolator(new ParameterMessageInterpolator())
                .buildValidatorFactory();
        validador = fabrica.getValidator();
    }

    @AfterAll
    static void cerrarValidador() {
        fabrica.close();
    }

    @Test
    void deberiaSerValido_cuandoEsPaginaConRuta() {
        assertTrue(validador.validate(pagina(RUTA_VALIDA)).isEmpty());
    }

    @Test
    void deberiaSerValido_cuandoEsGrupoRaizSinRuta() {
        MenuDTO grupo = new MenuDTO(null, null, "Seguridad", null, false, true);
        assertTrue(validador.validate(grupo).isEmpty());
    }

    @ParameterizedTest
    @ValueSource(strings = { "/caja", "/configuracion/certificados-emisor", "/inventario/producto-grupos-niveles",
            "/reportes/2026" })
    void deberiaAceptarPaginaRuta_conFormatoValido(String paginaRuta) {
        assertTrue(validador.validate(pagina(paginaRuta)).isEmpty());
    }

    @ParameterizedTest
    @ValueSource(strings = { "seguridad/menus", "/", "/Seguridad/Menus", "/seguridad menus", "/seguridad_menus",
            "/seguridad/menus?id=1", "/seguridad/menus#inicio", "//evil.com", "/seguridad/ménus", "javascript:alert(1)" })
    void deberiaRechazarPaginaRuta_conFormatoInvalido(String paginaRuta) {
        assertViolacionSoloEn("paginaRuta", validador.validate(pagina(paginaRuta)));
    }

    @Test
    void deberiaRechazarPaginaRuta_cuandoSuperaLos255Caracteres() {
        String rutaLarga = "/" + "a".repeat(255); // 256 caracteres, formato valido
        assertViolacionSoloEn("paginaRuta", validador.validate(pagina(rutaLarga)));
    }

    @Test
    void deberiaAceptarPaginaRuta_conExactamente255Caracteres() {
        String rutaLimite = "/" + "a".repeat(254);
        assertTrue(validador.validate(pagina(rutaLimite)).isEmpty());
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = { "   " })
    void deberiaRechazarDescri_cuandoFalta(String descri) {
        MenuDTO menu = new MenuDTO(null, 100, descri, RUTA_VALIDA, true, true);
        assertViolacionSoloEn("descri", validador.validate(menu));
    }

    @Test
    void deberiaRechazarDescri_cuandoSuperaLos100Caracteres() {
        MenuDTO menu = new MenuDTO(null, 100, "a".repeat(101), RUTA_VALIDA, true, true);
        assertViolacionSoloEn("descri", validador.validate(menu));
    }

    @ParameterizedTest
    @NullSource
    void deberiaRechazarDetall_cuandoFalta(Boolean detall) {
        MenuDTO menu = new MenuDTO(null, 100, "Menús", RUTA_VALIDA, detall, true);
        assertViolacionSoloEn("detall", validador.validate(menu));
    }

    @ParameterizedTest
    @NullSource
    void deberiaRechazarEstado_cuandoFalta(Boolean estado) {
        MenuDTO menu = new MenuDTO(null, 100, "Menús", RUTA_VALIDA, true, estado);
        assertViolacionSoloEn("estado", validador.validate(menu));
    }

    private void assertViolacionSoloEn(String campo, Set<ConstraintViolation<MenuDTO>> violaciones) {
        assertTrue(!violaciones.isEmpty(), "Se esperaba al menos una violacion en " + campo);
        violaciones.forEach(violacion -> assertEquals(campo, violacion.getPropertyPath().toString()));
    }

    private MenuDTO pagina(String paginaRuta) {
        return new MenuDTO(null, 100, "Menús", paginaRuta, true, true);
    }
}
