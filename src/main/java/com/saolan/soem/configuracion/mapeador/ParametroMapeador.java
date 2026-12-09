package com.saolan.soem.configuracion.mapeador;

import org.mapstruct.BeanMapping;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingTarget;
import org.mapstruct.NullValuePropertyMappingStrategy;

import com.saolan.soem.configuracion.dto.ParametroDTO;
import com.saolan.soem.configuracion.modelo.Parametro;

/**
 * Mapeo entidad/DTO de {@link Parametro}. El identificador nunca se toma del
 * cuerpo de la peticion: lo asigna la base (alta) o la ruta (modificacion).
 * {@code estado} es de solo lectura en la API: se ignora en ambas
 * escrituras y lo gestiona {@code ParametroServicio} (alta, eliminar, activar).
 */
@Mapper(componentModel = "cdi")
public interface ParametroMapeador {

    @Mapping(target = "parametroId", ignore = true)
    @Mapping(target = "estado", ignore = true)
    Parametro aParametro(ParametroDTO parametroDTO);

    ParametroDTO aParametroDTO(Parametro parametro);

    // PUT reemplaza el registro: un campo opcional en null se vacia (ver AGENTS.md, MAPSTRUCT).
    @BeanMapping(nullValuePropertyMappingStrategy = NullValuePropertyMappingStrategy.SET_TO_NULL)
    @Mapping(target = "parametroId", ignore = true)
    @Mapping(target = "estado", ignore = true)
    void actualizarEntidadDesdeDto(ParametroDTO parametroDTO, @MappingTarget Parametro parametro);
}
