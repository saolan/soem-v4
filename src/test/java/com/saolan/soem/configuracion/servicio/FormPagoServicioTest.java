package com.saolan.soem.configuracion.servicio;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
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
import com.saolan.soem.compartido.dto.ParametrosBusqueda;
import com.saolan.soem.compartido.excepcion.ExcepcionConflicto;
import com.saolan.soem.compartido.excepcion.ExcepcionNoEncontrado;
import com.saolan.soem.compartido.excepcion.ExcepcionValidacion;
import com.saolan.soem.configuracion.dto.FormPagoDTO;
import com.saolan.soem.configuracion.dto.FormPagoFiltroDTO;
import com.saolan.soem.configuracion.mapeador.FormPagoMapeador;
import com.saolan.soem.configuracion.mapeador.FormPagoMapeadorImpl;
import com.saolan.soem.configuracion.modelo.Dimm;
import com.saolan.soem.configuracion.modelo.FormPago;
import com.saolan.soem.configuracion.repositorio.DimmRepositorio;
import com.saolan.soem.configuracion.repositorio.FormPagoRepositorio;

/**
 * Tests unitarios de {@link FormPagoServicio}: mockea los repositorios y usa
 * el mapper MapStruct real ({@link FormPagoMapeadorImpl}). {@link Dimm} es una
 * entidad de solo lectura sin setters: se simula con una subclase.
 */
@ExtendWith(MockitoExtension.class)
class FormPagoServicioTest {

    private static final int DIMM_SRI = 14000;

    @Mock
    private FormPagoRepositorio formPagoRepositorio;

    @Mock
    private DimmRepositorio dimmRepositorio;

    @Spy
    private FormPagoMapeador formPagoMapeador = new FormPagoMapeadorImpl();

    @InjectMocks
    private FormPagoServicio formPagoServicio;

    // ---------- consultas ----------

    @Test
    void buscar_deberiaMapearResultadosADto() {
        FormPagoFiltroDTO filtro = new FormPagoFiltroDTO(null, null, null, true);
        ParametrosBusqueda parametros = new ParametrosBusqueda(1, 20, "descri", "asc");
        when(formPagoRepositorio.buscarPaginado(filtro, parametros))
                .thenReturn(List.of(formPago(1, dimm(DIMM_SRI, "Tabla13", true), "Contado", true)));

        List<FormPagoDTO> resultado = formPagoServicio.buscar(filtro, parametros);

        assertEquals(1, resultado.size());
        assertEquals("Contado", resultado.get(0).descri());
        assertEquals(DIMM_SRI, resultado.get(0).dimmId());
    }

    @Test
    void combo_deberiaDelegarEnElRepositorio() {
        when(formPagoRepositorio.buscarCombo()).thenReturn(List.of(new ComboDTO(1, "Contado (Compras)")));

        assertEquals(1, formPagoServicio.combo().size());
    }

    @Test
    void comboSri_deberiaPedirSoloLaTabla13() {
        when(dimmRepositorio.buscarCombo("Tabla13")).thenReturn(List.of(new ComboDTO(DIMM_SRI, "01 - Sin utilizacion")));

        assertEquals(1, formPagoServicio.comboSri().size());
        verify(dimmRepositorio).buscarCombo("Tabla13");
    }

    @Test
    void buscarPorId_deberiaLanzarNoEncontrado_cuandoNoExiste() {
        when(formPagoRepositorio.buscarPorId(99)).thenReturn(Optional.empty());

        assertThrows(ExcepcionNoEncontrado.class, () -> formPagoServicio.buscarPorId(99));
    }

    // ---------- crear ----------

    @Test
    void crear_deberiaGuardarActiva_conElDimmResuelto_aunqueElCuerpoEnvieEstadoFalse() {
        Dimm dimm = dimm(DIMM_SRI, "Tabla13", true);
        when(dimmRepositorio.buscarPorId(DIMM_SRI)).thenReturn(Optional.of(dimm));

        FormPagoDTO creada = formPagoServicio.crear(dto(DIMM_SRI, "Contado", "CM-CO", "Compras", false));

        assertTrue(creada.estado());
        ArgumentCaptor<FormPago> captor = ArgumentCaptor.forClass(FormPago.class);
        verify(formPagoRepositorio).crear(captor.capture());
        assertSame(dimm, captor.getValue().getDimm());
    }

    @Test
    void crear_deberiaQuitarEspacios_yGuardarRefereEnBlancoComoNull() {
        when(dimmRepositorio.buscarPorId(DIMM_SRI)).thenReturn(Optional.of(dimm(DIMM_SRI, "Tabla13", true)));

        FormPagoDTO creada = formPagoServicio.crear(
                new FormPagoDTO(null, DIMM_SRI, "  Contado ", "   ", " FP ", " CM-CO ", " Compras ", null));

        assertEquals("Contado", creada.descri());
        assertNull(creada.refere());
        assertEquals("FP", creada.tipo());
        assertEquals("CM-CO", creada.tipo2());
        assertEquals("Compras", creada.modulo());
        verify(formPagoRepositorio).buscarPorModuloYDescri("Compras", "Contado", null);
    }

    @Test
    void crear_deberiaLanzarConflicto_cuandoElParModuloDescriExiste() {
        when(formPagoRepositorio.buscarPorModuloYDescri("Compras", "Contado", null))
                .thenReturn(Optional.of(formPago(1, dimm(DIMM_SRI, "Tabla13", true), "Contado", true)));

        ExcepcionConflicto excepcion = assertThrows(ExcepcionConflicto.class,
                () -> formPagoServicio.crear(dto(DIMM_SRI, "Contado", null, "Compras", null)));
        assertEquals("descri", excepcion.getErrores().get(0).campo());
        verify(formPagoRepositorio, never()).crear(any(FormPago.class));
    }

    @Test
    void crear_deberiaLanzarValidacion_cuandoElDimmNoExiste() {
        when(dimmRepositorio.buscarPorId(DIMM_SRI)).thenReturn(Optional.empty());

        ExcepcionValidacion excepcion = assertThrows(ExcepcionValidacion.class,
                () -> formPagoServicio.crear(dto(DIMM_SRI, "Contado", null, "Compras", null)));
        assertEquals("dimmId", excepcion.getErrores().get(0).campo());
        verify(formPagoRepositorio, never()).crear(any(FormPago.class));
    }

    @Test
    void crear_deberiaLanzarValidacion_cuandoElDimmNoEsFormaDePagoSri() {
        when(dimmRepositorio.buscarPorId(1100)).thenReturn(Optional.of(dimm(1100, "TipoIden", true)));

        ExcepcionValidacion excepcion = assertThrows(ExcepcionValidacion.class,
                () -> formPagoServicio.crear(dto(1100, "Contado", null, "Compras", null)));
        assertEquals("dimmId", excepcion.getErrores().get(0).campo());
    }

    @Test
    void crear_deberiaLanzarValidacion_cuandoElDimmEstaInactivo() {
        when(dimmRepositorio.buscarPorId(DIMM_SRI)).thenReturn(Optional.of(dimm(DIMM_SRI, "Tabla13", false)));

        assertThrows(ExcepcionValidacion.class,
                () -> formPagoServicio.crear(dto(DIMM_SRI, "Contado", null, "Compras", null)));
    }

    // ---------- modificar ----------

    @Test
    void modificar_noDeberiaCambiarElEstado_niRevalidarElDimm_cuandoNoCambia() {
        FormPago existente = formPago(1, dimm(DIMM_SRI, "Tabla13", false), "Contado", true);
        when(formPagoRepositorio.buscarPorId(1)).thenReturn(Optional.of(existente));

        FormPagoDTO modificada = formPagoServicio.modificar(1, dto(DIMM_SRI, "Contado nuevo", null, "Compras", false));

        assertEquals("Contado nuevo", modificada.descri());
        assertTrue(modificada.estado());
        verify(dimmRepositorio, never()).buscarPorId(anyInt());
    }

    @Test
    void modificar_deberiaResolverElNuevoDimm_cuandoCambia() {
        FormPago existente = formPago(1, dimm(DIMM_SRI, "Tabla13", true), "Contado", true);
        Dimm nuevo = dimm(14190, "Tabla13", true);
        when(formPagoRepositorio.buscarPorId(1)).thenReturn(Optional.of(existente));
        when(dimmRepositorio.buscarPorId(14190)).thenReturn(Optional.of(nuevo));

        FormPagoDTO modificada = formPagoServicio.modificar(1, dto(14190, "Contado", null, "Compras", null));

        assertEquals(14190, modificada.dimmId());
        assertSame(nuevo, existente.getDimm());
    }

    @Test
    void modificar_deberiaVaciarLaReferencia_cuandoLlegaNull() {
        FormPago existente = formPago(1, dimm(DIMM_SRI, "Tabla13", true), "Contado", true);
        existente.setRefere("CM-CO");
        when(formPagoRepositorio.buscarPorId(1)).thenReturn(Optional.of(existente));

        formPagoServicio.modificar(1, dto(DIMM_SRI, "Contado", null, "Compras", null));

        assertNull(existente.getRefere());
    }

    @Test
    void modificar_deberiaLanzarConflicto_cuandoOtraFormaTieneElMismoPar() {
        when(formPagoRepositorio.buscarPorId(1))
                .thenReturn(Optional.of(formPago(1, dimm(DIMM_SRI, "Tabla13", true), "Contado", true)));
        when(formPagoRepositorio.buscarPorModuloYDescri("Compras", "Credito", 1))
                .thenReturn(Optional.of(formPago(2, dimm(DIMM_SRI, "Tabla13", true), "Credito", true)));

        assertThrows(ExcepcionConflicto.class,
                () -> formPagoServicio.modificar(1, dto(DIMM_SRI, "Credito", null, "Compras", null)));
    }

    @Test
    void modificar_deberiaLanzarNoEncontrado_cuandoNoExiste() {
        when(formPagoRepositorio.buscarPorId(99)).thenReturn(Optional.empty());

        assertThrows(ExcepcionNoEncontrado.class,
                () -> formPagoServicio.modificar(99, dto(DIMM_SRI, "Contado", null, "Compras", null)));
    }

    // ---------- eliminar / activar ----------

    @Test
    void eliminar_deberiaMarcarEstadoFalse_yQuitarElAccesoEnLosRoles() {
        FormPago existente = formPago(1, dimm(DIMM_SRI, "Tabla13", true), "Contado", true);
        when(formPagoRepositorio.buscarPorId(1)).thenReturn(Optional.of(existente));

        formPagoServicio.eliminar(1);

        assertFalse(existente.getEstado());
        verify(formPagoRepositorio).actualizarAccesoEnRoles(1, false);
    }

    @Test
    void eliminar_deberiaLanzarNoEncontrado_cuandoNoExiste() {
        when(formPagoRepositorio.buscarPorId(99)).thenReturn(Optional.empty());

        assertThrows(ExcepcionNoEncontrado.class, () -> formPagoServicio.eliminar(99));
        verify(formPagoRepositorio, never()).actualizarAccesoEnRoles(anyInt(), anyBoolean());
    }

    @Test
    void activar_deberiaMarcarEstadoTrue_yRestablecerElAccesoEnLosRoles() {
        FormPago existente = formPago(1, dimm(DIMM_SRI, "Tabla13", true), "Contado", false);
        when(formPagoRepositorio.buscarPorId(1)).thenReturn(Optional.of(existente));

        FormPagoDTO activada = formPagoServicio.activar(1);

        assertTrue(activada.estado());
        verify(formPagoRepositorio).actualizarAccesoEnRoles(1, true);
    }

    @Test
    void activar_deberiaLanzarNoEncontrado_cuandoNoExiste() {
        when(formPagoRepositorio.buscarPorId(99)).thenReturn(Optional.empty());

        assertThrows(ExcepcionNoEncontrado.class, () -> formPagoServicio.activar(99));
    }

    // ---------- helpers ----------

    private FormPagoDTO dto(Integer dimmId, String descri, String refere, String modulo, Boolean estado) {
        return new FormPagoDTO(null, dimmId, descri, refere, "FP", "CM-CO", modulo, estado);
    }

    /**
     * Subclase anonima y no un mock: se construye dentro de los
     * {@code when(...)} de otros stubs, donde Mockito no admite stubbing anidado.
     */
    private Dimm dimm(Integer dimmId, String tablaRefe, boolean estado) {
        return new Dimm() {
            private static final long serialVersionUID = 1L;

            @Override
            public Integer getDimmId() {
                return dimmId;
            }

            @Override
            public String getTablaRefe() {
                return tablaRefe;
            }

            @Override
            public Boolean getEstado() {
                return estado;
            }
        };
    }

    private FormPago formPago(Integer id, Dimm dimm, String descri, boolean estado) {
        FormPago formPago = new FormPago();
        formPago.setFormPagoId(id);
        formPago.setDimm(dimm);
        formPago.setDescri(descri);
        formPago.setTipo("FP");
        formPago.setTipo2("CM-CO");
        formPago.setModulo("Compras");
        formPago.setEstado(estado);
        return formPago;
    }
}
