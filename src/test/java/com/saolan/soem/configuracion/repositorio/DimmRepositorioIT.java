package com.saolan.soem.configuracion.repositorio;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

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
import com.saolan.soem.compartido.dto.ComboTextoDTO;
import com.saolan.soem.compartido.dto.ParametrosBusqueda;
import com.saolan.soem.configuracion.dto.DimmFiltroDTO;
import com.saolan.soem.configuracion.dto.TablaDimmDTO;
import com.saolan.soem.configuracion.modelo.Dimm;

import jakarta.annotation.Resource;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.transaction.UserTransaction;

/**
 * Test de integracion de {@link DimmRepositorio}. Cada prueba usa una tabla de
 * referencia propia ({@code Prueba-xxxxxxxx}) e identificadores manuales
 * altos y aleatorios, para no chocar con los datos reales. Mismo patron
 * transaccional que {@code PrecioRepositorioIT}.
 */
@ExtendWith(ArquillianExtension.class)
class DimmRepositorioIT {

    @Deployment
    public static Archive<?> crearDespliegue() {
        File archivo = new File("./target/soem.war");
        if (!archivo.exists()) {
            throw new RuntimeException("File " + archivo.getAbsolutePath() + " does not exist.");
        }
        WebArchive war = ShrinkWrap.create(ZipImporter.class, "soem.war").importFrom(archivo).as(WebArchive.class);
        war.addPackage(DimmRepositorioIT.class.getPackage());
        return war;
    }

    @Inject
    private DimmRepositorio dimmRepositorio;

    @PersistenceContext(unitName = "soemPU")
    private EntityManager entityManager;

    @Resource
    private UserTransaction userTransaction;

    private final List<Integer> idsCreados = new ArrayList<>();
    private final String tablaRefe = "Prueba-" + UUID.randomUUID().toString().substring(0, 8);

    @AfterEach
    void limpiar() {
        ejecutarEnTransaccion(() -> {
            // Primero los hijos: DIMM_SUPE_ID referencia a DIMM.
            for (int i = idsCreados.size() - 1; i >= 0; i--) {
                Dimm dimm = entityManager.find(Dimm.class, idsCreados.get(i));
                if (dimm != null) {
                    entityManager.remove(dimm);
                    entityManager.flush();
                }
            }
        });
    }

    @Test
    void buscarCombo_deberiaIncluirSoloActivosDeLaTabla_conCodigoEnLaEtiqueta() {
        Dimm activo = crear(nuevoDimm("01", true));
        Dimm inactivo = crear(nuevoDimm("02", false));

        List<ComboDTO> combo = dimmRepositorio.buscarCombo(tablaRefe);

        assertEquals(1, combo.size());
        assertEquals(activo.getDimmId(), combo.get(0).valor());
        assertEquals("01 - " + activo.getDescri(), combo.get(0).etiqueta());
        assertTrue(combo.stream().noneMatch(c -> c.valor().equals(inactivo.getDimmId())));
    }

    @Test
    void buscarComboCodigos_deberiaUsarElCodigoComoValor_ySoloActivos() {
        Dimm activo = crear(nuevoDimm("01", true));
        crear(nuevoDimm("02", false));

        List<ComboTextoDTO> combo = dimmRepositorio.buscarComboCodigos(tablaRefe);

        assertEquals(1, combo.size());
        assertEquals("01", combo.get(0).valor());
        assertEquals("01 - " + activo.getDescri(), combo.get(0).etiqueta());
    }

    @Test
    void buscarActivoPorTablaYCodigo_deberiaIgnorarMayusculas_inactivos_yExclusion() {
        Dimm activo = crear(nuevoDimm("AB", true));
        crear(nuevoDimm("CD", false));

        String tablaMayusculas = tablaRefe.toUpperCase(Locale.ROOT);
        assertTrue(dimmRepositorio.buscarActivoPorTablaYCodigo(tablaMayusculas, "ab", null).isPresent());
        assertFalse(dimmRepositorio.buscarActivoPorTablaYCodigo(tablaRefe, "ab", activo.getDimmId()).isPresent());
        assertFalse(dimmRepositorio.buscarActivoPorTablaYCodigo(tablaRefe, "cd", null).isPresent());
    }

    /** V17 (uq_dimm_tabla_codigo_activo): la base rechaza el codigo activo repetido en la tabla. */
    @Test
    void persistir_deberiaFallar_cuandoElCodigoActivoSeRepiteEnLaTabla() {
        crear(nuevoDimm("52", true));

        assertThrows(IllegalStateException.class, () -> crear(nuevoDimm("52", true)));
    }

    /** V17 es parcial: los inactivos pueden repetir el codigo (caso '52' de Tabla4). */
    @Test
    void persistir_deberiaPermitirElCodigoRepetido_cuandoAlgunoEstaInactivo() {
        crear(nuevoDimm("52", false));
        crear(nuevoDimm("52", false));
        crear(nuevoDimm("52", true));

        assertEquals(3L, dimmRepositorio.contar(new DimmFiltroDTO(tablaRefe, "52", null, null)));
    }

    @Test
    void buscarPaginado_deberiaFiltrarPorTabla_yOrdenarPorCodigoDentroDeLaTabla() {
        crear(nuevoDimm("B", true));
        crear(nuevoDimm("A", true));
        crear(nuevoDimm("C", false));
        DimmFiltroDTO filtro = new DimmFiltroDTO(tablaRefe, null, null, true);

        List<Dimm> resultado = dimmRepositorio.buscarPaginado(filtro, new ParametrosBusqueda(1, 20, "tablaRefe", "asc"));

        assertEquals(List.of("A", "B"), resultado.stream().map(Dimm::getCodigo).toList());
        assertEquals(2L, dimmRepositorio.contar(filtro));
    }

    @Test
    void buscarTablas_deberiaIncluirLaTablaUnaSolaVez() {
        crear(nuevoDimm("A", true));
        crear(nuevoDimm("B", false));

        List<TablaDimmDTO> tablas = dimmRepositorio.buscarTablas();

        assertEquals(1, tablas.stream().filter(t -> t.tablaRefe().equals(tablaRefe)).count());
        assertTrue(tablas.stream().anyMatch(t -> t.tablaRefe().equals(tablaRefe) && t.tablaDesc().equals("Tabla de prueba")));
    }

    @Test
    void persistir_deberiaGuardarElSuperior() {
        Dimm superior = crear(nuevoDimm("SUP", true));
        Dimm hijo = nuevoDimm("HIJO", true);
        hijo.setDimmSupe(superior);
        crear(hijo);

        Integer supeId = ((Number) entityManager.createNativeQuery("SELECT dimm_supe_id FROM dimm WHERE dimm_id = ?1")
                .setParameter(1, hijo.getDimmId())
                .getSingleResult()).intValue();
        assertEquals(superior.getDimmId(), supeId);
    }

    // ---------- helpers ----------

    private Dimm crear(Dimm dimm) {
        ejecutarEnTransaccion(() -> {
            if (dimm.getDimmSupe() != null) {
                dimm.setDimmSupe(entityManager.getReference(Dimm.class, dimm.getDimmSupe().getDimmId()));
            }
            entityManager.persist(dimm);
        });
        idsCreados.add(dimm.getDimmId());
        return dimm;
    }

    /** Identificador manual alto y aleatorio, lejos de los rangos reales. */
    private Dimm nuevoDimm(String codigo, boolean estado) {
        Dimm dimm = new Dimm();
        dimm.setDimmId(ThreadLocalRandom.current().nextInt(900_000_000, 2_000_000_000));
        dimm.setTablaRefe(tablaRefe);
        dimm.setTablaDesc("Tabla de prueba");
        dimm.setCodigo(codigo);
        dimm.setDescri("Registro de prueba " + codigo);
        dimm.setPorcen(new BigDecimal("12.5"));
        dimm.setFactor((short) 1);
        dimm.setEstado(estado);
        return dimm;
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
