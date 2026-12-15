package com.saolan.soem.configuracion.dto;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import org.hibernate.validator.messageinterpolation.ParameterMessageInterpolator;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import com.saolan.soem.compartido.dto.ComboTextoDTO;
import com.saolan.soem.configuracion.modelo.ModuloDocumento;

import jakarta.json.bind.Jsonb;
import jakarta.json.bind.JsonbBuilder;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;

/**
 * Restricciones de Bean Validation de {@link DocumentoDTO} y de sus bloques
 * anidados: modulo, factor, numero y listas fijas ({@code documeElec},
 * {@code tipoRete}, tipo de movimiento). Los errores de un bloque se
 * informan con la ruta anidada ({@code docuEgre.documeElec}).
 */
class DocumentoDTOTest {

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
    void opcionesDeLasListasFijas_deberianCoincidirConLasExpresionesDeValidacion() {
        assertEquals(DocumentoDominios.DOCUME_ELEC, valores(DocumentoDominios.OPCIONES_DOCUME_ELEC));
        assertEquals(DocumentoDominios.TIPO_RETE, valores(DocumentoDominios.OPCIONES_TIPO_RETE));
        assertEquals(DocumentoDominios.TIPO_MOVIMIENTO, valores(DocumentoDominios.OPCIONES_TIPO_MOVIMIENTO));
    }

    @Test
    void dtoDeEgreso_deberiaSerValido() {
        assertTrue(validador.validate(conEgreso(egreso("Factura"))).isEmpty());
    }

    @Test
    void dtoDeTransaccion_sinBloques_deberiaSerValido() {
        assertTrue(validador.validate(comun(ModuloDocumento.CONTABILIDAD, (short) 1, 1)).isEmpty());
    }

    @Test
    void moduloId_deberiaSerObligatorio() {
        assertUnicaViolacion(comun(null, (short) 1, 1), "moduloId");
    }

    @ParameterizedTest
    @ValueSource(shorts = { -2, 2 })
    void factor_deberiaRechazarValoresFueraDeMenosUnoYUno(short factor) {
        assertUnicaViolacion(comun(ModuloDocumento.CONTABILIDAD, factor, 1), "factor");
    }

    @Test
    void numero_deberiaRechazarCero() {
        assertUnicaViolacion(comun(ModuloDocumento.CONTABILIDAD, (short) 0, 0), "numero");
    }

    @ParameterizedTest
    @ValueSource(strings = { "Ninguno", "Factura", "NotaCredito", "NotaDebito", "ComprobanteRetencion",
            "GuiaRemision", "LiquidacionCompra" })
    void documeElec_deberiaAceptarLaListaFija(String documeElec) {
        assertTrue(validador.validate(conEgreso(egreso(documeElec))).isEmpty());
    }

    @ParameterizedTest
    @ValueSource(strings = { "Liquidacion", "factura", "Retencion" })
    void documeElec_deberiaRechazarValoresFueraDeLaLista(String documeElec) {
        assertUnicaViolacion(conEgreso(egreso(documeElec)), "docuEgre.documeElec");
    }

    @ParameterizedTest
    @ValueSource(strings = { "Ninguna", "Fisica", "Electronica" })
    void tipoRete_deberiaAceptarLaListaFija(String tipoRete) {
        assertTrue(validador.validate(conIngreso(ingreso(tipoRete))).isEmpty());
    }

    @Test
    void tipoRete_deberiaRechazarValoresFueraDeLaLista() {
        assertUnicaViolacion(conIngreso(ingreso("Renta")), "docuIngr.tipoRete");
    }

    @ParameterizedTest
    @ValueSource(strings = { "PAGO-COBRO", "ANTICIPO", "DEPOSITO" })
    void tipoMovimiento_deberiaAceptarLaListaFija(String tipo) {
        assertTrue(validador.validate(conMovimientoEgreso(new DocuMoviDTO(tipo))).isEmpty());
    }

    @Test
    void tipoMovimiento_deberiaRechazarValoresFueraDeLaLista() {
        assertUnicaViolacion(conMovimientoEgreso(new DocuMoviDTO("PAGO")), "docuMoviEgre.tipo");
    }

    @Test
    void json_deberiaOmitirLosBloquesNulos_yEnviarElModuloPorId() throws Exception {
        try (Jsonb jsonb = JsonbBuilder.create()) {
            String json = jsonb.toJson(conMovimientoEgreso(new DocuMoviDTO("ANTICIPO")));

            assertTrue(json.contains("\"moduloId\":6354"), json);
            assertTrue(json.contains("\"docuMoviEgre\":{\"tipo\":\"ANTICIPO\"}"), json);
            assertTrue(!json.contains("docuEgre"), json);
        }
    }

    private String valores(List<ComboTextoDTO> opciones) {
        return opciones.stream().map(ComboTextoDTO::valor).collect(Collectors.joining("|"));
    }

    private <T> void assertUnicaViolacion(T dto, String campo) {
        Set<ConstraintViolation<T>> violaciones = validador.validate(dto);

        assertEquals(1, violaciones.size(), violaciones.toString());
        assertEquals(campo, violaciones.iterator().next().getPropertyPath().toString());
    }

    private DocumentoDTO comun(Integer moduloId, short factor, int numero) {
        return new DocumentoDTO(null, null, "CN-Diario", numero, false, "formatoCompIngreso", (short) 1, false,
                factor, null, moduloId, null, null, null, null, null, null);
    }

    private DocumentoDTO conEgreso(DocuEgreDTO egreso) {
        return new DocumentoDTO(null, null, "VN-Factura", 1, false, "rideFactura", (short) 1, false, (short) -1,
                null, ModuloDocumento.EGRESO_VENTAS, null, null, egreso, null, null, null);
    }

    private DocumentoDTO conIngreso(DocuIngrDTO ingreso) {
        return new DocumentoDTO(null, null, "CM-Factura", 1, false, "ingresoFormato1", (short) 1, false, (short) 1,
                null, ModuloDocumento.INGRESO_COMPRAS, null, null, null, ingreso, null, null);
    }

    private DocumentoDTO conMovimientoEgreso(DocuMoviDTO movimiento) {
        return new DocumentoDTO(null, null, "CC-Anticipo", 1, false, "formatoCobro", (short) 1, false, (short) 1,
                null, ModuloDocumento.CUENTAS_POR_COBRAR, null, null, null, null, movimiento, null);
    }

    private DocuEgreDTO egreso(String documeElec) {
        return new DocuEgreDTO(5000, "18", (short) 100, true, true, true, true, documeElec, "1", "1",
                "rideFactura", null, false);
    }

    private DocuIngrDTO ingreso(String tipoRete) {
        return new DocuIngrDTO(5000, "01", false, true, true, true, "Ninguno", "1", "1", tipoRete, "07",
                "ingresoFormato1");
    }
}
