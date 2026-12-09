package com.saolan.soem.configuracion.servicio;

import java.util.List;
import java.util.logging.Level;
import java.util.logging.Logger;

import com.saolan.soem.compartido.dto.ComboDTO;
import com.saolan.soem.compartido.dto.ErrorCampo;
import com.saolan.soem.compartido.dto.ParametrosBusqueda;
import com.saolan.soem.compartido.excepcion.ExcepcionConflicto;
import com.saolan.soem.compartido.excepcion.ExcepcionNoEncontrado;
import com.saolan.soem.configuracion.dto.BodegaDTO;
import com.saolan.soem.configuracion.dto.BodegaFiltroDTO;
import com.saolan.soem.configuracion.mapeador.BodegaMapeador;
import com.saolan.soem.configuracion.modelo.Bodega;
import com.saolan.soem.configuracion.repositorio.BodegaRepositorio;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

/**
 * Reglas de negocio del catalogo {@link Bodega}, alineadas con las de
 * {@code PrecioServicio}:
 * <ul>
 * <li>{@code descri} unica (sin distinguir mayusculas y sin espacios en los
 * extremos): es la etiqueta del combo que consumen sucursales, roles,
 * inventario, compras y ventas.</li>
 * <li>Alta: la bodega nace activa ({@code estado = true}, se ignora el
 * enviado). Modificar solo cambia {@code descri}.</li>
 * <li>{@code estado} solo cambia con {@link #eliminar(Integer)} y
 * {@link #activar(Integer)}, sin restricciones: al eliminar, los roles
 * pierden el acceso a la bodega ({@code ROL_BODE.acceso = false}); al
 * activar, lo recuperan en todas sus filas ({@code acceso = true}). Las
 * asignaciones por sucursal ({@code SUCU_BODE}) no se tocan; habilitar una
 * bodega inactiva en una sucursal lo impide {@code SucursalServicio}.</li>
 * </ul>
 */
@ApplicationScoped
public class BodegaServicio {

    private static final Logger LOGGER = Logger.getLogger(BodegaServicio.class.getName());

    @Inject
    private BodegaRepositorio bodegaRepositorio;

    @Inject
    private BodegaMapeador bodegaMapeador;

    public List<BodegaDTO> buscar(BodegaFiltroDTO filtro, ParametrosBusqueda parametrosBusqueda) {
        return bodegaRepositorio.buscarPaginado(filtro, parametrosBusqueda).stream()
                .map(bodegaMapeador::aBodegaDTO)
                .toList();
    }

    public long contar(BodegaFiltroDTO filtro) {
        return bodegaRepositorio.contar(filtro);
    }

    public BodegaDTO buscarPorId(Integer bodegaId) {
        return bodegaMapeador.aBodegaDTO(obtenerOFallar(bodegaId));
    }

    public List<ComboDTO> combo() {
        return bodegaRepositorio.buscarCombo();
    }

    @Transactional
    public BodegaDTO crear(BodegaDTO bodegaDTO) {
        BodegaDTO normalizado = normalizar(bodegaDTO);
        validarUnicidad(normalizado.descri(), null);

        Bodega bodega = bodegaMapeador.aBodega(normalizado);
        bodega.setEstado(Boolean.TRUE);
        bodegaRepositorio.crear(bodega);
        return bodegaMapeador.aBodegaDTO(bodega);
    }

    /** {@code estado} se ignora (ver {@link BodegaMapeador}). */
    @Transactional
    public BodegaDTO modificar(Integer bodegaId, BodegaDTO bodegaDTO) {
        Bodega bodega = obtenerOFallar(bodegaId);
        BodegaDTO normalizado = normalizar(bodegaDTO);
        validarUnicidad(normalizado.descri(), bodegaId);

        bodegaMapeador.actualizarEntidadDesdeDto(normalizado, bodega);
        return bodegaMapeador.aBodegaDTO(bodega);
    }

    /** Borrado logico sin restriccion; idempotente si ya estaba inactiva. */
    @Transactional
    public void eliminar(Integer bodegaId) {
        Bodega bodega = obtenerOFallar(bodegaId);
        bodega.setEstado(Boolean.FALSE);
        int roles = bodegaRepositorio.actualizarAccesoEnRoles(bodegaId, false);
        LOGGER.log(Level.INFO, "Bodega {0} eliminada: acceso quitado en {1} asignaciones de rol",
                new Object[] { bodegaId, roles });
    }

    /** Revierte el borrado logico; idempotente si ya estaba activa. */
    @Transactional
    public BodegaDTO activar(Integer bodegaId) {
        Bodega bodega = obtenerOFallar(bodegaId);
        bodega.setEstado(Boolean.TRUE);
        int roles = bodegaRepositorio.actualizarAccesoEnRoles(bodegaId, true);
        LOGGER.log(Level.INFO, "Bodega {0} activada: acceso restablecido en {1} asignaciones de rol",
                new Object[] { bodegaId, roles });
        return bodegaMapeador.aBodegaDTO(bodega);
    }

    private Bodega obtenerOFallar(Integer bodegaId) {
        return bodegaRepositorio.buscarPorId(bodegaId)
                .orElseThrow(() -> new ExcepcionNoEncontrado("No se encontró la bodega solicitada"));
    }

    /** La descripcion se compara y guarda sin espacios en los extremos. */
    private BodegaDTO normalizar(BodegaDTO dto) {
        return new BodegaDTO(dto.bodegaId(), dto.descri().strip(), dto.estado());
    }

    private void validarUnicidad(String descri, Integer idExcluido) {
        if (bodegaRepositorio.buscarPorDescri(descri, idExcluido).isPresent()) {
            throw new ExcepcionConflicto("La bodega entra en conflicto con datos existentes",
                    List.of(new ErrorCampo("descri", "Ya existe una bodega con esta descripción")));
        }
    }
}
