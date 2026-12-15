package com.saolan.soem.configuracion.modelo;

import jakarta.persistence.Column;
import jakarta.persistence.DiscriminatorValue;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrimaryKeyJoinColumn;
import jakarta.persistence.Table;

/**
 * Documento de ingreso/compra (DOCU_INGR): facturas de compra, notas de
 * venta, liquidaciones, ingresos y egresos de bodega. Lo referencia
 * {@code INGRESO}.
 * <p>
 * {@link #dimm} es el tipo de comprobante autorizado del SRI
 * ({@code Tabla4}); {@code tipoComp} y {@code codigoTipoCompRete} son
 * codigos de Tabla4 (el segundo, el de la retencion que genera la compra).
 */
@Entity
@Table(name = "docu_ingr")
@PrimaryKeyJoinColumn(name = "documento_id")
@DiscriminatorValue("" + ModuloDocumento.INGRESO_COMPRAS)
public class DocuIngr extends Documento {

    private static final long serialVersionUID = 1L;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "dimm_id", nullable = false)
    private Dimm dimm;

    @Column(name = "tipo_comp", nullable = false, length = 4)
    private String tipoComp;

    @Column(name = "afecta_cost", nullable = false)
    private Boolean afectaCost;

    @Column(name = "genera_anex", nullable = false)
    private Boolean generaAnex;

    @Column(name = "genera_cxp", nullable = false)
    private Boolean generaCxp;

    @Column(name = "genera_impu", nullable = false)
    private Boolean generaImpu;

    @Column(name = "docume_elec", nullable = false, length = 32)
    private String documeElec;

    @Column(name = "ambien", nullable = false, length = 1)
    private String ambien;

    @Column(name = "tipo_emis", nullable = false, length = 1)
    private String tipoEmis;

    @Column(name = "tipo_rete", nullable = false, length = 12)
    private String tipoRete;

    @Column(name = "codigo_tipo_comp_rete", nullable = false, length = 32)
    private String codigoTipoCompRete;

    @Column(name = "forma2", nullable = false, length = 255)
    private String forma2;

    public Dimm getDimm() {
        return dimm;
    }

    public void setDimm(Dimm dimm) {
        this.dimm = dimm;
    }

    public String getTipoComp() {
        return tipoComp;
    }

    public void setTipoComp(String tipoComp) {
        this.tipoComp = tipoComp;
    }

    public Boolean getAfectaCost() {
        return afectaCost;
    }

    public void setAfectaCost(Boolean afectaCost) {
        this.afectaCost = afectaCost;
    }

    public Boolean getGeneraAnex() {
        return generaAnex;
    }

    public void setGeneraAnex(Boolean generaAnex) {
        this.generaAnex = generaAnex;
    }

    public Boolean getGeneraCxp() {
        return generaCxp;
    }

    public void setGeneraCxp(Boolean generaCxp) {
        this.generaCxp = generaCxp;
    }

    public Boolean getGeneraImpu() {
        return generaImpu;
    }

    public void setGeneraImpu(Boolean generaImpu) {
        this.generaImpu = generaImpu;
    }

    public String getDocumeElec() {
        return documeElec;
    }

    public void setDocumeElec(String documeElec) {
        this.documeElec = documeElec;
    }

    public String getAmbien() {
        return ambien;
    }

    public void setAmbien(String ambien) {
        this.ambien = ambien;
    }

    public String getTipoEmis() {
        return tipoEmis;
    }

    public void setTipoEmis(String tipoEmis) {
        this.tipoEmis = tipoEmis;
    }

    public String getTipoRete() {
        return tipoRete;
    }

    public void setTipoRete(String tipoRete) {
        this.tipoRete = tipoRete;
    }

    public String getCodigoTipoCompRete() {
        return codigoTipoCompRete;
    }

    public void setCodigoTipoCompRete(String codigoTipoCompRete) {
        this.codigoTipoCompRete = codigoTipoCompRete;
    }

    public String getForma2() {
        return forma2;
    }

    public void setForma2(String forma2) {
        this.forma2 = forma2;
    }

    @Override
    public Integer getModuloId() {
        return ModuloDocumento.INGRESO_COMPRAS;
    }
}
