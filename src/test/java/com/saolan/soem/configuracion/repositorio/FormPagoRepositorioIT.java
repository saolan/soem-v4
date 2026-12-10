package com.saolan.soem.configuracion.repositorio;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.function.Supplier;

import org.jboss.arquillian.container.test.api.Deployment;
import org.jboss.arquillian.junit5.ArquillianExtension;
import org.jboss.shrinkwrap.api.Archive;
import org.jboss.shrinkwrap.api.ShrinkWrap;
import org.jboss.shrinkwrap.api.importer.ZipImporter;
import org.jboss.shrinkwrap.api.spec.WebArchive;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import com.saolan.soem.compartido.dto.ComboDTO;
import com.saolan.soem.compartido.dto.ParametrosBusqueda;
import com.saolan.soem.configuracion.dto.FormPagoFiltroDTO;
import com.saolan.soem.configuracion.modelo.Dimm;
import com.saolan.soem.configuracion.modelo.FormPago;

import jakarta.annotation.Resource;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.transaction.UserTransaction;

/**
 * Test de integracion de {@link FormPagoRepositorio} y del combo de
 * {@link DimmRepositorio}. Requiere al menos un DIMM activo de
 * {@code Tabla13} (formas de pago del SRI, cargadas por
 * {@code db/insert-inicial.sql}). Mismo patron transaccional que
 * {@code PrecioRepositorioIT}.
 */
@ExtendWith(ArquillianExtension.class)
class FormPagoRepositorioIT {

    @Deployment
    public static Archive<?> crearDespliegue() {
        File archivo = new File("./target/soem.war");
        if (!archivo.exists()) {
            throw new RuntimeException("File " + archivo.getAbsolutePath() + " does not exist.");
        }
        WebArchive war = ShrinkWrap.create(ZipImporter.class, "soem.war").importFrom(archivo).as(WebArchive.class);
        war.addPackage(FormPagoRepositorioIT.class.getPackage());
        return war;
    }

    @Inject
    private FormPagoRepositorio formPagoRepositorio;

    @Inject
    private DimmRepositorio dimmRepositorio;

    @PersistenceContext(unitName = "soemPU")
    private EntityManager entityManager;

    @Resource
    private UserTransaction userTransaction;

    private final List<Integer> idsCreados = new ArrayList<>();
    private Integer dimmFormaPagoSriId;

    @BeforeEach
    void ubicarDimmFormaPagoSri() {
        Object id = entityManager.createNativeQuery(
                        "SELECT min(dimm_id) FROM dimm WHERE tabla_refe = 'Tabla13' AND estado = true")
                .getSingleResult();
        assumeTrue(id != null, "Requiere al menos un DIMM activo de Tabla13 en la base");
        dimmFormaPagoSriId = ((Number) id).intValue();
    }

    @AfterEach
    void limpiar() {
        ejecutarEnTransaccion(() -> {
            for (Integer id : idsCreados) {
                // ROL_FORM_PAGO aun no tiene entidad: sus filas de prueba se borran por SQL.
                entityManager.createNativeQuery("DELETE FROM rol_form_pago WHERE form_pago_id = ?1")
                        .setParameter(1, id).executeUpdate();
                FormPago formPago = entityManager.find(FormPago.class, id);
                if (formPago != null) {
                    entityManager.remove(formPago);
                }
            }
        });
    }

    @Test
    void buscarCombo_deberiaIncluirSoloActivas_conElModuloEnLaEtiqueta() {
        FormPago activa = crear(nuevaFormPago("Compras", true));
        FormPago inactiva = crear(nuevaFormPago("Compras", false));

        List<ComboDTO> combo = formPagoRepositorio.buscarCombo();

        assertTrue(combo.stream().anyMatch(c -> c.valor().equals(activa.getFormPagoId())
                && c.etiqueta().equals(activa.getDescri() + " (Compras)")));
        assertTrue(combo.stream().noneMatch(c -> c.valor().equals(inactiva.getFormPagoId())));
    }

    @Test
    void buscarPorModuloYDescri_deberiaIgnorarMayusculas_yRespetarExclusion() {
        FormPago formPago = crear(nuevaFormPago("Compras", true));
        String descri = formPago.getDescri().toUpperCase(Locale.ROOT);

        assertTrue(formPagoRepositorio.buscarPorModuloYDescri("compras", descri, null).isPresent());
        assertFalse(formPagoRepositorio.buscarPorModuloYDescri("compras", descri, formPago.getFormPagoId()).isPresent());
        assertFalse(formPagoRepositorio.buscarPorModuloYDescri("Cajas-Ventas", descri, null).isPresent());
    }

    /** V16 (uq_form_pago_modulo_descri_sin_mayusculas): la base rechaza el par repetido. */
    @Test
    void persistir_deberiaFallar_cuandoElParSeRepiteConOtrasMayusculas() {
        FormPago existente = crear(nuevaFormPago("Compras", true));
        FormPago duplicada = nuevaFormPago("COMPRAS", true);
        duplicada.setDescri(existente.getDescri().toLowerCase(Locale.ROOT));

        assertThrows(IllegalStateException.class, () -> crear(duplicada));
    }

    @Test
    void persistir_deberiaPermitirLaMismaDescri_enOtroModulo() {
        FormPago compras = crear(nuevaFormPago("Compras", true));
        FormPago ventas = nuevaFormPago("Cajas-Ventas", true);
        ventas.setDescri(compras.getDescri());

        crear(ventas);

        assertEquals(2L, formPagoRepositorio.contar(new FormPagoFiltroDTO(compras.getDescri(), null, null, null)));
    }

    @Test
    void buscarPaginado_deberiaFiltrarPorModuloYTipo_yContarCoherentemente() {
        FormPago formPago = crear(nuevaFormPago("Compras", true));
        FormPagoFiltroDTO filtro = new FormPagoFiltroDTO(formPago.getDescri(), "compras", "fp", true);

        List<FormPago> resultado = formPagoRepositorio.buscarPaginado(filtro, new ParametrosBusqueda(1, 20, "modulo", "asc"));

        assertEquals(1, resultado.size());
        assertEquals(formPago.getFormPagoId(), resultado.get(0).getFormPagoId());
        assertEquals(1L, formPagoRepositorio.contar(filtro));
        assertEquals(0L, formPagoRepositorio.contar(new FormPagoFiltroDTO(formPago.getDescri(), "Cajas-Ventas", null, null)));
    }

    @Test
    void actualizarAccesoEnRoles_deberiaAfectarSoloLasFilasDeLaFormaDePago() {
        assumeTrue(contarNativo("SELECT count(*) FROM rol") > 0, "Requiere al menos un rol en la base");
        FormPago formPago = crear(nuevaFormPago("Compras", true));
        FormPago otra = crear(nuevaFormPago("Compras", true));
        asignarARol(formPago.getFormPagoId());
        asignarARol(otra.getFormPagoId());

        assertEquals(1, ejecutarEnTransaccion(() -> formPagoRepositorio.actualizarAccesoEnRoles(formPago.getFormPagoId(), false)));
        assertEquals(0L, contarAccesosDeRol(formPago.getFormPagoId(), true));
        assertEquals(1L, contarAccesosDeRol(otra.getFormPagoId(), true));
        // Solo cambia las filas que difieren: repetir no toca nada.
        assertEquals(0, ejecutarEnTransaccion(() -> formPagoRepositorio.actualizarAccesoEnRoles(formPago.getFormPagoId(), false)));

        assertEquals(1, ejecutarEnTransaccion(() -> formPagoRepositorio.actualizarAccesoEnRoles(formPago.getFormPagoId(), true)));
        assertEquals(1L, contarAccesosDeRol(formPago.getFormPagoId(), true));
    }

    @Test
    void dimmBuscarCombo_deberiaIncluirSoloLaTablaPedida_conCodigoEnLaEtiqueta() {
        List<ComboDTO> combo = dimmRepositorio.buscarCombo("Tabla13");
        Dimm dimm = dimmRepositorio.buscarPorId(dimmFormaPagoSriId).orElseThrow();

        assertTrue(combo.stream().anyMatch(c -> c.valor().equals(dimmFormaPagoSriId)
                && c.etiqueta().equals(dimm.getCodigo() + " - " + dimm.getDescri())));
        assertTrue(dimmRepositorio.buscarCombo("TablaInexistente").isEmpty());
    }

    // ---------- helpers ----------

    /** ROL_FORM_PAGO aun no tiene entidad: se inserta por SQL con el primer rol existente. */
    private void asignarARol(Integer formPagoId) {
        ejecutarEnTransaccion(() -> entityManager.createNativeQuery("""
                        INSERT INTO rol_form_pago (rol_id, form_pago_id, predet, acceso)
                        SELECT (SELECT min(rol_id) FROM rol), ?1, false, true
                        """)
                .setParameter(1, formPagoId)
                .executeUpdate());
    }

    private long contarAccesosDeRol(Integer formPagoId, boolean acceso) {
        return ((Number) entityManager.createNativeQuery(
                        "SELECT count(*) FROM rol_form_pago WHERE form_pago_id = ?1 AND acceso = ?2")
                .setParameter(1, formPagoId)
                .setParameter(2, acceso)
                .getSingleResult()).longValue();
    }

    private long contarNativo(String sql) {
        return ((Number) entityManager.createNativeQuery(sql).getSingleResult()).longValue();
    }

    private FormPago crear(FormPago formPago) {
        ejecutarEnTransaccion(() -> {
            formPago.setDimm(entityManager.getReference(Dimm.class, dimmFormaPagoSriId));
            entityManager.persist(formPago);
        });
        idsCreados.add(formPago.getFormPagoId());
        return formPago;
    }

    private FormPago nuevaFormPago(String modulo, boolean estado) {
        FormPago formPago = new FormPago();
        formPago.setDescri("Forma de pago de prueba " + UUID.randomUUID().toString().substring(0, 8));
        formPago.setTipo("FP");
        formPago.setTipo2("PR-FP");
        formPago.setModulo(modulo);
        formPago.setEstado(estado);
        return formPago;
    }

    private void ejecutarEnTransaccion(Runnable accion) {
        ejecutarEnTransaccion(() -> {
            accion.run();
            return null;
        });
    }

    private <T> T ejecutarEnTransaccion(Supplier<T> accion) {
        try {
            userTransaction.begin();
            T resultado = accion.get();
            userTransaction.commit();
            return resultado;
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
