package com.saolan.soem.seguridad.mapeador;

import org.mapstruct.BeanMapping;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingTarget;
import org.mapstruct.NullValuePropertyMappingStrategy;

import com.saolan.soem.seguridad.dto.PermisoDTO;
import com.saolan.soem.seguridad.modelo.Permiso;

/**
 * Mapeo entidad/DTO de {@link Permiso}.
 */
@Mapper(componentModel = "cdi")
public interface PermisoMapeador {

    @Mapping(target = "permisoId", ignore = true)
    Permiso aPermiso(PermisoDTO permisoDTO);

    PermisoDTO aPermisoDTO(Permiso permiso);

    // PUT reemplaza el registro: un campo opcional en null se vacia (ver AGENTS.md, MAPSTRUCT).
    // recurso y accion son inmutables tras crear (PermisoServicio rechaza el cambio).
    @BeanMapping(nullValuePropertyMappingStrategy = NullValuePropertyMappingStrategy.SET_TO_NULL)
    @Mapping(target = "permisoId", ignore = true)
    @Mapping(target = "recurso", ignore = true)
    @Mapping(target = "accion", ignore = true)
    void actualizarEntidadDesdeDto(PermisoDTO permisoDTO, @MappingTarget Permiso permiso);
}
