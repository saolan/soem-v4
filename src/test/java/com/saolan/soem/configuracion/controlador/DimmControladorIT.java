package com.saolan.soem.configuracion.controlador;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.io.File;
import java.math.BigDecimal;
import java.net.URISyntaxException;
import java.net.URL;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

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

import com.saolan.soem.compartido.dto.RespuestaApi;
import com.saolan.soem.compartido.prueba.RespuestaPrueba;
import com.saolan.soem.compartido.prueba.SesionPrueba;
import com.saolan.soem.configuracion.dto.DimmDTO;
import com.saolan.soem.configuracion.dto.TablaDimmDTO;
import com.saolan.soem.configuracion.modelo.Dimm;
import com.saolan.soem.seguridad.dto.LoginRequestDTO;

import jakarta.annotation.Resource;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.transaction.UserTransaction;
import jakarta.ws.rs.client.Client;
import jakarta.ws.rs.client.ClientBuilder;
import jakarta.ws.rs.client.Entity;
import jakarta.ws.rs.client.WebTarget;
import jakarta.ws.rs.core.GenericType;
import jakarta.ws.rs.core.HttpHeaders;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;

/**
 * Test de integracion end-to-end de {@code DimmControlador}: login real y
 * llamadas HTTP a {@code /api/v1/dimms}. Usa una tabla de referencia propia
 * e identificadores manuales altos y aleatorios.
 * <p>
 * <b>Precondicion</b>: usuario semilla con los permisos
 * {@code configuracion-crud:buscar/crear/modificar/eliminar}.
 */
@ExtendWith(ArquillianExtension.class)
class DimmControladorIT {

    private static final String USUARIO_PRUEBA = System.getProperty("test.sucursales.usuario", "admin.test");
    private static final String CLAVE_PRUEBA = System.getProperty("test.sucursales.clave", "Prueba$2026");

    @Deployment
    public static Archive<?> crearDespliegue() {
        File archivo = new File("./target/soem.war");
        if (!archivo.exists()) {
            throw new RuntimeException("File " + archivo.getAbsolutePath() + " does not exist.");
        }
        WebArchive war = ShrinkWrap.create(ZipImporter.class, "soem.war").importFrom(archivo).as(WebArchive.class);
        war.addPackage(DimmControladorIT.class.getPackage());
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
    private final String tablaRefe = "Prueba-" + UUID.randomUUID().toString().substring(0, 8);
    private Client cliente;
    private String accessToken;

    @BeforeEach
    void iniciarSesion() {
        cliente = ClientBuilder.newClient();
        Response respuestaLogin = target("api/v1/auth/login")
                .request(MediaType.APPLICATION_JSON)
                .post(Entity.entity(new LoginRequestDTO(USUARIO_PRUEBA, CLAVE_PRUEBA), MediaType.APPLICATION_JSON));
        assumeTrue(respuestaLogin.getStatus() == 200,
                "Requiere el usuario de prueba '" + USUARIO_PRUEBA + "' ya cargado en la base");
        accessToken = SesionPrueba.accessTokenConSucursal(respuestaLogin, this::target);
    }

    @AfterEach
    void cerrarClienteYLimpiar() {
        try {
            ejecutarEnTransaccion(() -> {
                for (int i = idsCreados.size() - 1; i >= 0; i--) {
                    Dimm dimm = entityManager.find(Dimm.class, idsCreados.get(i));
                    if (dimm != null) {
                        entityManager.remove(dimm);
                        entityManager.flush();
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
    void buscar_conToken_deberiaRetornarListadoPaginado() {
        Response respuesta = target("api/v1/dimms")
                .queryParam("tablaRefe", "Tabla13")
                .queryParam("pagina", 1)
                .queryParam("tamanio", 5)
                .request(MediaType.APPLICATION_JSON)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                .get();

        assertEquals(200, respuesta.getStatus());
        RespuestaApi<List<DimmDTO>> cuerpo = RespuestaPrueba.leer(respuesta, new GenericType<List<DimmDTO>>() { });
        assertTrue(cuerpo.exito());
        assertNotNull(cuerpo.paginacion());
        assertTrue(cuerpo.datos().stream().allMatch(d -> d.tablaRefe().equals("Tabla13")));
    }

    @Test
    void sinToken_deberiaRetornar401() {
        assertEquals(401, target("api/v1/dimms/tablas").request(MediaType.APPLICATION_JSON).get().getStatus());
    }

    @Test
    void crear_modificar_eliminar_yActivar_deberiaCompletarElCiclo() {
        Integer id = idAleatorio();
        Response respuestaCrear = crear(dto(id, "01", false));
        assertEquals(201, respuestaCrear.getStatus());
        idsCreados.add(id);
        DimmDTO creado = RespuestaPrueba.leer(respuestaCrear, new GenericType<DimmDTO>() { }).datos();
        assertEquals(id, creado.dimmId());
        assertTrue(creado.estado());

        DimmDTO cambios = new DimmDTO(id, null, "Tabla13", "Tabla de prueba", "01A", "Descripción nueva",
                new BigDecimal("8.25"), (short) -1, null, null, false);
        Response respuestaModificar = modificar(id, cambios);
        assertEquals(200, respuestaModificar.getStatus());
        DimmDTO modificado = RespuestaPrueba.leer(respuestaModificar, new GenericType<DimmDTO>() { }).datos();
        assertEquals(tablaRefe, modificado.tablaRefe());
        assertEquals("01A", modificado.codigo());
        assertEquals(0, new BigDecimal("8.25").compareTo(modificado.porcen()));
        assertTrue(modificado.estado());

        assertEquals(200, eliminar(id).getStatus());
        assertFalse(leer(id).estado());

        Response respuestaActivar = activar(id);
        assertEquals(200, respuestaActivar.getStatus());
        assertTrue(RespuestaPrueba.leer(respuestaActivar, new GenericType<DimmDTO>() { }).datos().estado());
    }

    @Test
    void crear_conIdExistente_oCodigoActivoRepetido_deberiaRetornar409() {
        Integer id = idAleatorio();
        assertEquals(201, crear(dto(id, "52", null)).getStatus());
        idsCreados.add(id);

        assertEquals(409, crear(dto(id, "99", null)).getStatus());
        assertEquals(409, crear(dto(idAleatorio(), "52", null)).getStatus());
    }

    @Test
    void activar_deberiaRetornar409_cuandoOtroActivoUsaElCodigo() {
        Integer primero = idAleatorio();
        assertEquals(201, crear(dto(primero, "52", null)).getStatus());
        idsCreados.add(primero);
        assertEquals(200, eliminar(primero).getStatus());

        Integer segundo = idAleatorio();
        assertEquals(201, crear(dto(segundo, "52", null)).getStatus());
        idsCreados.add(segundo);

        assertEquals(409, activar(primero).getStatus());
    }

    @Test
    void crear_conValoresInvalidos_deberiaRetornar400() {
        DimmDTO factorInvalido = new DimmDTO(idAleatorio(), null, tablaRefe, "Tabla de prueba", "X", "Registro",
                BigDecimal.ONE, (short) 2, null, null, null);
        DimmDTO superiorPropio = dto(idAleatorio(), "Y", null);
        superiorPropio = new DimmDTO(superiorPropio.dimmId(), superiorPropio.dimmId(), tablaRefe, "Tabla de prueba",
                "Y", "Registro", BigDecimal.ONE, (short) 1, null, null, null);

        assertEquals(400, crear(factorInvalido).getStatus());
        assertEquals(400, crear(superiorPropio).getStatus());
    }

    @Test
    void tablas_deberiaIncluirLasTablasDeReferencia() {
        Integer id = idAleatorio();
        assertEquals(201, crear(dto(id, "01", null)).getStatus());
        idsCreados.add(id);

        Response respuesta = get("api/v1/dimms/tablas");
        assertEquals(200, respuesta.getStatus());
        List<TablaDimmDTO> tablas = RespuestaPrueba.leer(respuesta, new GenericType<List<TablaDimmDTO>>() { }).datos();
        assertTrue(tablas.stream().anyMatch(t -> t.tablaRefe().equals(tablaRefe)));
    }

    @Test
    void activar_conIdInexistente_deberiaRetornar404() {
        assertEquals(404, activar(Integer.MAX_VALUE).getStatus());
    }

    // ---------- helpers ----------

    private WebTarget target(String path) {
        try {
            return cliente.target(baseUrl.toURI()).path(path);
        } catch (URISyntaxException excepcion) {
            throw new IllegalStateException("URL de despliegue inválida: " + baseUrl, excepcion);
        }
    }

    private Response get(String path) {
        return target(path)
                .request(MediaType.APPLICATION_JSON)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                .get();
    }

    private Response crear(DimmDTO dimmDTO) {
        return target("api/v1/dimms")
                .request(MediaType.APPLICATION_JSON)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                .post(Entity.entity(dimmDTO, MediaType.APPLICATION_JSON));
    }

    private Response modificar(Integer dimmId, DimmDTO dimmDTO) {
        return target("api/v1/dimms/" + dimmId)
                .request(MediaType.APPLICATION_JSON)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                .put(Entity.entity(dimmDTO, MediaType.APPLICATION_JSON));
    }

    private Response eliminar(Integer dimmId) {
        return target("api/v1/dimms/" + dimmId)
                .request(MediaType.APPLICATION_JSON)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                .delete();
    }

    private Response activar(Integer dimmId) {
        return target("api/v1/dimms/" + dimmId + "/activar")
                .request(MediaType.APPLICATION_JSON)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                .put(Entity.json(""));
    }

    private DimmDTO leer(Integer dimmId) {
        Response respuesta = get("api/v1/dimms/" + dimmId);
        assertEquals(200, respuesta.getStatus());
        return RespuestaPrueba.leer(respuesta, new GenericType<DimmDTO>() { }).datos();
    }

    private DimmDTO dto(Integer dimmId, String codigo, Boolean estado) {
        return new DimmDTO(dimmId, null, tablaRefe, "Tabla de prueba", codigo, "Registro de prueba " + codigo,
                new BigDecimal("12.5"), (short) 1, null, null, estado);
    }

    /** Identificador manual alto y aleatorio, lejos de los rangos reales. */
    private Integer idAleatorio() {
        return ThreadLocalRandom.current().nextInt(900_000_000, 2_000_000_000);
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
