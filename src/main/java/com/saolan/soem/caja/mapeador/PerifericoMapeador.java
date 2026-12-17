package com.saolan.soem.caja.mapeador;

import org.mapstruct.BeanMapping;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingTarget;
import org.mapstruct.NullValuePropertyMappingStrategy;

import com.saolan.soem.caja.dto.PerifericoDTO;
import com.saolan.soem.caja.modelo.Periferico;

/**
 * Mapeo entidad/DTO de {@link Periferico}. El identificador nunca se toma del
 * cuerpo: lo asigna la base (alta) o la ruta (modificacion). {@code estado}
 * es de solo lectura en la API y lo gestiona {@code PerifericoServicio}.
 */
@Mapper(componentModel = "cdi")
public interface PerifericoMapeador {

    @Mapping(target = "perifericoId", ignore = true)
    @Mapping(target = "estado", ignore = true)
    Periferico aPeriferico(PerifericoDTO perifericoDTO);

    PerifericoDTO aPerifericoDTO(Periferico periferico);

    // PUT reemplaza el registro: un campo opcional en null se vacia (ver AGENTS.md, MAPSTRUCT).
    @BeanMapping(nullValuePropertyMappingStrategy = NullValuePropertyMappingStrategy.SET_TO_NULL)
    @Mapping(target = "perifericoId", ignore = true)
    @Mapping(target = "estado", ignore = true)
    void actualizarEntidadDesdeDto(PerifericoDTO perifericoDTO, @MappingTarget Periferico periferico);
}
