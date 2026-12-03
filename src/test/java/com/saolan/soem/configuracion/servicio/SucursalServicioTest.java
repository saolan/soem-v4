package com.saolan.soem.configuracion.servicio;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;

import com.saolan.soem.compartido.dto.AsignacionAccesoDTO;
import com.saolan.soem.compartido.dto.ComboDTO;
import com.saolan.soem.compartido.dto.ParametrosBusqueda;
import com.saolan.soem.compartido.excepcion.ExcepcionConflicto;
import com.saolan.soem.compartido.excepcion.ExcepcionNoEncontrado;
import com.saolan.soem.compartido.excepcion.ExcepcionValidacion;
import com.saolan.soem.configuracion.dto.SucuBodeDTO;
import com.saolan.soem.configuracion.dto.SucuCertEmisDTO;
import com.saolan.soem.configuracion.dto.SucuPrecDTO;
import com.saolan.soem.configuracion.dto.SucursalDTO;
import com.saolan.soem.configuracion.dto.SucursalFiltroDTO;
import com.saolan.soem.configuracion.mapeador.SucuCertEmisMapeador;
import com.saolan.soem.configuracion.mapeador.SucuCertEmisMapeadorImpl;
import com.saolan.soem.configuracion.mapeador.SucursalMapeador;
import com.saolan.soem.configuracion.mapeador.SucursalMapeadorImpl;
import com.saolan.soem.configuracion.modelo.AlcancePrecio;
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

/**
 * Tests unitarios de {@link SucursalServicio}: mockea {@link SucursalRepositorio}
 * y {@link CertEmisRepositorio} (sin contenedor CDI ni base de datos) y usa los
 * mappers MapStruct reales ({@link SucursalMapeadorImpl}/{@link SucuCertEmisMapeadorImpl},
 * generados por el annotation processor al compilar), ya que su mapeo es
 * determinista y no aporta valor mockearlo.
 */
@ExtendWith(MockitoExtension.class)
class SucursalServicioTest {

    @Mock
    private SucursalRepositorio sucursalRepositorio;

    @Mock
    private CertEmisRepositorio certEmisRepositorio;

    @Mock
    private SucuCertEmisRepositorio sucuCertEmisRepositorio;

    @Mock
    private BodegaRepositorio bodegaRepositorio;

    @Mock
    private PrecioRepositorio precioRepositorio;

    @Spy
    private SucursalMapeador sucursalMapeador = new SucursalMapeadorImpl();

    @Spy
    private SucuCertEmisMapeador sucuCertEmisMapeador = new SucuCertEmisMapeadorImpl();

    @InjectMocks
    private SucursalServicio sucursalServicio;

    // ---------- crear ----------

    @Test
    void crear_deberiaGuardarSucursal_cuandoDatosValidos() {
        SucursalDTO dto = crearSucursalDTO(null, "S001", "1234567890001", false);
        when(sucursalRepositorio.buscarPorCodigo("S001", null)).thenReturn(Optional.empty());

        SucursalDTO resultado = sucursalServicio.crear(dto);

        assertEquals("S001", resultado.codigo());
        assertEquals("1234567890001", resultado.ruc());
        verify(sucursalRepositorio).crear(any(Sucursal.class));
    }

    @Test
    void crear_deberiaLanzarConflicto_cuandoCodigoDuplicado() {
        SucursalDTO dto = crearSucursalDTO(null, "S001", "1234567890001", false);
        when(sucursalRepositorio.buscarPorCodigo("S001", null)).thenReturn(Optional.of(new Sucursal()));

        ExcepcionConflicto excepcion = assertThrows(ExcepcionConflicto.class, () -> sucursalServicio.crear(dto));

        assertEquals(1, excepcion.getErrores().size());
        assertEquals("codigo", excepcion.getErrores().get(0).campo());
        verify(sucursalRepositorio, never()).crear(any());
    }

    @Test
    void crear_deberiaPermitirRucRepetido_porqueVariosEstablecimientosLoComparten() {
        // El servicio ya no consulta el RUC: con codigo y descripcion libres, la sucursal se crea.
        SucursalDTO dto = crearSucursalDTO(null, "S001", "1234567890001", false);

        SucursalDTO resultado = sucursalServicio.crear(dto);

        assertEquals("1234567890001", resultado.ruc());
        verify(sucursalRepositorio).buscarPorCodigo("S001", null);
        verify(sucursalRepositorio).buscarPorDescri("Sucursal Test", null);
        verify(sucursalRepositorio).crear(any(Sucursal.class));
        verifyNoMoreInteractions(sucursalRepositorio);
    }

    @Test
    void crear_deberiaLanzarConflicto_cuandoDescriDuplicada() {
        SucursalDTO dto = crearSucursalDTO(null, "S001", "1234567890001", false);
        when(sucursalRepositorio.buscarPorCodigo("S001", null)).thenReturn(Optional.empty());
        when(sucursalRepositorio.buscarPorDescri("Sucursal Test", null)).thenReturn(Optional.of(new Sucursal()));

        ExcepcionConflicto excepcion = assertThrows(ExcepcionConflicto.class, () -> sucursalServicio.crear(dto));

        assertEquals(1, excepcion.getErrores().size());
        assertEquals("descri", excepcion.getErrores().get(0).campo());
        verify(sucursalRepositorio, never()).crear(any());
    }

    @Test
    void crear_deberiaValidarYGuardarCodigoYDescriSinEspaciosExtremos() {
        SucursalDTO dto = crearSucursalDTO(null, "  S001 ", "  Sucursal Norte ", "1234567890001", false, true);

        SucursalDTO resultado = sucursalServicio.crear(dto);

        verify(sucursalRepositorio).buscarPorCodigo("S001", null);
        verify(sucursalRepositorio).buscarPorDescri("Sucursal Norte", null);
        assertEquals("S001", resultado.codigo());
        assertEquals("Sucursal Norte", resultado.descri());
    }

    @Test
    void crear_deberiaLanzarConflictoConDosErrores_cuandoCodigoYDescriDuplicados() {
        SucursalDTO dto = crearSucursalDTO(null, "S001", "1234567890001", false);
        when(sucursalRepositorio.buscarPorCodigo("S001", null)).thenReturn(Optional.of(new Sucursal()));
        when(sucursalRepositorio.buscarPorDescri("Sucursal Test", null)).thenReturn(Optional.of(new Sucursal()));

        ExcepcionConflicto excepcion = assertThrows(ExcepcionConflicto.class, () -> sucursalServicio.crear(dto));

        assertEquals(2, excepcion.getErrores().size());
    }

    @Test
    void crear_deberiaPermitirVariasMatrices_cuandoNuevaEsMatriz() {
        SucursalDTO dto = crearSucursalDTO(null, "S001", "1234567890001", true);
        when(sucursalRepositorio.buscarPorCodigo("S001", null)).thenReturn(Optional.empty());

        SucursalDTO resultado = sucursalServicio.crear(dto);

        assertTrue(resultado.matriz());
        verify(sucursalRepositorio).buscarPorCodigo("S001", null);
        verify(sucursalRepositorio).buscarPorDescri("Sucursal Test", null);
        verify(sucursalRepositorio).crear(any(Sucursal.class));
        verifyNoMoreInteractions(sucursalRepositorio);
    }

    // ---------- modificar ----------

    @Test
    void modificar_deberiaActualizarDatos() {
        Sucursal existente = crearSucursalEntidad(1, "S001", "1234567890001", false, true);
        SucursalDTO dto = crearSucursalDTO(1, "S002", "1234567890002", false);
        when(sucursalRepositorio.buscarPorId(1)).thenReturn(Optional.of(existente));
        when(sucursalRepositorio.buscarPorCodigo("S002", 1)).thenReturn(Optional.empty());

        SucursalDTO resultado = sucursalServicio.modificar(1, dto);

        assertEquals("S002", existente.getCodigo());
        assertEquals("S002", resultado.codigo());
    }

    @Test
    void modificar_deberiaVaciarLosCamposOpcionalesEnviadosEnNull_yConservarLosIgnorados() {
        // PUT es un reemplazo completo: un opcional en null se vacia (AGENTS.md, MAPSTRUCT).
        Sucursal existente = crearSucursalEntidad(1, "S001", "1234567890001", false, true);
        existente.setNombreCome("Nombre Comercial");
        existente.setLogoti("logo.png");
        existente.setObligaCont(Boolean.TRUE);
        SucursalDTO dto = crearSucursalDTO(1, "S001", "1234567890001", false, null);
        when(sucursalRepositorio.buscarPorId(1)).thenReturn(Optional.of(existente));
        when(sucursalRepositorio.buscarPorCodigo("S001", 1)).thenReturn(Optional.empty());

        sucursalServicio.modificar(1, dto);

        assertNull(existente.getNombreCome());
        assertNull(existente.getLogoti());
        assertNull(existente.getObligaCont());
        // estado no se modifica por PUT (se ignora en el mapeo): un null no lo toca.
        assertEquals(Boolean.TRUE, existente.getEstado());
    }

    @Test
    void modificar_deberiaLanzarNoEncontrado_cuandoSucursalNoExiste() {
        SucursalDTO dto = crearSucursalDTO(99, "S099", "1234567890099", false);
        when(sucursalRepositorio.buscarPorId(99)).thenReturn(Optional.empty());

        assertThrows(ExcepcionNoEncontrado.class, () -> sucursalServicio.modificar(99, dto));
        verify(sucursalRepositorio, never()).buscarPorCodigo(any(), any());
    }

    @Test
    void modificar_deberiaLanzarConflicto_cuandoCodigoPerteneceAOtraSucursal() {
        Sucursal existente = crearSucursalEntidad(1, "S001", "1234567890001", false, true);
        SucursalDTO dto = crearSucursalDTO(1, "S002", "1234567890001", false);
        when(sucursalRepositorio.buscarPorId(1)).thenReturn(Optional.of(existente));
        when(sucursalRepositorio.buscarPorCodigo("S002", 1)).thenReturn(Optional.of(crearSucursalEntidad(2, "S002", "otro", false, true)));

        assertThrows(ExcepcionConflicto.class, () -> sucursalServicio.modificar(1, dto));
    }

    @Test
    void modificar_deberiaLanzarConflicto_cuandoDescriPerteneceAOtraSucursal() {
        Sucursal existente = crearSucursalEntidad(1, "S001", "1234567890001", false, true);
        SucursalDTO dto = crearSucursalDTO(1, "S001", "1234567890001", false);
        when(sucursalRepositorio.buscarPorId(1)).thenReturn(Optional.of(existente));
        when(sucursalRepositorio.buscarPorCodigo("S001", 1)).thenReturn(Optional.empty());
        when(sucursalRepositorio.buscarPorDescri("Sucursal Test", 1)).thenReturn(Optional.of(crearSucursalEntidad(2, "S002", "otro", false, true)));

        ExcepcionConflicto excepcion = assertThrows(ExcepcionConflicto.class, () -> sucursalServicio.modificar(1, dto));

        assertEquals("descri", excepcion.getErrores().get(0).campo());
    }

    @Test
    void modificar_deberiaGuardarCodigoYDescriSinEspaciosExtremos() {
        Sucursal existente = crearSucursalEntidad(1, "S001", "1234567890001", false, true);
        SucursalDTO dto = crearSucursalDTO(1, " S002  ", " Sucursal Sur ", "1234567890001", false, true);
        when(sucursalRepositorio.buscarPorId(1)).thenReturn(Optional.of(existente));

        sucursalServicio.modificar(1, dto);

        verify(sucursalRepositorio).buscarPorCodigo("S002", 1);
        verify(sucursalRepositorio).buscarPorDescri("Sucursal Sur", 1);
        assertEquals("S002", existente.getCodigo());
        assertEquals("Sucursal Sur", existente.getDescri());
    }

    @Test
    void modificar_deberiaConservarOtrasMatrices_cuandoPasaASerMatriz() {
        Sucursal existente = crearSucursalEntidad(1, "S001", "1234567890001", false, true);
        SucursalDTO dto = crearSucursalDTO(1, "S001", "1234567890001", true);
        when(sucursalRepositorio.buscarPorId(1)).thenReturn(Optional.of(existente));
        when(sucursalRepositorio.buscarPorCodigo("S001", 1)).thenReturn(Optional.empty());

        sucursalServicio.modificar(1, dto);

        assertTrue(existente.getMatriz());
        verify(sucursalRepositorio).buscarPorId(1);
        verify(sucursalRepositorio).buscarPorCodigo("S001", 1);
        verify(sucursalRepositorio).buscarPorDescri("Sucursal Test", 1);
        verifyNoMoreInteractions(sucursalRepositorio);
    }

    // ---------- eliminar ----------

    @Test
    void eliminar_deberiaMarcarEstadoFalse() {
        Sucursal existente = crearSucursalEntidad(1, "S001", "1234567890001", false, true);
        when(sucursalRepositorio.buscarPorId(1)).thenReturn(Optional.of(existente));

        sucursalServicio.eliminar(1);

        assertFalse(existente.getEstado());
    }

    @Test
    void eliminar_deberiaLanzarConflicto_cuandoEsLaUltimaMatrizActiva() {
        Sucursal matriz = crearSucursalEntidad(1, "S001", "1234567890001", true, true);
        when(sucursalRepositorio.buscarPorId(1)).thenReturn(Optional.of(matriz));
        when(sucursalRepositorio.buscarIdsMatricesActivasParaActualizar()).thenReturn(List.of(1));

        ExcepcionConflicto excepcion = assertThrows(ExcepcionConflicto.class, () -> sucursalServicio.eliminar(1));

        assertEquals("No se puede desactivar la última sucursal matriz activa", excepcion.getMessage());
        assertTrue(matriz.getEstado());
    }

    @Test
    void eliminar_deberiaDesactivarLaMatriz_cuandoQuedaOtraMatrizActiva() {
        Sucursal matriz = crearSucursalEntidad(1, "S001", "1234567890001", true, true);
        when(sucursalRepositorio.buscarPorId(1)).thenReturn(Optional.of(matriz));
        when(sucursalRepositorio.buscarIdsMatricesActivasParaActualizar()).thenReturn(List.of(1, 2));

        sucursalServicio.eliminar(1);

        assertFalse(matriz.getEstado());
    }

    @Test
    void eliminar_noDeberiaConsultarMatrices_cuandoLaSucursalNoEsMatriz() {
        Sucursal sucursal = crearSucursalEntidad(1, "S001", "1234567890001", false, true);
        when(sucursalRepositorio.buscarPorId(1)).thenReturn(Optional.of(sucursal));

        sucursalServicio.eliminar(1);

        verify(sucursalRepositorio, never()).buscarIdsMatricesActivasParaActualizar();
    }

    @Test
    void eliminar_deberiaSerIdempotente_cuandoLaMatrizYaEstaInactiva() {
        Sucursal matrizInactiva = crearSucursalEntidad(1, "S001", "1234567890001", true, false);
        when(sucursalRepositorio.buscarPorId(1)).thenReturn(Optional.of(matrizInactiva));

        sucursalServicio.eliminar(1);

        verify(sucursalRepositorio, never()).buscarIdsMatricesActivasParaActualizar();
        assertFalse(matrizInactiva.getEstado());
    }

    @Test
    void eliminar_deberiaLanzarNoEncontrado_cuandoNoExiste() {
        when(sucursalRepositorio.buscarPorId(99)).thenReturn(Optional.empty());

        assertThrows(ExcepcionNoEncontrado.class, () -> sucursalServicio.eliminar(99));
    }

    // ---------- estado (solo eliminar/activar) ----------

    @Test
    void crear_deberiaCrearActiva_aunqueElDtoIndiqueInactiva() {
        SucursalDTO dto = crearSucursalDTO(null, "S001", "1234567890001", false, false);
        when(sucursalRepositorio.buscarPorCodigo("S001", null)).thenReturn(Optional.empty());

        SucursalDTO resultado = sucursalServicio.crear(dto);

        assertTrue(resultado.estado());
    }

    @Test
    void modificar_noDeberiaDesactivar_cuandoElDtoIndicaInactiva() {
        Sucursal existente = crearSucursalEntidad(1, "S001", "1234567890001", false, true);
        SucursalDTO dto = crearSucursalDTO(1, "S001", "1234567890001", false, false);
        when(sucursalRepositorio.buscarPorId(1)).thenReturn(Optional.of(existente));
        when(sucursalRepositorio.buscarPorCodigo("S001", 1)).thenReturn(Optional.empty());

        sucursalServicio.modificar(1, dto);

        assertTrue(existente.getEstado());
    }

    @Test
    void modificar_noDeberiaReactivar_cuandoElDtoIndicaActiva() {
        Sucursal existente = crearSucursalEntidad(1, "S001", "1234567890001", false, false);
        SucursalDTO dto = crearSucursalDTO(1, "S001", "1234567890001", false, true);
        when(sucursalRepositorio.buscarPorId(1)).thenReturn(Optional.of(existente));
        when(sucursalRepositorio.buscarPorCodigo("S001", 1)).thenReturn(Optional.empty());

        sucursalServicio.modificar(1, dto);

        assertFalse(existente.getEstado());
    }

    @Test
    void activar_deberiaMarcarEstadoTrue() {
        Sucursal existente = crearSucursalEntidad(1, "S001", "1234567890001", false, false);
        when(sucursalRepositorio.buscarPorId(1)).thenReturn(Optional.of(existente));

        SucursalDTO resultado = sucursalServicio.activar(1);

        assertTrue(existente.getEstado());
        assertTrue(resultado.estado());
    }

    @Test
    void activar_deberiaLanzarNoEncontrado_cuandoNoExiste() {
        when(sucursalRepositorio.buscarPorId(99)).thenReturn(Optional.empty());

        assertThrows(ExcepcionNoEncontrado.class, () -> sucursalServicio.activar(99));
    }

    // ---------- consultas ----------

    @Test
    void buscarPorId_deberiaLanzarNoEncontrado_cuandoNoExiste() {
        when(sucursalRepositorio.buscarPorId(99)).thenReturn(Optional.empty());

        assertThrows(ExcepcionNoEncontrado.class, () -> sucursalServicio.buscarPorId(99));
    }

    @Test
    void buscarPorId_deberiaRetornarDTO_cuandoExiste() {
        Sucursal existente = crearSucursalEntidad(1, "S001", "1234567890001", false, true);
        when(sucursalRepositorio.buscarPorId(1)).thenReturn(Optional.of(existente));

        SucursalDTO resultado = sucursalServicio.buscarPorId(1);

        assertEquals("S001", resultado.codigo());
    }

    @Test
    void buscar_deberiaDelegarEnRepositorioYMapear() {
        SucursalFiltroDTO filtro = new SucursalFiltroDTO(null, null, null, null, null);
        ParametrosBusqueda parametrosBusqueda = new ParametrosBusqueda(1, 20, "descri", "asc");
        when(sucursalRepositorio.buscarPaginado(filtro, parametrosBusqueda))
                .thenReturn(List.of(crearSucursalEntidad(1, "S001", "1234567890001", false, true)));

        List<SucursalDTO> resultado = sucursalServicio.buscar(filtro, parametrosBusqueda);

        assertEquals(1, resultado.size());
        assertEquals("S001", resultado.get(0).codigo());
    }

    @Test
    void contar_deberiaDelegarEnRepositorio() {
        SucursalFiltroDTO filtro = new SucursalFiltroDTO(null, null, null, null, null);
        when(sucursalRepositorio.contar(filtro)).thenReturn(5L);

        assertEquals(5L, sucursalServicio.contar(filtro));
    }

    @Test
    void combo_deberiaDelegarEnRepositorio() {
        when(sucursalRepositorio.buscarCombo()).thenReturn(List.of(new ComboDTO(1, "Sucursal Test")));

        List<ComboDTO> resultado = sucursalServicio.combo();

        assertEquals(1, resultado.size());
        assertEquals("Sucursal Test", resultado.get(0).etiqueta());
    }

    // ---------- certificado emisor ----------

    @Test
    void obtenerCertificadoEmisor_deberiaLanzarNoEncontrado_cuandoSucursalNoTieneCertificado() {
        Sucursal sucursal = crearSucursalEntidad(1, "S001", "1234567890001", false, true);
        when(sucursalRepositorio.buscarPorId(1)).thenReturn(Optional.of(sucursal));

        assertThrows(ExcepcionNoEncontrado.class, () -> sucursalServicio.obtenerCertificadoEmisor(1));
    }

    @Test
    void obtenerCertificadoEmisor_deberiaRetornarDTOSinClave_cuandoTieneCertificado() {
        Sucursal sucursal = crearSucursalEntidad(1, "S001", "1234567890001", false, true);
        SucuCertEmis certificado = crearCertificadoEntidad(sucursal, crearCertEmisEntidad(10, true), "clave-secreta");
        when(sucuCertEmisRepositorio.buscarPorSucursal(1)).thenReturn(Optional.of(certificado));
        when(sucursalRepositorio.buscarPorId(1)).thenReturn(Optional.of(sucursal));

        SucuCertEmisDTO resultado = sucursalServicio.obtenerCertificadoEmisor(1);

        assertEquals("ruta-test", resultado.ruta());
        assertNull(resultado.clave(), "la clave del certificado nunca debe salir en el DTO");
    }

    @Test
    void guardarCertificadoEmisor_deberiaCrearCertificadoNuevo_cuandoSucursalNoTieneUno() {
        Sucursal sucursal = crearSucursalEntidad(1, "S001", "1234567890001", false, true);
        CertEmis certEmisActivo = crearCertEmisEntidad(10, true);
        SucuCertEmisDTO dto = new SucuCertEmisDTO(10, "ruta-nueva", "descripción nueva", "clave-nueva");
        when(sucursalRepositorio.buscarPorId(1)).thenReturn(Optional.of(sucursal));
        when(certEmisRepositorio.buscarPorId(10)).thenReturn(Optional.of(certEmisActivo));

        SucuCertEmisDTO resultado = sucursalServicio.guardarCertificadoEmisor(1, dto);

        assertEquals("ruta-nueva", resultado.ruta());
        ArgumentCaptor<SucuCertEmis> creado = ArgumentCaptor.forClass(SucuCertEmis.class);
        verify(sucuCertEmisRepositorio).crear(creado.capture());
        assertEquals(sucursal, creado.getValue().getSucursal());
        assertEquals("clave-nueva", creado.getValue().getClave());
    }

    @Test
    void guardarCertificadoEmisor_deberiaLanzarValidacion_cuandoCertificadoNuevoSinClave() {
        // La validación de clave ocurre antes de resolver el CertEmis: no se
        // stubea certEmisRepositorio porque nunca llega a invocarse.
        Sucursal sucursal = crearSucursalEntidad(1, "S001", "1234567890001", false, true);
        SucuCertEmisDTO dto = new SucuCertEmisDTO(10, "ruta-nueva", "descripción nueva", "");
        when(sucursalRepositorio.buscarPorId(1)).thenReturn(Optional.of(sucursal));

        ExcepcionValidacion excepcion = assertThrows(ExcepcionValidacion.class,
                () -> sucursalServicio.guardarCertificadoEmisor(1, dto));

        assertEquals("certificadoEmisor.clave", excepcion.getErrores().get(0).campo());
    }

    @Test
    void guardarCertificadoEmisor_deberiaConservarClaveExistente_cuandoClaveLlegaVacia() {
        Sucursal sucursal = crearSucursalEntidad(1, "S001", "1234567890001", false, true);
        CertEmis certEmisActivo = crearCertEmisEntidad(10, true);
        SucuCertEmis certificadoExistente = crearCertificadoEntidad(sucursal, certEmisActivo, "clave-existente");
        when(sucuCertEmisRepositorio.buscarPorSucursal(1)).thenReturn(Optional.of(certificadoExistente));
        SucuCertEmisDTO dto = new SucuCertEmisDTO(10, "ruta-actualizada", "descripción actualizada", "");
        when(sucursalRepositorio.buscarPorId(1)).thenReturn(Optional.of(sucursal));
        when(certEmisRepositorio.buscarPorId(10)).thenReturn(Optional.of(certEmisActivo));

        sucursalServicio.guardarCertificadoEmisor(1, dto);

        assertEquals("clave-existente", certificadoExistente.getClave());
        assertEquals("ruta-actualizada", certificadoExistente.getRuta());
    }

    @Test
    void guardarCertificadoEmisor_deberiaLanzarValidacion_cuandoCertEmisNoExiste() {
        Sucursal sucursal = crearSucursalEntidad(1, "S001", "1234567890001", false, true);
        SucuCertEmisDTO dto = new SucuCertEmisDTO(999, "ruta", "descripción", "clave");
        when(sucursalRepositorio.buscarPorId(1)).thenReturn(Optional.of(sucursal));
        when(certEmisRepositorio.buscarPorId(999)).thenReturn(Optional.empty());

        ExcepcionValidacion excepcion = assertThrows(ExcepcionValidacion.class,
                () -> sucursalServicio.guardarCertificadoEmisor(1, dto));

        assertEquals("certificadoEmisor.certEmisId", excepcion.getErrores().get(0).campo());
    }

    @Test
    void guardarCertificadoEmisor_deberiaLanzarValidacion_cuandoCertEmisInactivo() {
        Sucursal sucursal = crearSucursalEntidad(1, "S001", "1234567890001", false, true);
        CertEmis certEmisInactivo = crearCertEmisEntidad(10, false);
        SucuCertEmisDTO dto = new SucuCertEmisDTO(10, "ruta", "descripción", "clave");
        when(sucursalRepositorio.buscarPorId(1)).thenReturn(Optional.of(sucursal));
        when(certEmisRepositorio.buscarPorId(10)).thenReturn(Optional.of(certEmisInactivo));

        ExcepcionValidacion excepcion = assertThrows(ExcepcionValidacion.class,
                () -> sucursalServicio.guardarCertificadoEmisor(1, dto));

        assertEquals("certificadoEmisor.certEmisId", excepcion.getErrores().get(0).campo());
    }

    @Test
    void eliminarCertificadoEmisor_deberiaQuitarCertificado_cuandoExiste() {
        Sucursal sucursal = crearSucursalEntidad(1, "S001", "1234567890001", false, true);
        SucuCertEmis certificado = crearCertificadoEntidad(sucursal, crearCertEmisEntidad(10, true), "clave");
        when(sucursalRepositorio.buscarPorId(1)).thenReturn(Optional.of(sucursal));
        when(sucuCertEmisRepositorio.buscarPorSucursal(1)).thenReturn(Optional.of(certificado));

        sucursalServicio.eliminarCertificadoEmisor(1);

        verify(sucuCertEmisRepositorio).eliminar(certificado);
    }

    @Test
    void guardarCertificadoEmisor_noDeberiaPersistirDeNuevo_cuandoElCertificadoYaExiste() {
        Sucursal sucursal = crearSucursalEntidad(1, "S001", "1234567890001", false, true);
        CertEmis certEmisActivo = crearCertEmisEntidad(10, true);
        SucuCertEmis existente = crearCertificadoEntidad(sucursal, certEmisActivo, "clave");
        when(sucursalRepositorio.buscarPorId(1)).thenReturn(Optional.of(sucursal));
        when(sucuCertEmisRepositorio.buscarPorSucursal(1)).thenReturn(Optional.of(existente));
        when(certEmisRepositorio.buscarPorId(10)).thenReturn(Optional.of(certEmisActivo));

        sucursalServicio.guardarCertificadoEmisor(1, new SucuCertEmisDTO(10, "ruta", "descripción", ""));

        verify(sucuCertEmisRepositorio, never()).crear(any());
    }

    @Test
    void eliminarCertificadoEmisor_deberiaLanzarNoEncontrado_cuandoNoTieneCertificado() {
        Sucursal sucursal = crearSucursalEntidad(1, "S001", "1234567890001", false, true);
        when(sucursalRepositorio.buscarPorId(1)).thenReturn(Optional.of(sucursal));

        assertThrows(ExcepcionNoEncontrado.class, () -> sucursalServicio.eliminarCertificadoEmisor(1));
    }

    // ---------- bodegas ----------

    @Test
    void bodegas_deberiaDelegarEnRepositorio() {
        when(sucursalRepositorio.buscarPorId(1)).thenReturn(Optional.of(crearSucursalEntidad(1, "S001", "1234567890001", false, true)));
        when(sucursalRepositorio.buscarBodegas(1)).thenReturn(List.of(new SucuBodeDTO(1, "Bodega No.1", true)));

        assertEquals(1, sucursalServicio.bodegas(1).size());
    }

    @Test
    void bodegas_deberiaLanzarNoEncontrado_cuandoLaSucursalNoExiste() {
        when(sucursalRepositorio.buscarPorId(99)).thenReturn(Optional.empty());

        assertThrows(ExcepcionNoEncontrado.class, () -> sucursalServicio.bodegas(99));
    }

    @Test
    void reemplazarBodegas_deberiaAplicarPorDiferencia() {
        Sucursal sucursal = crearSucursalEntidad(1, "S001", "1234567890001", false, true);
        SucuBode conservada = agregarBodega(sucursal, crearBodegaEntidad(1, true), true);
        agregarBodega(sucursal, crearBodegaEntidad(3, true), true);
        when(sucursalRepositorio.buscarPorId(1)).thenReturn(Optional.of(sucursal));
        when(bodegaRepositorio.buscarPorId(2)).thenReturn(Optional.of(crearBodegaEntidad(2, true)));

        sucursalServicio.reemplazarBodegas(1, List.of(new AsignacionAccesoDTO(1, true), new AsignacionAccesoDTO(2, true)));

        assertEquals(2, sucursal.getBodegas().size());
        assertSame(conservada, sucursal.getBodegas().get(0));
        assertEquals(2, sucursal.getBodegas().get(1).getBodega().getBodegaId());
        verify(bodegaRepositorio, never()).buscarPorId(1);
    }

    @Test
    void reemplazarBodegas_deberiaLanzarValidacion_cuandoLaBodegaNoExiste() {
        when(sucursalRepositorio.buscarPorId(1)).thenReturn(Optional.of(crearSucursalEntidad(1, "S001", "1234567890001", false, true)));
        when(bodegaRepositorio.buscarPorId(99)).thenReturn(Optional.empty());

        ExcepcionValidacion excepcion = assertThrows(ExcepcionValidacion.class,
                () -> sucursalServicio.reemplazarBodegas(1, List.of(new AsignacionAccesoDTO(99, true))));
        assertEquals("bodegas", excepcion.getErrores().get(0).campo());
    }

    @Test
    void reemplazarBodegas_deberiaLanzarValidacion_cuandoSeHabilitaUnaBodegaInactiva() {
        when(sucursalRepositorio.buscarPorId(1)).thenReturn(Optional.of(crearSucursalEntidad(1, "S001", "1234567890001", false, true)));
        when(bodegaRepositorio.buscarPorId(2)).thenReturn(Optional.of(crearBodegaEntidad(2, false)));

        ExcepcionValidacion excepcion = assertThrows(ExcepcionValidacion.class,
                () -> sucursalServicio.reemplazarBodegas(1, List.of(new AsignacionAccesoDTO(2, true))));
        assertEquals("bodegas", excepcion.getErrores().get(0).campo());
    }

    @Test
    void reemplazarBodegas_deberiaLanzarValidacion_cuandoSeRehabilitaUnaBodegaInactiva() {
        Sucursal sucursal = crearSucursalEntidad(1, "S001", "1234567890001", false, true);
        agregarBodega(sucursal, crearBodegaEntidad(2, false), false);
        when(sucursalRepositorio.buscarPorId(1)).thenReturn(Optional.of(sucursal));

        assertThrows(ExcepcionValidacion.class,
                () -> sucursalServicio.reemplazarBodegas(1, List.of(new AsignacionAccesoDTO(2, true))));
    }

    @Test
    void reemplazarBodegas_deberiaPermitirDeshabilitarUnaBodegaInactiva() {
        Sucursal sucursal = crearSucursalEntidad(1, "S001", "1234567890001", false, true);
        SucuBode asignada = agregarBodega(sucursal, crearBodegaEntidad(2, false), true);
        when(sucursalRepositorio.buscarPorId(1)).thenReturn(Optional.of(sucursal));

        sucursalServicio.reemplazarBodegas(1, List.of(new AsignacionAccesoDTO(2, false)));

        assertFalse(asignada.getAcceso());
    }

    @Test
    void reemplazarBodegas_deberiaLanzarValidacion_cuandoLaBodegaEstaRepetida() {
        when(sucursalRepositorio.buscarPorId(1)).thenReturn(Optional.of(crearSucursalEntidad(1, "S001", "1234567890001", false, true)));

        ExcepcionValidacion excepcion = assertThrows(ExcepcionValidacion.class, () -> sucursalServicio.reemplazarBodegas(1,
                List.of(new AsignacionAccesoDTO(1, true), new AsignacionAccesoDTO(1, false))));
        assertEquals("bodegas", excepcion.getErrores().get(0).campo());
    }

    // ---------- precios ----------

    @Test
    void precios_deberiaDelegarEnRepositorio() {
        when(sucursalRepositorio.buscarPorId(1)).thenReturn(Optional.of(crearSucursalEntidad(1, "S001", "1234567890001", false, true)));
        when(sucursalRepositorio.buscarPrecios(1)).thenReturn(List.of(new SucuPrecDTO(1, "Unidad", true)));

        assertEquals(1, sucursalServicio.precios(1).size());
    }

    @Test
    void precios_deberiaLanzarNoEncontrado_cuandoLaSucursalNoExiste() {
        when(sucursalRepositorio.buscarPorId(99)).thenReturn(Optional.empty());

        assertThrows(ExcepcionNoEncontrado.class, () -> sucursalServicio.precios(99));
    }

    @Test
    void reemplazarPrecios_deberiaAplicarPorDiferencia() {
        Sucursal sucursal = crearSucursalEntidad(1, "S001", "1234567890001", false, true);
        SucuPrec conservada = agregarPrecio(sucursal, crearPrecioEntidad(1, true), true);
        agregarPrecio(sucursal, crearPrecioEntidad(3, true), true);
        when(sucursalRepositorio.buscarPorId(1)).thenReturn(Optional.of(sucursal));
        when(precioRepositorio.buscarPorId(2)).thenReturn(Optional.of(crearPrecioEntidad(2, true)));

        sucursalServicio.reemplazarPrecios(1, List.of(new AsignacionAccesoDTO(1, true), new AsignacionAccesoDTO(2, true)));

        assertEquals(2, sucursal.getPrecios().size());
        assertSame(conservada, sucursal.getPrecios().get(0));
        assertEquals(2, sucursal.getPrecios().get(1).getPrecio().getPrecioId());
        verify(precioRepositorio, never()).buscarPorId(1);
    }

    @Test
    void reemplazarPrecios_deberiaLanzarValidacion_cuandoLaListaNoExiste() {
        when(sucursalRepositorio.buscarPorId(1)).thenReturn(Optional.of(crearSucursalEntidad(1, "S001", "1234567890001", false, true)));
        when(precioRepositorio.buscarPorId(99)).thenReturn(Optional.empty());

        ExcepcionValidacion excepcion = assertThrows(ExcepcionValidacion.class,
                () -> sucursalServicio.reemplazarPrecios(1, List.of(new AsignacionAccesoDTO(99, true))));
        assertEquals("precios", excepcion.getErrores().get(0).campo());
    }

    @Test
    void reemplazarPrecios_deberiaLanzarValidacion_cuandoSeHabilitaUnaListaInactiva() {
        when(sucursalRepositorio.buscarPorId(1)).thenReturn(Optional.of(crearSucursalEntidad(1, "S001", "1234567890001", false, true)));
        when(precioRepositorio.buscarPorId(2)).thenReturn(Optional.of(crearPrecioEntidad(2, false)));

        ExcepcionValidacion excepcion = assertThrows(ExcepcionValidacion.class,
                () -> sucursalServicio.reemplazarPrecios(1, List.of(new AsignacionAccesoDTO(2, true))));
        assertEquals("precios", excepcion.getErrores().get(0).campo());
    }

    @Test
    void reemplazarPrecios_deberiaPermitirDeshabilitarUnaListaInactiva() {
        Sucursal sucursal = crearSucursalEntidad(1, "S001", "1234567890001", false, true);
        SucuPrec asignada = agregarPrecio(sucursal, crearPrecioEntidad(2, false), true);
        when(sucursalRepositorio.buscarPorId(1)).thenReturn(Optional.of(sucursal));

        sucursalServicio.reemplazarPrecios(1, List.of(new AsignacionAccesoDTO(2, false)));

        assertFalse(asignada.getAcceso());
    }

    // ---------- helpers ----------

    private Precio crearPrecioEntidad(Integer precioId, boolean estado) {
        Precio precio = new Precio();
        precio.setPrecioId(precioId);
        precio.setCodigo("P" + precioId);
        precio.setDescri("Precio " + precioId);
        precio.setAlcanc(AlcancePrecio.NINGUNO);
        precio.setFactor(BigDecimal.ONE);
        precio.setEstado(estado);
        return precio;
    }

    private SucuPrec agregarPrecio(Sucursal sucursal, Precio precio, boolean acceso) {
        SucuPrec sucuPrec = new SucuPrec();
        sucuPrec.setSucursal(sucursal);
        sucuPrec.setPrecio(precio);
        sucuPrec.setAcceso(acceso);
        sucursal.getPrecios().add(sucuPrec);
        return sucuPrec;
    }

    private Bodega crearBodegaEntidad(Integer bodegaId, boolean estado) {
        Bodega bodega = new Bodega();
        bodega.setBodegaId(bodegaId);
        bodega.setDescri("Bodega " + bodegaId);
        bodega.setEstado(estado);
        return bodega;
    }

    private SucuBode agregarBodega(Sucursal sucursal, Bodega bodega, boolean acceso) {
        SucuBode sucuBode = new SucuBode();
        sucuBode.setSucursal(sucursal);
        sucuBode.setBodega(bodega);
        sucuBode.setAcceso(acceso);
        sucursal.getBodegas().add(sucuBode);
        return sucuBode;
    }

    private SucursalDTO crearSucursalDTO(Integer sucursalId, String codigo, String ruc, boolean matriz) {
        return crearSucursalDTO(sucursalId, codigo, ruc, matriz, true);
    }

    private SucursalDTO crearSucursalDTO(Integer sucursalId, String codigo, String ruc, boolean matriz, Boolean estado) {
        return crearSucursalDTO(sucursalId, codigo, "Sucursal Test", ruc, matriz, estado);
    }

    private SucursalDTO crearSucursalDTO(Integer sucursalId, String codigo, String descri, String ruc, boolean matriz,
            Boolean estado) {
        return new SucursalDTO(sucursalId, codigo, matriz, descri, ruc, "Razón Social Test",
                null, "Quito", "Av. de Prueba 123", "Av. de Prueba 123", "0999999999", null,
                "correo@test.com", "Representante Test", "0999999999", "Dirección Representante Test",
                ruc, null, null, null, estado);
    }

    private Sucursal crearSucursalEntidad(Integer sucursalId, String codigo, String ruc, boolean matriz, boolean estado) {
        Sucursal sucursal = new Sucursal();
        sucursal.setSucursalId(sucursalId);
        sucursal.setCodigo(codigo);
        sucursal.setRuc(ruc);
        sucursal.setMatriz(matriz);
        sucursal.setEstado(estado);
        sucursal.setDescri("Sucursal Test");
        sucursal.setRazonSoci("Razón Social Test");
        sucursal.setCiudad("Quito");
        sucursal.setDirecc("Av. de Prueba 123");
        sucursal.setDireccEsta("Av. de Prueba 123");
        sucursal.setTelef1("0999999999");
        sucursal.setCorreo("correo@test.com");
        sucursal.setRepres("Representante Test");
        sucursal.setRepresCedu("0999999999");
        sucursal.setRepresDire("Dirección Representante Test");
        sucursal.setRucCont(ruc);
        return sucursal;
    }

    private CertEmis crearCertEmisEntidad(Integer certEmisId, boolean estado) {
        CertEmis certEmis = new CertEmis();
        certEmis.setCertEmisId(certEmisId);
        certEmis.setEstado(estado);
        certEmis.setDescri("Certificado Test");
        certEmis.setCertCn("CN Test");
        certEmis.setCertOu("OU Test");
        certEmis.setCertO("O Test");
        certEmis.setCertC("EC");
        certEmis.setCertOid("1.2.3.4");
        certEmis.setCertOrganiIden("2.5.4.97");
        return certEmis;
    }

    private SucuCertEmis crearCertificadoEntidad(Sucursal sucursal, CertEmis certEmis, String clave) {
        SucuCertEmis certificado = new SucuCertEmis();
        certificado.setSucursal(sucursal);
        certificado.setCertEmis(certEmis);
        certificado.setRuta("ruta-test");
        certificado.setDescri("Certificado de la sucursal");
        certificado.setClave(clave);
        return certificado;
    }
}
