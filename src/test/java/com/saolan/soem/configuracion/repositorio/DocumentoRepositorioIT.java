package com.saolan.soem.configuracion.repositorio;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

import org.jboss.arquillian.container.test.api.Deployment;
import org.jboss.arquillian.junit5.ArquillianExtension;
import org.jboss.shrinkwrap.api.Archive;
import org.jboss.shrinkwrap.api.ShrinkWrap;
import org.jboss.shrinkwrap.api.importer.ZipImporter;
import org.jboss.shrinkwrap.api.spec.WebArchive;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import com.saolan.soem.compartido.dto.ComboDTO;
import com.saolan.soem.compartido.dto.ParametrosBusqueda;
import com.saolan.soem.configuracion.dto.DocumentoFiltroDTO;
import com.saolan.soem.configuracion.modelo.Dimm;
import com.saolan.soem.configuracion.modelo.DocuCaja;
import com.saolan.soem.configuracion.modelo.DocuEgre;
import com.saolan.soem.configuracion.modelo.DocuMoviEgre;
import com.saolan.soem.configuracion.modelo.DocuTran;
import com.saolan.soem.configuracion.modelo.Documento;
import com.saolan.soem.configuracion.modelo.ModuloDocumento;

import jakarta.annotation.Resource;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.transaction.UserTransaction;

/**
 * Test de integracion de {@link DocumentoRepositorio} y del mapeo JPA
 * {@code JOINED}: cada prueba usa descripciones con un prefijo propio
 * ({@code Prueba-xxxxxxxx}) para no chocar con los datos reales.
 * <p>
 * <b>Precondicion</b>: V18 aplicada (incluye los parametros de modulo
 * 6350-6355 y el trigger {@code trg_documento_modulo}) y el DIMM 5000
 * (Tabla4 '01' Factura) de la semilla.
 */
@ExtendWith(ArquillianExtension.class)
class DocumentoRepositorioIT {

    private static final Integer DIMM_FACTURA = 5000;

    @Deployment
    public static Archive<?> crearDespliegue() {
        File archivo = new File("./target/soem.war");
        if (!archivo.exists()) {
            throw new RuntimeException("File " + archivo.getAbsolutePath() + " does not exist.");
        }
        WebArchive war = ShrinkWrap.create(ZipImporter.class, "soem.war").importFrom(archivo).as(WebArchive.class);
        war.addPackage(DocumentoRepositorioIT.class.getPackage());
        return war;
    }

    @Inject
    private DocumentoRepositorio documentoRepositorio;

    @PersistenceContext(unitName = "soemPU")
    private EntityManager entityManager;

    @Resource
    private UserTransaction userTransaction;

    private final List<Integer> idsCreados = new ArrayList<>();
    private final String prefijo = "Prueba-" + UUID.randomUUID().toString().substring(0, 8);

    @AfterEach
    void limpiar() {
        ejecutarEnTransaccion(() -> {
            // Hibernate borra primero la fila de la especializacion y despues la de DOCUMENTO.
            for (int i = idsCreados.size() - 1; i >= 0; i--) {
                Documento documento = entityManager.find(Documento.class, idsCreados.get(i));
                if (documento != null) {
                    entityManager.remove(documento);
                    entityManager.flush();
                }
            }
        });
    }

    @Test
    void persistir_deberiaInsertarLaFilaDeDocumento_conSuModulo_yLaDeSuEspecializacion() {
        DocuCaja caja = completar(new DocuCaja(), "caja", true);
        caja.setAbreCaja(Boolean.TRUE);
        crear(caja);

        Number filas = (Number) entityManager
                .createNativeQuery("SELECT count(*) FROM docu_caja WHERE documento_id = ?1 AND abre_caja")
                .setParameter(1, caja.getDocumentoId())
                .getSingleResult();
        assertEquals(1, filas.intValue());
        assertEquals(ModuloDocumento.CAJA, moduloEnBase(caja.getDocumentoId()));
    }

    /** trg_documento_modulo (V18): una insercion en dos pasos por SQL recibe el modulo de la especializacion. */
    @Test
    void insercionEnDosPasos_deberiaCompletarElModulo_yCargarLaSubclase() {
        Integer[] id = new Integer[1];
        ejecutarEnTransaccion(() -> {
            id[0] = ((Number) entityManager.createNativeQuery(
                    "INSERT INTO documento (descri, numero, contab, format, copias, envia_correo, factor, estado) "
                            + "VALUES (?1, 1, false, 'formatoPrueba', 1, false, 1, true) RETURNING documento_id")
                    .setParameter(1, prefijo + " dos pasos")
                    .getSingleResult()).intValue();
            entityManager.createNativeQuery("INSERT INTO docu_tran (documento_id) VALUES (?1)")
                    .setParameter(1, id[0])
                    .executeUpdate();
        });
        idsCreados.add(id[0]);

        assertEquals(ModuloDocumento.CONTABILIDAD, moduloEnBase(id[0]));
        assertInstanceOf(DocuTran.class, documentoRepositorio.buscarPorId(id[0]).orElseThrow());
    }

    /** trg_documento_modulo (V18): un documento no puede tener una segunda especializacion. */
    @Test
    void segundaEspecializacion_deberiaFallar() {
        DocuTran tran = crear(completar(new DocuTran(), "tran", true));

        assertThrows(IllegalStateException.class, () -> ejecutarEnTransaccion(() -> entityManager
                .createNativeQuery("INSERT INTO docu_caja (documento_id, abre_caja) VALUES (?1, false)")
                .setParameter(1, tran.getDocumentoId())
                .executeUpdate()));
    }

    @Test
    void buscarPorId_deberiaDevolverLaSubclaseReal_conSuDimm_ySuModulo() {
        DocuEgre egre = completar(new DocuEgre(), "egreso", true);
        egre.setDimm(entityManager.getReference(Dimm.class, DIMM_FACTURA));
        egre.setTipoComp("18");
        egre.setMaximoRegi((short) 100);
        egre.setGeneraAnex(Boolean.TRUE);
        egre.setGeneraCxc(Boolean.TRUE);
        egre.setGeneraImpu(Boolean.TRUE);
        egre.setAfectaCaja(Boolean.TRUE);
        egre.setDocumeElec("ComprobanteRetencion");
        egre.setAmbien("1");
        egre.setTipoEmis("1");
        egre.setImprimDire(Boolean.FALSE);
        crear(egre);

        ejecutarEnTransaccion(() -> {
            Documento leido = documentoRepositorio.buscarPorId(egre.getDocumentoId()).orElseThrow();
            DocuEgre leidoEgre = assertInstanceOf(DocuEgre.class, leido);
            assertEquals(DIMM_FACTURA, leidoEgre.getDimm().getDimmId());
            assertEquals("ComprobanteRetencion", leidoEgre.getDocumeElec());
            assertEquals(ModuloDocumento.EGRESO_VENTAS, leido.getModuloId());
        });

        // Fuera de una transaccion: el parametro del modulo debe llegar cargado.
        Documento leido = documentoRepositorio.buscarPorId(egre.getDocumentoId()).orElseThrow();
        assertEquals("EGRESO VENTAS", leido.getModulo().getDescri());
    }

    @Test
    void buscarPaginado_deberiaFiltrarPorModulo_yDevolverCadaFilaConSuSubclase() {
        crear(completar(new DocuTran(), "b-tran", true));
        crear(completar(new DocuTran(), "a-tran", true));
        DocuMoviEgre movimiento = completar(new DocuMoviEgre(), "movi", true);
        movimiento.setTipo("ANTICIPO");
        crear(movimiento);

        DocumentoFiltroDTO filtro = new DocumentoFiltroDTO(prefijo, ModuloDocumento.CONTABILIDAD, null);
        List<Documento> resultado = documentoRepositorio.buscarPaginado(filtro,
                new ParametrosBusqueda(1, 20, "descri", "asc"));

        assertEquals(List.of(prefijo + " a-tran", prefijo + " b-tran"),
                resultado.stream().map(Documento::getDescri).toList());
        assertTrue(resultado.stream().allMatch(DocuTran.class::isInstance));
        assertEquals("CONTABILIDAD", resultado.get(0).getModulo().getDescri());
        assertEquals(2L, documentoRepositorio.contar(filtro));
        assertEquals(3L, documentoRepositorio.contar(new DocumentoFiltroDTO(prefijo, null, null)));
    }

    @Test
    void buscarCombo_porModulo_deberiaIncluirSoloActivosDeEseModulo() {
        DocuTran activo = crear(completar(new DocuTran(), "activo", true));
        DocuTran inactivo = crear(completar(new DocuTran(), "inactivo", false));
        DocuCaja otroTipo = completar(new DocuCaja(), "caja", true);
        otroTipo.setAbreCaja(Boolean.FALSE);
        crear(otroTipo);

        List<ComboDTO> combo = documentoRepositorio.buscarCombo(ModuloDocumento.CONTABILIDAD);

        assertTrue(combo.stream().anyMatch(c -> c.valor().equals(activo.getDocumentoId())));
        assertTrue(combo.stream().noneMatch(c -> c.valor().equals(inactivo.getDocumentoId())));
        assertTrue(combo.stream().noneMatch(c -> c.valor().equals(otroTipo.getDocumentoId())));
        assertTrue(documentoRepositorio.buscarCombo(null).stream()
                .anyMatch(c -> c.valor().equals(otroTipo.getDocumentoId())));
    }

    @Test
    void buscarPorDescri_deberiaIgnorarMayusculas_yLaExclusion() {
        DocuTran tran = crear(completar(new DocuTran(), "diario", true));

        String descriMayusculas = tran.getDescri().toUpperCase(Locale.ROOT);
        assertTrue(documentoRepositorio.buscarPorDescri(descriMayusculas, null).isPresent());
        assertFalse(documentoRepositorio.buscarPorDescri(descriMayusculas, tran.getDocumentoId()).isPresent());
    }

    /** V18 (uq_documento_descri): la base rechaza la descripcion repetida sin distinguir mayusculas. */
    @Test
    void persistir_deberiaFallar_cuandoLaDescripcionSeRepite() {
        crear(completar(new DocuTran(), "repetido", true));
        DocuTran repetido = completar(new DocuTran(), "REPETIDO", true);

        assertThrows(IllegalStateException.class, () -> crear(repetido));
    }

    /** V18 (chk_docu_movi_egre_tipo): la base rechaza un tipo de movimiento fuera de la lista. */
    @Test
    void persistir_deberiaFallar_cuandoElTipoDeMovimientoNoEstaEnLaLista() {
        DocuMoviEgre movimiento = completar(new DocuMoviEgre(), "movi", true);
        movimiento.setTipo("OTRO");

        assertThrows(IllegalStateException.class, () -> crear(movimiento));
    }

    // ---------- helpers ----------

    private Integer moduloEnBase(Integer documentoId) {
        return ((Number) entityManager
                .createNativeQuery("SELECT modulo_id FROM documento WHERE documento_id = ?1")
                .setParameter(1, documentoId)
                .getSingleResult()).intValue();
    }

    private <T extends Documento> T crear(T documento) {
        ejecutarEnTransaccion(() -> entityManager.persist(documento));
        idsCreados.add(documento.getDocumentoId());
        return documento;
    }

    private <T extends Documento> T completar(T documento, String sufijo, boolean estado) {
        documento.setDescri(prefijo + " " + sufijo);
        documento.setNumero(1);
        documento.setContab(Boolean.FALSE);
        documento.setFormat("formatoPrueba");
        documento.setCopias((short) 1);
        documento.setEnviaCorreo(Boolean.FALSE);
        documento.setFactor((short) 1);
        documento.setEstado(estado);
        return documento;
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
            throw new IllegalStateException("Error ejecutando operación transaccional en el test", excepcion);
        }
    }
}
