package com.saolan.soem.caja.controlador;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.io.File;
import java.net.URISyntaxException;
import java.net.URL;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.jboss.arquillian.container.test.api.Deployment;
import org.jboss.arquillian.junit5.ArquillianExtension;
import org.jboss.arquillian.test.api.ArquillianResource;
import org.jboss.shrinkwrap.api.Archive;
import org.jboss.shrinkwrap.api.ShrinkWrap;
import org.jboss.shrinkwrap.api.importer.ZipImporter;
import org.jboss.shrinkwrap.api.spec.WebArchive;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import com.saolan.soem.caja.dto.PerifericoDTO;
import com.saolan.soem.caja.modelo.ControlFlujo;
import com.saolan.soem.caja.modelo.Paridad;
import com.saolan.soem.caja.modelo.Periferico;
import com.saolan.soem.caja.modelo.TipoPeriferico;
import com.saolan.soem.compartido.dto.ComboDTO;
import com.saolan.soem.compartido.dto.RespuestaApi;
import com.saolan.soem.compartido.prueba.RespuestaPrueba;
import com.saolan.soem.compartido.prueba.SesionPrueba;
import com.saolan.soem.seguridad.dto.LoginRequestDTO;

import jakarta.annotation.Resource;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.transaction.UserTransaction;
import jakarta.ws.rs.client.Client;
import jakarta.ws.rs.client.ClientBuilder;
import jakarta.ws.rs.client.Entity;
import jakarta.ws.rs.client.Invocation;
import jakarta.ws.rs.client.WebTarget;
import jakarta.ws.rs.core.GenericType;
import jakarta.ws.rs.core.HttpHeaders;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;

/**
 * Test de integracion end-to-end de {@code PerifericoControlador}: login real
 * (usuario semilla con permisos {@code caja-crud:*}) y CRUD via HTTP.
 * Requiere la migracion V19 aplicada en la base.
 */
@ExtendWith(ArquillianExtension.class)
class PerifericoControladorIT {

    private static final String USUARIO_PRUEBA = System.getProperty("test.sucursales.usuario", "admin.test");
    private static final String CLAVE_PRUEBA = System.getProperty("test.sucursales.clave", "Prueba$2026");

    @Deployment
    public static Archive<?> crearDespliegue() {
        File archivo = new File("./target/soem.war");
        if (!archivo.exists()) {
            throw new RuntimeException("File " + archivo.getAbsolutePath() + " does not exist.");
        }
        WebArchive war = ShrinkWrap.create(ZipImporter.class, "soem.war").importFrom(archivo).as(WebArchive.class);
        war.addPackage(PerifericoControladorIT.class.getPackage());
        war.addClass(SesionPrueba.class);
        war.addClass(RespuestaPrueba.class);
        return war;
    }

    @ArquillianResource
    private URL baseUrl;

    @PersistenceContext(unitName = "soemPU")
    private EntityManager entityManager;

    @Resource
    private UserTransaction userTransaction;

    private final List<Integer> idsCreados = new ArrayList<>();
    private Client cliente;
    private String accessToken;

    @BeforeEach
    void iniciarSesion() {
        cliente = ClientBuilder.newClient();
        Response respuestaLogin = target("api/v1/auth/login")
                .request(MediaType.APPLICATION_JSON)
                .post(Entity.entity(new LoginRequestDTO(USUARIO_PRUEBA, CLAVE_PRUEBA), MediaType.APPLICATION_JSON));
        assumeTrue(respuestaLogin.getStatus() == 200,
                "Requiere el usuario de prueba '" + USUARIO_PRUEBA + "' con permisos de caja-crud ya cargado en la base");
        accessToken = SesionPrueba.accessTokenConSucursal(respuestaLogin, this::target);
    }

    @AfterEach
    void limpiar() {
        try {
            ejecutarEnTransaccion(() -> {
                for (Integer id : idsCreados) {
                    Periferico periferico = entityManager.find(Periferico.class, id);
                    if (periferico != null) {
                        entityManager.remove(periferico);
                    }
                }
            });
        } finally {
            if (cliente != null) {
                cliente.close();
            }
        }
    }

    @Test
    void buscar_conToken_deberiaRetornarPaginado() {
        Response respuesta = peticion("api/v1/perifericos").get();

        assertEquals(200, respuesta.getStatus());
    }

    @Test
    void buscar_sinToken_deberiaRetornar401() {
        Response respuesta = target("api/v1/perifericos").request(MediaType.APPLICATION_JSON).get();

        assertEquals(401, respuesta.getStatus());
    }

    @Test
    void crear_impresora_deberiaRetornar201_activaYSinCamposQueNoAplican() {
        PerifericoDTO dto = new PerifericoDTO(null, descriAleatoria(), TipoPeriferico.IMPRESORA, "EPSON-TM20", "COM1",
                null, 9600, null, null, null, null, null, null, null, false);

        Response respuesta = crear(dto);

        assertEquals(201, respuesta.getStatus());
        PerifericoDTO creado = registrarParaLimpieza(respuesta);
        assertTrue(creado.estado());
        assertEquals("EPSON-TM20", creado.destino());
        assertNull(creado.puerto());
        assertNull(creado.veloci());
    }

    @Test
    void crear_displaySerie_sinDatosSerie_deberiaRetornar400() {
        PerifericoDTO dto = new PerifericoDTO(null, descriAleatoria(), TipoPeriferico.DISPLAY_SERIE, null, null, null,
                null, null, null, null, null, null, null, null, null);

        assertEquals(400, crear(dto).getStatus());
    }

    @Test
    void crear_conRangoInvalido_deberiaRetornar400() {
        PerifericoDTO dto = new PerifericoDTO(null, descriAleatoria(), TipoPeriferico.DISPLAY_SERIE, null, "COM1",
                null, 9600, (short) 9, Paridad.NINGUNA, (short) 1, ControlFlujo.NINGUNO, null, null, null, null);

        assertEquals(400, crear(dto).getStatus());
    }

    @Test
    void crear_conTipoDesconocido_deberiaRetornar400() {
        String cuerpo = "{\"descri\":\"" + descriAleatoria() + "\",\"tipo\":\"ESCANER\"}";
        Response respuesta = peticion("api/v1/perifericos").post(Entity.entity(cuerpo, MediaType.APPLICATION_JSON));

        assertEquals(400, respuesta.getStatus());
    }

    @Test
    void crear_conDescripcionDuplicada_deberiaRetornar409() {
        PerifericoDTO dto = monitor(descriAleatoria());
        registrarParaLimpieza(crear(dto));

        assertEquals(409, crear(monitor(dto.descri().toUpperCase())).getStatus());
    }

    @Test
    void modificar_deberiaCambiarDeTipoYVaciarLosCamposAnteriores() {
        PerifericoDTO creado = registrarParaLimpieza(crear(new PerifericoDTO(null, descriAleatoria(),
                TipoPeriferico.IMPRESORA, "EPSON-TM20", null, null, null, null, null, null, null, null, null, null,
                null)));

        PerifericoDTO balanza = new PerifericoDTO(creado.perifericoId(), creado.descri(), TipoPeriferico.BALANZA,
                "EPSON-TM20", null, null, null, null, null, null, null, (short) 5, (short) 6, 1000, null);
        Response respuesta = peticion("api/v1/perifericos/" + creado.perifericoId())
                .put(Entity.entity(balanza, MediaType.APPLICATION_JSON));

        assertEquals(200, respuesta.getStatus());
        PerifericoDTO modificado = leer(respuesta);
        assertEquals(TipoPeriferico.BALANZA, modificado.tipo());
        assertNull(modificado.destino());
        assertEquals(1000, modificado.factorDivi());
    }

    @Test
    void modificar_deberiaRetornar404_cuandoNoExiste() {
        Response respuesta = peticion("api/v1/perifericos/999999999")
                .put(Entity.entity(monitor(descriAleatoria()), MediaType.APPLICATION_JSON));

        assertEquals(404, respuesta.getStatus());
    }

    @Test
    void eliminarYActivar_deberianCambiarElEstadoYElCombo() {
        PerifericoDTO creado = registrarParaLimpieza(crear(monitor(descriAleatoria())));
        String ruta = "api/v1/perifericos/" + creado.perifericoId();

        assertEquals(200, peticion(ruta).delete().getStatus());
        assertFalse(leer(peticion(ruta).get()).estado());
        assertFalse(comboContiene(creado.perifericoId()));

        Response activar = peticion(ruta + "/activar").put(Entity.entity("", MediaType.APPLICATION_JSON));
        assertEquals(200, activar.getStatus());
        assertTrue(leer(activar).estado());
        assertTrue(comboContiene(creado.perifericoId()));
    }

    // ---------- helpers ----------

    private boolean comboContiene(Integer perifericoId) {
        RespuestaApi<List<ComboDTO>> combo = RespuestaPrueba.leer(peticion("api/v1/perifericos/combo").get(),
                new GenericType<List<ComboDTO>>() { });
        return combo.datos().stream().anyMatch(item -> item.valor().equals(perifericoId));
    }

    private Response crear(PerifericoDTO dto) {
        return peticion("api/v1/perifericos").post(Entity.entity(dto, MediaType.APPLICATION_JSON));
    }

    private PerifericoDTO registrarParaLimpieza(Response respuestaCrear) {
        assertEquals(201, respuestaCrear.getStatus());
        PerifericoDTO creado = leer(respuestaCrear);
        idsCreados.add(creado.perifericoId());
        return creado;
    }

    private PerifericoDTO leer(Response respuesta) {
        return RespuestaPrueba.leer(respuesta, new GenericType<PerifericoDTO>() { }).datos();
    }

    private PerifericoDTO monitor(String descri) {
        return new PerifericoDTO(null, descri, TipoPeriferico.DISPLAY_MONITOR, null, null, null, null, null, null,
                null, null, null, null, null, null);
    }

    private String descriAleatoria() {
        return "Periférico de prueba " + UUID.randomUUID().toString().substring(0, 8);
    }

    private Invocation.Builder peticion(String path) {
        return target(path)
                .request(MediaType.APPLICATION_JSON)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken);
    }

    private WebTarget target(String path) {
        try {
            return cliente.target(baseUrl.toURI()).path(path);
        } catch (URISyntaxException excepcion) {
            throw new IllegalStateException("URL de despliegue inválida: " + baseUrl, excepcion);
        }
    }

    private void ejecutarEnTransaccion(Runnable accion) {
        try {
            userTransaction.begin();
            accion.run();
            userTransaction.commit();
        } catch (Exception excepcion) {
            try {
                userTransaction.rollback();
            } catch (Exception excepcionRollback) {
                excepcion.addSuppressed(excepcionRollback);
            }
            throw new IllegalStateException("Error limpiando datos de prueba", excepcion);
        }
    }
}
