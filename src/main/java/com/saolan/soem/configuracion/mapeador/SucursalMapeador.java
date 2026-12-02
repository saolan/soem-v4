package com.saolan.soem.configuracion.mapeador;

import org.mapstruct.BeanMapping;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingTarget;
import org.mapstruct.NullValuePropertyMappingStrategy;

import com.saolan.soem.configuracion.dto.SucursalDTO;
import com.saolan.soem.configuracion.modelo.Sucursal;

/**
 * Mapeo entidad/DTO de {@link Sucursal}. Las composiciones
 * {@code certificadoEmisor}, {@code bodegas} y {@code precios} no forman parte de
 * {@link SucursalDTO} (se administran como sub-recursos propios, ver
 * {@code SucursalServicio}); se
 * ignora explicitamente en ambas direcciones DTO -&gt; entidad para que
 * MapStruct no reporte "unmapped target property", ya que la entidad
 * {@link Sucursal} si tiene ese campo.
 * <p>
 * {@code estado} es de solo lectura en la API: se ignora en ambas
 * direcciones DTO -&gt; entidad para que el permiso {@code modificar} no
 * permita desactivar (o reactivar) una sucursal; solo cambia mediante
 * {@code DELETE} y {@code /activar}, protegidos con {@code eliminar}.
 */
@Mapper(componentModel = "cdi")
public interface SucursalMapeador {

    @Mapping(target = "sucursalId", ignore = true)
    @Mapping(target = "estado", ignore = true)
    @Mapping(target = "certificadoEmisor", ignore = true)
    @Mapping(target = "bodegas", ignore = true)
    @Mapping(target = "precios", ignore = true)
    Sucursal aSucursal(SucursalDTO sucursalDTO);

    SucursalDTO aSucursalDTO(Sucursal sucursal);

    // PUT reemplaza el registro: un campo opcional en null se vacia (ver AGENTS.md, MAPSTRUCT).
    @BeanMapping(nullValuePropertyMappingStrategy = NullValuePropertyMappingStrategy.SET_TO_NULL)
    @Mapping(target = "sucursalId", ignore = true)
    @Mapping(target = "estado", ignore = true)
    @Mapping(target = "certificadoEmisor", ignore = true)
    @Mapping(target = "bodegas", ignore = true)
    @Mapping(target = "precios", ignore = true)
    void actualizarEntidadDesdeDto(SucursalDTO sucursalDTO, @MappingTarget Sucursal sucursal);
}
