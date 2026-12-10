package com.saolan.soem.configuracion.dto;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Set;

import org.hibernate.validator.messageinterpolation.ParameterMessageInterpolator;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import jakarta.json.bind.Jsonb;
import jakarta.json.bind.JsonbBuilder;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;

/**
 * Restricciones de Bean Validation de {@link DimmDTO} sobre {@code dimmId},
 * {@code porcen} y {@code factor}, y representacion JSON de {@code porcen}
 * como string decimal (mismo validador que {@code PrecioDTOTest}).
 */
class DimmDTOTest {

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
    void dtoCompleto_deberiaSerValido_conEstadoYFechasOpcionales() {
        assertTrue(validador.validate(nuevoDTO(14000, "15", (short) 1)).isEmpty());
    }

    @ParameterizedTest
    @ValueSource(ints = { 0, -5 })
    void dimmId_deberiaRechazarCeroYNegativos(int dimmId) {
        assertUnicaViolacion(nuevoDTO(dimmId, "15", (short) 1), "dimmId");
    }

    @ParameterizedTest
    @ValueSource(shorts = { -1, 0, 1 })
    void factor_deberiaAceptarMenosUnoCeroYUno(short factor) {
        assertTrue(validador.validate(nuevoDTO(14000, "15", factor)).isEmpty());
    }

    @ParameterizedTest
    @ValueSource(shorts = { -2, 2, 100 })
    void factor_deberiaRechazarValoresFueraDeRango(short factor) {
        assertUnicaViolacion(nuevoDTO(14000, "15", factor), "factor");
    }

    @ParameterizedTest
    @ValueSource(strings = { "0", "0.0001", "12.5", "100" })
    void porcen_deberiaAceptarEntreCeroYCien(String porcen) {
        assertTrue(validador.validate(nuevoDTO(14000, porcen, (short) 1)).isEmpty());
    }

    @ParameterizedTest
    @ValueSource(strings = { "-0.01", "100.0001", "12.12345" })
    void porcen_deberiaRechazarFueraDeRangoOExcesoDeDecimales(String porcen) {
        assertUnicaViolacion(nuevoDTO(14000, porcen, (short) 1), "porcen");
    }

    @Test
    void porcen_deberiaSerializarseComoStringDecimal_yLasFechasComoIso() throws Exception {
        DimmDTO dto = new DimmDTO(13015, null, "Tabla12", "Porcentajes de iva", "4", "Iva 15%",
                new BigDecimal("15.0000"), (short) 1, LocalDate.of(2024, 4, 1), null, true);
        try (Jsonb jsonb = JsonbBuilder.create()) {
            String json = jsonb.toJson(dto);

            assertTrue(json.contains("\"porcen\":\"15\""), json);
            assertTrue(json.contains("\"desde\":\"2024-04-01\""), json);
        }
    }

    private void assertUnicaViolacion(DimmDTO dto, String campo) {
        Set<ConstraintViolation<DimmDTO>> violaciones = validador.validate(dto);

        assertEquals(1, violaciones.size());
        assertEquals(campo, violaciones.iterator().next().getPropertyPath().toString());
    }

    private DimmDTO nuevoDTO(Integer dimmId, String porcen, Short factor) {
        return new DimmDTO(dimmId, null, "Tabla12", "Porcentajes de iva", "4", "Iva 15%",
                new BigDecimal(porcen), factor, null, null, null);
    }
}
