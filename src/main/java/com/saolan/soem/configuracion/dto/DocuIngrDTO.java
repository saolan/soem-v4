package com.saolan.soem.configuracion.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Datos propios de un documento de ingreso/compra (DOCU_INGR).
 *
 * @param dimmId             tipo de comprobante del SRI: DIMM activo de {@code Tabla4}
 * @param tipoComp           codigo activo de {@code Tabla4} que se informa en el anexo
 * @param documeElec         tipo de comprobante electronico ({@link DocumentoDominios#DOCUME_ELEC})
 * @param ambien             codigo de {@code DocuElecT2} (1 pruebas, 2 produccion)
 * @param tipoEmis           codigo de {@code DocuElecT1} (1 normal)
 * @param tipoRete           Ninguna, Fisica o Electronica
 * @param codigoTipoCompRete codigo activo de {@code Tabla4} de la retencion (p. ej. '07')
 * @param forma2             formato de impresion alternativo
 */
public record DocuIngrDTO(

        @NotNull(message = "El tipo de comprobante del SRI es obligatorio")
        Integer dimmId,

        @NotBlank(message = "El código de tipo de comprobante es obligatorio")
        @Size(max = 4, message = "El código de tipo de comprobante no puede superar los 4 caracteres")
        String tipoComp,

        @NotNull(message = "Indique si el documento afecta el costo")
        Boolean afectaCost,

        @NotNull(message = "Indique si el documento genera anexo")
        Boolean generaAnex,

        @NotNull(message = "Indique si el documento genera cuenta por pagar")
        Boolean generaCxp,

        @NotNull(message = "Indique si el documento genera impuestos")
        Boolean generaImpu,

        @NotBlank(message = "El tipo de documento electrónico es obligatorio")
        @Pattern(regexp = DocumentoDominios.DOCUME_ELEC, message = DocumentoDominios.MENSAJE_DOCUME_ELEC)
        String documeElec,

        @NotBlank(message = "El ambiente es obligatorio")
        @Size(max = 1, message = "El ambiente debe tener un carácter")
        String ambien,

        @NotBlank(message = "El tipo de emisión es obligatorio")
        @Size(max = 1, message = "El tipo de emisión debe tener un carácter")
        String tipoEmis,

        @NotBlank(message = "El tipo de retención es obligatorio")
        @Pattern(regexp = DocumentoDominios.TIPO_RETE, message = DocumentoDominios.MENSAJE_TIPO_RETE)
        String tipoRete,

        @NotBlank(message = "El código de comprobante de retención es obligatorio")
        @Size(max = 32, message = "El código de comprobante de retención no puede superar los 32 caracteres")
        String codigoTipoCompRete,

        @NotBlank(message = "El formato alternativo es obligatorio")
        @Size(max = 255, message = "El formato alternativo no puede superar los 255 caracteres")
        String forma2) {
}
