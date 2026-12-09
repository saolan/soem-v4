package com.saolan.soem.configuracion.servicio;

import java.util.List;

import com.saolan.soem.compartido.dto.ComboDTO;
import com.saolan.soem.compartido.dto.ErrorCampo;
import com.saolan.soem.compartido.dto.ParametrosBusqueda;
import com.saolan.soem.compartido.excepcion.ExcepcionConflicto;
import com.saolan.soem.compartido.excepcion.ExcepcionNoEncontrado;
import com.saolan.soem.configuracion.dto.ParametroDTO;
import com.saolan.soem.configuracion.dto.ParametroFiltroDTO;
import com.saolan.soem.configuracion.mapeador.ParametroMapeador;
import com.saolan.soem.configuracion.modelo.Parametro;
import com.saolan.soem.configuracion.repositorio.ParametroRepositorio;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

/**
 * Reglas de negocio del catalogo {@link Parametro}, alineadas con las de
 * {@code PrecioServicio}:
 * <ul>
 * <li>{@code codigo} agrupa los valores de un mismo parametro, asi que no es
 * unico por si solo; lo unico es el par {@code codigo}/{@code descri} (sin
 * distinguir mayusculas y sin espacios en los extremos; indice V15).</li>
 * <li>Alta: el parametro nace activo ({@code estado = true}, se ignora el
 * enviado). Modificar cambia {@code codigo} y {@code descri}.</li>
 * <li>{@code estado} solo cambia con {@link #eliminar(Integer)} y
 * {@link #activar(Integer)}, sin restricciones ni efectos sobre
 * {@code PERS_PARA}/{@code SUCU_PARA}: el combo ya excluye los inactivos.</li>
 * </ul>
 */
@ApplicationScoped
public class ParametroServicio {

    @Inject
    private ParametroRepositorio parametroRepositorio;

    @Inject
    private ParametroMapeador parametroMapeador;

    public List<ParametroDTO> buscar(ParametroFiltroDTO filtro, ParametrosBusqueda parametrosBusqueda) {
        return parametroRepositorio.buscarPaginado(filtro, parametrosBusqueda).stream()
                .map(parametroMapeador::aParametroDTO)
                .toList();
    }

    public long contar(ParametroFiltroDTO filtro) {
        return parametroRepositorio.contar(filtro);
    }

    public ParametroDTO buscarPorId(Integer parametroId) {
        return parametroMapeador.aParametroDTO(obtenerOFallar(parametroId));
    }

    public List<ComboDTO> combo() {
        return parametroRepositorio.buscarCombo();
    }

    @Transactional
    public ParametroDTO crear(ParametroDTO parametroDTO) {
        ParametroDTO normalizado = normalizar(parametroDTO);
        validarUnicidad(normalizado.codigo(), normalizado.descri(), null);

        Parametro parametro = parametroMapeador.aParametro(normalizado);
        parametro.setEstado(Boolean.TRUE);
        parametroRepositorio.crear(parametro);
        return parametroMapeador.aParametroDTO(parametro);
    }

    /** {@code estado} se ignora (ver {@link ParametroMapeador}). */
    @Transactional
    public ParametroDTO modificar(Integer parametroId, ParametroDTO parametroDTO) {
        Parametro parametro = obtenerOFallar(parametroId);
        ParametroDTO normalizado = normalizar(parametroDTO);
        validarUnicidad(normalizado.codigo(), normalizado.descri(), parametroId);

        parametroMapeador.actualizarEntidadDesdeDto(normalizado, parametro);
        return parametroMapeador.aParametroDTO(parametro);
    }

    /** Borrado logico sin restriccion; idempotente si ya estaba inactivo. */
    @Transactional
    public void eliminar(Integer parametroId) {
        obtenerOFallar(parametroId).setEstado(Boolean.FALSE);
    }

    /** Revierte el borrado logico; idempotente si ya estaba activo. */
    @Transactional
    public ParametroDTO activar(Integer parametroId) {
        Parametro parametro = obtenerOFallar(parametroId);
        parametro.setEstado(Boolean.TRUE);
        return parametroMapeador.aParametroDTO(parametro);
    }

    private Parametro obtenerOFallar(Integer parametroId) {
        return parametroRepositorio.buscarPorId(parametroId)
                .orElseThrow(() -> new ExcepcionNoEncontrado("No se encontró el parámetro solicitado"));
    }

    /** El codigo y la descripcion se comparan y guardan sin espacios en los extremos. */
    private ParametroDTO normalizar(ParametroDTO dto) {
        return new ParametroDTO(dto.parametroId(), dto.codigo().strip(), dto.descri().strip(), dto.estado());
    }

    private void validarUnicidad(String codigo, String descri, Integer idExcluido) {
        if (parametroRepositorio.buscarPorCodigoYDescri(codigo, descri, idExcluido).isPresent()) {
            throw new ExcepcionConflicto("El parámetro entra en conflicto con datos existentes",
                    List.of(new ErrorCampo("descri", "Ya existe un parámetro con esta descripción para el mismo código")));
        }
    }
}
