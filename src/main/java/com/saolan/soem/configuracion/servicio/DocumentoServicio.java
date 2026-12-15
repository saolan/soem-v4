package com.saolan.soem.configuracion.servicio;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

import com.saolan.soem.compartido.dto.ComboDTO;
import com.saolan.soem.compartido.dto.ErrorCampo;
import com.saolan.soem.compartido.dto.ParametrosBusqueda;
import com.saolan.soem.compartido.excepcion.ExcepcionConflicto;
import com.saolan.soem.compartido.excepcion.ExcepcionNoEncontrado;
import com.saolan.soem.compartido.excepcion.ExcepcionValidacion;
import com.saolan.soem.configuracion.dto.CatalogosDocumentoDTO;
import com.saolan.soem.configuracion.dto.DocuEgreDTO;
import com.saolan.soem.configuracion.dto.DocuIngrDTO;
import com.saolan.soem.configuracion.dto.DocuMoviDTO;
import com.saolan.soem.configuracion.dto.DocumentoDTO;
import com.saolan.soem.configuracion.dto.DocumentoDominios;
import com.saolan.soem.configuracion.dto.DocumentoFiltroDTO;
import com.saolan.soem.configuracion.mapeador.DocumentoMapeador;
import com.saolan.soem.configuracion.modelo.Dimm;
import com.saolan.soem.configuracion.modelo.DocuCaja;
import com.saolan.soem.configuracion.modelo.DocuEgre;
import com.saolan.soem.configuracion.modelo.DocuIngr;
import com.saolan.soem.configuracion.modelo.DocuMoviEgre;
import com.saolan.soem.configuracion.modelo.DocuMoviIngr;
import com.saolan.soem.configuracion.modelo.DocuTran;
import com.saolan.soem.configuracion.modelo.Documento;
import com.saolan.soem.configuracion.modelo.ModuloDocumento;
import com.saolan.soem.configuracion.modelo.Parametro;
import com.saolan.soem.configuracion.repositorio.DimmRepositorio;
import com.saolan.soem.configuracion.repositorio.DocumentoRepositorio;
import com.saolan.soem.configuracion.repositorio.ParametroRepositorio;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

/**
 * Reglas de negocio de {@link Documento} y sus especializaciones, gestionados
 * en una sola pantalla:
 * <ul>
 * <li>El modulo ({@code moduloId}, parametro {@code Parametro-Modulos}) se
 * elige en el alta y es inmutable: determina la subclase JPA y las tablas
 * transaccionales referencian la especializacion. En el alta debe ser uno de
 * {@link ModuloDocumento} y estar activo en PARAMETRO; un modulo desactivado
 * no admite documentos nuevos, pero los existentes se siguen modificando.
 * Solo debe venir el bloque anidado del modulo; {@code CONTABILIDAD} no lleva
 * bloque.</li>
 * <li>{@code descri} unica sin distinguir mayusculas, activos o no
 * ({@code uq_documento_descri}, V18).</li>
 * <li>{@code documentoSupeId}, si viene, debe existir y no puede ser el propio
 * documento ni un descendiente (evita ciclos).</li>
 * <li>Egreso e ingreso: {@code dimmId} es un DIMM activo de {@code Tabla4};
 * {@code tipoComp} y {@code codigoTipoCompRete}, codigos activos de
 * {@code Tabla4}; {@code ambien}, de {@code DocuElecT2}; {@code tipoEmis}, de
 * {@code DocuElecT1}. Al modificar solo se validan los valores que cambian,
 * para poder editar un documento cuyo codigo SRI se desactivo despues.</li>
 * <li>Textos sin espacios en los extremos; los opcionales en blanco se guardan
 * vacios. Nace activo; {@code estado} solo cambia con
 * {@link #eliminar(Integer)} y {@link #activar(Integer)}.</li>
 * </ul>
 */
@ApplicationScoped
public class DocumentoServicio {

    static final String TABLA_TIPOS_COMPROBANTE = "Tabla4";
    static final String TABLA_TIPO_EMISION = "DocuElecT1";
    static final String TABLA_AMBIENTE = "DocuElecT2";
    private static final String CAMPO_MODULO = "moduloId";

    @Inject
    private DocumentoRepositorio documentoRepositorio;

    @Inject
    private DimmRepositorio dimmRepositorio;

    @Inject
    private ParametroRepositorio parametroRepositorio;

    @Inject
    private DocumentoMapeador documentoMapeador;

    public List<DocumentoDTO> buscar(DocumentoFiltroDTO filtro, ParametrosBusqueda parametrosBusqueda) {
        return documentoRepositorio.buscarPaginado(filtro, parametrosBusqueda).stream()
                .map(documentoMapeador::aDocumentoDTO)
                .toList();
    }

    public long contar(DocumentoFiltroDTO filtro) {
        return documentoRepositorio.contar(filtro);
    }

    public DocumentoDTO buscarPorId(Integer documentoId) {
        return documentoMapeador.aDocumentoDTO(obtenerOFallar(documentoId));
    }

    /** Documentos activos, opcionalmente de un solo modulo; un modulo desconocido no trae registros. */
    public List<ComboDTO> combo(Integer moduloId) {
        return documentoRepositorio.buscarCombo(moduloId);
    }

    /**
     * Listas de seleccion del formulario en una sola consulta del cliente. Las
     * tablas de DIMM se fijan aqui, las mismas que usan las validaciones.
     */
    public CatalogosDocumentoDTO catalogos() {
        return new CatalogosDocumentoDTO(
                parametroRepositorio.buscarComboPorIds(ModuloDocumento.TODOS),
                dimmRepositorio.buscarCombo(TABLA_TIPOS_COMPROBANTE),
                dimmRepositorio.buscarComboCodigos(TABLA_TIPOS_COMPROBANTE),
                dimmRepositorio.buscarComboCodigos(TABLA_AMBIENTE),
                dimmRepositorio.buscarComboCodigos(TABLA_TIPO_EMISION),
                DocumentoDominios.OPCIONES_DOCUME_ELEC,
                DocumentoDominios.OPCIONES_TIPO_RETE,
                DocumentoDominios.OPCIONES_TIPO_MOVIMIENTO);
    }

    @Transactional
    public DocumentoDTO crear(DocumentoDTO documentoDTO) {
        DocumentoDTO normalizado = normalizar(documentoDTO);
        Parametro modulo = obtenerModuloParaAlta(normalizado.moduloId());
        validarBloques(modulo.getParametroId(), normalizado);
        validarDescriUnica(normalizado.descri(), null);
        validarSuperior(normalizado.documentoSupeId(), null);

        Documento documento = instanciar(modulo.getParametroId());
        aplicarEspecializacion(normalizado, documento);
        documentoMapeador.actualizarComunes(normalizado, documento);
        documento.setModulo(modulo);
        documento.setEstado(Boolean.TRUE);
        documentoRepositorio.crear(documento);
        return documentoMapeador.aDocumentoDTO(documento);
    }

    /** {@code documentoId}, {@code estado} y {@code moduloDescri} se ignoran; {@code moduloId} debe ser el actual. */
    @Transactional
    public DocumentoDTO modificar(Integer documentoId, DocumentoDTO documentoDTO) {
        Documento documento = obtenerOFallar(documentoId);
        DocumentoDTO normalizado = normalizar(documentoDTO);
        Integer actual = documento.getModuloId();
        if (actual == null) {
            throw excepcionDeCampo(CAMPO_MODULO,
                    "El documento no tiene módulo asignado en la base de datos y no puede modificarse");
        }
        if (!actual.equals(normalizado.moduloId())) {
            throw excepcionDeCampo(CAMPO_MODULO, "El módulo del documento no puede cambiar; cree un documento nuevo");
        }
        validarBloques(actual, normalizado);
        validarDescriUnica(normalizado.descri(), documentoId);
        validarSuperior(normalizado.documentoSupeId(), documentoId);

        aplicarEspecializacion(normalizado, documento);
        documentoMapeador.actualizarComunes(normalizado, documento);
        return documentoMapeador.aDocumentoDTO(documento);
    }

    /** Borrado logico sin restriccion; idempotente si ya estaba inactivo. */
    @Transactional
    public void eliminar(Integer documentoId) {
        obtenerOFallar(documentoId).setEstado(Boolean.FALSE);
    }

    /** Revierte el borrado logico; idempotente si ya estaba activo. */
    @Transactional
    public DocumentoDTO activar(Integer documentoId) {
        Documento documento = obtenerOFallar(documentoId);
        documento.setEstado(Boolean.TRUE);
        return documentoMapeador.aDocumentoDTO(documento);
    }

    private Documento obtenerOFallar(Integer documentoId) {
        return documentoRepositorio.buscarPorId(documentoId)
                .orElseThrow(() -> new ExcepcionNoEncontrado("No se encontró el documento solicitado"));
    }

    /**
     * Parametro del modulo elegido en el alta: uno de {@link ModuloDocumento}
     * (otro parametro no tiene especializacion) y activo.
     */
    private Parametro obtenerModuloParaAlta(Integer moduloId) {
        // Set.of no admite contains(null).
        if (moduloId == null || !ModuloDocumento.TODOS.contains(moduloId)) {
            throw excepcionDeCampo(CAMPO_MODULO, "El módulo indicado no es válido para documentos");
        }
        Parametro modulo = parametroRepositorio.buscarPorId(moduloId)
                .orElseThrow(() -> excepcionDeCampo(CAMPO_MODULO,
                        "El módulo indicado no está registrado en los parámetros"));
        if (!Boolean.TRUE.equals(modulo.getEstado())) {
            throw excepcionDeCampo(CAMPO_MODULO, "El módulo " + modulo.getDescri() + " está inactivo");
        }
        return modulo;
    }

    /** Subclase del modulo; {@code moduloId} ya fue validado contra {@link ModuloDocumento#TODOS}. */
    private Documento instanciar(int moduloId) {
        return switch (moduloId) {
            case ModuloDocumento.CAJA -> new DocuCaja();
            case ModuloDocumento.CONTABILIDAD -> new DocuTran();
            case ModuloDocumento.EGRESO_VENTAS -> new DocuEgre();
            case ModuloDocumento.INGRESO_COMPRAS -> new DocuIngr();
            case ModuloDocumento.CUENTAS_POR_COBRAR -> new DocuMoviEgre();
            case ModuloDocumento.CUENTAS_POR_PAGAR -> new DocuMoviIngr();
            default -> throw new IllegalStateException("Módulo de documento sin especialización: " + moduloId);
        };
    }

    /**
     * Valida los codigos SRI que cambian y escribe las columnas propias de la
     * especializacion. Se ejecuta antes de mapear los campos comunes para no
     * dejar la entidad gestionada a medio modificar si una validacion falla.
     */
    private void aplicarEspecializacion(DocumentoDTO dto, Documento documento) {
        switch (documento) {
            case DocuCaja caja -> documentoMapeador.actualizarDocuCaja(dto.docuCaja(), caja);
            case DocuEgre egre -> {
                DocuEgreDTO datos = dto.docuEgre();
                Dimm dimm = resolverTipoComprobante("docuEgre", datos.dimmId(), egre.getDimm());
                validarCodigo(TABLA_TIPOS_COMPROBANTE, "docuEgre.tipoComp", datos.tipoComp(), egre.getTipoComp());
                validarCodigo(TABLA_AMBIENTE, "docuEgre.ambien", datos.ambien(), egre.getAmbien());
                validarCodigo(TABLA_TIPO_EMISION, "docuEgre.tipoEmis", datos.tipoEmis(), egre.getTipoEmis());
                egre.setDimm(dimm);
                documentoMapeador.actualizarDocuEgre(datos, egre);
            }
            case DocuIngr ingr -> {
                DocuIngrDTO datos = dto.docuIngr();
                Dimm dimm = resolverTipoComprobante("docuIngr", datos.dimmId(), ingr.getDimm());
                validarCodigo(TABLA_TIPOS_COMPROBANTE, "docuIngr.tipoComp", datos.tipoComp(), ingr.getTipoComp());
                validarCodigo(TABLA_TIPOS_COMPROBANTE, "docuIngr.codigoTipoCompRete", datos.codigoTipoCompRete(),
                        ingr.getCodigoTipoCompRete());
                validarCodigo(TABLA_AMBIENTE, "docuIngr.ambien", datos.ambien(), ingr.getAmbien());
                validarCodigo(TABLA_TIPO_EMISION, "docuIngr.tipoEmis", datos.tipoEmis(), ingr.getTipoEmis());
                ingr.setDimm(dimm);
                documentoMapeador.actualizarDocuIngr(datos, ingr);
            }
            case DocuMoviEgre moviEgre -> documentoMapeador.actualizarDocuMoviEgre(dto.docuMoviEgre(), moviEgre);
            case DocuMoviIngr moviIngr -> documentoMapeador.actualizarDocuMoviIngr(dto.docuMoviIngr(), moviIngr);
            default -> {
                // DocuTran no tiene columnas propias.
            }
        }
    }

    /**
     * Exige el bloque anidado del modulo y rechaza los de otros modulos, para
     * no descartar en silencio datos que el cliente creyo guardar.
     */
    private void validarBloques(int moduloId, DocumentoDTO dto) {
        List<ErrorCampo> errores = new ArrayList<>();
        revisarBloque(moduloId, ModuloDocumento.CAJA, "docuCaja", dto.docuCaja(), errores);
        revisarBloque(moduloId, ModuloDocumento.EGRESO_VENTAS, "docuEgre", dto.docuEgre(), errores);
        revisarBloque(moduloId, ModuloDocumento.INGRESO_COMPRAS, "docuIngr", dto.docuIngr(), errores);
        revisarBloque(moduloId, ModuloDocumento.CUENTAS_POR_COBRAR, "docuMoviEgre", dto.docuMoviEgre(), errores);
        revisarBloque(moduloId, ModuloDocumento.CUENTAS_POR_PAGAR, "docuMoviIngr", dto.docuMoviIngr(), errores);
        if (!errores.isEmpty()) {
            throw new ExcepcionValidacion("Los datos no corresponden al módulo del documento", errores);
        }
    }

    private void revisarBloque(int moduloId, int moduloDelBloque, String campo, Object bloque,
            List<ErrorCampo> errores) {
        if (moduloId == moduloDelBloque && bloque == null) {
            errores.add(new ErrorCampo(campo, "Los datos de este bloque son obligatorios para el módulo del documento"));
        } else if (moduloId != moduloDelBloque && bloque != null) {
            errores.add(new ErrorCampo(campo, "No corresponde al módulo del documento"));
        }
    }

    private void validarDescriUnica(String descri, Integer idExcluido) {
        if (documentoRepositorio.buscarPorDescri(descri, idExcluido).isPresent()) {
            throw new ExcepcionConflicto("El documento entra en conflicto con datos existentes",
                    List.of(new ErrorCampo("descri", "Ya existe un documento con esta descripción")));
        }
    }

    /**
     * El superior no puede ser el propio documento ni uno de sus
     * descendientes: se recorre la cadena de superiores hacia arriba y no
     * debe encontrarse {@code documentoId}. En el alta no hay descendientes.
     */
    private void validarSuperior(Integer documentoSupeId, Integer documentoId) {
        if (documentoSupeId == null) {
            return;
        }
        if (documentoSupeId.equals(documentoId)) {
            throw excepcionDeCampo("documentoSupeId", "El documento superior no puede ser el mismo documento");
        }
        Documento superior = documentoRepositorio.buscarPorId(documentoSupeId)
                .orElseThrow(() -> excepcionDeCampo("documentoSupeId", "El documento superior indicado no existe"));
        if (documentoId == null) {
            return;
        }
        Set<Integer> visitados = new HashSet<>();
        for (Documento actual = superior; actual != null && visitados.add(actual.getDocumentoId());
                actual = siguienteSuperior(actual)) {
            if (actual.getDocumentoId().equals(documentoId)) {
                throw excepcionDeCampo("documentoSupeId",
                        "El documento superior no puede ser un descendiente del documento");
            }
        }
    }

    private Documento siguienteSuperior(Documento documento) {
        Integer supeId = documento.getDocumentoSupeId();
        return supeId == null ? null : documentoRepositorio.buscarPorId(supeId).orElse(null);
    }

    /** Tipo de comprobante del SRI: DIMM activo de Tabla4. Si no cambia, se conserva. */
    private Dimm resolverTipoComprobante(String bloque, Integer dimmId, Dimm actual) {
        if (actual != null && Objects.equals(actual.getDimmId(), dimmId)) {
            return actual;
        }
        String campo = bloque + ".dimmId";
        Dimm dimm = dimmRepositorio.buscarPorId(dimmId)
                .orElseThrow(() -> excepcionDeCampo(campo, "El tipo de comprobante del SRI indicado no existe"));
        if (!TABLA_TIPOS_COMPROBANTE.equals(dimm.getTablaRefe())) {
            throw excepcionDeCampo(campo, "El registro indicado no es un tipo de comprobante del SRI");
        }
        if (!Boolean.TRUE.equals(dimm.getEstado())) {
            throw excepcionDeCampo(campo, "El tipo de comprobante del SRI indicado está inactivo");
        }
        return dimm;
    }

    /** Codigo activo de una tabla de DIMM. Si no cambia respecto del guardado, no se valida. */
    private void validarCodigo(String tablaRefe, String campo, String codigo, String actual) {
        if (codigo.equals(actual)) {
            return;
        }
        if (dimmRepositorio.buscarActivoPorTablaYCodigo(tablaRefe, codigo, null).isEmpty()) {
            throw excepcionDeCampo(campo, "El código " + codigo + " no existe o está inactivo en " + tablaRefe);
        }
    }

    private ExcepcionValidacion excepcionDeCampo(String campo, String mensaje) {
        return new ExcepcionValidacion(mensaje, List.of(new ErrorCampo(campo, mensaje)));
    }

    /** Textos sin espacios en los extremos; los opcionales en blanco quedan en {@code null}. */
    private DocumentoDTO normalizar(DocumentoDTO dto) {
        return new DocumentoDTO(dto.documentoId(), dto.documentoSupeId(), dto.descri().strip(), dto.numero(),
                dto.contab(), dto.format().strip(), dto.copias(), dto.enviaCorreo(), dto.factor(), dto.estado(),
                dto.moduloId(), null, dto.docuCaja(), normalizar(dto.docuEgre()), normalizar(dto.docuIngr()),
                normalizar(dto.docuMoviEgre()), normalizar(dto.docuMoviIngr()));
    }

    private DocuEgreDTO normalizar(DocuEgreDTO dto) {
        if (dto == null) {
            return null;
        }
        return new DocuEgreDTO(dto.dimmId(), dto.tipoComp().strip(), dto.maximoRegi(), dto.generaAnex(),
                dto.generaCxc(), dto.generaImpu(), dto.afectaCaja(), dto.documeElec().strip(), dto.ambien().strip(),
                dto.tipoEmis().strip(), opcional(dto.forma2()), opcional(dto.impresDesc()), dto.imprimDire());
    }

    private DocuIngrDTO normalizar(DocuIngrDTO dto) {
        if (dto == null) {
            return null;
        }
        return new DocuIngrDTO(dto.dimmId(), dto.tipoComp().strip(), dto.afectaCost(), dto.generaAnex(),
                dto.generaCxp(), dto.generaImpu(), dto.documeElec().strip(), dto.ambien().strip(),
                dto.tipoEmis().strip(), dto.tipoRete().strip(), dto.codigoTipoCompRete().strip(),
                dto.forma2().strip());
    }

    private DocuMoviDTO normalizar(DocuMoviDTO dto) {
        return dto == null ? null : new DocuMoviDTO(dto.tipo().strip());
    }

    private String opcional(String valor) {
        return valor == null || valor.isBlank() ? null : valor.strip();
    }
}
