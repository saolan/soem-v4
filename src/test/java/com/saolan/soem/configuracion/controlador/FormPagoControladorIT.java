package com.saolan.soem.configuracion.controlador;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.io.File;
import java.net.URISyntaxException;
import java.net.URL;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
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

import com.saolan.soem.compartido.dto.ComboDTO;
import com.saolan.soem.compartido.dto.RespuestaApi;
import com.saolan.soem.compartido.prueba.RespuestaPrueba;
import com.saolan.soem.compartido.prueba.SesionPrueba;
import com.saolan.soem.configuracion.dto.FormPagoDTO;
import com.saolan.soem.configuracion.modelo.FormPago;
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
 * Test de integracion end-to-end de {@code FormPagoControlador} y del combo
 * {@code /dimms/combo}: login real y llamadas HTTP.
 * <p>
 * <b>Precondicion</b>: usuario semilla con los permisos
 * {@code configuracion-crud:buscar/crear/modificar/eliminar} y al menos un
 * DIMM activo de {@code Tabla13} y uno de otra tabla.
 */
@ExtendWith(ArquillianExtension.class)
class FormPagoControladorIT {

    private static final String USUARIO_PRUEBA = System.getProperty("test.sucursales.usuario", "admin.test");
    private static final String CLAVE_PRUEBA = System.getProperty("test.sucursales.clave", "Prueba$2026");

    @Deployment
    public static Archive<?> crearDespliegue() {
        File archivo = new File("./target/soem.war");
        if (!archivo.exists()) {
            throw new RuntimeException("File " + archivo.getAbsolutePath() + " does not exist.");
        }
        WebArchive war = ShrinkWrap.create(ZipImporter.class, "soem.war").importFrom(archivo).as(WebArchive.class);
        war.addPackage(FormPagoControladorIT.class.getPackage());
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
    private Integer dimmFormaPagoSriId;

    @BeforeEach
    void iniciarSesion() {
        Object id = entityManager.createNativeQuery(
                        "SELECT min(dimm_id) FROM dimm WHERE tabla_refe = 'Tabla13' AND estado = true")
                .getSingleResult();
        assumeTrue(id != null, "Requiere al menos un DIMM activo de Tabla13 en la base");
        dimmFormaPagoSriId = ((Number) id).intValue();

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
                for (Integer id : idsCreados) {
                    entityManager.createNativeQuery("DELETE FROM rol_form_pago WHERE form_pago_id = ?1")
                            .setParameter(1, id).executeUpdate();
                    FormPago formPago = entityManager.find(FormPago.class, id);
                    if (formPago != null) {
                        entityManager.remove(formPago);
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
    void combo_conToken_deberiaRetornar200() {
        assertEquals(200, get("api/v1/formas-pago/combo").getStatus());
    }

    @Test
    void combo_sinToken_deberiaRetornar401() {
        assertEquals(401, target("api/v1/formas-pago/combo").request(MediaType.APPLICATION_JSON).get().getStatus());
    }

    @Test
    void buscar_conToken_deberiaRetornarListadoPaginado() {
        Response respuesta = target("api/v1/formas-pago")
                .queryParam("pagina", 1)
                .queryParam("tamanio", 5)
                .queryParam("modulo", "Compras")
                .request(MediaType.APPLICATION_JSON)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                .get();

        assertEquals(200, respuesta.getStatus());
        RespuestaApi<List<FormPagoDTO>> cuerpo = RespuestaPrueba.leer(respuesta, new GenericType<List<FormPagoDTO>>() { });
        assertTrue(cuerpo.exito());
        assertNotNull(cuerpo.paginacion());
    }

    @Test
    void crear_modificar_eliminar_yActivar_deberiaCompletarElCiclo() {
        Response respuestaCrear = crear(dto(descriAleatoria(), "Compras", false));
        assertEquals(201, respuestaCrear.getStatus());
        Integer id = registrarParaLimpieza(respuestaCrear);
        assertTrue(leer(id).estado());

        String descriNueva = descriAleatoria();
        Response respuestaModificar = target("api/v1/formas-pago/" + id)
                .request(MediaType.APPLICATION_JSON)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                .put(Entity.entity(dto(descriNueva, "Compras", false), MediaType.APPLICATION_JSON));
        assertEquals(200, respuestaModificar.getStatus());
        FormPagoDTO modificada = RespuestaPrueba.leer(respuestaModificar, new GenericType<FormPagoDTO>() { }).datos();
        assertEquals(descriNueva, modificada.descri());
        assertEquals(dimmFormaPagoSriId, modificada.dimmId());
        assertTrue(modificada.estado());

        Response respuestaEliminar = target("api/v1/formas-pago/" + id)
                .request(MediaType.APPLICATION_JSON)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                .delete();
        assertEquals(200, respuestaEliminar.getStatus());
        assertFalse(leer(id).estado());

        Response respuestaActivar = activar(id);
        assertEquals(200, respuestaActivar.getStatus());
        assertTrue(RespuestaPrueba.leer(respuestaActivar, new GenericType<FormPagoDTO>() { }).datos().estado());
    }

    @Test
    void crear_conParModuloDescriDuplicado_deberiaRetornar409_yPermitirLaMismaDescriEnOtroModulo() {
        String descri = descriAleatoria();
        Response respuestaPrimera = crear(dto(descri, "Compras", null));
        assertEquals(201, respuestaPrimera.getStatus());
        registrarParaLimpieza(respuestaPrimera);

        assertEquals(409, crear(dto(descri.toUpperCase(Locale.ROOT), "compras", null)).getStatus());

        Response respuestaOtroModulo = crear(dto(descri, "Cajas-Ventas", null));
        assertEquals(201, respuestaOtroModulo.getStatus());
        registrarParaLimpieza(respuestaOtroModulo);
    }

    @Test
    void crear_conDimmDeOtraTabla_deberiaRetornar400() {
        Object id = entityManager.createNativeQuery(
                        "SELECT min(dimm_id) FROM dimm WHERE tabla_refe <> 'Tabla13'")
                .getSingleResult();
        assumeTrue(id != null, "Requiere un DIMM de otra tabla de referencia");

        FormPagoDTO dto = new FormPagoDTO(null, ((Number) id).intValue(), descriAleatoria(), null,
                "FP", "PR-FP", "Compras", null);

        assertEquals(400, crear(dto).getStatus());
    }

    @Test
    void crear_sinCamposObligatorios_deberiaRetornar400() {
        assertEquals(400, crear(new FormPagoDTO(null, null, descriAleatoria(), null, null, null, "Compras", null)).getStatus());
    }

    @Test
    void activar_conIdInexistente_deberiaRetornar404() {
        assertEquals(404, activar(Integer.MAX_VALUE).getStatus());
    }

    @Test
    void comboSri_deberiaListarSoloLasFormasDePagoSriActivas() {
        Response respuesta = get("api/v1/formas-pago/combo-sri");
        assertEquals(200, respuesta.getStatus());
        List<ComboDTO> combo = RespuestaPrueba.leer(respuesta, new GenericType<List<ComboDTO>>() { }).datos();

        assertTrue(combo.stream().anyMatch(c -> c.valor().equals(dimmFormaPagoSriId)));
        @SuppressWarnings("unchecked")
        List<Number> idsTabla13 = entityManager.createNativeQuery(
                        "SELECT dimm_id FROM dimm WHERE tabla_refe = 'Tabla13' AND estado = true")
                .getResultList();
        assertEquals(idsTabla13.size(), combo.size());
    }

    @Test
    void comboDimm_deberiaListarLasFormasDePagoSri_yExigirLaTabla() {
        Response respuesta = target("api/v1/dimms/combo")
                .queryParam("tablaRefe", "Tabla13")
                .request(MediaType.APPLICATION_JSON)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                .get();
        assertEquals(200, respuesta.getStatus());
        List<ComboDTO> combo = RespuestaPrueba.leer(respuesta, new GenericType<List<ComboDTO>>() { }).datos();
        assertTrue(combo.stream().anyMatch(c -> c.valor().equals(dimmFormaPagoSriId)));

        assertEquals(400, get("api/v1/dimms/combo").getStatus());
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

    private Response crear(FormPagoDTO formPagoDTO) {
        return target("api/v1/formas-pago")
                .request(MediaType.APPLICATION_JSON)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                .post(Entity.entity(formPagoDTO, MediaType.APPLICATION_JSON));
    }

    private Response activar(Integer formPagoId) {
        return target("api/v1/formas-pago/" + formPagoId + "/activar")
                .request(MediaType.APPLICATION_JSON)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                .put(Entity.json(""));
    }

    private FormPagoDTO leer(Integer formPagoId) {
        Response respuesta = get("api/v1/formas-pago/" + formPagoId);
        assertEquals(200, respuesta.getStatus());
        return RespuestaPrueba.leer(respuesta, new GenericType<FormPagoDTO>() { }).datos();
    }

    private Integer registrarParaLimpieza(Response respuestaCrear) {
        Integer id = RespuestaPrueba.leer(respuestaCrear, new GenericType<FormPagoDTO>() { }).datos().formPagoId();
        idsCreados.add(id);
        return id;
    }

    private FormPagoDTO dto(String descri, String modulo, Boolean estado) {
        return new FormPagoDTO(null, dimmFormaPagoSriId, descri, null, "FP", "PR-FP", modulo, estado);
    }

    private String descriAleatoria() {
        return "Forma de pago de prueba " + UUID.randomUUID().toString().substring(0, 8);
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
