package com.saolan.soem.configuracion.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Datos de una forma de pago/cobro.
 *
 * @param formPagoId identificador; ignorado en el cuerpo de POST/PUT
 * @param dimmId     forma de pago del SRI ({@code GET /dimms/combo?tablaRefe=Tabla13});
 *                   debe existir, estar activa y pertenecer a {@code Tabla13}
 * @param descri     unica dentro del mismo {@code modulo} (sin distinguir mayusculas)
 * @param refere     opcional; en blanco se guarda vacia ({@code null})
 * @param tipo       texto libre (p. ej. FP, CR, NC, AN, RR, RI)
 * @param tipo2      texto libre (p. ej. VN-CO, BA)
 * @param modulo     texto libre (p. ej. Compras, Cajas-Ventas)
 * @param estado     de solo lectura; ignorado en el cuerpo de POST/PUT (toda
 *                   forma de pago nace activa y solo cambia con {@code DELETE}
 *                   y {@code PUT /formas-pago/{id}/activar})
 */
public record FormPagoDTO(

        Integer formPagoId,

        @NotNull(message = "La forma de pago del SRI es obligatoria")
        Integer dimmId,

        @NotBlank(message = "La descripción es obligatoria")
        @Size(max = 100, message = "La descripción no puede superar los 100 caracteres")
        String descri,

        @Size(max = 32, message = "La referencia no puede superar los 32 caracteres")
        String refere,

        @NotBlank(message = "El tipo es obligatorio")
        @Size(max = 2, message = "El tipo no puede superar los 2 caracteres")
        String tipo,

        @NotBlank(message = "El tipo 2 es obligatorio")
        @Size(max = 6, message = "El tipo 2 no puede superar los 6 caracteres")
        String tipo2,

        @NotBlank(message = "El módulo es obligatorio")
        @Size(max = 15, message = "El módulo no puede superar los 15 caracteres")
        String modulo,

        Boolean estado) {
}
