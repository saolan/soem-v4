package com.saolan.soem.seguridad.dto;

import java.math.BigDecimal;

import com.saolan.soem.compartido.dto.DecimalTextoAdaptador;
import com.saolan.soem.compartido.seguridad.Accion;

import jakarta.json.bind.annotation.JsonbTypeAdapter;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Permiso puntual del catalogo: la combinacion {@code recurso}+{@code accion}
 * es la que valida {@code FiltroAutorizacion} contra el claim del JWT. Ambos
 * campos se fijan al crear y no pueden cambiar despues (lo valida
 * {@code PermisoServicio}): cambiarlos redirigiria en silencio las
 * asignaciones de {@code rol_perm} a otro permiso.
 *
 * @param permisoId identificador; ignorado en el cuerpo de POST/PUT
 * @param recurso   recurso de {@code @RequierePermiso} en kebab-case
 *                  minusculas (p. ej. {@code caja-crud}); el filtro compara
 *                  {@code recurso:accion} en minusculas
 * @param valor     campo heredado del esquema original sin semantica
 *                  definida para este modelo; opcional
 */
public record PermisoDTO(

        Integer permisoId,

        @NotBlank(message = "La descripción es obligatoria")
        @Size(max = 100, message = "La descripción no puede superar los 100 caracteres")
        String descri,

        @NotBlank(message = "El recurso es obligatorio")
        @Size(max = 100, message = "El recurso no puede superar los 100 caracteres")
        @Pattern(regexp = "^[a-z0-9]+(-[a-z0-9]+)*$",
                message = "El recurso solo admite minúsculas y números separados por '-'")
        String recurso,

        @NotNull(message = "La acción es obligatoria")
        Accion accion,

        @Digits(integer = 4, fraction = 2, message = "El valor admite hasta 4 enteros y 2 decimales")
        @JsonbTypeAdapter(DecimalTextoAdaptador.class)
        BigDecimal valor) {
}
