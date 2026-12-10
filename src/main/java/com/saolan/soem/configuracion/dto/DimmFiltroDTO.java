package com.saolan.soem.configuracion.dto;

/**
 * Filtros opcionales de busqueda para el listado paginado de DIMM. Cualquier
 * campo en {@code null} se ignora en el criterio. {@code tablaRefe} filtra por
 * igualdad; {@code codigo} y {@code descri}, por contenido (sin distinguir
 * mayusculas).
 */
public record DimmFiltroDTO(
        String tablaRefe,
        String codigo,
        String descri,
        Boolean estado) {
}
