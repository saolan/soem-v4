package com.saolan.soem.configuracion.servicio;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import com.saolan.soem.compartido.dto.ComboDTO;
import com.saolan.soem.compartido.dto.ErrorCampo;
import com.saolan.soem.compartido.dto.ParametrosBusqueda;
import com.saolan.soem.compartido.excepcion.ExcepcionConflicto;
import com.saolan.soem.compartido.excepcion.ExcepcionNoEncontrado;
import com.saolan.soem.compartido.excepcion.ExcepcionValidacion;
import com.saolan.soem.configuracion.dto.DimmDTO;
import com.saolan.soem.configuracion.dto.DimmFiltroDTO;
import com.saolan.soem.configuracion.dto.TablaDimmDTO;
import com.saolan.soem.configuracion.mapeador.DimmMapeador;
import com.saolan.soem.configuracion.modelo.Dimm;
import com.saolan.soem.configuracion.repositorio.DimmRepositorio;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

/**
 * Reglas de negocio del catalogo {@link Dimm}:
 * <ul>
 * <li>{@code dimmId} manual: obligatorio en el alta y sin repetirse (409).</li>
 * <li>{@code tablaRefe} solo se toma en el alta (inmutable: otras tablas
 * validan el catalogo al que pertenece el registro).</li>
 * <li>{@code codigo} unico dentro de su {@code tablaRefe} entre los registros
 * activos (sin distinguir mayusculas; indice parcial V17). Los inactivos
 * pueden repetirlo, como los dos codigos '52' de Tabla4; activar uno que
 * choca responde 409.</li>
 * <li>{@code desde} no posterior a {@code hasta}. {@code dimmSupeId}, si
 * viene, debe existir y no puede ser el propio registro ni un descendiente
 * (evita ciclos).</li>
 * <li>Textos sin espacios en los extremos. Nace activo; {@code estado} solo
 * cambia con {@link #eliminar(Integer)} y {@link #activar(Integer)}, sin
 * efectos sobre las tablas que referencian a DIMM.</li>
 * </ul>
 */
@ApplicationScoped
public class DimmServicio {

    @Inject
    private DimmRepositorio dimmRepositorio;

    @Inject
    private DimmMapeador dimmMapeador;

    public List<DimmDTO> buscar(DimmFiltroDTO filtro, ParametrosBusqueda parametrosBusqueda) {
        return dimmRepositorio.buscarPaginado(filtro, parametrosBusqueda).stream()
                .map(dimmMapeador::aDimmDTO)
                .toList();
    }

    public long contar(DimmFiltroDTO filtro) {
        return dimmRepositorio.contar(filtro);
    }

    public DimmDTO buscarPorId(Integer dimmId) {
        return dimmMapeador.aDimmDTO(obtenerOFallar(dimmId));
    }

    public List<ComboDTO> combo(String tablaRefe) {
        return dimmRepositorio.buscarCombo(tablaRefe.strip());
    }

    public List<TablaDimmDTO> tablas() {
        return dimmRepositorio.buscarTablas();
    }

    @Transactional
    public DimmDTO crear(DimmDTO dimmDTO) {
        DimmDTO normalizado = normalizar(dimmDTO);
        if (dimmRepositorio.buscarPorId(normalizado.dimmId()).isPresent()) {
            throw new ExcepcionConflicto("El registro entra en conflicto con datos existentes",
                    List.of(new ErrorCampo("dimmId", "Ya existe un registro con este identificador")));
        }
        validarVigencia(normalizado);
        validarCodigoUnico(normalizado.tablaRefe(), normalizado.codigo(), null);

        Dimm dimm = dimmMapeador.aDimm(normalizado);
        dimm.setDimmSupe(resolverSuperior(normalizado.dimmSupeId(), normalizado.dimmId()));
        dimm.setEstado(Boolean.TRUE);
        dimmRepositorio.crear(dimm);
        return dimmMapeador.aDimmDTO(dimm);
    }

    /** {@code dimmId}, {@code tablaRefe} y {@code estado} se ignoran (ver {@link DimmMapeador}). */
    @Transactional
    public DimmDTO modificar(Integer dimmId, DimmDTO dimmDTO) {
        Dimm dimm = obtenerOFallar(dimmId);
        DimmDTO normalizado = normalizar(dimmDTO);
        validarVigencia(normalizado);
        if (Boolean.TRUE.equals(dimm.getEstado())) {
            validarCodigoUnico(dimm.getTablaRefe(), normalizado.codigo(), dimmId);
        }

        dimm.setDimmSupe(resolverSuperior(normalizado.dimmSupeId(), dimmId));
        dimmMapeador.actualizarEntidadDesdeDto(normalizado, dimm);
        return dimmMapeador.aDimmDTO(dimm);
    }

    /** Borrado logico sin restriccion; idempotente si ya estaba inactivo. */
    @Transactional
    public void eliminar(Integer dimmId) {
        obtenerOFallar(dimmId).setEstado(Boolean.FALSE);
    }

    /**
     * Revierte el borrado logico; idempotente si ya estaba activo. Falla con
     * 409 si otro registro activo de la misma tabla ya usa el codigo.
     */
    @Transactional
    public DimmDTO activar(Integer dimmId) {
        Dimm dimm = obtenerOFallar(dimmId);
        if (!Boolean.TRUE.equals(dimm.getEstado())) {
            validarCodigoUnico(dimm.getTablaRefe(), dimm.getCodigo(), dimmId);
            dimm.setEstado(Boolean.TRUE);
        }
        return dimmMapeador.aDimmDTO(dimm);
    }

    private Dimm obtenerOFallar(Integer dimmId) {
        return dimmRepositorio.buscarPorId(dimmId)
                .orElseThrow(() -> new ExcepcionNoEncontrado("No se encontró el registro DIMM solicitado"));
    }

    /** Textos sin espacios en los extremos. */
    private DimmDTO normalizar(DimmDTO dto) {
        return new DimmDTO(dto.dimmId(), dto.dimmSupeId(), dto.tablaRefe().strip(), dto.tablaDesc().strip(),
                dto.codigo().strip(), dto.descri().strip(), dto.porcen(), dto.factor(), dto.desde(), dto.hasta(),
                dto.estado());
    }

    private void validarVigencia(DimmDTO dto) {
        if (dto.desde() != null && dto.hasta() != null && dto.hasta().isBefore(dto.desde())) {
            throw excepcionDeCampo("hasta", "La fecha hasta no puede ser anterior a la fecha desde");
        }
    }

    private void validarCodigoUnico(String tablaRefe, String codigo, Integer idExcluido) {
        if (dimmRepositorio.buscarActivoPorTablaYCodigo(tablaRefe, codigo, idExcluido).isPresent()) {
            throw new ExcepcionConflicto("El registro entra en conflicto con datos existentes",
                    List.of(new ErrorCampo("codigo", "Ya existe un registro activo con este código en la tabla " + tablaRefe)));
        }
    }

    /**
     * Resuelve el registro superior. No puede ser el propio registro ni uno de
     * sus descendientes: se recorre la cadena de superiores hacia arriba y no
     * debe encontrarse {@code dimmId}.
     */
    private Dimm resolverSuperior(Integer dimmSupeId, Integer dimmId) {
        if (dimmSupeId == null) {
            return null;
        }
        if (dimmSupeId.equals(dimmId)) {
            throw excepcionDeCampo("dimmSupeId", "El registro superior no puede ser el mismo registro");
        }
        Dimm superior = dimmRepositorio.buscarPorId(dimmSupeId)
                .orElseThrow(() -> excepcionDeCampo("dimmSupeId", "El registro superior indicado no existe"));

        Set<Integer> visitados = new HashSet<>();
        for (Dimm actual = superior; actual != null && visitados.add(actual.getDimmId()); actual = actual.getDimmSupe()) {
            if (actual.getDimmId().equals(dimmId)) {
                throw excepcionDeCampo("dimmSupeId", "El registro superior no puede ser un descendiente del registro");
            }
        }
        return superior;
    }

    private ExcepcionValidacion excepcionDeCampo(String campo, String mensaje) {
        return new ExcepcionValidacion(mensaje, List.of(new ErrorCampo(campo, mensaje)));
    }
}
