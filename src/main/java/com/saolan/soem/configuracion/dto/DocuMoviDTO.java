package com.saolan.soem.configuracion.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

/**
 * Datos propios de un documento de movimiento de ingreso (DOCU_MOVI_INGR) o
 * de egreso (DOCU_MOVI_EGRE): ambas tablas solo tienen {@code tipo}.
 *
 * @param tipo PAGO-COBRO, ANTICIPO o DEPOSITO ({@link DocumentoDominios#TIPO_MOVIMIENTO})
 */
public record DocuMoviDTO(

        @NotBlank(message = "El tipo de movimiento es obligatorio")
        @Pattern(regexp = DocumentoDominios.TIPO_MOVIMIENTO, message = DocumentoDominios.MENSAJE_TIPO_MOVIMIENTO)
        String tipo) {
}
