package com.saolan.soem.configuracion.repositorio;

import java.util.List;
import java.util.Optional;

import com.saolan.soem.compartido.dto.ComboDTO;
import com.saolan.soem.configuracion.modelo.Dimm;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.Root;

/**
 * Acceso de solo lectura a {@link Dimm}: combo por tabla de referencia y
 * busqueda por id para las validaciones de quienes la referencian. El CRUD de
 * DIMM aun no existe.
 */
@ApplicationScoped
public class DimmRepositorio {

    @PersistenceContext
    private EntityManager entityManager;

    public Optional<Dimm> buscarPorId(Integer dimmId) {
        return Optional.ofNullable(entityManager.find(Dimm.class, dimmId));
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
}
