package com.saolan.soem.configuracion.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

import com.saolan.soem.compartido.dto.DecimalTextoAdaptador;

import jakarta.json.bind.annotation.JsonbTypeAdapter;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/**
 * Datos de un registro de DIMM (tablas de referencia del SRI).
 *
 * @param dimmId     identificador manual, obligatorio en el alta (respeta los
 *                   rangos por tabla); en PUT se toma de la ruta
 * @param dimmSupeId registro superior opcional; debe existir y no puede ser
 *                   el mismo ni un descendiente
 * @param tablaRefe  tabla de referencia (p. ej. {@code Tabla13}); solo se
 *                   toma en el alta, se ignora en PUT (inmutable)
 * @param porcen     porcentaje entre 0 y 100, hasta 4 decimales; viaja como
 *                   string decimal en el JSON ({@code "15"})
 * @param factor     -1 (retencion), 0 o 1 (impuesto)
 * @param desde      inicio de vigencia opcional ({@code yyyy-MM-dd})
 * @param hasta      fin de vigencia opcional; no anterior a {@code desde}
 * @param estado     de solo lectura; ignorado en el cuerpo de POST/PUT (todo
 *                   registro nace activo y solo cambia con {@code DELETE} y
 *                   {@code PUT /dimms/{id}/activar})
 */
public record DimmDTO(

        @NotNull(message = "El identificador es obligatorio")
        @Positive(message = "El identificador debe ser mayor que cero")
        Integer dimmId,

        Integer dimmSupeId,

        @NotBlank(message = "La tabla de referencia es obligatoria")
        @Size(max = 32, message = "La tabla de referencia no puede superar los 32 caracteres")
        String tablaRefe,

        @NotBlank(message = "La descripción de la tabla es obligatoria")
        @Size(max = 100, message = "La descripción de la tabla no puede superar los 100 caracteres")
        String tablaDesc,

        @NotBlank(message = "El código es obligatorio")
        @Size(max = 32, message = "El código no puede superar los 32 caracteres")
        String codigo,

        @NotBlank(message = "La descripción es obligatoria")
        @Size(max = 255, message = "La descripción no puede superar los 255 caracteres")
        String descri,

        @NotNull(message = "El porcentaje es obligatorio")
        @DecimalMin(value = "0", message = "El porcentaje no puede ser negativo")
        @DecimalMax(value = "100", message = "El porcentaje no puede superar 100")
        @Digits(integer = 4, fraction = 4, message = "El porcentaje admite hasta 4 decimales")
        @JsonbTypeAdapter(DecimalTextoAdaptador.class)
        BigDecimal porcen,

        @NotNull(message = "El factor es obligatorio")
        @Min(value = -1, message = "El factor debe ser -1, 0 o 1")
        @Max(value = 1, message = "El factor debe ser -1, 0 o 1")
        Short factor,

        LocalDate desde,

        LocalDate hasta,

        Boolean estado) {
}
