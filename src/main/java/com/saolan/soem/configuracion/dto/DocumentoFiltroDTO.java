package com.saolan.soem.configuracion.dto;

/**
 * Filtros opcionales del listado paginado de documentos. Un campo en
 * {@code null} se ignora. {@code descri} filtra por contenido (sin distinguir
 * mayusculas); {@code moduloId}, por el modulo (parametro
 * {@code Parametro-Modulos}).
 */
public record DocumentoFiltroDTO(
        String descri,
        Integer moduloId,
        Boolean estado) {
}
