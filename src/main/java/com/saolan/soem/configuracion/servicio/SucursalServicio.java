package com.saolan.soem.configuracion.servicio;

import java.util.ArrayList;
import java.util.List;

import com.saolan.soem.compartido.dto.AsignacionAccesoDTO;
import com.saolan.soem.compartido.dto.ComboDTO;
import com.saolan.soem.compartido.dto.ErrorCampo;
import com.saolan.soem.compartido.dto.ParametrosBusqueda;
import com.saolan.soem.compartido.excepcion.ExcepcionConflicto;
import com.saolan.soem.compartido.excepcion.ExcepcionNoEncontrado;
import com.saolan.soem.compartido.excepcion.ExcepcionValidacion;
import com.saolan.soem.compartido.servicio.ReemplazoPorDiferencia;
import com.saolan.soem.configuracion.dto.SucuBodeDTO;
import com.saolan.soem.configuracion.dto.SucuCertEmisDTO;
import com.saolan.soem.configuracion.dto.SucuPrecDTO;
import com.saolan.soem.configuracion.dto.SucursalDTO;
import com.saolan.soem.configuracion.dto.SucursalFiltroDTO;
import com.saolan.soem.configuracion.mapeador.SucuCertEmisMapeador;
import com.saolan.soem.configuracion.mapeador.SucursalMapeador;
import com.saolan.soem.configuracion.modelo.Bodega;
import com.saolan.soem.configuracion.modelo.CertEmis;
import com.saolan.soem.configuracion.modelo.Precio;
import com.saolan.soem.configuracion.modelo.SucuBode;
import com.saolan.soem.configuracion.modelo.SucuCertEmis;
import com.saolan.soem.configuracion.modelo.SucuPrec;
import com.saolan.soem.configuracion.modelo.Sucursal;
import com.saolan.soem.configuracion.repositorio.BodegaRepositorio;
import com.saolan.soem.configuracion.repositorio.CertEmisRepositorio;
import com.saolan.soem.configuracion.repositorio.PrecioRepositorio;
import com.saolan.soem.configuracion.repositorio.SucuCertEmisRepositorio;
import com.saolan.soem.configuracion.repositorio.SucursalRepositorio;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

/**
 * Reglas de negocio del agregado {@link Sucursal}: unicidad de
 * {@code codigo}/{@code descri} (sin distinguir mayusculas ni espacios en los
 * extremos); el {@code ruc} puede repetirse, porque varios establecimientos
 * de una misma empresa comparten RUC. {@code estado} gestionado solo por
 * {@link #eliminar(Integer)} y {@link #activar(Integer)} (nunca desde el
 * DTO, para que {@code modificar} no equivalga a {@code eliminar}) y las
 * composiciones con {@link SucuCertEmis} (1:1), {@link SucuBode} (1:N) y
 * {@link SucuPrec} (1:N), expuestas como sub-recursos independientes
 * ({@code /sucursales/{id}/certificado-emision}, {@code /bodegas} y
 * {@code /precios}) pero administradas siempre dentro de la
 * transaccion de este mismo Service, sin un Service propio, para no permitir
 * mutarlas sin las validaciones de la sucursal duena.
 */
@ApplicationScoped
public class SucursalServicio {

    @Inject
    private SucursalRepositorio sucursalRepositorio;

    @Inject
    private CertEmisRepositorio certEmisRepositorio;

    @Inject
    private SucuCertEmisRepositorio sucuCertEmisRepositorio;

    @Inject
    private BodegaRepositorio bodegaRepositorio;

    @Inject
    private PrecioRepositorio precioRepositorio;

    @Inject
    private SucursalMapeador sucursalMapeador;

    @Inject
    private SucuCertEmisMapeador sucuCertEmisMapeador;

    public List<SucursalDTO> buscar(SucursalFiltroDTO filtro, ParametrosBusqueda parametrosBusqueda) {
        return sucursalRepositorio.buscarPaginado(filtro, parametrosBusqueda).stream()
                .map(sucursalMapeador::aSucursalDTO)
                .toList();
    }

    public long contar(SucursalFiltroDTO filtro) {
        return sucursalRepositorio.contar(filtro);
    }

    public SucursalDTO buscarPorId(Integer sucursalId) {
        return sucursalMapeador.aSucursalDTO(obtenerOFallar(sucursalId));
    }

    public List<ComboDTO> combo() {
        return sucursalRepositorio.buscarCombo();
    }

    @Transactional
    public SucursalDTO crear(SucursalDTO sucursalDTO) {
        String codigo = sucursalDTO.codigo().strip();
        String descri = sucursalDTO.descri().strip();
        validarUnicidad(codigo, descri, null);

        Sucursal sucursal = sucursalMapeador.aSucursal(sucursalDTO);
        asignarIdentificadores(sucursal, codigo, descri);
        sucursal.setEstado(Boolean.TRUE);
        sucursalRepositorio.crear(sucursal);
        return sucursalMapeador.aSucursalDTO(sucursal);
    }

    @Transactional
    public SucursalDTO modificar(Integer sucursalId, SucursalDTO sucursalDTO) {
        Sucursal sucursal = obtenerOFallar(sucursalId);
        String codigo = sucursalDTO.codigo().strip();
        String descri = sucursalDTO.descri().strip();
        validarUnicidad(codigo, descri, sucursalId);

        sucursalMapeador.actualizarEntidadDesdeDto(sucursalDTO, sucursal);
        asignarIdentificadores(sucursal, codigo, descri);
        return sucursalMapeador.aSucursalDTO(sucursal);
    }

    @Transactional
    public void eliminar(Integer sucursalId) {
        Sucursal sucursal = obtenerOFallar(sucursalId);
        validarQueQuedeOtraMatrizActiva(sucursal);
        sucursal.setEstado(Boolean.FALSE);
    }

    /**
     * La empresa debe conservar al menos una matriz activa: no se puede
     * desactivar la ultima. Las sucursales que no son matriz, o que ya estan
     * inactivas, no se validan.
     */
    private void validarQueQuedeOtraMatrizActiva(Sucursal sucursal) {
        if (!Boolean.TRUE.equals(sucursal.getMatriz()) || !Boolean.TRUE.equals(sucursal.getEstado())) {
            return;
        }
        boolean quedaOtra = sucursalRepositorio.buscarIdsMatricesActivasParaActualizar().stream()
                .anyMatch(id -> !id.equals(sucursal.getSucursalId()));
        if (!quedaOtra) {
            throw new ExcepcionConflicto("No se puede desactivar la última sucursal matriz activa");
        }
    }

    /** Revierte el borrado logico; idempotente si ya estaba activa. */
    @Transactional
    public SucursalDTO activar(Integer sucursalId) {
        Sucursal sucursal = obtenerOFallar(sucursalId);
        sucursal.setEstado(Boolean.TRUE);
        return sucursalMapeador.aSucursalDTO(sucursal);
    }

    private Sucursal obtenerOFallar(Integer sucursalId) {
        return sucursalRepositorio.buscarPorId(sucursalId)
                .orElseThrow(() -> new ExcepcionNoEncontrado("No se encontró la sucursal solicitada"));
    }

    /** El codigo y la descripcion se comparan y guardan sin espacios en los extremos. */
    private void asignarIdentificadores(Sucursal sucursal, String codigo, String descri) {
        sucursal.setCodigo(codigo);
        sucursal.setDescri(descri);
    }

    /** Codigo y descripcion se comparan sin distinguir mayusculas. */
    private void validarUnicidad(String codigo, String descri, Integer idExcluido) {
        List<ErrorCampo> errores = new ArrayList<>();
        if (sucursalRepositorio.buscarPorCodigo(codigo, idExcluido).isPresent()) {
            errores.add(new ErrorCampo("codigo", "Ya existe una sucursal con este código"));
        }
        if (sucursalRepositorio.buscarPorDescri(descri, idExcluido).isPresent()) {
            errores.add(new ErrorCampo("descri", "Ya existe una sucursal con esta descripción"));
        }
        if (!errores.isEmpty()) {
            throw new ExcepcionConflicto("La sucursal entra en conflicto con datos existentes", errores);
        }
    }

    /**
     * Sub-recurso {@code /sucursales/{id}/certificado-emision}: obtiene la
     * configuracion actual del certificado de firma electronica.
     */
    public SucuCertEmisDTO obtenerCertificadoEmisor(Integer sucursalId) {
        obtenerOFallar(sucursalId);
        return sucuCertEmisMapeador.aSucuCertEmisDTO(obtenerCertificadoOFallar(sucursalId));
    }

    /**
     * Crea o actualiza la composicion {@code certificadoEmisor} de la
     * sucursal. La {@code clave} solo se sobrescribe cuando viene no vacia;
     * de lo contrario se conserva la almacenada, salvo que se trate de un
     * certificado nuevo, donde la clave es obligatoria.
     */
    @Transactional
    public SucuCertEmisDTO guardarCertificadoEmisor(Integer sucursalId, SucuCertEmisDTO dto) {
        Sucursal sucursal = obtenerOFallar(sucursalId);

        SucuCertEmis certificado = sucuCertEmisRepositorio.buscarPorSucursal(sucursalId).orElse(null);
        boolean esNuevo = certificado == null;
        if (esNuevo) {
            certificado = new SucuCertEmis();
            certificado.setSucursal(sucursal);
        }

        certificado.setRuta(dto.ruta());
        certificado.setDescri(dto.descri());
        if (!esVacia(dto.clave())) {
            certificado.setClave(dto.clave());
        }
        if (esVacia(certificado.getClave())) {
            throw excepcionDeCampo("certificadoEmisor.clave", "La clave del certificado es obligatoria");
        }

        certificado.setCertEmis(resolverCertEmisActivo(dto.certEmisId()));
        if (esNuevo) {
            sucuCertEmisRepositorio.crear(certificado);
        }

        return sucuCertEmisMapeador.aSucuCertEmisDTO(certificado);
    }

    /**
     * Sub-recurso {@code /sucursales/{id}/certificado-emision}: quita el
     * certificado de la sucursal (borrado fisico de la composicion).
     */
    @Transactional
    public void eliminarCertificadoEmisor(Integer sucursalId) {
        obtenerOFallar(sucursalId);
        sucuCertEmisRepositorio.eliminar(obtenerCertificadoOFallar(sucursalId));
    }

    private SucuCertEmis obtenerCertificadoOFallar(Integer sucursalId) {
        return sucuCertEmisRepositorio.buscarPorSucursal(sucursalId)
                .orElseThrow(() -> new ExcepcionNoEncontrado(
                        "La sucursal no tiene un certificado de firma electrónica configurado"));
    }

    /**
     * Sub-recurso {@code /sucursales/{id}/bodegas}: bodegas asignadas a la
     * sucursal, habilitadas o no.
     */
    public List<SucuBodeDTO> bodegas(Integer sucursalId) {
        obtenerOFallar(sucursalId);
        return sucursalRepositorio.buscarBodegas(sucursalId);
    }

    /**
     * Sub-recurso {@code /sucursales/{id}/bodegas}: reemplaza en bloque las
     * bodegas de la sucursal. Una bodega nueva o rehabilitada con
     * {@code acceso} debe estar activa; deshabilitar o quitar una inactiva
     * siempre se permite.
     */
    @Transactional
    public void reemplazarBodegas(Integer sucursalId, List<AsignacionAccesoDTO> asignaciones) {
        Sucursal sucursal = obtenerOFallar(sucursalId);

        ReemplazoPorDiferencia.aplicar(sucursal.getBodegas(), asignaciones, "bodegas",
                sucuBode -> sucuBode.getBodega().getBodegaId(),
                (sucuBode, acceso) -> {
                    if (Boolean.TRUE.equals(acceso) && !Boolean.TRUE.equals(sucuBode.getAcceso())) {
                        validarBodegaActiva(sucuBode.getBodega());
                    }
                    sucuBode.setAcceso(acceso);
                },
                (bodegaId, acceso) -> {
                    Bodega bodega = bodegaRepositorio.buscarPorId(bodegaId)
                            .orElseThrow(() -> excepcionDeCampo("bodegas", "La bodega " + bodegaId + " no existe"));
                    if (Boolean.TRUE.equals(acceso)) {
                        validarBodegaActiva(bodega);
                    }
                    SucuBode sucuBode = new SucuBode();
                    sucuBode.setSucursal(sucursal);
                    sucuBode.setBodega(bodega);
                    sucuBode.setAcceso(acceso);
                    return sucuBode;
                });
    }

    /**
     * Sub-recurso {@code /sucursales/{id}/precios}: listas de precio asignadas
     * a la sucursal, habilitadas o no.
     */
    public List<SucuPrecDTO> precios(Integer sucursalId) {
        obtenerOFallar(sucursalId);
        return sucursalRepositorio.buscarPrecios(sucursalId);
    }

    /**
     * Sub-recurso {@code /sucursales/{id}/precios}: reemplaza en bloque las
     * listas de precio de la sucursal. Una lista nueva o rehabilitada con
     * {@code acceso} debe estar activa; deshabilitar o quitar una inactiva
     * siempre se permite. No crea ni borra filas en {@code PROD_PREC}.
     */
    @Transactional
    public void reemplazarPrecios(Integer sucursalId, List<AsignacionAccesoDTO> asignaciones) {
        Sucursal sucursal = obtenerOFallar(sucursalId);

        ReemplazoPorDiferencia.aplicar(sucursal.getPrecios(), asignaciones, "precios",
                sucuPrec -> sucuPrec.getPrecio().getPrecioId(),
                (sucuPrec, acceso) -> {
                    if (Boolean.TRUE.equals(acceso) && !Boolean.TRUE.equals(sucuPrec.getAcceso())) {
                        validarPrecioActivo(sucuPrec.getPrecio());
                    }
                    sucuPrec.setAcceso(acceso);
                },
                (precioId, acceso) -> {
                    Precio precio = precioRepositorio.buscarPorId(precioId)
                            .orElseThrow(() -> excepcionDeCampo("precios", "La lista de precio " + precioId + " no existe"));
                    if (Boolean.TRUE.equals(acceso)) {
                        validarPrecioActivo(precio);
                    }
                    SucuPrec sucuPrec = new SucuPrec();
                    sucuPrec.setSucursal(sucursal);
                    sucuPrec.setPrecio(precio);
                    sucuPrec.setAcceso(acceso);
                    return sucuPrec;
                });
    }

    private void validarPrecioActivo(Precio precio) {
        if (!Boolean.TRUE.equals(precio.getEstado())) {
            throw excepcionDeCampo("precios", "La lista de precio " + precio.getPrecioId() + " está inactiva");
        }
    }

    private void validarBodegaActiva(Bodega bodega) {
        if (!Boolean.TRUE.equals(bodega.getEstado())) {
            throw excepcionDeCampo("bodegas", "La bodega " + bodega.getBodegaId() + " está inactiva");
        }
    }

    private CertEmis resolverCertEmisActivo(Integer certEmisId) {
        CertEmis certEmis = certEmisRepositorio.buscarPorId(certEmisId)
                .orElseThrow(() -> excepcionDeCampo("certificadoEmisor.certEmisId", "El certificado emisor indicado no existe"));
        if (!Boolean.TRUE.equals(certEmis.getEstado())) {
            throw excepcionDeCampo("certificadoEmisor.certEmisId", "El certificado emisor indicado está inactivo");
        }
        return certEmis;
    }

    private ExcepcionValidacion excepcionDeCampo(String campo, String mensaje) {
        return new ExcepcionValidacion(mensaje, List.of(new ErrorCampo(campo, mensaje)));
    }

    private boolean esVacia(String valor) {
        return valor == null || valor.isBlank();
    }
}
