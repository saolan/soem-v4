package com.saolan.soem.seguridad.dto;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.util.Set;

import org.hibernate.validator.messageinterpolation.ParameterMessageInterpolator;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import com.saolan.soem.compartido.seguridad.Accion;

import jakarta.json.bind.Jsonb;
import jakarta.json.bind.JsonbBuilder;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;

/**
 * Restricciones de Bean Validation de {@link PermisoDTO} (en particular el
 * formato de {@code recurso}, que {@code FiltroAutorizacion} compara en
 * minusculas) y la serializacion de {@code valor} como string decimal. La
 * inmutabilidad de {@code recurso}/{@code accion} se prueba en
 * {@code PermisoServicioTest}.
 */
class PermisoDTOTest {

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
        assertTrue(validador.validate(conValor(new BigDecimal("12.50"))).isEmpty());
    }

    @Test
    void deberiaSerValido_sinValor() {
        assertTrue(validador.validate(conRecurso("caja-crud")).isEmpty());
    }

    @ParameterizedTest
    @ValueSource(strings = { "caja-crud", "caja-movimientos-otros-usuarios", "egresos-cliente-cupo", "usuarios",
            "reportes-2026" })
    void deberiaAceptarRecurso_conFormatoValido(String recurso) {
        assertTrue(validador.validate(conRecurso(recurso)).isEmpty());
    }

    @ParameterizedTest
    @ValueSource(strings = { "Caja-crud", "caja_crud", "caja crud", "caja:crud", "-caja", "caja-", "caja--crud",
            "cája-crud", "caja/crud" })
    void deberiaRechazarRecurso_conFormatoInvalido(String recurso) {
        assertViolacionSoloEn("recurso", validador.validate(conRecurso(recurso)));
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = { "   " })
    void deberiaRechazarRecurso_cuandoFalta(String recurso) {
        assertViolacionSoloEn("recurso", validador.validate(conRecurso(recurso)));
    }

    @Test
    void deberiaRechazarRecurso_cuandoSuperaLos100Caracteres() {
        assertViolacionSoloEn("recurso", validador.validate(conRecurso("a".repeat(101))));
    }

    @Test
    void deberiaAceptarRecurso_conExactamente100Caracteres() {
        assertTrue(validador.validate(conRecurso("a".repeat(100))).isEmpty());
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = { "   " })
    void deberiaRechazarDescri_cuandoFalta(String descri) {
        PermisoDTO dto = new PermisoDTO(null, descri, "caja-crud", Accion.BUSCAR, null);
        assertViolacionSoloEn("descri", validador.validate(dto));
    }

    @Test
    void deberiaRechazarDescri_cuandoSuperaLos100Caracteres() {
        PermisoDTO dto = new PermisoDTO(null, "a".repeat(101), "caja-crud", Accion.BUSCAR, null);
        assertViolacionSoloEn("descri", validador.validate(dto));
    }

    @Test
    void deberiaRechazarAccion_cuandoFalta() {
        PermisoDTO dto = new PermisoDTO(null, "Caja - explorar", "caja-crud", null, null);
        assertViolacionSoloEn("accion", validador.validate(dto));
    }

    @ParameterizedTest
    @ValueSource(strings = { "10000", "1.234", "-10000.5" })
    void deberiaRechazarValor_fueraDeNumeric6Coma2(String valor) {
        assertViolacionSoloEn("valor", validador.validate(conValor(new BigDecimal(valor))));
    }

    @ParameterizedTest
    @ValueSource(strings = { "9999.99", "0", "-9999.99", "0.5" })
    void deberiaAceptarValor_dentroDeNumeric6Coma2(String valor) {
        assertTrue(validador.validate(conValor(new BigDecimal(valor))).isEmpty());
    }

    @Test
    void valor_deberiaSerializarseComoStringDecimal() throws Exception {
        try (Jsonb jsonb = JsonbBuilder.create()) {
            String json = jsonb.toJson(conValor(new BigDecimal("12.50")));

            assertTrue(json.contains("\"valor\":\"12.5\""), json);
        }
    }

    @Test
    void valor_deberiaLeerseDesdeString() throws Exception {
        String json = "{\"descri\":\"Caja - explorar\",\"recurso\":\"caja-crud\",\"accion\":\"BUSCAR\",\"valor\":\"3.75\"}";
        try (Jsonb jsonb = JsonbBuilder.create()) {
            PermisoDTO dto = jsonb.fromJson(json, PermisoDTO.class);

            assertEquals(new BigDecimal("3.75"), dto.valor());
        }
    }

    private void assertViolacionSoloEn(String campo, Set<ConstraintViolation<PermisoDTO>> violaciones) {
        assertTrue(!violaciones.isEmpty(), "Se esperaba al menos una violacion en " + campo);
        violaciones.forEach(violacion -> assertEquals(campo, violacion.getPropertyPath().toString()));
    }

    private PermisoDTO conRecurso(String recurso) {
        return new PermisoDTO(null, "Caja - explorar", recurso, Accion.BUSCAR, null);
    }

    private PermisoDTO conValor(BigDecimal valor) {
        return new PermisoDTO(null, "Caja - explorar", "caja-crud", Accion.BUSCAR, valor);
    }
}
