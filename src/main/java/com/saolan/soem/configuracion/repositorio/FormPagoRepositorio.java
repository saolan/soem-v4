package com.saolan.soem.configuracion.repositorio;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;

import com.saolan.soem.compartido.dto.ComboDTO;
import com.saolan.soem.compartido.dto.ParametrosBusqueda;
import com.saolan.soem.configuracion.dto.FormPagoFiltroDTO;
import com.saolan.soem.configuracion.modelo.FormPago;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.Path;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;

/**
 * Acceso a datos de {@link FormPago} mediante Criteria API: busqueda
 * paginada/filtrada, combo de solo lectura, la consulta auxiliar de unicidad
 * del par {@code modulo}/{@code descri} y el acceso de los roles a la forma
 * de pago ({@code ROL_FORM_PAGO}).
 */
@ApplicationScoped
public class FormPagoRepositorio {

    private static final Set<String> CAMPOS_ORDEN_PERMITIDOS =
            Set.of("formPagoId", "descri", "refere", "tipo", "tipo2", "modulo", "estado");
    private static final String CAMPO_ORDEN_PREDETERMINADO = "descri";

    /*
     * ROL_FORM_PAGO (acceso de cada rol a la forma de pago) aun no tiene
     * entidad: se actualiza en bloque por SQL nativo parametrizado, igual que
     * ROL_PREC en PrecioRepositorio. Solo toca las filas que cambian y usa
     * ix_rol_form_pago_form_pago_id.
     */
    private static final String SQL_ACTUALIZAR_ACCESO_EN_ROLES = """
            UPDATE rol_form_pago
               SET acceso = ?2
             WHERE form_pago_id = ?1
               AND acceso <> ?2
            """;

    @PersistenceContext
    private EntityManager entityManager;

    public Optional<FormPago> buscarPorId(Integer formPagoId) {
        return Optional.ofNullable(entityManager.find(FormPago.class, formPagoId));
    }

    /** Con IDENTITY el INSERT es inmediato, asi que el id queda disponible al retornar. */
    public void crear(FormPago formPago) {
        entityManager.persist(formPago);
    }

    /**
     * Busca otra forma de pago con el mismo par modulo/descripcion (sin
     * distinguir mayusculas), excluyendo opcionalmente la que se modifica. Usa
     * {@code uq_form_pago_modulo_descri_sin_mayusculas} (V16).
     */
    public Optional<FormPago> buscarPorModuloYDescri(String modulo, String descri, Integer idExcluido) {
        CriteriaBuilder criteriaBuilder = entityManager.getCriteriaBuilder();
        CriteriaQuery<FormPago> query = criteriaBuilder.createQuery(FormPago.class);
        Root<FormPago> raiz = query.from(FormPago.class);

        List<Predicate> predicados = new ArrayList<>();
        predicados.add(criteriaBuilder.equal(criteriaBuilder.lower(raiz.get("modulo")),
                modulo.toLowerCase(Locale.ROOT)));
        predicados.add(criteriaBuilder.equal(criteriaBuilder.lower(raiz.get("descri")),
                descri.toLowerCase(Locale.ROOT)));
        if (idExcluido != null) {
            predicados.add(criteriaBuilder.notEqual(raiz.get("formPagoId"), idExcluido));
        }

        query.where(predicados.toArray(new Predicate[0]));
        return entityManager.createQuery(query).setMaxResults(1).getResultStream().findFirst();
    }

    /**
     * Marca {@code acceso} en todas las filas de {@code ROL_FORM_PAGO} de la
     * forma de pago: {@code false} al eliminarla (los roles pierden el acceso)
     * y {@code true} al reactivarla.
     *
     * @return cantidad de filas actualizadas
     */
    public int actualizarAccesoEnRoles(Integer formPagoId, boolean acceso) {
        return entityManager.createNativeQuery(SQL_ACTUALIZAR_ACCESO_EN_ROLES)
                .setParameter(1, formPagoId)
                .setParameter(2, acceso)
                .executeUpdate();
    }

    /** La relacion {@code dimm} es LAZY y el DTO solo usa su id: no se cargan las filas de DIMM. */
    public List<FormPago> buscarPaginado(FormPagoFiltroDTO filtro, ParametrosBusqueda parametrosBusqueda) {
        CriteriaBuilder criteriaBuilder = entityManager.getCriteriaBuilder();
        CriteriaQuery<FormPago> query = criteriaBuilder.createQuery(FormPago.class);
        Root<FormPago> raiz = query.from(FormPago.class);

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

    public long contar(FormPagoFiltroDTO filtro) {
        CriteriaBuilder criteriaBuilder = entityManager.getCriteriaBuilder();
        CriteriaQuery<Long> query = criteriaBuilder.createQuery(Long.class);
        Root<FormPago> raiz = query.from(FormPago.class);

        query.select(criteriaBuilder.count(raiz));
        query.where(construirPredicados(criteriaBuilder, raiz, filtro).toArray(new Predicate[0]));

        return entityManager.createQuery(query).getSingleResult();
    }

    /**
     * Formas de pago activas con la etiqueta {@code "descri (modulo)"}: la
     * descripcion se repite entre modulos ("Contado" en Compras y en
     * Cajas-Ventas).
     */
    public List<ComboDTO> buscarCombo() {
        CriteriaBuilder criteriaBuilder = entityManager.getCriteriaBuilder();
        CriteriaQuery<ComboDTO> query = criteriaBuilder.createQuery(ComboDTO.class);
        Root<FormPago> raiz = query.from(FormPago.class);

        Expression<String> etiqueta = criteriaBuilder.concat(
                criteriaBuilder.concat(
                        criteriaBuilder.concat(raiz.get("descri"), " ("), raiz.get("modulo")),
                ")");
        query.select(criteriaBuilder.construct(ComboDTO.class, raiz.get("formPagoId"), etiqueta));
        query.where(criteriaBuilder.isTrue(raiz.get("estado")));
        query.orderBy(criteriaBuilder.asc(raiz.get("modulo")), criteriaBuilder.asc(raiz.get("descri")));

        return entityManager.createQuery(query).getResultList();
    }

    private List<Predicate> construirPredicados(CriteriaBuilder criteriaBuilder, Root<FormPago> raiz,
            FormPagoFiltroDTO filtro) {
        List<Predicate> predicados = new ArrayList<>();
        if (filtro == null) {
            return predicados;
        }
        if (tieneTexto(filtro.descri())) {
            predicados.add(criteriaBuilder.like(criteriaBuilder.lower(raiz.get("descri")),
                    "%" + filtro.descri().toLowerCase(Locale.ROOT) + "%"));
        }
        if (tieneTexto(filtro.modulo())) {
            predicados.add(criteriaBuilder.equal(criteriaBuilder.lower(raiz.get("modulo")),
                    filtro.modulo().strip().toLowerCase(Locale.ROOT)));
        }
        if (tieneTexto(filtro.tipo())) {
            predicados.add(criteriaBuilder.equal(criteriaBuilder.lower(raiz.get("tipo")),
                    filtro.tipo().strip().toLowerCase(Locale.ROOT)));
        }
        if (filtro.estado() != null) {
            predicados.add(criteriaBuilder.equal(raiz.get("estado"), filtro.estado()));
        }
        return predicados;
    }

    private boolean tieneTexto(String valor) {
        return valor != null && !valor.isBlank();
    }
}
