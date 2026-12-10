package com.saolan.soem.configuracion.mapeador;

import org.mapstruct.BeanMapping;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingTarget;
import org.mapstruct.NullValuePropertyMappingStrategy;

import com.saolan.soem.configuracion.dto.FormPagoDTO;
import com.saolan.soem.configuracion.modelo.FormPago;

/**
 * Mapeo entidad/DTO de {@link FormPago}. El identificador nunca se toma del
 * cuerpo de la peticion: lo asigna la base (alta) o la ruta (modificacion).
 * {@code estado} es de solo lectura en la API y lo gestiona
 * {@code FormPagoServicio} (alta, eliminar, activar). La relacion
 * {@code dimm} tampoco se mapea desde el DTO: el Service la resuelve y valida
 * a partir de {@code dimmId}.
 */
@Mapper(componentModel = "cdi")
public interface FormPagoMapeador {

    @Mapping(target = "formPagoId", ignore = true)
    @Mapping(target = "dimm", ignore = true)
    @Mapping(target = "estado", ignore = true)
    FormPago aFormPago(FormPagoDTO formPagoDTO);

    @Mapping(target = "dimmId", source = "dimm.dimmId")
    FormPagoDTO aFormPagoDTO(FormPago formPago);

    // PUT reemplaza el registro: un campo opcional en null se vacia (ver AGENTS.md, MAPSTRUCT).
    @BeanMapping(nullValuePropertyMappingStrategy = NullValuePropertyMappingStrategy.SET_TO_NULL)
    @Mapping(target = "formPagoId", ignore = true)
    @Mapping(target = "dimm", ignore = true)
    @Mapping(target = "estado", ignore = true)
    void actualizarEntidadDesdeDto(FormPagoDTO formPagoDTO, @MappingTarget FormPago formPago);
}
