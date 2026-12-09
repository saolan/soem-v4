package com.saolan.soem.configuracion.servicio;

import java.util.List;
import java.util.Objects;
import java.util.logging.Level;
import java.util.logging.Logger;

import com.saolan.soem.compartido.dto.ComboDTO;
import com.saolan.soem.compartido.dto.ErrorCampo;
import com.saolan.soem.compartido.dto.ParametrosBusqueda;
import com.saolan.soem.compartido.excepcion.ExcepcionConflicto;
import com.saolan.soem.compartido.excepcion.ExcepcionNoEncontrado;
import com.saolan.soem.compartido.excepcion.ExcepcionValidacion;
import com.saolan.soem.configuracion.dto.FormPagoDTO;
import com.saolan.soem.configuracion.dto.FormPagoFiltroDTO;
import com.saolan.soem.configuracion.mapeador.FormPagoMapeador;
import com.saolan.soem.configuracion.modelo.Dimm;
import com.saolan.soem.configuracion.modelo.FormPago;
import com.saolan.soem.configuracion.repositorio.DimmRepositorio;
import com.saolan.soem.configuracion.repositorio.FormPagoRepositorio;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

/**
 * Reglas de negocio del catalogo {@link FormPago}, alineadas con las de
 * {@code PrecioServicio}:
 * <ul>
 * <li>{@code descri} unica dentro del mismo {@code modulo} (sin distinguir
 * mayusculas; indice V16). Todos los textos se guardan sin espacios en los
 * extremos y una {@code refere} en blanco se guarda vacia.</li>
 * <li>{@code dimmId} debe ser una forma de pago del SRI
 * ({@code DIMM.tabla_refe = 'Tabla13'}) existente y activa. Al modificar
 * solo se valida si cambia, para poder editar una forma de pago cuyo codigo
 * SRI se desactivo despues.</li>
 * <li>Alta: nace activa ({@code estado = true}, se ignora el enviado).</li>
 * <li>{@code estado} solo cambia con {@link #eliminar(Integer)} y
 * {@link #activar(Integer)}, sin restricciones: al eliminar, los roles
 * pierden el acceso ({@code ROL_FORM_PAGO.acceso = false}); al activar, lo
 * recuperan en todas sus filas.</li>
 * </ul>
 */
@ApplicationScoped
public class FormPagoServicio {

    /** Tabla de referencia de DIMM con las formas de pago/cobro del SRI. */
    static final String TABLA_REFE_FORMAS_PAGO_SRI = "Tabla13";

    private static final Logger LOGGER = Logger.getLogger(FormPagoServicio.class.getName());

    @Inject
    private FormPagoRepositorio formPagoRepositorio;

    @Inject
    private DimmRepositorio dimmRepositorio;

    @Inject
    private FormPagoMapeador formPagoMapeador;

    public List<FormPagoDTO> buscar(FormPagoFiltroDTO filtro, ParametrosBusqueda parametrosBusqueda) {
        return formPagoRepositorio.buscarPaginado(filtro, parametrosBusqueda).stream()
                .map(formPagoMapeador::aFormPagoDTO)
                .toList();
    }

    public long contar(FormPagoFiltroDTO filtro) {
        return formPagoRepositorio.contar(filtro);
    }

    public FormPagoDTO buscarPorId(Integer formPagoId) {
        return formPagoMapeador.aFormPagoDTO(obtenerOFallar(formPagoId));
    }

    public List<ComboDTO> combo() {
        return formPagoRepositorio.buscarCombo();
    }

    /**
     * Formas de pago del SRI activas ({@code DIMM.tabla_refe = 'Tabla13'}),
     * para elegir {@code dimmId}. La tabla de referencia se fija aqui y no la
     * envia el cliente, igual que en la validacion de {@code dimmId}.
     */
    public List<ComboDTO> comboSri() {
        return dimmRepositorio.buscarCombo(TABLA_REFE_FORMAS_PAGO_SRI);
    }

    @Transactional
    public FormPagoDTO crear(FormPagoDTO formPagoDTO) {
        FormPagoDTO normalizado = normalizar(formPagoDTO);
        validarUnicidad(normalizado.modulo(), normalizado.descri(), null);

        FormPago formPago = formPagoMapeador.aFormPago(normalizado);
        formPago.setDimm(resolverDimmFormaPagoSri(normalizado.dimmId()));
        formPago.setEstado(Boolean.TRUE);
        formPagoRepositorio.crear(formPago);
        return formPagoMapeador.aFormPagoDTO(formPago);
    }

    /** {@code estado} se ignora (ver {@link FormPagoMapeador}). */
    @Transactional
    public FormPagoDTO modificar(Integer formPagoId, FormPagoDTO formPagoDTO) {
        FormPago formPago = obtenerOFallar(formPagoId);
        FormPagoDTO normalizado = normalizar(formPagoDTO);
        validarUnicidad(normalizado.modulo(), normalizado.descri(), formPagoId);

        if (!Objects.equals(formPago.getDimm().getDimmId(), normalizado.dimmId())) {
            formPago.setDimm(resolverDimmFormaPagoSri(normalizado.dimmId()));
        }
        formPagoMapeador.actualizarEntidadDesdeDto(normalizado, formPago);
        return formPagoMapeador.aFormPagoDTO(formPago);
    }

    /** Borrado logico sin restriccion; idempotente si ya estaba inactiva. */
    @Transactional
    public void eliminar(Integer formPagoId) {
        FormPago formPago = obtenerOFallar(formPagoId);
        formPago.setEstado(Boolean.FALSE);
        int roles = formPagoRepositorio.actualizarAccesoEnRoles(formPagoId, false);
        LOGGER.log(Level.INFO, "Forma de pago {0} eliminada: acceso quitado en {1} asignaciones de rol",
                new Object[] { formPagoId, roles });
    }

    /** Revierte el borrado logico; idempotente si ya estaba activa. */
    @Transactional
    public FormPagoDTO activar(Integer formPagoId) {
        FormPago formPago = obtenerOFallar(formPagoId);
        formPago.setEstado(Boolean.TRUE);
        int roles = formPagoRepositorio.actualizarAccesoEnRoles(formPagoId, true);
        LOGGER.log(Level.INFO, "Forma de pago {0} activada: acceso restablecido en {1} asignaciones de rol",
                new Object[] { formPagoId, roles });
        return formPagoMapeador.aFormPagoDTO(formPago);
    }

    private FormPago obtenerOFallar(Integer formPagoId) {
        return formPagoRepositorio.buscarPorId(formPagoId)
                .orElseThrow(() -> new ExcepcionNoEncontrado("No se encontró la forma de pago solicitada"));
    }

    private Dimm resolverDimmFormaPagoSri(Integer dimmId) {
        Dimm dimm = dimmRepositorio.buscarPorId(dimmId)
                .orElseThrow(() -> excepcionDimm("La forma de pago del SRI indicada no existe"));
        if (!TABLA_REFE_FORMAS_PAGO_SRI.equals(dimm.getTablaRefe())) {
            throw excepcionDimm("El registro indicado no es una forma de pago del SRI");
        }
        if (!Boolean.TRUE.equals(dimm.getEstado())) {
            throw excepcionDimm("La forma de pago del SRI indicada está inactiva");
        }
        return dimm;
    }

    private ExcepcionValidacion excepcionDimm(String mensaje) {
        return new ExcepcionValidacion(mensaje, List.of(new ErrorCampo("dimmId", mensaje)));
    }

    /** Textos sin espacios en los extremos; una referencia en blanco se guarda vacia. */
    private FormPagoDTO normalizar(FormPagoDTO dto) {
        String refere = dto.refere() == null || dto.refere().isBlank() ? null : dto.refere().strip();
        return new FormPagoDTO(dto.formPagoId(), dto.dimmId(), dto.descri().strip(), refere,
                dto.tipo().strip(), dto.tipo2().strip(), dto.modulo().strip(), dto.estado());
    }

    private void validarUnicidad(String modulo, String descri, Integer idExcluido) {
        if (formPagoRepositorio.buscarPorModuloYDescri(modulo, descri, idExcluido).isPresent()) {
            throw new ExcepcionConflicto("La forma de pago entra en conflicto con datos existentes",
                    List.of(new ErrorCampo("descri", "Ya existe una forma de pago con esta descripción en el mismo módulo")));
        }
    }
}
