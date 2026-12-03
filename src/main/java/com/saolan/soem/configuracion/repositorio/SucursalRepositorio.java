package com.saolan.soem.configuracion.repositorio;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;

import com.saolan.soem.compartido.dto.ComboDTO;
import com.saolan.soem.compartido.dto.ParametrosBusqueda;
import com.saolan.soem.configuracion.dto.SucuBodeDTO;
import com.saolan.soem.configuracion.dto.SucuPrecDTO;
import com.saolan.soem.configuracion.dto.SucursalFiltroDTO;
import com.saolan.soem.configuracion.modelo.Bodega;
import com.saolan.soem.configuracion.modelo.Precio;
import com.saolan.soem.configuracion.modelo.SucuBode;
import com.saolan.soem.configuracion.modelo.SucuPrec;
import com.saolan.soem.configuracion.modelo.Sucursal;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.Path;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;

/**
 * Acceso a datos de {@link Sucursal} mediante Criteria API: busqueda
 * paginada/filtrada, combo de solo lectura y las consultas auxiliares que
 * necesita {@code SucursalServicio} para sus reglas de negocio (unicidad de
 * codigo/descri sin distinguir mayusculas).
 */
@ApplicationScoped
public class SucursalRepositorio {

    private static final Set<String> CAMPOS_ORDEN_PERMITIDOS =
            Set.of("sucursalId", "codigo", "descri", "ruc", "matriz", "estado");
    private static final String CAMPO_ORDEN_PREDETERMINADO = "descri";

    @PersistenceContext
    private EntityManager entityManager;

    public Optional<Sucursal> buscarPorId(Integer sucursalId) {
        return Optional.ofNullable(entityManager.find(Sucursal.class, sucursalId));
    }

    public void crear(Sucursal sucursal) {
        entityManager.persist(sucursal);
    }

    /** Otra sucursal con el mismo codigo (sin distinguir mayusculas), excluyendo opcionalmente la que se modifica. */
    public Optional<Sucursal> buscarPorCodigo(String codigo, Integer idExcluido) {
        return buscarPorCampoSinMayusculas("codigo", codigo, idExcluido);
    }

    /** Otra sucursal con la misma descripcion (sin distinguir mayusculas), excluyendo opcionalmente la que se modifica. */
    public Optional<Sucursal> buscarPorDescri(String descri, Integer idExcluido) {
        return buscarPorCampoSinMayusculas("descri", descri, idExcluido);
    }

    public List<Sucursal> buscarPaginado(SucursalFiltroDTO filtro, ParametrosBusqueda parametrosBusqueda) {
        CriteriaBuilder criteriaBuilder = entityManager.getCriteriaBuilder();
        CriteriaQuery<Sucursal> query = criteriaBuilder.createQuery(Sucursal.class);
        Root<Sucursal> raiz = query.from(Sucursal.class);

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

    public long contar(SucursalFiltroDTO filtro) {
        CriteriaBuilder criteriaBuilder = entityManager.getCriteriaBuilder();
        CriteriaQuery<Long> query = criteriaBuilder.createQuery(Long.class);
        Root<Sucursal> raiz = query.from(Sucursal.class);

        query.select(criteriaBuilder.count(raiz));
        query.where(construirPredicados(criteriaBuilder, raiz, filtro).toArray(new Predicate[0]));

        return entityManager.createQuery(query).getSingleResult();
    }

    public List<ComboDTO> buscarCombo() {
        CriteriaBuilder criteriaBuilder = entityManager.getCriteriaBuilder();
        CriteriaQuery<ComboDTO> query = criteriaBuilder.createQuery(ComboDTO.class);
        Root<Sucursal> raiz = query.from(Sucursal.class);

        query.select(criteriaBuilder.construct(ComboDTO.class, raiz.get("sucursalId"), raiz.get("descri")));
        query.where(criteriaBuilder.isTrue(raiz.get("estado")));
        query.orderBy(criteriaBuilder.asc(raiz.get("descri")));

        return entityManager.createQuery(query).getResultList();
    }

    /**
     * Bodegas asignadas a la sucursal ({@code SUCU_BODE}) proyectadas a
     * {@link SucuBodeDTO} en una sola consulta, ordenadas por descripcion.
     */
    public List<SucuBodeDTO> buscarBodegas(Integer sucursalId) {
        CriteriaBuilder criteriaBuilder = entityManager.getCriteriaBuilder();
        CriteriaQuery<SucuBodeDTO> query = criteriaBuilder.createQuery(SucuBodeDTO.class);
        Root<SucuBode> raiz = query.from(SucuBode.class);
        Join<SucuBode, Bodega> bodega = raiz.join("bodega");

        query.select(criteriaBuilder.construct(SucuBodeDTO.class,
                bodega.get("bodegaId"), bodega.get("descri"), raiz.get("acceso")));
        query.where(criteriaBuilder.equal(raiz.get("sucursal").get("sucursalId"), sucursalId));
        query.orderBy(criteriaBuilder.asc(bodega.get("descri")));

        return entityManager.createQuery(query).getResultList();
    }

    /**
     * Listas de precio asignadas a la sucursal ({@code SUCU_PREC}) proyectadas
     * a {@link SucuPrecDTO} en una sola consulta, ordenadas por descripcion.
     */
    public List<SucuPrecDTO> buscarPrecios(Integer sucursalId) {
        CriteriaBuilder criteriaBuilder = entityManager.getCriteriaBuilder();
        CriteriaQuery<SucuPrecDTO> query = criteriaBuilder.createQuery(SucuPrecDTO.class);
        Root<SucuPrec> raiz = query.from(SucuPrec.class);
        Join<SucuPrec, Precio> precio = raiz.join("precio");

        query.select(criteriaBuilder.construct(SucuPrecDTO.class,
                precio.get("precioId"), precio.get("descri"), raiz.get("acceso")));
        query.where(criteriaBuilder.equal(raiz.get("sucursal").get("sucursalId"), sucursalId));
        query.orderBy(criteriaBuilder.asc(precio.get("descri")));

        return entityManager.createQuery(query).getResultList();
    }

    /**
     * Identificadores de las matrices activas, con sus filas bloqueadas
     * ({@code SELECT ... FOR UPDATE}) hasta el fin de la transaccion, que debe
     * estar activa. Serializa las desactivaciones: si dos usuarios desactivan
     * a la vez las dos ultimas matrices, la segunda espera y ve que ya no
     * queda otra.
     */
    public List<Integer> buscarIdsMatricesActivasParaActualizar() {
        CriteriaBuilder criteriaBuilder = entityManager.getCriteriaBuilder();
        CriteriaQuery<Sucursal> query = criteriaBuilder.createQuery(Sucursal.class);
        Root<Sucursal> raiz = query.from(Sucursal.class);
        query.where(criteriaBuilder.isTrue(raiz.get("matriz")), criteriaBuilder.isTrue(raiz.get("estado")));
        return entityManager.createQuery(query)
                .setLockMode(LockModeType.PESSIMISTIC_WRITE)
                .getResultStream()
                .map(Sucursal::getSucursalId)
                .toList();
    }

    /**
     * {@code campo} es siempre una constante interna de esta clase, nunca un
     * dato del cliente; el valor viaja como parametro de la consulta.
     */
    private Optional<Sucursal> buscarPorCampoSinMayusculas(String campo, String valor, Integer idExcluido) {
        CriteriaBuilder criteriaBuilder = entityManager.getCriteriaBuilder();
        CriteriaQuery<Sucursal> query = criteriaBuilder.createQuery(Sucursal.class);
        Root<Sucursal> raiz = query.from(Sucursal.class);

        List<Predicate> predicados = new ArrayList<>();
        predicados.add(criteriaBuilder.equal(criteriaBuilder.lower(raiz.get(campo)),
                valor.toLowerCase(Locale.ROOT)));
        agregarExclusionId(criteriaBuilder, raiz, idExcluido, predicados);

        query.where(predicados.toArray(new Predicate[0]));
        return entityManager.createQuery(query).setMaxResults(1).getResultStream().findFirst();
    }

    private void agregarExclusionId(CriteriaBuilder criteriaBuilder, Root<Sucursal> raiz, Integer idExcluido,
            List<Predicate> predicados) {
        if (idExcluido != null) {
            predicados.add(criteriaBuilder.notEqual(raiz.get("sucursalId"), idExcluido));
        }
    }

    private List<Predicate> construirPredicados(CriteriaBuilder criteriaBuilder, Root<Sucursal> raiz,
            SucursalFiltroDTO filtro) {
        List<Predicate> predicados = new ArrayList<>();
        if (filtro == null) {
            return predicados;
        }
        if (filtro.codigo() != null && !filtro.codigo().isBlank()) {
            predicados.add(criteriaBuilder.like(criteriaBuilder.lower(raiz.get("codigo")),
                    "%" + filtro.codigo().toLowerCase(Locale.ROOT) + "%"));
        }
        if (filtro.descri() != null && !filtro.descri().isBlank()) {
            predicados.add(criteriaBuilder.like(criteriaBuilder.lower(raiz.get("descri")),
                    "%" + filtro.descri().toLowerCase(Locale.ROOT) + "%"));
        }
        if (filtro.ruc() != null && !filtro.ruc().isBlank()) {
            predicados.add(criteriaBuilder.like(raiz.get("ruc"), "%" + filtro.ruc() + "%"));
        }
        if (filtro.matriz() != null) {
            predicados.add(criteriaBuilder.equal(raiz.get("matriz"), filtro.matriz()));
        }
        if (filtro.estado() != null) {
            predicados.add(criteriaBuilder.equal(raiz.get("estado"), filtro.estado()));
        }
        return predicados;
    }
}
