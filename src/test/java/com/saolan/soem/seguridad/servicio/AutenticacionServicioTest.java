package com.saolan.soem.seguridad.servicio;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.time.OffsetDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;

import com.saolan.soem.compartido.dto.ComboDTO;
import com.saolan.soem.compartido.excepcion.ExcepcionDemasiadosIntentos;
import com.saolan.soem.compartido.excepcion.ExcepcionNegocio;
import com.saolan.soem.compartido.excepcion.ExcepcionNoAutenticado;
import com.saolan.soem.compartido.excepcion.ExcepcionValidacion;
import com.saolan.soem.configuracion.modelo.Sucursal;
import com.saolan.soem.seguridad.dto.CambioClaveDTO;
import com.saolan.soem.seguridad.dto.LoginRequestDTO;
import com.saolan.soem.seguridad.mapeador.UsuarioMapeador;
import com.saolan.soem.seguridad.mapeador.UsuarioMapeadorImpl;
import com.saolan.soem.seguridad.modelo.BloqueoLogin;
import com.saolan.soem.seguridad.modelo.PersUsua;
import com.saolan.soem.seguridad.modelo.Persona;
import com.saolan.soem.seguridad.modelo.RefreshToken;
import com.saolan.soem.seguridad.repositorio.BloqueoLoginRepositorio;
import com.saolan.soem.seguridad.repositorio.RefreshTokenRepositorio;
import com.saolan.soem.seguridad.repositorio.RolPermRepositorio;
import com.saolan.soem.seguridad.repositorio.RolSucuRepositorio;
import com.saolan.soem.seguridad.repositorio.UsuarioRepositorio;

import jakarta.transaction.Transactional;

/**
 * Tests unitarios de {@link AutenticacionServicio}: la clase con más lógica
 * de negocio del módulo seguridad (login, rotación de refresh token con
 * detección de reuso, logout, cambio de clave). Mockea todos los
 * repositorios y {@link ClaveServicio}/{@link TokenServicio}; usa
 * {@link UsuarioMapeador} real (vía {@link UsuarioMapeadorImpl}) como
 * {@code @Spy}.
 */
@ExtendWith(MockitoExtension.class)
class AutenticacionServicioTest {

    @Mock
    private UsuarioRepositorio usuarioRepositorio;

    @Mock
    private RefreshTokenRepositorio refreshTokenRepositorio;

    @Mock
    private BloqueoLoginRepositorio bloqueoLoginRepositorio;

    @Mock
    private RolPermRepositorio rolPermRepositorio;

    @Mock
    private RolSucuRepositorio rolSucuRepositorio;

    @Mock
    private ClaveServicio claveServicio;

    @Mock
    private TokenServicio tokenServicio;

    @Spy
    private UsuarioMapeador usuarioMapeador = new UsuarioMapeadorImpl();

    @InjectMocks
    private AutenticacionServicio autenticacionServicio;

    private static final long INACTIVIDAD_REFRESH_MINUTOS = 35L;
    private static final long INACTIVIDAD_SESION_SEGUNDOS = 1800L;

    // ---------- login ----------

    @Test
    void login_deberiaEmitirSesion_cuandoCredencialesSonValidas() {
        PersUsua usuario = nuevoUsuario(1, "usuario.test", "hash-almacenado", true);
        Sucursal sucursal = nuevaSucursal(10);
        when(usuarioRepositorio.buscarPorUsuari("usuario.test")).thenReturn(Optional.of(usuario));
        when(claveServicio.verificar("clave-correcta", "hash-almacenado")).thenReturn(true);
        when(rolSucuRepositorio.resolverSucursalesAccesibles(1)).thenReturn(List.of(sucursal));
        when(rolPermRepositorio.resolverPermisosDePersona(1)).thenReturn(Set.of("sucursales:buscar"));
        when(tokenServicio.emitirAccessToken(any(), any(), any(), anyBoolean())).thenReturn("access-token-123");
        when(tokenServicio.generarRefreshTokenCrudo()).thenReturn("refresh-crudo-123");
        when(tokenServicio.hashearRefreshToken("refresh-crudo-123")).thenReturn("hash-refresh-123");
        when(tokenServicio.duracionAccessTokenMinutos()).thenReturn(15L);
        when(tokenServicio.inactividadRefreshTokenMinutos()).thenReturn(INACTIVIDAD_REFRESH_MINUTOS);
        when(tokenServicio.inactividadSesionSegundos()).thenReturn(INACTIVIDAD_SESION_SEGUNDOS);

        ResultadoAutenticacion resultado = autenticacionServicio.login(
                new LoginRequestDTO("usuario.test", "clave-correcta"), "127.0.0.1", "JUnit");

        assertEquals("refresh-crudo-123", resultado.refreshTokenCrudo());
        assertEquals("access-token-123", resultado.respuesta().accessToken());
        assertEquals(10, resultado.respuesta().sucursalId());
        assertEquals(900L, resultado.respuesta().expiraEnSegundos());
        assertTrue(resultado.respuesta().permisos().contains("sucursales:buscar"));
        assertEquals("usuario.test", resultado.respuesta().usuario().usuari());
        assertFalse(resultado.respuesta().claveCaducada());
        assertEquals(List.of(new ComboDTO(10, "Sucursal Test")), resultado.respuesta().sucursales());
        assertEquals(1800L, resultado.respuesta().inactividadSegundos());
        assertExpiraPorInactividad(capturarRefreshTokenCreado());
    }

    @Test
    void login_deberiaEmitirTokenSinPermisos_cuandoLaClaveEstaCaducada() {
        PersUsua usuario = nuevoUsuario(1, "usuario.test", "hash-almacenado", true);
        usuario.setCaducaClav(Boolean.TRUE);
        usuario.setCaducaFechHora(OffsetDateTime.now().minusDays(1));
        Sucursal sucursal = nuevaSucursal(10);
        when(usuarioRepositorio.buscarPorUsuari("usuario.test")).thenReturn(Optional.of(usuario));
        when(claveServicio.verificar("clave-correcta", "hash-almacenado")).thenReturn(true);
        when(rolSucuRepositorio.resolverSucursalesAccesibles(1)).thenReturn(List.of(sucursal));
        when(tokenServicio.emitirAccessToken(any(), eq(Set.of()), any(), eq(true))).thenReturn("access-token");
        when(tokenServicio.generarRefreshTokenCrudo()).thenReturn("refresh-crudo");
        when(tokenServicio.hashearRefreshToken("refresh-crudo")).thenReturn("hash-refresh");
        when(tokenServicio.duracionAccessTokenMinutos()).thenReturn(15L);
        when(tokenServicio.inactividadRefreshTokenMinutos()).thenReturn(INACTIVIDAD_REFRESH_MINUTOS);
        when(tokenServicio.inactividadSesionSegundos()).thenReturn(INACTIVIDAD_SESION_SEGUNDOS);

        ResultadoAutenticacion resultado = autenticacionServicio.login(
                new LoginRequestDTO("usuario.test", "clave-correcta"), null, null);

        assertTrue(resultado.respuesta().claveCaducada());
        assertTrue(resultado.respuesta().permisos().isEmpty());
        verify(rolPermRepositorio, never()).resolverPermisosDePersona(any());
    }

    @Test
    void login_deberiaLanzarNoAutenticado_cuandoUsuarioNoExiste() {
        when(usuarioRepositorio.buscarPorUsuari("desconocido")).thenReturn(Optional.empty());

        assertThrows(ExcepcionNoAutenticado.class,
                () -> autenticacionServicio.login(new LoginRequestDTO("desconocido", "clave"), null, null));
        verify(claveServicio).simularVerificacion("clave");
        verify(claveServicio, never()).verificar(any(), any());
    }

    @Test
    void login_deberiaLanzarNoAutenticado_cuandoUsuarioEstaInactivo() {
        PersUsua usuario = nuevoUsuario(1, "usuario.test", "hash", false);
        when(usuarioRepositorio.buscarPorUsuari("usuario.test")).thenReturn(Optional.of(usuario));

        assertThrows(ExcepcionNoAutenticado.class,
                () -> autenticacionServicio.login(new LoginRequestDTO("usuario.test", "clave"), null, null));
        verify(claveServicio).simularVerificacion("clave");
        verify(claveServicio, never()).verificar(any(), any());
    }

    @Test
    void login_deberiaLanzarNoAutenticado_cuandoLaClaveEsIncorrecta() {
        PersUsua usuario = nuevoUsuario(1, "usuario.test", "hash-almacenado", true);
        when(usuarioRepositorio.buscarPorUsuari("usuario.test")).thenReturn(Optional.of(usuario));
        when(claveServicio.verificar("clave-incorrecta", "hash-almacenado")).thenReturn(false);

        assertThrows(ExcepcionNoAutenticado.class,
                () -> autenticacionServicio.login(new LoginRequestDTO("usuario.test", "clave-incorrecta"), null, null));
        verify(rolSucuRepositorio, never()).resolverSucursalesAccesibles(any());
    }

    @Test
    void login_deberiaRegistrarElFalloConLimiteYVentanaConfigurados_cuandoLaClaveEsIncorrecta() {
        PersUsua usuario = nuevoUsuario(1, "usuario.test", "hash-almacenado", true);
        when(usuarioRepositorio.buscarPorUsuari("usuario.test")).thenReturn(Optional.of(usuario));
        when(claveServicio.verificar("clave-incorrecta", "hash-almacenado")).thenReturn(false);

        assertThrows(ExcepcionNoAutenticado.class,
                () -> autenticacionServicio.login(new LoginRequestDTO("usuario.test", "clave-incorrecta"), null, null));

        ArgumentCaptor<OffsetDateTime> ahora = ArgumentCaptor.forClass(OffsetDateTime.class);
        ArgumentCaptor<OffsetDateTime> inicioVentana = ArgumentCaptor.forClass(OffsetDateTime.class);
        ArgumentCaptor<OffsetDateTime> bloqueadoHasta = ArgumentCaptor.forClass(OffsetDateTime.class);
        verify(bloqueoLoginRepositorio).registrarFallo(eq(1), ahora.capture(), eq(7), inicioVentana.capture(),
                bloqueadoHasta.capture());
        assertEquals(ahora.getValue().minusMinutes(15), inicioVentana.getValue());
        assertEquals(ahora.getValue().plusMinutes(15), bloqueadoHasta.getValue());
        verify(bloqueoLoginRepositorio, never()).limpiar(any());
    }

    @Test
    void login_deberiaLanzarDemasiadosIntentos_cuandoElFalloAlcanzaElLimite() {
        PersUsua usuario = nuevoUsuario(1, "usuario.test", "hash-almacenado", true);
        when(usuarioRepositorio.buscarPorUsuari("usuario.test")).thenReturn(Optional.of(usuario));
        when(claveServicio.verificar("clave-incorrecta", "hash-almacenado")).thenReturn(false);
        when(bloqueoLoginRepositorio.registrarFallo(eq(1), any(), eq(7), any(), any()))
                .thenAnswer(invocacion -> Optional.of(invocacion.<OffsetDateTime>getArgument(4)));

        ExcepcionDemasiadosIntentos excepcion = assertThrows(ExcepcionDemasiadosIntentos.class,
                () -> autenticacionServicio.login(new LoginRequestDTO("usuario.test", "clave-incorrecta"), null, null));

        assertEquals("Cuenta bloqueada temporalmente por intentos fallidos. Intente nuevamente en 15 minutos",
                excepcion.getMessage());
    }

    @Test
    void login_deberiaRechazarSinVerificarLaClave_mientrasLaCuentaEstaBloqueada() {
        PersUsua usuario = nuevoUsuario(1, "usuario.test", "hash-almacenado", true);
        when(usuarioRepositorio.buscarPorUsuari("usuario.test")).thenReturn(Optional.of(usuario));
        when(bloqueoLoginRepositorio.buscarPorPersona(1))
                .thenReturn(Optional.of(nuevoBloqueo(1, OffsetDateTime.now().plusMinutes(10))));

        assertThrows(ExcepcionDemasiadosIntentos.class,
                () -> autenticacionServicio.login(new LoginRequestDTO("usuario.test", "clave-correcta"), null, null));

        verify(claveServicio, never()).verificar(any(), any());
        verify(bloqueoLoginRepositorio, never()).registrarFallo(any(), any(), eq(7), any(), any());
    }

    @Test
    void login_deberiaPermitirElIngresoYLimpiarLosIntentos_cuandoElBloqueoYaVencio() {
        PersUsua usuario = nuevoUsuario(1, "usuario.test", "hash-almacenado", true);
        when(usuarioRepositorio.buscarPorUsuari("usuario.test")).thenReturn(Optional.of(usuario));
        when(bloqueoLoginRepositorio.buscarPorPersona(1))
                .thenReturn(Optional.of(nuevoBloqueo(1, OffsetDateTime.now().minusMinutes(1))));
        when(claveServicio.verificar("clave-correcta", "hash-almacenado")).thenReturn(true);
        when(rolSucuRepositorio.resolverSucursalesAccesibles(1)).thenReturn(List.of(nuevaSucursal(10)));
        when(tokenServicio.generarRefreshTokenCrudo()).thenReturn("refresh-crudo");
        when(tokenServicio.hashearRefreshToken("refresh-crudo")).thenReturn("hash-refresh");

        autenticacionServicio.login(new LoginRequestDTO("usuario.test", "clave-correcta"), null, null);

        verify(bloqueoLoginRepositorio).limpiar(1);
    }

    @Test
    void login_deberiaRegistrarElFalloSinRevertirlo() throws NoSuchMethodException {
        Transactional transaccional = AutenticacionServicio.class
                .getMethod("login", LoginRequestDTO.class, String.class, String.class)
                .getAnnotation(Transactional.class);

        assertTrue(Arrays.asList(transaccional.dontRollbackOn()).containsAll(
                List.of(ExcepcionNoAutenticado.class, ExcepcionDemasiadosIntentos.class)));
    }

    @Test
    void mensajeBloqueo_deberiaRedondearHaciaArribaLosMinutosRestantes() {
        OffsetDateTime ahora = OffsetDateTime.now();

        assertEquals("Cuenta bloqueada temporalmente por intentos fallidos. Intente nuevamente en 1 minuto",
                AutenticacionServicio.mensajeBloqueo(ahora.plusSeconds(20), ahora));
        assertEquals("Cuenta bloqueada temporalmente por intentos fallidos. Intente nuevamente en 11 minutos",
                AutenticacionServicio.mensajeBloqueo(ahora.plusMinutes(10).plusSeconds(1), ahora));
    }

    @Test
    void login_deberiaLanzarValidacion_cuandoNoHaySucursalesAccesibles() {
        PersUsua usuario = nuevoUsuario(1, "usuario.test", "hash-almacenado", true);
        when(usuarioRepositorio.buscarPorUsuari("usuario.test")).thenReturn(Optional.of(usuario));
        when(claveServicio.verificar("clave-correcta", "hash-almacenado")).thenReturn(true);
        when(rolSucuRepositorio.resolverSucursalesAccesibles(1)).thenReturn(List.of());

        ExcepcionValidacion excepcion = assertThrows(ExcepcionValidacion.class,
                () -> autenticacionServicio.login(new LoginRequestDTO("usuario.test", "clave-correcta"), null, null));
        assertEquals("sucursalId", excepcion.getErrores().get(0).campo());
    }

    /** Con varias sucursales no se entra a ninguna por defecto: la sesion queda sin sucursal ni permisos. */
    @Test
    void login_deberiaDejarLaSeleccionPendiente_cuandoTieneVariasSucursales() {
        PersUsua usuario = nuevoUsuario(1, "usuario.test", "hash-almacenado", true);
        when(usuarioRepositorio.buscarPorUsuari("usuario.test")).thenReturn(Optional.of(usuario));
        when(claveServicio.verificar("clave-correcta", "hash-almacenado")).thenReturn(true);
        when(rolSucuRepositorio.resolverSucursalesAccesibles(1)).thenReturn(List.of(nuevaSucursal(10), nuevaSucursal(20)));
        when(tokenServicio.emitirAccessToken(any(), eq(Set.of()), isNull(), eq(false))).thenReturn("access-token");
        when(tokenServicio.generarRefreshTokenCrudo()).thenReturn("refresh-crudo");
        when(tokenServicio.hashearRefreshToken("refresh-crudo")).thenReturn("hash-refresh");
        when(tokenServicio.duracionAccessTokenMinutos()).thenReturn(15L);
        when(tokenServicio.inactividadRefreshTokenMinutos()).thenReturn(INACTIVIDAD_REFRESH_MINUTOS);
        when(tokenServicio.inactividadSesionSegundos()).thenReturn(INACTIVIDAD_SESION_SEGUNDOS);

        ResultadoAutenticacion resultado = autenticacionServicio.login(
                new LoginRequestDTO("usuario.test", "clave-correcta"), null, null);

        assertTrue(resultado.respuesta().requiereSeleccionSucursal());
        assertNull(resultado.respuesta().sucursalId());
        assertTrue(resultado.respuesta().permisos().isEmpty());
        assertEquals(2, resultado.respuesta().sucursales().size());
        assertNull(capturarRefreshTokenCreado().getSucursal());
        verify(rolPermRepositorio, never()).resolverPermisosDePersona(any());
    }

    @Test
    void login_deberiaEntrarDirecto_cuandoTieneUnaSolaSucursal() {
        PersUsua usuario = nuevoUsuario(1, "usuario.test", "hash-almacenado", true);
        when(usuarioRepositorio.buscarPorUsuari("usuario.test")).thenReturn(Optional.of(usuario));
        when(claveServicio.verificar("clave-correcta", "hash-almacenado")).thenReturn(true);
        when(rolSucuRepositorio.resolverSucursalesAccesibles(1)).thenReturn(List.of(nuevaSucursal(10)));
        when(rolPermRepositorio.resolverPermisosDePersona(1)).thenReturn(Set.of("caja-crud:buscar"));
        when(tokenServicio.emitirAccessToken(any(), any(), eq(10), eq(false))).thenReturn("access-token");
        when(tokenServicio.generarRefreshTokenCrudo()).thenReturn("refresh-crudo");
        when(tokenServicio.hashearRefreshToken("refresh-crudo")).thenReturn("hash-refresh");
        when(tokenServicio.duracionAccessTokenMinutos()).thenReturn(15L);
        when(tokenServicio.inactividadRefreshTokenMinutos()).thenReturn(INACTIVIDAD_REFRESH_MINUTOS);
        when(tokenServicio.inactividadSesionSegundos()).thenReturn(INACTIVIDAD_SESION_SEGUNDOS);

        ResultadoAutenticacion resultado = autenticacionServicio.login(
                new LoginRequestDTO("usuario.test", "clave-correcta"), null, null);

        assertFalse(resultado.respuesta().requiereSeleccionSucursal());
        assertEquals(10, resultado.respuesta().sucursalId());
        assertEquals(List.of("caja-crud:buscar"), resultado.respuesta().permisos());
    }

    // ---------- refrescar ----------

    @Test
    void refrescar_deberiaRotarElToken_cuandoEsValido() {
        PersUsua usuario = nuevoUsuario(1, "usuario.test", "hash", true);
        Sucursal sucursalPrevia = nuevaSucursal(10);
        RefreshToken tokenActual = nuevoRefreshToken(usuario, sucursalPrevia, false, OffsetDateTime.now().plusDays(1));
        when(tokenServicio.hashearRefreshToken("token-crudo")).thenReturn("hash-actual");
        when(refreshTokenRepositorio.buscarPorHashParaActualizar("hash-actual")).thenReturn(Optional.of(tokenActual));
        when(rolSucuRepositorio.resolverSucursalesAccesibles(1)).thenReturn(List.of(sucursalPrevia));
        when(rolPermRepositorio.resolverPermisosDePersona(1)).thenReturn(Set.of("sucursales:buscar"));
        when(tokenServicio.emitirAccessToken(any(), any(), any(), anyBoolean())).thenReturn("nuevo-access-token");
        when(tokenServicio.generarRefreshTokenCrudo()).thenReturn("nuevo-refresh-crudo");
        when(tokenServicio.hashearRefreshToken("nuevo-refresh-crudo")).thenReturn("hash-nuevo-refresh");
        when(tokenServicio.duracionAccessTokenMinutos()).thenReturn(15L);
        when(tokenServicio.inactividadRefreshTokenMinutos()).thenReturn(INACTIVIDAD_REFRESH_MINUTOS);
        when(tokenServicio.inactividadSesionSegundos()).thenReturn(INACTIVIDAD_SESION_SEGUNDOS);

        ResultadoAutenticacion resultado = autenticacionServicio.refrescar("token-crudo", "127.0.0.1", "JUnit");

        assertTrue(tokenActual.getRevocado());
        assertEquals("rotacion", tokenActual.getMotivoRevocacion());
        assertEquals("nuevo-access-token", resultado.respuesta().accessToken());
        assertEquals(10, resultado.respuesta().sucursalId());
        assertEquals(1800L, resultado.respuesta().inactividadSegundos());

        RefreshToken nuevo = capturarRefreshTokenCreado();
        assertEquals(tokenActual, nuevo.getTokenPadre());
        assertExpiraPorInactividad(nuevo);
    }

    @Test
    void refrescar_deberiaLanzarNoAutenticado_cuandoElTokenNoExiste() {
        when(tokenServicio.hashearRefreshToken("token-crudo")).thenReturn("hash-inexistente");
        when(refreshTokenRepositorio.buscarPorHashParaActualizar("hash-inexistente")).thenReturn(Optional.empty());

        assertThrows(ExcepcionNoAutenticado.class, () -> autenticacionServicio.refrescar("token-crudo", null, null));
    }

    @Test
    void refrescar_deberiaRevocarTodosLosVigentes_cuandoElTokenYaEstabaRevocado() {
        PersUsua usuario = nuevoUsuario(1, "usuario.test", "hash", true);
        RefreshToken tokenActual = nuevoRefreshToken(usuario, null, true, OffsetDateTime.now().plusDays(1));
        RefreshToken vigente1 = nuevoRefreshToken(usuario, null, false, OffsetDateTime.now().plusDays(1));
        RefreshToken vigente2 = nuevoRefreshToken(usuario, null, false, OffsetDateTime.now().plusDays(1));
        when(tokenServicio.hashearRefreshToken("token-robado")).thenReturn("hash-revocado");
        when(refreshTokenRepositorio.buscarPorHashParaActualizar("hash-revocado")).thenReturn(Optional.of(tokenActual));
        when(refreshTokenRepositorio.buscarVigentesDePersona(1)).thenReturn(List.of(vigente1, vigente2));

        assertThrows(ExcepcionNoAutenticado.class, () -> autenticacionServicio.refrescar("token-robado", null, null));

        assertTrue(vigente1.getRevocado());
        assertEquals("reuso_detectado", vigente1.getMotivoRevocacion());
        assertTrue(vigente2.getRevocado());
        assertEquals("reuso_detectado", vigente2.getMotivoRevocacion());
    }

    @Test
    void refrescar_deberiaLanzarNoAutenticado_cuandoElTokenEstaExpirado() {
        PersUsua usuario = nuevoUsuario(1, "usuario.test", "hash", true);
        RefreshToken tokenActual = nuevoRefreshToken(usuario, null, false, OffsetDateTime.now().minusDays(1));
        when(tokenServicio.hashearRefreshToken("token-crudo")).thenReturn("hash-expirado");
        when(refreshTokenRepositorio.buscarPorHashParaActualizar("hash-expirado")).thenReturn(Optional.of(tokenActual));

        assertThrows(ExcepcionNoAutenticado.class, () -> autenticacionServicio.refrescar("token-crudo", null, null));
    }

    /** Sesion abandonada: el ultimo uso fue hace mas de los 35 minutos de inactividad permitidos. */
    @Test
    void refrescar_deberiaLanzarNoAutenticadoSinRotar_cuandoVencioPorInactividad() {
        PersUsua usuario = nuevoUsuario(1, "usuario.test", "hash", true);
        RefreshToken tokenActual = nuevoRefreshToken(usuario, null, false, OffsetDateTime.now().minusSeconds(1));
        tokenActual.setFechaHoraEmision(OffsetDateTime.now().minusMinutes(INACTIVIDAD_REFRESH_MINUTOS).minusSeconds(1));
        when(tokenServicio.hashearRefreshToken("token-crudo")).thenReturn("hash-inactivo");
        when(refreshTokenRepositorio.buscarPorHashParaActualizar("hash-inactivo")).thenReturn(Optional.of(tokenActual));

        assertThrows(ExcepcionNoAutenticado.class, () -> autenticacionServicio.refrescar("token-crudo", null, null));
        assertFalse(tokenActual.getRevocado());
        verify(refreshTokenRepositorio, never()).crear(any());
        verify(refreshTokenRepositorio, never()).buscarVigentesDePersona(any());
    }

    @Test
    void refrescar_noDeberiaRevocarTodasLasSesiones_cuandoElTokenSeRotoDentroDelMargenDeGracia() {
        asignarGraciaReuso(30L);
        PersUsua usuario = nuevoUsuario(1, "usuario.test", "hash", true);
        RefreshToken tokenRotado = nuevoRefreshToken(usuario, null, true, OffsetDateTime.now().plusMinutes(30));
        tokenRotado.setMotivoRevocacion("rotacion");
        tokenRotado.setFechaHoraRevocado(OffsetDateTime.now().minusSeconds(5));
        when(tokenServicio.hashearRefreshToken("token-recien-rotado")).thenReturn("hash-rotado");
        when(refreshTokenRepositorio.buscarPorHashParaActualizar("hash-rotado")).thenReturn(Optional.of(tokenRotado));

        assertThrows(ExcepcionNoAutenticado.class,
                () -> autenticacionServicio.refrescar("token-recien-rotado", null, null));
        verify(refreshTokenRepositorio, never()).buscarVigentesDePersona(any());
        verify(refreshTokenRepositorio, never()).crear(any());
    }

    @Test
    void refrescar_deberiaTratarComoReuso_cuandoLaRotacionSuperaElMargenDeGracia() {
        asignarGraciaReuso(30L);
        PersUsua usuario = nuevoUsuario(1, "usuario.test", "hash", true);
        RefreshToken tokenRotado = nuevoRefreshToken(usuario, null, true, OffsetDateTime.now().plusMinutes(30));
        tokenRotado.setMotivoRevocacion("rotacion");
        tokenRotado.setFechaHoraRevocado(OffsetDateTime.now().minusSeconds(31));
        RefreshToken vigente = nuevoRefreshToken(usuario, null, false, OffsetDateTime.now().plusMinutes(30));
        when(tokenServicio.hashearRefreshToken("token-viejo")).thenReturn("hash-rotado");
        when(refreshTokenRepositorio.buscarPorHashParaActualizar("hash-rotado")).thenReturn(Optional.of(tokenRotado));
        when(refreshTokenRepositorio.buscarVigentesDePersona(1)).thenReturn(List.of(vigente));

        assertThrows(ExcepcionNoAutenticado.class, () -> autenticacionServicio.refrescar("token-viejo", null, null));
        assertTrue(vigente.getRevocado());
        assertEquals("reuso_detectado", vigente.getMotivoRevocacion());
    }

    /** El margen solo cubre rotaciones: un token cerrado por logout reutilizado sigue siendo reuso. */
    @Test
    void refrescar_deberiaTratarComoReuso_cuandoElTokenRecienteFueRevocadoPorLogout() {
        asignarGraciaReuso(30L);
        PersUsua usuario = nuevoUsuario(1, "usuario.test", "hash", true);
        RefreshToken tokenCerrado = nuevoRefreshToken(usuario, null, true, OffsetDateTime.now().plusMinutes(30));
        tokenCerrado.setMotivoRevocacion("logout");
        tokenCerrado.setFechaHoraRevocado(OffsetDateTime.now().minusSeconds(5));
        when(tokenServicio.hashearRefreshToken("token-cerrado")).thenReturn("hash-cerrado");
        when(refreshTokenRepositorio.buscarPorHashParaActualizar("hash-cerrado")).thenReturn(Optional.of(tokenCerrado));
        when(refreshTokenRepositorio.buscarVigentesDePersona(1)).thenReturn(List.of());

        assertThrows(ExcepcionNoAutenticado.class, () -> autenticacionServicio.refrescar("token-cerrado", null, null));
        verify(refreshTokenRepositorio).buscarVigentesDePersona(1);
    }

    @Test
    void refrescar_deberiaLanzarNoAutenticado_cuandoElUsuarioEstaInactivo() {
        PersUsua usuario = nuevoUsuario(1, "usuario.test", "hash", false);
        RefreshToken tokenActual = nuevoRefreshToken(usuario, null, false, OffsetDateTime.now().plusDays(1));
        when(tokenServicio.hashearRefreshToken("token-crudo")).thenReturn("hash-actual");
        when(refreshTokenRepositorio.buscarPorHashParaActualizar("hash-actual")).thenReturn(Optional.of(tokenActual));

        assertThrows(ExcepcionNoAutenticado.class, () -> autenticacionServicio.refrescar("token-crudo", null, null));
    }

    @Test
    void refrescar_deberiaReasignarSucursalPorDefecto_cuandoLaPreviaYaNoEsAccesible() {
        PersUsua usuario = nuevoUsuario(1, "usuario.test", "hash", true);
        Sucursal sucursalPrevia = nuevaSucursal(10);
        Sucursal sucursalNueva = nuevaSucursal(20);
        RefreshToken tokenActual = nuevoRefreshToken(usuario, sucursalPrevia, false, OffsetDateTime.now().plusDays(1));
        when(tokenServicio.hashearRefreshToken("token-crudo")).thenReturn("hash-actual");
        when(refreshTokenRepositorio.buscarPorHashParaActualizar("hash-actual")).thenReturn(Optional.of(tokenActual));
        when(rolSucuRepositorio.resolverSucursalesAccesibles(1)).thenReturn(List.of(sucursalNueva));
        when(rolPermRepositorio.resolverPermisosDePersona(1)).thenReturn(Set.of());
        when(tokenServicio.emitirAccessToken(any(), any(), any(), anyBoolean())).thenReturn("access-token");
        when(tokenServicio.generarRefreshTokenCrudo()).thenReturn("refresh-crudo");
        when(tokenServicio.hashearRefreshToken("refresh-crudo")).thenReturn("hash-refresh");
        when(tokenServicio.duracionAccessTokenMinutos()).thenReturn(15L);
        when(tokenServicio.inactividadRefreshTokenMinutos()).thenReturn(INACTIVIDAD_REFRESH_MINUTOS);
        when(tokenServicio.inactividadSesionSegundos()).thenReturn(INACTIVIDAD_SESION_SEGUNDOS);

        ResultadoAutenticacion resultado = autenticacionServicio.refrescar("token-crudo", null, null);

        assertEquals(20, resultado.respuesta().sucursalId());
    }

    /**
     * Renovar no debe saltarse la seleccion: tanto si aun no se eligio
     * (sucursal previa nula) como si se perdio el acceso a la elegida, con
     * varias sucursales la sesion vuelve a quedar pendiente.
     */
    @Test
    void refrescar_deberiaMantenerLaSeleccionPendiente_cuandoNoHaySucursalVigenteYTieneVarias() {
        PersUsua usuario = nuevoUsuario(1, "usuario.test", "hash", true);
        for (Sucursal sucursalPrevia : Arrays.asList(null, nuevaSucursal(99))) {
            clearInvocations(refreshTokenRepositorio);
            RefreshToken tokenActual = nuevoRefreshToken(usuario, sucursalPrevia, false, OffsetDateTime.now().plusMinutes(30));
            when(tokenServicio.hashearRefreshToken("token-crudo")).thenReturn("hash-actual");
            when(refreshTokenRepositorio.buscarPorHashParaActualizar("hash-actual")).thenReturn(Optional.of(tokenActual));
            when(rolSucuRepositorio.resolverSucursalesAccesibles(1)).thenReturn(List.of(nuevaSucursal(10), nuevaSucursal(20)));
            when(tokenServicio.emitirAccessToken(any(), eq(Set.of()), isNull(), eq(false))).thenReturn("access-token");
            when(tokenServicio.generarRefreshTokenCrudo()).thenReturn("refresh-crudo");
            when(tokenServicio.hashearRefreshToken("refresh-crudo")).thenReturn("hash-refresh");
            when(tokenServicio.duracionAccessTokenMinutos()).thenReturn(15L);
            when(tokenServicio.inactividadRefreshTokenMinutos()).thenReturn(INACTIVIDAD_REFRESH_MINUTOS);
            when(tokenServicio.inactividadSesionSegundos()).thenReturn(INACTIVIDAD_SESION_SEGUNDOS);

            ResultadoAutenticacion resultado = autenticacionServicio.refrescar("token-crudo", null, null);

            assertTrue(resultado.respuesta().requiereSeleccionSucursal(), "previa=" + sucursalPrevia);
            assertNull(resultado.respuesta().sucursalId());
            assertTrue(resultado.respuesta().permisos().isEmpty());
            assertNull(capturarRefreshTokenCreado().getSucursal());
        }
        verify(rolPermRepositorio, never()).resolverPermisosDePersona(any());
    }

    /**
     * La revocacion por reuso ocurre antes de lanzar ExcepcionNoAutenticado:
     * si la transaccion hiciera rollback, el token robado seguiria vigente.
     */
    @Test
    void refrescarYCambiarSucursal_noDeberianHacerRollback_anteExcepcionNoAutenticado() throws NoSuchMethodException {
        for (Method metodo : List.of(
                AutenticacionServicio.class.getMethod("refrescar", String.class, String.class, String.class),
                AutenticacionServicio.class.getMethod("cambiarSucursal", Integer.class, String.class, Integer.class,
                        String.class, String.class))) {
            Transactional transactional = metodo.getAnnotation(Transactional.class);
            assertTrue(List.of(transactional.dontRollbackOn()).contains(ExcepcionNoAutenticado.class), metodo.getName());
        }
    }

    // ---------- logout ----------

    @Test
    void logout_deberiaRevocarElToken_cuandoExisteYNoEstabaRevocado() {
        PersUsua usuario = nuevoUsuario(1, "usuario.test", "hash", true);
        RefreshToken token = nuevoRefreshToken(usuario, null, false, OffsetDateTime.now().plusDays(1));
        when(tokenServicio.hashearRefreshToken("token-crudo")).thenReturn("hash-actual");
        when(refreshTokenRepositorio.buscarPorHashParaActualizar("hash-actual")).thenReturn(Optional.of(token));

        autenticacionServicio.logout("token-crudo");

        assertTrue(token.getRevocado());
        assertEquals("logout", token.getMotivoRevocacion());
    }

    @Test
    void logout_noDeberiaFallar_cuandoElTokenNoExiste() {
        when(tokenServicio.hashearRefreshToken("token-crudo")).thenReturn("hash-inexistente");
        when(refreshTokenRepositorio.buscarPorHashParaActualizar("hash-inexistente")).thenReturn(Optional.empty());

        autenticacionServicio.logout("token-crudo");
    }

    // ---------- cambiarSucursal ----------

    @Test
    void cambiarSucursal_deberiaRotarElTokenYEmitirSesionConLaNuevaSucursal() {
        PersUsua usuario = nuevoUsuario(1, "usuario.test", "hash", true);
        Sucursal sucursalPrevia = nuevaSucursal(10);
        Sucursal sucursalNueva = nuevaSucursal(20);
        RefreshToken tokenActual = nuevoRefreshToken(usuario, sucursalPrevia, false, OffsetDateTime.now().plusDays(1));
        when(tokenServicio.hashearRefreshToken("token-crudo")).thenReturn("hash-actual");
        when(refreshTokenRepositorio.buscarPorHashParaActualizar("hash-actual")).thenReturn(Optional.of(tokenActual));
        when(rolSucuRepositorio.resolverSucursalesAccesibles(1)).thenReturn(List.of(sucursalPrevia, sucursalNueva));
        when(rolPermRepositorio.resolverPermisosDePersona(1)).thenReturn(Set.of("caja-crud:buscar"));
        when(tokenServicio.emitirAccessToken(any(), any(), eq(20), eq(false))).thenReturn("access-token");
        when(tokenServicio.generarRefreshTokenCrudo()).thenReturn("refresh-crudo");
        when(tokenServicio.hashearRefreshToken("refresh-crudo")).thenReturn("hash-refresh");
        when(tokenServicio.duracionAccessTokenMinutos()).thenReturn(15L);
        when(tokenServicio.inactividadRefreshTokenMinutos()).thenReturn(INACTIVIDAD_REFRESH_MINUTOS);
        when(tokenServicio.inactividadSesionSegundos()).thenReturn(INACTIVIDAD_SESION_SEGUNDOS);

        ResultadoAutenticacion resultado = autenticacionServicio.cambiarSucursal(1, "token-crudo", 20, null, null);

        assertEquals(20, resultado.respuesta().sucursalId());
        assertEquals(2, resultado.respuesta().sucursales().size());
        assertTrue(tokenActual.getRevocado());
        assertEquals("cambio_sucursal", tokenActual.getMotivoRevocacion());
        assertEquals(1800L, resultado.respuesta().inactividadSegundos());

        RefreshToken nuevo = capturarRefreshTokenCreado();
        assertEquals(20, nuevo.getSucursal().getSucursalId());
        assertEquals(tokenActual, nuevo.getTokenPadre());
        assertExpiraPorInactividad(nuevo);
    }

    /** Segundo paso del login: desde la sesion pendiente se elige la sucursal y se obtienen los permisos. */
    @Test
    void cambiarSucursal_deberiaCompletarLaSesion_cuandoLaSeleccionEstabaPendiente() {
        PersUsua usuario = nuevoUsuario(1, "usuario.test", "hash", true);
        RefreshToken tokenPendiente = nuevoRefreshToken(usuario, null, false, OffsetDateTime.now().plusMinutes(30));
        when(tokenServicio.hashearRefreshToken("token-crudo")).thenReturn("hash-actual");
        when(refreshTokenRepositorio.buscarPorHashParaActualizar("hash-actual")).thenReturn(Optional.of(tokenPendiente));
        when(rolSucuRepositorio.resolverSucursalesAccesibles(1)).thenReturn(List.of(nuevaSucursal(10), nuevaSucursal(20)));
        when(rolPermRepositorio.resolverPermisosDePersona(1)).thenReturn(Set.of("caja-crud:buscar"));
        when(tokenServicio.emitirAccessToken(any(), eq(Set.of("caja-crud:buscar")), eq(20), eq(false))).thenReturn("access-token");
        when(tokenServicio.generarRefreshTokenCrudo()).thenReturn("refresh-crudo");
        when(tokenServicio.hashearRefreshToken("refresh-crudo")).thenReturn("hash-refresh");
        when(tokenServicio.duracionAccessTokenMinutos()).thenReturn(15L);
        when(tokenServicio.inactividadRefreshTokenMinutos()).thenReturn(INACTIVIDAD_REFRESH_MINUTOS);
        when(tokenServicio.inactividadSesionSegundos()).thenReturn(INACTIVIDAD_SESION_SEGUNDOS);

        ResultadoAutenticacion resultado = autenticacionServicio.cambiarSucursal(1, "token-crudo", 20, null, null);

        assertFalse(resultado.respuesta().requiereSeleccionSucursal());
        assertEquals(20, resultado.respuesta().sucursalId());
        assertEquals(List.of("caja-crud:buscar"), resultado.respuesta().permisos());
        assertTrue(tokenPendiente.getRevocado());
        assertEquals(20, capturarRefreshTokenCreado().getSucursal().getSucursalId());
    }

    @Test
    void cambiarSucursal_deberiaLanzarNoAutenticado_cuandoLaCookieEsDeOtraPersona() {
        PersUsua otroUsuario = nuevoUsuario(2, "otro.usuario", "hash", true);
        RefreshToken tokenAjeno = nuevoRefreshToken(otroUsuario, null, false, OffsetDateTime.now().plusDays(1));
        when(tokenServicio.hashearRefreshToken("token-crudo")).thenReturn("hash-ajeno");
        when(refreshTokenRepositorio.buscarPorHashParaActualizar("hash-ajeno")).thenReturn(Optional.of(tokenAjeno));

        assertThrows(ExcepcionNoAutenticado.class,
                () -> autenticacionServicio.cambiarSucursal(1, "token-crudo", 20, null, null));
        assertFalse(tokenAjeno.getRevocado());
        verify(refreshTokenRepositorio, never()).crear(any());
    }

    @Test
    void cambiarSucursal_deberiaLanzarValidacion_cuandoLaSucursalNoEsAccesible() {
        PersUsua usuario = nuevoUsuario(1, "usuario.test", "hash", true);
        RefreshToken tokenActual = nuevoRefreshToken(usuario, nuevaSucursal(10), false, OffsetDateTime.now().plusDays(1));
        when(tokenServicio.hashearRefreshToken("token-crudo")).thenReturn("hash-actual");
        when(refreshTokenRepositorio.buscarPorHashParaActualizar("hash-actual")).thenReturn(Optional.of(tokenActual));
        when(rolSucuRepositorio.resolverSucursalesAccesibles(1)).thenReturn(List.of(nuevaSucursal(10)));

        ExcepcionValidacion excepcion = assertThrows(ExcepcionValidacion.class,
                () -> autenticacionServicio.cambiarSucursal(1, "token-crudo", 99, null, null));
        assertEquals("sucursalId", excepcion.getErrores().get(0).campo());
        assertFalse(tokenActual.getRevocado());
    }

    @Test
    void cambiarSucursal_deberiaLanzarNegocio_cuandoLaClaveEstaCaducada() {
        PersUsua usuario = nuevoUsuario(1, "usuario.test", "hash", true);
        usuario.setCaducaClav(Boolean.TRUE);
        RefreshToken tokenActual = nuevoRefreshToken(usuario, nuevaSucursal(10), false, OffsetDateTime.now().plusDays(1));
        when(tokenServicio.hashearRefreshToken("token-crudo")).thenReturn("hash-actual");
        when(refreshTokenRepositorio.buscarPorHashParaActualizar("hash-actual")).thenReturn(Optional.of(tokenActual));

        assertThrows(ExcepcionNegocio.class,
                () -> autenticacionServicio.cambiarSucursal(1, "token-crudo", 10, null, null));
        verify(refreshTokenRepositorio, never()).crear(any());
    }

    // ---------- cambiarClave ----------

    @Test
    void cambiarClave_deberiaActualizarLaClaveYRevocarSesiones_cuandoNoLlegaCookie() {
        PersUsua usuario = nuevoUsuario(1, "usuario.test", "hash-viejo", true);
        RefreshToken otraSesion = nuevoRefreshToken(usuario, null, false, OffsetDateTime.now().plusDays(1));
        when(usuarioRepositorio.buscarPorId(1)).thenReturn(Optional.of(usuario));
        when(claveServicio.verificar("clave-actual", "hash-viejo")).thenReturn(true);
        when(claveServicio.hashear("clave-nueva-segura")).thenReturn("hash-nuevo");
        when(refreshTokenRepositorio.buscarVigentesDePersona(1)).thenReturn(List.of(otraSesion));

        Optional<ResultadoAutenticacion> resultado = autenticacionServicio.cambiarClave(1,
                new CambioClaveDTO("clave-actual", "clave-nueva-segura"), null, null, null);

        assertTrue(resultado.isEmpty());
        assertEquals("hash-nuevo", usuario.getClave());
        assertFalse(usuario.getCaducaClav());
        assertNull(usuario.getCaducaFechHora());
        assertTrue(otraSesion.getRevocado());
        assertEquals("cambio_clave", otraSesion.getMotivoRevocacion());
    }

    @Test
    void cambiarClave_deberiaEmitirSesionConPermisosCompletos_cuandoLlegaLaCookieVigente() {
        PersUsua usuario = nuevoUsuario(1, "usuario.test", "hash-viejo", true);
        usuario.setCaducaClav(Boolean.TRUE);
        Sucursal sucursal = nuevaSucursal(10);
        RefreshToken sesionActual = nuevoRefreshToken(usuario, sucursal, false, OffsetDateTime.now().plusDays(1));
        when(usuarioRepositorio.buscarPorId(1)).thenReturn(Optional.of(usuario));
        when(claveServicio.verificar("clave-actual", "hash-viejo")).thenReturn(true);
        when(claveServicio.hashear("clave-nueva-segura")).thenReturn("hash-nuevo");
        when(tokenServicio.hashearRefreshToken("token-crudo")).thenReturn("hash-actual");
        when(refreshTokenRepositorio.buscarPorHashParaActualizar("hash-actual")).thenReturn(Optional.of(sesionActual));
        when(refreshTokenRepositorio.buscarVigentesDePersona(1)).thenReturn(List.of(sesionActual));
        when(rolSucuRepositorio.resolverSucursalesAccesibles(1)).thenReturn(List.of(sucursal));
        when(rolPermRepositorio.resolverPermisosDePersona(1)).thenReturn(Set.of("caja-crud:buscar"));
        when(tokenServicio.emitirAccessToken(any(), any(), eq(10), eq(false))).thenReturn("access-token");
        when(tokenServicio.generarRefreshTokenCrudo()).thenReturn("refresh-crudo");
        when(tokenServicio.hashearRefreshToken("refresh-crudo")).thenReturn("hash-refresh");
        when(tokenServicio.duracionAccessTokenMinutos()).thenReturn(15L);
        when(tokenServicio.inactividadRefreshTokenMinutos()).thenReturn(INACTIVIDAD_REFRESH_MINUTOS);
        when(tokenServicio.inactividadSesionSegundos()).thenReturn(INACTIVIDAD_SESION_SEGUNDOS);

        Optional<ResultadoAutenticacion> resultado = autenticacionServicio.cambiarClave(1,
                new CambioClaveDTO("clave-actual", "clave-nueva-segura"), "token-crudo", null, null);

        assertTrue(resultado.isPresent());
        assertFalse(resultado.get().respuesta().claveCaducada());
        assertEquals(List.of("caja-crud:buscar"), resultado.get().respuesta().permisos());
        assertTrue(sesionActual.getRevocado());
        assertEquals("cambio_clave", sesionActual.getMotivoRevocacion());
        assertEquals(1800L, resultado.get().respuesta().inactividadSegundos());
        assertExpiraPorInactividad(capturarRefreshTokenCreado());
    }

    @Test
    void cambiarClave_deberiaLanzarValidacion_cuandoLaClaveActualEsIncorrecta() {
        PersUsua usuario = nuevoUsuario(1, "usuario.test", "hash-viejo", true);
        when(usuarioRepositorio.buscarPorId(1)).thenReturn(Optional.of(usuario));
        when(claveServicio.verificar("clave-incorrecta", "hash-viejo")).thenReturn(false);

        ExcepcionValidacion excepcion = assertThrows(ExcepcionValidacion.class, () -> autenticacionServicio
                .cambiarClave(1, new CambioClaveDTO("clave-incorrecta", "clave-nueva-segura"), null, null, null));
        assertEquals("claveActual", excepcion.getErrores().get(0).campo());
    }

    @Test
    void cambiarClave_deberiaLanzarNoAutenticado_cuandoElUsuarioNoExiste() {
        when(usuarioRepositorio.buscarPorId(99)).thenReturn(Optional.empty());

        assertThrows(ExcepcionNoAutenticado.class, () -> autenticacionServicio
                .cambiarClave(99, new CambioClaveDTO("clave-actual", "clave-nueva-segura"), null, null, null));
    }

    // ---------- purga ----------

    @Test
    void purgarRefreshTokensExpirados_deberiaDelegarConElLimiteDeRetencion() {
        when(refreshTokenRepositorio.purgarExpiradosAntesDe(any())).thenReturn(3);

        assertEquals(3, autenticacionServicio.purgarRefreshTokensExpirados());
        verify(refreshTokenRepositorio).purgarExpiradosAntesDe(any(OffsetDateTime.class));
    }

    // ---------- helpers ----------

    private RefreshToken capturarRefreshTokenCreado() {
        ArgumentCaptor<RefreshToken> captor = ArgumentCaptor.forClass(RefreshToken.class);
        verify(refreshTokenRepositorio).crear(captor.capture());
        return captor.getValue();
    }

    /** Vencimiento deslizante: fechaHoraExpira = fechaHoraEmision + 35 minutos de inactividad, exacto. */
    private void assertExpiraPorInactividad(RefreshToken token) {
        assertEquals(token.getFechaHoraEmision().plusMinutes(INACTIVIDAD_REFRESH_MINUTOS), token.getFechaHoraExpira());
        OffsetDateTime ahora = OffsetDateTime.now();
        assertFalse(token.getFechaHoraEmision().isAfter(ahora));
        assertTrue(token.getFechaHoraEmision().isAfter(ahora.minusSeconds(5)));
    }

    /** {@code @InjectMocks} no resuelve {@code @ConfigProperty}: el margen queda en 0 salvo que el test lo fije. */
    private void asignarGraciaReuso(long segundos) {
        try {
            Field campo = AutenticacionServicio.class.getDeclaredField("graciaReusoSegundos");
            campo.setAccessible(true);
            campo.setLong(autenticacionServicio, segundos);
        } catch (ReflectiveOperationException excepcion) {
            throw new IllegalStateException(excepcion);
        }
    }

    private Persona nuevaPersona(Integer personaId) {
        Persona persona = new Persona();
        persona.setPersonaId(personaId);
        persona.setCedulaRuc("0999999999");
        persona.setApelli("Apellido Test");
        persona.setNombre("Nombre Test");
        persona.setEstado(Boolean.TRUE);
        return persona;
    }

    private BloqueoLogin nuevoBloqueo(Integer personaId, OffsetDateTime bloqueadoHasta) {
        BloqueoLogin bloqueo = new BloqueoLogin();
        bloqueo.setPersonaId(personaId);
        bloqueo.setIntentosFallidos(0);
        bloqueo.setFechaHoraUltimoFallo(bloqueadoHasta.minusMinutes(15));
        bloqueo.setBloqueadoHasta(bloqueadoHasta);
        return bloqueo;
    }

    private PersUsua nuevoUsuario(Integer personaId, String usuari, String claveHash, boolean estado) {
        PersUsua usuario = new PersUsua();
        usuario.setPersona(nuevaPersona(personaId));
        usuario.setUsuari(usuari);
        usuario.setClave(claveHash);
        usuario.setCaducaClav(Boolean.FALSE);
        usuario.setEstado(estado);
        asignarPersonaId(usuario, personaId);
        return usuario;
    }

    private Sucursal nuevaSucursal(Integer sucursalId) {
        Sucursal sucursal = new Sucursal();
        sucursal.setSucursalId(sucursalId);
        sucursal.setDescri("Sucursal Test");
        sucursal.setEstado(Boolean.TRUE);
        return sucursal;
    }

    private RefreshToken nuevoRefreshToken(PersUsua usuario, Sucursal sucursal, boolean revocado, OffsetDateTime fechaHoraExpira) {
        RefreshToken token = new RefreshToken();
        token.setUsuario(usuario);
        token.setSucursal(sucursal);
        token.setRevocado(revocado);
        token.setFechaHoraExpira(fechaHoraExpira);
        token.setFechaHoraEmision(OffsetDateTime.now().minusMinutes(1));
        token.setTokenHash("hash-existente");
        return token;
    }

    /**
     * {@code PersUsua.personaId} no tiene setter propio (se sincroniza vía
     * {@code @MapsId} solo en un runtime JPA real); en un test unitario puro
     * hay que fijarlo por reflexión para que el resto del flujo (que navega
     * por {@code usuario.getPersonaId()}) tenga un valor coherente.
     */
    private void asignarPersonaId(PersUsua usuario, Integer personaId) {
        try {
            Field campo = PersUsua.class.getDeclaredField("personaId");
            campo.setAccessible(true);
            campo.set(usuario, personaId);
        } catch (ReflectiveOperationException excepcion) {
            throw new IllegalStateException(excepcion);
        }
    }
}
