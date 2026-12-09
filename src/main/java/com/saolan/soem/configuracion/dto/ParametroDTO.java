package com.saolan.soem.configuracion.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Datos de un parametro generico de seleccion.
 *
 * @param parametroId identificador; ignorado en el cuerpo de POST/PUT
 * @param codigo      agrupa los valores de un mismo parametro; puede
 *                    repetirse, pero no con la misma descripcion
 * @param estado      de solo lectura; ignorado en el cuerpo de POST/PUT (todo
 *                    parametro nace activo y solo cambia con {@code DELETE} y
 *                    {@code PUT /parametros/{id}/activar})
 */
public record ParametroDTO(

        Integer parametroId,

        @NotBlank(message = "El código es obligatorio")
        @Size(max = 32, message = "El código no puede superar los 32 caracteres")
        String codigo,

        @NotBlank(message = "La descripción es obligatoria")
        @Size(max = 100, message = "La descripción no puede superar los 100 caracteres")
        String descri,

        Boolean estado) {
}
