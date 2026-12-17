package com.saolan.soem.caja.repositorio;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;

import com.saolan.soem.caja.dto.PerifericoFiltroDTO;
import com.saolan.soem.caja.modelo.Periferico;
import com.saolan.soem.compartido.dto.ComboDTO;
import com.saolan.soem.compartido.dto.ParametrosBusqueda;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Path;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;

/**
 * Acceso a datos de {@link Periferico} mediante Criteria API: busqueda
 * paginada/filtrada, combo de activos y la consulta de unicidad de
 * {@code descri}, que usa el indice {@code uq_periferico_descri_sin_mayusculas}
 * (V19).
 */
@ApplicationScoped
public class PerifericoRepositorio {

    private static final Set<String> CAMPOS_ORDEN_PERMITIDOS = Set.of("perifericoId", "descri", "tipo", "estado");
    private static final String CAMPO_ORDEN_PREDETERMINADO = "descri";

    @PersistenceContext
    private EntityManager entityManager;

    public Optional<Periferico> buscarPorId(Integer perifericoId) {
        return Optional.ofNullable(entityManager.find(Periferico.class, perifericoId));
    }

    public void crear(Periferico periferico) {
        entityManager.persist(periferico);
    }

    /**
     * Busca otro periferico con la misma descripcion (sin distinguir
     * mayusculas), excluyendo opcionalmente el registro que se modifica.
     */
    public Optional<Periferico> buscarPorDescri(String descri, Integer idExcluido) {
        CriteriaBuilder criteriaBuilder = entityManager.getCriteriaBuilder();
        CriteriaQuery<Periferico> query = criteriaBuilder.createQuery(Periferico.class);
        Root<Periferico> raiz = query.from(Periferico.class);

        List<Predicate> predicados = new ArrayList<>();
        predicados.add(criteriaBuilder.equal(criteriaBuilder.lower(raiz.get("descri")),
                descri.toLowerCase(Locale.ROOT)));
        if (idExcluido != null) {
            predicados.add(criteriaBuilder.notEqual(raiz.get("perifericoId"), idExcluido));
        }

        query.where(predicados.toArray(new Predicate[0]));
        return entityManager.createQuery(query).setMaxResults(1).getResultStream().findFirst();
    }

    public List<Periferico> buscarPaginado(PerifericoFiltroDTO filtro, ParametrosBusqueda parametrosBusqueda) {
        CriteriaBuilder criteriaBuilder = entityManager.getCriteriaBuilder();
        CriteriaQuery<Periferico> query = criteriaBuilder.createQuery(Periferico.class);
        Root<Periferico> raiz = query.from(Periferico.class);

        query.where(construirPredicados(criteriaBuilder, raiz, filtro).toArray(new Predicate[0]));

        String campoOrden = CAMPOS_ORDEN_PERMITIDOS.contains(parametrosBusqueda.ordenarPor())
                ? parametrosBusqueda.ordenarPor()
                : CAMPO_ORDEN_PREDETERMINADO;
        Path<?> rutaOrden = raiz.get(campoOrden);
        query.orderBy(parametrosBusqueda.esDescendente()
                ? criteriaBuilder.desc(rutaOrden)
                : criteriaBuilder.asc(rutaOrden));

        return entityManager.createQuery(query)
                .setFirstResult(parametrosBusqueda.primerRegistro())
                .setMaxResults(parametrosBusqueda.tamanio())
                .getResultList();
    }

    public long contar(PerifericoFiltroDTO filtro) {
        CriteriaBuilder criteriaBuilder = entityManager.getCriteriaBuilder();
        CriteriaQuery<Long> query = criteriaBuilder.createQuery(Long.class);
        Root<Periferico> raiz = query.from(Periferico.class);

        query.select(criteriaBuilder.count(raiz));
        query.where(construirPredicados(criteriaBuilder, raiz, filtro).toArray(new Predicate[0]));

        return entityManager.createQuery(query).getSingleResult();
    }

    public List<ComboDTO> buscarCombo() {
        CriteriaBuilder criteriaBuilder = entityManager.getCriteriaBuilder();
        CriteriaQuery<ComboDTO> query = criteriaBuilder.createQuery(ComboDTO.class);
        Root<Periferico> raiz = query.from(Periferico.class);

        query.select(criteriaBuilder.construct(ComboDTO.class, raiz.get("perifericoId"), raiz.get("descri")));
        query.where(criteriaBuilder.isTrue(raiz.get("estado")));
        query.orderBy(criteriaBuilder.asc(raiz.get("descri")));

        return entityManager.createQuery(query).getResultList();
    }

    private List<Predicate> construirPredicados(CriteriaBuilder criteriaBuilder, Root<Periferico> raiz,
            PerifericoFiltroDTO filtro) {
        List<Predicate> predicados = new ArrayList<>();
        if (filtro == null) {
            return predicados;
        }
        if (filtro.descri() != null && !filtro.descri().isBlank()) {
            predicados.add(criteriaBuilder.like(criteriaBuilder.lower(raiz.get("descri")),
                    "%" + filtro.descri().toLowerCase(Locale.ROOT) + "%"));
        }
        if (filtro.tipo() != null) {
            predicados.add(criteriaBuilder.equal(raiz.get("tipo"), filtro.tipo()));
        }
        if (filtro.estado() != null) {
            predicados.add(criteriaBuilder.equal(raiz.get("estado"), filtro.estado()));
        }
        return predicados;
    }
}
