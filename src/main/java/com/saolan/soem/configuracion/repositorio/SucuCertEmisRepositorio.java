package com.saolan.soem.configuracion.repositorio;

import java.util.Optional;

import com.saolan.soem.configuracion.modelo.SucuCertEmis;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;

/**
 * Acceso a datos de {@link SucuCertEmis}, el certificado de firma electronica
 * de una sucursal. Se consulta por su clave, que es el {@code sucursalId}
 * ({@code @MapsId}), en lugar de navegar desde {@code Sucursal}: el lado
 * inverso de un 1:1 opcional no se puede cargar en forma perezosa sin
 * bytecode enhancement, y Hibernate lanzaria un SELECT extra por cada
 * sucursal cargada, incluido cada registro del listado.
 */
@ApplicationScoped
public class SucuCertEmisRepositorio {

    @PersistenceContext
    private EntityManager entityManager;

    public Optional<SucuCertEmis> buscarPorSucursal(Integer sucursalId) {
        return Optional.ofNullable(entityManager.find(SucuCertEmis.class, sucursalId));
    }

    public void crear(SucuCertEmis certificado) {
        entityManager.persist(certificado);
    }

    /** Borrado fisico: el certificado es una composicion de la sucursal, sin {@code estado} propio. */
    public void eliminar(SucuCertEmis certificado) {
        entityManager.remove(certificado);
    }
}
