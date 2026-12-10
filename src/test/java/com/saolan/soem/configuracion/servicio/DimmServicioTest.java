package com.saolan.soem.configuracion.servicio;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;

import com.saolan.soem.compartido.dto.ComboDTO;
import com.saolan.soem.compartido.dto.ParametrosBusqueda;
import com.saolan.soem.compartido.excepcion.ExcepcionConflicto;
import com.saolan.soem.compartido.excepcion.ExcepcionNoEncontrado;
import com.saolan.soem.compartido.excepcion.ExcepcionValidacion;
import com.saolan.soem.configuracion.dto.DimmDTO;
import com.saolan.soem.configuracion.dto.DimmFiltroDTO;
import com.saolan.soem.configuracion.mapeador.DimmMapeador;
import com.saolan.soem.configuracion.mapeador.DimmMapeadorImpl;
import com.saolan.soem.configuracion.modelo.Dimm;
import com.saolan.soem.configuracion.repositorio.DimmRepositorio;

/**
 * Tests unitarios de {@link DimmServicio}: mockea {@link DimmRepositorio} y
 * usa el mapper MapStruct real ({@link DimmMapeadorImpl}).
 */
@ExtendWith(MockitoExtension.class)
class DimmServicioTest {

    @Mock
    private DimmRepositorio dimmRepositorio;

    @Spy
    private DimmMapeador dimmMapeador = new DimmMapeadorImpl();

    @InjectMocks
    private DimmServicio dimmServicio;

    // ---------- consultas ----------

    @Test
    void buscar_deberiaMapearResultadosADto_conElIdDelSuperior() {
        Dimm superior = dimm(100, "Tabla12", "1", true);
        Dimm hijo = dimm(101, "Tabla12", "2", true);
        hijo.setDimmSupe(superior);
        DimmFiltroDTO filtro = new DimmFiltroDTO("Tabla12", null, null, null);
        ParametrosBusqueda parametros = new ParametrosBusqueda(1, 20, "tablaRefe", "asc");
        when(dimmRepositorio.buscarPaginado(filtro, parametros)).thenReturn(List.of(hijo));

        List<DimmDTO> resultado = dimmServicio.buscar(filtro, parametros);

        assertEquals(101, resultado.get(0).dimmId());
        assertEquals(100, resultado.get(0).dimmSupeId());
        assertEquals(new BigDecimal("15"), resultado.get(0).porcen());
    }

    @Test
    void combo_deberiaQuitarEspaciosALaTabla() {
        when(dimmRepositorio.buscarCombo("Tabla13")).thenReturn(List.of(new ComboDTO(14000, "01 - Sin utilizacion")));

        assertEquals(1, dimmServicio.combo(" Tabla13 ").size());
    }

    @Test
    void buscarPorId_deberiaLanzarNoEncontrado_cuandoNoExiste() {
        when(dimmRepositorio.buscarPorId(99)).thenReturn(Optional.empty());

        assertThrows(ExcepcionNoEncontrado.class, () -> dimmServicio.buscarPorId(99));
    }

    // ---------- crear ----------

    @Test
    void crear_deberiaGuardarConElIdManual_activo_yTextosSinEspacios() {
        when(dimmRepositorio.buscarPorId(13016)).thenReturn(Optional.empty());

        DimmDTO creado = dimmServicio.crear(new DimmDTO(13016, null, " Tabla12 ", " Porcentajes de iva ", " 9 ",
                " Iva 16% ", new BigDecimal("16"), (short) 1, null, null, false));

        assertEquals(13016, creado.dimmId());
        assertEquals("Tabla12", creado.tablaRefe());
        assertEquals("9", creado.codigo());
        assertEquals("Iva 16%", creado.descri());
        assertTrue(creado.estado());
        verify(dimmRepositorio).buscarActivoPorTablaYCodigo("Tabla12", "9", null);
        verify(dimmRepositorio).crear(any(Dimm.class));
    }

    @Test
    void crear_deberiaLanzarConflicto_cuandoElIdYaExiste() {
        when(dimmRepositorio.buscarPorId(13015)).thenReturn(Optional.of(dimm(13015, "Tabla12", "4", true)));

        ExcepcionConflicto excepcion = assertThrows(ExcepcionConflicto.class, () -> dimmServicio.crear(dto(13015, null)));
        assertEquals("dimmId", excepcion.getErrores().get(0).campo());
        verify(dimmRepositorio, never()).crear(any(Dimm.class));
    }

    @Test
    void crear_deberiaLanzarConflicto_cuandoElCodigoActivoYaExisteEnLaTabla() {
        when(dimmRepositorio.buscarPorId(13016)).thenReturn(Optional.empty());
        when(dimmRepositorio.buscarActivoPorTablaYCodigo("Tabla12", "4", null))
                .thenReturn(Optional.of(dimm(13015, "Tabla12", "4", true)));

        ExcepcionConflicto excepcion = assertThrows(ExcepcionConflicto.class, () -> dimmServicio.crear(dto(13016, null)));
        assertEquals("codigo", excepcion.getErrores().get(0).campo());
    }

    @Test
    void crear_deberiaLanzarValidacion_cuandoHastaEsAnteriorADesde() {
        when(dimmRepositorio.buscarPorId(13016)).thenReturn(Optional.empty());
        DimmDTO dto = new DimmDTO(13016, null, "Tabla12", "Porcentajes de iva", "9", "Iva 16%",
                BigDecimal.TEN, (short) 1, LocalDate.of(2025, 1, 2), LocalDate.of(2025, 1, 1), null);

        ExcepcionValidacion excepcion = assertThrows(ExcepcionValidacion.class, () -> dimmServicio.crear(dto));
        assertEquals("hasta", excepcion.getErrores().get(0).campo());
    }

    @Test
    void crear_deberiaResolverElSuperior_yRechazarUnoInexistente() {
        Dimm superior = dimm(13000, "Tabla12", "0", true);
        when(dimmRepositorio.buscarPorId(13016)).thenReturn(Optional.empty());
        when(dimmRepositorio.buscarPorId(13000)).thenReturn(Optional.of(superior));
        when(dimmRepositorio.buscarPorId(77)).thenReturn(Optional.empty());

        assertEquals(13000, dimmServicio.crear(dto(13016, 13000)).dimmSupeId());

        ExcepcionValidacion excepcion = assertThrows(ExcepcionValidacion.class, () -> dimmServicio.crear(dto(13016, 77)));
        assertEquals("dimmSupeId", excepcion.getErrores().get(0).campo());
    }

    // ---------- modificar ----------

    @Test
    void modificar_deberiaIgnorarTablaRefeEIdYEstado_yValidarElCodigoEnLaTablaActual() {
        Dimm existente = dimm(13015, "Tabla12", "4", true);
        when(dimmRepositorio.buscarPorId(13015)).thenReturn(Optional.of(existente));

        DimmDTO modificado = dimmServicio.modificar(13015, new DimmDTO(1, null, "Tabla13", "Otra", "4A", "Iva 15% nuevo",
                new BigDecimal("15"), (short) 1, null, null, false));

        assertEquals(13015, modificado.dimmId());
        assertEquals("Tabla12", modificado.tablaRefe());
        assertEquals("4A", modificado.codigo());
        assertTrue(modificado.estado());
        verify(dimmRepositorio).buscarActivoPorTablaYCodigo("Tabla12", "4A", 13015);
    }

    @Test
    void modificar_noDeberiaValidarElCodigo_cuandoElRegistroEstaInactivo() {
        when(dimmRepositorio.buscarPorId(5290)).thenReturn(Optional.of(dimm(5290, "Tabla4", "52", false)));

        dimmServicio.modificar(5290, dto(5290, null));

        verify(dimmRepositorio, never()).buscarActivoPorTablaYCodigo(anyString(), anyString(), anyInt());
    }

    @Test
    void modificar_deberiaVaciarElSuperiorYLasFechas_cuandoLleganNull() {
        Dimm existente = dimm(13015, "Tabla12", "4", true);
        existente.setDimmSupe(dimm(13000, "Tabla12", "0", true));
        existente.setDesde(LocalDate.of(2024, 1, 1));
        when(dimmRepositorio.buscarPorId(13015)).thenReturn(Optional.of(existente));

        dimmServicio.modificar(13015, dto(13015, null));

        assertNull(existente.getDimmSupe());
        assertNull(existente.getDesde());
    }

    @Test
    void modificar_deberiaRechazarComoSuperiorAlPropioRegistro() {
        when(dimmRepositorio.buscarPorId(13015)).thenReturn(Optional.of(dimm(13015, "Tabla12", "4", true)));

        ExcepcionValidacion excepcion = assertThrows(ExcepcionValidacion.class,
                () -> dimmServicio.modificar(13015, dto(13015, 13015)));
        assertEquals("dimmSupeId", excepcion.getErrores().get(0).campo());
    }

    @Test
    void modificar_deberiaRechazarComoSuperiorAUnDescendiente() {
        Dimm padre = dimm(100, "Tabla12", "1", true);
        Dimm hijo = dimm(101, "Tabla12", "2", true);
        hijo.setDimmSupe(padre);
        when(dimmRepositorio.buscarPorId(100)).thenReturn(Optional.of(padre));
        when(dimmRepositorio.buscarPorId(101)).thenReturn(Optional.of(hijo));

        ExcepcionValidacion excepcion = assertThrows(ExcepcionValidacion.class,
                () -> dimmServicio.modificar(100, dto(100, 101)));
        assertTrue(excepcion.getMessage().contains("descendiente"));
        assertNull(padre.getDimmSupe());
    }

    // ---------- eliminar / activar ----------

    @Test
    void eliminar_deberiaMarcarEstadoFalse() {
        Dimm existente = dimm(13015, "Tabla12", "4", true);
        when(dimmRepositorio.buscarPorId(13015)).thenReturn(Optional.of(existente));

        dimmServicio.eliminar(13015);

        assertFalse(existente.getEstado());
    }

    @Test
    void activar_deberiaMarcarEstadoTrue_cuandoElCodigoEstaLibre() {
        Dimm existente = dimm(5290, "Tabla4", "52", false);
        when(dimmRepositorio.buscarPorId(5290)).thenReturn(Optional.of(existente));

        assertTrue(dimmServicio.activar(5290).estado());
        verify(dimmRepositorio).buscarActivoPorTablaYCodigo("Tabla4", "52", 5290);
    }

    @Test
    void activar_deberiaLanzarConflicto_cuandoOtroActivoUsaElCodigo() {
        Dimm existente = dimm(5290, "Tabla4", "52", false);
        when(dimmRepositorio.buscarPorId(5290)).thenReturn(Optional.of(existente));
        when(dimmRepositorio.buscarActivoPorTablaYCodigo("Tabla4", "52", 5290))
                .thenReturn(Optional.of(dimm(5300, "Tabla4", "52", true)));

        assertThrows(ExcepcionConflicto.class, () -> dimmServicio.activar(5290));
        assertFalse(existente.getEstado());
    }

    @Test
    void activar_deberiaSerIdempotente_sinValidar_cuandoYaEstaActivo() {
        Dimm existente = dimm(13015, "Tabla12", "4", true);
        when(dimmRepositorio.buscarPorId(13015)).thenReturn(Optional.of(existente));

        assertSame(Boolean.TRUE, dimmServicio.activar(13015).estado());
        verify(dimmRepositorio, never()).buscarActivoPorTablaYCodigo(anyString(), anyString(), anyInt());
    }

    @Test
    void eliminarYActivar_deberianLanzarNoEncontrado_cuandoNoExiste() {
        when(dimmRepositorio.buscarPorId(99)).thenReturn(Optional.empty());

        assertThrows(ExcepcionNoEncontrado.class, () -> dimmServicio.eliminar(99));
        assertThrows(ExcepcionNoEncontrado.class, () -> dimmServicio.activar(99));
    }

    // ---------- helpers ----------

    private DimmDTO dto(Integer dimmId, Integer dimmSupeId) {
        return new DimmDTO(dimmId, dimmSupeId, "Tabla12", "Porcentajes de iva", "4", "Iva 15%",
                new BigDecimal("15"), (short) 1, null, null, null);
    }

    private Dimm dimm(Integer dimmId, String tablaRefe, String codigo, boolean estado) {
        Dimm dimm = new Dimm();
        dimm.setDimmId(dimmId);
        dimm.setTablaRefe(tablaRefe);
        dimm.setTablaDesc("Descripción de " + tablaRefe);
        dimm.setCodigo(codigo);
        dimm.setDescri("Registro " + codigo);
        dimm.setPorcen(new BigDecimal("15"));
        dimm.setFactor((short) 1);
        dimm.setEstado(estado);
        return dimm;
    }
}
