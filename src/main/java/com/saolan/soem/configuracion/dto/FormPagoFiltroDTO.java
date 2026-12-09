package com.saolan.soem.configuracion.dto;

/**
 * Filtros opcionales de busqueda para el listado paginado de formas de pago.
 * Cualquier campo en {@code null} se ignora en el criterio. {@code descri}
 * busca por contenido; {@code modulo} y {@code tipo}, por igualdad (sin
 * distinguir mayusculas).
 */
public record FormPagoFiltroDTO(
        String descri,
        String modulo,
        String tipo,
        Boolean estado) {
}
