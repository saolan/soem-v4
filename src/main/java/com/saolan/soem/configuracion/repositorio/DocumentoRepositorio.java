package com.saolan.soem.configuracion.repositorio;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import com.saolan.soem.compartido.dto.ComboDTO;
import com.saolan.soem.compartido.dto.ParametrosBusqueda;
import com.saolan.soem.configuracion.dto.DocumentoFiltroDTO;
import com.saolan.soem.configuracion.modelo.Documento;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.persistence.EntityGraph;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.JoinType;
import jakarta.persistence.criteria.Order;
import jakarta.persistence.criteria.Path;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;

/**
 * Acceso a datos de {@link Documento} y sus especializaciones mediante
 * Criteria API. Las consultas sobre la raiz son polimorficas: Hibernate une
 * por PK las seis tablas hijas (LEFT JOIN) y devuelve cada fila con su
 * subclase real (por el discriminador {@code modulo_id}), en una sola
 * sentencia. Es un catalogo de pocas filas, por lo que el costo de esos JOIN
 * es despreciable. El filtro por modulo compara la columna
 * {@code modulo_id} (indice {@code ix_documento_modulo_id}) sin unir
 * PARAMETRO.
 */
@ApplicationScoped
public class DocumentoRepositorio {

    private static final Set<String> CAMPOS_ORDEN_PERMITIDOS = Set.of(
            "documentoId", "descri", "numero", "factor", "estado");
    private static final String CAMPO_ORDEN_PREDETERMINADO = "descri";
    private static final String GRAFO_CARGA = "jakarta.persistence.loadgraph";

    @PersistenceContext
    private EntityManager entityManager;

    /**
     * Devuelve la instancia de la subclase real (no un proxy) con el
     * parametro del modulo ya cargado: la consulta por id se mapea fuera de
     * una transaccion y la descripcion no puede quedar perezosa.
     */
    public Optional<Documento> buscarPorId(Integer documentoId) {
        EntityGraph<Documento> grafo = entityManager.createEntityGraph(Documento.class);
        grafo.addAttributeNodes("modulo");
        return Optional.ofNullable(entityManager.find(Documento.class, documentoId, Map.of(GRAFO_CARGA, grafo)));
    }

    /** Inserta la fila de DOCUMENTO y la de su especializacion. */
    public void crear(Documento documento) {
        entityManager.persist(documento);
    }

    /**
     * Busca otro documento con la misma descripcion sin distinguir mayusculas
     * (activo o no), excluyendo opcionalmente el que se modifica. Usa
     * {@code uq_documento_descri} (V18).
     */
    public Optional<Documento> buscarPorDescri(String descri, Integer idExcluido) {
        CriteriaBuilder criteriaBuilder = entityManager.getCriteriaBuilder();
        CriteriaQuery<Documento> query = criteriaBuilder.createQuery(Documento.class);
        Root<Documento> raiz = query.from(Documento.class);

        List<Predicate> predicados = new ArrayList<>();
        predicados.add(criteriaBuilder.equal(criteriaBuilder.lower(raiz.get("descri")),
                descri.toLowerCase(Locale.ROOT)));
        if (idExcluido != null) {
            predicados.add(criteriaBuilder.notEqual(raiz.get("documentoId"), idExcluido));
        }

        query.where(predicados.toArray(new Predicate[0]));
        return entityManager.createQuery(query).setMaxResults(1).getResultStream().findFirst();
    }

    /**
     * Trae el parametro del modulo en la misma sentencia (evita N+1 al mapear
     * su descripcion). Desempata por {@code documentoId} para que la
     * paginacion sea estable.
     */
    public List<Documento> buscarPaginado(DocumentoFiltroDTO filtro, ParametrosBusqueda parametrosBusqueda) {
        CriteriaBuilder criteriaBuilder = entityManager.getCriteriaBuilder();
        CriteriaQuery<Documento> query = criteriaBuilder.createQuery(Documento.class);
        Root<Documento> raiz = query.from(Documento.class);
        raiz.fetch("modulo", JoinType.LEFT);

        query.where(construirPredicados(criteriaBuilder, raiz, filtro).toArray(new Predicate[0]));

        String campoOrden = CAMPOS_ORDEN_PERMITIDOS.contains(parametrosBusqueda.ordenarPor())
                ? parametrosBusqueda.ordenarPor()
                : CAMPO_ORDEN_PREDETERMINADO;
        Path<?> rutaOrden = raiz.get(campoOrden);
        List<Order> orden = new ArrayList<>();
        orden.add(parametrosBusqueda.esDescendente()
                ? criteriaBuilder.desc(rutaOrden)
                : criteriaBuilder.asc(rutaOrden));
        if (!"documentoId".equals(campoOrden)) {
            orden.add(criteriaBuilder.asc(raiz.get("documentoId")));
        }
        query.orderBy(orden);

        return entityManager.createQuery(query)
                .setFirstResult(parametrosBusqueda.primerRegistro())
                .setMaxResults(parametrosBusqueda.tamanio())
                .getResultList();
    }

    public long contar(DocumentoFiltroDTO filtro) {
        CriteriaBuilder criteriaBuilder = entityManager.getCriteriaBuilder();
        CriteriaQuery<Long> query = criteriaBuilder.createQuery(Long.class);
        Root<Documento> raiz = query.from(Documento.class);

        query.select(criteriaBuilder.count(raiz));
        query.where(construirPredicados(criteriaBuilder, raiz, filtro).toArray(new Predicate[0]));

        return entityManager.createQuery(query).getSingleResult();
    }

    /**
     * Documentos activos proyectados a {@link ComboDTO}; con {@code moduloId},
     * solo los de ese modulo. La proyeccion lee solo columnas de DOCUMENTO.
     */
    public List<ComboDTO> buscarCombo(Integer moduloId) {
        CriteriaBuilder criteriaBuilder = entityManager.getCriteriaBuilder();
        CriteriaQuery<ComboDTO> query = criteriaBuilder.createQuery(ComboDTO.class);
        Root<Documento> raiz = query.from(Documento.class);

        List<Predicate> predicados = new ArrayList<>();
        predicados.add(criteriaBuilder.isTrue(raiz.get("estado")));
        if (moduloId != null) {
            predicados.add(criteriaBuilder.equal(raiz.get("modulo").get("parametroId"), moduloId));
        }

        query.select(criteriaBuilder.construct(ComboDTO.class, raiz.get("documentoId"), raiz.get("descri")));
        query.where(predicados.toArray(new Predicate[0]));
        query.orderBy(criteriaBuilder.asc(raiz.get("descri")));

        return entityManager.createQuery(query).getResultList();
    }

    private List<Predicate> construirPredicados(CriteriaBuilder criteriaBuilder, Root<Documento> raiz,
            DocumentoFiltroDTO filtro) {
        List<Predicate> predicados = new ArrayList<>();
        if (filtro == null) {
            return predicados;
        }
        if (filtro.descri() != null && !filtro.descri().isBlank()) {
            predicados.add(criteriaBuilder.like(criteriaBuilder.lower(raiz.get("descri")),
                    "%" + filtro.descri().strip().toLowerCase(Locale.ROOT) + "%"));
        }
        if (filtro.moduloId() != null) {
            predicados.add(criteriaBuilder.equal(raiz.get("modulo").get("parametroId"), filtro.moduloId()));
        }
        if (filtro.estado() != null) {
            predicados.add(criteriaBuilder.equal(raiz.get("estado"), filtro.estado()));
        }
        return predicados;
    }
}
