package com.saolan.soem.configuracion.mapeador;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

import org.mapstruct.BeanMapping;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingTarget;
import org.mapstruct.NullValuePropertyMappingStrategy;

import com.saolan.soem.configuracion.dto.DocuCajaDTO;
import com.saolan.soem.configuracion.dto.DocuEgreDTO;
import com.saolan.soem.configuracion.dto.DocuIngrDTO;
import com.saolan.soem.configuracion.dto.DocuMoviDTO;
import com.saolan.soem.configuracion.dto.DocumentoDTO;
import com.saolan.soem.configuracion.modelo.DocuCaja;
import com.saolan.soem.configuracion.modelo.DocuEgre;
import com.saolan.soem.configuracion.modelo.DocuIngr;
import com.saolan.soem.configuracion.modelo.DocuMoviEgre;
import com.saolan.soem.configuracion.modelo.DocuMoviIngr;
import com.saolan.soem.configuracion.modelo.Documento;

/**
 * Mapeo entidad/DTO de {@link Documento} y sus especializaciones.
 * <p>
 * Salida: los campos comunes, el {@code moduloId} de la subclase
 * ({@link Documento#getModuloId()}), la descripcion del parametro del modulo
 * y solo el bloque anidado de esa subclase.
 * <p>
 * Entrada: el Service instancia la subclase segun el modulo y aplica
 * {@link #actualizarComunes} y el metodo del subtipo. El identificador,
 * {@code estado} y las relaciones {@code modulo} y {@code dimm} nunca se toman
 * del DTO: los gestiona {@code DocumentoServicio}. PUT reemplaza el registro: un campo
 * opcional en {@code null} se vacia (ver AGENTS.md, MAPSTRUCT).
 */
@Mapper(componentModel = "cdi")
public interface DocumentoMapeador {

    @Mapping(target = "moduloDescri", source = "modulo.descri")
    @Mapping(target = "docuCaja", expression = "java(documento instanceof DocuCaja caja ? aDocuCajaDTO(caja) : null)")
    @Mapping(target = "docuEgre", expression = "java(documento instanceof DocuEgre egre ? aDocuEgreDTO(egre) : null)")
    @Mapping(target = "docuIngr", expression = "java(documento instanceof DocuIngr ingr ? aDocuIngrDTO(ingr) : null)")
    @Mapping(target = "docuMoviEgre",
            expression = "java(documento instanceof DocuMoviEgre moviEgre ? aDocuMoviDTO(moviEgre) : null)")
    @Mapping(target = "docuMoviIngr",
            expression = "java(documento instanceof DocuMoviIngr moviIngr ? aDocuMoviDTO(moviIngr) : null)")
    DocumentoDTO aDocumentoDTO(Documento documento);

    DocuCajaDTO aDocuCajaDTO(DocuCaja docuCaja);

    @Mapping(target = "dimmId", source = "dimm.dimmId")
    DocuEgreDTO aDocuEgreDTO(DocuEgre docuEgre);

    @Mapping(target = "dimmId", source = "dimm.dimmId")
    DocuIngrDTO aDocuIngrDTO(DocuIngr docuIngr);

    DocuMoviDTO aDocuMoviDTO(DocuMoviEgre docuMoviEgre);

    DocuMoviDTO aDocuMoviDTO(DocuMoviIngr docuMoviIngr);

    /** Campos de DOCUMENTO; sirve para cualquier subclase. */
    @BeanMapping(nullValuePropertyMappingStrategy = NullValuePropertyMappingStrategy.SET_TO_NULL)
    @Mapping(target = "documentoId", ignore = true)
    @Mapping(target = "estado", ignore = true)
    @Mapping(target = "modulo", ignore = true)
    void actualizarComunes(DocumentoDTO documentoDTO, @MappingTarget Documento documento);

    @BeanMapping(nullValuePropertyMappingStrategy = NullValuePropertyMappingStrategy.SET_TO_NULL)
    @IgnorarCamposComunes
    void actualizarDocuCaja(DocuCajaDTO docuCajaDTO, @MappingTarget DocuCaja docuCaja);

    @BeanMapping(nullValuePropertyMappingStrategy = NullValuePropertyMappingStrategy.SET_TO_NULL)
    @IgnorarCamposComunes
    @Mapping(target = "dimm", ignore = true)
    void actualizarDocuEgre(DocuEgreDTO docuEgreDTO, @MappingTarget DocuEgre docuEgre);

    @BeanMapping(nullValuePropertyMappingStrategy = NullValuePropertyMappingStrategy.SET_TO_NULL)
    @IgnorarCamposComunes
    @Mapping(target = "dimm", ignore = true)
    void actualizarDocuIngr(DocuIngrDTO docuIngrDTO, @MappingTarget DocuIngr docuIngr);

    @BeanMapping(nullValuePropertyMappingStrategy = NullValuePropertyMappingStrategy.SET_TO_NULL)
    @IgnorarCamposComunes
    void actualizarDocuMoviEgre(DocuMoviDTO docuMoviDTO, @MappingTarget DocuMoviEgre docuMoviEgre);

    @BeanMapping(nullValuePropertyMappingStrategy = NullValuePropertyMappingStrategy.SET_TO_NULL)
    @IgnorarCamposComunes
    void actualizarDocuMoviIngr(DocuMoviDTO docuMoviDTO, @MappingTarget DocuMoviIngr docuMoviIngr);

    /**
     * Los metodos de un subtipo solo escriben sus columnas propias: los campos
     * heredados de DOCUMENTO los escribe {@link #actualizarComunes}.
     */
    @Retention(RetentionPolicy.CLASS)
    @Target(ElementType.METHOD)
    @Mapping(target = "documentoId", ignore = true)
    @Mapping(target = "documentoSupeId", ignore = true)
    @Mapping(target = "descri", ignore = true)
    @Mapping(target = "numero", ignore = true)
    @Mapping(target = "contab", ignore = true)
    @Mapping(target = "format", ignore = true)
    @Mapping(target = "copias", ignore = true)
    @Mapping(target = "enviaCorreo", ignore = true)
    @Mapping(target = "factor", ignore = true)
    @Mapping(target = "estado", ignore = true)
    @Mapping(target = "modulo", ignore = true)
    @interface IgnorarCamposComunes {
    }
}
