package com.saolan.soem.caja.servicio;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;

import com.saolan.soem.caja.dto.PerifericoDTO;
import com.saolan.soem.caja.dto.PerifericoFiltroDTO;
import com.saolan.soem.caja.mapeador.PerifericoMapeador;
import com.saolan.soem.caja.mapeador.PerifericoMapeadorImpl;
import com.saolan.soem.caja.modelo.ControlFlujo;
import com.saolan.soem.caja.modelo.Paridad;
import com.saolan.soem.caja.modelo.Periferico;
import com.saolan.soem.caja.modelo.TipoPeriferico;
import com.saolan.soem.caja.repositorio.PerifericoRepositorio;
import com.saolan.soem.compartido.dto.ComboDTO;
import com.saolan.soem.compartido.dto.ErrorCampo;
import com.saolan.soem.compartido.dto.ParametrosBusqueda;
import com.saolan.soem.compartido.excepcion.ExcepcionConflicto;
import com.saolan.soem.compartido.excepcion.ExcepcionNoEncontrado;
import com.saolan.soem.compartido.excepcion.ExcepcionValidacion;

/**
 * Tests unitarios de {@link PerifericoServicio}: mockea
 * {@link PerifericoRepositorio} y usa {@link PerifericoMapeador} real como
 * {@code @Spy}. Cubre la regla de campos por tipo, la unicidad y el borrado
 * logico.
 */
@ExtendWith(MockitoExtension.class)
class PerifericoServicioTest {

    @Mock
    private PerifericoRepositorio perifericoRepositorio;

    @Spy
    private PerifericoMapeador perifericoMapeador = new PerifericoMapeadorImpl();

    @InjectMocks
    private PerifericoServicio perifericoServicio;

    @BeforeEach
    void sinDuplicados() {
        lenient().when(perifericoRepositorio.buscarPorDescri(anyString(), any())).thenReturn(Optional.empty());
    }

    // ---------- consultas ----------

    @Test
    void buscar_deberiaDelegarEnRepositorioYMapear() {
        PerifericoFiltroDTO filtro = new PerifericoFiltroDTO(null, null, null);
        ParametrosBusqueda parametros = new ParametrosBusqueda(1, 20, "descri", "asc");
        when(perifericoRepositorio.buscarPaginado(filtro, parametros)).thenReturn(List.of(entidad(1)));

        List<PerifericoDTO> resultado = perifericoServicio.buscar(filtro, parametros);

        assertEquals(1, resultado.size());
        assertEquals(TipoPeriferico.IMPRESORA, resultado.get(0).tipo());
    }

    @Test
    void contar_deberiaDelegarEnRepositorio() {
        PerifericoFiltroDTO filtro = new PerifericoFiltroDTO(null, null, true);
        when(perifericoRepositorio.contar(filtro)).thenReturn(4L);

        assertEquals(4L, perifericoServicio.contar(filtro));
    }

    @Test
    void combo_deberiaDelegarEnRepositorio() {
        when(perifericoRepositorio.buscarCombo()).thenReturn(List.of(new ComboDTO(1, "Impresora caja 1")));

        assertEquals(1, perifericoServicio.combo().size());
    }

    @Test
    void buscarPorId_deberiaLanzarNoEncontrado_cuandoNoExiste() {
        when(perifericoRepositorio.buscarPorId(99)).thenReturn(Optional.empty());

        assertThrows(ExcepcionNoEncontrado.class, () -> perifericoServicio.buscarPorId(99));
    }

    // ---------- alta y reglas por tipo ----------

    @Test
    void crear_impresora_deberiaNacerActivaYVaciarLoQueNoAplica() {
        PerifericoDTO dto = new PerifericoDTO(null, "  Impresora caja 1 ", TipoPeriferico.IMPRESORA, " EPSON-TM20 ",
                "COM1", "27,112", 9600, (short) 8, Paridad.NINGUNA, (short) 1, ControlFlujo.NINGUNO,
                (short) 5, (short) 6, 1000, false);

        PerifericoDTO creado = perifericoServicio.crear(dto);

        assertEquals("Impresora caja 1", creado.descri());
        assertEquals("EPSON-TM20", creado.destino());
        assertTrue(creado.estado());
        assertSinPuertoSerie(creado);
        assertSinBalanza(creado);
        assertNull(creado.ascii());
        verify(perifericoRepositorio).crear(any(Periferico.class));
    }

    @Test
    void crear_impresora_sinDestino_deberiaRechazar() {
        PerifericoDTO dto = soloTipo(TipoPeriferico.IMPRESORA, "   ");

        ExcepcionValidacion excepcion = assertThrows(ExcepcionValidacion.class, () -> perifericoServicio.crear(dto));

        assertEquals(List.of("destino"), campos(excepcion));
        verify(perifericoRepositorio, never()).crear(any(Periferico.class));
    }

    @Test
    void crear_caja_deberiaConservarDestinoYAscii() {
        PerifericoDTO dto = new PerifericoDTO(null, "Cajón caja 1", TipoPeriferico.CAJA, "EPSON-TM20", "COM1",
                "27,112,0,25,250", 9600, null, null, null, null, null, null, null, null);

        PerifericoDTO creado = perifericoServicio.crear(dto);

        assertEquals("EPSON-TM20", creado.destino());
        assertEquals("27,112,0,25,250", creado.ascii());
        assertSinPuertoSerie(creado);
    }

    @Test
    void crear_caja_sinDestino_deberiaRechazar() {
        ExcepcionValidacion excepcion = assertThrows(ExcepcionValidacion.class,
                () -> perifericoServicio.crear(soloTipo(TipoPeriferico.CAJA, null)));

        assertEquals(List.of("destino"), campos(excepcion));
    }

    @Test
    void crear_displaySerie_deberiaConservarPuertoSerieYAsciiYVaciarDestino() {
        PerifericoDTO dto = new PerifericoDTO(null, "Display caja 1", TipoPeriferico.DISPLAY_SERIE, "no aplica",
                "COM3", " 12 ", 9600, (short) 8, Paridad.NINGUNA, (short) 1, ControlFlujo.NINGUNO,
                (short) 5, null, null, null);

        PerifericoDTO creado = perifericoServicio.crear(dto);

        assertEquals("COM3", creado.puerto());
        assertEquals(" 12 ", creado.ascii(), "el comando ASCII se guarda sin recortar");
        assertEquals(9600, creado.veloci());
        assertEquals(Paridad.NINGUNA, creado.parida());
        assertNull(creado.destino());
        assertSinBalanza(creado);
    }

    @Test
    void crear_displaySerie_sinDatosSerie_deberiaReportarTodosLosFaltantes() {
        ExcepcionValidacion excepcion = assertThrows(ExcepcionValidacion.class,
                () -> perifericoServicio.crear(soloTipo(TipoPeriferico.DISPLAY_SERIE, null)));

        assertEquals(List.of("puerto", "veloci", "datos", "parida", "parada", "flujo"), campos(excepcion));
    }

    @Test
    void crear_displayMonitor_deberiaVaciarTodo() {
        PerifericoDTO dto = new PerifericoDTO(null, "Monitor cliente", TipoPeriferico.DISPLAY_MONITOR, "x", "COM1",
                "12", 9600, (short) 8, Paridad.PAR, (short) 1, ControlFlujo.HARDWARE, (short) 5, (short) 6, 10, null);

        PerifericoDTO creado = perifericoServicio.crear(dto);

        assertNull(creado.destino());
        assertNull(creado.ascii());
        assertSinPuertoSerie(creado);
        assertSinBalanza(creado);
    }

    @Test
    void crear_balanzaSinPuertoSerie_deberiaAceptar() {
        PerifericoDTO dto = new PerifericoDTO(null, "Balanza", TipoPeriferico.BALANZA, "x", null, "12", null, null,
                null, null, null, (short) 5, (short) 6, 1000, null);

        PerifericoDTO creado = perifericoServicio.crear(dto);

        assertEquals((short) 5, creado.digitoPeso());
        assertEquals(1000, creado.factorDivi());
        assertNull(creado.destino());
        assertNull(creado.ascii());
        assertSinPuertoSerie(creado);
    }

    @Test
    void crear_balanzaConPuertoSerieCompleto_deberiaConservarlo() {
        PerifericoDTO creado = perifericoServicio.crear(balanza("COM2", 9600, (short) 8, Paridad.NINGUNA, (short) 1,
                ControlFlujo.NINGUNO));

        assertEquals("COM2", creado.puerto());
        assertEquals(ControlFlujo.NINGUNO, creado.flujo());
    }

    @Test
    void crear_balanzaConPuertoSerieAMedias_deberiaReportarLosFaltantes() {
        ExcepcionValidacion excepcion = assertThrows(ExcepcionValidacion.class,
                () -> perifericoServicio.crear(balanza("COM2", 9600, null, null, null, null)));

        assertEquals(List.of("datos", "parida", "parada", "flujo"), campos(excepcion));
    }

    @Test
    void crear_balanzaSinDatosDeBalanza_deberiaRechazar() {
        ExcepcionValidacion excepcion = assertThrows(ExcepcionValidacion.class,
                () -> perifericoServicio.crear(soloTipo(TipoPeriferico.BALANZA, null)));

        assertEquals(List.of("digitoPeso", "digitoCodi", "factorDivi"), campos(excepcion));
    }

    @Test
    void crear_deberiaLanzarConflicto_cuandoLaDescripcionYaExiste() {
        when(perifericoRepositorio.buscarPorDescri("Impresora caja 1", null)).thenReturn(Optional.of(entidad(7)));

        assertThrows(ExcepcionConflicto.class,
                () -> perifericoServicio.crear(soloTipo(TipoPeriferico.IMPRESORA, "EPSON")));
        verify(perifericoRepositorio, never()).crear(any(Periferico.class));
    }

    // ---------- modificacion, baja y activacion ----------

    @Test
    void modificar_deberiaCambiarDeTipoYVaciarLosCamposAnteriores() {
        Periferico existente = entidad(1);
        existente.setDestino("EPSON");
        when(perifericoRepositorio.buscarPorId(1)).thenReturn(Optional.of(existente));

        perifericoServicio.modificar(1, new PerifericoDTO(1, "Impresora caja 1", TipoPeriferico.DISPLAY_MONITOR,
                "EPSON", null, null, null, null, null, null, null, null, null, null, false));

        assertEquals(TipoPeriferico.DISPLAY_MONITOR, existente.getTipo());
        assertNull(existente.getDestino());
        assertTrue(existente.getEstado(), "estado no cambia por PUT");
    }

    @Test
    void modificar_deberiaValidarUnicidadExcluyendoElPropioId() {
        when(perifericoRepositorio.buscarPorId(1)).thenReturn(Optional.of(entidad(1)));
        when(perifericoRepositorio.buscarPorDescri("Impresora caja 1", 1)).thenReturn(Optional.of(entidad(2)));

        assertThrows(ExcepcionConflicto.class,
                () -> perifericoServicio.modificar(1, soloTipo(TipoPeriferico.IMPRESORA, "EPSON")));
        verify(perifericoRepositorio).buscarPorDescri(eq("Impresora caja 1"), eq(1));
    }

    @Test
    void modificar_deberiaLanzarNoEncontrado_cuandoNoExiste() {
        when(perifericoRepositorio.buscarPorId(99)).thenReturn(Optional.empty());

        assertThrows(ExcepcionNoEncontrado.class,
                () -> perifericoServicio.modificar(99, soloTipo(TipoPeriferico.IMPRESORA, "EPSON")));
    }

    @Test
    void eliminar_deberiaHacerBorradoLogico() {
        Periferico existente = entidad(1);
        when(perifericoRepositorio.buscarPorId(1)).thenReturn(Optional.of(existente));

        perifericoServicio.eliminar(1);

        assertFalse(existente.getEstado());
    }

    @Test
    void activar_deberiaRevertirElBorradoLogico() {
        Periferico existente = entidad(1);
        existente.setEstado(Boolean.FALSE);
        when(perifericoRepositorio.buscarPorId(1)).thenReturn(Optional.of(existente));

        assertTrue(perifericoServicio.activar(1).estado());
    }

    // ---------- helpers ----------

    private List<String> campos(ExcepcionValidacion excepcion) {
        return excepcion.getErrores().stream().map(ErrorCampo::campo).toList();
    }

    private void assertSinPuertoSerie(PerifericoDTO dto) {
        assertNull(dto.puerto());
        assertNull(dto.veloci());
        assertNull(dto.datos());
        assertNull(dto.parida());
        assertNull(dto.parada());
        assertNull(dto.flujo());
    }

    private void assertSinBalanza(PerifericoDTO dto) {
        assertNull(dto.digitoPeso());
        assertNull(dto.digitoCodi());
        assertNull(dto.factorDivi());
    }

    private PerifericoDTO soloTipo(TipoPeriferico tipo, String destino) {
        return new PerifericoDTO(null, "Impresora caja 1", tipo, destino, null, null, null, null, null, null, null,
                null, null, null, null);
    }

    private PerifericoDTO balanza(String puerto, Integer veloci, Short datos, Paridad parida, Short parada,
            ControlFlujo flujo) {
        return new PerifericoDTO(null, "Balanza", TipoPeriferico.BALANZA, null, puerto, null, veloci, datos, parida,
                parada, flujo, (short) 5, (short) 6, 1000, null);
    }

    private Periferico entidad(Integer id) {
        Periferico periferico = new Periferico();
        periferico.setPerifericoId(id);
        periferico.setDescri("Impresora caja 1");
        periferico.setTipo(TipoPeriferico.IMPRESORA);
        periferico.setEstado(Boolean.TRUE);
        return periferico;
    }
}
