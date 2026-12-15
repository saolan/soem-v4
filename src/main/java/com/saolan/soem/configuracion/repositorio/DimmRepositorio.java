package com.saolan.soem.configuracion.repositorio;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;

import com.saolan.soem.compartido.dto.ComboDTO;
import com.saolan.soem.compartido.dto.ComboTextoDTO;
import com.saolan.soem.compartido.dto.ParametrosBusqueda;
import com.saolan.soem.configuracion.dto.DimmFiltroDTO;
import com.saolan.soem.configuracion.dto.TablaDimmDTO;
import com.saolan.soem.configuracion.modelo.Dimm;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.Order;
import jakarta.persistence.criteria.Path;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;

/**
 * Acceso a datos de {@link Dimm} mediante Criteria API: busqueda
 * paginada/filtrada, combo por tabla de referencia, lista de tablas y la
 * consulta auxiliar de unicidad de {@code tablaRefe}/{@code codigo} entre los
 * registros activos.
 */
@ApplicationScoped
public class DimmRepositorio {

    private static final Set<String> CAMPOS_ORDEN_PERMITIDOS = Set.of(
            "dimmId", "tablaRefe", "codigo", "descri", "porcen", "factor", "desde", "hasta", "estado");
    private static final String CAMPO_ORDEN_PREDETERMINADO = "tablaRefe";

    @PersistenceContext
    private EntityManager entityManager;

    public Optional<Dimm> buscarPorId(Integer dimmId) {
        return Optional.ofNullable(entityManager.find(Dimm.class, dimmId));
    }

    /** El identificador es manual: el Service verifica antes que no exista. */
    public void crear(Dimm dimm) {
        entityManager.persist(dimm);
    }

    /**
     * Busca otro registro <b>activo</b> con la misma tabla de referencia y el
     * mismo codigo (sin distinguir mayusculas), excluyendo opcionalmente el que
     * se modifica o activa. Usa {@code uq_dimm_tabla_codigo_activo} (V17).
     */
    public Optional<Dimm> buscarActivoPorTablaYCodigo(String tablaRefe, String codigo, Integer idExcluido) {
        CriteriaBuilder criteriaBuilder = entityManager.getCriteriaBuilder();
        CriteriaQuery<Dimm> query = criteriaBuilder.createQuery(Dimm.class);
        Root<Dimm> raiz = query.from(Dimm.class);

        List<Predicate> predicados = new ArrayList<>();
        predicados.add(criteriaBuilder.equal(criteriaBuilder.lower(raiz.get("tablaRefe")),
                tablaRefe.toLowerCase(Locale.ROOT)));
        predicados.add(criteriaBuilder.equal(criteriaBuilder.lower(raiz.get("codigo")),
                codigo.toLowerCase(Locale.ROOT)));
        predicados.add(criteriaBuilder.isTrue(raiz.get("estado")));
        if (idExcluido != null) {
            predicados.add(criteriaBuilder.notEqual(raiz.get("dimmId"), idExcluido));
        }

        query.where(predicados.toArray(new Predicate[0]));
        return entityManager.createQuery(query).setMaxResults(1).getResultStream().findFirst();
    }

    /**
     * La relacion {@code dimmSupe} es LAZY y el DTO solo usa su id: no se
     * cargan los registros superiores. Desempata por {@code codigo} y
     * {@code dimmId} para que la paginacion sea estable (muchas filas comparten
     * {@code tablaRefe}).
     */
    public List<Dimm> buscarPaginado(DimmFiltroDTO filtro, ParametrosBusqueda parametrosBusqueda) {
        CriteriaBuilder criteriaBuilder = entityManager.getCriteriaBuilder();
        CriteriaQuery<Dimm> query = criteriaBuilder.createQuery(Dimm.class);
        Root<Dimm> raiz = query.from(Dimm.class);

        query.where(construirPredicados(criteriaBuilder, raiz, filtro).toArray(new Predicate[0]));

        String campoOrden = CAMPOS_ORDEN_PERMITIDOS.contains(parametrosBusqueda.ordenarPor())
                ? parametrosBusqueda.ordenarPor()
                : CAMPO_ORDEN_PREDETERMINADO;
        Path<?> rutaOrden = raiz.get(campoOrden);
        List<Order> orden = new ArrayList<>();
        orden.add(parametrosBusqueda.esDescendente()
                ? criteriaBuilder.desc(rutaOrden)
                : criteriaBuilder.asc(rutaOrden));
        if (!"codigo".equals(campoOrden)) {
            orden.add(criteriaBuilder.asc(raiz.get("codigo")));
        }
        orden.add(criteriaBuilder.asc(raiz.get("dimmId")));
        query.orderBy(orden);

        return entityManager.createQuery(query)
                .setFirstResult(parametrosBusqueda.primerRegistro())
                .setMaxResults(parametrosBusqueda.tamanio())
                .getResultList();
    }

    public long contar(DimmFiltroDTO filtro) {
        CriteriaBuilder criteriaBuilder = entityManager.getCriteriaBuilder();
        CriteriaQuery<Long> query = criteriaBuilder.createQuery(Long.class);
        Root<Dimm> raiz = query.from(Dimm.class);

        query.select(criteriaBuilder.count(raiz));
        query.where(construirPredicados(criteriaBuilder, raiz, filtro).toArray(new Predicate[0]));

        return entityManager.createQuery(query).getSingleResult();
    }

    /**
     * Registros activos de una tabla de referencia, proyectados a
     * {@link ComboDTO} con la etiqueta {@code "codigo - descri"} (el codigo
     * del SRI es lo que distingue registros de descripcion parecida).
     */
    public List<ComboDTO> buscarCombo(String tablaRefe) {
        CriteriaBuilder criteriaBuilder = entityManager.getCriteriaBuilder();
        CriteriaQuery<ComboDTO> query = criteriaBuilder.createQuery(ComboDTO.class);
        Root<Dimm> raiz = query.from(Dimm.class);

        Expression<String> etiqueta = criteriaBuilder.concat(
                criteriaBuilder.concat(raiz.get("codigo"), " - "), raiz.get("descri"));
        query.select(criteriaBuilder.construct(ComboDTO.class, raiz.get("dimmId"), etiqueta));
        query.where(
                criteriaBuilder.equal(raiz.get("tablaRefe"), tablaRefe),
                criteriaBuilder.isTrue(raiz.get("estado")));
        query.orderBy(criteriaBuilder.asc(raiz.get("codigo")));

        return entityManager.createQuery(query).getResultList();
    }

    /**
     * Codigos activos de una tabla de referencia, proyectados a
     * {@link ComboTextoDTO} con el codigo como valor: para los campos que
     * guardan el codigo del SRI y no el {@code dimmId} (p. ej.
     * {@code DOCU_EGRE.tipo_comp}). V17 garantiza que el codigo no se repite
     * entre los activos de una tabla.
     */
    public List<ComboTextoDTO> buscarComboCodigos(String tablaRefe) {
        CriteriaBuilder criteriaBuilder = entityManager.getCriteriaBuilder();
        CriteriaQuery<ComboTextoDTO> query = criteriaBuilder.createQuery(ComboTextoDTO.class);
        Root<Dimm> raiz = query.from(Dimm.class);

        Expression<String> etiqueta = criteriaBuilder.concat(
                criteriaBuilder.concat(raiz.get("codigo"), " - "), raiz.get("descri"));
        query.select(criteriaBuilder.construct(ComboTextoDTO.class, raiz.get("codigo"), etiqueta));
        query.where(
                criteriaBuilder.equal(raiz.get("tablaRefe"), tablaRefe),
                criteriaBuilder.isTrue(raiz.get("estado")));
        query.orderBy(criteriaBuilder.asc(raiz.get("codigo")));

        return entityManager.createQuery(query).getResultList();
    }

    /**
     * Tablas de referencia distintas (activas o no), una por
     * {@code tablaRefe}. Si sus filas no coinciden en {@code tablaDesc}, se
     * toma la menor, para no repetir la tabla.
     */
    public List<TablaDimmDTO> buscarTablas() {
        CriteriaBuilder criteriaBuilder = entityManager.getCriteriaBuilder();
        CriteriaQuery<TablaDimmDTO> query = criteriaBuilder.createQuery(TablaDimmDTO.class);
        Root<Dimm> raiz = query.from(Dimm.class);

        Path<String> tablaRefe = raiz.get("tablaRefe");
        Path<String> tablaDesc = raiz.get("tablaDesc");
        query.select(criteriaBuilder.construct(TablaDimmDTO.class, tablaRefe, criteriaBuilder.least(tablaDesc)));
        query.groupBy(tablaRefe);
        query.orderBy(criteriaBuilder.asc(tablaRefe));

        return entityManager.createQuery(query).getResultList();
    }

    private List<Predicate> construirPredicados(CriteriaBuilder criteriaBuilder, Root<Dimm> raiz,
            DimmFiltroDTO filtro) {
        List<Predicate> predicados = new ArrayList<>();
        if (filtro == null) {
            return predicados;
        }
        if (tieneTexto(filtro.tablaRefe())) {
            predicados.add(criteriaBuilder.equal(raiz.get("tablaRefe"), filtro.tablaRefe().strip()));
        }
        agregarContiene(criteriaBuilder, raiz, "codigo", filtro.codigo(), predicados);
        agregarContiene(criteriaBuilder, raiz, "descri", filtro.descri(), predicados);
        if (filtro.estado() != null) {
            predicados.add(criteriaBuilder.equal(raiz.get("estado"), filtro.estado()));
        }
        return predicados;
    }

    private void agregarContiene(CriteriaBuilder criteriaBuilder, Root<Dimm> raiz, String campo, String valor,
            List<Predicate> predicados) {
        if (tieneTexto(valor)) {
            predicados.add(criteriaBuilder.like(criteriaBuilder.lower(raiz.get(campo)),
                    "%" + valor.toLowerCase(Locale.ROOT) + "%"));
        }
    }

    private boolean tieneTexto(String valor) {
        return valor != null && !valor.isBlank();
    }
}
