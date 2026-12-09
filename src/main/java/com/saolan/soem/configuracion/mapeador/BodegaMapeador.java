package com.saolan.soem.configuracion.mapeador;

import org.mapstruct.BeanMapping;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingTarget;
import org.mapstruct.NullValuePropertyMappingStrategy;

import com.saolan.soem.configuracion.dto.BodegaDTO;
import com.saolan.soem.configuracion.modelo.Bodega;

/**
 * Mapeo entidad/DTO de {@link Bodega}. El identificador nunca se toma del
 * cuerpo de la peticion: lo asigna la base (alta) o la ruta (modificacion).
 * {@code estado} es de solo lectura en la API: se ignora en ambas
 * escrituras y lo gestiona {@code BodegaServicio} (alta, eliminar, activar).
 */
@Mapper(componentModel = "cdi")
public interface BodegaMapeador {

    @Mapping(target = "bodegaId", ignore = true)
    @Mapping(target = "estado", ignore = true)
    Bodega aBodega(BodegaDTO bodegaDTO);

    BodegaDTO aBodegaDTO(Bodega bodega);

    // PUT reemplaza el registro: un campo opcional en null se vacia (ver AGENTS.md, MAPSTRUCT).
    @BeanMapping(nullValuePropertyMappingStrategy = NullValuePropertyMappingStrategy.SET_TO_NULL)
    @Mapping(target = "bodegaId", ignore = true)
    @Mapping(target = "estado", ignore = true)
    void actualizarEntidadDesdeDto(BodegaDTO bodegaDTO, @MappingTarget Bodega bodega);
}
