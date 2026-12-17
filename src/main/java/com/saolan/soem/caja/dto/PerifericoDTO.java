package com.saolan.soem.caja.dto;

import com.saolan.soem.caja.modelo.ControlFlujo;
import com.saolan.soem.caja.modelo.Paridad;
import com.saolan.soem.caja.modelo.TipoPeriferico;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/**
 * Datos de un periferico. Aqui se validan formatos y rangos; que campos son
 * obligatorios segun el {@code tipo} (y cuales se vacian por no aplicar) lo
 * decide {@code PerifericoServicio}.
 *
 * @param perifericoId identificador; ignorado en el cuerpo de POST/PUT
 * @param destino      nombre de la impresora en Windows o {@code ip:puerto}
 * @param ascii        comando enviado al dispositivo (p. ej. apertura del cajon)
 * @param estado       de solo lectura; ignorado en el cuerpo de POST/PUT (todo
 *                     periferico nace activo y solo cambia con {@code DELETE}
 *                     y {@code PUT /perifericos/{id}/activar})
 */
public record PerifericoDTO(

        Integer perifericoId,

        @NotBlank(message = "La descripción es obligatoria")
        @Size(max = 100, message = "La descripción no puede superar los 100 caracteres")
        String descri,

        @NotNull(message = "El tipo es obligatorio")
        TipoPeriferico tipo,

        @Size(max = 255, message = "El destino no puede superar los 255 caracteres")
        String destino,

        @Size(max = 6, message = "El puerto no puede superar los 6 caracteres")
        String puerto,

        @Size(max = 32, message = "El comando ASCII no puede superar los 32 caracteres")
        String ascii,

        @Positive(message = "La velocidad debe ser mayor que cero")
        Integer veloci,

        @Min(value = 5, message = "Los bits de datos deben estar entre 5 y 8")
        @Max(value = 8, message = "Los bits de datos deben estar entre 5 y 8")
        Short datos,

        Paridad parida,

        @Min(value = 1, message = "Los bits de parada deben ser 1 o 2")
        @Max(value = 2, message = "Los bits de parada deben ser 1 o 2")
        Short parada,

        ControlFlujo flujo,

        @Min(value = 1, message = "Los dígitos del peso deben estar entre 1 y 12")
        @Max(value = 12, message = "Los dígitos del peso deben estar entre 1 y 12")
        Short digitoPeso,

        @Min(value = 1, message = "Los dígitos del código deben estar entre 1 y 12")
        @Max(value = 12, message = "Los dígitos del código deben estar entre 1 y 12")
        Short digitoCodi,

        @Positive(message = "El factor de división debe ser mayor que cero")
        Integer factorDivi,

        Boolean estado) {
}
