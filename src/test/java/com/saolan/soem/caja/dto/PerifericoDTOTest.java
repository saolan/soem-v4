package com.saolan.soem.caja.dto;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Set;
import java.util.stream.Collectors;

import org.hibernate.validator.messageinterpolation.ParameterMessageInterpolator;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import com.saolan.soem.caja.modelo.ControlFlujo;
import com.saolan.soem.caja.modelo.Paridad;
import com.saolan.soem.caja.modelo.TipoPeriferico;

import jakarta.json.bind.Jsonb;
import jakarta.json.bind.JsonbBuilder;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;

/**
 * Restricciones de Bean Validation de {@link PerifericoDTO} (largos, rangos
 * que replican los CHECK de V19) y su JSON (enums como texto, enteros como
 * numero). La regla de campos por tipo se prueba en
 * {@code PerifericoServicioTest}.
 */
class PerifericoDTOTest {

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
    void deberiaSerValido_conDatosCompletos() {
        assertTrue(validador.validate(completo()).isEmpty());
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = { "   " })
    void deberiaRechazarDescri_cuandoFalta(String descri) {
        assertViolacionSoloEn("descri", validador.validate(conDescri(descri)));
    }

    @Test
    void deberiaRechazarDescri_cuandoSuperaLos100Caracteres() {
        assertViolacionSoloEn("descri", validador.validate(conDescri("a".repeat(101))));
    }

    @Test
    void deberiaRechazarTipo_cuandoFalta() {
        PerifericoDTO dto = new PerifericoDTO(null, "Display", null, null, null, null, null, null, null, null, null,
                null, null, null, null);
        assertViolacionSoloEn("tipo", validador.validate(dto));
    }

    @Test
    void deberiaRechazarTextos_queSuperanSuLargo() {
        PerifericoDTO dto = new PerifericoDTO(null, "Balanza", TipoPeriferico.BALANZA, "d".repeat(256),
                "COM1234", "a".repeat(33), 9600, (short) 8, Paridad.NINGUNA, (short) 1, ControlFlujo.NINGUNO,
                (short) 5, (short) 6, 1000, null);
        Set<String> campos = camposConViolacion(validador.validate(dto));
        assertEquals(Set.of("destino", "puerto", "ascii"), campos);
    }

    @ParameterizedTest
    @ValueSource(shorts = { 4, 9 })
    void deberiaRechazarDatos_fueraDe5a8(short datos) {
        assertViolacionSoloEn("datos", validador.validate(serie(datos, (short) 1)));
    }

    @ParameterizedTest
    @ValueSource(shorts = { 0, 3 })
    void deberiaRechazarParada_fueraDe1a2(short parada) {
        assertViolacionSoloEn("parada", validador.validate(serie((short) 8, parada)));
    }

    @ParameterizedTest
    @ValueSource(shorts = { 0, 13 })
    void deberiaRechazarDigitos_fueraDe1a12(short digitos) {
        PerifericoDTO dto = new PerifericoDTO(null, "Balanza", TipoPeriferico.BALANZA, null, null, null, null, null,
                null, null, null, digitos, digitos, 1000, null);
        assertEquals(Set.of("digitoPeso", "digitoCodi"), camposConViolacion(validador.validate(dto)));
    }

    @ParameterizedTest
    @ValueSource(ints = { 0, -1 })
    void deberiaRechazarVelocidadYFactor_noPositivos(int valor) {
        PerifericoDTO dto = new PerifericoDTO(null, "Balanza", TipoPeriferico.BALANZA, null, "COM1", null, valor,
                (short) 8, Paridad.NINGUNA, (short) 1, ControlFlujo.NINGUNO, (short) 5, (short) 6, valor, null);
        assertEquals(Set.of("veloci", "factorDivi"), camposConViolacion(validador.validate(dto)));
    }

    @Test
    void deberiaSerializarEnumsComoTextoYEnterosComoNumero() throws Exception {
        try (Jsonb jsonb = JsonbBuilder.create()) {
            String json = jsonb.toJson(completo());

            assertTrue(json.contains("\"tipo\":\"BALANZA\""), json);
            assertTrue(json.contains("\"parida\":\"NINGUNA\""), json);
            assertTrue(json.contains("\"flujo\":\"NINGUNO\""), json);
            assertTrue(json.contains("\"veloci\":9600"), json);
            assertTrue(json.contains("\"factorDivi\":1000"), json);
        }
    }

    @Test
    void deberiaLeerseDesdeJson() throws Exception {
        String json = "{\"descri\":\"Display\",\"tipo\":\"DISPLAY_SERIE\",\"puerto\":\"COM3\",\"veloci\":9600,"
                + "\"datos\":8,\"parida\":\"PAR\",\"parada\":1,\"flujo\":\"HARDWARE\"}";
        try (Jsonb jsonb = JsonbBuilder.create()) {
            PerifericoDTO dto = jsonb.fromJson(json, PerifericoDTO.class);

            assertEquals(TipoPeriferico.DISPLAY_SERIE, dto.tipo());
            assertEquals(Paridad.PAR, dto.parida());
            assertEquals(ControlFlujo.HARDWARE, dto.flujo());
            assertEquals((short) 8, dto.datos());
        }
    }

    private void assertViolacionSoloEn(String campo, Set<ConstraintViolation<PerifericoDTO>> violaciones) {
        assertTrue(!violaciones.isEmpty(), "Se esperaba al menos una violacion en " + campo);
        violaciones.forEach(violacion -> assertEquals(campo, violacion.getPropertyPath().toString()));
    }

    private Set<String> camposConViolacion(Set<ConstraintViolation<PerifericoDTO>> violaciones) {
        return violaciones.stream()
                .map(violacion -> violacion.getPropertyPath().toString())
                .collect(Collectors.toSet());
    }

    private PerifericoDTO completo() {
        return new PerifericoDTO(null, "Balanza", TipoPeriferico.BALANZA, null, "COM1", null, 9600, (short) 8,
                Paridad.NINGUNA, (short) 1, ControlFlujo.NINGUNO, (short) 5, (short) 6, 1000, null);
    }

    private PerifericoDTO conDescri(String descri) {
        return new PerifericoDTO(null, descri, TipoPeriferico.DISPLAY_MONITOR, null, null, null, null, null, null,
                null, null, null, null, null, null);
    }

    private PerifericoDTO serie(Short datos, Short parada) {
        return new PerifericoDTO(null, "Display", TipoPeriferico.DISPLAY_SERIE, null, "COM1", null, 9600, datos,
                Paridad.NINGUNA, parada, ControlFlujo.NINGUNO, null, null, null, null);
    }
}
