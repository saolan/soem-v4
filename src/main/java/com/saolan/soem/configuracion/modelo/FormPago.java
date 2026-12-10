package com.saolan.soem.configuracion.modelo;

import java.io.Serializable;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/**
 * Catalogo FORM_PAGO: formas de pago/cobro (Contado, Credito, Cheque,
 * Tarjeta...) de compras y de cajas-ventas. Agregado propio del modulo
 * configuracion ({@code /api/v1/formas-pago}), sin columnas de auditoria y
 * con borrado logico por {@code estado}.
 * <p>
 * {@link #dimm} es la forma de pago del SRI ({@code DIMM.tabla_refe =
 * 'Tabla13'}) que se informa en los comprobantes. La referencian, fuera del
 * agregado, {@code ROL_FORM_PAGO} (seguridad), {@code CAJA_MOVI_FORM_PAGO}
 * (caja), {@code FORM_PAGO_PLAN_CUEN} (contabilidad) y los movimientos de
 * ingreso/egreso: por eso expone su propio combo.
 */
@Entity
@Table(name = "form_pago")
public class FormPago implements Serializable {

    private static final long serialVersionUID = 1L;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "form_pago_id")
    private Integer formPagoId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "dimm_id", nullable = false)
    private Dimm dimm;

    @Column(name = "descri", nullable = false, length = 100)
    private String descri;

    @Column(name = "refere", length = 32)
    private String refere;

    @Column(name = "tipo", nullable = false, length = 2)
    private String tipo;

    @Column(name = "tipo2", nullable = false, length = 6)
    private String tipo2;

    @Column(name = "modulo", nullable = false, length = 15)
    private String modulo;

    @Column(name = "estado", nullable = false)
    private Boolean estado;

    public Integer getFormPagoId() {
        return formPagoId;
    }

    public void setFormPagoId(Integer formPagoId) {
        this.formPagoId = formPagoId;
    }

    public Dimm getDimm() {
        return dimm;
    }

    public void setDimm(Dimm dimm) {
        this.dimm = dimm;
    }

    public String getDescri() {
        return descri;
    }

    public void setDescri(String descri) {
        this.descri = descri;
    }

    public String getRefere() {
        return refere;
    }

    public void setRefere(String refere) {
        this.refere = refere;
    }

    public String getTipo() {
        return tipo;
    }

    public void setTipo(String tipo) {
        this.tipo = tipo;
    }

    public String getTipo2() {
        return tipo2;
    }

    public void setTipo2(String tipo2) {
        this.tipo2 = tipo2;
    }

    public String getModulo() {
        return modulo;
    }

    public void setModulo(String modulo) {
        this.modulo = modulo;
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
        if (!(otro instanceof FormPago otraFormPago)) {
            return false;
        }
        return formPagoId != null && formPagoId.equals(otraFormPago.formPagoId);
    }

    @Override
    public int hashCode() {
        return getClass().hashCode();
    }
}
