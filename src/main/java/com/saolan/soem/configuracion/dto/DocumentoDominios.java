package com.saolan.soem.configuracion.dto;

import java.util.List;

import com.saolan.soem.compartido.dto.ComboTextoDTO;

/**
 * Listas fijas de valores de los documentos. Cada lista se publica con sus
 * etiquetas en {@code GET /documentos/catalogos} y se valida con la expresion
 * regular correspondiente en {@code @Pattern} (una anotacion exige una
 * constante, por eso la expresion se escribe aparte; {@code DocumentoDTOTest}
 * comprueba que ambas coincidan). Coinciden tambien con los CHECK de V18: si
 * cambian, cambiar los tres.
 */
public final class DocumentoDominios {

    /** Tipo de comprobante electronico (DOCU_EGRE/DOCU_INGR.docume_elec). */
    public static final String DOCUME_ELEC =
            "Ninguno|Factura|NotaCredito|NotaDebito|ComprobanteRetencion|GuiaRemision|LiquidacionCompra";

    public static final String MENSAJE_DOCUME_ELEC = "El tipo de documento electrónico debe ser Ninguno, Factura, "
            + "NotaCredito, NotaDebito, ComprobanteRetencion, GuiaRemision o LiquidacionCompra";

    public static final List<ComboTextoDTO> OPCIONES_DOCUME_ELEC = List.of(
            new ComboTextoDTO("Ninguno", "No es electrónico"),
            new ComboTextoDTO("Factura", "Factura"),
            new ComboTextoDTO("NotaCredito", "Nota de crédito"),
            new ComboTextoDTO("NotaDebito", "Nota de débito"),
            new ComboTextoDTO("ComprobanteRetencion", "Comprobante de retención"),
            new ComboTextoDTO("GuiaRemision", "Guía de remisión"),
            new ComboTextoDTO("LiquidacionCompra", "Liquidación de compra"));

    /** Forma de la retencion que genera una compra (DOCU_INGR.tipo_rete). */
    public static final String TIPO_RETE = "Ninguna|Fisica|Electronica";

    public static final String MENSAJE_TIPO_RETE = "El tipo de retención debe ser Ninguna, Fisica o Electronica";

    public static final List<ComboTextoDTO> OPCIONES_TIPO_RETE = List.of(
            new ComboTextoDTO("Ninguna", "Sin retención"),
            new ComboTextoDTO("Fisica", "Física"),
            new ComboTextoDTO("Electronica", "Electrónica"));

    /** Tipo de movimiento (DOCU_MOVI_EGRE/DOCU_MOVI_INGR.tipo). */
    public static final String TIPO_MOVIMIENTO = "PAGO-COBRO|ANTICIPO|DEPOSITO";

    public static final String MENSAJE_TIPO_MOVIMIENTO =
            "El tipo de movimiento debe ser PAGO-COBRO, ANTICIPO o DEPOSITO";

    public static final List<ComboTextoDTO> OPCIONES_TIPO_MOVIMIENTO = List.of(
            new ComboTextoDTO("PAGO-COBRO", "Pago / cobro"),
            new ComboTextoDTO("ANTICIPO", "Anticipo"),
            new ComboTextoDTO("DEPOSITO", "Depósito"));

    private DocumentoDominios() {
    }
}
