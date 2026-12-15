package com.saolan.soem.configuracion.servicio;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;

import com.saolan.soem.compartido.dto.ComboDTO;
import com.saolan.soem.compartido.dto.ComboTextoDTO;
import com.saolan.soem.compartido.dto.ParametrosBusqueda;
import com.saolan.soem.compartido.excepcion.ExcepcionConflicto;
import com.saolan.soem.compartido.excepcion.ExcepcionNoEncontrado;
import com.saolan.soem.compartido.excepcion.ExcepcionValidacion;
import com.saolan.soem.configuracion.dto.CatalogosDocumentoDTO;
import com.saolan.soem.configuracion.dto.DocuCajaDTO;
import com.saolan.soem.configuracion.dto.DocuEgreDTO;
import com.saolan.soem.configuracion.dto.DocuIngrDTO;
import com.saolan.soem.configuracion.dto.DocuMoviDTO;
import com.saolan.soem.configuracion.dto.DocumentoDTO;
import com.saolan.soem.configuracion.dto.DocumentoFiltroDTO;
import com.saolan.soem.configuracion.mapeador.DocumentoMapeador;
import com.saolan.soem.configuracion.mapeador.DocumentoMapeadorImpl;
import com.saolan.soem.configuracion.modelo.Dimm;
import com.saolan.soem.configuracion.modelo.DocuCaja;
import com.saolan.soem.configuracion.modelo.DocuEgre;
import com.saolan.soem.configuracion.modelo.DocuIngr;
import com.saolan.soem.configuracion.modelo.DocuMoviIngr;
import com.saolan.soem.configuracion.modelo.DocuTran;
import com.saolan.soem.configuracion.modelo.Documento;
import com.saolan.soem.configuracion.modelo.ModuloDocumento;
import com.saolan.soem.configuracion.modelo.Parametro;
import com.saolan.soem.configuracion.repositorio.DimmRepositorio;
import com.saolan.soem.configuracion.repositorio.DocumentoRepositorio;
import com.saolan.soem.configuracion.repositorio.ParametroRepositorio;

/**
 * Tests unitarios de {@link DocumentoServicio}: mockea los repositorios y usa
 * el mapper MapStruct real ({@link DocumentoMapeadorImpl}).
 */
@ExtendWith(MockitoExtension.class)
class DocumentoServicioTest {

    @Mock
    private DocumentoRepositorio documentoRepositorio;

    @Mock
    private DimmRepositorio dimmRepositorio;

    @Mock
    private ParametroRepositorio parametroRepositorio;

    @Spy
    private DocumentoMapeador documentoMapeador = new DocumentoMapeadorImpl();

    @InjectMocks
    private DocumentoServicio documentoServicio;

    // ---------- consultas ----------

    @Test
    void buscar_deberiaDevolverElModulo_ySoloElBloqueDeLaEspecializacion() {
        DocuCaja caja = new DocuCaja();
        caja.setDocumentoId(1);
        caja.setAbreCaja(true);
        caja.setModulo(modulo(ModuloDocumento.CAJA, "CAJA", true));
        ParametrosBusqueda parametros = new ParametrosBusqueda(1, 20, "descri", "asc");
        DocumentoFiltroDTO filtro = new DocumentoFiltroDTO(null, ModuloDocumento.CAJA, null);
        when(documentoRepositorio.buscarPaginado(filtro, parametros)).thenReturn(List.of(caja));

        DocumentoDTO resultado = documentoServicio.buscar(filtro, parametros).get(0);

        assertEquals(ModuloDocumento.CAJA, resultado.moduloId());
        assertEquals("CAJA", resultado.moduloDescri());
        assertTrue(resultado.docuCaja().abreCaja());
        assertNull(resultado.docuEgre());
        assertNull(resultado.docuMoviIngr());
    }

    @Test
    void buscarPorId_deberiaDevolverModuloNulo_paraUnDocumentoHeredadoSinEspecializacion() {
        Documento heredado = new Documento();
        heredado.setDocumentoId(7);
        when(documentoRepositorio.buscarPorId(7)).thenReturn(Optional.of(heredado));

        DocumentoDTO resultado = documentoServicio.buscarPorId(7);
        assertNull(resultado.moduloId());
        assertNull(resultado.moduloDescri());
    }

    @Test
    void buscarPorId_deberiaLanzarNoEncontrado_cuandoNoExiste() {
        when(documentoRepositorio.buscarPorId(99)).thenReturn(Optional.empty());

        assertThrows(ExcepcionNoEncontrado.class, () -> documentoServicio.buscarPorId(99));
    }

    @Test
    void catalogos_deberiaLeerLosModulosDeParametro_fijarLasTablasDeDimm_eIncluirLasListasFijas() {
        when(parametroRepositorio.buscarComboPorIds(ModuloDocumento.TODOS))
                .thenReturn(List.of(new ComboDTO(ModuloDocumento.CAJA, "CAJA")));
        when(dimmRepositorio.buscarCombo("Tabla4")).thenReturn(List.of(new ComboDTO(5000, "01 - Factura")));
        when(dimmRepositorio.buscarComboCodigos("Tabla4")).thenReturn(List.of(new ComboTextoDTO("01", "01 - Factura")));
        when(dimmRepositorio.buscarComboCodigos("DocuElecT2")).thenReturn(List.of(new ComboTextoDTO("1", "1 - Pruebas")));
        when(dimmRepositorio.buscarComboCodigos("DocuElecT1")).thenReturn(List.of(new ComboTextoDTO("1", "1 - Normal")));

        CatalogosDocumentoDTO catalogos = documentoServicio.catalogos();

        assertEquals(List.of(new ComboDTO(ModuloDocumento.CAJA, "CAJA")), catalogos.modulos());
        assertEquals(5000, catalogos.tiposComprobante().get(0).valor());
        assertEquals("01", catalogos.codigosComprobante().get(0).valor());
        assertEquals("1 - Pruebas", catalogos.ambientes().get(0).etiqueta());
        assertEquals("1 - Normal", catalogos.tiposEmision().get(0).etiqueta());
        assertEquals(7, catalogos.documentosElectronicos().size());
        assertEquals(3, catalogos.tiposRetencion().size());
        assertEquals(3, catalogos.tiposMovimiento().size());
    }

    @Test
    void combo_deberiaFiltrarPorModulo_ySinModuloListarTodos() {
        documentoServicio.combo(ModuloDocumento.EGRESO_VENTAS);
        documentoServicio.combo(null);

        verify(documentoRepositorio).buscarCombo(ModuloDocumento.EGRESO_VENTAS);
        verify(documentoRepositorio).buscarCombo(null);
    }

    // ---------- crear ----------

    @Test
    void crear_deberiaPersistirLaEspecializacionDeEgreso_conDimm_activo_yTextosSinEspacios() {
        Dimm factura = dimm(5000, "Tabla4", true);
        when(dimmRepositorio.buscarPorId(5000)).thenReturn(Optional.of(factura));
        codigosSriValidos();
        modulosActivos();

        DocumentoDTO creado = documentoServicio.crear(new DocumentoDTO(null, null, " VN-Factura ", 1, false,
                " rideFactura ", (short) 1, false, (short) -1, false, ModuloDocumento.EGRESO_VENTAS, null, null,
                new DocuEgreDTO(5000, " 18 ", (short) 100, true, true, true, true, "Factura", "1", "1", "  ",
                        " EPSON ", false),
                null, null, null));

        ArgumentCaptor<Documento> captor = ArgumentCaptor.forClass(Documento.class);
        verify(documentoRepositorio).crear(captor.capture());
        DocuEgre persistido = assertInstanceOf(DocuEgre.class, captor.getValue());
        assertSame(factura, persistido.getDimm());
        assertEquals("VN-Factura", persistido.getDescri());
        assertEquals("18", persistido.getTipoComp());
        assertNull(persistido.getForma2());
        assertEquals("EPSON", persistido.getImpresDesc());
        assertTrue(persistido.getEstado());
        assertEquals(ModuloDocumento.EGRESO_VENTAS, creado.moduloId());
        assertEquals("EGRESO VENTAS", creado.moduloDescri());
        assertEquals(5000, creado.docuEgre().dimmId());
        verify(documentoRepositorio).buscarPorDescri("VN-Factura", null);
    }

    @Test
    void crear_deberiaPersistirUnaTransaccion_sinBloque() {
        modulosActivos();
        DocumentoDTO creado = documentoServicio.crear(comun(ModuloDocumento.CONTABILIDAD, null));

        verify(documentoRepositorio).crear(any(DocuTran.class));
        assertEquals(ModuloDocumento.CONTABILIDAD, creado.moduloId());
    }

    @Test
    void crear_deberiaRechazarUnModuloAjeno_oInactivo() {
        when(parametroRepositorio.buscarPorId(ModuloDocumento.CAJA))
                .thenReturn(Optional.of(modulo(ModuloDocumento.CAJA, "CAJA", false)));
        DocumentoDTO ajeno = new DocumentoDTO(null, null, "CJ-Abrir", 1, false, "cajaMoviFormato1", (short) 1, false,
                (short) 1, null, 6050, null, null, null, null, null, null);
        DocumentoDTO inactivo = new DocumentoDTO(null, null, "CJ-Abrir", 1, false, "cajaMoviFormato1", (short) 1,
                false, (short) 1, null, ModuloDocumento.CAJA, null, new DocuCajaDTO(true), null, null, null, null);

        ExcepcionValidacion excepcionAjeno = assertThrows(ExcepcionValidacion.class,
                () -> documentoServicio.crear(ajeno));
        ExcepcionValidacion excepcionInactivo = assertThrows(ExcepcionValidacion.class,
                () -> documentoServicio.crear(inactivo));

        assertEquals("moduloId", excepcionAjeno.getErrores().get(0).campo());
        assertEquals("moduloId", excepcionInactivo.getErrores().get(0).campo());
        verify(parametroRepositorio, never()).buscarPorId(6050);
        verify(documentoRepositorio, never()).crear(any(Documento.class));
    }

    @Test
    void crear_deberiaExigirElBloqueDelModulo_yRechazarLosDeOtrosModulos() {
        modulosActivos();
        DocumentoDTO dto = new DocumentoDTO(null, null, "CJ-Abrir", 1, false, "cajaMoviFormato1", (short) 1, false,
                (short) 1, null, ModuloDocumento.EGRESO_VENTAS, null, new DocuCajaDTO(true), null, null, null, null);

        ExcepcionValidacion excepcion = assertThrows(ExcepcionValidacion.class, () -> documentoServicio.crear(dto));

        List<String> campos = excepcion.getErrores().stream().map(e -> e.campo()).toList();
        assertEquals(List.of("docuCaja", "docuEgre"), campos);
        verify(documentoRepositorio, never()).crear(any(Documento.class));
    }

    @Test
    void crear_deberiaLanzarConflicto_cuandoLaDescripcionYaExiste() {
        modulosActivos();
        when(documentoRepositorio.buscarPorDescri("CN-Diario", null)).thenReturn(Optional.of(new DocuTran()));

        ExcepcionConflicto excepcion = assertThrows(ExcepcionConflicto.class,
                () -> documentoServicio.crear(comun(ModuloDocumento.CONTABILIDAD, null)));
        assertEquals("descri", excepcion.getErrores().get(0).campo());
    }

    @Test
    void crear_deberiaRechazarUnDimmQueNoEsDeTabla4_oEstaInactivo() {
        modulosActivos();
        when(dimmRepositorio.buscarPorId(14000)).thenReturn(Optional.of(dimm(14000, "Tabla13", true)));
        when(dimmRepositorio.buscarPorId(5010)).thenReturn(Optional.of(dimm(5010, "Tabla4", false)));

        ExcepcionValidacion otraTabla = assertThrows(ExcepcionValidacion.class,
                () -> documentoServicio.crear(conEgreso(egreso(14000, "18"))));
        ExcepcionValidacion inactivo = assertThrows(ExcepcionValidacion.class,
                () -> documentoServicio.crear(conEgreso(egreso(5010, "18"))));

        assertEquals("docuEgre.dimmId", otraTabla.getErrores().get(0).campo());
        assertEquals("docuEgre.dimmId", inactivo.getErrores().get(0).campo());
    }

    @Test
    void crear_deberiaRechazarUnCodigoDeTabla4Inexistente() {
        modulosActivos();
        when(dimmRepositorio.buscarPorId(5000)).thenReturn(Optional.of(dimm(5000, "Tabla4", true)));
        when(dimmRepositorio.buscarActivoPorTablaYCodigo("Tabla4", "99", null)).thenReturn(Optional.empty());

        ExcepcionValidacion excepcion = assertThrows(ExcepcionValidacion.class,
                () -> documentoServicio.crear(conEgreso(egreso(5000, "99"))));
        assertEquals("docuEgre.tipoComp", excepcion.getErrores().get(0).campo());
    }

    @Test
    void crear_deberiaValidarElCodigoDeRetencion_yLosDeDocumentosElectronicosEnIngresos() {
        modulosActivos();
        when(dimmRepositorio.buscarPorId(5000)).thenReturn(Optional.of(dimm(5000, "Tabla4", true)));
        codigosSriValidos();
        when(dimmRepositorio.buscarActivoPorTablaYCodigo("DocuElecT2", "3", null)).thenReturn(Optional.empty());
        DocumentoDTO dto = new DocumentoDTO(null, null, "CM-Factura", 1, false, "ingresoFormato1", (short) 1, false,
                (short) 1, null, ModuloDocumento.INGRESO_COMPRAS, null, null, null,
                new DocuIngrDTO(5000, "01", false, true, true, true, "Ninguno", "3", "1", "Ninguna", "07",
                        "ingresoFormato1"),
                null, null);

        ExcepcionValidacion excepcion = assertThrows(ExcepcionValidacion.class, () -> documentoServicio.crear(dto));
        assertEquals("docuIngr.ambien", excepcion.getErrores().get(0).campo());
        verify(dimmRepositorio).buscarActivoPorTablaYCodigo("Tabla4", "07", null);
    }

    @Test
    void crear_deberiaRechazarUnSuperiorInexistente() {
        modulosActivos();
        when(documentoRepositorio.buscarPorId(77)).thenReturn(Optional.empty());

        ExcepcionValidacion excepcion = assertThrows(ExcepcionValidacion.class,
                () -> documentoServicio.crear(comun(ModuloDocumento.CONTABILIDAD, 77)));
        assertEquals("documentoSupeId", excepcion.getErrores().get(0).campo());
    }

    // ---------- modificar ----------

    @Test
    void modificar_deberiaRechazarElCambioDeModulo() {
        when(documentoRepositorio.buscarPorId(16)).thenReturn(Optional.of(transaccion(16, null)));

        ExcepcionValidacion excepcion = assertThrows(ExcepcionValidacion.class,
                () -> documentoServicio.modificar(16, conEgreso(egreso(5000, "18"))));
        assertEquals("moduloId", excepcion.getErrores().get(0).campo());
    }

    @Test
    void modificar_deberiaRechazarUnDocumentoHeredadoSinEspecializacion() {
        Documento heredado = new Documento();
        heredado.setDocumentoId(30);
        when(documentoRepositorio.buscarPorId(30)).thenReturn(Optional.of(heredado));

        ExcepcionValidacion excepcion = assertThrows(ExcepcionValidacion.class,
                () -> documentoServicio.modificar(30, comun(ModuloDocumento.CONTABILIDAD, null)));
        assertEquals("moduloId", excepcion.getErrores().get(0).campo());
    }

    @Test
    void modificar_noDeberiaRevalidarLosCodigosSriQueNoCambian_eIgnorarElEstado() {
        DocuEgre egre = new DocuEgre();
        egre.setDocumentoId(11);
        egre.setEstado(Boolean.FALSE);
        egre.setDimm(dimm(5000, "Tabla4", false));
        egre.setTipoComp("18");
        egre.setAmbien("1");
        egre.setTipoEmis("1");
        when(documentoRepositorio.buscarPorId(11)).thenReturn(Optional.of(egre));

        DocumentoDTO modificado = documentoServicio.modificar(11, new DocumentoDTO(null, null, "VN-Factura 2", 5,
                true, "rideFactura", (short) 2, true, (short) -1, true, ModuloDocumento.EGRESO_VENTAS, null, null,
                new DocuEgreDTO(5000, "18", (short) 50, true, true, true, true, "Factura", "1", "1", null, null, true),
                null, null, null));

        verify(dimmRepositorio, never()).buscarPorId(anyInt());
        verify(dimmRepositorio, never()).buscarActivoPorTablaYCodigo(anyString(), anyString(), any());
        verify(documentoRepositorio).buscarPorDescri("VN-Factura 2", 11);
        assertEquals("VN-Factura 2", egre.getDescri());
        assertEquals((short) 50, egre.getMaximoRegi());
        assertFalse(egre.getEstado());
        assertFalse(modificado.estado());
    }

    @Test
    void modificar_deberiaRechazarComoSuperiorAlMismoDocumento_oAUnDescendiente() {
        DocuTran padre = transaccion(16, null);
        DocuTran hijo = transaccion(17, 16);
        when(documentoRepositorio.buscarPorId(16)).thenReturn(Optional.of(padre));
        when(documentoRepositorio.buscarPorId(17)).thenReturn(Optional.of(hijo));

        ExcepcionValidacion propio = assertThrows(ExcepcionValidacion.class,
                () -> documentoServicio.modificar(16, comun(ModuloDocumento.CONTABILIDAD, 16)));
        ExcepcionValidacion descendiente = assertThrows(ExcepcionValidacion.class,
                () -> documentoServicio.modificar(16, comun(ModuloDocumento.CONTABILIDAD, 17)));

        assertEquals("documentoSupeId", propio.getErrores().get(0).campo());
        assertEquals("documentoSupeId", descendiente.getErrores().get(0).campo());
    }

    @Test
    void modificar_deberiaActualizarElTipoDeMovimiento() {
        DocuMoviIngr movimiento = new DocuMoviIngr();
        movimiento.setDocumentoId(6);
        movimiento.setTipo("PAGO-COBRO");
        when(documentoRepositorio.buscarPorId(6)).thenReturn(Optional.of(movimiento));

        documentoServicio.modificar(6, new DocumentoDTO(null, null, "CP-Pagos", 1, false, "formatoPago", (short) 1,
                false, (short) -1, null, ModuloDocumento.CUENTAS_POR_PAGAR, null, null, null, null, null, new DocuMoviDTO("ANTICIPO")));

        assertEquals("ANTICIPO", movimiento.getTipo());
        assertEquals("CP-Pagos", movimiento.getDescri());
    }

    // ---------- eliminar / activar ----------

    @Test
    void eliminar_yActivar_deberianCambiarSoloElEstado() {
        DocuIngr ingr = new DocuIngr();
        ingr.setDocumentoId(10);
        ingr.setEstado(Boolean.TRUE);
        when(documentoRepositorio.buscarPorId(10)).thenReturn(Optional.of(ingr));

        documentoServicio.eliminar(10);
        assertFalse(ingr.getEstado());

        assertTrue(documentoServicio.activar(10).estado());
    }

    // ---------- helpers ----------

    /** Los seis modulos existen y estan activos en PARAMETRO. */
    private void modulosActivos() {
        lenient().when(parametroRepositorio.buscarPorId(anyInt())).thenAnswer(invocacion -> {
            Integer id = invocacion.getArgument(0);
            String descri = switch (id) {
                case ModuloDocumento.CAJA -> "CAJA";
                case ModuloDocumento.CONTABILIDAD -> "CONTABILIDAD";
                case ModuloDocumento.EGRESO_VENTAS -> "EGRESO VENTAS";
                case ModuloDocumento.INGRESO_COMPRAS -> "INGRESO COMPRAS";
                case ModuloDocumento.CUENTAS_POR_COBRAR -> "CUENTAS POR COBRAR";
                default -> "CUENTAS POR PAGAR";
            };
            return Optional.of(modulo(id, descri, true));
        });
    }

    private Parametro modulo(Integer parametroId, String descri, boolean estado) {
        Parametro parametro = new Parametro();
        parametro.setParametroId(parametroId);
        parametro.setCodigo("Parametro-Modulos");
        parametro.setDescri(descri);
        parametro.setEstado(estado);
        return parametro;
    }

    /** Cualquier codigo consultado en DIMM existe y esta activo (salvo stubs mas especificos). */
    private void codigosSriValidos() {
        lenient().when(dimmRepositorio.buscarActivoPorTablaYCodigo(anyString(), anyString(), isNull()))
                .thenReturn(Optional.of(new Dimm()));
    }

    private Dimm dimm(Integer dimmId, String tablaRefe, boolean estado) {
        Dimm dimm = new Dimm();
        dimm.setDimmId(dimmId);
        dimm.setTablaRefe(tablaRefe);
        dimm.setEstado(estado);
        return dimm;
    }

    private DocuTran transaccion(Integer documentoId, Integer documentoSupeId) {
        DocuTran tran = new DocuTran();
        tran.setDocumentoId(documentoId);
        tran.setDocumentoSupeId(documentoSupeId);
        return tran;
    }

    private DocumentoDTO comun(Integer moduloId, Integer documentoSupeId) {
        return new DocumentoDTO(null, documentoSupeId, "CN-Diario", 1, false, "formatoCompIngreso", (short) 1, false,
                (short) 1, null, moduloId, null, null, null, null, null, null);
    }

    private DocumentoDTO conEgreso(DocuEgreDTO egreso) {
        return new DocumentoDTO(null, null, "VN-Factura", 1, false, "rideFactura", (short) 1, false, (short) -1,
                null, ModuloDocumento.EGRESO_VENTAS, null, null, egreso, null, null, null);
    }

    private DocuEgreDTO egreso(Integer dimmId, String tipoComp) {
        return new DocuEgreDTO(dimmId, tipoComp, (short) 100, true, true, true, true, "Factura", "1", "1", null, null,
                false);
    }
}
