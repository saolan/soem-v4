package com.saolan.soem.configuracion.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

/**
 * Datos de un tipo de documento con su especializacion, para una sola
 * pantalla: los campos comunes de DOCUMENTO, el modulo y el bloque anidado
 * de la especializacion del modulo. Los demas bloques deben venir en
 * {@code null} (el Service lo valida). {@code CONTABILIDAD} no tiene bloque
 * propio.
 *
 * @param documentoId     identificador; ignorado en el cuerpo de POST/PUT
 * @param documentoSupeId documento superior opcional; debe existir y no
 *                        puede ser el mismo ni un descendiente
 * @param descri          unica sin distinguir mayusculas ({@code uq_documento_descri}, V18)
 * @param numero          numero del documento, mayor que cero
 * @param format          nombre del formato de impresion (reporte)
 * @param copias          copias a imprimir
 * @param factor          -1 (resta), 0 (no afecta) o 1 (suma) en inventario y caja
 * @param estado          de solo lectura; ignorado en POST/PUT (nace activo y
 *                        solo cambia con {@code DELETE} y {@code PUT /documentos/{id}/activar})
 * @param moduloId        parametro {@code Parametro-Modulos} (6350-6355, ver
 *                        {@code ModuloDocumento}); solo se elige en el alta,
 *                        y debe estar activo. En PUT debe coincidir con el
 *                        actual. En la respuesta es {@code null} si el
 *                        documento heredado no tiene especializacion
 * @param moduloDescri    descripcion del parametro del modulo; de solo
 *                        lectura, ignorada en POST/PUT
 * @param docuCaja        datos del modulo CAJA (6350)
 * @param docuEgre        datos del modulo EGRESO VENTAS (6352)
 * @param docuIngr        datos del modulo INGRESO COMPRAS (6353)
 * @param docuMoviEgre    datos del modulo CUENTAS POR COBRAR (6354)
 * @param docuMoviIngr    datos del modulo CUENTAS POR PAGAR (6355)
 */
public record DocumentoDTO(

        Integer documentoId,

        Integer documentoSupeId,

        @NotBlank(message = "La descripción es obligatoria")
        @Size(max = 100, message = "La descripción no puede superar los 100 caracteres")
        String descri,

        @NotNull(message = "El número es obligatorio")
        @Min(value = 1, message = "El número debe ser mayor que cero")
        Integer numero,

        @NotNull(message = "Indique si el documento se contabiliza")
        Boolean contab,

        @NotBlank(message = "El formato es obligatorio")
        @Size(max = 255, message = "El formato no puede superar los 255 caracteres")
        String format,

        @NotNull(message = "El número de copias es obligatorio")
        @PositiveOrZero(message = "El número de copias no puede ser negativo")
        Short copias,

        @NotNull(message = "Indique si el documento se envía por correo")
        Boolean enviaCorreo,

        @NotNull(message = "El factor es obligatorio")
        @Min(value = -1, message = "El factor debe ser -1, 0 o 1")
        @Max(value = 1, message = "El factor debe ser -1, 0 o 1")
        Short factor,

        Boolean estado,

        @NotNull(message = "El módulo del documento es obligatorio")
        Integer moduloId,

        String moduloDescri,

        @Valid
        DocuCajaDTO docuCaja,

        @Valid
        DocuEgreDTO docuEgre,

        @Valid
        DocuIngrDTO docuIngr,

        @Valid
        DocuMoviDTO docuMoviEgre,

        @Valid
        DocuMoviDTO docuMoviIngr) {
}
