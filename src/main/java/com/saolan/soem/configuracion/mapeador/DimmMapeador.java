package com.saolan.soem.configuracion.mapeador;

import org.mapstruct.BeanMapping;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingTarget;
import org.mapstruct.NullValuePropertyMappingStrategy;

import com.saolan.soem.configuracion.dto.DimmDTO;
import com.saolan.soem.configuracion.modelo.Dimm;

/**
 * Mapeo entidad/DTO de {@link Dimm}. A diferencia de los demas catalogos, el
 * identificador es manual y se toma del cuerpo en el alta; en la modificacion
 * lo fija la ruta. {@code tablaRefe} solo se toma en el alta (inmutable).
 * {@code estado} es de solo lectura y lo gestiona {@code DimmServicio}; la
 * relacion {@code dimmSupe} la resuelve y valida el Service a partir de
 * {@code dimmSupeId}.
 */
@Mapper(componentModel = "cdi")
public interface DimmMapeador {

    @Mapping(target = "dimmSupe", ignore = true)
    @Mapping(target = "estado", ignore = true)
    Dimm aDimm(DimmDTO dimmDTO);

    @Mapping(target = "dimmSupeId", source = "dimmSupe.dimmId")
    DimmDTO aDimmDTO(Dimm dimm);

    // PUT reemplaza el registro: un campo opcional en null se vacia (ver AGENTS.md, MAPSTRUCT).
    @BeanMapping(nullValuePropertyMappingStrategy = NullValuePropertyMappingStrategy.SET_TO_NULL)
    @Mapping(target = "dimmId", ignore = true)
    @Mapping(target = "tablaRefe", ignore = true)
    @Mapping(target = "dimmSupe", ignore = true)
    @Mapping(target = "estado", ignore = true)
    void actualizarEntidadDesdeDto(DimmDTO dimmDTO, @MappingTarget Dimm dimm);
}
