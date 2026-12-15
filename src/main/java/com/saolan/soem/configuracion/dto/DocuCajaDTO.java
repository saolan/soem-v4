package com.saolan.soem.configuracion.dto;

import jakarta.validation.constraints.NotNull;

/**
 * Datos propios de un documento de caja (DOCU_CAJA).
 *
 * @param abreCaja si el documento abre la sesion de caja
 */
public record DocuCajaDTO(

        @NotNull(message = "Indique si el documento abre la caja")
        Boolean abreCaja) {
}
