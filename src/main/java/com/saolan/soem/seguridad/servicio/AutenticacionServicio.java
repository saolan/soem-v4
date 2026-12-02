package com.saolan.soem.seguridad.servicio;

import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.logging.Level;
import java.util.logging.Logger;

import org.eclipse.microprofile.config.inject.ConfigProperty;

import com.saolan.soem.compartido.dto.ComboDTO;
import com.saolan.soem.compartido.dto.ErrorCampo;
import com.saolan.soem.compartido.excepcion.ExcepcionDemasiadosIntentos;
import com.saolan.soem.compartido.excepcion.ExcepcionNegocio;
import com.saolan.soem.compartido.excepcion.ExcepcionNoAutenticado;
import com.saolan.soem.compartido.excepcion.ExcepcionValidacion;
import com.saolan.soem.configuracion.modelo.Sucursal;
import com.saolan.soem.seguridad.dto.CambioClaveDTO;
import com.saolan.soem.seguridad.dto.LoginRequestDTO;
import com.saolan.soem.seguridad.dto.LoginRespuestaDTO;
import com.saolan.soem.seguridad.mapeador.UsuarioMapeador;
import com.saolan.soem.seguridad.modelo.BloqueoLogin;
import com.saolan.soem.seguridad.modelo.PersUsua;
import com.saolan.soem.seguridad.modelo.RefreshToken;
import com.saolan.soem.seguridad.repositorio.BloqueoLoginRepositorio;
import com.saolan.soem.seguridad.repositorio.RefreshTokenRepositorio;
import com.saolan.soem.seguridad.repositorio.RolPermRepositorio;
import com.saolan.soem.seguridad.repositorio.RolSucuRepositorio;
import com.saolan.soem.seguridad.repositorio.UsuarioRepositorio;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

/**
 * Login, renovacion, cambio de sucursal, cambio de clave y cierre de sesion.
 * Los permisos y la sucursal activa se resuelven una unica vez por token (al
 * emitirlo), nunca en cada solicitud (ver comentario de diseno en
 * {@code FiltroAutorizacion}).
 * <p>
 * Clave caducada: el access token se emite sin permisos, por lo que todo
 * endpoint protegido con {@code @RequierePermiso} responde 403 y solo quedan
 * utilizables {@code /auth/cambiar-clave}, {@code /auth/me} y
 * {@code /auth/logout}. Al cambiar la clave se emite una sesion nueva con
 * los permisos completos.
 */
@ApplicationScoped
public class AutenticacionServicio {

    private static final Logger LOGGER = Logger.getLogger(AutenticacionServicio.class.getName());

    private static final String MENSAJE_CREDENCIALES_INVALIDAS = "Usuario o clave incorrectos";
    private static final String MENSAJE_SESION_INVALIDA = "La sesión no es válida, debe iniciar sesión nuevamente";
    private static final String MENSAJE_CLAVE_CADUCADA = "Su clave está caducada, debe cambiarla antes de continuar";

    private static final String MOTIVO_ROTACION = "rotacion";
    private static final String MOTIVO_LOGOUT = "logout";
    private static final String MOTIVO_REUSO = "reuso_detectado";
    private static final String MOTIVO_CAMBIO_CLAVE = "cambio_clave";
    private static final String MOTIVO_CAMBIO_SUCURSAL = "cambio_sucursal";

    @Inject
    private UsuarioRepositorio usuarioRepositorio;

    @Inject
    private RefreshTokenRepositorio refreshTokenRepositorio;

    @Inject
    private BloqueoLoginRepositorio bloqueoLoginRepositorio;

    @Inject
    private RolPermRepositorio rolPermRepositorio;

    @Inject
    private RolSucuRepositorio rolSucuRepositorio;

    @Inject
    private ClaveServicio claveServicio;

    @Inject
    private TokenServicio tokenServicio;

    @Inject
    private UsuarioMapeador usuarioMapeador;

    @Inject
    @ConfigProperty(name = "soem.jwt.refresh-token.retencion-dias", defaultValue = "30")
    private long retencionRefreshTokenDias;

    @Inject
    @ConfigProperty(name = "soem.jwt.refresh-token.gracia-reuso-segundos", defaultValue = "30")
    private long graciaReusoSegundos;

    /** Inicializados para los tests ({@code @InjectMocks} no resuelve {@code @ConfigProperty}). */
    @Inject
    @ConfigProperty(name = "soem.seguridad.login.max-intentos", defaultValue = "7")
    private int maxIntentosLogin = 7;

    /** Duracion del bloqueo, y tambien la ventana en que deben ocurrir los fallos consecutivos. */
    @Inject
    @ConfigProperty(name = "soem.seguridad.login.bloqueo-minutos", defaultValue = "15")
    private long bloqueoLoginMinutos = 15;

    /**
     * {@code dontRollbackOn}: el intento fallido se registra justo antes de
     * lanzar la excepcion; sin esta excepcion a la regla, el rollback lo
     * desharia y el limite de intentos nunca se alcanzaria.
     */
    @Transactional(dontRollbackOn = { ExcepcionNoAutenticado.class, ExcepcionDemasiadosIntentos.class })
    public ResultadoAutenticacion login(LoginRequestDTO request, String ipOrigen, String agenteUsuario) {
        Optional<PersUsua> usuarioActivo = usuarioRepositorio.buscarPorUsuari(request.usuario())
                .filter(u -> Boolean.TRUE.equals(u.getEstado()));

        if (usuarioActivo.isEmpty()) {
            claveServicio.simularVerificacion(request.clave());
            registrarLoginFallido(request.usuario(), ipOrigen);
            throw new ExcepcionNoAutenticado(MENSAJE_CREDENCIALES_INVALIDAS);
        }
        PersUsua usuario = usuarioActivo.get();
        OffsetDateTime ahora = OffsetDateTime.now();
        validarSinBloqueo(usuario, ahora, ipOrigen);
        if (!claveServicio.verificar(request.clave(), usuario.getClave())) {
            registrarLoginFallido(request.usuario(), ipOrigen);
            registrarIntentoFallido(usuario, ahora, ipOrigen);
            throw new ExcepcionNoAutenticado(MENSAJE_CREDENCIALES_INVALIDAS);
        }
        bloqueoLoginRepositorio.limpiar(usuario.getPersonaId());

        List<Sucursal> sucursalesAccesibles = rolSucuRepositorio.resolverSucursalesAccesibles(usuario.getPersonaId());
        Sucursal sucursalActiva = resolverSucursalInicial(sucursalesAccesibles);

        LOGGER.log(Level.INFO, "Inicio de sesión exitoso: usuario={0}, ip={1}",
                new Object[] { usuario.getUsuari(), ipOrigen });
        return emitirSesion(usuario, sucursalActiva, sucursalesAccesibles, ipOrigen, agenteUsuario, null);
    }

    /**
     * Rota el refresh token que llega en la cookie: si el hash ya esta
     * revocado, se interpreta como reuso de un token ya rotado (posible
     * robo) y se revocan todos los tokens vigentes de esa persona.
     * <p>
     * {@code dontRollbackOn}: esa revocacion se hace justo antes de lanzar
     * {@link ExcepcionNoAutenticado}; sin esta excepcion a la regla el
     * rollback la desharia y el token robado seguiria vigente.
     */
    @Transactional(dontRollbackOn = ExcepcionNoAutenticado.class)
    public ResultadoAutenticacion refrescar(String refreshTokenCrudo, String ipOrigen, String agenteUsuario) {
        RefreshToken tokenActual = validarRefreshVigente(refreshTokenCrudo, ipOrigen);
        PersUsua usuario = tokenActual.getUsuario();

        revocar(tokenActual, MOTIVO_ROTACION);

        List<Sucursal> sucursalesAccesibles = rolSucuRepositorio.resolverSucursalesAccesibles(usuario.getPersonaId());
        Sucursal sucursalActiva = mantenerOReasignarSucursal(tokenActual.getSucursal(), sucursalesAccesibles);

        return emitirSesion(usuario, sucursalActiva, sucursalesAccesibles, ipOrigen, agenteUsuario, tokenActual);
    }

    /**
     * Cambia la sucursal activa de la sesion sin volver a pedir la clave:
     * rota el refresh token de la cookie (que debe pertenecer a la misma
     * persona del access token) y emite un access token nuevo con la
     * sucursal elegida. Mismo {@code dontRollbackOn} que {@link #refrescar}.
     */
    @Transactional(dontRollbackOn = ExcepcionNoAutenticado.class)
    public ResultadoAutenticacion cambiarSucursal(Integer personaId, String refreshTokenCrudo, Integer sucursalId,
            String ipOrigen, String agenteUsuario) {
        RefreshToken tokenActual = validarRefreshVigente(refreshTokenCrudo, ipOrigen);
        PersUsua usuario = tokenActual.getUsuario();

        if (!usuario.getPersonaId().equals(personaId)) {
            LOGGER.log(Level.WARNING, "Cambio de sucursal rechazado: la cookie no corresponde al usuario del token, ip={0}",
                    ipOrigen);
            throw new ExcepcionNoAutenticado(MENSAJE_SESION_INVALIDA);
        }
        if (esClaveCaducada(usuario)) {
            throw new ExcepcionNegocio(MENSAJE_CLAVE_CADUCADA);
        }

        List<Sucursal> sucursalesAccesibles = rolSucuRepositorio.resolverSucursalesAccesibles(personaId);
        Sucursal sucursalActiva = resolverSucursalSolicitada(sucursalId, sucursalesAccesibles);

        revocar(tokenActual, MOTIVO_CAMBIO_SUCURSAL);
        return emitirSesion(usuario, sucursalActiva, sucursalesAccesibles, ipOrigen, agenteUsuario, tokenActual);
    }

    @Transactional
    public void logout(String refreshTokenCrudo) {
        String hash = tokenServicio.hashearRefreshToken(refreshTokenCrudo);
        refreshTokenRepositorio.buscarPorHashParaActualizar(hash)
                .filter(token -> !Boolean.TRUE.equals(token.getRevocado()))
                .ifPresent(token -> revocar(token, MOTIVO_LOGOUT));
    }

    /**
     * Cambia la clave y revoca todas las sesiones vigentes de la persona (el
     * resto de dispositivos queda fuera). Si la solicitud trae el refresh
     * token vigente de la sesion actual, se emite una sesion nueva con los
     * permisos completos (necesario para salir del estado de clave
     * caducada); si no, se devuelve vacio y el frontend debe iniciar sesion.
     */
    @Transactional
    public Optional<ResultadoAutenticacion> cambiarClave(Integer personaId, CambioClaveDTO cambioClaveDTO,
            String refreshTokenCrudo, String ipOrigen, String agenteUsuario) {
        PersUsua usuario = usuarioRepositorio.buscarPorId(personaId)
                .filter(u -> Boolean.TRUE.equals(u.getEstado()))
                .orElseThrow(() -> new ExcepcionNoAutenticado(MENSAJE_SESION_INVALIDA));

        if (!claveServicio.verificar(cambioClaveDTO.claveActual(), usuario.getClave())) {
            throw new ExcepcionValidacion("La clave actual no es correcta",
                    List.of(new ErrorCampo("claveActual", "La clave actual no es correcta")));
        }

        Optional<RefreshToken> sesionActual = buscarRefreshVigenteDePersona(refreshTokenCrudo, personaId);

        usuario.setClave(claveServicio.hashear(cambioClaveDTO.claveNueva()));
        usuario.setCaducaClav(Boolean.FALSE);
        usuario.setCaducaFechHora(null);
        revocarTodosVigentes(personaId, MOTIVO_CAMBIO_CLAVE);
        LOGGER.log(Level.INFO, "Clave cambiada: usuario={0}, ip={1}", new Object[] { usuario.getUsuari(), ipOrigen });

        if (sesionActual.isEmpty()) {
            return Optional.empty();
        }
        RefreshToken tokenActual = sesionActual.get();
        List<Sucursal> sucursalesAccesibles = rolSucuRepositorio.resolverSucursalesAccesibles(personaId);
        Sucursal sucursalActiva = mantenerOReasignarSucursal(tokenActual.getSucursal(), sucursalesAccesibles);
        return Optional.of(emitirSesion(usuario, sucursalActiva, sucursalesAccesibles, ipOrigen, agenteUsuario, tokenActual));
    }

    /**
     * Borra los refresh tokens expirados hace mas de
     * {@code soem.jwt.refresh-token.retencion-dias}. La retencion conserva la
     * cadena de rotaciones reciente para auditoria y deteccion de reuso.
     *
     * @return cantidad de tokens eliminados
     */
    @Transactional
    public int purgarRefreshTokensExpirados() {
        OffsetDateTime limite = OffsetDateTime.now().minusDays(retencionRefreshTokenDias);
        return refreshTokenRepositorio.purgarExpiradosAntesDe(limite);
    }

    /**
     * Valida el refresh token de la cookie: debe existir, no estar revocado
     * (si lo esta, es un reuso y se revocan todas las sesiones de la
     * persona), no estar expirado (vencimiento por inactividad) y pertenecer
     * a un usuario activo.
     * <p>
     * Excepcion al reuso: un token rotado hace menos de
     * {@code soem.jwt.refresh-token.gracia-reuso-segundos} se rechaza sin
     * revocar nada, porque lo habitual es una carrera legitima (dos pestanas
     * o una recarga durante la renovacion) y no un robo.
     * <p>
     * La fila queda bloqueada hasta el fin de la transaccion: una renovacion
     * simultanea con la misma cookie espera, ve el token ya rotado y cae en
     * ese margen de gracia, en lugar de emitir una segunda sesion.
     */
    private RefreshToken validarRefreshVigente(String refreshTokenCrudo, String ipOrigen) {
        String hash = tokenServicio.hashearRefreshToken(refreshTokenCrudo);
        RefreshToken tokenActual = refreshTokenRepositorio.buscarPorHashParaActualizar(hash)
                .orElseThrow(() -> new ExcepcionNoAutenticado(MENSAJE_SESION_INVALIDA));

        if (Boolean.TRUE.equals(tokenActual.getRevocado()) && esRotacionReciente(tokenActual)) {
            LOGGER.log(Level.INFO, "Refresh token recién rotado reutilizado dentro del margen de gracia: usuario={0}, ip={1}",
                    new Object[] { tokenActual.getUsuario().getUsuari(), ipOrigen });
            throw new ExcepcionNoAutenticado(MENSAJE_SESION_INVALIDA);
        }
        if (Boolean.TRUE.equals(tokenActual.getRevocado())) {
            revocarTodosVigentes(tokenActual.getUsuario().getPersonaId(), MOTIVO_REUSO);
            LOGGER.log(Level.WARNING, "Reuso de refresh token detectado: usuario={0}, ip={1}",
                    new Object[] { tokenActual.getUsuario().getUsuari(), ipOrigen });
            throw new ExcepcionNoAutenticado("Se detectó un uso inválido de la sesión, debe iniciar sesión nuevamente");
        }
        if (tokenActual.getFechaHoraExpira().isBefore(OffsetDateTime.now())) {
            throw new ExcepcionNoAutenticado(MENSAJE_SESION_INVALIDA);
        }
        if (!Boolean.TRUE.equals(tokenActual.getUsuario().getEstado())) {
            throw new ExcepcionNoAutenticado(MENSAJE_SESION_INVALIDA);
        }
        return tokenActual;
    }

    private boolean esRotacionReciente(RefreshToken token) {
        OffsetDateTime fechaHoraRevocado = token.getFechaHoraRevocado();
        return graciaReusoSegundos > 0
                && MOTIVO_ROTACION.equals(token.getMotivoRevocacion())
                && fechaHoraRevocado != null
                && fechaHoraRevocado.isAfter(OffsetDateTime.now().minusSeconds(graciaReusoSegundos));
    }

    /** Variante silenciosa: sin cookie o con una cookie no vigente de esa persona devuelve vacio, sin revocar nada. */
    private Optional<RefreshToken> buscarRefreshVigenteDePersona(String refreshTokenCrudo, Integer personaId) {
        if (refreshTokenCrudo == null || refreshTokenCrudo.isBlank()) {
            return Optional.empty();
        }
        OffsetDateTime ahora = OffsetDateTime.now();
        return refreshTokenRepositorio.buscarPorHashParaActualizar(tokenServicio.hashearRefreshToken(refreshTokenCrudo))
                .filter(token -> !Boolean.TRUE.equals(token.getRevocado()))
                .filter(token -> token.getFechaHoraExpira().isAfter(ahora))
                .filter(token -> token.getUsuario().getPersonaId().equals(personaId));
    }

    private ResultadoAutenticacion emitirSesion(PersUsua usuario, Sucursal sucursalActiva, List<Sucursal> sucursalesAccesibles,
            String ipOrigen, String agenteUsuario, RefreshToken tokenPadre) {
        boolean claveCaducada = esClaveCaducada(usuario);
        // Sin sucursal elegida el token no lleva permisos: nada puede registrarse en una sucursal no confirmada.
        boolean requiereSeleccionSucursal = sucursalActiva == null;
        Set<String> permisos = claveCaducada || requiereSeleccionSucursal
                ? Set.of()
                : rolPermRepositorio.resolverPermisosDePersona(usuario.getPersonaId());
        Integer sucursalId = sucursalActiva == null ? null : sucursalActiva.getSucursalId();

        String accessToken = tokenServicio.emitirAccessToken(usuario, permisos, sucursalId, claveCaducada);
        String refreshTokenCrudo = tokenServicio.generarRefreshTokenCrudo();

        OffsetDateTime ahora = OffsetDateTime.now();
        RefreshToken refreshToken = new RefreshToken();
        refreshToken.setUsuario(usuario);
        refreshToken.setSucursal(sucursalActiva);
        refreshToken.setTokenPadre(tokenPadre);
        refreshToken.setTokenHash(tokenServicio.hashearRefreshToken(refreshTokenCrudo));
        refreshToken.setFechaHoraEmision(ahora);
        refreshToken.setFechaHoraExpira(ahora.plusMinutes(tokenServicio.inactividadRefreshTokenMinutos()));
        refreshToken.setRevocado(Boolean.FALSE);
        refreshToken.setIpOrigen(ipOrigen);
        refreshToken.setAgenteUsuario(agenteUsuario);
        refreshTokenRepositorio.crear(refreshToken);

        List<ComboDTO> sucursales = sucursalesAccesibles.stream()
                .map(sucursal -> new ComboDTO(sucursal.getSucursalId(), sucursal.getDescri()))
                .toList();

        LoginRespuestaDTO respuesta = new LoginRespuestaDTO(
                accessToken,
                tokenServicio.duracionAccessTokenMinutos() * 60,
                sucursalId,
                sucursales,
                usuarioMapeador.aUsuarioDTO(usuario),
                permisos.stream().sorted().toList(),
                claveCaducada,
                tokenServicio.inactividadSesionSegundos(),
                requiereSeleccionSucursal);

        return new ResultadoAutenticacion(respuesta, refreshTokenCrudo);
    }

    private boolean esClaveCaducada(PersUsua usuario) {
        if (!Boolean.TRUE.equals(usuario.getCaducaClav())) {
            return false;
        }
        return usuario.getCaducaFechHora() == null || !usuario.getCaducaFechHora().isAfter(OffsetDateTime.now());
    }

    private void revocar(RefreshToken token, String motivo) {
        token.setRevocado(Boolean.TRUE);
        token.setFechaHoraRevocado(OffsetDateTime.now());
        token.setMotivoRevocacion(motivo);
    }

    private void revocarTodosVigentes(Integer personaId, String motivo) {
        refreshTokenRepositorio.buscarVigentesDePersona(personaId).forEach(token -> revocar(token, motivo));
    }

    /** Nunca registra la clave; el usuario se sanea para evitar inyeccion de lineas en el log. */
    /**
     * Rechaza el intento sin verificar la clave mientras la cuenta este
     * bloqueada: los intentos durante el bloqueo no cuentan ni lo extienden.
     */
    private void validarSinBloqueo(PersUsua usuario, OffsetDateTime ahora, String ipOrigen) {
        Optional<OffsetDateTime> bloqueadoHasta = bloqueoLoginRepositorio.buscarPorPersona(usuario.getPersonaId())
                .filter(bloqueo -> bloqueo.estaBloqueado(ahora))
                .map(BloqueoLogin::getBloqueadoHasta);
        if (bloqueadoHasta.isPresent()) {
            LOGGER.log(Level.WARNING, "Inicio de sesión rechazado por cuenta bloqueada: usuario={0}, ip={1}",
                    new Object[] { usuario.getUsuari(), ipOrigen });
            throw new ExcepcionDemasiadosIntentos(mensajeBloqueo(bloqueadoHasta.get(), ahora));
        }
    }

    /** Suma un fallo; si alcanza el limite, la cuenta queda bloqueada y se informa con 429. */
    private void registrarIntentoFallido(PersUsua usuario, OffsetDateTime ahora, String ipOrigen) {
        Duration bloqueo = Duration.ofMinutes(bloqueoLoginMinutos);
        Optional<OffsetDateTime> bloqueadoHasta = bloqueoLoginRepositorio.registrarFallo(usuario.getPersonaId(), ahora,
                maxIntentosLogin, ahora.minus(bloqueo), ahora.plus(bloqueo));
        if (bloqueadoHasta.isPresent()) {
            LOGGER.log(Level.WARNING, "Cuenta bloqueada por {0} intentos fallidos: usuario={1}, ip={2}",
                    new Object[] { maxIntentosLogin, usuario.getUsuari(), ipOrigen });
            throw new ExcepcionDemasiadosIntentos(mensajeBloqueo(bloqueadoHasta.get(), ahora));
        }
    }

    static String mensajeBloqueo(OffsetDateTime bloqueadoHasta, OffsetDateTime ahora) {
        long segundos = Math.max(1, Duration.between(ahora, bloqueadoHasta).getSeconds());
        long minutos = (segundos + 59) / 60;
        return "Cuenta bloqueada temporalmente por intentos fallidos. Intente nuevamente en "
                + minutos + (minutos == 1 ? " minuto" : " minutos");
    }

    private void registrarLoginFallido(String usuario, String ipOrigen) {
        LOGGER.log(Level.WARNING, "Inicio de sesión fallido: usuario={0}, ip={1}",
                new Object[] { sanearParaLog(usuario), ipOrigen });
    }

    private String sanearParaLog(String valor) {
        return valor == null ? null : valor.replaceAll("[\\r\\n\\t]", "_");
    }

    /**
     * Sucursal con la que arranca una sesion sin eleccion previa: si el
     * usuario tiene una sola, esa; si tiene varias, {@code null} (seleccion
     * pendiente). Nunca se elige una por defecto entre varias, para que el
     * usuario no registre datos en una sucursal que no confirmo.
     */
    private Sucursal resolverSucursalInicial(List<Sucursal> sucursalesAccesibles) {
        validarSucursalesAccesibles(sucursalesAccesibles);
        return sucursalesAccesibles.size() == 1 ? sucursalesAccesibles.get(0) : null;
    }

    private Sucursal resolverSucursalSolicitada(Integer sucursalIdSolicitada, List<Sucursal> sucursalesAccesibles) {
        validarSucursalesAccesibles(sucursalesAccesibles);
        return sucursalesAccesibles.stream()
                .filter(sucursal -> sucursal.getSucursalId().equals(sucursalIdSolicitada))
                .findFirst()
                .orElseThrow(() -> new ExcepcionValidacion("No tiene acceso a la sucursal solicitada",
                        List.of(new ErrorCampo("sucursalId", "No tiene acceso a la sucursal solicitada"))));
    }

    private void validarSucursalesAccesibles(List<Sucursal> sucursalesAccesibles) {
        if (sucursalesAccesibles.isEmpty()) {
            throw new ExcepcionValidacion("El usuario no tiene acceso a ninguna sucursal habilitada",
                    List.of(new ErrorCampo("sucursalId", "El usuario no tiene acceso a ninguna sucursal habilitada")));
        }
    }

    /**
     * Mantiene la sucursal activa previa si sigue siendo accesible. Si no la
     * hay (seleccion aun pendiente) o se perdio el acceso a ella, aplica
     * {@link #resolverSucursalInicial}: con varias sucursales la sesion
     * vuelve a quedar pendiente de seleccion en lugar de pasar en silencio a
     * otra sucursal.
     */
    private Sucursal mantenerOReasignarSucursal(Sucursal sucursalPrevia, List<Sucursal> sucursalesAccesibles) {
        if (sucursalPrevia != null) {
            Integer idPrevio = sucursalPrevia.getSucursalId();
            var mantenida = sucursalesAccesibles.stream()
                    .filter(sucursal -> idPrevio.equals(sucursal.getSucursalId()))
                    .findFirst();
            if (mantenida.isPresent()) {
                return mantenida.get();
            }
        }
        return resolverSucursalInicial(sucursalesAccesibles);
    }
}
