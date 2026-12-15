package com.saolan.soem.configuracion.controlador;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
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

import com.saolan.soem.compartido.dto.ComboDTO;
import com.saolan.soem.compartido.dto.RespuestaApi;
import com.saolan.soem.compartido.prueba.RespuestaPrueba;
import com.saolan.soem.compartido.prueba.SesionPrueba;
import com.saolan.soem.configuracion.dto.CatalogosDocumentoDTO;
import com.saolan.soem.configuracion.dto.DocuCajaDTO;
import com.saolan.soem.configuracion.dto.DocuEgreDTO;
import com.saolan.soem.configuracion.dto.DocuMoviDTO;
import com.saolan.soem.configuracion.dto.DocumentoDTO;
import com.saolan.soem.configuracion.modelo.ModuloDocumento;
import com.saolan.soem.configuracion.modelo.Documento;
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
 * Test de integracion end-to-end de {@code DocumentoControlador}: login real
 * y llamadas HTTP a {@code /api/v1/documentos}. Las descripciones llevan un
 * prefijo propio ({@code Prueba-xxxxxxxx}).
 * <p>
 * <b>Precondicion</b>: V18 aplicada, usuario semilla con los permisos
 * {@code configuracion-crud:buscar/crear/modificar/eliminar} y los DIMM de la
 * semilla (5000 = Tabla4 '01'; '18' en Tabla4; '1' en DocuElecT1 y
 * DocuElecT2).
 */
@ExtendWith(ArquillianExtension.class)
class DocumentoControladorIT {

    private static final String USUARIO_PRUEBA = System.getProperty("test.sucursales.usuario", "admin.test");
    private static final String CLAVE_PRUEBA = System.getProperty("test.sucursales.clave", "Prueba$2026");

    @Deployment
    public static Archive<?> crearDespliegue() {
        File archivo = new File("./target/soem.war");
        if (!archivo.exists()) {
            throw new RuntimeException("File " + archivo.getAbsolutePath() + " does not exist.");
        }
        WebArchive war = ShrinkWrap.create(ZipImporter.class, "soem.war").importFrom(archivo).as(WebArchive.class);
        war.addPackage(DocumentoControladorIT.class.getPackage());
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
    private final String prefijo = "Prueba-" + UUID.randomUUID().toString().substring(0, 8);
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
                    Documento documento = entityManager.find(Documento.class, idsCreados.get(i));
                    if (documento != null) {
                        entityManager.remove(documento);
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
    void sinToken_deberiaRetornar401() {
        assertEquals(401, target("api/v1/documentos/catalogos").request(MediaType.APPLICATION_JSON).get().getStatus());
    }

    @Test
    void catalogos_deberiaIncluirLosModulosYLosCodigosDelSri() {
        Response respuesta = get("api/v1/documentos/catalogos");
        assertEquals(200, respuesta.getStatus());
        CatalogosDocumentoDTO catalogos = RespuestaPrueba.leer(respuesta, new GenericType<CatalogosDocumentoDTO>() { })
                .datos();
        assertTrue(catalogos.modulos().stream().anyMatch(c -> c.valor().equals(ModuloDocumento.EGRESO_VENTAS)
                && "EGRESO VENTAS".equals(c.etiqueta())));
        assertTrue(catalogos.tiposComprobante().stream().anyMatch(c -> c.valor().equals(5000)));
        assertTrue(catalogos.codigosComprobante().stream().anyMatch(c -> c.valor().equals("18")));
        assertTrue(catalogos.ambientes().stream().anyMatch(c -> c.valor().equals("1")));
        assertTrue(catalogos.tiposEmision().stream().anyMatch(c -> c.valor().equals("1")));
        assertEquals(7, catalogos.documentosElectronicos().size());
    }

    @Test
    void crear_modificar_eliminar_yActivar_unEgreso_deberiaCompletarElCiclo() {
        Response respuestaCrear = crear(egreso("factura", "Factura"));
        assertEquals(201, respuestaCrear.getStatus());
        DocumentoDTO creado = RespuestaPrueba.leer(respuestaCrear, new GenericType<DocumentoDTO>() { }).datos();
        idsCreados.add(creado.documentoId());
        assertEquals(ModuloDocumento.EGRESO_VENTAS, creado.moduloId());
        assertEquals("EGRESO VENTAS", creado.moduloDescri());
        assertEquals(5000, creado.docuEgre().dimmId());
        assertNull(creado.docuCaja());
        assertTrue(creado.estado());

        Response respuestaModificar = modificar(creado.documentoId(), egreso("factura electronica", "GuiaRemision"));
        assertEquals(200, respuestaModificar.getStatus());
        DocumentoDTO modificado = RespuestaPrueba.leer(respuestaModificar, new GenericType<DocumentoDTO>() { })
                .datos();
        assertEquals(prefijo + " factura electronica", modificado.descri());
        assertEquals("GuiaRemision", modificado.docuEgre().documeElec());

        assertEquals(200, eliminar(creado.documentoId()).getStatus());
        DocumentoDTO eliminado = leer(creado.documentoId());
        assertFalse(eliminado.estado());
        assertEquals("EGRESO VENTAS", eliminado.moduloDescri());

        Response respuestaActivar = activar(creado.documentoId());
        assertEquals(200, respuestaActivar.getStatus());
        assertTrue(RespuestaPrueba.leer(respuestaActivar, new GenericType<DocumentoDTO>() { }).datos().estado());
    }

    @Test
    void buscar_yCombo_deberianFiltrarPorModulo() {
        DocumentoDTO movimiento = new DocumentoDTO(null, null, prefijo + " anticipo", 1, false, "formatoCobro",
                (short) 1, false, (short) 1, null, ModuloDocumento.CUENTAS_POR_COBRAR, null, null, null, null,
                new DocuMoviDTO("ANTICIPO"), null);
        Response respuestaCrear = crear(movimiento);
        assertEquals(201, respuestaCrear.getStatus());
        Integer id = RespuestaPrueba.leer(respuestaCrear, new GenericType<DocumentoDTO>() { }).datos().documentoId();
        idsCreados.add(id);

        Response respuestaBuscar = target("api/v1/documentos")
                .queryParam("descri", prefijo)
                .queryParam("moduloId", ModuloDocumento.CUENTAS_POR_COBRAR)
                .request(MediaType.APPLICATION_JSON)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                .get();
        assertEquals(200, respuestaBuscar.getStatus());
        RespuestaApi<List<DocumentoDTO>> cuerpo = RespuestaPrueba.leer(respuestaBuscar,
                new GenericType<List<DocumentoDTO>>() { });
        assertNotNull(cuerpo.paginacion());
        assertEquals(1, cuerpo.datos().size());
        assertEquals("ANTICIPO", cuerpo.datos().get(0).docuMoviEgre().tipo());
        assertEquals("CUENTAS POR COBRAR", cuerpo.datos().get(0).moduloDescri());

        List<ComboDTO> comboEgreso = RespuestaPrueba.leer(get("api/v1/documentos/combo?moduloId=" + ModuloDocumento.EGRESO_VENTAS),
                new GenericType<List<ComboDTO>>() { }).datos();
        assertTrue(comboEgreso.stream().noneMatch(c -> c.valor().equals(id)));
    }

    @Test
    void crear_conBloqueDeOtroModulo_moduloAjeno_oValoresFueraDeLista_deberiaRetornar400() {
        DocumentoDTO bloqueAjeno = new DocumentoDTO(null, null, prefijo + " caja", 1, false, "cajaMoviFormato1",
                (short) 1, false, (short) 1, null, ModuloDocumento.CONTABILIDAD, null, new DocuCajaDTO(true), null,
                null, null, null);
        // 6050 es un parametro existente (Parametro-FPModulo), pero no un modulo de documento.
        DocumentoDTO moduloAjeno = new DocumentoDTO(null, null, prefijo + " ajeno", 1, false, "formatoPrueba",
                (short) 1, false, (short) 1, null, 6050, null, null, null, null, null, null);

        assertEquals(400, crear(bloqueAjeno).getStatus());
        assertEquals(400, crear(moduloAjeno).getStatus());
        assertEquals(400, crear(egreso("retencion", "Retencion")).getStatus());
    }

    @Test
    void crear_conDescripcionRepetida_deberiaRetornar409_yCambiarElModulo400() {
        Response respuestaCrear = crear(egreso("unico", "Ninguno"));
        assertEquals(201, respuestaCrear.getStatus());
        Integer id = RespuestaPrueba.leer(respuestaCrear, new GenericType<DocumentoDTO>() { }).datos().documentoId();
        idsCreados.add(id);

        assertEquals(409, crear(egreso("UNICO", "Ninguno")).getStatus());

        DocumentoDTO comoTransaccion = new DocumentoDTO(null, null, prefijo + " unico", 1, false, "rideFactura",
                (short) 1, false, (short) 1, null, ModuloDocumento.CONTABILIDAD, null, null, null, null, null, null);
        assertEquals(400, modificar(id, comoTransaccion).getStatus());
    }

    @Test
    void activar_conIdInexistente_deberiaRetornar404() {
        assertEquals(404, activar(Integer.MAX_VALUE).getStatus());
    }

    // ---------- helpers ----------

    private DocumentoDTO egreso(String sufijo, String documeElec) {
        return new DocumentoDTO(null, null, prefijo + " " + sufijo, 1, false, "rideFactura", (short) 1, false,
                (short) -1, null, ModuloDocumento.EGRESO_VENTAS, null, null,
                new DocuEgreDTO(5000, "18", (short) 100, true, true, true, true, documeElec, "1", "1", "rideFactura",
                        null, false),
                null, null, null);
    }

    private WebTarget target(String path) {
        try {
            return cliente.target(baseUrl.toURI()).path(path);
        } catch (URISyntaxException excepcion) {
            throw new IllegalStateException("URL de despliegue inválida: " + baseUrl, excepcion);
        }
    }

    private Response get(String pathConQuery) {
        String[] partes = pathConQuery.split("\\?", 2);
        WebTarget destino = target(partes[0]);
        if (partes.length == 2) {
            String[] parametro = partes[1].split("=", 2);
            destino = destino.queryParam(parametro[0], parametro[1]);
        }
        return destino.request(MediaType.APPLICATION_JSON)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                .get();
    }

    private Response crear(DocumentoDTO documentoDTO) {
        return target("api/v1/documentos")
                .request(MediaType.APPLICATION_JSON)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                .post(Entity.entity(documentoDTO, MediaType.APPLICATION_JSON));
    }

    private Response modificar(Integer documentoId, DocumentoDTO documentoDTO) {
        return target("api/v1/documentos/" + documentoId)
                .request(MediaType.APPLICATION_JSON)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                .put(Entity.entity(documentoDTO, MediaType.APPLICATION_JSON));
    }

    private Response eliminar(Integer documentoId) {
        return target("api/v1/documentos/" + documentoId)
                .request(MediaType.APPLICATION_JSON)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                .delete();
    }

    private Response activar(Integer documentoId) {
        return target("api/v1/documentos/" + documentoId + "/activar")
                .request(MediaType.APPLICATION_JSON)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                .put(Entity.json(""));
    }

    private DocumentoDTO leer(Integer documentoId) {
        Response respuesta = get("api/v1/documentos/" + documentoId);
        assertEquals(200, respuesta.getStatus());
        return RespuestaPrueba.leer(respuesta, new GenericType<DocumentoDTO>() { }).datos();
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
