package com.saolan.soem.configuracion.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/**
 * Datos propios de un documento de egreso/venta (DOCU_EGRE).
 *
 * @param dimmId     tipo de comprobante del SRI: DIMM activo de {@code Tabla4}
 *                   ({@code tiposComprobante} de {@code GET /documentos/catalogos})
 * @param tipoComp   codigo activo de {@code Tabla4} que se informa en el anexo
 * @param maximoRegi maximo de lineas de detalle por comprobante
 * @param documeElec tipo de comprobante electronico ({@link DocumentoDominios#DOCUME_ELEC})
 * @param ambien     codigo de {@code DocuElecT2} (1 pruebas, 2 produccion)
 * @param tipoEmis   codigo de {@code DocuElecT1} (1 normal)
 * @param forma2     formato de impresion alternativo, opcional
 * @param impresDesc nombre de la impresora, opcional
 */
public record DocuEgreDTO(

        @NotNull(message = "El tipo de comprobante del SRI es obligatorio")
        Integer dimmId,

        @NotBlank(message = "El código de tipo de comprobante es obligatorio")
        @Size(max = 4, message = "El código de tipo de comprobante no puede superar los 4 caracteres")
        String tipoComp,

        @NotNull(message = "El máximo de registros es obligatorio")
        @Positive(message = "El máximo de registros debe ser mayor que cero")
        Short maximoRegi,

        @NotNull(message = "Indique si el documento genera anexo")
        Boolean generaAnex,

        @NotNull(message = "Indique si el documento genera cuenta por cobrar")
        Boolean generaCxc,

        @NotNull(message = "Indique si el documento genera impuestos")
        Boolean generaImpu,

        @NotNull(message = "Indique si el documento afecta la caja")
        Boolean afectaCaja,

        @NotBlank(message = "El tipo de documento electrónico es obligatorio")
        @Pattern(regexp = DocumentoDominios.DOCUME_ELEC, message = DocumentoDominios.MENSAJE_DOCUME_ELEC)
        String documeElec,

        @NotBlank(message = "El ambiente es obligatorio")
        @Size(max = 1, message = "El ambiente debe tener un carácter")
        String ambien,

        @NotBlank(message = "El tipo de emisión es obligatorio")
        @Size(max = 1, message = "El tipo de emisión debe tener un carácter")
        String tipoEmis,

        @Size(max = 255, message = "El formato alternativo no puede superar los 255 caracteres")
        String forma2,

        @Size(max = 100, message = "La impresora no puede superar los 100 caracteres")
        String impresDesc,

        @NotNull(message = "Indique si se imprime directamente")
        Boolean imprimDire) {
}
