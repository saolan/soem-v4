package com.saolan.soem.configuracion.modelo;

import java.io.Serializable;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * Catalogo DIMM: tablas de referencia del SRI agrupadas por
 * {@code tablaRefe} (p. ej. {@code Tabla13} = formas de pago/cobro,
 * {@code Tabla3} = conceptos de retencion).
 * <p>
 * Entidad <b>minima</b>: solo mapea las columnas que necesitan su combo
 * ({@code /api/v1/dimms/combo}) y las validaciones de quienes la referencian
 * (p. ej. {@code FormPagoServicio}). Las columnas restantes del DDL
 * ({@code dimm_supe_id}, {@code tabla_desc}, {@code porcen}, {@code factor},
 * {@code desde}, {@code hasta}) se agregaran con el CRUD de DIMM
 * ({@code /configuracion/dimms}). Hasta entonces la aplicacion no la escribe.
 */
@Entity
@Table(name = "dimm")
public class Dimm implements Serializable {

    private static final long serialVersionUID = 1L;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "dimm_id")
    private Integer dimmId;

    @Column(name = "tabla_refe", nullable = false, length = 32, insertable = false, updatable = false)
    private String tablaRefe;

    @Column(name = "codigo", nullable = false, length = 32, insertable = false, updatable = false)
    private String codigo;

    @Column(name = "descri", nullable = false, length = 255, insertable = false, updatable = false)
    private String descri;

    @Column(name = "estado", nullable = false, insertable = false, updatable = false)
    private Boolean estado;

    public Integer getDimmId() {
        return dimmId;
    }

    public String getTablaRefe() {
        return tablaRefe;
    }

    public String getCodigo() {
        return codigo;
    }

    public String getDescri() {
        return descri;
    }

    public Boolean getEstado() {
        return estado;
    }

    @Override
    public boolean equals(Object otro) {
        if (this == otro) {
            return true;
        }
        if (!(otro instanceof Dimm otroDimm)) {
            return false;
        }
        return dimmId != null && dimmId.equals(otroDimm.dimmId);
    }

    @Override
    public int hashCode() {
        return getClass().hashCode();
    }
}
