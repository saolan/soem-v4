package com.saolan.soem.caja.dto;

import com.saolan.soem.caja.modelo.TipoPeriferico;

/**
 * Filtros opcionales del listado paginado de perifericos. Cualquier campo en
 * {@code null} se ignora en el criterio.
 */
public record PerifericoFiltroDTO(
        String descri,
        TipoPeriferico tipo,
        Boolean estado) {
}
