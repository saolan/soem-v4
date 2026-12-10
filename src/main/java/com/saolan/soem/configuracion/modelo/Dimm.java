package com.saolan.soem.configuracion.modelo;

import java.io.Serializable;
import java.math.BigDecimal;
import java.time.LocalDate;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/**
 * Catalogo DIMM: tablas de referencia del SRI agrupadas por
 * {@code tablaRefe} (p. ej. {@code Tabla13} = formas de pago/cobro,
 * {@code Tabla3} = conceptos de retencion, {@code Tabla12} = porcentajes de
 * IVA). Agregado propio del modulo configuracion ({@code /api/v1/dimms}), sin
 * columnas de auditoria y con borrado logico por {@code estado}.
 * <p>
 * El identificador es <b>manual</b> (sin {@code @GeneratedValue}): el DDL lo
 * documenta asi y los datos se agrupan en rangos por tabla (Tabla3
 * 3000-3724, Tabla13 14000-14200...). La columna es IDENTITY "BY DEFAULT",
 * que acepta el valor enviado.
 * <p>
 * {@code tablaRefe} es inmutable despues del alta: otras tablas validan el
 * catalogo al que pertenece el registro (p. ej. {@code FORM_PAGO} exige
 * {@code Tabla13}). La hija {@code DIMM_PLAN_CUEN} se gestionara con el modulo
 * contabilidad.
 */
@Entity
@Table(name = "dimm")
public class Dimm implements Serializable {

    private static final long serialVersionUID = 1L;

    @Id
    @Column(name = "dimm_id")
    private Integer dimmId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "dimm_supe_id")
    private Dimm dimmSupe;

    @Column(name = "tabla_refe", nullable = false, length = 32, updatable = false)
    private String tablaRefe;

    @Column(name = "tabla_desc", nullable = false, length = 100)
    private String tablaDesc;

    @Column(name = "codigo", nullable = false, length = 32)
    private String codigo;

    @Column(name = "descri", nullable = false, length = 255)
    private String descri;

    @Column(name = "porcen", nullable = false, precision = 8, scale = 4)
    private BigDecimal porcen;

    @Column(name = "factor", nullable = false)
    private Short factor;

    @Column(name = "desde")
    private LocalDate desde;

    @Column(name = "hasta")
    private LocalDate hasta;

    @Column(name = "estado", nullable = false)
    private Boolean estado;

    public Integer getDimmId() {
        return dimmId;
    }

    public void setDimmId(Integer dimmId) {
        this.dimmId = dimmId;
    }

    public Dimm getDimmSupe() {
        return dimmSupe;
    }

    public void setDimmSupe(Dimm dimmSupe) {
        this.dimmSupe = dimmSupe;
    }

    public String getTablaRefe() {
        return tablaRefe;
    }

    public void setTablaRefe(String tablaRefe) {
        this.tablaRefe = tablaRefe;
    }

    public String getTablaDesc() {
        return tablaDesc;
    }

    public void setTablaDesc(String tablaDesc) {
        this.tablaDesc = tablaDesc;
    }

    public String getCodigo() {
        return codigo;
    }

    public void setCodigo(String codigo) {
        this.codigo = codigo;
    }

    public String getDescri() {
        return descri;
    }

    public void setDescri(String descri) {
        this.descri = descri;
    }

    public BigDecimal getPorcen() {
        return porcen;
    }

    public void setPorcen(BigDecimal porcen) {
        this.porcen = porcen;
    }

    public Short getFactor() {
        return factor;
    }

    public void setFactor(Short factor) {
        this.factor = factor;
    }

    public LocalDate getDesde() {
        return desde;
    }

    public void setDesde(LocalDate desde) {
        this.desde = desde;
    }

    public LocalDate getHasta() {
        return hasta;
    }

    public void setHasta(LocalDate hasta) {
        this.hasta = hasta;
    }

    public Boolean getEstado() {
        return estado;
    }

    public void setEstado(Boolean estado) {
        this.estado = estado;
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
